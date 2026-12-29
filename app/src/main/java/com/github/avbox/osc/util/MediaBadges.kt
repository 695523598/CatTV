package com.github.avbox.osc.util

import com.github.catvod.net.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** 一条媒体徽章规则：pattern 匹配资源名，命中显示 imageURL 徽章图。 */
data class MediaBadgeRule(
    val id: String,
    val name: String,
    val pattern: String,
    val imageURL: String,
    val groupId: String,
)

/** 一个已添加的徽章包（订阅地址 + 拉取后缓存的规则）。 */
data class MediaBadgePack(
    val url: String,
    val name: String,
    val enabled: Boolean,
    val groupCount: Int,
    val rules: List<MediaBadgeRule>,
)

/**
 * 媒体徽章（影视徽章包）：订阅 JSON（groups/filters 结构，filter 含
 * pattern/imageURL/name/isEnabled），按 pattern 正则匹配资源名显示徽章图
 * （4K/HDR/杜比/蓝光等）。包内容拉取后整包缓存在 KV，离线也能用；
 * 同一地址重复添加会刷新该包。匹配全程防崩：坏正则跳过、条数封顶。
 */
object MediaBadges {

    /** 内置预置：Obsidian 黑金风徽章包（自家仓库 jsDelivr 订阅）。 */
    const val OBSIDIAN_URL =
        "https://cdn.jsdelivr.net/gh/695523598/CatTV@main/obsidian-badges.json"
    const val OBSIDIAN_NAME = "Obsidian 黑金"

    /** 设置页效果预览用的示例文件名。 */
    const val PREVIEW_SAMPLE =
        "流浪地球2.2023.2160p.WEB-DL.H265.Dolby.Vision.Atmos.中字.mkv"

    private const val KEY_ENABLED = "media_badges_enabled"
    private const val KEY_PACKS = "media_badges_packs"
    private const val MAX_RULES_PER_PACK = 5000
    private const val MAX_SCAN_RULES = 3000
    private const val MAX_TEXT_LENGTH = 600

    /** 媒体徽章总开关，默认开（没添加包时不显示任何东西）。 */
    var enabled: Boolean
        get() = KV.get(KEY_ENABLED, true)
        set(value) {
            KV.put(KEY_ENABLED, value)
            mutableEnabled.value = value
        }

    private val mutableEnabled = MutableStateFlow(enabled)
    val enabledFlow: StateFlow<Boolean> = mutableEnabled

    private val mutablePacks = MutableStateFlow(loadPacks())
    val packsFlow: StateFlow<List<MediaBadgePack>> = mutablePacks

    /** 编译好的正则缓存（pattern -> Regex，坏正则存 null 跳过）。 */
    private val regexCache = HashMap<String, Regex?>()

    private fun regexOf(pattern: String): Regex? = synchronized(regexCache) {
        if (regexCache.containsKey(pattern)) {
            regexCache[pattern]
        } else {
            val compiled = try {
                Regex(pattern)
            } catch (e: Exception) {
                null
            }
            if (regexCache.size > 6000) regexCache.clear()
            regexCache[pattern] = compiled
            compiled
        }
    }

    /**
     * 按资源名匹配徽章：只查启用中的包，命中按包内顺序返回，
     * 同名/同图去重，最多 [limit] 个。总开关关或无包时返回空。
     */
    fun match(text: String?, limit: Int = 12): List<MediaBadgeRule> {
        if (!enabled || text.isNullOrBlank()) return emptyList()
        val target = text.take(MAX_TEXT_LENGTH)
        val result = ArrayList<MediaBadgeRule>()
        val seen = HashSet<String>()
        var scanned = 0
        for (pack in mutablePacks.value) {
            if (!pack.enabled) continue
            for (rule in pack.rules) {
                if (result.size >= limit || scanned >= MAX_SCAN_RULES) return result
                scanned++
                val regex = regexOf(rule.pattern) ?: continue
                val hit = try {
                    regex.containsMatchIn(target)
                } catch (e: Exception) {
                    false
                }
                if (hit && seen.add(rule.name + "|" + rule.imageURL)) {
                    result.add(rule)
                }
            }
        }
        return result
    }

