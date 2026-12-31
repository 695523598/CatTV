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
    val groupName: String = "",
    val packUrl: String = "",
    /** 自家原生绘制徽章：style 非空时不用图片，App 直接按风格画（离线、填满格子）。 */
    val badgeStyle: String = "",
    val label: String = "",
    val subLabel: String = "",
    val color: String = "",
    /** 渐变第二色（自家多彩徽章 color→color2 双色渐变）。 */
    val color2: String = "",
)

/** 徽章包里的一个分组（groups 里的 id/name）。 */
data class MediaBadgeGroup(
    val id: String,
    val name: String,
)

/** 一个已安装的徽章包（订阅地址或内置标识 + 缓存的规则）。 */
data class MediaBadgePack(
    val url: String,
    val name: String,
    val enabled: Boolean,
    val groupCount: Int,
    val rules: List<MediaBadgeRule>,
    val groups: List<MediaBadgeGroup> = emptyList(),
    val builtin: Boolean = false,
)

/** 商店里一个可安装的徽章包条目。 */
data class MediaBadgeShopPack(
    val name: String,
    val url: String,
    val description: String,
    val ruleCount: Int,
    val groupCount: Int,
    val builtin: Boolean = false,
)

/** 徽章预览搜索的一条命中（带所属包名，方便区分同名徽章）。 */
data class MediaBadgeRuleHit(
    val packName: String,
    val packUrl: String,
    val rule: MediaBadgeRule,
)

/** 分组/单枚开关与置顶分组的持久化状态。键格式：包地址|分组id（单枚再加|规则id）。 */
data class MediaBadgeToggles(
    val disabledGroups: Set<String> = emptySet(),
    val disabledRules: Set<String> = emptySet(),
    val pinnedGroups: List<String> = emptyList(),
)

/** 影视徽章全部设置（照模板默认值，KV 持久化，StateFlow 供设置页/播放页订阅）。 */
data class MediaBadgeSettings(
    val enabled: Boolean = true,
    val playerShow: Boolean = true,
    val followControls: Boolean = true,
    val multiPack: Boolean = false,
    val showAdultRelease: Boolean = true,
    val badgeSizeDp: Int = 26,
    val studioPercent: Int = 80,
    val doubleRow: Boolean = true,
    val perRowMax: Int = 6,
    val autoCarousel: Boolean = true,
    val carouselSec: Int = 2,
    val perPageMax: Int = 12,
    val onDemand: Boolean = true,
    val autoUpdate: Boolean = true,
    val currentPackUrl: String = "",
    /** 大小统一：开=统一槽位整齐排；关=按原图比例宽槽、少缩小。 */
    val uniformSize: Boolean = true,
    /** 徽章圆角 dp（图片裁切与自家原生徽章形状）。 */
    val cornerRadiusDp: Int = 6,
    /** 不透明度百分比 30–100。 */
    val opacityPercent: Int = 100,
    /** 字体大小百分比 70–130（自家原生徽章与加载失败文字标）。 */
    val fontPercent: Int = 100,
    /** 排列顺序：0 置顶优先 / 1 类型顺序 / 2 包内顺序。 */
    val orderMode: Int = 0,
)

/** 匹配命中的排序中间结果（置顶组优先，其次包顺序、包内顺序）。 */
private data class SearchHit(
    val hit: MediaBadgeRuleHit,
    val groupRank: Int,
    val packIndex: Int,
    val ruleIndex: Int,
)

private data class MatchHit(
    val rule: MediaBadgeRule,
    val pinned: Int,
    val groupRank: Int,
    val packIndex: Int,
    val ruleIndex: Int,
)

/**
 * 媒体徽章（影视徽章包）：订阅 JSON（groups/filters 结构，filter 含
 * pattern/imageURL/name/isEnabled），按 pattern 正则匹配资源名显示徽章图
 * （4K/HDR/杜比/蓝光等）。包内容拉取后整包缓存在 KV，离线也能用；
 * 同一地址重复添加会刷新该包。匹配全程防崩：坏正则跳过、条数封顶。
 *
 * 内置包：Glass（assets/badges/glass.json，来源 ReDeasney/bandages，MIT），
 * 首次使用自动装上并设为当前包；用户删掉后不再自动塞回，商店里可重新安装。
 * 商店包均为实测可拉取的 jsDelivr 地址，图片同样走 cdn.jsdelivr.net。
 */
object MediaBadges {

    /** 内置包标识（不是网络地址，规则来自 assets）。 */
    const val BUILTIN_URL = "builtin://glass"
    const val BUILTIN_NAME = "内置基础包 · Glass"
    private const val BUILTIN_ASSET = "badges/glass.json"

    /** Glass 订阅版地址（商店条目；内置版在时不重复安装）。 */
    const val GLASS_URL =
        "https://cdn.jsdelivr.net/gh/ReDeasney/bandages@main/cdn/Glass.json"

    /** 自家六套原生绘制徽章包（assets 内置，离线可用，不走图片网络）。 */
    data class BuiltinSpec(val url: String, val name: String, val asset: String, val description: String)

    val OWN_PACKS: List<BuiltinSpec> = listOf(
        BuiltinSpec("builtin://own-colorful", "星影多彩（自家）", "badges/own-colorful.json",
            "自家整合包：透明字标样式，彩色字加小字副标，默认就用这套"),
        BuiltinSpec("builtin://own-clear", "透明字标（自家）", "badges/own-clear.json",
            "自家做的：透明底字标，白字主标加彩色小字副标"),
        BuiltinSpec("builtin://own-rainbow", "彩虹胶囊（自家）", "badges/own-rainbow.json",
            "自家做的：彩色渐变胶囊，白字大标"),
        BuiltinSpec("builtin://own-neon", "霓虹描边（自家）", "badges/own-neon.json",
            "自家做的：深底霓虹边框发光字"),
        BuiltinSpec("builtin://own-gold", "金色典藏（自家）", "badges/own-gold.json",
            "自家做的：黑金奖项风，金字金边"),
        BuiltinSpec("builtin://own-graffiti", "涂鸦街头（自家）", "badges/own-graffiti.json",
            "自家做的：涂鸦粗字斜排，颜色跳"),
        BuiltinSpec("builtin://own-candy", "糖果贴纸（自家）", "badges/own-candy.json",
            "自家做的：马卡龙浅底贴纸，深色字"),
    )

    const val OWN_DEFAULT_URL = "builtin://own-colorful"

    /** Obsidian 黑金订阅（自家仓库 jsDelivr，放商店里想用再装）。 */
    const val OBSIDIAN_URL =
        "https://cdn.jsdelivr.net/gh/695523598/CatTV@main/obsidian-badges.json"
    const val OBSIDIAN_NAME = "Obsidian 黑金"

    /** 设置页效果预览用的示例文件名。 */
    const val PREVIEW_SAMPLE =
        "流浪地球2.2023.2160p.WEB-DL.H265.Dolby.Vision.Atmos.中字.mkv"

