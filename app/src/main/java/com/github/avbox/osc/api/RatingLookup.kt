package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.google.gson.Gson
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 首页沉浸海报共用查询：评分徽章 + 艺术字 logo + 简介，一次查完。
 * MDBList（IMDb/TMDB/Trakt/烂番茄/爆米花/MC + 年龄分级，需用户自己填的 key）、
 * 豆瓣（无 key）、TMDB 官方 logo 与 overview 并行查，徽章合并顺序 IMDb、TMDB、豆瓣、其余。
 * 没填 MDBList key 时徽章查豆瓣 + TMDB 详情分保底，logo/简介走 TMDB 现有缓存；TMDB 没开则没有
 * logo/简介，调用方回退文字标题和源自带简介。查不到/失败静默返回空，不抛异常。
 *
 * 结果按片名+别名+年份+key 是否变化做内存缓存（含查不到的空结果），
 * 轮播来回切换不重复请求，避免触发豆瓣风控；超时不缓存，下次停稳可重试。
 * 同一片同时只发一份请求（inFlight 去重），调用方取消不影响缓存填充。
 */
object RatingLookup {

    /**
     * badges 为评分徽章数据，ageRating 为年龄分级（如 "18+"、"PG-13"），
     * logoPath 为 TMDB 官方艺术字 logo 路径，overview 为 TMDB 简介；拿不到均为 null。
     */
    data class Result(
        val badges: List<MdbListApi.Rating>,
        val ageRating: String?,
        val logoPath: String? = null,
        val overview: String? = null,
        // TMDB 徽章是否为详情 vote_average 保底（MDBList 无数据时）；旧落盘缓存缺字段为 false
        val tmdbFallback: Boolean = false,
        // 命中条目媒体类型 movie/show，美国分级样式按电影/剧集映射用；旧缓存缺字段为 null
        val mediaType: String? = null,
    ) {
        val isEmpty: Boolean
            get() = badges.isEmpty() && ageRating.isNullOrEmpty() &&
                logoPath.isNullOrEmpty() && overview.isNullOrBlank()
    }

    private val empty = Result(emptyList(), null)

    /** TMDB 详情/搜索自带 vote_average（0-10）转 TMDB 徽章；无分返回 null。详情页共用。 */
    fun tmdbBadge(voteAverage: Double?): MdbListApi.Rating? {
        val value = voteAverage?.takeIf { it > 0.0 } ?: return null
        val folded = if (value > 10.0) value / 10.0 else value
        return MdbListApi.Rating("TMDB", String.format(Locale.US, "%.1f", folded))
    }

    // 独立作用域跑请求：轮播滑走取消了调用方，请求仍能完成并写缓存
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val cache = ConcurrentHashMap<String, Result>()
    // 不完整结果（缺 logo/简介）的缓存时间，过期后允许重试，避免空结果长期粘住
    private val incompleteAt = ConcurrentHashMap<String, Long>()
    private val inFlight = ConcurrentHashMap<String, Deferred<Result>>()

    private fun cacheKey(name: String, altName: String?, year: Int, apiKey: String): String =
        "$name|${altName.orEmpty()}|$year|${apiKey.hashCode()}"

    // 落盘缓存（7 天）：开 VPN 查过一次后，不开 VPN 打开也先显示缓存再后台刷新
    private const val PERSIST_PREFIX = "cache_rating_lookup_"
    private const val PERSIST_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val REFRESH_AFTER_MS = 6L * 60 * 60 * 1000
    private val gson = Gson()

    private data class Persisted(val at: Long, val result: Result)

    private fun readPersisted(key: String): Persisted? {
        return try {
            val raw = KV.get<String>(PERSIST_PREFIX + key.hashCode()) ?: return null
            val persisted = gson.fromJson(raw, Persisted::class.java) ?: return null
            if (System.currentTimeMillis() - persisted.at > PERSIST_TTL_MS) null else persisted
        } catch (e: Exception) {
            AppLog.e("RatingLookup", e)
            null
        }
    }

    /** 能否落盘：有真徽章就存（离线先显示），但只剩豆瓣+TMDB 保底不存，防锁死。 */
    private fun persistable(result: Result, apiKey: String): Boolean =
        result.badges.isNotEmpty() && !(apiKey.isNotEmpty() && result.badges.none {
            it.label != "豆瓣" && !(result.tmdbFallback && it.label == "TMDB")
        })

