package com.github.avbox.osc.util.parser

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.DefaultConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * JSON 解析接口返回的统一宽容解析:单选 type1 与超级解析并行共用同一份,
 * 避免同一接口单选能播、超级解析丢 header/parse 的时好时坏。
 * 容忍:JSONP 包裹/BOM/尾随分号、data 包裹(对象/数组/字符串)、url 数组、
 * header/headers(对象/JSON 字符串/字符串数组)、user-agent/ua、referer/referrer、
 * parse 标志(数字/字符串/布尔)、video://、协议相对与相对地址(按解析接口域名补全)。
 */
object JsonParseUtil {

    @JvmStatic
    fun parse(input: String?, json: String?, endpoint: String?): JSONObject? {
        val text = stripWrapper(json) ?: plainTextResult(input, json, endpoint)
            ?: return null
        val root = try {
            JSONObject(text)
        } catch (th: Throwable) {
            AppLog.d("JsonParseUtil", "parse result not json: " + th.message)
            return plainTextResult(input, json, endpoint)
        }
        // 老牌壳子容错:data/result/info/video 多层包裹,data 还可能是 JSON 字符串
        val nested = ArrayList<JSONObject>()
        for (key in listOf("data", "result", "info", "video")) {
            root.optJSONObject(key)?.let { nested.add(it) }
            root.optJSONArray(key)?.let { arr ->
                if (arr.length() > 0) arr.optJSONObject(0)?.let { nested.add(it) }
            }
            val asText = root.optString(key, "")
            if (asText.startsWith("{")) {
                try { nested.add(JSONObject(asText)) } catch (ignored: Throwable) {}
            }
        }
        val data = nested.firstOrNull()
        val layers = nested + root

        var url = ""
        for (layer in layers) {
            for (key in URL_KEYS) {
                url = urlValue(layer.opt(key))
                if (url.isNotEmpty()) break
            }
            if (url.isNotEmpty()) break
        }
        if (url.isEmpty()) url = deepUrl(root, 0)
        if (url.isEmpty()) {
            val msg = layers.firstNotNullOfOrNull {
                it.optString("msg", "").takeIf { m -> m.isNotEmpty() }
                    ?: it.optString("message", "").takeIf { m -> m.isNotEmpty() }
            }
            if (msg != null) AppLog.i("echo-json-parse-no-url msg=" + msg)
            return null
        }

        var parse = false
        if (url.startsWith("video://")) {
            url = url.substring(8)
            parse = true
        }
        url = resolveUrl(url, endpoint, input)
        url = DefaultConfig.checkReplaceProxy(url)
        if (!url.startsWith("http") && !url.startsWith("data:application")) return null
        if (input != null && url == input &&
            (WebViewJs.isVip(url) || !WebViewJs.isVideoFormat(url))
        ) {
            return null
        }
        if (input != null && WebViewJs.isBlackVodUrl(input, url)) return null

        for (layer in layers) {
            for (key in listOf("parse", "is_parse", "need_parse", "jx")) {
                if (parseFlag(layer.opt(key))) parse = true
            }
        }

        val headers = JSONObject()
        // 顶层先、data 后(data 覆盖顶层),与旧单选实现顺序一致
        collectHeaders(root, headers)
        if (data != null) collectHeaders(data, headers)
        val ua = firstString(layers, "user-agent", "ua", "userAgent")
        if (ua.isNotEmpty()) headers.put("User-Agent", " " + ua)
        val referer = firstString(layers, "referer", "referrer")
        if (referer.isNotEmpty()) headers.put("Referer", " " + referer)
        val cookie = firstString(layers, "cookie", "cookies")
        if (cookie.isNotEmpty() && !headers.has("Cookie")) headers.put("Cookie", " " + cookie)
        if (input != null) WebViewJs.fixJsonVodHeader(headers, input, url)

        val result = JSONObject()
        result.put("header", headers)
        result.put("url", url)
        result.put("parse", if (parse) 1 else 0)
        val msg = firstString(layers, "msg", "message")
        if (msg.isNotEmpty()) result.put("msg", msg)
        return result
    }

    private fun stripWrapper(json: String?): String? {
        if (json == null) return null
        var text = json.trim { it <= ' ' || it == '\uFEFF' }
        if (text.isEmpty()) return null
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        text = text.substring(start, end + 1)
        return text
    }

    private val URL_KEYS = listOf(
        "url", "play_url", "playurl", "playUrl", "video_url", "videourl",
        "m3u8", "src", "link", "address"
    )

