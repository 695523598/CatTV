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

    private fun smallestWidthDp(): Int =
        AppContextHolder.context()?.resources?.configuration?.smallestScreenWidthDp ?: 0
}
