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

    /** ratings 为评分徽章数据，ageRating 为年龄分级（如 "18+"、"PG-13"），拿不到为 null。 */
    data class Result(val ratings: List<Rating>, val ageRating: String?)

    private const val BASE_URL = "https://api.mdblist.com/tmdb"

    // 落盘缓存：开 VPN 查过一次后，不开 VPN 也能先显示缓存（7 天过期）
    private const val CACHE_PREFIX = "cache_mdblist_"
    private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private val gson = Gson()

    private data class CachedResult(val at: Long, val ratings: List<Rating>, val ageRating: String?)

    /** 同步读落盘缓存（未过期才返回），给界面先显示、再后台刷新。 */
    fun cachedRatings(mediaType: String, tmdbId: Int): Result? {
        if (tmdbId <= 0) return null
        return try {
            val raw = KV.get<String>(CACHE_PREFIX + segment(mediaType) + "_" + tmdbId) ?: return null
            val cached = gson.fromJson(raw, CachedResult::class.java) ?: return null
            if (System.currentTimeMillis() - cached.at > CACHE_TTL_MS) null
            else Result(cached.ratings.orEmpty(), cached.ageRating)
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            null
        }
    }

    private fun segment(mediaType: String): String =
        if (mediaType == "tv" || mediaType == "show") "show" else "movie"

    private fun storeCache(mediaType: String, tmdbId: Int, result: Result) {
        try {
            val cached = CachedResult(System.currentTimeMillis(), result.ratings, result.ageRating)
            KV.put(CACHE_PREFIX + segment(mediaType) + "_" + tmdbId, gson.toJson(cached))
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
        }
    }

    /**
     * 按 TMDB id 查评分。mediaType 接受 TMDB 的 "movie"/"tv"，
     * 内部转 MDBList 的 "movie"/"show"。失败/无数据返回空列表，不抛异常。
     */
    suspend fun ratings(apiKey: String, mediaType: String, tmdbId: Int): Result {
        if (apiKey.isBlank() || tmdbId <= 0) return Result(emptyList(), null)
        val segment = segment(mediaType)
        return try {
            // 走评分容错网络层：DoH 解析 + 15 秒超时 + 失败重试
            val response = RatingHttp.getRaw("$BASE_URL/$segment/$tmdbId") {
                params("apikey", apiKey.trim())
                // 同一次请求顺带拿年龄分级，不多发请求
                params("append_to_response", "parental")
            }
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in 200..299) {
                AppLog.i("echo-mdblist ratings http code=${response.code}")
                // 请求失败先用落盘缓存兜底，没有缓存才返回空
                return cachedRatings(mediaType, tmdbId) ?: Result(emptyList(), null)
            }
            val result = Result(parseRatings(text), parseAgeRating(text))
            if (result.ratings.isNotEmpty() || result.ageRating != null) {
                storeCache(mediaType, tmdbId, result)
            }
            result
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            cachedRatings(mediaType, tmdbId) ?: Result(emptyList(), null)
        }
    }


    /**
     * 按 IMDb id 兜底查评分（TMDB id 查不到时用）。
     * 走 MDBList 旧接口 mdblist.com/api/?apikey=&i=tt...，返回结构与新接口
     * 同为 ratings 数组，解析复用；接口不支持/查不到时静默返回空，不影响原链路。
     */
    suspend fun ratingsByImdb(apiKey: String, imdbId: String): Result {
        if (apiKey.isBlank() || !imdbId.startsWith("tt")) return Result(emptyList(), null)
        return try {
            val response = RatingHttp.getRaw("https://mdblist.com/api/") {
                params("apikey", apiKey.trim())
                params("i", imdbId)
            }
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in 200..299) {
                AppLog.i("echo-mdblist imdb http code=${response.code}")
                return Result(emptyList(), null)
            }
            Result(parseRatings(text), parseAgeRating(text))
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            Result(emptyList(), null)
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
                "tomatoes", "rotten", "rottentomatoes", "rt" ->
                    Rating("烂番茄", percentText(value))
                "popcorn", "tomatoesaudience", "audience" ->
                    Rating("爆米花", percentText(value))
                "metacritic", "meta" -> Rating("MC", value.toInt().toString())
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
        val parental = root.asJsonObject.get("parental")
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val age = parental.get("age")?.takeIf { it.isJsonPrimitive } ?: return null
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

    private fun percentText(value: Double): String =
        if (value <= 10.0) "${(value * 10).toInt()}%" else "${value.toInt()}%"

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