    private fun deepUrl(obj: JSONObject, depth: Int): String {
        if (depth > 3) return ""
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            when (val el = obj.opt(key)) {
                is JSONObject -> {
                    for (k in URL_KEYS) {
                        val v = urlValue(el.opt(k))
                        if (v.isNotEmpty()) return v
                    }
                    val v = deepUrl(el, depth + 1)
                    if (v.isNotEmpty()) return v
                }
                is JSONArray -> for (i in 0 until el.length()) {
                    val item = el.optJSONObject(i) ?: continue
                    val v = deepUrl(item, depth + 1)
                    if (v.isNotEmpty()) return v
                }
            }
        }
        return ""
    }

    /** 解析接口直接回纯文本/HTML 时,老牌壳子做法:正则捞第一个视频地址。 */
    private fun plainTextResult(input: String?, json: String?, endpoint: String?): JSONObject? {
        val raw = json?.replace("\\/", "/") ?: return null
        val m = Regex(
            "https?://[^\\s\"'<>]+?\\.(?:m3u8|mp4|mpd|flv|mkv|mov)(?:\\?[^\\s\"'<>]*)?",
            RegexOption.IGNORE_CASE
        ).find(raw) ?: return null
        var url = m.value
        url = resolveUrl(url, endpoint, input)
        url = DefaultConfig.checkReplaceProxy(url)
        if (input != null && WebViewJs.isBlackVodUrl(input, url)) return null
        val headers = JSONObject()
        if (input != null) WebViewJs.fixJsonVodHeader(headers, input, url)
        return JSONObject().put("header", headers).put("url", url).put("parse", 0)
    }

    private fun urlValue(el: Any?): String {
        return when (el) {
            is String -> {
                var v = el.trim { it <= ' ' }.trim('"', '\'').replace("\\/", "/")
                // url 是 base64 包裹时解一层
                if (!v.startsWith("http") && v.length > 24 &&
                    v.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' || it == '-' || it == '_' }
                ) {
                    try {
                        val decoded = String(
                            android.util.Base64.decode(v, android.util.Base64.DEFAULT),
                            Charsets.UTF_8
                        ).trim()
                        if (decoded.startsWith("http")) v = decoded
                    } catch (ignored: Throwable) {}
                }
                v
            }
            is JSONArray -> {
                for (i in 0 until el.length()) {
                    val v = urlValue(el.opt(i))
                    if (v.isNotEmpty()) return v
                }
                ""
            }
            is JSONObject -> urlValue(el.opt("url")).ifEmpty { urlValue(el.opt("src")) }
            is Number -> el.toString()
            else -> ""
        }
    }

    private fun parseFlag(el: Any?): Boolean {
        return when (el) {
            is Boolean -> el
            is Number -> el.toInt() == 1
            is String -> el.trim() == "1" || el.trim().equals("true", ignoreCase = true)
            else -> false
        }
    }

    private fun firstString(layers: List<JSONObject>, vararg keys: String): String {
        for (layer in layers) {
            for (key in keys) {
                val v = layer.optString(key, "").trim { it <= ' ' }
                if (v.isNotEmpty()) return v
            }
        }
        return ""
    }

    private fun collectHeaders(layer: JSONObject, out: JSONObject) {
        for (key in listOf("header", "headers")) {
            when (val el = layer.opt(key)) {
                is JSONObject -> {
                    val keys = el.keys()
                    while (keys.hasNext()) {
                        val name = keys.next()
                        val value = el.opt(name)
                        if (value != null && value !is JSONObject && value !is JSONArray) {
                            out.put(name, value.toString())
                        }
                    }
                }
                is String -> try {
                    collectHeaders(JSONObject().put("header", JSONObject(el)), out)
                } catch (th: Throwable) {
                    // header 是 "K: V\nK2: V2" 纯文本时逐行收
                    for (line in el.split("\n")) {
                        val idx = line.indexOf(':')
                        if (idx > 0) out.put(
                            line.substring(0, idx).trim { it <= ' ' },
                            line.substring(idx + 1).trim { it <= ' ' }
                        )
                    }
                }
                is JSONArray -> for (i in 0 until el.length()) {
                    val line = el.optString(i, "")
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        out.put(
                            line.substring(0, idx).trim { it <= ' ' },
                            line.substring(idx + 1).trim { it <= ' ' }
                        )
                    }
                }
            }
        }
    }

    private fun resolveUrl(url: String, endpoint: String?, input: String?): String {
        if (url.startsWith("//")) {
            val scheme = when {
                endpoint?.startsWith("http://") == true -> "http"
                input?.startsWith("http://") == true -> "http"
                else -> "https"
            }
            return scheme + ":" + url
        }
        if (url.startsWith("http://") || url.startsWith("https://") ||
            url.startsWith("proxy://") || url.startsWith("data:")
        ) return url
        val base = endpoint?.takeIf { it.startsWith("http") }
            ?: input?.takeIf { it.startsWith("http") }
            ?: return url
        return try {
            URI(base).resolve(url).toString()
        } catch (th: Throwable) {
            url
        }
    }
}
