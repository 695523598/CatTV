package com.github.avbox.osc.net

import android.util.Base64

import com.github.avbox.osc.util.AppLog

import com.github.avbox.osc.util.parser.JsonParallel
import com.github.avbox.osc.util.parser.WebViewJs
import org.json.JSONObject

import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.util.ArrayList
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

object SuperParse {
    @JvmField
    val flagWebJx: ConcurrentHashMap<String, ArrayList<String>> = ConcurrentHashMap()
    private var configs: HashMap<String, ArrayList<String>>? = null
    private var configsFingerprint: Int = 0
    private val configsLock = Any()

    /** 换 config 时显式失效 flag 路由表,避免旧 config 的映射串话。 */
    @JvmStatic
    fun invalidate() {
        synchronized(configsLock) {
            configs = null
            configsFingerprint = 0
            flagWebJx.clear()
        }
    }

    private fun fingerprint(jx: LinkedHashMap<String, HashMap<String, String>>): Int {
        var hash = 17
        for ((key, bean) in jx) {
            hash = hash * 31 + key.hashCode()
            hash = hash * 31 + (bean["type"]?.hashCode() ?: 0)
            hash = hash * 31 + (bean["url"]?.hashCode() ?: 0)
            hash = hash * 31 + (bean["ext"]?.hashCode() ?: 0)
        }
        return hash
    }

    class ParseTargets(@JvmField val jsonJx: LinkedHashMap<String, String>, @JvmField val webJx: ArrayList<String>)

    private fun ensureConfigs(jx: LinkedHashMap<String, HashMap<String, String>>) {
        synchronized(configsLock) {
            val fp = fingerprint(jx)
            if (configs != null && configsFingerprint == fp) return
            val built = HashMap<String, ArrayList<String>>()
            for ((key, parseBean) in jx) {
                val type = parseBean["type"] ?: continue
                if ("1" != type && "0" != type) continue
                val ext = parseBean["ext"]?.takeIf { it.isNotBlank() } ?: continue
                try {
                    val flagEl = JSONObject(ext).opt("flag") ?: continue
                    val flags = ArrayList<String>()
                    when (flagEl) {
                        is org.json.JSONArray -> for (j in 0 until flagEl.length()) {
                            flagEl.optString(j, "").takeIf { it.isNotEmpty() }?.let { flags.add(it) }
                        }
                        is String -> flagEl.split(",").map { it.trim() }
                            .filter { it.isNotEmpty() }.forEach { flags.add(it) }
                    }
                    for (flagKey in flags) {
                        built.getOrPut(flagKey) { ArrayList() }.add(key)
                    }
                } catch (e: Exception) {
                    AppLog.d("SuperParse", "skip bad parse ext for " + key + ": " + e.message)
                }
            }
            configs = built
            configsFingerprint = fp
            flagWebJx.clear()
        }
    }

    @JvmStatic
    fun buildTargets(jx: LinkedHashMap<String, HashMap<String, String>>, flag: String): ParseTargets {
        ensureConfigs(jx)
        val table = configs.orEmpty()
        // flag 精确命中优先,其次大小写不敏感;都不中才走全部解析兜底
        var targetKeys = table[flag]
        if (targetKeys.isNullOrEmpty() && flag.isNotEmpty()) {
            val ciKey = table.keys.firstOrNull { it.equals(flag, ignoreCase = true) }
                // flag 写法不一(qq / v.qq.com / 腾讯)时包含匹配兜底
                ?: table.keys.firstOrNull {
                    it.length >= 2 && (flag.contains(it, true) || it.contains(flag, true))
                }
            if (ciKey != null) targetKeys = table[ciKey]
        }
        val jsonJx = LinkedHashMap<String, String>()
        val webJx = ArrayList<String>()
        fun collect(keys: Collection<String>) {
            for (key in keys) {
                val parseBean = jx[key] ?: continue
                val urlValue = parseBean["url"]?.takeIf { it.isNotEmpty() } ?: continue
                when (parseBean["type"]) {
                    // ext 缺失也入并行 JSON 解析,不能因为没 ext 就把纯 type1 配置判死
                    "1" -> jsonJx[key] = mixUrl(urlValue, parseBean["ext"] ?: "")
                    "0" -> webJx.add(urlValue)
                }
            }
        }
        if (!targetKeys.isNullOrEmpty()) collect(targetKeys)
        if (jsonJx.isEmpty() && webJx.isEmpty()) {
            // 路由表命中的解析在当前 config 里已不存在时回退全部,避免目标为空
            collect(jx.keys)
        }
        return ParseTargets(jsonJx, webJx)
    }

