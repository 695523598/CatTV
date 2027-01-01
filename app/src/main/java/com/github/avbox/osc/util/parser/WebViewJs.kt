package com.github.avbox.osc.util.parser

import android.annotation.TargetApi
import android.os.Build
import android.webkit.ValueCallback
import android.webkit.WebView

import org.json.JSONException
import org.json.JSONObject
import java.util.Arrays
import java.util.regex.Pattern

@TargetApi(Build.VERSION_CODES.KITKAT)
object WebViewJs {

    @JvmField
    val RULE: Pattern = Pattern.compile("http((?!http).){12,}?\\.(m3u8|mp4|mpd|flv|avi|mkv|mov|m4v|rm|wmv|mpg|m4a|mp3)(\\?.*)?$|http((?!http).)*?(video/tos|/video/|mime=video|\\.m3u8)", Pattern.CASE_INSENSITIVE)
    const val UaWinChrome = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/94.0.4606.54 Safari/537.36"
    const val UaMobile = "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.1 Mobile/15E148 Safari/604.1"

    @JvmStatic
    fun isVip(url: String): Boolean {
        val hosts: List<String> = Arrays.asList("iqiyi.com", "v.qq.com", "youku.com", "le.com", "tudou.com", "mgtv.com", "sohu.com", "acfun.cn", "bilibili.com", "baofeng.com", "pptv.com")
        for (host in hosts) if (url.contains(host)) return true
        return false
    }

    @JvmStatic
    fun isVideoFormat(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        if (path.endsWith(".js") || path.endsWith(".css") || path.endsWith(".html") ||
            path.endsWith(".jpg") || path.endsWith(".png") || path.endsWith(".gif")
        ) return false
        if (url.contains("url=http") && !url.contains(".m3u8")) return false
        return RULE.matcher(url).find()
    }

    @JvmStatic
    fun substring(text: String?): String? {
        return substring(text, 1)
    }

    @JvmStatic
    fun substring(text: String?, num: Int): String? {
        if (text != null && text.length > num) {
            return text.substring(0, text.length - num)
        } else {
            return text
        }
    }

    @JvmStatic
    fun loadUrl(webView: WebView, script: String) {
        loadUrl(webView, script, null)
    }

    @JvmStatic
    fun loadUrl(webView: WebView, script: String, callback: ValueCallback<String>?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) webView.evaluateJavascript(script, callback)
        else webView.loadUrl(script)
    }



    @JvmStatic
    fun isBlackVodUrl(input: String, url: String): Boolean {
        if (url.contains("973973.xyz") || url.contains(".fit:"))
            return true
        return false
    }

    @Throws(JSONException::class)
    @JvmStatic
    fun fixJsonVodHeader(headers: JSONObject?, input: String, url: String): JSONObject {
        val result = headers ?: JSONObject()
        if (input.contains("www.mgtv.com")) {
            result.put("Referer", " ")
            result.put("User-Agent", " Mozilla/5.0")
        } else if (url.contains("titan.mgtv")) {
            result.put("Referer", " ")
            result.put("User-Agent", " Mozilla/5.0")
        } else if (input.contains("bilibili")) {
            result.put("Referer", " https://www.bilibili.com/")
            result.put("User-Agent", " " + UaWinChrome)
        }
        return result
    }

    @Throws(JSONException::class)
    @JvmStatic
    fun jsonParse(input: String, json: String): JSONObject? {
        return JsonParseUtil.parse(input, json, null)
    }
}