    private fun writePersisted(key: String, result: Result, apiKey: String) {
        if (!persistable(result, apiKey)) return
        try {
            KV.put(
                PERSIST_PREFIX + key.hashCode(),
                gson.toJson(Persisted(System.currentTimeMillis(), result)),
            )
        } catch (e: Exception) {
            AppLog.e("RatingLookup", e)
        }
    }

    /** 同步读缓存，命中直接返回（含空结果），没查过返回 null。 */
    fun cached(name: String?, altName: String?, year: Int): Result? {
        if (name.isNullOrBlank()) return empty
        val apiKey = KV.get(KVKeys.MDBLIST_API_KEY, "").trim()
        val key = cacheKey(name, altName, year, apiKey)
        val hit = cache[key]
        if (hit != null) {
            // 缺 logo/简介且已过重试间隔时当未缓存，触发重新查询
            return if (isIncomplete(hit, apiKey) && retryDue(key)) null else hit
        }
        // 内存没有就读落盘缓存，先显示上次查到的
        return readPersisted(key)?.takeIf { persistable(it.result, apiKey) }
            ?.result?.also { cache[key] = it }
    }

    /** 查评分：先看缓存，没缓存才发请求。失败/超时返回空结果，不抛异常。 */
    suspend fun lookup(name: String?, altName: String?, year: Int): Result {
        if (name.isNullOrBlank()) return empty
        val apiKey = KV.get(KVKeys.MDBLIST_API_KEY, "").trim()
        val key = cacheKey(name, altName, year, apiKey)
        cache[key]?.takeIf { !(isIncomplete(it, apiKey) && retryDue(key)) }?.let { return it }
        // 有落盘缓存先返回显示，超过 6 小时在后台刷新一份新的
        readPersisted(key)?.takeIf { persistable(it.result, apiKey) }?.let { persisted ->
            cache[key] = persisted.result
            if (System.currentTimeMillis() - persisted.at > REFRESH_AFTER_MS) {
                inFlight.computeIfAbsent(key) {
                    scope.async { fetch(name, altName, year, apiKey, key) }
                }
            }
            return persisted.result
        }
        val deferred = inFlight.computeIfAbsent(key) {
            scope.async { fetch(name, altName, year, apiKey, key) }
        }
        return try {
            deferred.await()
        } finally {
            inFlight.remove(key, deferred)
        }
    }