    @JvmStatic
    fun parse(jx: LinkedHashMap<String, HashMap<String, String>>, flag: String, url: String): JSONObject {
        return parse(jx, flag, url, buildTargets(jx, flag))
    }

    @JvmStatic
    fun parse(jx: LinkedHashMap<String, HashMap<String, String>>, flag: String, url: String, targets: ParseTargets): JSONObject {
        try {
            if (!targets.webJx.isEmpty()) {
                flagWebJx[flag] = targets.webJx
                val webResult = JSONObject()
                webResult.put("url", "proxy://go=SuperParse&flag=" + flag + "&url=" + Base64.encodeToString(url.toByteArray(Charset.defaultCharset()), Base64.DEFAULT or Base64.URL_SAFE or Base64.NO_WRAP))
                webResult.put("parse", 1)
                webResult.put("ua", WebViewJs.UaWinChrome)
                return webResult
            }
        } catch (e: Exception) {
            AppLog.i("echo-result" + e.message)
        }
        return JSONObject()
    }

    @JvmStatic
    fun doJsonJx(json_jxs: LinkedHashMap<String, String>, url: String): JSONObject {
        AppLog.i("echo-jsonJx1" + json_jxs.toString())
        return JsonParallel.parse(json_jxs, url)
    }

    @JvmStatic
    fun stopJsonJx() {
        JsonParallel.cancelTasks()
    }

    private fun mixUrl(url: String, ext: String): String {
        if (ext.trim { it <= ' ' }.length > 0) {
            val encoded = Base64.encodeToString(ext.toByteArray(Charset.defaultCharset()), Base64.DEFAULT or Base64.URL_SAFE or Base64.NO_WRAP)
            val idx = url.indexOf("?")
            if (idx > 0) {
                return url.substring(0, idx + 1) + "cat_ext=" + encoded + "&" + url.substring(idx + 1)
            }
            return url
        }
        return url
    }

    @JvmStatic
    fun loadHtml(flag: String?, url: String?): Array<Any?>? {
        try {
            val decodedUrl = String(Base64.decode(url, Base64.DEFAULT or Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
            var html = "\n" +
                    "<!doctype html>\n" +
                    "<html>\n" +
                    "<head>\n" +
                    "<title>解析</title>\n" + // i18n: keep(注入 HTML 片段)
                    "<meta http-equiv=\"Content-Type\" content=\"text/html; charset=utf-8\" />\n" +
                    "<meta http-equiv=\"X-UA-Compatible\" content=\"IE=EmulateIE10\" />\n" +
                    "<meta name=\"renderer\" content=\"webkit|ie-comp|ie-stand\">\n" +
                    "<meta name=\"viewport\" content=\"width=device-width\">\n" +
                    "</head>\n" +
                    "<body>\n" +
                    "<script>\n" +
                    "var apiArray=[#jxs#];\n" +
                    "var urlPs=\"#url#\";\n" +
                    "var iframeHtml=\"\";\n" +
                    "for(var i=0;i<apiArray.length;i++){\n" +
                    "var URL=apiArray[i]+urlPs;\n" +
                    "iframeHtml=iframeHtml+\"<iframe sandbox='allow-scripts allow-same-origin allow-forms' frameborder='0' allowfullscreen='true' webkitallowfullscreen='true' mozallowfullscreen='true' src=\"+URL+\"></iframe>\";\n" +
                    "}\n" +
                    "document.write(iframeHtml);\n" +
                    "</script>\n" +
                    "</body>\n" +
                    "</html>"

            val jxs = StringBuilder()
            val flagKey = flag ?: ""
            if (flagWebJx.containsKey(flagKey)) {
                val jxUrls = flagWebJx[flagKey].orEmpty()
                for (i in 0 until jxUrls.size) {
                    jxs.append("\"")
                    jxs.append(jxUrls[i])
                    jxs.append("\"")
                    if (i < jxUrls.size - 1) {
                        jxs.append(",")
                    }
                }
            }
            html = html.replace("#url#", decodedUrl.replace("\\", "\\\\").replace("\"", "\\\""))
                .replace("#jxs#", jxs.toString().replace("\\", "\\\\"))
            val result = arrayOfNulls<Any>(3)
            result[0] = 200
            result[1] = "text/html; charset=\"UTF-8\""
            val baos = ByteArrayInputStream(html.toString().toByteArray(Charsets.UTF_8))
            result[2] = baos
            return result
        } catch (th: Throwable) {
            AppLog.e("SuperParse", th)
        }
        return null
    }
}