    /** 商店预置包（均已实测 jsDelivr 可拉取、图片走 cdn.jsdelivr.net）。 */
    val SHOP_PACKS: List<MediaBadgeShopPack> = OWN_PACKS.map { spec ->
        MediaBadgeShopPack(
            name = spec.name,
            url = spec.url,
            description = spec.description + " · 已内置，离线可用",
            ruleCount = 441,
            groupCount = 25,
            builtin = true,
        )
    } + listOf(
        MediaBadgeShopPack(
            name = "Glass",
            url = GLASS_URL,
            description = "深色胶囊彩色字 · 已内置一份，删掉后可在这里装回",
            ruleCount = 352,
            groupCount = 22,
            builtin = true,
        ),
        MediaBadgeShopPack(
            name = "Pixel",
            url = "https://cdn.jsdelivr.net/gh/ReDeasney/bandages@main/cdn/Pixel.json",
            description = "像素复古风胶囊徽章",
            ruleCount = 352,
            groupCount = 22,
        ),
        MediaBadgeShopPack(
            name = "Vertigo",
            url = "https://cdn.jsdelivr.net/gh/ReDeasney/bandages@main/cdn/Vertigo.json",
            description = "霓虹描边风胶囊徽章",
            ruleCount = 352,
            groupCount = 22,
        ),
        MediaBadgeShopPack(
            name = "Monster",
            url = "https://cdn.jsdelivr.net/gh/ReDeasney/bandages@main/cdn/Monster.json",
            description = "漫画粗边风胶囊徽章",
            ruleCount = 352,
            groupCount = 22,
        ),
        MediaBadgeShopPack(
            name = "Retro",
            url = "https://cdn.jsdelivr.net/gh/ReDeasney/bandages@main/cdn/Retro.json",
            description = "复古配色胶囊徽章",
            ruleCount = 352,
            groupCount = 22,
        ),
        MediaBadgeShopPack(
            name = OBSIDIAN_NAME,
            url = OBSIDIAN_URL,
            description = "黑金胶囊风（SVG 图）",
            ruleCount = 260,
            groupCount = 15,
        ),
    )

    private const val MAX_RULES_PER_PACK = 5000
    private const val MAX_SCAN_RULES = 12000
    private const val MAX_TEXT_LENGTH = 600
    private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L

    // ---- 设置 ----

    private val mutableSettings = MutableStateFlow(loadSettings())
    val settingsFlow: StateFlow<MediaBadgeSettings> = mutableSettings

    val settings: MediaBadgeSettings
        get() = mutableSettings.value

    /** 媒体徽章总开关，默认开（与旧版 media_badges_enabled 同键兼容）。 */
    var enabled: Boolean
        get() = mutableSettings.value.enabled
        set(value) = updateSettings { it.copy(enabled = value) }

    private val mutableEnabled = MutableStateFlow(mutableSettings.value.enabled)
    val enabledFlow: StateFlow<Boolean> = mutableEnabled

    fun updateSettings(transform: (MediaBadgeSettings) -> MediaBadgeSettings) {
        val next = transform(mutableSettings.value).let {
            it.copy(
                badgeSizeDp = it.badgeSizeDp.coerceIn(14, 40),
                studioPercent = it.studioPercent.coerceIn(40, 120),
                perRowMax = it.perRowMax.coerceIn(3, 16),
                carouselSec = it.carouselSec.coerceIn(1, 10),
                perPageMax = it.perPageMax.coerceIn(4, 24),
                cornerRadiusDp = it.cornerRadiusDp.coerceIn(0, 16),
                opacityPercent = it.opacityPercent.coerceIn(30, 100),
                fontPercent = it.fontPercent.coerceIn(70, 130),
                orderMode = it.orderMode.coerceIn(0, 2),
            )
        }
        mutableSettings.value = next
        mutableEnabled.value = next.enabled
        saveSettings(next)
    }

    private fun loadSettings(): MediaBadgeSettings = try {
        // 一次性迁移（双排徽章）：升级后默认双排、每排6、每页12
        // （一行十个太长，用户定每排六个）；迁移后用户再改不再覆盖，
        // 设置里每排/每页滑杆仍可调。
        val migrated = KV.get(KVKeys.MEDIA_BADGES_DOUBLE_ROW_V2, false)
        if (!migrated) {
            KV.put(KVKeys.MEDIA_BADGES_DOUBLE_ROW_V2, true)
            KV.put(KVKeys.MEDIA_BADGES_DOUBLE_ROW, true)
            KV.put(KVKeys.MEDIA_BADGES_PER_ROW_MAX, 6)
            KV.put(KVKeys.MEDIA_BADGES_PER_PAGE_MAX, 12)
        }
        MediaBadgeSettings(
            enabled = KV.get(KVKeys.MEDIA_BADGES_ENABLED, true),
            playerShow = KV.get(KVKeys.MEDIA_BADGES_PLAYER_SHOW, true),
            followControls = KV.get(KVKeys.MEDIA_BADGES_FOLLOW_CONTROLS, true),
            multiPack = KV.get(KVKeys.MEDIA_BADGES_MULTI_PACK, false),
            showAdultRelease = KV.get(KVKeys.MEDIA_BADGES_SHOW_ADULT_RELEASE, true),
            badgeSizeDp = KV.get(KVKeys.MEDIA_BADGES_SIZE_DP, 26),
            studioPercent = KV.get(KVKeys.MEDIA_BADGES_STUDIO_PERCENT, 80),
            doubleRow = KV.get(KVKeys.MEDIA_BADGES_DOUBLE_ROW, true),
            perRowMax = KV.get(KVKeys.MEDIA_BADGES_PER_ROW_MAX, 6),
            autoCarousel = KV.get(KVKeys.MEDIA_BADGES_AUTO_CAROUSEL, true),
            carouselSec = KV.get(KVKeys.MEDIA_BADGES_CAROUSEL_SEC, 2),
            perPageMax = KV.get(KVKeys.MEDIA_BADGES_PER_PAGE_MAX, 12),
            onDemand = KV.get(KVKeys.MEDIA_BADGES_ON_DEMAND, true),
            autoUpdate = KV.get(KVKeys.MEDIA_BADGES_AUTO_UPDATE, true),
            currentPackUrl = KV.get(KVKeys.MEDIA_BADGES_CURRENT_PACK, ""),
            uniformSize = KV.get(KVKeys.MEDIA_BADGES_UNIFORM_SIZE, true),
            cornerRadiusDp = KV.get(KVKeys.MEDIA_BADGES_CORNER_RADIUS_DP, 6),
            opacityPercent = KV.get(KVKeys.MEDIA_BADGES_OPACITY_PERCENT, 100),
            fontPercent = KV.get(KVKeys.MEDIA_BADGES_FONT_PERCENT, 100),
            orderMode = KV.get(KVKeys.MEDIA_BADGES_ORDER_MODE, 0),
        )
    } catch (e: Exception) {
        MediaBadgeSettings()
    }

