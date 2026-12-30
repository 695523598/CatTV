package com.github.avbox.osc.api

import androidx.media3.common.util.UriUtil

import com.github.avbox.osc.bean.SourceDepot
import com.github.avbox.osc.bean.LiveSettingItem
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.util.DefaultConfig
import com.github.avbox.osc.util.HeaderGuard
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.RegexUtils
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.ArrayList
import java.util.HashMap
import java.util.function.Supplier

object ConfigParser {

    private val gson = Gson()

    private fun isEmpty(text: String?): Boolean {
        return text == null || text.length == 0
    }

    @JvmStatic
    fun trimJsonObject(content: String?): String {
        if (content == null) {
            return ""
        }
        val trimContent = content.trim { it <= ' ' }
        val start = trimContent.indexOf("{")
        val end = trimContent.lastIndexOf("}")
        if (start >= 0 && end > start) {
            return trimContent.substring(start, end + 1)
        }
        return trimContent
    }

    /**
     * config/CMS 文本统一预处理:剥 BOM、截取首尾括号(去前后缀垃圾/JSONP 包裹/尾随分号)、
     * 去掉字符串外的尾逗号。点播/直播/仓库/CMS 共用,避免各路径容错不一致。
     */
    @JvmStatic
    fun normalizeJsonText(content: String?): String {
        if (content == null) return ""
        var text = content.trim { it <= ' ' || it == '\uFEFF' }
        val objStart = text.indexOf('{')
        val arrStart = text.indexOf('[')
        val start = when {
            objStart < 0 -> arrStart
            arrStart < 0 -> objStart
            else -> minOf(objStart, arrStart)
        }
        if (start > 0) text = text.substring(start)
        val end = maxOf(text.lastIndexOf('}'), text.lastIndexOf(']'))
        if (end >= 0 && end < text.length - 1) text = text.substring(0, end + 1)
        return stripTrailingCommas(text)
    }

    @JvmStatic
    fun normalizeConfigText(content: String?): String {
        val text = normalizeJsonText(content)
        return if (text.startsWith("{")) text else trimJsonObject(text)
    }

