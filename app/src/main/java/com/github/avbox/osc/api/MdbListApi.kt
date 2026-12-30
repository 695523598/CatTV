package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.net.RatingHttp
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Locale

/**
 * MDBList 评分客户端（详情页用）。
 *
 * 接口：GET https://api.mdblist.com/tmdb/{movie|show}/{tmdb_id}?apikey=...
 * 鉴权：apikey 查询参数（用户在设置里自己填，代码里不内置任何 key）。
 * 返回含 ratings 数组：[{source, value, score, votes, url}]，
 * source 常见值：imdb（0-10）、tmdb（0-10）、trakt（0-10 或 0-100）、
 * tomatoes（烂番茄影评人 0-100）、popcorn/tomatoesaudience
 * （爆米花/烂番茄观众 0-100）、metacritic（0-100）、letterboxd（0-5）。
 * value 可能是数字或字符串，缺失为 null。豆瓣不在 MDBList 里，由 DoubanApi 单独查。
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

    private const val BASE_URL = "https://api.mdblist.com/tmdb"

    // 落盘缓存：开 VPN 查过一次后，不开 VPN 也能先显示缓存（7 天过期）
    private const val CACHE_PREFIX = "cache_mdblist_"
    private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
    // 缓存新鲜期：6 小时内有缓存直接用、不再发请求。免费额度 1000 次/天，
    // 首页轮播+详情反复查同一部片若每次都请求，额度很快烧光（官方允许本地缓存至 7 天）。
    private const val CACHE_FRESH_MS = 6L * 60 * 60 * 1000
    private const val LAST_ERROR_KEY = "mdblist_last_error"
    private const val LAST_REMAINING_KEY = "mdblist_rate_remaining"
    private val gson = Gson()

    private data class CachedResult(val at: Long, val ratings: List<Rating>, val ageRating: String?)

    private fun readCached(cacheKey: String): CachedResult? = try {
        val raw = KV.get<String>(cacheKey) ?: return null
        val cached = gson.fromJson(raw, CachedResult::class.java) ?: return null
        if (System.currentTimeMillis() - cached.at > CACHE_TTL_MS) null else cached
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

    /** 最近一次 MDBList 请求的失败分类与时间（设置页状态提示用），成功后清除。 */
    fun lastError(): Pair<String, Long>? {
        val raw = KV.get<String>(LAST_ERROR_KEY) ?: return null
        val parts = raw.split("|")
        val at = parts.getOrNull(1)?.toLongOrNull() ?: return null
        return parts[0] to at
    }

    /** 最近一次响应头里的剩余额度（X-RateLimit-Remaining），没有为 null。 */
    fun lastRemaining(): Int? = KV.get<String>(LAST_REMAINING_KEY)?.toIntOrNull()

    private fun recordOutcome(error: String?, remaining: String?) {
        try {
            if (error == null) KV.put(LAST_ERROR_KEY, "")
            else KV.put(LAST_ERROR_KEY, error + "|" + System.currentTimeMillis())
            if (!remaining.isNullOrBlank()) KV.put(LAST_REMAINING_KEY, remaining)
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

    /**
     * 发一次 MDBList 请求。先带 append_to_response=parental 拿分级（官方现行用法）；
     * 若服务端以 400/422 拒绝该参数，自动去掉 parental 重发一次，
     * 保证分级参数出问题时 ratings 不被连带拖没。鉴权/超限类错误不重试（重试也没用）。
     */
    private suspend fun fetch(url: String, apiKey: String): Result {
        var response = RatingHttp.getRaw(url) {
            params("apikey", apiKey.trim())
            params("append_to_response", "parental")
        }
        if (response.code == 400 || response.code == 422) {
            AppLog.i("echo-mdblist parental rejected code=${response.code}, retry without")
            response = RatingHttp.getRaw(url) { params("apikey", apiKey.trim()) }
        }
        val remaining = runCatching { response.headers["X-RateLimit-Remaining"] }.getOrNull()
        if (response.code !in 200..299) {
            val error = errorForCode(response.code)
            AppLog.i("echo-mdblist http code=${response.code} error=$error")
            recordOutcome(error, remaining)
            return Result(emptyList(), null, error)
        }
        recordOutcome(null, remaining)
        val text = String(response.body, Charsets.UTF_8)
        return Result(parseRatings(text), parseAgeRating(text))
    }

    /**
     * 按 TMDB id 查评分。mediaType 接受 TMDB 的 "movie"/"tv"，
     * 内部转 MDBList 的 "movie"/"show"。失败/无数据返回空列表，不抛异常。
     */
    suspend fun ratings(apiKey: String, mediaType: String, tmdbId: Int): Result {
        if (tmdbId <= 0) return Result(emptyList(), null)
        if (apiKey.isBlank()) return Result(emptyList(), null, ERR_NO_KEY)
        val cacheKey = CACHE_PREFIX + segment(mediaType) + "_" + tmdbId
        // 新鲜缓存直接用，省额度；过期才请求，失败再用旧缓存兜底显示
        readCached(cacheKey)?.takeIf {
            it.ratings.orEmpty().isNotEmpty() &&
                System.currentTimeMillis() - it.at <= CACHE_FRESH_MS
        }?.let { return Result(it.ratings.orEmpty(), it.ageRating) }
        return try {
            val result = fetch("$BASE_URL/${segment(mediaType)}/$tmdbId", apiKey)
            if (result.error != null) {
                cachedRatings(mediaType, tmdbId) ?: result
            } else {
                if (result.ratings.isNotEmpty() || result.ageRating != null) {
                    storeCache(cacheKey, result)
                }
                result
            }
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            recordOutcome(ERR_NETWORK, null)
            cachedRatings(mediaType, tmdbId) ?: Result(emptyList(), null, ERR_NETWORK)
        }
    }


    /**
     * 按 IMDb id 兜底查评分（TMDB id 查不到时用）。
     * 走现行接口 api.mdblist.com/imdb/{movie|show}/{tt id}，返回结构与 TMDB 查询
     * 同为 ratings 数组，解析复用；查不到时返回带 error 分类的空结果，不影响原链路。
     */
    suspend fun ratingsByImdb(apiKey: String, imdbId: String, mediaType: String = "movie"): Result {
        if (!imdbId.startsWith("tt")) return Result(emptyList(), null)
        if (apiKey.isBlank()) return Result(emptyList(), null, ERR_NO_KEY)
        val cacheKey = CACHE_PREFIX + "imdb_" + segment(mediaType) + "_" + imdbId
        readCached(cacheKey)?.takeIf {
            it.ratings.orEmpty().isNotEmpty() &&
                System.currentTimeMillis() - it.at <= CACHE_FRESH_MS
        }?.let { return Result(it.ratings.orEmpty(), it.ageRating) }
        return try {
            // 现行接口与 TMDB 查询同构：api.mdblist.com/imdb/{movie|show}/{tt id}
            // （旧 mdblist.com/api/?i= 已非文档接口，兜底一直查不到，改走现行路径）
            val result = fetch("https://api.mdblist.com/imdb/${segment(mediaType)}/$imdbId", apiKey)
            if (result.error == null &&
                (result.ratings.isNotEmpty() || result.ageRating != null)
            ) {
                storeCache(cacheKey, result)
            }
            if (result.error != null) {
                readCached(cacheKey)?.let { Result(it.ratings.orEmpty(), it.ageRating) } ?: result
            } else {
                result
            }
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            recordOutcome(ERR_NETWORK, null)
            readCached(cacheKey)?.let { Result(it.ratings.orEmpty(), it.ageRating) }
                ?: Result(emptyList(), null, ERR_NETWORK)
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
            if (value <= 0.0) continue
            val rating = when (source) {
                "imdb" -> Rating("IMDb", oneDecimal(foldToTen(value)))
                "tmdb" -> Rating("TMDB", oneDecimal(foldToTen(value)))
                "trakt" -> Rating("Trakt", oneDecimal(foldToTen(value)))
                "tomatoes", "rotten", "rottentomatoes", "rt", "rotten_tomatoes" ->
                    Rating("烂番茄", percentText(value))
                "popcorn", "tomatoesaudience", "audience", "rottentomatoesaudience",
                "tomatoes_audience", "rt_audience" ->
                    Rating("爆米花", percentText(value))
                "metacritic", "meta" -> Rating("MC", mcText(value))
                // Letterboxd 参考图没有，不显示
                else -> continue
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
        // parental 可能是对象或数组；age 也可能叫 rating/certification，
        // 或直接挂在根上 age_rating，逐个兜底别漏分级
        val parental = obj.get("parental")?.let { element ->
            when {
                element.isJsonObject -> element.asJsonObject
                element.isJsonArray -> element.asJsonArray
                    .firstOrNull { it.isJsonObject }?.asJsonObject
                else -> null
            }
        }
        val age = listOf("age", "rating", "certification").firstNotNullOfOrNull { key ->
            parental?.get(key)?.takeIf { it.isJsonPrimitive }
        } ?: listOf("age_rating", "certification").firstNotNullOfOrNull { key ->
            obj.get(key)?.takeIf { it.isJsonPrimitive }
        } ?: return null
        val text = if (age.asJsonPrimitive.isNumber) {
            val n = age.asInt
            if (n <= 0) return null
            "$n+"
        } else {
            age.asString.trim().takeIf { it.isNotEmpty() && it != "null" } ?: return null
        }
        return text.uppercase(Locale.US)
    }

    // MDBList 的 tmdb/trakt 实际回 0-100（如 79.0），折成 0-10 一位小数（7.9）
    private fun foldToTen(value: Double): Double = if (value > 10.0) value / 10.0 else value

    // 烂番茄/爆米花官方归一化 0-100（8 就是 8%，不能按 0-10 折成 80%）；
    // 仅 0-1 小数形态才放大，其余原样取整
    private fun percentText(value: Double): String =
        if (value <= 1.0) "${Math.round(value * 100)}%" else "${Math.round(value)}%"

    // MC 同样 0-100 原样显示，低分片 8 分不能折成 80
    private fun mcText(value: Double): String = Math.round(value).toString()

    /** 全套核心来源标签，缺哪个就值得用 IMDb id 兜底补查一次。 */
    val CORE_LABELS = listOf("IMDb", "TMDB", "Trakt", "烂番茄", "爆米花", "MC")

    // Trakt 已于 2026-09 切断 MDBList 数据源，Trakt 分大概率长期缺失；
    // 若把 Trakt 算进「缺核心」，每部片都会多发一次 IMDb 兜底请求白烧额度。
    // Trakt 有数据仍显示，只是不作为兜底/重试的触发条件。
    private val REQUIRED_LABELS = listOf("IMDb", "TMDB", "烂番茄", "爆米花", "MC")

    fun missingCore(result: Result): Boolean =
        REQUIRED_LABELS.any { label -> result.ratings.none { it.label == label } }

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
