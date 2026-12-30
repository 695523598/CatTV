package com.github.avbox.osc.api

import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AdBlocker
import com.github.avbox.osc.util.DefaultConfig
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.player.usecase.M3u8
import com.github.avbox.osc.util.VideoParseRuler
import com.google.gson.JsonElement
import com.google.gson.JsonObject

import java.util.ArrayList

object ConfigApplier {

    /** 数组或单字符串统一成字符串表;异型元素逐条跳过。 */
    private fun stringList(el: JsonElement?): ArrayList<String> {
        val out = ArrayList<String>()
        if (el == null || el.isJsonNull) return out
        if (el.isJsonArray) {
            for (one in el.asJsonArray) {
                if (one != null && one.isJsonPrimitive) out.add(one.asString)
            }
        } else if (el.isJsonPrimitive) {
            out.add(el.asString)
        }
        return out
    }

    @JvmStatic
    fun applyHostRules(infoJson: JsonObject) {
        val rulesEl = infoJson.get("rules") ?: return
        if (!rulesEl.isJsonArray) {
            AppLog.i("echo-rules-not-array, skip rules section")
            return
        }
        VideoParseRuler.clearRule()
        for (oneHostRule in rulesEl.asJsonArray) {
            // 逐条隔离:一条坏 rule 不拖垮整段
            try {
                if (oneHostRule == null || !oneHostRule.isJsonObject) continue
                val obj = oneHostRule.asJsonObject
                val host = DefaultConfig.safeJsonString(obj, "host", "")
                if (host.isNotEmpty()) {
                    val rule = stringList(obj.get("rule"))
                    if (rule.isNotEmpty()) VideoParseRuler.addHostRule(host, rule)
                    val filter = stringList(obj.get("filter"))
                    if (filter.isNotEmpty()) VideoParseRuler.addHostFilter(host, filter)
                }
                val hosts = stringList(obj.get("hosts"))
                if (hosts.isNotEmpty() && obj.has("regex")) {
                    val rule = ArrayList<String>()
                    val ads = ArrayList<String>()
                    for (regex in stringList(obj.get("regex"))) {
                        if (M3u8.isAd(regex)) ads.add(regex) else rule.add(regex)
                    }
                    for (h in hosts) {
                        VideoParseRuler.addHostRule(h, rule)
                        VideoParseRuler.addHostRegex(h, ads)
                    }
                }
                if (hosts.isNotEmpty() && obj.has("script")) {
                    val scripts = stringList(obj.get("script"))
                    for (h in hosts) VideoParseRuler.addHostScript(h, scripts)
                }
                if (hosts.isNotEmpty() && obj.has("exclude")) {
                    val excludes = stringList(obj.get("exclude"))
                    if (excludes.isNotEmpty()) {
                        for (h in hosts) VideoParseRuler.addHostExclude(h, excludes)
                    }
                }
            } catch (th: Throwable) {
                AppLog.d("ConfigApplier", "skip bad rule entry: " + th.message)
            }
        }
    }

    @JvmStatic
    fun applyDoh(infoJson: JsonObject) {
        var dohJson = ""
        val dohEl = infoJson.get("doh")
        if (dohEl != null && !dohEl.isJsonNull) {
            try {
                dohJson = when {
                    dohEl.isJsonArray -> dohEl.toString()
                    // 单个对象形态包成数组,不再静默忽略
                    dohEl.isJsonObject -> "[" + dohEl.toString() + "]"
                    else -> ""
                }
            } catch (e: Exception) {
                AppLog.e("ApiConfig", e)
            }
        }
        HttpClients.applyDohConfig(dohJson)
    }

    @JvmStatic
    fun applyAds(infoJson: JsonObject) {
        val adsEl = infoJson.get("ads") ?: return
        for (host in stringList(adsEl)) {
            if (host.isNotEmpty() && !AdBlocker.hasHost(host)) {
                AdBlocker.addAdHost(host)
            }
        }
    }

    @JvmStatic
    fun parseParseBeans(infoJson: JsonObject): List<ParseBean> {
        val parseBeans: MutableList<ParseBean> = ArrayList()
        val parsesEl = infoJson.get("parses") ?: return parseBeans
        if (!parsesEl.isJsonArray) {
            AppLog.i("echo-parses-not-array, skip parses section")
            return parseBeans
        }
        val seenNames = HashSet<String>()
        var skipped = 0
        for ((index, opt) in parsesEl.asJsonArray.withIndex()) {
            // 逐条隔离 + ext 容错(对象/数组/字符串都认)
            try {
                if (opt == null || !opt.isJsonObject) {
                    skipped++
                    continue
                }
                val obj = opt.asJsonObject
                val url = DefaultConfig.safeJsonString(obj, "url", "")
                if (url.isEmpty()) {
                    skipped++
                    continue
                }
                val name = DefaultConfig.safeJsonString(obj, "name", "")
                    .ifEmpty { "解析" + (index + 1) } // i18n: keep(数据默认名,参与 DEFAULT_PARSE 比较)
                if (!seenNames.add(name)) {
                    // 重名会让超级解析按名建表互相覆盖,保留第一条并留日志
                    skipped++
                    AppLog.i("echo-skip duplicate parse name=" + name)
                    continue
                }
                val pb = ParseBean()
                pb.name = name
                pb.url = url
                pb.ext = DefaultConfig.safeJsonString(obj, "ext", "")
                pb.type = ConfigParser.parseTypeValue(obj, "type") ?: 0
                parseBeans.add(pb)
            } catch (th: Throwable) {
                skipped++
                AppLog.d("ConfigApplier", "skip bad parse entry: " + th.message)
            }
        }
        if (skipped > 0) AppLog.i("echo-parses-skipped=" + skipped + " kept=" + parseBeans.size)
        return parseBeans
    }
}
