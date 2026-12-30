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
        val text = stripWrapper(json) ?: return null
        val root = try {
            JSONObject(text)
        } catch (th: Throwable) {
            AppLog.d("JsonParseUtil", "parse result not json: " + th.message)
            return null
        }
        val data = root.optJSONObject("data")
            ?: root.optJSONArray("data")?.let { arr ->
                if (arr.length() > 0) arr.optJSONObject(0) else null
            }
        val layers = listOfNotNull(data, root)

        var url = ""
        for (layer in layers) {
            url = urlValue(layer.opt("url"))
            if (url.isEmpty()) url = urlValue(layer.opt("play_url"))
            if (url.isNotEmpty()) break
        }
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
            if (parseFlag(layer.opt("parse"))) parse = true
        }

        val headers = JSONObject()
        // 顶层先、data 后(data 覆盖顶层),与旧单选实现顺序一致
        collectHeaders(root, headers)
        if (data != null) collectHeaders(data, headers)
        val ua = firstString(layers, "user-agent", "ua", "userAgent")
        if (ua.isNotEmpty()) headers.put("User-Agent", " " + ua)
        val referer = firstString(layers, "referer", "referrer")
        if (referer.isNotEmpty()) headers.put("Referer", " " + referer)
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

    private fun urlValue(el: Any?): String {
        return when (el) {
            is String -> el.trim { it <= ' ' }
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
                    AppLog.d("JsonParseUtil", "header string not json, skip")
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
