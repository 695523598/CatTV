package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.net.RatingHttp
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * MDBList 评分客户端（详情页用）。
 *
 * 接口：GET https://api.mdblist.com/tmdb/{movie|show}/{tmdb_id}?apikey=<用户自己填的 key>
 * 鉴权：apikey 查询参数（用户在设置里自己填，代码里不内置任何 key，key 不进日志）。
 * 返回含 ratings 数组：[{source, value, score, votes, url}]，
 * source 常见值：imdb（0-10）、tmdb（0-100）、trakt（0-100）、
 * tomatoes（烂番茄影评人 0-100）、popcorn/tomatoesaudience
 * （爆米花/烂番茄观众 0-100）、metacritic（0-100）、letterboxd（0-5）。
 * value 可能是数字或字符串，缺失为 null。豆瓣不在 MDBList 里，由 DoubanApi 单独查。
 *
 * 额度保护（R1/R3/R17）：新鲜缓存 6 小时直用；失败按分类负缓存
 * （查无此片 12 小时、额度用完到 UTC 午夜重置点、key 无效到换 key、
 * 网络失败 10 分钟、其他 HTTP 30 分钟）；全局熔断读最近一次错误，
 * key 无效/额度用完/刚断网时所有片都不再发请求；同一片并发只发一份，
 * 全局并发上限 2。负缓存与状态都绑 key 哈希，换 key 自动清掉重查。
 * 注意：只有豆瓣+TMDB 保底不算 MDBList 有数据，不会被这里误判完整锁死；
 * 上层 60 秒重试语义保留，但重试时会被负缓存/熔断挡住不真发请求。
 *
 * 代理：用户可在配置管理 → TMDB 填 MDBList 代理地址（选填，未填直连
 * api.mdblist.com），所有请求把基地址换成所填代理，路径与 apikey 不变；
 * 代码不内置任何公共代理。负缓存/熔断/状态绑 key+代理，换代理自动清状态重查。
 * 代理会看到 apikey，设置页已提示只填自己信得过的代理。
 * 无代理直连走 RatingHttp：国内 DoH（阿里/腾讯）+系统 DNS 合并解析，
 * 连接类失败清 DNS 缓存换顺序重试一次；失败细分 DNS/超时/被重置给界面提示。
 */
object MdbListApi {

    data class Rating(val label: String, val valueText: String)

    /** ratings 为评分徽章数据，ageRating 为年龄分级（如 "18+"、"PG-13"），拿不到为 null。
     *  error 为失败分类（ERR_*），成功/有数据时为 null，供界面给明确提示而不是静默缺分。 */
    data class Result(val ratings: List<Rating>, val ageRating: String?, val error: String? = null)

    const val ERR_NO_KEY = "no_key"
    const val ERR_INVALID_KEY = "invalid_key"
    const val ERR_RATE_LIMIT = "rate_limit"
    const val ERR_NOT_FOUND = "not_found"
    const val ERR_NETWORK = "network"
    const val ERR_HTTP = "http"
    /** 填了代理但代理返回 5xx/407（代理本身的问题，与 key 无效区分提示）。 */
    const val ERR_PROXY = "proxy"
    /** 走代理的网络失败细分：代理域名解析失败/连接超时/连接被重置，
     *  界面分别提示，方便定位是代理域名被拦还是地址填错。 */
    const val ERR_PROXY_DNS = "proxy_dns"
    const val ERR_PROXY_TIMEOUT = "proxy_timeout"
    const val ERR_PROXY_RESET = "proxy_reset"
    /** 直连失败细分（RatingHttp.classify）：DNS 解析失败/连接超时/连接被重置，
     *  界面分别给大白话建议；负缓存/熔断待遇同 ERR_NETWORK。 */
    const val ERR_DNS = "dns"
    const val ERR_TIMEOUT = "timeout"
    const val ERR_RESET = "reset"

