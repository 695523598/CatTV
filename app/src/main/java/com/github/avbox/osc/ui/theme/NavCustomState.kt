package com.github.avbox.osc.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

/** 底部导航可自定义条目。LIVE 是动作入口（打开直播页），其余是分页。 */
enum class NavEntry(val id: String) {
    HOME("home"),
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
    val navHeightPct: Int,
    val navIconPct: Int,
    val iconSpacingDp: Int,
    val topButtonPct: Int,
    val searchButtonPct: Int,
    val searchIconPct: Int,
)

object NavCustomState {

    val DEFAULT_ENTRIES: List<NavEntry> = listOf(
        NavEntry.HOME,
        NavEntry.RECORDS,
        NavEntry.LIVE,
        NavEntry.FOLLOWING,
        NavEntry.SETTINGS,
    )

    const val MIN_ENTRIES = 1
    const val MAX_ENTRIES = 5
    const val DEFAULT_FONT_SP = 11
    val FONT_RANGE = 9..15
    val HEIGHT_PCT_RANGE = 70..130
    val ICON_PCT_RANGE = 70..140
    val SPACING_RANGE = 0..16
    val TOP_BUTTON_PCT_RANGE = 70..140
    val SEARCH_PCT_RANGE = 70..160

    private var current by mutableStateOf(load())

    val config: NavCustomConfig get() = current

    private fun load(): NavCustomConfig = NavCustomConfig(
        entries = sanitize(
            KV.get(KVKeys.NAV_CUSTOM_ENTRIES, "")
                .split(",")
                .mapNotNull { NavEntry.fromId(it.trim()) },
        ),
        labelFontSp = KV.get(KVKeys.NAV_LABEL_FONT_SP, DEFAULT_FONT_SP)
            .coerceIn(FONT_RANGE.first, FONT_RANGE.last),
        labelBold = KV.get(KVKeys.NAV_LABEL_BOLD, false),
        labelColorArgb = KV.get(KVKeys.NAV_LABEL_COLOR, 0),
        navHeightPct = KV.get(KVKeys.NAV_HEIGHT_PCT, 100)
            .coerceIn(HEIGHT_PCT_RANGE.first, HEIGHT_PCT_RANGE.last),
        navIconPct = KV.get(KVKeys.NAV_ICON_PCT, 100)
            .coerceIn(ICON_PCT_RANGE.first, ICON_PCT_RANGE.last),
        iconSpacingDp = KV.get(KVKeys.NAV_ICON_SPACING_DP, 0)
            .coerceIn(SPACING_RANGE.first, SPACING_RANGE.last),
        topButtonPct = KV.get(KVKeys.TOP_BUTTON_PCT, 100)
            .coerceIn(TOP_BUTTON_PCT_RANGE.first, TOP_BUTTON_PCT_RANGE.last),
        searchButtonPct = KV.get(KVKeys.SEARCH_BUTTON_PCT, 100)
            .coerceIn(SEARCH_PCT_RANGE.first, SEARCH_PCT_RANGE.last),
        searchIconPct = KV.get(KVKeys.SEARCH_ICON_PCT, 100)
            .coerceIn(SEARCH_PCT_RANGE.first, SEARCH_PCT_RANGE.last),
    )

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

    var navHeightPct: Int
        get() = current.navHeightPct
        set(value) {
            val v = value.coerceIn(HEIGHT_PCT_RANGE.first, HEIGHT_PCT_RANGE.last)
            KV.put(KVKeys.NAV_HEIGHT_PCT, v)
            current = current.copy(navHeightPct = v)
        }

    var navIconPct: Int
        get() = current.navIconPct
        set(value) {
            val v = value.coerceIn(ICON_PCT_RANGE.first, ICON_PCT_RANGE.last)
            KV.put(KVKeys.NAV_ICON_PCT, v)
            current = current.copy(navIconPct = v)
        }

    var iconSpacingDp: Int
        get() = current.iconSpacingDp
        set(value) {
            val v = value.coerceIn(SPACING_RANGE.first, SPACING_RANGE.last)
            KV.put(KVKeys.NAV_ICON_SPACING_DP, v)
            current = current.copy(iconSpacingDp = v)
        }

    var topButtonPct: Int
        get() = current.topButtonPct
        set(value) {
            val v = value.coerceIn(TOP_BUTTON_PCT_RANGE.first, TOP_BUTTON_PCT_RANGE.last)
            KV.put(KVKeys.TOP_BUTTON_PCT, v)
            current = current.copy(topButtonPct = v)
        }

    var searchButtonPct: Int
        get() = current.searchButtonPct
        set(value) {
            val v = value.coerceIn(SEARCH_PCT_RANGE.first, SEARCH_PCT_RANGE.last)
            KV.put(KVKeys.SEARCH_BUTTON_PCT, v)
            current = current.copy(searchButtonPct = v)
        }

    var searchIconPct: Int
        get() = current.searchIconPct
        set(value) {
            val v = value.coerceIn(SEARCH_PCT_RANGE.first, SEARCH_PCT_RANGE.last)
            KV.put(KVKeys.SEARCH_ICON_PCT, v)
            current = current.copy(searchIconPct = v)
        }

    fun resetEntries() {
        entries = DEFAULT_ENTRIES
        labelFontSp = DEFAULT_FONT_SP
        labelBold = false
        labelColorArgb = 0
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
