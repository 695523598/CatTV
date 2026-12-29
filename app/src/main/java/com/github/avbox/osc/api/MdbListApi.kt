package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.net.Http
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Locale

/**
 * MDBList 评分客户端（详情页用）。
 *
 * 接口：GET https://api.mdblist.com/tmdb/{movie|show}/{tmdb_id}?apikey=...
 * 鉴权：apikey 查询参数（用户在设置里自己填，代码里不内置任何 key）。
 * 返回含 ratings 数组：[{source, value, score, votes, url}]，
 * source 常见值：tomatoes（烂番茄影评人 0-100）、popcorn/tomatoesaudience
 * （烂番茄观众 0-100）、imdb（0-10）、metacritic（0-100）、
 * tmdb（0-10）、letterboxd（0-5）。value 可能是数字或字符串，缺失为 null。
 */
object MdbListApi {

    data class Rating(val label: String, val valueText: String)

    private const val BASE_URL = "https://api.mdblist.com/tmdb"

    /**
     * 按 TMDB id 查评分。mediaType 接受 TMDB 的 "movie"/"tv"，
     * 内部转 MDBList 的 "movie"/"show"。失败/无数据返回空列表，不抛异常。
     */
    suspend fun ratings(apiKey: String, mediaType: String, tmdbId: Int): List<Rating> {
        if (apiKey.isBlank() || tmdbId <= 0) return emptyList()
        val segment = if (mediaType == "tv" || mediaType == "show") "show" else "movie"
        return try {
            val response = Http.getRaw("$BASE_URL/$segment/$tmdbId") {
                params("apikey", apiKey.trim())
            }
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in 200..299) {
                AppLog.i("echo-mdblist ratings http code=${response.code}")
                return emptyList()
            }
            parseRatings(text)
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            emptyList()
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
                "tomatoes", "rotten", "rottentomatoes", "rt" ->
                    Rating("烂番茄", percentText(value))
                "popcorn", "tomatoesaudience", "audience" ->
                    Rating("烂番茄观众", percentText(value))
                "imdb" -> Rating("IMDb", oneDecimal(value))
                "metacritic", "meta" -> Rating("Metacritic", value.toInt().toString())
                "tmdb" -> Rating("TMDB", oneDecimal(value))
                "letterboxd" -> Rating("Letterboxd", oneDecimal(value))
                else -> continue
            }
            byLabel.putIfAbsent(rating.label, rating)
        }
        val order = listOf("烂番茄", "烂番茄观众", "IMDb", "Metacritic", "TMDB", "Letterboxd")
        return byLabel.values.sortedBy { order.indexOf(it.label) }
    }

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