    /** 异常归类：直连与走代理都按失败类型细分（代理版带 proxy_ 前缀）。 */
    private fun networkError(e: Exception): String {
        val proxy = usingProxy()
        return when (RatingHttp.classify(e)) {
            RatingHttp.FailureKind.DNS -> if (proxy) ERR_PROXY_DNS else ERR_DNS
            RatingHttp.FailureKind.TIMEOUT -> if (proxy) ERR_PROXY_TIMEOUT else ERR_TIMEOUT
            RatingHttp.FailureKind.RESET, RatingHttp.FailureKind.TLS ->
                if (proxy) ERR_PROXY_RESET else ERR_RESET
            RatingHttp.FailureKind.OTHER -> if (proxy) ERR_PROXY else ERR_NETWORK
        }
    }


    // 落盘缓存：开 VPN 查过一次后，不开 VPN 也能先显示缓存（7 天过期）
    private const val CACHE_PREFIX = "cache_mdblist_"
    private const val NEGATIVE_PREFIX = "cache_mdblist_neg_"
    private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
    // 缓存新鲜期：6 小时内有缓存直接用、不再发请求。免费额度 1000 次/天，
    // 首页轮播+详情反复查同一部片若每次都请求，额度很快烧光（官方允许本地缓存至 7 天）。
    private const val CACHE_FRESH_MS = 6L * 60 * 60 * 1000
    // 负缓存时长（按错误分类）：查无此片的片短期内不会突然有数据；
    // 网络失败只退避一小会儿，恢复后能尽快补上。
    private const val NEGATIVE_NOT_FOUND_MS = 12L * 60 * 60 * 1000
    private const val NEGATIVE_NETWORK_MS = 10L * 60 * 1000
    private const val NEGATIVE_HTTP_MS = 30L * 60 * 1000
    // 全局熔断退避：刚断网/服务端报错时，5 分钟内所有片都不再试
    private const val CIRCUIT_NETWORK_MS = 5L * 60 * 1000
    private const val LAST_ERROR_KEY = "mdblist_last_error"
    private const val LAST_REMAINING_KEY = "mdblist_rate_remaining"
    private const val LAST_REQUEST_KEY = "mdblist_last_request"
    private const val KEY_HASH_KEY = "mdblist_key_hash"
    private val gson = Gson()

    // 独立作用域跑请求：调用方取消（滑走/超时）不影响去重共享的那一份
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<Result>>()
    private val semaphore = Semaphore(2)
    private val keyStateLock = Any()

    private data class CachedResult(val at: Long, val ratings: List<Rating>, val ageRating: String?)

