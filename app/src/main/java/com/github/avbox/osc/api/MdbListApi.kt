package com.github.avbox.osc.api

import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.net.Http
import com.github.avbox.osc.util.net.HttpException
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * MDBList 官方榜单客户端。
 *
 * 接口：GET https://api.mdblist.com/lists/official/popular/items
 * 鉴权：apikey 查询参数（用户在设置里自己填，代码里不内置任何 key）。
 * 返回：{ "movies": [...], "shows": [...], "pagination": {...} }，
 * 条目含 id / rank / title / imdb_id / ids.tmdb / mediatype / release_year，
 * append_to_response=poster 时带海报字段（字段形态不完全确定，解析做宽容兜底）。
 */
object MdbListApi {

    private const val POPULAR_ITEMS_URL =
        "https://api.mdblist.com/lists/official/popular/items"
    private const val HTTP_SUCCESS_MIN = 200
    private const val HTTP_SUCCESS_MAX = 299
    private const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/w500"

    /**
     * 拉官方热门榜单并转成首页卡片用的 Movie.Video。
     * sourceKey 故意留空：首页卡片点击分发会把无源卡片走“按片名搜索”，
     * 这样点榜单片子就是用当前源搜片名，而不是进一个不存在的详情。
     * note 放 "#排名"，卡片右上角角标会直接显示。
     */
    suspend fun popularChart(apiKey: String, limit: Int = 30): List<Movie.Video> {
        val response = Http.getRaw(POPULAR_ITEMS_URL) {
            params("apikey", apiKey.trim())
            params("limit", limit.toString())
            params("append_to_response", "poster")
        }
        val text = String(response.body, Charsets.UTF_8)
        if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
            AppLog.i("echo-mdblist http code=${response.code} body=${text.take(180)}")
            throw HttpException(response.code)
        }
        val videos = parseChart(text)
        if (videos.isEmpty()) {
            AppLog.i("echo-mdblist empty body=${text.take(180)}")
        }
        return videos
    }

    internal fun parseChart(json: String): List<Movie.Video> {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            AppLog.e("MdbListApi", e)
            return emptyList()
        }
        val items = ArrayList<JsonObject>()
        collectItems(root, items)
        val videos = items.mapNotNull { parseItem(it) }
        // 有 rank 的按 rank 排；没 rank 的保持接口原顺序排在后面。
        return videos.sortedWith(
            compareBy<Movie.Video> { rankOf(it) ?: Int.MAX_VALUE }
        )
    }

    private fun collectItems(element: JsonElement?, out: MutableList<JsonObject>) {
        when {
            element == null || element.isJsonNull -> Unit
            element.isJsonArray -> element.asJsonArray.forEach { collectItems(it, out) }
            element.isJsonObject -> {
                val obj = element.asJsonObject
                var found = false
                for (key in listOf("movies", "shows", "items", "results", "data", "list")) {
                    val child = obj.get(key)
                    if (child != null && child.isJsonArray) {
                        found = true
                        collectItems(child, out)
                    }
                }
                if (!found && (obj.has("title") || obj.has("name"))) {
                    out.add(obj)
                }
            }
        }
    }

    private fun parseItem(item: JsonObject): Movie.Video? {
        val title = item.stringOrNull("title")
            ?: item.stringOrNull("name")
            ?: return null
        val mediaType = item.stringOrNull("mediatype")
            ?: item.stringOrNull("media_type")
            ?: item.stringOrNull("type")
            ?: "movie"
        val tmdbId = item.objOrNull("ids")?.intOrNull("tmdb")
            ?: item.intOrNull("tmdb_id")
            ?: item.intOrNull("id")
        val rank = item.intOrNull("rank")
        val year = item.intOrNull("release_year")
            ?: item.intOrNull("year")
            ?: item.stringOrNull("released")?.take(4)?.toIntOrNull()
            ?: item.stringOrNull("release_date")?.take(4)?.toIntOrNull()
            ?: 0
        return Movie.Video().apply {
            id = "mdblist:$mediaType:${tmdbId?.toString() ?: title}"
            name = title
            en = title
            pic = posterUrl(item)
            this.year = year
            note = rank?.let { "#$it" }
            type = mediaType
            des = item.stringOrNull("description") ?: item.stringOrNull("overview")
            sourceKey = null
        }
    }

    private fun rankOf(video: Movie.Video): Int? =
        video.note?.removePrefix("#")?.toIntOrNull()

    private fun posterUrl(item: JsonObject): String? {
        for (key in listOf("poster", "poster_url", "poster_path", "image", "image_url", "backdrop")) {
            val value = item.get(key) ?: continue
            val raw = when {
                value.isJsonPrimitive -> value.asString
                value.isJsonObject -> {
                    val obj = value.asJsonObject
                    obj.stringOrNull("url") ?: obj.stringOrNull("path")
                        ?: obj.stringOrNull("poster") ?: obj.stringOrNull("poster_path")
                }
                else -> null
            }?.takeIf { it.isNotBlank() && it != "null" } ?: continue
            return when {
                raw.startsWith("http://") || raw.startsWith("https://") -> raw
                raw.startsWith("/") -> TMDB_IMAGE_BASE + raw
                else -> raw
            }
        }
        return null
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString
            ?.takeIf { it.isNotBlank() && it != "null" }

    private fun JsonObject.intOrNull(key: String): Int? {
        val value = get(key)?.takeIf { it.isJsonPrimitive } ?: return null
        return if (value.asJsonPrimitive.isNumber) {
            value.asInt
        } else {
            value.asString.toIntOrNull()
        }
    }

    private fun JsonObject.objOrNull(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

}
