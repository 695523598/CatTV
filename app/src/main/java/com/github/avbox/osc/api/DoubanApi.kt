package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.net.RatingHttp
import com.google.gson.JsonParser
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 豆瓣评分（详情页用），无 key、无第三方 apikey。
 *
 * 两步，都是豆瓣网页端自己的接口（2026-12-29 实测可用）：
 * 1. GET https://movie.douban.com/j/subject_suggest?q=片名
 *    返回 [{id, title, sub_title, year, episode, type}]，没有评分。
 * 2. GET https://movie.douban.com/j/subject_abstract?subject_id=id
 *    返回 {subject: {rate: "9.7", release_year: "1994", ...}}。
 *
 * 匹配从严：标题规范化后与片名（或别名）完全一致，且年份相等
 * （详情页没年份时要求同名结果只有一个），对不上宁可不显示，避免串片。
 * 结果按片名+年份内存缓存（含查不到），避免重复请求触发豆瓣风控。
 * 任何失败（风控要求登录、超时、解析不了）都返回 null 静默不显示。
 */
object DoubanApi {

    private const val SUGGEST_URL = "https://movie.douban.com/j/subject_suggest"
    private const val ABSTRACT_URL = "https://movie.douban.com/j/subject_abstract"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0 Mobile Safari/537.36"

    // 内存负缓存只留 60 秒：网络失败/风控不能把「查不到」锁死，稍后可重试
    private val negativeAt = ConcurrentHashMap<String, Long>()

    // 落盘缓存（7 天）：开 VPN 查过一次后，不开 VPN 也能先显示
    private const val CACHE_PREFIX = "cache_douban_"
    private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val NEGATIVE_TTL_MS = 60_000L

    /** 同步读落盘缓存（未过期才返回），给界面先显示、再后台刷新。 */
    fun cachedRating(name: String, year: Int): String? {
        return try {
            val raw = KV.get<String>(CACHE_PREFIX + normalize(name) + "|" + year) ?: return null
            val parts = raw.split("|", limit = 2)
            if (parts.size != 2) return null
            val at = parts[0].toLongOrNull() ?: return null
            if (System.currentTimeMillis() - at > CACHE_TTL_MS) null
            else parts[1].takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            AppLog.e("DoubanApi", e)
            null
        }
    }

    /** 返回形如 "8.7" 的豆瓣评分，查不到/失败返回 null。不抛异常。 */
    suspend fun rating(name: String, altName: String?, year: Int): String? {
        val cacheKey = "${normalize(name)}|$year"
        val negative = negativeAt[cacheKey]
        if (negative != null && System.currentTimeMillis() - negative < NEGATIVE_TTL_MS) {
            return cachedRating(name, year)
        }
        val result = try {
            lookup(name, year) ?: altName?.takeIf { it.isNotBlank() && it != name }
                ?.let { lookup(it, year) }
        } catch (e: Exception) {
            AppLog.e("DoubanApi", e)
            null
        }
        if (result != null) {
            negativeAt.remove(cacheKey)
            try {
                KV.put(CACHE_PREFIX + cacheKey, System.currentTimeMillis().toString() + "|" + result)
            } catch (e: Exception) {
                AppLog.e("DoubanApi", e)
            }
            return result
        }
        // 失败只记 60 秒负缓存，并用落盘缓存兜底显示
        negativeAt[cacheKey] = System.currentTimeMillis()
        return cachedRating(name, year)
    }

    private suspend fun lookup(query: String, year: Int): String? {
        val suggest = getText(SUGGEST_URL, "q" to query) ?: return null
        val id = pickSubjectId(suggest, query, year) ?: return null
        val abstract = getText(ABSTRACT_URL, "subject_id" to id) ?: return null
        return parseRate(abstract)
    }

    private suspend fun getText(url: String, param: Pair<String, String>): String? {
        // 走评分容错网络层：DoH 解析 + 15 秒超时 + 失败重试
        val response = RatingHttp.getRaw(url) {
            params(param.first, param.second)
            headers("User-Agent", USER_AGENT)
            headers("Referer", "https://movie.douban.com/")
        }
        if (response.code !in 200..299) {
            AppLog.i("echo-douban http code=${response.code}")
            return null
        }
        return String(response.body, Charsets.UTF_8)
    }

    /**
     * 从 suggest 结果里挑条目：标题（或副标题）规范化后与查询完全一致，
     * 且年份相等；详情页年份未知（<=0）时只接受同名结果恰好一个。
     */
    internal fun pickSubjectId(json: String, query: String, year: Int): String? {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            return null // 风控时返回的是 HTML 登录提示，不是 JSON
        }
        if (!root.isJsonArray) return null
        val wanted = normalize(query)
        val matches = root.asJsonArray.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val title = item.get("title")?.takeIf { it.isJsonPrimitive }?.asString
            val subTitle = item.get("sub_title")?.takeIf { it.isJsonPrimitive }?.asString
            if (normalize(title.orEmpty()) != wanted &&
                normalize(subTitle.orEmpty()) != wanted
            ) {
                return@mapNotNull null
            }
            val id = item.get("id")?.takeIf { it.isJsonPrimitive }?.asString
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val itemYear = item.get("year")?.takeIf { it.isJsonPrimitive }?.asString
                ?.toIntOrNull() ?: 0
            id to itemYear
        }
        return if (year > 0) {
            matches.firstOrNull { it.second == year }?.first
        } else {
            matches.singleOrNull()?.first
        }
    }

    internal fun parseRate(json: String): String? {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            return null
        }
        if (!root.isJsonObject) return null
        val subject = root.asJsonObject.get("subject")
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val rate = subject.get("rate")?.takeIf { it.isJsonPrimitive }?.asString
            ?.toDoubleOrNull() ?: return null
        if (rate <= 0.0) return null
        return String.format(Locale.US, "%.1f", rate)
    }

    /** 去掉空格和常见标点、转小写，便于标题比对（如“流浪地球 2”与“流浪地球2”）。 */
    internal fun normalize(title: String): String =
        title.lowercase(Locale.US).filter { it.isLetterOrDigit() }
}
