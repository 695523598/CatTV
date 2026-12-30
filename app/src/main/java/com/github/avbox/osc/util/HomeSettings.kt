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

    /**
     * 影视分级标识样式：台湾连体拼色 / 美国单块小标 / 不显示。
     * Hidden 为总开关：详情页、首页、点播角标都不显示分级，
     * 优先级高于评分图标里单独隐藏「分级」一项。
     */
    enum class AgeRatingStyle(val key: String, val label: String) {
        Taiwan("taiwan", "台湾样式"),
        Us("us", "美国样式"),
        Hidden("hidden", "不显示"),
    }

    /** 点播分级角标显示时长：常驻 / 显示 10 秒后淡出。 */
    enum class AgeRatingCornerDuration(val key: String, val label: String) {
        Resident("resident", "常驻显示"),
        Fade10s("fade_10s", "显示 10 秒后淡出"),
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

    /** 评分图标大小百分比，60–160、步进 5，默认 100 = 原大小。 */
    var ratingBadgeScalePercent: Int
        get() = (((KV.get(KEY_RATING_BADGE_SCALE, 100).coerceIn(60, 160) + 2) / 5) * 5).coerceIn(60, 160)
        set(value) {
            val snapped = (((value.coerceIn(60, 160) + 2) / 5) * 5).coerceIn(60, 160)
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

    /** 影视分级标识样式，默认台湾样式（与此前连体拼色效果一致，升级不变样）。 */
    var ageRatingStyle: AgeRatingStyle
        get() = AgeRatingStyle.entries.firstOrNull {
            it.key == KV.get(KVKeys.AGE_RATING_STYLE, AgeRatingStyle.Taiwan.key)
        } ?: AgeRatingStyle.Taiwan
        set(value) {
            KV.put(KVKeys.AGE_RATING_STYLE, value.key)
            mutableAgeRatingStyle.value = value
        }

    private val mutableAgeRatingStyle = MutableStateFlow(ageRatingStyle)

    val ageRatingStyleFlow: StateFlow<AgeRatingStyle> = mutableAgeRatingStyle

    /** 点播分级角标开关，默认开（照模板）；样式选「不显示」时角标也不显示。 */
    var ageRatingCornerBadge: Boolean
        get() = KV.get(KVKeys.AGE_RATING_CORNER_BADGE, true)
        set(value) {
            KV.put(KVKeys.AGE_RATING_CORNER_BADGE, value)
            mutableAgeRatingCornerBadge.value = value
        }

    private val mutableAgeRatingCornerBadge = MutableStateFlow(ageRatingCornerBadge)

    val ageRatingCornerBadgeFlow: StateFlow<Boolean> = mutableAgeRatingCornerBadge

    /** 点播分级角标显示时长，默认常驻显示。 */
    var ageRatingCornerDuration: AgeRatingCornerDuration
        get() = AgeRatingCornerDuration.entries.firstOrNull {
            it.key == KV.get(
                KVKeys.AGE_RATING_CORNER_DURATION,
                AgeRatingCornerDuration.Resident.key,
            )
        } ?: AgeRatingCornerDuration.Resident
        set(value) {
            KV.put(KVKeys.AGE_RATING_CORNER_DURATION, value.key)
            mutableAgeRatingCornerDuration.value = value
        }

    private val mutableAgeRatingCornerDuration = MutableStateFlow(ageRatingCornerDuration)

    val ageRatingCornerDurationFlow: StateFlow<AgeRatingCornerDuration> =
        mutableAgeRatingCornerDuration

    private const val KEY_SMALL_POSTER_SCRAPE = "home_small_poster_scrape"
    private const val KEY_IMMERSIVE_HERO = "home_immersive_hero"

    /**
     * 小海报刮削，默认开启（与此前行为一致）：列表/卡片小图优先用 TMDB 海报；
     * 关闭时用站点封面，站点缺图或加载失败再用 TMDB 补图。
     */
    var smallPosterScrape: Boolean
        get() = KV.get(KEY_SMALL_POSTER_SCRAPE, true)
        set(value) {
            KV.put(KEY_SMALL_POSTER_SCRAPE, value)
            mutableSmallPosterScrape.value = value
        }

    private val mutableSmallPosterScrape = MutableStateFlow(smallPosterScrape)

    val smallPosterScrapeFlow: StateFlow<Boolean> = mutableSmallPosterScrape

    /** 沉浸式海报（首页顶部大海报轮播），默认开启；关闭后首页直接从分类/推荐开始。 */
    var immersiveHero: Boolean
        get() = KV.get(KEY_IMMERSIVE_HERO, true)
        set(value) {
            KV.put(KEY_IMMERSIVE_HERO, value)
            mutableImmersiveHero.value = value
        }

    private val mutableImmersiveHero = MutableStateFlow(immersiveHero)

    val immersiveHeroFlow: StateFlow<Boolean> = mutableImmersiveHero

    private const val KEY_DUAL_AMBIENCE = "home_dual_ambience"
    private const val KEY_ART_TITLE = "home_art_title"

    /**
     * 双层氛围背景，默认开启（与此前样子一致）：海报模糊层 + 主色渐变/光晕层叠加；
     * 关闭后只剩主色单层纯色背景，不再渲染模糊海报层。
     */
    var dualAmbience: Boolean
        get() = KV.get(KEY_DUAL_AMBIENCE, true)
        set(value) {
            KV.put(KEY_DUAL_AMBIENCE, value)
            mutableDualAmbience.value = value
        }

    private val mutableDualAmbience = MutableStateFlow(dualAmbience)

    val dualAmbienceFlow: StateFlow<Boolean> = mutableDualAmbience

    /** 影片艺术字标题，默认开启；关闭后首页海报与详情页都用普通文字标题。 */
    var artTitle: Boolean
        get() = KV.get(KEY_ART_TITLE, true)
        set(value) {
            KV.put(KEY_ART_TITLE, value)
            mutableArtTitle.value = value
        }

    private val mutableArtTitle = MutableStateFlow(artTitle)

    val artTitleFlow: StateFlow<Boolean> = mutableArtTitle

    /** 自定义首页卡片大小档位，标准 = 现在的卡宽/列数。 */
    enum class CardSize { Small, Standard, Large }

    /** 首页卡片视图样式（选择视图），Vertical = 默认竖向卡片。 */
    enum class CardViewStyle { Vertical, Horizontal, Wide, Journal, Arch, DoubleStill, BigHorizontal, SquareGrid, GlassCapsule, SlantDuo, TicketStub, Gallery3D, ArcShelf, ParallaxWide, MirrorLake, Polaroid, CurtainCinema, CorridorMirror, DualScreen, FanShadow, VinylRecord, BlindsLight, ComicPanels, SpotlightStage, HardcoverAlbum, RetroTv, StarTrail, CloseUp }

    private const val KEY_CUSTOM_CARD = "home_custom_card"
    private const val KEY_CARD_CORNER = "home_card_corner_dp"
    private const val KEY_CARD_TITLE_LINES = "home_card_title_lines"
    private const val KEY_CARD_SHOW_BADGE = "home_card_show_badge"
    private const val KEY_CARD_SIZE = "home_card_size"
    private const val KEY_CARD_VIEW_STYLE = "home_card_view_style"

    const val CARD_CORNER_DEFAULT = 16
    const val CARD_TITLE_LINES_DEFAULT = 1

    /** 自定义首页卡片，默认关闭（现在样子）；开启后按下面几项渲染首页卡片。 */
    var customCard: Boolean
        get() = KV.get(KEY_CUSTOM_CARD, false)
        set(value) {
            KV.put(KEY_CUSTOM_CARD, value)
            mutableCustomCard.value = value
        }

    private val mutableCustomCard = MutableStateFlow(customCard)

    val customCardFlow: StateFlow<Boolean> = mutableCustomCard

    /** 卡片圆角（dp），0–28、步进 4，默认 16 = 现在圆角。 */
    var cardCornerDp: Int
        get() = ((KV.get(KEY_CARD_CORNER, CARD_CORNER_DEFAULT).coerceIn(0, 28) + 2) / 4) * 4
        set(value) {
            val snapped = ((value.coerceIn(0, 28) + 2) / 4) * 4
            KV.put(KEY_CARD_CORNER, snapped)
            mutableCardCornerDp.value = snapped
        }

    private val mutableCardCornerDp = MutableStateFlow(cardCornerDp)

    val cardCornerDpFlow: StateFlow<Int> = mutableCardCornerDp

    /** 卡片标题行数，1 或 2，默认 1。 */
    var cardTitleLines: Int
        get() = KV.get(KEY_CARD_TITLE_LINES, CARD_TITLE_LINES_DEFAULT).coerceIn(1, 2)
        set(value) {
            val lines = value.coerceIn(1, 2)
            KV.put(KEY_CARD_TITLE_LINES, lines)
            mutableCardTitleLines.value = lines
        }

    private val mutableCardTitleLines = MutableStateFlow(cardTitleLines)

    val cardTitleLinesFlow: StateFlow<Int> = mutableCardTitleLines

    /** 卡片右上角评分/备注角标是否显示，默认显示。 */
    var cardShowBadge: Boolean
        get() = KV.get(KEY_CARD_SHOW_BADGE, true)
        set(value) {
            KV.put(KEY_CARD_SHOW_BADGE, value)
            mutableCardShowBadge.value = value
        }

    private val mutableCardShowBadge = MutableStateFlow(cardShowBadge)

    val cardShowBadgeFlow: StateFlow<Boolean> = mutableCardShowBadge

    /** 卡片大小档位，默认标准。 */
    var cardSize: CardSize
        get() = when (KV.get(KEY_CARD_SIZE, "")) {
            "small" -> CardSize.Small
            "large" -> CardSize.Large
            else -> CardSize.Standard
        }
        set(value) {
            KV.put(
                KEY_CARD_SIZE,
                when (value) {
                    CardSize.Small -> "small"
                    CardSize.Standard -> "standard"
                    CardSize.Large -> "large"
                },
            )
            mutableCardSize.value = value
        }

    private val mutableCardSize = MutableStateFlow(cardSize)

    val cardSizeFlow: StateFlow<CardSize> = mutableCardSize

    /** 卡片视图样式，默认竖向卡片；自定义开关关时首页始终用竖向。 */
    var cardViewStyle: CardViewStyle
        get() = when (KV.get(KEY_CARD_VIEW_STYLE, "")) {
            "horizontal" -> CardViewStyle.Horizontal
            "wide" -> CardViewStyle.Wide
            "journal" -> CardViewStyle.Journal
            "arch" -> CardViewStyle.Arch
            "double_still" -> CardViewStyle.DoubleStill
            "big_horizontal" -> CardViewStyle.BigHorizontal
            "square_grid" -> CardViewStyle.SquareGrid
            "glass_capsule" -> CardViewStyle.GlassCapsule
            "slant_duo" -> CardViewStyle.SlantDuo
            "ticket_stub" -> CardViewStyle.TicketStub
            "gallery_3d" -> CardViewStyle.Gallery3D
            "arc_shelf" -> CardViewStyle.ArcShelf
            "parallax_wide" -> CardViewStyle.ParallaxWide
            "mirror_lake" -> CardViewStyle.MirrorLake
            "polaroid" -> CardViewStyle.Polaroid
            "curtain_cinema" -> CardViewStyle.CurtainCinema
            "corridor_mirror" -> CardViewStyle.CorridorMirror
            "dual_screen" -> CardViewStyle.DualScreen
            "fan_shadow" -> CardViewStyle.FanShadow
            "vinyl_record" -> CardViewStyle.VinylRecord
            "blinds_light" -> CardViewStyle.BlindsLight
            "comic_panels" -> CardViewStyle.ComicPanels
            "spotlight_stage" -> CardViewStyle.SpotlightStage
            "hardcover_album" -> CardViewStyle.HardcoverAlbum
            "retro_tv" -> CardViewStyle.RetroTv
            "star_trail" -> CardViewStyle.StarTrail
            "close_up" -> CardViewStyle.CloseUp
            else -> CardViewStyle.Vertical
        }
        set(value) {
            KV.put(
                KEY_CARD_VIEW_STYLE,
                when (value) {
                    CardViewStyle.Vertical -> "vertical"
                    CardViewStyle.Horizontal -> "horizontal"
                    CardViewStyle.Wide -> "wide"
                    CardViewStyle.Journal -> "journal"
                    CardViewStyle.Arch -> "arch"
                    CardViewStyle.DoubleStill -> "double_still"
                    CardViewStyle.BigHorizontal -> "big_horizontal"
                    CardViewStyle.SquareGrid -> "square_grid"
                    CardViewStyle.GlassCapsule -> "glass_capsule"
                    CardViewStyle.SlantDuo -> "slant_duo"
                    CardViewStyle.TicketStub -> "ticket_stub"
                    CardViewStyle.Gallery3D -> "gallery_3d"
                    CardViewStyle.ArcShelf -> "arc_shelf"
                    CardViewStyle.ParallaxWide -> "parallax_wide"
                    CardViewStyle.MirrorLake -> "mirror_lake"
                    CardViewStyle.Polaroid -> "polaroid"
                    CardViewStyle.CurtainCinema -> "curtain_cinema"
                    CardViewStyle.CorridorMirror -> "corridor_mirror"
                    CardViewStyle.DualScreen -> "dual_screen"
                    CardViewStyle.FanShadow -> "fan_shadow"
                    CardViewStyle.VinylRecord -> "vinyl_record"
                    CardViewStyle.BlindsLight -> "blinds_light"
                    CardViewStyle.ComicPanels -> "comic_panels"
                    CardViewStyle.SpotlightStage -> "spotlight_stage"
                    CardViewStyle.HardcoverAlbum -> "hardcover_album"
                    CardViewStyle.RetroTv -> "retro_tv"
                    CardViewStyle.StarTrail -> "star_trail"
                    CardViewStyle.CloseUp -> "close_up"
                },
            )
            mutableCardViewStyle.value = value
        }

    private val mutableCardViewStyle = MutableStateFlow(cardViewStyle)

    val cardViewStyleFlow: StateFlow<CardViewStyle> = mutableCardViewStyle


    private const val KEY_HOME_POSTER_COLUMNS = "home_poster_columns"
    private const val KEY_DEFAULT_START_PAGE = "home_default_start_page"

    /** 首页海报排列列数：0=自动适配（现有逻辑），3/4/5=手动列数（手动为准）。 */
    var homePosterColumns: Int
        get() = KV.get(KEY_HOME_POSTER_COLUMNS, 0).let { if (it in 3..5) it else 0 }
        set(value) {
            val v = if (value in 3..5) value else 0
            KV.put(KEY_HOME_POSTER_COLUMNS, v)
            mutableHomePosterColumns.value = v
        }

    private val mutableHomePosterColumns = MutableStateFlow(homePosterColumns)

    val homePosterColumnsFlow: StateFlow<Int> = mutableHomePosterColumns

    /** 默认启动页：点播（默认）/直播/收藏/我的。 */
    enum class DefaultStartPage { Vod, Live, Collect, Mine }

    var defaultStartPage: DefaultStartPage
        get() = when (KV.get(KEY_DEFAULT_START_PAGE, "")) {
            "live" -> DefaultStartPage.Live
            "collect" -> DefaultStartPage.Collect
            "mine" -> DefaultStartPage.Mine
            "vod" -> DefaultStartPage.Vod
            // 老用户迁移：以前只设过「默认进直播」开关的，仍按直播
            else -> if (KV.get(KVKeys.DEFAULT_LOAD_LIVE, false)) {
                DefaultStartPage.Live
            } else {
                DefaultStartPage.Vod
            }
        }
        set(value) {
            KV.put(
                KEY_DEFAULT_START_PAGE,
                when (value) {
                    DefaultStartPage.Vod -> "vod"
                    DefaultStartPage.Live -> "live"
                    DefaultStartPage.Collect -> "collect"
                    DefaultStartPage.Mine -> "mine"
                },
            )
            // 与旧「默认进直播」开关保持同步，两处设置不打架
            KV.put(KVKeys.DEFAULT_LOAD_LIVE, value == DefaultStartPage.Live)
            mutableDefaultStartPage.value = value
        }

    private val mutableDefaultStartPage = MutableStateFlow(defaultStartPage)

    val defaultStartPageFlow: StateFlow<DefaultStartPage> = mutableDefaultStartPage

    /** 恢复默认卡片：数值全回默认，并关掉自定义开关，首页回到现在样子。 */
    fun resetCardCustomization() {
        cardCornerDp = CARD_CORNER_DEFAULT
        cardTitleLines = CARD_TITLE_LINES_DEFAULT
        cardShowBadge = true
        cardSize = CardSize.Standard
        cardViewStyle = CardViewStyle.Vertical
        customCard = false
    }

    private fun smallestWidthDp(): Int =
        AppContextHolder.context()?.resources?.configuration?.smallestScreenWidthDp ?: 0
}