    private fun saveSettings(value: MediaBadgeSettings) {
        try {
            KV.put(KVKeys.MEDIA_BADGES_ENABLED, value.enabled)
            KV.put(KVKeys.MEDIA_BADGES_PLAYER_SHOW, value.playerShow)
            KV.put(KVKeys.MEDIA_BADGES_FOLLOW_CONTROLS, value.followControls)
            KV.put(KVKeys.MEDIA_BADGES_MULTI_PACK, value.multiPack)
            KV.put(KVKeys.MEDIA_BADGES_SHOW_ADULT_RELEASE, value.showAdultRelease)
            KV.put(KVKeys.MEDIA_BADGES_SIZE_DP, value.badgeSizeDp)
            KV.put(KVKeys.MEDIA_BADGES_STUDIO_PERCENT, value.studioPercent)
            KV.put(KVKeys.MEDIA_BADGES_DOUBLE_ROW, value.doubleRow)
            KV.put(KVKeys.MEDIA_BADGES_PER_ROW_MAX, value.perRowMax)
            KV.put(KVKeys.MEDIA_BADGES_AUTO_CAROUSEL, value.autoCarousel)
            KV.put(KVKeys.MEDIA_BADGES_CAROUSEL_SEC, value.carouselSec)
            KV.put(KVKeys.MEDIA_BADGES_PER_PAGE_MAX, value.perPageMax)
            KV.put(KVKeys.MEDIA_BADGES_ON_DEMAND, value.onDemand)
            KV.put(KVKeys.MEDIA_BADGES_AUTO_UPDATE, value.autoUpdate)
            KV.put(KVKeys.MEDIA_BADGES_CURRENT_PACK, value.currentPackUrl)
            KV.put(KVKeys.MEDIA_BADGES_UNIFORM_SIZE, value.uniformSize)
            KV.put(KVKeys.MEDIA_BADGES_CORNER_RADIUS_DP, value.cornerRadiusDp)
            KV.put(KVKeys.MEDIA_BADGES_OPACITY_PERCENT, value.opacityPercent)
            KV.put(KVKeys.MEDIA_BADGES_FONT_PERCENT, value.fontPercent)
            KV.put(KVKeys.MEDIA_BADGES_ORDER_MODE, value.orderMode)
        } catch (e: Exception) {
            // KV 未就绪时只保留内存状态，不崩
        }
    }

    // ---- 已安装包 ----

    private val mutablePacks = MutableStateFlow(loadPacks())
    val packsFlow: StateFlow<List<MediaBadgePack>> = mutablePacks

    @Volatile
    private var builtinChecked = false

    /**
     * 首次使用把内置 Glass 装上（默认当前包、默认启用）。
     * 用户删掉后 KV 标记为 removed，不再自动塞回；商店里可重新安装。
     * App 上下文未就绪时下次调用再试（设置页/播放页/匹配都会调）。
     */
    @Volatile
    private var builtinLoading = false

    fun ensureBuiltin() {
        if (builtinChecked || builtinLoading) return
        // 首次读 assets+解析 352 条+整包写 KV 是重活，ensureBuiltin
        // 会被播放页组合/match 在主线程调用，改后台线程装，
        // 装好 packsFlow 更新、界面自动刷新，不卡主线程。
        builtinLoading = true
        Thread {
            try {
                ensureBuiltinInternal()
            } finally {
                builtinLoading = false
            }
        }.start()
    }

    private fun ensureBuiltinInternal() {
        if (builtinChecked) return
        synchronized(this) {
            if (builtinChecked) return
            val state = try {
                KV.get(KVKeys.MEDIA_BADGES_BUILTIN_STATE, "")
            } catch (e: Exception) {
                ""
            }
            val removedOwn = try {
                KV.get(KVKeys.MEDIA_BADGES_OWN_REMOVED, "")
                    .split(",").filter { it.isNotBlank() }.toSet()
            } catch (e: Exception) {
                emptySet()
            }
            var packs = mutablePacks.value
            val rawByUrl = HashMap<String, String>()
            var addedOwnDefault = false
            // Glass 内置包（用户删过就不再塞回）
            if (state != "removed" && packs.none { it.url == BUILTIN_URL }) {
                val body = readAsset(BUILTIN_ASSET) ?: return
                val pack = try {
                    parsePack(BUILTIN_URL, BUILTIN_NAME, body).copy(builtin = true)
                } catch (e: Exception) {
                    null
                }
                if (pack != null && pack.rules.isNotEmpty()) {
                    packs = listOf(pack) + packs
                    rawByUrl[BUILTIN_URL] = body
                }
            }
            try {
                KV.put(KVKeys.MEDIA_BADGES_BUILTIN_STATE, "installed")
            } catch (e: Exception) {
                // 忽略
            }
            // 自家套装：缺哪套补哪套（用户删过的记在 removed 名单里，不再塞回）；
            // 已装的自家包用 assets 新版刷新规则（多彩配色升级，保留启用状态），
            // 不然老用户缓存的旧配色永远不变
            for (spec in OWN_PACKS) {
                if (spec.url in removedOwn) continue
                val body = readAsset(spec.asset) ?: return
                val pack = try {
                    parsePack(spec.url, spec.name, body).copy(builtin = true)
                } catch (e: Exception) {
                    null
                } ?: continue
                if (pack.rules.isEmpty()) continue
                val existingIndex = packs.indexOfFirst { it.url == spec.url }
                if (existingIndex >= 0) {
                    val existing = packs[existingIndex]
                    val refreshed = pack.copy(enabled = existing.enabled)
                    if (existing.rules != refreshed.rules ||
                        existing.name != refreshed.name
                    ) {
                        packs = packs.toMutableList().also {
                            it[existingIndex] = refreshed
                        }
                        rawByUrl[spec.url] = body
                    }
                } else {
                    packs = listOf(pack) + packs
                    rawByUrl[spec.url] = body
                    if (spec.url == OWN_DEFAULT_URL) addedOwnDefault = true
                }
            }
            if (rawByUrl.isNotEmpty()) savePacks(packs, rawJsonByUrl = rawByUrl)
            // 星影多彩整合包首次装上时：当前是空的/黑金/Glass/旧默认透明字标
            // 就切到多彩包，颜色鲜艳不单调；用户自己选过别的包则不动
            val currentUrl = mutableSettings.value.currentPackUrl
            if (addedOwnDefault &&
                (currentUrl.isBlank() || currentUrl == OBSIDIAN_URL ||
                    currentUrl == BUILTIN_URL || currentUrl == "builtin://own-clear")
            ) {
                updateSettings { it.copy(currentPackUrl = OWN_DEFAULT_URL) }
            } else if (currentUrl.isBlank() && packs.isNotEmpty()) {
                updateSettings { it.copy(currentPackUrl = packs.first().url) }
            }
            builtinChecked = true
        }
    }

    /** 从商店重新安装内置包（Glass 或自家六套，离线读 assets，不走网络）。 */
    fun installBuiltin(): Result<MediaBadgePack> = installBuiltinPack(BUILTIN_URL)