    private suspend fun fetch(
        name: String,
        altName: String?,
        year: Int,
        apiKey: String,
        key: String,
    ): Result {
        // 超时放宽到 25 秒配合容错网络层重试；全程异步，不阻塞首页看门狗
        val result = withTimeoutOrNull(25_000) {
            coroutineScope {
                // MDBList 与豆瓣各自独立，任一失败不影响另一个
                // MDBList 结果 + 命中条目自带 vote_average（保底徽章用，不多发请求）
                val mdbDeferred = async {
                    if (apiKey.isEmpty()) {
                        Triple(MdbListApi.Result(emptyList(), null), null, null)
                    } else {
                        try {
                            val hit = TmdbPoster.resolveHit(name, year, altName)
                            if (hit == null) {
                                Triple(MdbListApi.Result(emptyList(), null), null, null)
                            } else {
                                val byTmdb = MdbListApi.ratings(apiKey, hit.mediaType, hit.id)
                                // 全套都要：TMDB id 查到一部分、缺来源或缺分级时，
                                // 再用 IMDb id 兜底补查并合并缺的，缺一不影响其他显示
                                val result = if (!MdbListApi.missingCore(byTmdb) &&
                                    byTmdb.ageRating != null
                                ) {
                                    byTmdb
                                } else {
                                    val imdbId = TmdbPoster.resolveImdbId(hit)
                                    if (imdbId == null) byTmdb
                                    else MdbListApi.mergeResults(
                                        byTmdb, MdbListApi.ratingsByImdb(apiKey, imdbId, hit.mediaType),
                                    )
                                }
                                Triple(result, hit.voteAverage, hit.mediaType)
                            }
                        } catch (e: Exception) {
                            AppLog.e("RatingLookup", e)
                            Triple(MdbListApi.Result(emptyList(), null), null, null)
                        }
                    }
                }
                val doubanDeferred = async {
                    try {
                        DoubanApi.rating(name, altName, year)
                    } catch (e: Exception) {
                        AppLog.e("RatingLookup", e)
                        null
                    }
                }
                // 艺术字 logo 与简介走 TMDB 现有缓存（resolveLogo/resolveDetail 内部带缓存，
                // TMDB 没开时返回空），与评分同节奏并行查，不阻塞首页加载
                val logoDeferred = async {
                    try {
                        TmdbPoster.resolveLogo(name, year, altName).takeIf { it.isNotEmpty() }
                    } catch (e: Exception) {
                        AppLog.e("RatingLookup", e)
                        null
                    }
                }
                // 已匹配详情一次取回：简介 + vote_average 保底分，不多发请求
                val detailDeferred = async {
                    try {
                        TmdbPoster.resolveDetail(name, year, altName)
                    } catch (e: Exception) {
                        AppLog.e("RatingLookup", e)
                        null
                    }
                }
                val (mdb, hitVote, hitMediaType) = mdbDeferred.await()
                val douban = doubanDeferred.await()
                val logoPath = logoDeferred.await()
                val detail = detailDeferred.await()
                val overview = detail?.overview?.takeIf { it.isNotBlank() }
                // MDBList 查不到/无 TMDB 项时，用 TMDB 详情分保底出 TMDB 徽章
                // （2026 新片 MDBList 常无数据、豆瓣也可能没有，至少有这一枚）；
                // MDBList 有 TMDB 时以 MDBList 为准，不重复。
                val fallbackBadge = if (mdb.ratings.none { it.label == "TMDB" }) {
                    tmdbBadge(detail?.rating ?: hitVote)
                } else {
                    null
                }
                // 徽章顺序与详情页一致：IMDb、TMDB、豆瓣、Trakt、烂番茄、爆米花、MC
                val badges = buildList {
                    addAll(mdb.ratings.filter { it.label == "IMDb" || it.label == "TMDB" })
                    fallbackBadge?.let { add(it) }
                    douban?.let { add(MdbListApi.Rating("豆瓣", it)) }
                    addAll(mdb.ratings.filter { it.label != "IMDb" && it.label != "TMDB" })
                }
                Result(badges, mdb.ageRating, logoPath, overview, fallbackBadge != null, hitMediaType)
            }
        }
        // 超时不缓存，下次停稳还能重试；正常完成（含查不到）才写缓存
        if (result == null) return empty
        if (cache.size > 256) {
            cache.clear()
            incompleteAt.clear()
        }
        cache[key] = result
        writePersisted(key, result, apiKey)
        if (isIncomplete(result, apiKey)) incompleteAt[key] = System.currentTimeMillis()
        else incompleteAt.remove(key)
        return result
    }

    /**
     * 不完整判定：logo/简介缺失，或填了 MDBList key 却没有任何 MDBList 徽章
     * （只剩豆瓣）。后者多半是 TMDB 没开/没填 key、MDBList 请求失败，
     * 60 秒后允许重试，不被内存/落盘缓存长期锁死。
     */
    private fun isIncomplete(result: Result, apiKey: String): Boolean =
        result.logoPath.isNullOrEmpty() || result.overview.isNullOrBlank() ||
            // 豆瓣没查到也算不完整：60 秒后重试补豆瓣，不被缓存锁死
            // （豆瓣自身有 60 秒负缓存，不会连环请求触发风控）
            result.badges.none { it.label == "豆瓣" } ||
            // 分级没查到同样重试补（填了 key 才有分级来源）
            (apiKey.isNotEmpty() && result.ageRating.isNullOrEmpty()) ||
            // 只有豆瓣 + TMDB 保底徽章仍算不完整：MDBList 其他评分没查到，
            // 60 秒后重试，网络恢复后 IMDb/烂番茄等还能补上
            (apiKey.isNotEmpty() && result.badges.none {
                it.label != "豆瓣" && !(result.tmdbFallback && it.label == "TMDB")
            })

    private fun retryDue(key: String): Boolean {
        val at = incompleteAt[key] ?: return true
        return System.currentTimeMillis() - at > INCOMPLETE_RETRY_MS
    }

    private const val INCOMPLETE_RETRY_MS = 60_000L
}