    private fun stripTrailingCommas(text: String): String {
        if (!text.contains(',')) return text
        val out = StringBuilder(text.length)
        var quote: Char? = null
        var escaped = false
        for (i in text.indices) {
            val c = text[i]
            val q = quote
            if (q != null) {
                out.append(c)
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == q) quote = null
                continue
            }
            if (c == '"' || c == '\'') {
                quote = c
                out.append(c)
                continue
            }
            if (c == ',') {
                var j = i + 1
                while (j < text.length && text[j] <= ' ') j++
                if (j < text.length && (text[j] == '}' || text[j] == ']')) continue
            }
            out.append(c)
        }
        return out.toString()
    }

    /** 字节解码:声明 charset 优先;UTF-8 严格解码失败或替换字符过多时按 GBK 重解取更干净的一份。 */
    @JvmStatic
    fun decodeConfigBytes(bytes: ByteArray, declaredCharset: String?): String {
        val declared = declaredCharset?.trim { it <= ' ' }?.takeIf { it.isNotEmpty() }
        if (declared != null && !declared.equals("utf-8", ignoreCase = true)) {
            try {
                return String(bytes, Charset.forName(declared))
            } catch (th: Throwable) {
                AppLog.d("ConfigParser", "unknown charset $declared, fallback utf-8/gbk")
            }
        }
        val utf8 = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (th: Throwable) {
            null
        }
        if (utf8 != null) return utf8.removePrefix("\uFEFF")
        val lossy = String(bytes, Charsets.UTF_8)
        val gbk = try {
            String(bytes, Charset.forName("GBK"))
        } catch (th: Throwable) {
            return lossy
        }
        val lossyBad = lossy.count { it == '\uFFFD' }
        val gbkBad = gbk.count { it == '\uFFFD' }
        return if (gbkBad < lossyBad) gbk else lossy
    }

    @JvmStatic
    fun isLiveJsonContent(content: String?): Boolean {
        if (content == null) return false
        var text = content.trim { it <= ' ' }
        if (text.startsWith("\uFEFF")) text = text.substring(1).trim { it <= ' ' }
        return text.startsWith("{")
    }

    @JvmStatic
    fun extractLiveTextEpg(content: String?): String {
        if (content == null) return ""
        val text = content.replace("\r\n", "\n").replace('\r', '\n')
        val lines = RegexUtils.getPattern("\n").split(text)
        for (rawLine in lines) {
            var line = rawLine
            line = line.trim { it <= ' ' }
            if (line.startsWith("\uFEFF")) line = line.substring(1).trim { it <= ' ' }
            if (!line.startsWith("#EXTM3U")) continue
            var epg = extractQuotedAttr(line, "x-tvg-url")
            if (epg.isEmpty()) epg = extractQuotedAttr(line, "tvg-url")
            if (epg.isEmpty()) epg = extractQuotedAttr(line, "url-tvg")
            return epg
        }
        return ""
    }

    @JvmStatic
    fun extractQuotedAttr(line: String, key: String): String {
        val token = "$key=\""
        var start = line.indexOf(token)
        if (start < 0) return ""
        start += token.length
        val end = line.indexOf("\"", start)
        if (end < 0) return ""
        return line.substring(start, end).trim { it <= ' ' }
    }

    /** type 容错:数字/数字字符串/"type1" 形态;读不出返回 null,由调用方跳过该条。 */
    @JvmStatic
    fun parseTypeValue(obj: JsonObject, key: String): Int? {
        val el = obj.get(key) ?: return null
        if (el.isJsonNull || !el.isJsonPrimitive) return null
        val prim = el.asJsonPrimitive
        if (prim.isNumber) return prim.asDouble.toInt()
        if (prim.isBoolean) return null
        val text = prim.asString.trim { it <= ' ' }.lowercase()
            .removePrefix("type").trim { it <= ' ' || it == ':' || it == '=' }
        return text.toIntOrNull() ?: text.toDoubleOrNull()?.toInt()
    }

    @JvmStatic
    fun parseSites(infoJson: JsonObject): List<SourceBean> {
        val sites: MutableList<SourceBean> = ArrayList()
        val sitesEl = infoJson.get("sites")
        if (sitesEl == null || sitesEl.isJsonNull) return sites
        if (!sitesEl.isJsonArray) {
            AppLog.i("echo-sites-not-array, skip sites section")
            return sites
        }
        var skipped = 0
        for (opt in sitesEl.asJsonArray) {
            // 逐条隔离:一条坏数据只丢该条,不拖垮整份 config
            try {
                if (opt == null || !opt.isJsonObject) {
                    skipped++
                    continue
                }
                val obj = opt.asJsonObject
                val siteKey = DefaultConfig.safeJsonString(obj, "key", "")
                val api = DefaultConfig.safeJsonString(obj, "api", "")
                val type = parseTypeValue(obj, "type")
                if (siteKey.isEmpty() || api.isEmpty() || type == null) {
                    skipped++
                    AppLog.i("echo-skip incomplete site config: key=" + siteKey + " type=" + type)
                    continue
                }
                if (type != 0 && type != 1 && type != 3 && type != 4) {
                    // 未知 type 各 Loader 都落空、点开空白;不入列表并留日志,而不是让用户对着空白猜
                    skipped++
                    AppLog.i("echo-skip unsupported site type=" + type + " key=" + siteKey)
                    continue
                }
                val sb = SourceBean()
                sb.key = siteKey
                sb.name = DefaultConfig.safeJsonString(obj, "name", "").ifEmpty { siteKey }
                sb.type = type
                sb.api = api
                sb.searchable = DefaultConfig.safeJsonInt(obj, "searchable", 1)
                sb.quickSearch = DefaultConfig.safeJsonInt(obj, "quickSearch", 1)
                sb.changeable = DefaultConfig.safeJsonInt(obj, "changeable", 1)
                if (siteKey.startsWith("py_")) {
                    sb.filterable = 1
                } else {
                    sb.filterable = DefaultConfig.safeJsonInt(obj, "filterable", 1)
                }
                sb.playerUrl = DefaultConfig.safeJsonString(obj, "playUrl", "")
                sb.ext = DefaultConfig.safeJsonString(obj, "ext", "")
                sb.jar = DefaultConfig.safeJsonString(obj, "jar", "")
                sb.playerType = DefaultConfig.safeJsonInt(obj, "playerType", -1)
                sb.categories = DefaultConfig.safeJsonStringList(obj, "categories")
                sb.timeout = DefaultConfig.safeJsonInt(obj, "timeout", 0)
                sb.clickSelector = DefaultConfig.safeJsonString(obj, "click", "")
                sb.style = DefaultConfig.safeJsonString(obj, "style", "")
                sb.icon = DefaultConfig.safeJsonString(obj, "icon", "")
                sb.hide = DefaultConfig.safeJsonInt(obj, "hide", 0)
                sb.indexs = DefaultConfig.safeJsonInt(obj, "indexs", 0)
                sb.danmaku = DefaultConfig.safeJsonInt(obj, "danmaku", 1)
                sb.header = parseHeaderObject(obj, "header")
                sites.add(sb)
            } catch (th: Throwable) {
                skipped++
                AppLog.d("ConfigParser", "skip bad site entry: " + th.message)
            }
        }
        if (skipped > 0) AppLog.i("echo-sites-skipped=" + skipped + " kept=" + sites.size)
        return sites
    }

    @JvmStatic
    fun parseApiCollection(jsonStr: String?): ArrayList<String> {
        val apiLines = ArrayList<String>()
        try {
            val json = normalizeConfigText(jsonStr)
            if (isEmpty(json)) {
                return apiLines
            }
            val infoJson = gson.fromJson(json, JsonObject::class.java)
            if (!isDepotJson(infoJson)) {
                return apiLines
            }
            for (item in SourceDepot.arrayFrom(infoJson.get("urls").asJsonArray)) {
                apiLines.add(HistoryHelper.buildApiLine(item.getName(), item.getUrl()))
            }
        } catch (ignored: Throwable) {
            AppLog.d("ApiConfig", "api lines parse failed, keep lines so far")
        }
        return apiLines
    }

    @JvmStatic
    fun isDepotJson(infoJson: JsonObject?): Boolean {
        if (infoJson == null || infoJson.has("sites")) return false
        if (!infoJson.has("urls")) return false
        val urls = infoJson.get("urls")
        return urls != null && urls.isJsonArray && urls.asJsonArray.size() > 0
    }

    @JvmStatic
    fun parseLiveSettingItems(livesGroups: JsonArray): ArrayList<LiveSettingItem> {
        val liveSettingItemList = ArrayList<LiveSettingItem>()
        for (i in 0 until livesGroups.size()) {
            try {
                val el = livesGroups.get(i)
                if (el == null || !el.isJsonObject) continue
                val name = DefaultConfig.safeJsonString(el.asJsonObject, "name", "")
                    .ifEmpty { "线路" + (i + 1) } // i18n: keep(数据默认名,进 bean 且被 ConfigParserTest 锁定)
                val liveSettingItem = LiveSettingItem()
                liveSettingItem.itemIndex = i
                liveSettingItem.itemName = name
                liveSettingItemList.add(liveSettingItem)
            } catch (th: Throwable) {
                AppLog.d("ConfigParser", "skip bad live group: " + th.message)
            }
        }
        return liveSettingItemList
    }

    @JvmStatic
    fun parseHosts(hostsArray: JsonArray): MutableMap<String, String> {
        val hosts: MutableMap<String, String> = HashMap()
        for (i in 0 until hostsArray.size()) {
            try {
                val el = hostsArray.get(i)
                if (el == null || !el.isJsonPrimitive) continue
                val parts = RegexUtils.getPattern("=").split(el.asString, 2)
                if (parts.size == 2) {
                    hosts[parts[0].trim { it <= ' ' }] = parts[1].trim { it <= ' ' }
                }
            } catch (th: Throwable) {
                AppLog.d("ConfigParser", "skip bad host entry: " + th.message)
            }
        }
        return hosts
    }

    @JvmStatic
    fun parseHeaderObject(obj: JsonObject?, key: String): MutableMap<String, String>? {
        if (obj == null || !obj.has(key)) return null
        val raw = obj.get(key)
        val headerObj: JsonObject = when {
            raw != null && raw.isJsonObject -> raw.asJsonObject
            // header 写成 JSON 字符串时也认,不再静默丢弃
            raw != null && raw.isJsonPrimitive && raw.asJsonPrimitive.isString -> try {
                gson.fromJson(raw.asString, JsonObject::class.java) ?: return null
            } catch (th: Throwable) {
                return null
            }
            else -> return null
        }
        val header: MutableMap<String, String> = HashMap()
        for (entry in headerObj.entrySet()) {
            if (entry.value == null || !entry.value.isJsonPrimitive) continue
            val name = entry.key
            val value = entry.value.asString
            if (!HeaderGuard.isSendable(name, value)) {
                AppLog.i("echo-site-header-skip:" + name)
                continue
            }
            header[name] = value
        }
        return if (header.isEmpty()) null else header
    }

    @JvmStatic
    fun parseLiveChannelName(obj: JsonObject?, sourceUrls: ArrayList<String>): String {
        if (obj != null && obj.has("name")) {
            val name = obj.get("name")
            if (name != null && name.isJsonPrimitive) {
                val text = name.asString.trim { it <= ' ' }
                if (text.isNotEmpty()) return text
            }
        }
        for (url in sourceUrls) {
            if (url.isNotEmpty()) return url
        }
        return ""
    }

    @JvmStatic
    fun parseLiveCatchup(obj: JsonObject?): JsonObject? {
        if (obj == null || !obj.has("catchup")) return null
        val catchup = obj.get("catchup")
        if (catchup == null || catchup.isJsonNull) return null
        if (catchup.isJsonObject) return catchup.asJsonObject
        if (!catchup.isJsonPrimitive) return null
        val catchupObj = JsonObject()
        catchupObj.addProperty("type", catchup.asString)
        val source = DefaultConfig.safeJsonString(obj, "catchup-source", "")
        if (source.isNotEmpty()) catchupObj.addProperty("source", source)
        val replace = DefaultConfig.safeJsonString(obj, "catchup-replace", "")
        if (replace.isNotEmpty()) catchupObj.addProperty("replace", replace)
        return catchupObj
    }

    @JvmStatic
    fun clanToAddress(lanLink: String, localFileBase: Supplier<String>): String {
        if (lanLink.startsWith("clan://localhost/")) {
            return lanLink.replace("clan://localhost/", localFileBase.get() + "file/")
        } else {
            val link = lanLink.substring(7)
            val end = link.indexOf('/')
            return "http://" + link.substring(0, end) + "/file/" + link.substring(end + 1)
        }
    }

    @JvmStatic
    fun clanContentFix(lanLink: String, content: String): String {
        val fix = lanLink.substring(0, lanLink.indexOf("/file/") + 6)
        return content.replace("clan://localhost/", fix).replace("file://", fix)
    }

    private val pathFieldRegex =
        Regex("\"(api|jar|ext|url|spider|logo|wallpaper|playUrl|epg)\"\\s*:\\s*\"([^\"]*)\"")

    /**
     * 相对路径字段级解析(替代旧的全文 "./" "../" 全局替换,避免误伤 ext 文本/站点名):
     * 只改 api/jar/ext/url/spider/logo/wallpaper/playUrl/epg 的字符串值,
     * 覆盖 ./ ../ 裸相对 根相对 协议相对;已是绝对地址/clan/file/proxy/data 的不动。
     */
    @JvmStatic
    fun fixContentPath(url: String, content: String, localFileBase: Supplier<String>): String {
        var base = url.replace("file://", "clan://localhost/")
        if (!base.startsWith("http") && !base.startsWith("clan://")) {
            base = "http://" + base
        }
        if (base.startsWith("clan://")) base = clanToAddress(base, localFileBase)
        val scheme = if (base.startsWith("https")) "https" else "http"
        return pathFieldRegex.replace(content) { m ->
            val key = m.groupValues[1]
            val value = m.groupValues[2]
            val fixed = resolvePathValue(base, scheme, key, value)
            if (fixed == value) m.value else "\"" + key + "\":\"" + fixed + "\""
        }
    }

    private fun resolvePathValue(base: String, scheme: String, key: String, value: String): String {
        val v = value.trim { it <= ' ' }
        if (v.isEmpty() || v != value || v.contains('\\') || v.contains(' ')) return value
        val lower = v.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://") ||
            lower.startsWith("clan://") || lower.startsWith("file://") ||
            lower.startsWith("proxy://") || lower.startsWith("data:") ||
            lower.startsWith("magnet:") || lower.startsWith("push://")
        ) return value
        if (v.startsWith("//")) return scheme + ":" + v
        if (v.startsWith("./") || v.startsWith("../") || v.startsWith("/")) {
            return try {
                UriUtil.resolve(base, v)
            } catch (th: Throwable) {
                value
            }
        }
        // 裸相对:只认像路径的值(含 / 或已知文件后缀),ext 里的纯 token 不动
        val looksPath = v.contains('/') ||
            listOf(".jar", ".json", ".js", ".py", ".txt", ".xml", ".m3u8")
                .any { lower.substringBefore('?').endsWith(it) }
        if (!looksPath) return value
        // 首段像域名(example.com/api)按缺 scheme 的绝对地址处理,而不是相对 config 目录
        val firstSeg = v.substringBefore('/')
        if ((key == "api" || key == "url") && firstSeg.contains('.') &&
            !firstSeg.endsWith(".jar") && !firstSeg.endsWith(".json") &&
            firstSeg.none { it == '_' }
        ) {
            return "https://" + v
        }
        return try {
            UriUtil.resolve(base, v)
        } catch (th: Throwable) {
            value
        }
    }

    @JvmStatic
    fun configUrl(apiUrl: String, localFileBase: Supplier<String>): ConfigUrl {
        var key: String? = null
        var configUrl = ""
        val pk = ";pk;"
        var apiUrl = apiUrl
        apiUrl = apiUrl.replace("file://", "clan://localhost/")
        if (apiUrl.contains(pk)) {
            val a = RegexUtils.getPattern(pk).split(apiUrl)
            key = a[1]
            if (apiUrl.startsWith("clan")) {
                configUrl = clanToAddress(a[0], localFileBase)
            } else if (apiUrl.startsWith("http")) {
                configUrl = a[0]
            } else {
                configUrl = "http://" + a[0]
            }
        } else if (apiUrl.startsWith("clan")) {
            configUrl = clanToAddress(apiUrl, localFileBase)
        } else if (!apiUrl.startsWith("http")) {
            configUrl = "http://" + apiUrl
        } else {
            configUrl = apiUrl
        }
        return ConfigUrl(configUrl, key)
    }

    class ConfigUrl(@JvmField val url: String, @JvmField val key: String?)
}