    /**
     * 状态绑定哈希 = key + 当前代理基地址：换 key 或换代理都视为新配置，
     * 旧负缓存/熔断/额度状态自动失效。key 原文不落盘、不进日志。
     */
    private fun keyHash(apiKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((apiKey.trim() + "|" + proxyBase()).toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * 规范化用户填的代理基地址：去空白与尾斜杠、缺 scheme 自动补 https://、
     * 误粘了 /tmdb 或 /imdb 结尾的完整接口地址时剥掉，免得路径拼成双份。
     * 空串回空串（表示直连默认）。
     */
    fun normalizeProxyBase(raw: String): String {
        var value = raw.trim().trimEnd('/')
        if (value.isEmpty()) return ""
        if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) {
            value = "https://$value"
        }
        for (suffix in listOf("/tmdb", "/imdb")) {
            if (value.endsWith(suffix, true)) {
                value = value.dropLast(suffix.length).trimEnd('/')
                break
            }
        }
        return value
    }

    /** 代理地址是否像个能用的基地址（有 scheme 且主机名非空），设置页校验用。 */
    fun isValidProxyBase(raw: String): Boolean {
        val value = normalizeProxyBase(raw)
        if (value.isEmpty()) return true
        val host = value.substringAfter("://").substringBefore('/').substringBefore(':')
        return host.isNotBlank() && !host.contains(' ') &&
            (host.contains('.') || host == "localhost")
    }

    /** 当前生效基地址：填了代理用代理，没填直连 api.mdblist.com。 */
    fun proxyBase(): String =
        normalizeProxyBase(KV.get(KVKeys.MDBLIST_API_BASE, ""))
            .ifEmpty { KVKeys.MDBLIST_API_BASE_DEFAULT }

    /** 是否在走用户填的代理（错误提示区分「连不上代理」用）。 */
    fun usingProxy(): Boolean = proxyBase() != KVKeys.MDBLIST_API_BASE_DEFAULT

    /**
     * 代理地址变化后清掉旧配置的负缓存与状态（错误/额度），新代理立刻能查。
     * 实际清理走 noteApiKeyChanged 的哈希比对（哈希含代理），这里只是语义入口。
     */
    fun noteProxyChanged(apiKey: String) = noteApiKeyChanged(apiKey)

    /**
     * key 变化时清掉旧 key 的负缓存与状态（错误/额度），新 key 立刻能重查，
     * 不被旧 key 的「无效/额度用完」熔断挡住。设置页改 key 与每次请求前都走这里。
     */
    fun noteApiKeyChanged(apiKey: String) {
        synchronized(keyStateLock) {
            try {
                val hash = keyHash(apiKey)
                val stored = KV.get<String>(KEY_HASH_KEY)
                if (stored == hash) return
                if (stored != null) {
                    for (key in KV.keys(NEGATIVE_PREFIX)) KV.delete(key)
                    KV.delete(LAST_ERROR_KEY)
                    KV.delete(LAST_REMAINING_KEY)
                    KV.delete(LAST_REQUEST_KEY)
                }
                KV.put(KEY_HASH_KEY, hash)
            } catch (e: Exception) {
                AppLog.e("MdbListApi", e)
            }
        }
    }

    private fun readCached(cacheKey: String): CachedResult? = try {
        val raw = KV.get<String>(cacheKey) ?: return null
        val cached = gson.fromJson(raw, CachedResult::class.java) ?: return null
        if (System.currentTimeMillis() - cached.at > CACHE_TTL_MS) {
            // 过期顺手删，KV 不只涨不清理
            try {
                KV.delete(cacheKey)
            } catch (e: Exception) {
                AppLog.e("MdbListApi", e)
            }
            null
        } else {
            cached
        }
    } catch (e: Exception) {
        AppLog.e("MdbListApi", e)
        null
    }

    /** 同步读落盘缓存（未过期才返回），给界面先显示、再后台刷新。 */
    fun cachedRatings(mediaType: String, tmdbId: Int): Result? {
        if (tmdbId <= 0) return null
        val cached = readCached(CACHE_PREFIX + segment(mediaType) + "_" + tmdbId) ?: return null
        return Result(cached.ratings.orEmpty(), cached.ageRating)
    }

    private fun isFresh(cached: CachedResult): Boolean =
        (cached.ratings.orEmpty().isNotEmpty() || cached.ageRating != null) &&
            System.currentTimeMillis() - cached.at <= CACHE_FRESH_MS

    /**
     * 最近一次 MDBList 请求的失败分类与时间（设置页状态提示用），成功后清除。
     * 状态绑 key 哈希：换了 key 还没发过请求时返回 null，不显示旧 key 的错误。
     * 旧格式（无哈希）兼容读，但只在没记录过 key 哈希时认。
     */
    fun lastErrorFor(apiKey: String): Pair<String, Long>? {
        val raw = KV.get<String>(LAST_ERROR_KEY)?.takeIf { it.isNotBlank() } ?: return null
        val parts = raw.split("|")
        val at = parts.getOrNull(1)?.toLongOrNull() ?: return null
        val hash = parts.getOrNull(2)
        if (hash != null && hash != keyHash(apiKey)) return null
        return parts[0] to at
    }

    /** 兼容旧调用：不绑 key 读最近错误。 */
    fun lastError(): Pair<String, Long>? {
        val raw = KV.get<String>(LAST_ERROR_KEY)?.takeIf { it.isNotBlank() } ?: return null
        val parts = raw.split("|")
        val at = parts.getOrNull(1)?.toLongOrNull() ?: return null
        return parts[0] to at
    }

    /**
     * 最近一次响应头里的剩余额度（X-RateLimit-Remaining），没有为 null。
     * 绑 key 哈希且跨 UTC 日失效：昨天的剩余数今天不显示，免得误导。
     */
    fun lastRemaining(apiKey: String): Int? {
        val raw = KV.get<String>(LAST_REMAINING_KEY)?.takeIf { it.isNotBlank() } ?: return null
        val parts = raw.split("|")
        val value = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val at = parts.getOrNull(1)?.toLongOrNull() ?: return value // 旧格式无时间戳，照旧显示
        val hash = parts.getOrNull(2)
        if (hash != null && hash != keyHash(apiKey)) return null
        if (utcDayStart(at) != utcDayStart(System.currentTimeMillis())) return null
        return value
    }

    /** 兼容旧调用：不绑 key 读剩余额度。 */
    fun lastRemaining(): Int? =
        KV.get<String>(LAST_REMAINING_KEY)?.split("|")?.getOrNull(0)?.toIntOrNull()

    /** 最近一次 MDBList 请求时间（绑 key 哈希），设置页显示「上次请求」用。 */
    fun lastRequestAt(apiKey: String): Long? {
        val raw = KV.get<String>(LAST_REQUEST_KEY)?.takeIf { it.isNotBlank() } ?: return null
        val parts = raw.split("|")
        val at = parts.getOrNull(0)?.toLongOrNull() ?: return null
        val hash = parts.getOrNull(1)
        if (hash != null && hash != keyHash(apiKey)) return null
        return at
    }

    private fun recordOutcome(error: String?, remaining: String?, apiKey: String) {
        try {
            val now = System.currentTimeMillis()
            val hash = keyHash(apiKey)
            if (error == null) KV.put(LAST_ERROR_KEY, "")
            else KV.put(LAST_ERROR_KEY, error + "|" + now + "|" + hash)
            if (!remaining.isNullOrBlank()) {
                KV.put(LAST_REMAINING_KEY, remaining + "|" + now + "|" + hash)
            }
            KV.put(LAST_REQUEST_KEY, now.toString() + "|" + hash)
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
        }
    }

    private fun errorForCode(code: Int): String = when (code) {
        401, 403 -> ERR_INVALID_KEY
        429 -> ERR_RATE_LIMIT
        404 -> ERR_NOT_FOUND
        else -> ERR_HTTP
    }

    private fun segment(mediaType: String): String =
        if (mediaType == "tv" || mediaType == "show") "show" else "movie"

    private fun storeCache(cacheKey: String, result: Result) {
        try {
            val cached = CachedResult(System.currentTimeMillis(), result.ratings, result.ageRating)
            KV.put(cacheKey, gson.toJson(cached))
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
        }
    }

    private fun utcDayStart(at: Long): Long = at - Math.floorMod(at, 24L * 60 * 60 * 1000)

    /** 额度重置点：下一个 UTC 午夜（北京时间早上 8 点）。 */
    private fun nextUtcMidnight(at: Long): Long = utcDayStart(at) + 24L * 60 * 60 * 1000

    /** 该错误分类的负缓存到期时间；key 无效到换 key 为止（绑哈希，换 key 自动失效）。 */
    private fun negativeUntil(error: String, now: Long): Long = when (error) {
        ERR_NOT_FOUND -> now + NEGATIVE_NOT_FOUND_MS
        ERR_RATE_LIMIT -> nextUtcMidnight(now)
        ERR_INVALID_KEY -> Long.MAX_VALUE
        ERR_NETWORK, ERR_PROXY, ERR_PROXY_DNS, ERR_PROXY_TIMEOUT, ERR_PROXY_RESET,
            ERR_DNS, ERR_TIMEOUT, ERR_RESET -> now + NEGATIVE_NETWORK_MS
        else -> now + NEGATIVE_HTTP_MS
    }

    private fun writeNegative(cacheKey: String, error: String, apiKey: String) {
        try {
            val until = negativeUntil(error, System.currentTimeMillis())
            KV.put(
                NEGATIVE_PREFIX + cacheKey.removePrefix(CACHE_PREFIX),
                error + "|" + until + "|" + keyHash(apiKey),
            )
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
        }
    }

    /** 负缓存还有效时返回其错误分类（供提示），过期/换 key 顺手删掉返回 null。 */
    private fun readNegative(cacheKey: String, apiKey: String): String? {
        val negKey = NEGATIVE_PREFIX + cacheKey.removePrefix(CACHE_PREFIX)
        val raw = try {
            KV.get<String>(negKey)
        } catch (e: Exception) {
            null
        } ?: return null
        val parts = raw.split("|")
        val until = parts.getOrNull(1)?.toLongOrNull()
        val hash = parts.getOrNull(2)
        if (until == null || hash != keyHash(apiKey) || System.currentTimeMillis() >= until) {
            try {
                KV.delete(negKey)
            } catch (e: Exception) {
                AppLog.e("MdbListApi", e)
            }
            return null
        }
        return parts[0]
    }

    private fun clearNegative(cacheKey: String) {
        try {
            KV.delete(NEGATIVE_PREFIX + cacheKey.removePrefix(CACHE_PREFIX))
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
        }
    }

    /**
     * 全局熔断：读最近一次错误，key 无效（到换 key）、额度用完（到重置点）、
     * 刚断网/服务端报错（5 分钟）时，所有片都不再发请求，直接回该分类。
     * 查无此片是单片问题，不熔断全局。
     */
    private fun circuitError(apiKey: String): String? {
        val (error, at) = lastErrorFor(apiKey) ?: return null
        val now = System.currentTimeMillis()
        return when (error) {
            ERR_INVALID_KEY -> error
            ERR_RATE_LIMIT -> if (now < nextUtcMidnight(at)) error else null
            ERR_NETWORK, ERR_HTTP, ERR_PROXY, ERR_PROXY_DNS, ERR_PROXY_TIMEOUT, ERR_PROXY_RESET,
                ERR_DNS, ERR_TIMEOUT, ERR_RESET ->
                if (now - at < CIRCUIT_NETWORK_MS) error else null
            else -> null
        }
    }

    /**
     * 发一次 MDBList 请求。先带 append_to_response=parental 拿分级（官方现行用法）；
     * 若服务端以 400/422 拒绝该参数，自动去掉 parental 重发一次，
     * 保证分级参数出问题时 ratings 不被连带拖没。鉴权/超限类错误不重试（重试也没用）。
     */
    private suspend fun fetch(url: String, apiKey: String): Result {
        // 走代理优先纯系统 DNS（与浏览器一致、吃 VPN 路由），失败 RatingHttp 换 DoH 路重试；
        // 直连保持 DoH 优先绕本地污染。实测朋友浏览器能开 workers.dev 代理、App 连不上，
        // 就是旧版代理域名两路都退化系统 DNS 且直连路混 DoH 地址绕 VPN 的问题。
        val preferSystemDns = usingProxy()
        var response = RatingHttp.getRaw(url, preferSystemDns = preferSystemDns) {
            params("apikey", apiKey.trim())
            params("append_to_response", "parental")
        }
        if (response.code == 400 || response.code == 422) {
            AppLog.i("echo-mdblist parental rejected code=${response.code}, retry without")
            response = RatingHttp.getRaw(url, preferSystemDns = preferSystemDns) {
                params("apikey", apiKey.trim())
            }
        }
        val remaining = runCatching { response.headers["X-RateLimit-Remaining"] }.getOrNull()
        if (response.code !in 200..299) {
            // 走代理时 5xx/407 多半是代理本身的问题，与 key 无效/额度分开提示；
            // 401/403/429/404 仍按 MDBList 语义（代理透传的真实结果）
            val error = if (usingProxy() && (response.code >= 500 || response.code == 407)) {
                ERR_PROXY
            } else {
                errorForCode(response.code)
            }
            AppLog.i("echo-mdblist http code=${response.code} error=$error")
            recordOutcome(error, remaining, apiKey)
            return Result(emptyList(), null, error)
        }
        recordOutcome(null, remaining, apiKey)
        val text = String(response.body, Charsets.UTF_8)
        return Result(parseRatings(text), parseAgeRating(text))
    }

    /**
     * 真发请求并落盘/记负缓存。进信号量后复查新鲜缓存、负缓存与熔断：
     * 排队期间别的片刚把额度烧完/key 被判无效时，这一份不再发。
     */
    private suspend fun fetchAndStore(
        cacheKey: String,
        url: String,
        apiKey: String,
        fallback: Result?,
    ): Result {
        readCached(cacheKey)?.takeIf { isFresh(it) }?.let {
            return Result(it.ratings.orEmpty(), it.ageRating)
        }
        readNegative(cacheKey, apiKey)?.let { return fallback ?: Result(emptyList(), null, it) }
        circuitError(apiKey)?.let { return fallback ?: Result(emptyList(), null, it) }
        return try {
            val result = fetch(url, apiKey)
            when {
                result.error != null -> {
                    writeNegative(cacheKey, result.error, apiKey)
                    fallback ?: result
                }
                result.ratings.isEmpty() && result.ageRating == null -> {
                    // 200 但没数据 = MDBList 里没这部片：记负缓存并明确回 not_found，
                    // 界面能提示「先显示 TMDB+豆瓣」，不再每进一次详情重发两路请求
                    writeNegative(cacheKey, ERR_NOT_FOUND, apiKey)
                    fallback ?: Result(emptyList(), null, ERR_NOT_FOUND)
                }
                else -> {
                    storeCache(cacheKey, result)
                    clearNegative(cacheKey)
                    result
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            val error = networkError(e)
            recordOutcome(error, null, apiKey)
            writeNegative(cacheKey, error, apiKey)
            fallback ?: Result(emptyList(), null, error)
        }
    }

    /** 同一片并发只发一份（详情/首页/播放同时查也只烧一次额度）。 */
    private suspend fun deduped(key: String, block: suspend () -> Result): Result {
        val deferred = inFlight.computeIfAbsent(key) {
            scope.async { semaphore.withPermit { block() } }
        }
        deferred.invokeOnCompletion { inFlight.remove(key, deferred) }
        return deferred.await()
    }

    /** 发请求前的快速拦截：新鲜缓存直用，负缓存/熔断直接回分类不发请求。 */
    private fun precheck(cacheKey: String, apiKey: String, fallback: Result?): Result? {
        readCached(cacheKey)?.takeIf { isFresh(it) }?.let {
            return Result(it.ratings.orEmpty(), it.ageRating)
        }
        readNegative(cacheKey, apiKey)?.let { return fallback ?: Result(emptyList(), null, it) }
        circuitError(apiKey)?.let { return fallback ?: Result(emptyList(), null, it) }
        return null
    }

    /**
     * 按 TMDB id 查评分。mediaType 接受 TMDB 的 "movie"/"tv"，
     * 内部转 MDBList 的 "movie"/"show"。失败/无数据返回空列表，不抛异常。
     */
    suspend fun ratings(apiKey: String, mediaType: String, tmdbId: Int): Result {
        if (tmdbId <= 0) return Result(emptyList(), null)
        if (apiKey.isBlank()) return Result(emptyList(), null, ERR_NO_KEY)
        noteApiKeyChanged(apiKey)
        val cacheKey = CACHE_PREFIX + segment(mediaType) + "_" + tmdbId
        val fallback = cachedRatings(mediaType, tmdbId)
        precheck(cacheKey, apiKey, fallback)?.let { return it }
        return deduped("tmdb|" + segment(mediaType) + "|" + tmdbId + "|" + keyHash(apiKey)) {
            fetchAndStore(cacheKey, "${proxyBase()}/tmdb/${segment(mediaType)}/$tmdbId", apiKey, fallback)
        }
    }


    /**
     * 按 IMDb id 兜底查评分（TMDB id 查不到时用）。
     * 走现行接口 api.mdblist.com/imdb/{movie|show}/{tt id}，返回结构与 TMDB 查询
     * 同为 ratings 数组，解析复用；查不到时返回带 error 分类的空结果，不影响原链路。
     * 与 TMDB 路共用负缓存/熔断：TMDB 路刚判 key 无效/额度用完时，兜底路不再发。
     */
    suspend fun ratingsByImdb(apiKey: String, imdbId: String, mediaType: String = "movie"): Result {
        if (!imdbId.startsWith("tt")) return Result(emptyList(), null)
        if (apiKey.isBlank()) return Result(emptyList(), null, ERR_NO_KEY)
        noteApiKeyChanged(apiKey)
        val cacheKey = CACHE_PREFIX + "imdb_" + segment(mediaType) + "_" + imdbId
        val fallback = readCached(cacheKey)?.let { Result(it.ratings.orEmpty(), it.ageRating) }
        precheck(cacheKey, apiKey, fallback)?.let { return it }
        return deduped("imdb|" + segment(mediaType) + "|" + imdbId + "|" + keyHash(apiKey)) {
            fetchAndStore(
                cacheKey,
                "${proxyBase()}/imdb/${segment(mediaType)}/$imdbId",
                apiKey,
                fallback,
            )
        }
    }

    /**
     * 设置页测试 key：拿一部确定有数据的片真发一次（耗 1 次额度，界面已注明），
     * 绕过负缓存/熔断/新鲜缓存；成功说明 key 可用并清掉旧负缓存，
     * 失败按分类回给界面显示。key 不进日志。
     */
    suspend fun testKey(apiKey: String): Result {
        if (apiKey.isBlank()) return Result(emptyList(), null, ERR_NO_KEY)
        noteApiKeyChanged(apiKey)
        return try {
            val result = semaphore.withPermit { fetch("${proxyBase()}/tmdb/movie/550", apiKey) }
            if (result.error == null) {
                synchronized(keyStateLock) {
                    try {
                        for (key in KV.keys(NEGATIVE_PREFIX)) KV.delete(key)
                    } catch (e: Exception) {
                        AppLog.e("MdbListApi", e)
                    }
                }
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            val error = networkError(e)
            recordOutcome(error, null, apiKey)
            Result(emptyList(), null, error)
        }
    }

    internal fun parseRatings(json: String): List<Rating> {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            return emptyList()
        }
        val array = when {
            root.isJsonObject -> root.asJsonObject.get("ratings")
                ?.takeIf { it.isJsonArray }?.asJsonArray
            root.isJsonArray -> root.asJsonArray
            else -> null
        } ?: return emptyList()
        val byLabel = LinkedHashMap<String, Rating>()
        for (element in array) {
            if (!element.isJsonObject) continue
            val item = element.asJsonObject
            val source = item.stringOrNull("source")?.lowercase(Locale.US) ?: continue
            val value = item.doubleOrNull("value") ?: item.doubleOrNull("score") ?: continue
            if (value <= 0.0 || value.isNaN() || value.isInfinite()) continue
            val rating = when (source) {
                "imdb" -> Rating("IMDb", oneDecimal(foldImdbToTen(value)))
                // MDBList 的 tmdb/trakt 定死 0-100 量程（实测回 79.0 这类），
                // 低分 8 就是 0.8，不能当 0-10 的 8.0 显示
                "tmdb" -> Rating("TMDB", oneDecimal((value / 10.0).coerceIn(0.0, 10.0)))
                "trakt" -> Rating("Trakt", oneDecimal((value / 10.0).coerceIn(0.0, 10.0)))
                "tomatoes", "rotten", "rottentomatoes", "rt", "rotten_tomatoes" ->
                    Rating("烂番茄", percentText(value))
                "popcorn", "tomatoesaudience", "audience", "rottentomatoesaudience",
                "tomatoes_audience", "rt_audience" ->
                    Rating("爆米花", percentText(value))
                "metacritic", "meta" -> Rating("MC", mcText(value))
                // Letterboxd 参考图没有，不显示；未知来源打日志攒实证再补别名（不含 key）
                else -> {
                    if (source != "letterboxd") {
                        AppLog.i("echo-mdblist unknown source=$source")
                    }
                    continue
                }
            }
            byLabel.putIfAbsent(rating.label, rating)
        }
        val order = listOf("IMDb", "TMDB", "Trakt", "烂番茄", "爆米花", "MC")
        return byLabel.values.sortedBy { order.indexOf(it.label) }
    }

    /** parental.age 形如 18 / "18+" / "PG-13" / "TV-MA"，统一成徽章文字。 */
    internal fun parseAgeRating(json: String): String? {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            return null
        }
        if (!root.isJsonObject) return null
        val obj = root.asJsonObject
        // parental 可能是对象或数组（数组逐个试，第一个可能是空壳）；
        // age 也可能叫 rating/certification，或直接挂在根上 age_rating，逐个兜底别漏分级
        val parentalObjects = obj.get("parental")?.let { element ->
            when {
                element.isJsonObject -> listOf(element.asJsonObject)
                element.isJsonArray -> element.asJsonArray
                    .filter { it.isJsonObject }.map { it.asJsonObject }
                else -> emptyList()
            }
        }.orEmpty()
        val candidates = buildList {
            for (parental in parentalObjects) {
                for (key in listOf("age", "rating", "certification")) {
                    parental.get(key)?.takeIf { it.isJsonPrimitive }?.let { add(it) }
                }
            }
            for (key in listOf("age_rating", "certification")) {
                obj.get(key)?.takeIf { it.isJsonPrimitive }?.let { add(it) }
            }
        }
        // 未分级词表归一为无分级（界面显示「未分级」而不是橙色 NR 块），
        // age=0 也不提前返回，继续试下一个候选字段
        val unrated = setOf("NR", "N/R", "UNRATED", "NOT RATED", "NOTRATED", "N/A", "NA", "NONE", "UNKNOWN", "0", "0+")
        for (age in candidates) {
            val text = if (age.asJsonPrimitive.isNumber) {
                val n = age.asInt
                if (n <= 0) continue
                "$n+"
            } else {
                age.asString.trim().takeIf { it.isNotEmpty() && it != "null" } ?: continue
            }
            val normalized = text.uppercase(Locale.US)
            if (normalized in unrated) continue
            return normalized
        }
        return null
    }

    // IMDb 定死 0-10；偶见 0-100 形态（>10）才折算，结果 clamp 到 0-10
    private fun foldImdbToTen(value: Double): Double =
        (if (value > 10.0) value / 10.0 else value).coerceIn(0.0, 10.0)

    // 烂番茄/爆米花定死 0-100：真 1% 就显示 1%，不能把 ≤1 当 0-1 小数放大成 100%
    private fun percentText(value: Double): String =
        "${Math.round(value.coerceIn(0.0, 100.0))}%"

    // MC 同样 0-100 原样显示并 clamp，低分片 8 分不能折成 80
    private fun mcText(value: Double): String =
        Math.round(value.coerceIn(0.0, 100.0)).toString()

    /** 全套核心来源标签，缺哪个就值得用 IMDb id 兜底补查一次。 */
    val CORE_LABELS = listOf("IMDb", "TMDB", "Trakt", "烂番茄", "爆米花", "MC")

    // Trakt 已于 2026-09 切断 MDBList 数据源，Trakt 分大概率长期缺失；
    // 若把 Trakt 算进「缺核心」，每部片都会多发一次 IMDb 兜底请求白烧额度。
    // Trakt 有数据仍显示，只是不作为兜底/重试的触发条件。
    private val REQUIRED_LABELS = listOf("IMDb", "TMDB", "烂番茄", "爆米花", "MC")

    fun missingCore(result: Result): Boolean =
        REQUIRED_LABELS.any { label -> result.ratings.none { it.label == label } }

    /** 还缺的核心来源标签（提示小字点名缺什么用，不含 Trakt）。 */
    fun missingLabels(result: Result): List<String> =
        REQUIRED_LABELS.filter { label -> result.ratings.none { it.label == label } }

    /** 合并两次查询：primary 为准，secondary 只补 primary 缺的来源与分级。 */
    fun mergeResults(primary: Result, secondary: Result): Result {
        val byLabel = LinkedHashMap<String, Rating>()
        primary.ratings.forEach { byLabel[it.label] = it }
        secondary.ratings.forEach { byLabel.putIfAbsent(it.label, it) }
        val ratings = byLabel.values.sortedBy { CORE_LABELS.indexOf(it.label) }
        return Result(
            ratings,
            primary.ageRating ?: secondary.ageRating,
            if (ratings.isEmpty()) primary.error ?: secondary.error else null,
        )
    }

    private fun oneDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value)

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString
            ?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonObject.doubleOrNull(key: String): Double? {
        val value = get(key)?.takeIf { it.isJsonPrimitive } ?: return null
        return if (value.asJsonPrimitive.isNumber) value.asDouble
        else value.asString.toDoubleOrNull()
    }
}