    /**
     * 添加/刷新一个订阅包：拉取 JSON 解析 groups/filters 后缓存。
     * 成功返回包名与规则数，失败返回错误说明（不抛异常）。
     */
    suspend fun addPack(url: String, presetName: String? = null): Result<MediaBadgePack> {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("地址要以 http:// 或 https:// 开头"))
        }
        val body = withContext(Dispatchers.IO) {
            try {
                OkHttp.string(cleanUrl, 20000L)
            } catch (e: Exception) {
                ""
            }
        }
        if (body.isBlank()) {
            return Result.failure(IllegalStateException("拉取失败，检查地址和网络"))
        }
        val pack = try {
            parsePack(cleanUrl, presetName, body)
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("不是有效的徽章包 JSON"))
        }
        if (pack.rules.isEmpty()) {
            return Result.failure(IllegalStateException("包里没有可用规则"))
        }
        val packs = mutablePacks.value.toMutableList()
        val index = packs.indexOfFirst { it.url == cleanUrl }
        if (index >= 0) {
            // 刷新已有包时保留原来的启用状态
            packs[index] = pack.copy(enabled = packs[index].enabled)
        } else {
            packs.add(pack)
        }
        savePacks(packs, rawJsonByUrl = mapOf(cleanUrl to body))
        return Result.success(packs.first { it.url == cleanUrl })
    }

    fun setPackEnabled(url: String, enabled: Boolean) {
        val packs = mutablePacks.value.map {
            if (it.url == url) it.copy(enabled = enabled) else it
        }
        savePacks(packs)
    }

    fun removePack(url: String) {
        savePacks(mutablePacks.value.filter { it.url != url })
    }

    fun hasPack(url: String): Boolean = mutablePacks.value.any { it.url == url }

    /** 解析徽章包 JSON：只收 isEnabled 不为 false、pattern 与 imageURL 都有的规则。 */
    private fun parsePack(url: String, presetName: String?, body: String): MediaBadgePack {
        val root = JSONObject(body)
        val groups = root.optJSONArray("groups")
        val filters = root.optJSONArray("filters")
            ?: throw IllegalArgumentException("no filters")
        val rules = ArrayList<MediaBadgeRule>()
        for (i in 0 until minOf(filters.length(), MAX_RULES_PER_PACK)) {
            val item = filters.optJSONObject(i) ?: continue
            if (item.has("isEnabled") && !item.optBoolean("isEnabled", true)) continue
            val pattern = item.optString("pattern").trim()
            val imageURL = item.optString("imageURL").trim()
            if (pattern.isEmpty() || imageURL.isEmpty()) continue
            rules.add(
                MediaBadgeRule(
                    id = item.optString("id").ifBlank { "rule-$i" },
                    name = item.optString("name").ifBlank { "徽章" },
                    pattern = pattern,
                    imageURL = imageURL,
                    groupId = item.optString("groupId"),
                ),
            )
        }
        return MediaBadgePack(
            url = url,
            name = presetName ?: derivePackName(url, groups),
            enabled = true,
            groupCount = groups?.length() ?: 0,
            rules = rules,
        )
    }

    /** 包名推导：优先第一个分组名「·」前的前缀，其次地址文件名。 */
    private fun derivePackName(url: String, groups: JSONArray?): String {
        val firstGroup = groups?.optJSONObject(0)?.optString("name")?.trim().orEmpty()
        if (firstGroup.isNotEmpty()) {
            return firstGroup.substringBefore("·").trim().ifBlank { firstGroup }
        }
        val file = url.substringBefore('?').substringAfterLast('/')
            .removeSuffix(".json").trim()
        return file.ifBlank { "媒体徽章包" }
    }

    // ---- KV 持久化：[{url,name,enabled,json}]，json 为整包原文缓存 ----

    private fun loadPacks(): List<MediaBadgePack> {
        val raw = try {
            KV.get(KEY_PACKS, "")
        } catch (e: Exception) {
            ""
        }
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val packs = ArrayList<MediaBadgePack>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val url = item.optString("url")
                val json = item.optString("json")
                if (url.isBlank() || json.isBlank()) continue
                val pack = try {
                    parsePack(url, item.optString("name").ifBlank { null }, json)
                } catch (e: Exception) {
                    continue
                }
                packs.add(pack.copy(enabled = item.optBoolean("enabled", true)))
            }
            packs
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun savePacks(
        packs: List<MediaBadgePack>,
        rawJsonByUrl: Map<String, String> = emptyMap(),
    ) {
        // 未刷新的包沿用 KV 里缓存的原文，避免每次开关都重写规则
        val cachedRaw = HashMap<String, String>()
        try {
            val old = KV.get(KEY_PACKS, "")
            if (old.isNotBlank()) {
                val array = JSONArray(old)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    cachedRaw[item.optString("url")] = item.optString("json")
                }
            }
        } catch (e: Exception) {
            // 缓存读坏就当没有，下面用规则重建
        }
        val array = JSONArray()
        for (pack in packs) {
            val json = rawJsonByUrl[pack.url]
                ?: cachedRaw[pack.url]?.takeIf { it.isNotBlank() }
                ?: rebuildJson(pack)
            array.put(
                JSONObject()
                    .put("url", pack.url)
                    .put("name", pack.name)
                    .put("enabled", pack.enabled)
                    .put("json", json),
            )
        }
        KV.put(KEY_PACKS, array.toString())
        mutablePacks.value = packs
    }

    /** 缓存原文丢失时用已解析规则重建一份等价 JSON。 */
    private fun rebuildJson(pack: MediaBadgePack): String {
        val filters = JSONArray()
        for (rule in pack.rules) {
            filters.put(
                JSONObject()
                    .put("id", rule.id)
                    .put("groupId", rule.groupId)
                    .put("name", rule.name)
                    .put("pattern", rule.pattern)
                    .put("imageURL", rule.imageURL)
                    .put("isEnabled", true),
            )
        }
        return JSONObject().put("filters", filters).toString()
    }
}
