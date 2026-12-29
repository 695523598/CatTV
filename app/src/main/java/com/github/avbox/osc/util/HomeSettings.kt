package com.github.avbox.osc.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// 与 WindowSize.LARGE_SCREEN_MIN_WIDTH_DP 同值，放 util 避免 util→ui 依赖
internal const val TABLET_MIN_WIDTH_DP = 600

internal const val VALUE_LAYOUT_HORIZONTAL = "horizontal"

internal const val VALUE_LAYOUT_VERTICAL = "vertical"

internal fun resolveHomeLayoutVertical(stored: String?, smallestWidthDp: Int): Boolean = when (stored) {
    VALUE_LAYOUT_HORIZONTAL -> false
    VALUE_LAYOUT_VERTICAL -> true
    else -> smallestWidthDp >= TABLET_MIN_WIDTH_DP
}

object HomeSettings {

    enum class HomeLayout { Horizontal, Vertical }

    /** 首页「全部分类」样式，默认 Auto（现有文字胶囊），升级不改变首页样子。 */
    enum class CategoryStyle {
        Auto,
        SlantGallery,
        MidnightLibrary,
        SlantDuo,
        StepAlbum,
        GlassCapsule,
        BigPoster,
        RoundGrid,
    }

    /** 评分图标种类（设置格子与徽章行共用），label 与 MdbListApi.Rating.label 对应。 */
    enum class RatingBadgeKind(val key: String, val label: String) {
        Age("age", "分级"),
        IMDb("imdb", "IMDb"),
        TMDB("tmdb", "TMDB"),
        Douban("douban", "豆瓣"),
        Trakt("trakt", "Trakt"),
        Tomatoes("tomatoes", "烂番茄"),
        Popcorn("popcorn", "爆米花"),
        MC("mc", "MC"),
    }


    private const val KEY_LAYOUT = "home_layout"

    private val defaultLayout: HomeLayout =
        if (resolveHomeLayoutVertical(null, smallestWidthDp())) HomeLayout.Vertical else HomeLayout.Horizontal

    var layout: HomeLayout
        get() = when (KV.get(KEY_LAYOUT, "")) {
            VALUE_LAYOUT_HORIZONTAL -> HomeLayout.Horizontal
            VALUE_LAYOUT_VERTICAL -> HomeLayout.Vertical
            else -> defaultLayout
        }
        set(value) {
            KV.put(
                KEY_LAYOUT,
                if (value == HomeLayout.Vertical) VALUE_LAYOUT_VERTICAL else VALUE_LAYOUT_HORIZONTAL,
            )
            mutableLayout.value = value
        }

    private val mutableLayout = MutableStateFlow(layout)

    val layoutFlow: StateFlow<HomeLayout> = mutableLayout

    private const val KEY_CATEGORY_STYLE = "home_category_style"

    var categoryStyle: CategoryStyle
        get() = when (KV.get(KEY_CATEGORY_STYLE, "")) {
            "slant_gallery" -> CategoryStyle.SlantGallery
            "midnight_library" -> CategoryStyle.MidnightLibrary
            "slant_duo" -> CategoryStyle.SlantDuo
            "step_album" -> CategoryStyle.StepAlbum
            "glass_capsule" -> CategoryStyle.GlassCapsule
            "big_poster" -> CategoryStyle.BigPoster
            "round_grid" -> CategoryStyle.RoundGrid
            else -> CategoryStyle.Auto
        }
        set(value) {
            KV.put(
                KEY_CATEGORY_STYLE,
                when (value) {
                    CategoryStyle.Auto -> "auto"
                    CategoryStyle.SlantGallery -> "slant_gallery"
                    CategoryStyle.MidnightLibrary -> "midnight_library"
                    CategoryStyle.SlantDuo -> "slant_duo"
                    CategoryStyle.StepAlbum -> "step_album"
                    CategoryStyle.GlassCapsule -> "glass_capsule"
                    CategoryStyle.BigPoster -> "big_poster"
                    CategoryStyle.RoundGrid -> "round_grid"
                },
            )
            mutableCategoryStyle.value = value
        }

