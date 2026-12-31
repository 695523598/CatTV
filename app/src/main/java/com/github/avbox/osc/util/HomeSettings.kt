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

    /**
     * 首页新加四分区（播出平台/热门榜单/影视与动画厂牌/平台热榜）：
     * 我们添加的卡片栏目，其中播出平台/热门榜单/平台热榜默认关闭，
     * 厂牌默认开启；关闭的在首页与展示/编辑布局里打开才显示；
     * 默认位置拆开间隔排（见 HomePage layoutDefaults），不四个凑在一起连着排；
     * 旧默认连排存档升级时一次性拆开（见 homeLayoutSections 迁移），
     * 手动保存过的布局不再迁移、不冲掉。
     */
    enum class HomeExtraSection(val key: String, val label: String) {
        Platform("platform", "播出平台"),
        Hot("hot", "热门榜单"),
        Studio("studio", "影视与动画厂牌"),
        PlatformHot("platform_hot", "平台热榜"),
    }

    private fun parseExtraSections(stored: String): List<HomeExtraSection> =
        stored.split(",").mapNotNull { key ->
            HomeExtraSection.entries.firstOrNull { it.key == key.trim() }
        }.distinct()

    /** 首页新加四分区顺序，未存/存坏回默认，缺的分区补末尾。 */
    var homeExtraSectionOrder: List<HomeExtraSection>
        get() {
            val stored = parseExtraSections(KV.get(KVKeys.HOME_EXTRA_SECTION_ORDER, ""))
            return stored + HomeExtraSection.entries.filter { it !in stored }
        }
        set(value) {
            val normalized = value.distinct() +
                HomeExtraSection.entries.filter { it !in value }
            KV.put(
                KVKeys.HOME_EXTRA_SECTION_ORDER,
                normalized.joinToString(",") { it.key },
            )
            mutableHomeExtraSectionOrder.value = normalized
        }

    private val mutableHomeExtraSectionOrder = MutableStateFlow(homeExtraSectionOrder)

    val homeExtraSectionOrderFlow: StateFlow<List<HomeExtraSection>> =
        mutableHomeExtraSectionOrder

    /** 默认隐藏的新加分区：播出平台/热门榜单/平台热榜；厂牌不在其中，默认开启。 */
    val defaultHiddenExtraSections: Set<HomeExtraSection> = setOf(
        HomeExtraSection.Platform,
        HomeExtraSection.Hot,
        HomeExtraSection.PlatformHot,
    )

    /**
     * 隐藏的首页新加分区：从未存过时按默认隐藏集合（厂牌默认开启）；
     * 用户手动设置过后按存档走（全打开存哨兵 "none"，与从未存过的空串区分），
     * 只改默认值，不清已有 KV，已手动开/关的不冲掉。
     */
    var homeExtraSectionHidden: Set<HomeExtraSection>
        get() {
            val raw = KV.get(KVKeys.HOME_EXTRA_SECTION_HIDDEN, "")
            return if (raw.isBlank()) {
                defaultHiddenExtraSections
            } else {
                parseExtraSections(raw).toSet()
            }
        }
        set(value) {
            KV.put(
                KVKeys.HOME_EXTRA_SECTION_HIDDEN,
                if (value.isEmpty()) {
                    "none"
                } else {
                    value.joinToString(",") { it.key }
                },
            )
            mutableHomeExtraSectionHidden.value = value
        }

    private val mutableHomeExtraSectionHidden = MutableStateFlow(homeExtraSectionHidden)

    val homeExtraSectionHiddenFlow: StateFlow<Set<HomeExtraSection>> =
        mutableHomeExtraSectionHidden

    fun setHomeExtraSectionVisible(section: HomeExtraSection, visible: Boolean) {
        homeExtraSectionHidden = homeExtraSectionHidden.toMutableSet().apply {
            if (visible) remove(section) else add(section)
        }
    }

    /** 把分区移到顺序中的 targetIndex 处（长按拖动排序用），即时保存。 */
    fun moveHomeExtraSection(section: HomeExtraSection, targetIndex: Int) {
        val order = homeExtraSectionOrder.toMutableList()
        val from = order.indexOf(section)
        if (from < 0) return
        val to = targetIndex.coerceIn(0, order.lastIndex)
        if (from == to) return
        order.removeAt(from)
        order.add(to, section)
        homeExtraSectionOrder = order
    }

    /** 恢复默认顺序（播出平台→热门榜单→厂牌→平台热榜）；三分区默认关闭、厂牌默认开启。 */
    fun resetHomeExtraSections() {
        homeExtraSectionOrder = HomeExtraSection.entries
        homeExtraSectionHidden = defaultHiddenExtraSections
    }

    /**
     * 首页编辑布局的一个分区：id 稳定标识（cats/rec/四分区 key/tmdb_* /sort:<分类id>），
     * name 为显示名（改名后为自定义名），hidden 隐藏不渲染。
     * viewStyle 为该栏目独立视图样式，null = 跟随全局卡片样式；
     * showTitle/showYear 控制卡片标题/年份显隐；
     * cardSize 为相对全局卡宽的缩放档（小 0.85 / 中 1 / 大 1.2），中 = 不变。
     * 按片源保存，换源各用各的布局；无存档时用默认顺序，
     * 其中四分区顺序/显隐沿用此前「首页分区顺序」设置迁移过来。
     */
    data class HomeLayoutSection(
        val id: String,
        val name: String,
        val hidden: Boolean = false,
        val viewStyle: CardViewStyle? = null,
        val showTitle: Boolean = true,
        val showYear: Boolean = true,
        val cardSize: CardSize = CardSize.Standard,
    )

    // TMDB 真数据栏目稳定 id（数据源/栏目列表里与源站分区同列，可排序/改名/隐藏/换风格）
    const val SECTION_TMDB_TV_HOT = "tmdb_tv_hot"
    const val SECTION_TMDB_MOVIE_HOT = "tmdb_movie_hot"
    const val SECTION_TMDB_MOVIE_FILTER = "tmdb_movie_filter"
    const val SECTION_TMDB_TV_FILTER = "tmdb_tv_filter"
    const val SECTION_TMDB_ANIME_FILTER = "tmdb_anime_filter"
    const val SECTION_TMDB_ANIME = "tmdb_anime"
    const val SECTION_TMDB_VARIETY = "tmdb_variety"
    const val SECTION_TMDB_MOVIE_CHART = "tmdb_movie_chart"
    const val SECTION_TMDB_TV_CHART = "tmdb_tv_chart"

    /** TMDB 栏目默认名（编辑布局 defaults 用，改名后以存档名为准）。 */
    val tmdbSectionDefaults: List<Pair<String, String>> = listOf(
        SECTION_TMDB_TV_HOT to "热播剧集",
        SECTION_TMDB_MOVIE_HOT to "热门电影",
        SECTION_TMDB_ANIME to "热门动漫",
        SECTION_TMDB_VARIETY to "热播综艺",
        SECTION_TMDB_MOVIE_FILTER to "电影筛选",
        SECTION_TMDB_TV_FILTER to "电视筛选",
        SECTION_TMDB_ANIME_FILTER to "动漫筛选",
        SECTION_TMDB_MOVIE_CHART to "电影榜单",
        SECTION_TMDB_TV_CHART to "电视剧榜单",
    )

    /**
     * 默认隐藏的栏目：我们添加的播出平台/热门榜单/平台热榜默认关闭，
     * 厂牌默认开启（不在本集合）；电影/电视剧榜单与热门榜单口径接近也默认隐藏，
     * 都可在编辑布局/首页与展示里打开；热门动漫/热播综艺默认显示。
     * 只影响无存档/新补入的栏目，已有存档的显隐不冲掉。
     */
    val defaultHiddenSectionIds: Set<String> = setOf(
        SECTION_TMDB_MOVIE_FILTER,
        SECTION_TMDB_TV_FILTER,
        SECTION_TMDB_ANIME_FILTER,
        SECTION_TMDB_MOVIE_CHART,
        SECTION_TMDB_TV_CHART,
    ) + defaultHiddenExtraSections.map { it.key }

    /**
     * 视图样式是否适用于该栏目：全部分类/播出平台/热门榜单/厂牌/平台热榜
     * 是专用分类卡/大卡，不走 VodCard 视图样式（它们的大小在
     * 「分类平台与榜单大小」里调），选择数据源时这些行不可勾选，不造假效果。
     */
    fun sectionStyleApplicable(id: String): Boolean =
        id != "cats" && HomeExtraSection.entries.none { it.key == id }

    private val mutableHomeLayoutVersion = MutableStateFlow(0)

    /** 编辑布局保存/恢复后递增，首页据此重读分区顺序。 */
    val homeLayoutVersionFlow: StateFlow<Int> = mutableHomeLayoutVersion

    private fun homeLayoutSourceHash(sourceKey: String): String =
        sourceKey.ifBlank { "default" }.hashCode().toUInt().toString(16)

    private fun homeLayoutKey(sourceKey: String): String =
        KVKeys.HOME_LAYOUT_SECTIONS_PREFIX + homeLayoutSourceHash(sourceKey)

    private fun homeLayoutDispersedKey(sourceKey: String): String =
        KVKeys.HOME_LAYOUT_DISPERSED_PREFIX + homeLayoutSourceHash(sourceKey)

    private fun encodeHomeLayoutSections(sections: List<HomeLayoutSection>): String =
        sections.joinToString("\n") { section ->
            listOf(
                escapeLayoutField(section.id),
                if (section.hidden) "1" else "0",
                escapeLayoutField(section.name),
                section.viewStyle?.let { cardViewStyleKey(it) }.orEmpty(),
                if (section.showTitle) "1" else "0",
                if (section.showYear) "1" else "0",
                cardSizeKey(section.cardSize),
            ).joinToString("\t")
        }

    /**
     * 把连排的添加四分区拆开间隔：非添加栏目相对顺序、改名、显隐、风格全保留，
     * 每个添加栏目插到它在默认顺序里的前一个非添加栏目之后
     * （播出平台在热播剧集后、热门榜单在热门动漫后、厂牌在热播综艺后、
     * 平台热榜在热门电影后）；锚点不在存档里时按默认位置比例插入，
     * 并避开与另一个添加栏目相邻。
     */
    private fun disperseExtraSections(
        stored: List<HomeLayoutSection>,
        defaults: List<Pair<String, String>>,
    ): List<HomeLayoutSection> {
        val extraIds = HomeExtraSection.entries.map { it.key }.toSet()
        val defaultIds = defaults.map { it.first }
        // 按默认相对顺序（播出平台→热门榜单→厂牌→平台热榜）逐个插入
        val extras = stored.filter { it.id in extraIds }
            .sortedBy { section ->
                defaultIds.indexOf(section.id).let { if (it < 0) Int.MAX_VALUE else it }
            }
        val result = stored.filterNot { it.id in extraIds }.toMutableList()
        var lastInsertedIndex = -10
        extras.forEach { extra ->
            val anchor = defaultIds.takeWhile { it != extra.id }
                .lastOrNull { it !in extraIds }
            val anchorIndex = result.indexOfFirst { it.id == anchor }
            var insertAt = if (anchorIndex >= 0) {
                anchorIndex + 1
            } else {
                val defaultIndex = defaultIds.indexOf(extra.id)
                if (defaultIndex < 0 || defaultIds.isEmpty()) {
                    result.size
                } else {
                    result.size * (defaultIndex + 1) / (defaultIds.size + 1)
                }
            }
            // 与上一个添加栏目至少隔一个栏目，相对顺序不乱
            if (insertAt < lastInsertedIndex + 2) insertAt = lastInsertedIndex + 2
            // 不与已插入的添加栏目相邻：前后是添加栏目就越过它找间隔位
            while (insertAt < result.size && result[insertAt].id in extraIds) {
                insertAt += 1
            }
            if (insertAt > 0 && insertAt <= result.size &&
                result[insertAt - 1].id in extraIds &&
                insertAt < result.size
            ) {
                insertAt += 1
                while (insertAt < result.size && result[insertAt].id in extraIds) {
                    insertAt += 1
                }
            }
            val finalIndex = insertAt.coerceIn(0, result.size)
            result.add(finalIndex, extra)
            lastInsertedIndex = finalIndex
        }
        return result
    }

    private fun escapeLayoutField(text: String): String = text
        .replace("\\", "\\\\")
        .replace("\t", "\\t")
        .replace("\n", "\\n")

    private fun unescapeLayoutField(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                when (text[i + 1]) {
                    't' -> { out.append('\t'); i += 2 }
                    'n' -> { out.append('\n'); i += 2 }
                    '\\' -> { out.append('\\'); i += 2 }
                    else -> { out.append(c); i += 1 }
                }
            } else {
                out.append(c); i += 1
            }
        }
        return out.toString()
    }

    /**
     * 读某片源的编辑布局：defaults 为当前首页实际分区（id to 默认名，默认顺序）。
     * 有存档按存档顺序/改名/显隐，存档里已不存在的分区丢弃、新出现的分区按默认位置补入；
     * 无存档用默认顺序，四分区相对顺序与显隐沿用旧四分区设置。
     */
    fun homeLayoutSections(
        sourceKey: String,
        defaults: List<Pair<String, String>>,
        defaultHiddenIds: Set<String> = defaultHiddenSectionIds,
        // 设置页 defaults 只有固定栏目（拿不到源站分区）：保留存档里的源站分区行，
        // 否则设置页一保存就把源站分区的顺序/风格冲掉
        keepUnknownStored: Boolean = false,
    ): List<HomeLayoutSection> {
        val storedRaw = KV.get(homeLayoutKey(sourceKey), "")
        if (storedRaw.isBlank()) {
            // 无存档默认顺序已拆开间隔，标记迁移已检查；
            // 之后手动保存的布局（含手动排在一起）不再被迁移改动
            if (KV.get(homeLayoutDispersedKey(sourceKey), "") != "1") {
                KV.put(homeLayoutDispersedKey(sourceKey), "1")
            }
            // 无存档按 defaults 的默认顺序排：四分区在 defaults 里已拆开间隔放，
            // 不再整块插到第一个四分区位置连着排；四分区彼此相对顺序沿用旧
            // 「首页分区顺序」设置，依次填进 defaults 给四分区留的间隔位置，
            // 显隐沿用旧设置（从未存过则三分区默认关闭、厂牌默认开启）。
            val extraOrder = homeExtraSectionOrder
            val extraHidden = homeExtraSectionHidden
            val extraIds = HomeExtraSection.entries.map { it.key }.toSet()
            var extraIndex = 0
            return defaults.map { (id, name) ->
                if (id in extraIds) {
                    val extra = extraOrder.getOrElse(extraIndex) {
                        HomeExtraSection.entries.first { it.key == id }
                    }
                    extraIndex += 1
                    HomeLayoutSection(
                        id = extra.key,
                        name = defaults.firstOrNull { it.first == extra.key }?.second
                            ?: extra.label,
                        hidden = extra in extraHidden,
                    )
                } else {
                    HomeLayoutSection(
                        id = id,
                        name = name,
                        hidden = id in defaultHiddenIds,
                    )
                }
            }.distinctBy { it.id }
        }
        // 存档格式（制表符分隔，字段已转义）：id / hidden / name /
        // viewStyle key（空=跟随全局）/ showTitle / showYear / cardSize key。
        // 后四字段为栏目独立风格追加，旧存档只有前三字段，缺省走默认值不丢行。
        val stored = storedRaw.lines().mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size < 3) return@mapNotNull null
            HomeLayoutSection(
                id = unescapeLayoutField(parts[0]),
                hidden = parts[1] == "1",
                name = unescapeLayoutField(parts[2]),
                viewStyle = parts.getOrNull(3)
                    ?.takeIf { it.isNotBlank() }
                    ?.let { cardViewStyleFromKey(it) },
                showTitle = parts.getOrNull(4) != "0",
                showYear = parts.getOrNull(5) != "0",
                cardSize = cardSizeFromKey(parts.getOrNull(6).orEmpty()),
            )
        }.distinctBy { it.id }
        // 一次性连排迁移：旧默认把添加的四分区连着排（存档里三个以上相邻），
        // 升级后第一次读存档时拆开间隔排并落盘，改名/显隐/风格/其他栏目顺序保留。
        // 只做一次并打标记；手动保存过的布局在 saveHomeLayoutSections 里打标记，
        // 之后用户自己排在一起也不会再被拆。恢复默认走默认顺序，本身就是分散的。
        var effectiveStored = stored
        if (KV.get(homeLayoutDispersedKey(sourceKey), "") != "1") {
            val extraIds = HomeExtraSection.entries.map { it.key }.toSet()
            var run = 0
            var maxRun = 0
            stored.forEach { section ->
                if (section.id in extraIds) {
                    run += 1
                    if (run > maxRun) maxRun = run
                } else {
                    run = 0
                }
            }
            if (maxRun >= 3) {
                effectiveStored = disperseExtraSections(stored, defaults)
                // 落盘的是完整存档行（含 defaults 里没有的源站分区行），不丢行
                KV.put(homeLayoutKey(sourceKey), encodeHomeLayoutSections(effectiveStored))
            }
            KV.put(homeLayoutDispersedKey(sourceKey), "1")
        }
        val defaultIds = defaults.map { it.first }.toSet()
        val kept = if (keepUnknownStored) {
            effectiveStored
        } else {
            effectiveStored.filter { it.id in defaultIds }
        }
        val keptIds = kept.map { it.id }.toSet()
        // 新分区按其默认下标插入，避免一律堆到末尾打乱用户顺序；
        // 默认隐藏的栏目（如电影/电视剧榜单）补入时带 hidden，用户可在编辑布局打开
        val result = kept.toMutableList()
        defaults.forEachIndexed { index, (id, name) ->
            if (id !in keptIds) {
                result.add(
                    index.coerceIn(0, result.size),
                    HomeLayoutSection(
                        id = id,
                        name = name,
                        hidden = id in defaultHiddenIds,
                    ),
                )
            }
        }
        return result
    }

    fun saveHomeLayoutSections(sourceKey: String, sections: List<HomeLayoutSection>) {
        KV.put(homeLayoutKey(sourceKey), encodeHomeLayoutSections(sections))
        // 手动保存 = 用户自己的排法（含恢复默认保存的分散顺序），连排迁移不再动它
        KV.put(homeLayoutDispersedKey(sourceKey), "1")
        mutableHomeLayoutVersion.value += 1
    }

    fun resetHomeLayoutSections(sourceKey: String) {
        KV.put(homeLayoutKey(sourceKey), "")
        KV.put(homeLayoutDispersedKey(sourceKey), "1")
        mutableHomeLayoutVersion.value += 1
    }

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

    /**
     * 大海报来源：rec 推荐（默认，与此前一致）/ hot 热门榜单 / platform 播出平台 /
     * studio 影视与动画厂牌 / platform_hot 平台热榜 / sort:<分区id> 源站分区。
     * 所选来源无数据时首页自动回退推荐，不空白。
     */
    var heroSource: String
        get() = KV.get(KVKeys.HOME_HERO_SOURCE, "").ifBlank { "rec" }
        set(value) {
            KV.put(KVKeys.HOME_HERO_SOURCE, value)
            mutableHeroSource.value = value
        }

    private val mutableHeroSource = MutableStateFlow(heroSource)

    val heroSourceFlow: StateFlow<String> = mutableHeroSource

    /** 大海报轮播张数 3-10，默认 5（与此前固定张数一致）。 */
    var heroCount: Int
        get() = KV.get(KVKeys.HOME_HERO_COUNT, 0).let { if (it in 3..10) it else 5 }
        set(value) {
            val clamped = value.coerceIn(3, 10)
            KV.put(KVKeys.HOME_HERO_COUNT, clamped)
            mutableHeroCount.value = clamped
        }

    private val mutableHeroCount = MutableStateFlow(heroCount)

    val heroCountFlow: StateFlow<Int> = mutableHeroCount

    /** 大海报自动轮播间隔秒数，0 关闭自动轮播，默认 5 秒。 */
    var heroIntervalSec: Int
        get() = KV.get(KVKeys.HOME_HERO_INTERVAL, -1).let { if (it in 0..30) it else 5 }
        set(value) {
            val clamped = value.coerceIn(0, 30)
            KV.put(KVKeys.HOME_HERO_INTERVAL, clamped)
            mutableHeroIntervalSec.value = clamped
        }

    private val mutableHeroIntervalSec = MutableStateFlow(heroIntervalSec)

    val heroIntervalSecFlow: StateFlow<Int> = mutableHeroIntervalSec

    /**
     * 海报入场特效 id（auto/star_ring/drop_card/wave_flip/fan/side_slide/off），
     * 默认 auto。枚举解析在 ui.components.PosterEntranceEffect.fromId，未知 id 回 auto。
     */
    var posterEntranceEffect: String
        get() = KV.get(KVKeys.HOME_POSTER_ENTRANCE_EFFECT, "").ifBlank { "auto" }
        set(value) {
            val id = value.ifBlank { "auto" }
            KV.put(KVKeys.HOME_POSTER_ENTRANCE_EFFECT, id)
            mutablePosterEntranceEffect.value = id
        }

    private val mutablePosterEntranceEffect = MutableStateFlow(posterEntranceEffect)

    val posterEntranceEffectFlow: StateFlow<String> = mutablePosterEntranceEffect

    /** 海报入场动画时长毫秒，300-2000、50ms 一档吸附，默认 900。 */
    var posterEntranceDurationMs: Int
        get() = KV.get(KVKeys.HOME_POSTER_ENTRANCE_DURATION_MS, 0)
            .let { if (it in 300..2000) ((it + 25) / 50) * 50 else 900 }
        set(value) {
            val snapped = ((value.coerceIn(300, 2000) + 25) / 50) * 50
            KV.put(KVKeys.HOME_POSTER_ENTRANCE_DURATION_MS, snapped)
            mutablePosterEntranceDurationMs.value = snapped
        }

    private val mutablePosterEntranceDurationMs =
        MutableStateFlow(posterEntranceDurationMs)

    val posterEntranceDurationMsFlow: StateFlow<Int> = mutablePosterEntranceDurationMs

    /** 首页观看历史栏目显隐（…菜单→首页显示），默认显示；无历史/无痕时不渲染不留洞。 */
    var showWatchHistory: Boolean
        get() = KV.get(KVKeys.HOME_SHOW_WATCH_HISTORY, true)
        set(value) {
            KV.put(KVKeys.HOME_SHOW_WATCH_HISTORY, value)
            mutableShowWatchHistory.value = value
        }

    private val mutableShowWatchHistory = MutableStateFlow(showWatchHistory)

    val showWatchHistoryFlow: StateFlow<Boolean> = mutableShowWatchHistory

    /**
     * 首页栏目筛选按钮显隐（…菜单→首页显示），默认显示。
     * 口径：TMDB/平台/榜单栏目标题右侧 › 入口（源站分区/推荐已统一简单 › 箭头）；
     * 关掉只藏入口，栏目内容与点卡播放不变。
     */
    var showFilterButton: Boolean
        get() = KV.get(KVKeys.HOME_SHOW_FILTER_BUTTON, true)
        set(value) {
            KV.put(KVKeys.HOME_SHOW_FILTER_BUTTON, value)
            mutableShowFilterButton.value = value
        }

    private val mutableShowFilterButton = MutableStateFlow(showFilterButton)

    val showFilterButtonFlow: StateFlow<Boolean> = mutableShowFilterButton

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

    /**
     * 自定义首页卡片大小档位，标准 = 现在的卡宽/列数。
     * scale 为栏目级/分区级相对缩放（小 0.85 / 中 1 / 大 1.2）。
     */
    enum class CardSize(val scale: Float) {
        Small(0.85f),
        Standard(1f),
        Large(1.2f),
    }

    fun cardSizeKey(size: CardSize): String = when (size) {
        CardSize.Small -> "small"
        CardSize.Standard -> "standard"
        CardSize.Large -> "large"
    }

    fun cardSizeFromKey(key: String): CardSize = when (key) {
        "small" -> CardSize.Small
        "large" -> CardSize.Large
        else -> CardSize.Standard
    }

    /** 卡片视图样式持久化 key（全局设置与栏目独立风格共用同一套编码）。 */
    fun cardViewStyleKey(style: CardViewStyle): String = when (style) {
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
        CardViewStyle.SideInfo -> "side_info"
        CardViewStyle.Summary -> "summary"
    }

    /** 未知 key 回 null（栏目存档存坏/旧版不认识的样式按跟随全局处理，不崩）。 */
    fun cardViewStyleFromKey(key: String): CardViewStyle? =
        CardViewStyle.entries.firstOrNull { cardViewStyleKey(it) == key }

    /**
     * 「分类平台与榜单大小」五项：全部分类/播出平台/热门榜单/平台热榜/厂牌榜单，
     * 各小中大独立调（专用大卡/分类卡不走栏目视图样式，大小在这里调）。
     */
    enum class SectionSizeTarget(val kvKey: String, val label: String) {
        Cats(KVKeys.HOME_CATS_CARD_SIZE, "全部分类"),
        Platform(KVKeys.HOME_PLATFORM_CARD_SIZE, "播出平台"),
        Hot(KVKeys.HOME_HOT_CARD_SIZE, "热门榜单"),
        PlatformHot(KVKeys.HOME_PLATFORM_HOT_CARD_SIZE, "平台热榜"),
        Studio(KVKeys.HOME_STUDIO_CARD_SIZE, "厂牌榜单"),
    }

    private val mutableSectionCardSizes = MutableStateFlow(
        SectionSizeTarget.entries.associateWith {
            cardSizeFromKey(KV.get(it.kvKey, ""))
        },
    )

    val sectionCardSizesFlow: StateFlow<Map<SectionSizeTarget, CardSize>> =
        mutableSectionCardSizes

    fun sectionCardSize(target: SectionSizeTarget): CardSize =
        mutableSectionCardSizes.value[target] ?: CardSize.Standard

    fun setSectionCardSize(target: SectionSizeTarget, size: CardSize) {
        KV.put(target.kvKey, cardSizeKey(size))
        mutableSectionCardSizes.value = mutableSectionCardSizes.value + (target to size)
    }

    /** 首页卡片视图样式（选择视图），Vertical = 默认竖向卡片。 */
    enum class CardViewStyle { Vertical, Horizontal, Wide, Journal, Arch, DoubleStill, BigHorizontal, SquareGrid, GlassCapsule, SlantDuo, TicketStub, Gallery3D, ArcShelf, ParallaxWide, MirrorLake, Polaroid, CurtainCinema, CorridorMirror, DualScreen, FanShadow, VinylRecord, BlindsLight, ComicPanels, SpotlightStage, HardcoverAlbum, RetroTv, StarTrail, CloseUp, SideInfo, Summary }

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
        get() = cardSizeFromKey(KV.get(KEY_CARD_SIZE, ""))
        set(value) {
            KV.put(KEY_CARD_SIZE, cardSizeKey(value))
            mutableCardSize.value = value
        }

    private val mutableCardSize = MutableStateFlow(cardSize)

    val cardSizeFlow: StateFlow<CardSize> = mutableCardSize

    /** 卡片视图样式，默认竖向卡片；自定义开关关时首页始终用竖向。 */
    var cardViewStyle: CardViewStyle
        get() = cardViewStyleFromKey(KV.get(KEY_CARD_VIEW_STYLE, ""))
            ?: CardViewStyle.Vertical
        set(value) {
            KV.put(KEY_CARD_VIEW_STYLE, cardViewStyleKey(value))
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
