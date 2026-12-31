package com.github.avbox.osc.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

/** 底部导航可自定义条目。LIVE 是动作入口（打开直播页），其余是分页。 */
enum class NavEntry(val id: String) {
    HOME("home"),
    STUDIO("studio"),
    RECORDS("records"),
    LIVE("live"),
    FOLLOWING("following"),
    SETTINGS("settings"),
    ;

    val isPage: Boolean get() = this != LIVE

    companion object {
        fun fromId(id: String): NavEntry? = entries.firstOrNull { it.id == id }
    }
}

data class NavCustomConfig(
    val entries: List<NavEntry>,
    val labelFontSp: Int,
    val labelBold: Boolean,
    /** 0 = 跟随主题色。 */
    val labelColorArgb: Int,
    /** 导航栏背景色，0 = 跟随主题（默认）；非 0 = 用户自选色。 */
    val barColorArgb: Int,
    val navHeightPct: Int,
    val navIconPct: Int,
    val iconSpacingDp: Int,
    val topButtonPct: Int,
    val searchButtonPct: Int,
    val searchIconPct: Int,
)

object NavCustomState {

    /** 新默认：首页 | 厂牌 | 历史（记录）| 我的；直播/追剧仍可在导航编辑里添加。 */
    val DEFAULT_ENTRIES: List<NavEntry> = listOf(
        NavEntry.HOME,
        NavEntry.STUDIO,
        NavEntry.RECORDS,
        NavEntry.SETTINGS,
    )

    const val MIN_ENTRIES = 1
    const val MAX_ENTRIES = 5
    const val DEFAULT_FONT_SP = 11
    val FONT_RANGE = 9..15
    /** 所有百分比大小滑杆统一量程 50%–150%，100% 都在正中间、互相对齐。 */
    val PCT_RANGE = 50..150
    val HEIGHT_PCT_RANGE = PCT_RANGE
    val ICON_PCT_RANGE = PCT_RANGE
    val SPACING_RANGE = 0..16
    val TOP_BUTTON_PCT_RANGE = PCT_RANGE
    val SEARCH_PCT_RANGE = PCT_RANGE

    /** 百分比归到最近的 5%（旧存的 99% 之类读出来变 100%），并夹回量程。 */
    fun snapPct(value: Int): Int = (((value.coerceIn(PCT_RANGE.first, PCT_RANGE.last) + 2) / 5) * 5)
        .coerceIn(PCT_RANGE.first, PCT_RANGE.last)

    /** 图标间距归到最近的 2dp。 */
    fun snapSpacing(value: Int): Int = (((value.coerceIn(SPACING_RANGE.first, SPACING_RANGE.last) + 1) / 2) * 2)
        .coerceIn(SPACING_RANGE.first, SPACING_RANGE.last)

    private var current by mutableStateOf(load())

    val config: NavCustomConfig get() = current

    private fun load(): NavCustomConfig = NavCustomConfig(
        entries = loadEntries(),
        labelFontSp = KV.get(KVKeys.NAV_LABEL_FONT_SP, DEFAULT_FONT_SP)
            .coerceIn(FONT_RANGE.first, FONT_RANGE.last),
        labelBold = KV.get(KVKeys.NAV_LABEL_BOLD, false),
        labelColorArgb = KV.get(KVKeys.NAV_LABEL_COLOR, 0),
        barColorArgb = KV.get(KVKeys.NAV_BAR_COLOR, 0),
        navHeightPct = snapPct(KV.get(KVKeys.NAV_HEIGHT_PCT, 100)),
        navIconPct = snapPct(KV.get(KVKeys.NAV_ICON_PCT, 100)),
        iconSpacingDp = snapSpacing(KV.get(KVKeys.NAV_ICON_SPACING_DP, 0)),
        topButtonPct = snapPct(KV.get(KVKeys.TOP_BUTTON_PCT, 100)),
        searchButtonPct = snapPct(KV.get(KVKeys.SEARCH_BUTTON_PCT, 100)),
        searchIconPct = snapPct(KV.get(KVKeys.SEARCH_ICON_PCT, 100)),
    )

    /**
     * 厂牌迁移：没存过配置的用新默认；存过的老配置只迁移一次，
     * 把厂牌插入第二位（超 5 个时从尾部去掉非「我的」、非厂牌的一项），
     * 之后用户在导航编辑里移除厂牌不会再被塞回来。
     */
    private fun loadEntries(): List<NavEntry> {
        val raw = KV.get(KVKeys.NAV_CUSTOM_ENTRIES, "")
        if (raw.isBlank()) {
            // 新用户直接用含厂牌的新默认，迁移视为已完成：
            // 不置标志的话，之后移除厂牌存档后下次启动会被迁移逻辑塞回。
            KV.put(KVKeys.NAV_STUDIO_MIGRATED, true)
            return DEFAULT_ENTRIES
        }
        val stored = raw.split(",").mapNotNull { NavEntry.fromId(it.trim()) }
        if (KV.get(KVKeys.NAV_STUDIO_MIGRATED, false)) return sanitize(stored)
        KV.put(KVKeys.NAV_STUDIO_MIGRATED, true)
        if (NavEntry.STUDIO in stored) return sanitize(stored)
        val migrated = stored.toMutableList()
        migrated.add(minOf(1, migrated.size), NavEntry.STUDIO)
        while (migrated.size > MAX_ENTRIES) {
            val drop = migrated.indexOfLast { it != NavEntry.SETTINGS && it != NavEntry.STUDIO }
            if (drop < 0) break
            migrated.removeAt(drop)
        }
        val clean = sanitize(migrated)
        KV.put(KVKeys.NAV_CUSTOM_ENTRIES, clean.joinToString(",") { it.id })
        return clean
    }

