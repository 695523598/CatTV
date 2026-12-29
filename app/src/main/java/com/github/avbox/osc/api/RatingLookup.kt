package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.google.gson.Gson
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
 * 没填 MDBList key 时徽章只查豆瓣，logo/简介走 TMDB 现有缓存；TMDB 没开则没有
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
    ) {
        val isEmpty: Boolean
            get() = badges.isEmpty() && ageRating.isNullOrEmpty() &&
                logoPath.isNullOrEmpty() && overview.isNullOrBlank()
    }

    private val empty = Result(emptyList(), null)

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

    private fun writePersisted(key: String, result: Result) {
        if (result.isEmpty) return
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
            return if (isIncomplete(hit) && retryDue(key)) null else hit
        }
        // 内存没有就读落盘缓存，先显示上次查到的
        return readPersisted(key)?.result?.also { cache[key] = it }
    }

    /** 查评分：先看缓存，没缓存才发请求。失败/超时返回空结果，不抛异常。 */
    suspend fun lookup(name: String?, altName: String?, year: Int): Result {
        if (name.isNullOrBlank()) return empty
        val apiKey = KV.get(KVKeys.MDBLIST_API_KEY, "").trim()
        val key = cacheKey(name, altName, year, apiKey)
        cache[key]?.takeIf { !(isIncomplete(it) && retryDue(key)) }?.let { return it }
        // 有落盘缓存先返回显示，超过 6 小时在后台刷新一份新的
        readPersisted(key)?.let { persisted ->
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
                val mdbDeferred = async {
                    if (apiKey.isEmpty()) {
                        MdbListApi.Result(emptyList(), null)
                    } else {
                        try {
                            val hit = TmdbPoster.resolveHit(name, year, altName)
                            if (hit == null) {
                                MdbListApi.Result(emptyList(), null)
                            } else {
                                MdbListApi.ratings(apiKey, hit.mediaType, hit.id)
                            }
                        } catch (e: Exception) {
                            AppLog.e("RatingLookup", e)
                            MdbListApi.Result(emptyList(), null)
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
                val overviewDeferred = async {
                    try {
                        TmdbPoster.resolveDetail(name, year, altName)?.overview
                            ?.takeIf { it.isNotBlank() }
                    } catch (e: Exception) {
                        AppLog.e("RatingLookup", e)
                        null
                    }
                }
                val mdb = mdbDeferred.await()
                val douban = doubanDeferred.await()
                val logoPath = logoDeferred.await()
                val overview = overviewDeferred.await()
                // 徽章顺序与详情页一致：IMDb、TMDB、豆瓣、Trakt、烂番茄、爆米花、MC
                val badges = buildList {
                    addAll(mdb.ratings.filter { it.label == "IMDb" || it.label == "TMDB" })
                    douban?.let { add(MdbListApi.Rating("豆瓣", it)) }
                    addAll(mdb.ratings.filter { it.label != "IMDb" && it.label != "TMDB" })
                }
                Result(badges, mdb.ageRating, logoPath, overview)
            }
        }
        // 超时不缓存，下次停稳还能重试；正常完成（含查不到）才写缓存
        if (result == null) return empty
        if (cache.size > 256) {
            cache.clear()
            incompleteAt.clear()
        }
        cache[key] = result
        writePersisted(key, result)
        if (isIncomplete(result)) incompleteAt[key] = System.currentTimeMillis()
        else incompleteAt.remove(key)
        return result
    }

    /** logo 或简介缺失视为不完整（评分徽章不算，有些片本来就没有）。 */
    private fun isIncomplete(result: Result): Boolean =
        result.logoPath.isNullOrEmpty() || result.overview.isNullOrBlank()

    private fun retryDue(key: String): Boolean {
        val at = incompleteAt[key] ?: return true
        return System.currentTimeMillis() - at > INCOMPLETE_RETRY_MS
    }

    private const val INCOMPLETE_RETRY_MS = 60_000L
}
