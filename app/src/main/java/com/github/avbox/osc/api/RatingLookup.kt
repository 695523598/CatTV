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
        val value = voteAverage?.takeIf { it > 0.0 && !it.isNaN() } ?: return null
        val folded = (if (value > 10.0) value / 10.0 else value).coerceIn(0.0, 10.0)
        return MdbListApi.Rating("TMDB", String.format(Locale.US, "%.1f", folded))
    }

    /** 结果是否齐全到可以长期缓存（首页缓存用）：徽章含豆瓣与 MDBList 来源、
     *  有分级、有 logo、有简介。不完整的结果不入首页缓存，下次停稳还能补。 */
    fun isCompleteForCache(result: Result): Boolean =
        result.badges.any { it.label == "豆瓣" } &&
            result.badges.any { it.label != "豆瓣" && !(result.tmdbFallback && it.label == "TMDB") } &&
            !result.ageRating.isNullOrEmpty() &&
            !result.logoPath.isNullOrEmpty() &&
            !result.overview.isNullOrBlank()

    // 独立作用域跑请求：轮播滑走取消了调用方，请求仍能完成并写缓存
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val cache = ConcurrentHashMap<String, Result>()
    // 不完整结果（缺 logo/简介）的缓存时间，过期后允许重试，避免空结果长期粘住
    private val incompleteAt = ConcurrentHashMap<String, Long>()
    private val inFlight = ConcurrentHashMap<String, Deferred<Result>>()

    /** 归一化主名：去（剧版）/更新至/全X集/蓝光/1080P 等后缀、标点空格、繁简对齐。
     *  同一部片不同源标题变体共用同一份评分缓存，不再一个源全套、一个源只有豆瓣。 */
    private fun normalizedName(name: String, altName: String?): String =
        TmdbApi.normalizeForMatch(name).ifEmpty { TmdbApi.normalizeForMatch(altName) }
            .ifEmpty { name.trim() }

    private fun cacheKey(name: String, altName: String?, year: Int, apiKey: String): String =
        "${normalizedName(name, altName)}|$year|${apiKey.hashCode()}"

    /** 完整结果索引键：只按归一化主名（不带年份）。
     *  源元信息年份明显写错（如 2001 电影标 2026 剧版）时，
     *  已查到的完整评分直接复用，不降级成只有豆瓣。 */
    private fun completeKey(name: String, altName: String?, apiKey: String): String =
        "${normalizedName(name, altName)}|${apiKey.hashCode()}"

    private fun hasMdbBadges(result: Result): Boolean = result.badges.any {
        it.label != "豆瓣" && !(result.tmdbFallback && it.label == "TMDB")
    }

    private val badgeOrder = listOf("IMDb", "TMDB", "豆瓣", "Trakt", "烂番茄", "爆米花", "MC")

    /**
     * 评分只增不减合并：新结果覆盖同来源，缺失来源保留旧值，
     * 分级/logo/简介/媒体类型新值为空时保留旧值。
     * 后台刷新失败/只查到一部分时，已显示的完整评分不被清掉或降级。
     */
    fun mergeResults(old: Result?, new: Result): Result {
        if (old == null || old.isEmpty) return new
        if (new.isEmpty) return old
        val byLabel = LinkedHashMap<String, MdbListApi.Rating>()
        old.badges.forEach { byLabel[it.label] = it }
        new.badges.forEach { byLabel[it.label] = it }
        val badges = byLabel.values.sortedBy {
            badgeOrder.indexOf(it.label).takeIf { i -> i >= 0 } ?: badgeOrder.size
        }
        return Result(
            badges,
            new.ageRating ?: old.ageRating,
            new.logoPath?.takeIf { it.isNotEmpty() } ?: old.logoPath,
            new.overview?.takeIf { it.isNotBlank() } ?: old.overview,
            // 合并后只要有真 TMDB 来源就不是保底；两边都是保底才仍算保底
            new.tmdbFallback && old.tmdbFallback,
            new.mediaType ?: old.mediaType,
        )
    }

    // 落盘缓存（7 天）：开 VPN 查过一次后，不开 VPN 打开也先显示缓存再后台刷新。
    // v2 前缀作废旧缓存；存原 key 校验，32 位 hashCode 撞键时认出不是这部片不串片。
    // v3：键改归一化主名，旧 raw 片名键作废
    private const val PERSIST_PREFIX = "cache_rating_lookup_v3_"
    private const val COMPLETE_PREFIX = "cache_rating_complete_v1_"
    private const val PERSIST_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val REFRESH_AFTER_MS = 6L * 60 * 60 * 1000
    private val gson = Gson()

    private data class Persisted(val at: Long, val result: Result, val key: String? = null)

    private fun readPersisted(key: String): Persisted? {
        return try {
            val persistKey = PERSIST_PREFIX + key.hashCode()
            val raw = KV.get<String>(persistKey) ?: return null
            val persisted = gson.fromJson(raw, Persisted::class.java) ?: return null
            if (persisted.key != null && persisted.key != key) {
                null // hashCode 撞键：是别的片的缓存，不用也不删（删了伤对方）
            } else if (System.currentTimeMillis() - persisted.at > PERSIST_TTL_MS) {
                try {
                    KV.delete(persistKey)
                } catch (e: Exception) {
                    AppLog.e("RatingLookup", e)
                }
                null
            } else {
                persisted
            }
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

    private fun readComplete(name: String, altName: String?, apiKey: String): Result? {
        if (apiKey.isEmpty()) return null
        return try {
            val key = completeKey(name, altName, apiKey)
            val raw = KV.get<String>(COMPLETE_PREFIX + key.hashCode()) ?: return null
            val persisted = gson.fromJson(raw, Persisted::class.java) ?: return null
            if (persisted.key != null && persisted.key != key) null
            else if (System.currentTimeMillis() - persisted.at > PERSIST_TTL_MS) null
            else persisted.result.takeIf { hasMdbBadges(it) }
        } catch (e: Exception) {
            AppLog.e("RatingLookup", e)
            null
        }
    }

    private fun writeComplete(name: String, altName: String?, result: Result, apiKey: String) {
        if (apiKey.isEmpty() || !hasMdbBadges(result)) return
        try {
            val key = completeKey(name, altName, apiKey)
            // 落盘只增不减：部分结果不覆盖已存的完整结果
            val merged = mergeResults(readComplete(name, altName, apiKey), result)
            KV.put(
                COMPLETE_PREFIX + key.hashCode(),
                gson.toJson(Persisted(System.currentTimeMillis(), merged, key)),
            )
        } catch (e: Exception) {
            AppLog.e("RatingLookup", e)
        }
    }

    /**
     * 详情页自己查到的完整评分回写共用缓存：之后点同一部片的其它源
     * （标题带后缀、年份写错）直接复用同一份，不再各查各的、各显各的。
     */
    fun remember(name: String?, altName: String?, year: Int, result: Result) {
        if (name.isNullOrBlank() || result.badges.isEmpty()) return
        val apiKey = KV.get(KVKeys.MDBLIST_API_KEY, "").trim()
        val key = cacheKey(name, altName, year, apiKey)
        val old = mergeResults(
            readComplete(name, altName, apiKey),
            mergeResults(readPersisted(key)?.result, cache[key] ?: empty),
        ).takeIf { !it.isEmpty }
        val merged = mergeResults(old, result)
        cache[key] = merged
        writePersisted(key, merged, apiKey)
        writeComplete(name, altName, merged, apiKey)
    }

    private fun writePersisted(key: String, result: Result, apiKey: String) {
        if (!persistable(result, apiKey)) return
        try {
            // 落盘只增不减：刷新只查到一部分时不覆盖已存的完整结果
            val merged = mergeResults(readPersisted(key)?.result, result)
            KV.put(
                PERSIST_PREFIX + key.hashCode(),
                gson.toJson(Persisted(System.currentTimeMillis(), merged, key)),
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
            // 不完整且已过对应来源的重试间隔时当未缓存，触发重新查询补缺
            return if (isIncomplete(hit, apiKey) && retryDue(key, hit, apiKey)) null else hit
        }
        // 内存没有就读落盘缓存，先显示上次查到的
        readPersisted(key)?.takeIf { persistable(it.result, apiKey) }
            ?.result?.also { cache[key] = it }?.let { return it }
        // 本源标题/年份变体没查过，但同名完整评分已查到：直接复用同一份
        return readComplete(name, altName, apiKey)?.also { cache[key] = it }
    }

    /**
     * 只为显示读缓存：不完整且重试到期也照样返回已有的，
     * 详情页种子用这个，避免已显示的徽章因重试到期被清掉再等刷新。
     * 是否触发重新查询由调用方照常走 lookup/自己的刷新链路。
     */
    fun cachedForDisplay(name: String?, altName: String?, year: Int): Result? {
        if (name.isNullOrBlank()) return empty
        val apiKey = KV.get(KVKeys.MDBLIST_API_KEY, "").trim()
        val key = cacheKey(name, altName, year, apiKey)
        val merged = mergeResults(
            readComplete(name, altName, apiKey),
            mergeResults(readPersisted(key)?.result, cache[key] ?: empty),
        )
        return merged.takeIf { !it.isEmpty }
    }

    /** 评分是否够用：核心齐全，或 MDBList 来源已有 3 个以上（缺的，多半是该片本无此来源）。
     *  只剩 TMDB 保底/单个来源不算够用，还要补查。 */
    private fun isSufficient(result: Result): Boolean {
        val mdbLabels = result.badges
            .filter { it.label != "豆瓣" && !(result.tmdbFallback && it.label == "TMDB") }
            .map { it.label }.toSet()
        // 分级缺失不算够用：旧缓存只有 IMDb/TMDB/豆瓣时允许补查一次
        // （MDBList parental 或 TMDB certification 兜底），补到后 7 天零请求。
        // 豆瓣缺失同样不算够用：旧版只看 MDB 来源+分级，缺豆瓣的结果被
        // 当够用锁 7 天，首页/完整索引永远补不上豆瓣（用户反馈好多片没豆瓣）。
        return mdbLabels.size >= 3 && !result.ageRating.isNullOrEmpty() &&
            result.badges.any { it.label == "豆瓣" }
    }

    /**
     * 看过的影片评分是否在 7 天有效期内且够用：是则详情/首页直接用缓存零请求，
     * 不再每次打开重新加载浪费网络与 MDBList 额度。过期或缺来源才补查。
     */
    fun hasFreshRating(name: String?, altName: String?, year: Int): Boolean {
        if (name.isNullOrBlank()) return false
        val apiKey = KV.get(KVKeys.MDBLIST_API_KEY, "").trim()
        if (apiKey.isEmpty()) return false
        val key = cacheKey(name, altName, year, apiKey)
        val now = System.currentTimeMillis()
        val persisted = readPersisted(key)
        if (persisted != null && now - persisted.at <= PERSIST_TTL_MS &&
            isSufficient(mergeResults(readComplete(name, altName, apiKey), persisted.result))
        ) return true
        // 完整索引在有效期内且够用同样零请求（标题变体/年份写错复用同一份）
        val complete = readComplete(name, altName, apiKey)
        return complete != null && isSufficient(complete)
    }

    /** 查评分：先看缓存，没缓存才发请求。失败/超时返回已有缓存，不抛异常。 */
    suspend fun lookup(name: String?, altName: String?, year: Int): Result {
        if (name.isNullOrBlank()) return empty
        val apiKey = KV.get(KVKeys.MDBLIST_API_KEY, "").trim()
        val key = cacheKey(name, altName, year, apiKey)
        cache[key]?.takeIf { !(isIncomplete(it, apiKey) && retryDue(key, it, apiKey)) }
            ?.let { return it }
        // 有落盘缓存先返回显示。够用的评分 7 天有效期内零请求直接用；
        // 不够用（缺来源）且超过 6 小时才后台补查缺的来源，不全量重查。
        readPersisted(key)?.takeIf { persistable(it.result, apiKey) }?.let { persisted ->
            val merged = mergeResults(readComplete(name, altName, apiKey), persisted.result)
            cache[key] = merged
            // 缺豆瓣时 5 分钟后就允许补查（豆瓣自身负缓存 60 秒防风控），
            // 其他缺失仍 6 小时后台补，不整包频繁重查烧额度
            // 不够用（只有 TMDB/缺豆瓣/缺分级/缺核心来源）时不要只后台刷新就返回旧的：
            // 首页拿到旧结果就标记已查、整会话不再更新，后台补到的全套永远显示不出来
            // （用户反馈首页只有 TMDB、人家全套的根因）。超过 60 秒就等补查完成再返回，
            // MDBList 负缓存/熔断、豆瓣 60 秒负缓存会挡住连环请求，不烧额度。
            if (!isSufficient(merged) &&
                System.currentTimeMillis() - persisted.at > INCOMPLETE_RETRY_MS
            ) {
                val refreshing = inFlight.computeIfAbsent(key) {
                    scope.async { fetch(name, altName, year, apiKey, key) }
                }
                refreshing.invokeOnCompletion { inFlight.remove(key, refreshing) }
                return mergeResults(merged, refreshing.await())
            }
            return merged
        }
        readComplete(name, altName, apiKey)?.let { complete ->
            cache[key] = complete
            // 完整索引不够用时等补查完成再返回，同上，避免首页拿到部分结果锁死整会话
            if (!isSufficient(complete)) {
                val refreshing = inFlight.computeIfAbsent(key) {
                    scope.async { fetch(name, altName, year, apiKey, key) }
                }
                refreshing.invokeOnCompletion { inFlight.remove(key, refreshing) }
                return mergeResults(complete, refreshing.await())
            }
            return complete
        }
        val deferred = inFlight.computeIfAbsent(key) {
            scope.async { fetch(name, altName, year, apiKey, key) }
        }
        deferred.invokeOnCompletion { inFlight.remove(key, deferred) }
        return deferred.await()
    }

    /** 按来源拆重试间隔：MDBList 核心缺失 60 秒（受其负缓存/熔断约束不真烧额度），
     *  只缺豆瓣 5 分钟，只缺分级/logo/简介拉长到 6 小时，不再整包 60 秒重跑。 */
    private fun retryIntervalMs(result: Result, apiKey: String): Long {
        val mdbMissing = apiKey.isNotEmpty() && result.badges.none {
            it.label != "豆瓣" && !(result.tmdbFallback && it.label == "TMDB")
        }
        if (mdbMissing) return INCOMPLETE_RETRY_MS
        // 分级缺失 5 分钟补查（TMDB certification/MDB parental），别等 6 小时
        if (result.ageRating.isNullOrEmpty()) return DOUBAN_RETRY_MS
        if (result.badges.none { it.label == "豆瓣" }) return DOUBAN_RETRY_MS
        return SLOW_RETRY_MS
    }

    private const val DOUBAN_RETRY_MS = 5L * 60 * 1000
    private const val SLOW_RETRY_MS = 6L * 60 * 60 * 1000

    private suspend fun fetch(
        name: String,
        altName: String?,
        year: Int,
        apiKey: String,
        key: String,
    ): Result {
        // 按来源补缺：上次结果不完整来重试时，已齐的来源直接复用不再发请求，
        // 只补缺的那路（MDBList 齐了只补豆瓣、豆瓣有了只补 MDBList 等）。
        // 上次已完整时这是 6 小时后台刷新，整包重查拿新数据，不复用。
        // 上次结果无论完整与否都留作合并底：完整结果 6 小时后台刷新时
        // 若这次失败/只查到一部分，合并后仍保留已显示的完整评分。
        val previousAll = mergeResults(
            readComplete(name, altName, apiKey),
            mergeResults(readPersisted(key)?.result, cache[key] ?: empty),
        ).takeIf { !it.isEmpty }
        val previous = previousAll?.takeIf { isIncomplete(it, apiKey) }
        val prevMdbRatings = previous?.badges
            ?.filter { it.label != "豆瓣" && !(previous.tmdbFallback && it.label == "TMDB") }
            .orEmpty()
        // MDB 部分已够用（来源≥3+有分级）就不再重发 MDBList，只补缺的豆瓣等；
        // 旧版要求核心全齐，缺 MC/爆米花时补豆瓣会连带整包重查烧额度
        val prevMdbComplete = previous != null && apiKey.isNotEmpty() &&
            prevMdbRatings.map { it.label }.toSet().size >= 3 &&
            previous.ageRating != null
        val prevDouban = previous?.badges?.firstOrNull { it.label == "豆瓣" }?.valueText
        val prevLogo = previous?.logoPath?.takeIf { it.isNotEmpty() }
        val prevOverview = previous?.overview?.takeIf { it.isNotBlank() }
        // 超时放宽到 25 秒配合容错网络层重试；全程异步，不阻塞首页看门狗
        val result = withTimeoutOrNull(25_000) {
            coroutineScope {
                // MDBList 与豆瓣各自独立，任一失败不影响另一个
                // MDBList 结果 + 命中条目自带 vote_average（保底徽章用，不多发请求）
                val mdbDeferred = async {
                    if (prevMdbComplete) {
                        Triple(
                            MdbListApi.Result(prevMdbRatings, previous?.ageRating),
                            null,
                            previous?.mediaType,
                        )
                    } else if (apiKey.isEmpty()) {
                        Triple(MdbListApi.Result(emptyList(), null), null, null)
                    } else {
                        try {
                            val hit = TmdbPoster.resolveHit(name, year, altName)
                            if (hit == null) {
                                Triple(MdbListApi.Result(emptyList(), null), null, null)
                            } else {
                                var byTmdb = MdbListApi.ratings(apiKey, hit.mediaType, hit.id)
                                // 媒体类型对不上（电影/剧集标反）时 MDBList 常只回一两枚或查无：
                                // 缺核心就换另一种类型再查一次合并，人家全套多半是这么补齐的
                                if (MdbListApi.missingCore(byTmdb)) {
                                    val altType = if (hit.mediaType == "tv") "movie" else "tv"
                                    byTmdb = MdbListApi.mergeResults(
                                        byTmdb, MdbListApi.ratings(apiKey, altType, hit.id),
                                    )
                                }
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
                        prevDouban ?: DoubanApi.rating(name, altName, year)
                    } catch (e: Exception) {
                        AppLog.e("RatingLookup", e)
                        null
                    }
                }
                // 艺术字 logo 与简介走 TMDB 现有缓存（resolveLogo/resolveDetail 内部带缓存，
                // TMDB 没开时返回空），与评分同节奏并行查，不阻塞首页加载
                val logoDeferred = async {
                    try {
                        prevLogo ?: TmdbPoster.resolveLogo(name, year, altName)
                            .takeIf { it.isNotEmpty() }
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
                var douban = doubanDeferred.await()
                val logoPath = logoDeferred.await()
                val detail = detailDeferred.await()
                // 源标题变体查不到豆瓣时，用 TMDB 标准中文名/原名再试一轮：
                // 豆瓣条目名与 TMDB 中文名基本一致，这是其他壳子豆瓣覆盖高的关键
                if (douban == null && !detail?.title.isNullOrBlank() &&
                    TmdbApi.normalizeForMatch(detail?.title) != TmdbApi.normalizeForMatch(name)
                ) {
                    douban = try {
                        DoubanApi.rating(detail?.title.orEmpty(), detail?.originalTitle, year)
                    } catch (e: Exception) {
                        AppLog.e("RatingLookup", e)
                        null
                    }
                }
                val overview = detail?.overview?.takeIf { it.isNotBlank() } ?: prevOverview
                // MDBList 查不到/无 TMDB 项时，用 TMDB 详情分保底出 TMDB 徽章
                // （2026 新片 MDBList 常无数据、豆瓣也可能没有，至少有这一枚）；
                // MDBList 有 TMDB 时以 MDBList 为准，不重复。
                val fallbackBadge = if (mdb.ratings.none { it.label == "TMDB" }) {
                    tmdbBadge(detail?.rating ?: hitVote)
                        ?: previous?.takeIf { it.tmdbFallback }?.badges
                            ?.firstOrNull { it.label == "TMDB" }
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
                Result(
                    badges,
                    // 分级：MDBList parental 优先，缺失用 TMDB certification 兜底
                    mdb.ageRating ?: detail?.certification?.takeIf { it.isNotBlank() }
                        ?: previous?.ageRating,
                    logoPath,
                    overview,
                    fallbackBadge != null,
                    hitMediaType ?: previous?.mediaType,
                )
            }
        }
        // 超时不缓存新结果，下次停稳还能重试；已有评分原样保留不闪没
        if (result == null) return previousAll ?: empty
        // 只增不减：这次查到的覆盖同来源，缺的来源保留上次的
        val merged = mergeResults(previousAll, result)
        if (cache.size > 256) {
            cache.clear()
            incompleteAt.clear()
        }
        cache[key] = merged
        writePersisted(key, merged, apiKey)
        writeComplete(name, altName, merged, apiKey)
        if (isIncomplete(merged, apiKey)) incompleteAt[key] = System.currentTimeMillis()
        else incompleteAt.remove(key)
        return merged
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
            result.ageRating.isNullOrEmpty() || // 无 MDB key 时 TMDB 分级也能补
            // 只有豆瓣 + TMDB 保底徽章仍算不完整：MDBList 其他评分没查到，
            // 60 秒后重试，网络恢复后 IMDb/烂番茄等还能补上
            (apiKey.isNotEmpty() && result.badges.none {
                it.label != "豆瓣" && !(result.tmdbFallback && it.label == "TMDB")
            })

    private fun retryDue(key: String, result: Result, apiKey: String): Boolean {
        val at = incompleteAt[key] ?: return true
        return System.currentTimeMillis() - at > retryIntervalMs(result, apiKey)
    }

    private const val INCOMPLETE_RETRY_MS = 60_000L
}