    private val mutableCategoryStyle = MutableStateFlow(categoryStyle)

    val categoryStyleFlow: StateFlow<CategoryStyle> = mutableCategoryStyle

    private const val KEY_RATING_BADGE_SCALE = "rating_badge_scale_percent"
    private const val KEY_RATING_BADGE_ORDER = "rating_badge_order"
    private const val KEY_RATING_BADGE_HIDDEN = "rating_badge_hidden"

    /** 评分图标大小百分比，60–160、步进 10，默认 100 = 原大小。 */
    var ratingBadgeScalePercent: Int
        get() = KV.get(KEY_RATING_BADGE_SCALE, 100).coerceIn(60, 160)
        set(value) {
            val snapped = ((value.coerceIn(60, 160) + 5) / 10) * 10
            KV.put(KEY_RATING_BADGE_SCALE, snapped)
            mutableRatingBadgeScalePercent.value = snapped
        }

    private val mutableRatingBadgeScalePercent = MutableStateFlow(ratingBadgeScalePercent)

    val ratingBadgeScalePercentFlow: StateFlow<Int> = mutableRatingBadgeScalePercent

    private fun parseKinds(stored: String): List<RatingBadgeKind> =
        stored.split(",").mapNotNull { key ->
            RatingBadgeKind.entries.firstOrNull { it.key == key.trim() }
        }.distinct()

    /** 评分图标顺序，未存/存坏时回默认顺序，缺的种类补到末尾。 */
    var ratingBadgeOrder: List<RatingBadgeKind>
        get() {
            val stored = parseKinds(KV.get(KEY_RATING_BADGE_ORDER, ""))
            return stored + RatingBadgeKind.entries.filter { it !in stored }
        }
        set(value) {
            val normalized = value.distinct() +
                RatingBadgeKind.entries.filter { it !in value }
            KV.put(KEY_RATING_BADGE_ORDER, normalized.joinToString(",") { it.key })
            mutableRatingBadgeOrder.value = normalized
        }

    private val mutableRatingBadgeOrder = MutableStateFlow(ratingBadgeOrder)

    val ratingBadgeOrderFlow: StateFlow<List<RatingBadgeKind>> = mutableRatingBadgeOrder

    /** 隐藏的评分图标种类。 */
    var ratingBadgeHidden: Set<RatingBadgeKind>
        get() = parseKinds(KV.get(KEY_RATING_BADGE_HIDDEN, "")).toSet()
        set(value) {
            KV.put(KEY_RATING_BADGE_HIDDEN, value.joinToString(",") { it.key })
            mutableRatingBadgeHidden.value = value
        }

    private val mutableRatingBadgeHidden = MutableStateFlow(ratingBadgeHidden)

    val ratingBadgeHiddenFlow: StateFlow<Set<RatingBadgeKind>> = mutableRatingBadgeHidden

    fun toggleRatingBadge(kind: RatingBadgeKind) {
        ratingBadgeHidden = ratingBadgeHidden.toMutableSet().apply {
            if (!add(kind)) remove(kind)
        }
    }

    /** 把 kind 移到顺序中的 targetIndex 处（长按拖动排序用），即时保存。 */
    fun moveRatingBadge(kind: RatingBadgeKind, targetIndex: Int) {
        val order = ratingBadgeOrder.toMutableList()
        val from = order.indexOf(kind)
        if (from < 0) return
        val to = targetIndex.coerceIn(0, order.lastIndex)
        if (from == to) return
        order.removeAt(from)
        order.add(to, kind)
        ratingBadgeOrder = order
    }

    private fun smallestWidthDp(): Int =
        AppContextHolder.context()?.resources?.configuration?.smallestScreenWidthDp ?: 0
}