    /** 去重、限 1~5 个、至少留一个分页、「我的」不可移除（防改完进不去设置）。 */
    fun sanitize(list: List<NavEntry>): List<NavEntry> {
        var result = list.distinct().take(MAX_ENTRIES)
        if (result.none { it.isPage }) result = DEFAULT_ENTRIES
        if (NavEntry.SETTINGS !in result) {
            result = if (result.size < MAX_ENTRIES) {
                result + NavEntry.SETTINGS
            } else {
                result.dropLast(1) + NavEntry.SETTINGS
            }
        }
        return result.ifEmpty { DEFAULT_ENTRIES }
    }

    var entries: List<NavEntry>
        get() = current.entries
        set(value) {
            val clean = sanitize(value)
            KV.put(KVKeys.NAV_CUSTOM_ENTRIES, clean.joinToString(",") { it.id })
            // 用户自己改过导航就不再走厂牌迁移（移除厂牌不会被塞回）
            KV.put(KVKeys.NAV_STUDIO_MIGRATED, true)
            current = current.copy(entries = clean)
        }

    var labelFontSp: Int
        get() = current.labelFontSp
        set(value) {
            val v = value.coerceIn(FONT_RANGE.first, FONT_RANGE.last)
            KV.put(KVKeys.NAV_LABEL_FONT_SP, v)
            current = current.copy(labelFontSp = v)
        }

    var labelBold: Boolean
        get() = current.labelBold
        set(value) {
            KV.put(KVKeys.NAV_LABEL_BOLD, value)
            current = current.copy(labelBold = value)
        }

    var labelColorArgb: Int
        get() = current.labelColorArgb
        set(value) {
            KV.put(KVKeys.NAV_LABEL_COLOR, value)
            current = current.copy(labelColorArgb = value)
        }

    var barColorArgb: Int
        get() = current.barColorArgb
        set(value) {
            KV.put(KVKeys.NAV_BAR_COLOR, value)
            current = current.copy(barColorArgb = value)
        }

    var navHeightPct: Int
        get() = current.navHeightPct
        set(value) {
            val v = snapPct(value)
            KV.put(KVKeys.NAV_HEIGHT_PCT, v)
            current = current.copy(navHeightPct = v)
        }

    var navIconPct: Int
        get() = current.navIconPct
        set(value) {
            val v = snapPct(value)
            KV.put(KVKeys.NAV_ICON_PCT, v)
            current = current.copy(navIconPct = v)
        }

    var iconSpacingDp: Int
        get() = current.iconSpacingDp
        set(value) {
            val v = snapSpacing(value)
            KV.put(KVKeys.NAV_ICON_SPACING_DP, v)
            current = current.copy(iconSpacingDp = v)
        }

    var topButtonPct: Int
        get() = current.topButtonPct
        set(value) {
            val v = snapPct(value)
            KV.put(KVKeys.TOP_BUTTON_PCT, v)
            current = current.copy(topButtonPct = v)
        }

    var searchButtonPct: Int
        get() = current.searchButtonPct
        set(value) {
            val v = snapPct(value)
            KV.put(KVKeys.SEARCH_BUTTON_PCT, v)
            current = current.copy(searchButtonPct = v)
        }

    var searchIconPct: Int
        get() = current.searchIconPct
        set(value) {
            val v = snapPct(value)
            KV.put(KVKeys.SEARCH_ICON_PCT, v)
            current = current.copy(searchIconPct = v)
        }

    fun resetEntries() {
        entries = DEFAULT_ENTRIES
        labelFontSp = DEFAULT_FONT_SP
        labelBold = false
        labelColorArgb = 0
        barColorArgb = 0
    }

    /** 自定义导航栏色是否为浅色（决定图标/文字用深字还是白字，保证对比度）。 */
    fun isLightBarColor(argb: Int): Boolean {
        if (argb == 0) return false
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        fun lin(c: Double) = if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        val luminance = 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
        return luminance > 0.35
    }

    fun resetSizes() {
        iconSpacingDp = 0
        topButtonPct = 100
        navHeightPct = 100
        navIconPct = 100
        searchButtonPct = 100
        searchIconPct = 100
    }
}