    fun installBuiltinPack(url: String): Result<MediaBadgePack> {
        mutablePacks.value.firstOrNull { it.url == url }?.let {
            return Result.success(it)
        }
        val spec = OWN_PACKS.firstOrNull { it.url == url }
        val asset = spec?.asset ?: if (url == BUILTIN_URL) BUILTIN_ASSET else null
            ?: return Result.failure(IllegalStateException("不是内置徽章包"))
        val name = spec?.name ?: BUILTIN_NAME
        val body = readAsset(asset)
            ?: return Result.failure(IllegalStateException("内置徽章包读取失败"))
        val pack = try {
            parsePack(url, name, body).copy(builtin = true)
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("内置徽章包解析失败"))
        }
        if (pack.rules.isEmpty()) {
            return Result.failure(IllegalStateException("内置徽章包没有可用规则"))
        }
        savePacks(
            listOf(pack) + mutablePacks.value,
            rawJsonByUrl = mapOf(url to body),
        )
        try {
            if (url == BUILTIN_URL) {
                KV.put(KVKeys.MEDIA_BADGES_BUILTIN_STATE, "installed")
            } else {
                val removed = KV.get(KVKeys.MEDIA_BADGES_OWN_REMOVED, "")
                    .split(",").filter { it.isNotBlank() && it != url }
                KV.put(KVKeys.MEDIA_BADGES_OWN_REMOVED, removed.joinToString(","))
            }
        } catch (e: Exception) {
            // 忽略
        }
        if (mutableSettings.value.currentPackUrl.isBlank()) {
            updateSettings { it.copy(currentPackUrl = url) }
        }
        return Result.success(pack)
    }

    private fun readAsset(asset: String): String? = try {
        val context = AppContextHolder.context() ?: return null
        context.assets.open(asset).bufferedReader().use { it.readText() }
    } catch (e: Exception) {
        null
    }

    /** 当前包（设置里选的；没选或已被删时退到第一个启用的包，再退到第一个包）。 */
    fun currentPack(): MediaBadgePack? {
        val packs = mutablePacks.value
        val url = mutableSettings.value.currentPackUrl
        return packs.firstOrNull { it.url == url }
            ?: packs.firstOrNull { it.enabled }
            ?: packs.firstOrNull()
    }

    fun setCurrentPack(url: String) {
        // 设为当前的同时启用该包，免得单包模式下当前包是关的、什么都不出
        val packs = mutablePacks.value.map {
            if (it.url == url && !it.enabled) it.copy(enabled = true) else it
        }
        if (packs != mutablePacks.value) savePacks(packs)
        updateSettings { it.copy(currentPackUrl = url) }
    }

    /** 置顶一个包（多包匹配时排在前面，同名徽章优先用它的样式）。 */
    fun pinPack(url: String) {
        val packs = mutablePacks.value
        val target = packs.firstOrNull { it.url == url } ?: return
        savePacks(listOf(target) + packs.filter { it.url != url })
    }

    // ---- 分组/单枚开关与置顶 ----

    private val mutableToggles = MutableStateFlow(loadToggles())
    val togglesFlow: StateFlow<MediaBadgeToggles> = mutableToggles

    private fun groupKey(packUrl: String, groupId: String) = "$packUrl|$groupId"

    private fun ruleKey(packUrl: String, groupId: String, ruleId: String) =
        "$packUrl|$groupId|$ruleId"

    fun isGroupEnabled(packUrl: String, groupId: String): Boolean =
        groupKey(packUrl, groupId) !in mutableToggles.value.disabledGroups

    fun setGroupEnabled(packUrl: String, groupId: String, enabled: Boolean) {
        val key = groupKey(packUrl, groupId)
        val next = mutableToggles.value.let {
            it.copy(
                disabledGroups = if (enabled) it.disabledGroups - key
                else it.disabledGroups + key,
            )
        }
        saveToggles(next)
    }

    fun isRuleEnabled(rule: MediaBadgeRule): Boolean =
        ruleKey(rule.packUrl, rule.groupId, rule.id) !in mutableToggles.value.disabledRules

    fun setRuleEnabled(rule: MediaBadgeRule, enabled: Boolean) {
        val key = ruleKey(rule.packUrl, rule.groupId, rule.id)
        val next = mutableToggles.value.let {
            it.copy(
                disabledRules = if (enabled) it.disabledRules - key
                else it.disabledRules + key,
            )
        }
        saveToggles(next)
    }

    fun isGroupPinned(packUrl: String, groupId: String): Boolean =
        groupKey(packUrl, groupId) in mutableToggles.value.pinnedGroups

    fun setGroupPinned(packUrl: String, groupId: String, pinned: Boolean) {
        val key = groupKey(packUrl, groupId)
        val next = mutableToggles.value.let {
            it.copy(
                pinnedGroups = if (pinned) {
                    listOf(key) + it.pinnedGroups.filter { pinnedKey -> pinnedKey != key }
                } else {
                    it.pinnedGroups.filter { pinnedKey -> pinnedKey != key }
                },
            )
        }
        saveToggles(next)
    }

    private fun loadToggles(): MediaBadgeToggles = try {
        MediaBadgeToggles(
            disabledGroups = parseStringArray(
                KV.get(KVKeys.MEDIA_BADGES_DISABLED_GROUPS, ""),
            ).toSet(),
            disabledRules = parseStringArray(
                KV.get(KVKeys.MEDIA_BADGES_DISABLED_RULES, ""),
            ).toSet(),
            pinnedGroups = parseStringArray(
                KV.get(KVKeys.MEDIA_BADGES_PINNED_GROUPS, ""),
            ),
        )
    } catch (e: Exception) {
        MediaBadgeToggles()
    }

    private fun saveToggles(value: MediaBadgeToggles) {
        mutableToggles.value = value
        try {
            KV.put(
                KVKeys.MEDIA_BADGES_DISABLED_GROUPS,
                JSONArray(value.disabledGroups.toList()).toString(),
            )
            KV.put(
                KVKeys.MEDIA_BADGES_DISABLED_RULES,
                JSONArray(value.disabledRules.toList()).toString(),
            )
            KV.put(
                KVKeys.MEDIA_BADGES_PINNED_GROUPS,
                JSONArray(value.pinnedGroups).toString(),
            )
        } catch (e: Exception) {
            // KV 未就绪时只保留内存状态
        }
    }

    private fun parseStringArray(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---- 自定义徽章源（同步到商店的列表） ----

    private val mutableCustomShop = MutableStateFlow(loadCustomShop())
    val customShopFlow: StateFlow<List<MediaBadgeShopPack>> = mutableCustomShop

    /** 把自定义地址同步到商店列表（持久化，商店页会出现这一条）。 */
    fun addCustomShop(url: String): Result<MediaBadgeShopPack> {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("地址要以 http:// 或 https:// 开头"))
        }
        if (SHOP_PACKS.any { it.url == cleanUrl }) {
            return Result.failure(IllegalStateException("这个包商店里已经有了"))
        }
        mutableCustomShop.value.firstOrNull { it.url == cleanUrl }?.let {
            return Result.success(it)
        }
        val entry = MediaBadgeShopPack(
            name = deriveNameFromUrl(cleanUrl),
            url = cleanUrl,
            description = "自定义徽章源",
            ruleCount = 0,
            groupCount = 0,
        )
        saveCustomShop(mutableCustomShop.value + entry)
        return Result.success(entry)
    }

    fun removeCustomShop(url: String) {
        saveCustomShop(mutableCustomShop.value.filter { it.url != url })
    }

    /** 移除自定义目录：清掉全部自定义商店条目（已安装的包不受影响）。 */
    fun clearCustomShop() {
        saveCustomShop(emptyList())
    }

    private fun loadCustomShop(): List<MediaBadgeShopPack> = try {
        val raw = KV.get(KVKeys.MEDIA_BADGES_CUSTOM_SHOP, "")
        if (raw.isBlank()) {
            emptyList()
        } else {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val url = item.optString("url")
                if (url.isBlank()) return@mapNotNull null
                MediaBadgeShopPack(
                    name = item.optString("name").ifBlank { deriveNameFromUrl(url) },
                    url = url,
                    description = item.optString("description").ifBlank { "自定义徽章源" },
                    ruleCount = item.optInt("ruleCount", 0),
                    groupCount = item.optInt("groupCount", 0),
                )
            }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun saveCustomShop(list: List<MediaBadgeShopPack>) {
        mutableCustomShop.value = list
        try {
            val array = JSONArray()
            list.forEach { entry ->
                array.put(
                    JSONObject()
                        .put("name", entry.name)
                        .put("url", entry.url)
                        .put("description", entry.description)
                        .put("ruleCount", entry.ruleCount)
                        .put("groupCount", entry.groupCount),
                )
            }
            KV.put(KVKeys.MEDIA_BADGES_CUSTOM_SHOP, array.toString())
        } catch (e: Exception) {
            // KV 未就绪时只保留内存状态
        }
    }

    // ---- 匹配 ----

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
            if (regexCache.size > 8000) regexCache.clear()
            regexCache[pattern] = compiled
            compiled
        }
    }

    /**
     * 按资源名匹配徽章：默认只用当前包，保证一排徽章同一种外观风格，
     * 不把 Glass/Pixel/Monster 等不同包的徽章混在一排。
     * 多包匹配开时也以当前包为主：其他包只补当前包没匹配到的类型缺口，
     * 同名去重保留当前包那枚，尽量不混风格。
     * 分组/单枚关掉的不出；置顶分组排最前，其余保持包内自然顺序；
     * 显示18+及发行组关时过滤相关分组/规则。总开关关或无包时返回空。
     */
    fun match(text: String?, limit: Int = 12): List<MediaBadgeRule> {
        ensureBuiltin()
        val currentSettings = mutableSettings.value
        if (!currentSettings.enabled || text.isNullOrBlank() || limit <= 0) {
            return emptyList()
        }
        val target = text.take(MAX_TEXT_LENGTH)
        // 当前包排最前（多包时它决定风格，其他包只补缺口）
        val current = currentPack()?.takeIf { it.enabled }
        val packs = if (currentSettings.multiPack) {
            listOfNotNull(current) +
                mutablePacks.value.filter { it.enabled && it.url != current?.url }
        } else {
            listOfNotNull(current)
        }
        if (packs.isEmpty()) return emptyList()
        val toggles = mutableToggles.value
        val pinnedRank = toggles.pinnedGroups.withIndex()
            .associate { (index, key) -> key to index }

        val hits = ArrayList<MatchHit>()
        var scanned = 0
        packs.forEachIndexed { packIndex, pack ->
            val groupIndexById = pack.groups.withIndex()
                .associate { (index, group) -> group.id to index }
            pack.rules.forEachIndexed { ruleIndex, rule ->
                if (scanned >= MAX_SCAN_RULES) return@forEachIndexed
                scanned++
                if (!currentSettings.showAdultRelease && isAdultOrRelease(rule)) {
                    return@forEachIndexed
                }
                if (groupKey(pack.url, rule.groupId) in toggles.disabledGroups) {
                    return@forEachIndexed
                }
                if (ruleKey(pack.url, rule.groupId, rule.id) in toggles.disabledRules) {
                    return@forEachIndexed
                }
                val regex = regexOf(rule.pattern) ?: return@forEachIndexed
                val hit = try {
                    regex.containsMatchIn(target)
                } catch (e: Exception) {
                    false
                }
                if (hit) {
                    hits.add(
                        MatchHit(
                            rule = rule,
                            pinned = pinnedRank[groupKey(pack.url, rule.groupId)]
                                ?: Int.MAX_VALUE,
                            groupRank = groupTypeRank(
                                rule,
                                groupIndexById[rule.groupId] ?: Int.MAX_VALUE / 2,
                            ),
                            packIndex = packIndex,
                            ruleIndex = ruleIndex,
                        ),
                    )
                }
            }
        }
        // 多包补缺口：当前包已匹配到的类型，其他包同类型徽章不再进来混风格；
        // 当前包没匹配到的类型才由其他包补上。
        val primaryTypes = hits.filter { it.packIndex == 0 }
            .map { it.groupRank }.toSet()
        val effectiveHits = if (packs.size > 1) {
            hits.filter { it.packIndex == 0 || it.groupRank !in primaryTypes }
        } else {
            hits
        }
        val seen = HashSet<String>()
        // 排列顺序设置：0 置顶优先（默认）/ 1 类型顺序（同类型归拢）/ 2 包内顺序
        val orderComparator = when (currentSettings.orderMode) {
            1 -> compareBy<MatchHit>(
                { it.pinned }, { it.groupRank }, { it.packIndex }, { it.ruleIndex },
            )
            2 -> compareBy<MatchHit>({ it.packIndex }, { it.ruleIndex })
            else -> compareBy<MatchHit>({ it.pinned }, { it.packIndex }, { it.ruleIndex })
        }
        return effectiveHits
            .sortedWith(orderComparator)
            .map { it.rule }
            .filter { seen.add(it.name.trim().lowercase()) }
            .take(limit)
    }

    /** 18+ / 发行组判定：分组名或规则名带相关词（Release Source 是片源组，不算发行组）。 */
    private fun isAdultOrRelease(rule: MediaBadgeRule): Boolean {
        val group = rule.groupName.lowercase()
        val name = rule.name.lowercase()
        return group.contains("release group") ||
            group.contains("发行") ||
            group.contains("adult") ||
            group.contains("18+") ||
            name.contains("18+") ||
            name.contains("adult") ||
            name.contains("发行组")
    }

    /**
     * 徽章类型顺序（同类型归拢排序用）：以徽章包 groups 的分组类型为准，
     * 不同包的同类分组（Resolution/分辨率、Streaming/流媒体平台等）映射到
     * 同一序号，多包匹配时同类型徽章排在一起；认不出的分组排后面，
     * 按它在包内的分组顺序（[groupIndexInPack]）。
     */
    fun groupTypeRank(rule: MediaBadgeRule, groupIndexInPack: Int = Int.MAX_VALUE / 2): Int {
        val group = rule.groupName.lowercase()
        return when {
            group.contains("resolution") || group.contains("分辨率") -> 0
            group.contains("release source") || group == "source" ||
                group.contains("片源") -> 1
            group.contains("disc capacity") || group.contains("容量") -> 2
            group.contains("dynamic range") || group.contains("动态范围") ||
                group.contains("3d") -> 3
            group.contains("dolby vision") || group.contains("杜比视界") -> 4
            group.contains("video codec") || group.contains("视频编码") -> 5
            group.contains("container") || group.contains("容器") ||
                group.contains("封装") -> 6
            group.contains("bit depth") || group.contains("位深") -> 7
            group.contains("color space") || group.contains("色彩") -> 8
            group.contains("audio codec") || group.contains("音频编码") -> 9
            group.contains("audio channel") || group.contains("声道") -> 10
            group.contains("frame rate") || group.contains("帧率") -> 11
            group.contains("edition region") || group.contains("地区") -> 18
            group.contains("edition") || group.contains("imax") ||
                group.contains("版本") -> 12
            group.contains("streaming") || group.contains("流媒体") ||
                group.contains("平台") -> 13
            group.contains("subtitle format") || group.contains("字幕格式") -> 16
            group.contains("subtitle mount") || group.contains("字幕挂载") -> 17
            group.contains("subtitle") || group.contains("字幕") -> 15
            group.contains("audio language") || group.contains("language") ||
                group.contains("语言") || group.contains("audio & subs") -> 14
            group.contains("enhancement") || group.contains("status") ||
                group.contains("debrid") || group.contains("增强") -> 19
            group.contains("release group") || group.contains("发行") -> 20
            group.contains("fansub") || group.contains("字幕组") -> 21
            group.contains("adult") || group.contains("18+") -> 22
            else -> 100 + groupIndexInPack.coerceIn(0, 900)
        }
    }

    /**
     * 徽章分组中文显示名：徽章包分组名多为英文（Resolution/Streaming 等），
     * 设置页分组列表/详情标题统一翻成中文给用户看。只改显示，内部
     * groupId/groupName 原样不动，匹配、排序、开关持久化都不受影响。
     * 带包名前缀的（Obsidian · Resolution、心悦大包 · 制作组 Release Group）
     * 前缀保留、后半截翻译；中英混排的去掉尾巴英文；认不出的英文分组
     * 按关键词归类，实在认不出显示「其他分组」，不露英文。
     */
    fun groupDisplayName(name: String): String {
        val raw = name.trim()
        if (raw.isEmpty()) return "未分组"
        if (raw.contains(" · ")) {
            val prefix = raw.substringBefore(" · ").trim()
            val rest = raw.substringAfter(" · ").trim()
            val prefixDisplay = when (prefix.lowercase()) {
                "obsidian" -> "黑金"
                else -> if (prefix.any { it in '\u4e00'..'\u9fff' }) {
                    prefix
                } else {
                    groupDisplayName(prefix)
                }
            }
            return "$prefixDisplay · ${groupDisplayName(rest)}"
        }
        GROUP_NAME_ZH[raw.lowercase()]?.let { return it }
        if (raw.any { it in '\u4e00'..'\u9fff' }) {
            // 中英混排（制作组 Release Group）：去掉尾巴英文，只留中文部分
            return raw.replace(Regex("""\s+[A-Za-z][A-Za-z &+()/-]*$"""), "")
                .trim().ifEmpty { raw }
        }
        val group = raw.lowercase()
        return when {
            group.contains("resolution") -> "分辨率"
            group.contains("release source") || group.contains("source") -> "片源"
            group.contains("disc") || group.contains("capacity") -> "光盘容量"
            group.contains("dolby vision") -> "杜比视界规格"
            group.contains("dynamic range") -> "动态范围"
            group.contains("video codec") -> "视频编码"
            group.contains("container") -> "封装容器"
            group.contains("bit depth") -> "位深"
            group.contains("color") || group.contains("chroma") -> "色彩空间"
            group.contains("audio codec") -> "音频编码"
            group.contains("audio channel") || group.contains("channel") -> "声道"
            group.contains("frame rate") -> "帧率"
            group.contains("uncut") -> "未删减"
            group.contains("edition region") || group.contains("region") -> "版本地区"
            group.contains("edition") || group.contains("cut") ||
                group.contains("imax") -> "版本"
            group.contains("streaming") || group.contains("platform") -> "流媒体平台"
            group.contains("subtitle format") -> "字幕格式"
            group.contains("subtitle mount") -> "字幕挂载"
            group.contains("subtitle") || group.contains("subs") -> "字幕"
            group.contains("language") || group.contains("audio") -> "配音语言"
            group.contains("enhancement") || group.contains("status") ||
                group.contains("debrid") || group.contains("caching") -> "增强与状态"
            group.contains("release group") -> "发行组"
            group.contains("fansub") -> "字幕组"
            group.contains("studio") || group.contains("company") -> "厂牌"
            group.contains("genre") -> "类型"
            group.contains("award") || group.contains("chart") -> "奖项与榜单"
            group.contains("broadcast") || group.contains("3d") -> "3D与广播"
            group.contains("adult") || group.contains("18+") -> "成人"
            group.contains("quality") -> "画质"
            group.contains("format") -> "格式"
            group.contains("rating") || group.contains("age") -> "分级"
            group.contains("country") -> "国家地区"
            group.contains("original") -> "原创"
            group.contains("collection") -> "合集"
            group.contains("network") -> "电视网"
            group.contains("music") || group.contains("sound") -> "音乐音效"
            group.contains("dub") -> "配音"
            group.contains("remaster") || group.contains("restoration") -> "重制修复"
            group.contains("theatrical") -> "院线版"
            group.contains("extended") -> "加长版"
            else -> "其他分组"
        }
    }

    /** 常见徽章分组英文名 → 中文显示名（键为小写原名）。 */
    private val GROUP_NAME_ZH = mapOf(
        "resolution" to "分辨率",
        "source" to "片源",
        "release source" to "片源",
        "disc capacity" to "光盘容量",
        "dynamic range & 3d" to "动态范围与3D",
        "dynamic range" to "动态范围",
        "dynamic range & color" to "动态范围与色彩",
        "dolby vision profile" to "杜比视界规格",
        "dolby vision" to "杜比视界",
        "video codec" to "视频编码",
        "video codecs" to "视频编码",
        "container" to "封装容器",
        "containers" to "封装容器",
        "bit depth" to "位深",
        "color space & chroma" to "色彩空间",
        "color space" to "色彩空间",
        "audio codec" to "音频编码",
        "audio codecs" to "音频编码",
        "audio channels" to "声道",
        "audio channel" to "声道",
        "frame rate" to "帧率",
        "edition & imax" to "版本与IMAX",
        "editions & cuts" to "版本剪辑",
        "edition" to "版本",
        "streaming" to "流媒体平台",
        "streaming platforms" to "流媒体平台",
        "streaming platforms (logo only)" to "流媒体平台（仅标志）",
        "audio language" to "配音语言",
        "languages" to "语言",
        "language" to "语言",
        "subtitles" to "字幕",
        "subtitle" to "字幕",
        "subtitle format" to "字幕格式",
        "subtitle mount" to "字幕挂载",
        "edition region" to "版本地区",
        "enhancement & status" to "增强与状态",
        "debrid & caching" to "网盘缓存",
        "release group" to "发行组",
        "fansub group" to "字幕组",
        "studio" to "厂牌",
        "genre" to "类型",
        "awards & charts" to "奖项与榜单",
        "3d & broadcast" to "3D与广播",
        "audio & subs flags" to "音轨与字幕标志",
        "audio tech" to "音频技术",
        "video tech" to "视频技术",
        "adult" to "成人",
        "obsidian" to "黑金",
    )

    /** 电影公司/平台类徽章（播放页按电影公司图标百分比缩放）。 */
    fun isStudioRule(rule: MediaBadgeRule): Boolean {
        val group = rule.groupName.lowercase()
        if (group.contains("streaming") || group.contains("studio") ||
            group.contains("公司") || group.contains("厂牌") || group.contains("平台")
        ) {
            return true
        }
        val name = rule.name.lowercase()
        return STUDIO_NAMES.any { name == it || name.startsWith("$it ") }
    }

    private val STUDIO_NAMES = listOf(
        "netflix", "disney+", "disney", "hbo", "max", "apple tv+", "amazon",
        "prime video", "hulu", "paramount+", "peacock", "warner", "universal",
        "columbia", "paramount", "dreamworks", "pixar", "marvel", "a24",
        "腾讯视频", "爱奇艺", "优酷", "芒果tv", "哔哩哔哩", "bilibili",
    )

    /**
     * 分包预览的效果匹配：只拿指定包的规则匹配示例文件名，
     * 不看它是不是当前包/多包匹配选没选中、启没启用——预览就是看
     * 这个包长什么样。分组/单枚关掉的、18+及发行组过滤口径与正式
     * 匹配一致，置顶分组排前面，同名去重。
     */
    fun previewMatchInPack(
        packUrl: String,
        text: String = PREVIEW_SAMPLE,
        limit: Int = 12,
    ): List<MediaBadgeRule> {
        ensureBuiltin()
        if (text.isBlank() || limit <= 0) return emptyList()
        val pack = mutablePacks.value.firstOrNull { it.url == packUrl }
            ?: return emptyList()
        val currentSettings = mutableSettings.value
        val toggles = mutableToggles.value
        val pinnedRank = toggles.pinnedGroups.withIndex()
            .associate { (index, key) -> key to index }
        val target = text.take(MAX_TEXT_LENGTH)
        val seen = HashSet<String>()
        return pack.rules.withIndex()
            .filter { (_, rule) ->
                (currentSettings.showAdultRelease || !isAdultOrRelease(rule)) &&
                    groupKey(pack.url, rule.groupId) !in toggles.disabledGroups &&
                    ruleKey(pack.url, rule.groupId, rule.id) !in toggles.disabledRules &&
                    (regexOf(rule.pattern)?.let { regex ->
                        try {
                            regex.containsMatchIn(target)
                        } catch (e: Exception) {
                            false
                        }
                    } ?: false)
            }
            .sortedWith(
                compareBy(
                    { pinnedRank[groupKey(pack.url, it.value.groupId)] ?: Int.MAX_VALUE },
                    { it.index },
                ),
            )
            .map { it.value }
            .filter { seen.add(it.name.trim().lowercase()) }
            .take(limit)
    }

    /**
     * 徽章预览搜索：按名称/分组名找徽章（空查询=全部）。
     * [packUrl] 非空时只搜这一个包（分包预览，学人家按包分开看，
     * 不再所有包混在一起整个预览）；为空时搜全部已安装包。
     * 结果按类型分组顺序归拢（同类型相邻），预览页可直接按组展示。
     */
    fun searchRules(query: String, packUrl: String? = null): List<MediaBadgeRuleHit> {
        ensureBuiltin()
        val keyword = query.trim().lowercase()
        val result = ArrayList<SearchHit>()
        mutablePacks.value.forEachIndexed { packIndex, pack ->
            if (packUrl != null && pack.url != packUrl) return@forEachIndexed
            val groupIndexById = pack.groups.withIndex()
                .associate { (index, group) -> group.id to index }
            pack.rules.forEachIndexed { ruleIndex, rule ->
                if (keyword.isEmpty() ||
                    rule.name.lowercase().contains(keyword) ||
                    rule.groupName.lowercase().contains(keyword) ||
                    groupDisplayName(rule.groupName).contains(keyword)
                ) {
                    result.add(
                        SearchHit(
                            hit = MediaBadgeRuleHit(pack.name, pack.url, rule),
                            groupRank = groupTypeRank(
                                rule,
                                groupIndexById[rule.groupId] ?: Int.MAX_VALUE / 2,
                            ),
                            packIndex = packIndex,
                            ruleIndex = ruleIndex,
                        ),
                    )
                }
            }
        }
        return result
            .sortedWith(compareBy({ it.groupRank }, { it.packIndex }, { it.ruleIndex }))
            .map { it.hit }
    }

    // ---- 安装/刷新 ----

    /**
     * 添加/刷新一个订阅包：拉取 JSON 解析 groups/filters 后缓存。
     * 成功返回包，失败返回错误说明（不抛异常）。
     * Glass 订阅版在内置版已装时直接返回内置版，不重复装两份。
     */
    suspend fun addPack(url: String, presetName: String? = null): Result<MediaBadgePack> {
        ensureBuiltin()
        val cleanUrl = url.trim()
        if (cleanUrl.startsWith("builtin://")) return installBuiltinPack(cleanUrl)
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("地址要以 http:// 或 https:// 开头"))
        }
        if (cleanUrl == GLASS_URL) {
            mutablePacks.value.firstOrNull { it.url == BUILTIN_URL }?.let {
                return Result.success(it)
            }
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
        if (mutableSettings.value.currentPackUrl.isBlank()) {
            updateSettings { it.copy(currentPackUrl = cleanUrl) }
        }
        return Result.success(packs.first { it.url == cleanUrl })
    }

    /**
     * 自动更新：开关开且距上次超 24 小时，后台刷新已装订阅包（内置包不刷）。
     * 返回成功刷新的包数；没到时间或开关关返回 0。
     */
    suspend fun refreshPacksIfNeeded(): Int {
        ensureBuiltin()
        if (!mutableSettings.value.autoUpdate) return 0
        val now = System.currentTimeMillis()
        val last = try {
            KV.get(KVKeys.MEDIA_BADGES_LAST_UPDATE, 0L)
        } catch (e: Exception) {
            0L
        }
        if (last > 0L && now - last < AUTO_UPDATE_INTERVAL_MS) return 0
        val targets = mutablePacks.value.filter { !it.builtin && !it.url.startsWith("builtin://") }
        if (targets.isEmpty()) {
            try {
                KV.put(KVKeys.MEDIA_BADGES_LAST_UPDATE, now)
            } catch (e: Exception) {
                // 忽略
            }
            return 0
        }
        var refreshed = 0
        for (pack in targets) {
            if (addPack(pack.url, pack.name).isSuccess) refreshed++
        }
        try {
            KV.put(KVKeys.MEDIA_BADGES_LAST_UPDATE, now)
        } catch (e: Exception) {
            // 忽略
        }
        return refreshed
    }

    fun setPackEnabled(url: String, enabled: Boolean) {
        val packs = mutablePacks.value.map {
            if (it.url == url) it.copy(enabled = enabled) else it
        }
        savePacks(packs)
    }

    fun removePack(url: String) {
        savePacks(mutablePacks.value.filter { it.url != url })
        if (url.startsWith("builtin://own-")) {
            // 用户删掉自家包，记入 removed 名单不再自动塞回（商店可装回）
            try {
                val removed = KV.get(KVKeys.MEDIA_BADGES_OWN_REMOVED, "")
                    .split(",").filter { it.isNotBlank() }.toMutableSet()
                removed.add(url)
                KV.put(KVKeys.MEDIA_BADGES_OWN_REMOVED, removed.joinToString(","))
            } catch (e: Exception) {
                // 忽略
            }
        }
        if (url == BUILTIN_URL) {
            // 用户主动删掉内置包，标记后不再自动塞回（商店可装回）
            try {
                KV.put(KVKeys.MEDIA_BADGES_BUILTIN_STATE, "removed")
            } catch (e: Exception) {
                // 忽略
            }
            builtinChecked = true
        }
        if (mutableSettings.value.currentPackUrl == url) {
            val next = mutablePacks.value.firstOrNull { it.enabled }
                ?: mutablePacks.value.firstOrNull()
            updateSettings { it.copy(currentPackUrl = next?.url.orEmpty()) }
        }
    }

    fun hasPack(url: String): Boolean {
        ensureBuiltin()
        return mutablePacks.value.any { it.url == url }
    }

    /** 商店条目是否已安装（Glass 内置版在也算已安装）。 */
    fun isShopPackInstalled(entry: MediaBadgeShopPack): Boolean {
        ensureBuiltin()
        return if (entry.url == GLASS_URL) {
            mutablePacks.value.any { it.url == BUILTIN_URL || it.url == entry.url }
        } else {
            mutablePacks.value.any { it.url == entry.url }
        }
    }

    // ---- 解析 ----

    /** 解析徽章包 JSON：只收 isEnabled 不为 false、pattern 与 imageURL 都有的规则。 */
    private fun parsePack(url: String, presetName: String?, body: String): MediaBadgePack {
        val root = JSONObject(body)
        val groupsArray = root.optJSONArray("groups")
        val filters = root.optJSONArray("filters")
            ?: throw IllegalArgumentException("no filters")
        val groups = ArrayList<MediaBadgeGroup>()
        if (groupsArray != null) {
            for (i in 0 until groupsArray.length()) {
                val item = groupsArray.optJSONObject(i) ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                groups.add(
                    MediaBadgeGroup(
                        id = id,
                        name = item.optString("name").ifBlank { id },
                    ),
                )
            }
        }
        val groupNames = groups.associate { it.id to it.name }
        val rules = ArrayList<MediaBadgeRule>()
        for (i in 0 until minOf(filters.length(), MAX_RULES_PER_PACK)) {
            val item = filters.optJSONObject(i) ?: continue
            if (item.has("isEnabled") && !item.optBoolean("isEnabled", true)) continue
            val pattern = item.optString("pattern").trim()
            val imageURL = item.optString("imageURL").trim()
            val badgeStyle = item.optString("badgeStyle").trim()
            // 图片包要 imageURL；自家原生绘制包只要 badgeStyle
            if (pattern.isEmpty() || (imageURL.isEmpty() && badgeStyle.isEmpty())) continue
            val groupId = item.optString("groupId")
            rules.add(
                MediaBadgeRule(
                    id = item.optString("id").ifBlank { "rule-$i" },
                    name = item.optString("name").ifBlank { "徽章" },
                    pattern = pattern,
                    imageURL = imageURL,
                    groupId = groupId,
                    groupName = groupNames[groupId].orEmpty(),
                    packUrl = url,
                    badgeStyle = badgeStyle,
                    label = item.optString("label"),
                    subLabel = item.optString("subLabel"),
                    color = item.optString("color"),
                    color2 = item.optString("color2"),
                ),
            )
        }
        // 包里没声明 groups 时按规则的 groupId 补分组，保证分组开关页有东西
        val finalGroups = if (groups.isNotEmpty()) {
            groups
        } else {
            rules.map { it.groupId }.filter { it.isNotBlank() }.distinct()
                .map { MediaBadgeGroup(it, it) }
        }
        return MediaBadgePack(
            url = url,
            name = presetName ?: derivePackName(url, groupsArray),
            enabled = true,
            groupCount = finalGroups.size,
            rules = rules,
            groups = finalGroups,
            builtin = url.startsWith("builtin://"),
        )
    }

    /** 包名推导：优先第一个分组名「·」前的前缀，其次地址文件名。 */
    private fun derivePackName(url: String, groups: JSONArray?): String {
        val firstGroup = groups?.optJSONObject(0)?.optString("name")?.trim().orEmpty()
        if (firstGroup.isNotEmpty()) {
            return firstGroup.substringBefore("·").trim().ifBlank { firstGroup }
        }
        return deriveNameFromUrl(url)
    }

    private fun deriveNameFromUrl(url: String): String {
        val file = url.substringBefore('?').substringAfterLast('/')
            .removeSuffix(".json").trim()
        return file.ifBlank { "媒体徽章包" }
    }

    // ---- KV 持久化：[{url,name,enabled,builtin,json}]，json 为整包原文缓存 ----
    // 旧格式没有 builtin 字段，按 url 是否内置标识兼容读取，已装包不丢。

    private fun loadPacks(): List<MediaBadgePack> {
        val raw = try {
            KV.get(KVKeys.MEDIA_BADGES_PACKS, "")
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
                packs.add(
                    pack.copy(
                        enabled = item.optBoolean("enabled", true),
                        builtin = item.optBoolean("builtin", url.startsWith("builtin://")),
                    ),
                )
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
            val old = KV.get(KVKeys.MEDIA_BADGES_PACKS, "")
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
                    .put("builtin", pack.builtin)
                    .put("json", json),
            )
        }
        try {
            KV.put(KVKeys.MEDIA_BADGES_PACKS, array.toString())
        } catch (e: Exception) {
            // KV 未就绪时只保留内存状态
        }
        mutablePacks.value = packs
    }

    /** 缓存原文丢失时用已解析规则重建一份等价 JSON（含分组）。 */
    private fun rebuildJson(pack: MediaBadgePack): String {
        val groups = JSONArray()
        for (group in pack.groups) {
            groups.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name),
            )
        }
        val filters = JSONArray()
        for (rule in pack.rules) {
            filters.put(
                JSONObject()
                    .put("id", rule.id)
                    .put("groupId", rule.groupId)
                    .put("name", rule.name)
                    .put("pattern", rule.pattern)
                    .put("imageURL", rule.imageURL)
                    .put("badgeStyle", rule.badgeStyle)
                    .put("label", rule.label)
                    .put("subLabel", rule.subLabel)
                    .put("color", rule.color)
                    .put("color2", rule.color2)
                    .put("isEnabled", true),
            )
        }
        return JSONObject().put("groups", groups).put("filters", filters).toString()
    }
}
