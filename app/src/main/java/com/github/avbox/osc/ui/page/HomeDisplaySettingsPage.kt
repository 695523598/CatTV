package com.github.avbox.osc.ui.page

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.R
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.CategoryStyleOption
import com.github.avbox.osc.ui.components.CategoryStyleOptions
import com.github.avbox.osc.ui.components.HomeCategoryCard
import com.github.avbox.osc.ui.components.HomeCategoryGlassCapsule
import com.github.avbox.osc.ui.components.RatingBadgeIcon
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.components.SettingsSliderRow
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.settings.UiSettingsState
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.CardPreviewSamples
import com.github.avbox.osc.util.TmdbImages
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.github.avbox.osc.ui.components.MediaBadgeImage
import com.github.avbox.osc.ui.components.MediaBadgeRow
import com.github.avbox.osc.ui.components.PosterEntranceEffect
import com.github.avbox.osc.ui.components.posterEntrance
import coil3.compose.AsyncImage
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.MediaBadgePack
import com.github.avbox.osc.util.MediaBadges
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * 「首页与展示」设置页（仿参考图分组卡片）：
 * 首页海报（小海报刮削 / 海报展示样式 / 沉浸式海报）、全部分类样式、评分图标。
 * 海报展示样式原在配置管理→TMDB 页、全部分类样式与评分图标原在首页布局面板，
 * 现统一收进本页，旧入口已移除，持久化键不变。
 */
@Composable
fun HomeDisplaySettingsScreen(onNavigateBack: () -> Unit) {
    val smallPosterScrape by HomeSettings.smallPosterScrapeFlow.collectAsStateWithLifecycle()
    val immersiveHero by HomeSettings.immersiveHeroFlow.collectAsStateWithLifecycle()
    val dualAmbience by HomeSettings.dualAmbienceFlow.collectAsStateWithLifecycle()
    val artTitle by HomeSettings.artTitleFlow.collectAsStateWithLifecycle()
    val categoryStyle by HomeSettings.categoryStyleFlow.collectAsStateWithLifecycle()
    var posterStyle by remember {
        mutableStateOf(TmdbPosterStyle.of(KV.get(KVKeys.TMDB_POSTER_STYLE, 0)))
    }
    val scrollState = rememberScrollState()
    // 全部分类样式：点行进第二个界面「选择视图」大弹层，不在设置页直接展开往下拉
    var showCategoryStylePicker by remember { mutableStateOf(false) }

    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(R.string.settings_home_display),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(
                R.drawable.ic_arrow_left,
                stringResource(R.string.common_back),
                onClick = onNavigateBack,
            )
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))

            SettingsGroup(title = stringResource(R.string.settings_home_poster_section)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_dual_ambience),
                        subtitle = stringResource(R.string.settings_dual_ambience_subtitle),
                        checked = dualAmbience,
                        onCheckedChange = { HomeSettings.dualAmbience = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_art_title),
                        subtitle = stringResource(R.string.settings_art_title_subtitle),
                        checked = artTitle,
                        onCheckedChange = { HomeSettings.artTitle = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_small_poster_scrape),
                        subtitle = stringResource(R.string.settings_small_poster_scrape_subtitle),
                        checked = smallPosterScrape,
                        onCheckedChange = { HomeSettings.smallPosterScrape = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    HomeDisplayOptionRow(
                        title = stringResource(R.string.tmdb_poster_style),
                        valueText = stringResource(posterStyle.labelRes()),
                        options = TmdbPosterStyle.entries.map { stringResource(it.labelRes()) },
                        selectedIndex = posterStyle.ordinal,
                        onSelect = { index ->
                            val style = TmdbPosterStyle.of(index)
                            posterStyle = style
                            KV.put(KVKeys.TMDB_POSTER_STYLE, style.ordinal)
                            TmdbPoster.notifyConfigChanged()
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_immersive_hero),
                        subtitle = stringResource(R.string.settings_immersive_hero_subtitle),
                        checked = immersiveHero,
                        onCheckedChange = { HomeSettings.immersiveHero = it },
                    )
                }
            }

            SettingsGroup(title = stringResource(R.string.settings_card_preview_section)) {
                CardPreviewSection()
            }

            // 评分图标大小/显隐/排序：与「分级与徽章」页同一份状态，
            // 本页也放一份好找（用户反馈在首页与展示里找不到调节大小）
            SettingsGroup(title = "评分图标") {
                RatingIconsSection(collapsible = true)
            }

            SettingsGroup(title = "全部分类样式") {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsRow(
                        title = "全部分类",
                        subtitle = "点开选择分类卡片样式",
                        valueText = CategoryStyleOptions
                            .firstOrNull { it.style == categoryStyle }?.name ?: "自动",
                        onClick = { showCategoryStylePicker = true },
                    )
                }
            }
            if (showCategoryStylePicker) {
                CategoryStylePickerSheet(
                    onDismiss = { showCategoryStylePicker = false },
                )
            }

            // 首页栏目（照模板栏目行：栏目名+第N栏+开关+›进选择视图），
            // 与首页编辑布局同源同一份 homeLayoutSections
            SettingsGroup(title = "首页栏目") {
                // 观看历史开关与首页…浮窗「显示观看历史」同源，关掉首页整栏不渲染
                SettingsCard(SettingsCardPosition.SINGLE) {
                    val showHistory by HomeSettings.showWatchHistoryFlow
                        .collectAsStateWithLifecycle()
                    SettingsSwitchRow(
                        title = "显示观看历史",
                        subtitle = "关掉后首页不显示观看历史栏目",
                        checked = showHistory,
                        onCheckedChange = { HomeSettings.showWatchHistory = it },
                    )
                }
                HomeSectionsSettingsSection()
            }

            // 分类平台与榜单大小：专用大卡/分类卡各小中大
            SettingsGroup(title = "分类平台与榜单大小") {
                SectionSizesSettingsSection()
            }

            // 首页分区顺序/改名/显隐统一走首页右上角 …「编辑布局」，此处不再单设

            // 首页海报排列数 / 默认启动页 / 历史记录上限（照参考图一张卡三行）
            SettingsGroup(title = null) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    val posterColumns by HomeSettings.homePosterColumnsFlow
                        .collectAsStateWithLifecycle()
                    val columnOptions = listOf(0, 3, 4, 5)
                    HomeDisplayOptionRow(
                        title = stringResource(R.string.settings_home_poster_columns),
                        subtitle = if (posterColumns == 0) {
                            stringResource(R.string.settings_home_poster_columns_auto)
                        } else {
                            stringResource(
                                R.string.settings_home_poster_columns_value,
                                posterColumns,
                            )
                        },
                        options = columnOptions.map { columns ->
                            if (columns == 0) {
                                stringResource(R.string.settings_home_poster_columns_auto)
                            } else {
                                stringResource(
                                    R.string.settings_home_poster_columns_value,
                                    columns,
                                )
                            }
                        },
                        selectedIndex = columnOptions.indexOf(posterColumns).coerceAtLeast(0),
                        onSelect = { idx -> HomeSettings.homePosterColumns = columnOptions[idx] },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    val startPage by HomeSettings.defaultStartPageFlow
                        .collectAsStateWithLifecycle()
                    val startOptions = listOf(
                        HomeSettings.DefaultStartPage.Vod to R.string.common_vod,
                        HomeSettings.DefaultStartPage.Live to R.string.common_live,
                        HomeSettings.DefaultStartPage.Collect to R.string.common_collect,
                        HomeSettings.DefaultStartPage.Mine to R.string.tab_mine,
                    )
                    HomeDisplayOptionRow(
                        title = stringResource(R.string.settings_default_page),
                        subtitle = stringResource(R.string.settings_default_page_subtitle),
                        valueText = stringResource(
                            startOptions.first { it.first == startPage }.second
                        ),
                        options = startOptions.map { stringResource(it.second) },
                        selectedIndex = startOptions.indexOfFirst { it.first == startPage }
                            .coerceAtLeast(0),
                        onSelect = { idx ->
                            val page = startOptions[idx].first
                            HomeSettings.defaultStartPage = page
                            UiSettingsState.defaultLoadLive =
                                page == HomeSettings.DefaultStartPage.Live
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    // 显示顺序 10/30/50/100 条，对应存储 index 3/0/1/2
                    val historyOrder = listOf(3, 0, 1, 2)
                    HomeDisplayOptionRow(
                        title = stringResource(R.string.settings_history_limit),
                        subtitle = stringResource(R.string.settings_history_limit_subtitle),
                        valueText = stringResource(
                            R.string.settings_history_limit_value,
                            HistoryHelper.getHisNum(SearchSettingsState.config.historyNumIndex),
                        ),
                        options = historyOrder.map {
                            stringResource(
                                R.string.settings_history_limit_value,
                                HistoryHelper.getHisNum(it),
                            )
                        },
                        selectedIndex = historyOrder
                            .indexOf(SearchSettingsState.config.historyNumIndex)
                            .coerceAtLeast(0),
                        onSelect = { idx ->
                            SearchSettingsState.historyNumIndex = historyOrder[idx]
                        },
                    )
                }
            }

            // 收藏页布局 / 导航栏隐藏直播（照参考图一张卡两行，与偏好设置共用同一状态）
            SettingsGroup(title = null) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    val collectOptions = listOf(
                        3 to R.string.settings_collect_columns_three,
                        2 to R.string.settings_collect_columns_two,
                        1 to R.string.settings_collect_columns_list,
                    )
                    val collectColumns = UiSettingsState.config.collectColumns
                    HomeDisplayOptionRow(
                        title = stringResource(R.string.settings_collect_columns),
                        valueText = stringResource(
                            collectOptions.firstOrNull { it.first == collectColumns }?.second
                                ?: R.string.settings_collect_columns_three
                        ),
                        options = collectOptions.map { stringResource(it.second) },
                        selectedIndex = collectOptions.indexOfFirst { it.first == collectColumns }
                            .coerceAtLeast(0),
                        onSelect = { idx ->
                            UiSettingsState.collectColumns = collectOptions[idx].first
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_nav_live_hidden),
                        checked = UiSettingsState.config.navLiveHidden,
                        onCheckedChange = { UiSettingsState.navLiveHidden = it },
                    )
                }
            }
        }
    }
}

/**
 * 「全部分类样式」选择视图内容（大弹层内）：说明文字 + 8 种样式每种一个
 * 大圆角分组卡（样式名 + 右侧单选圈 + 横滑一排真实海报预览卡，
 * 卡下示例分类名）；「自动」只有一行、无预览。点分组即应用并持久化
 * （HomeSettings.categoryStyle，沿用原逻辑），选中态主色描边 + 单选填充。
 * 海报用 CardPreviewSamples 样本池（当前源首页真实海报），为空时走
 * TMDB 热门片兜底，再不行组件内渐变占位，不阻塞页面。
 */
/**
 * 首页与展示专用选择行：一行入口 + 点开大弹层分组选，
 * 不用下拉菜单、不在设置页摊开（用户 2026-12-31 定版，只本页）。
 */
@Composable
private fun HomeDisplayOptionRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    subtitle: String? = null,
    valueText: String? = null,
) {
    var showSheet by remember { mutableStateOf(false) }
    SettingsRow(
        title = title,
        subtitle = subtitle,
        valueText = valueText ?: options.getOrNull(selectedIndex),
        onClick = { showSheet = true },
    )
    if (showSheet) {
        AVBoxBottomSheet(
            onDismissRequest = { showSheet = false },
            modifier = Modifier.heightIn(max = 720.dp),
            title = title,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            isScrollable = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                options.forEachIndexed { index, option ->
                    val selected = index == selectedIndex
                    Surface(
                        onClick = {
                            onSelect(index)
                            showSheet = false
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceBright,
                        border = if (selected) {
                            androidx.compose.foundation.BorderStroke(
                                2.dp,
                                MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = 16.dp,
                                vertical = 14.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Text(
                                    text = "使用中",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/**
 * 「分级与徽章」独立设置页：影视分级标识 / 点播分级角标 / 角标显示时长 /
 * 评分图标 / 影视徽章。设置主页入口直达本页，不再跳首页与展示页
 * 靠滚动定位。影视徽章子页（商店/已安装/自定义源/预览/分组开关）在本页内
 * 切换显示，返回键先回徽章主页、再退出本页。
 */
private enum class BadgeSubPage(val title: String) {
    SHOP("徽章商店"),
    INSTALLED("已安装徽章包"),
    CUSTOM("自定义徽章源"),
    PREVIEW("徽章预览"),
    GROUPS("分组与单枚开关"),
}

@Composable
fun RatingBadgesSettingsScreen(onNavigateBack: () -> Unit) {
    var badgeSubPage by remember { mutableStateOf<BadgeSubPage?>(null) }
    // 分包预览当前打开的包（null=包列表）；状态放本层，
    // 这样顶栏标题能显示包名、返回键先回包列表再回徽章主页
    var badgePreviewPackUrl by remember { mutableStateOf<String?>(null) }
    // 分组与单枚开关：当前打开的包 + 分组详情（学人家按包分行、点组进详情）
    var badgeGroupsPackUrl by remember { mutableStateOf<String?>(null) }
    var badgeGroupDetailId by remember { mutableStateOf<String?>(null) }
    val badgePacks by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    fun badgeBack() {
        when {
            badgeSubPage == BadgeSubPage.PREVIEW && badgePreviewPackUrl != null ->
                badgePreviewPackUrl = null
            badgeSubPage == BadgeSubPage.GROUPS && badgeGroupDetailId != null ->
                badgeGroupDetailId = null
            badgeSubPage == BadgeSubPage.GROUPS && badgeGroupsPackUrl != null ->
                badgeGroupsPackUrl = null
            else -> badgeSubPage = null
        }
    }
    BackHandler(enabled = badgeSubPage != null) { badgeBack() }
    // 进徽章设置页：确保内置 Glass 已装；自动更新开且超 24 小时后台刷新订阅包
    LaunchedEffect(Unit) {
        MediaBadges.ensureBuiltin()
        MediaBadges.refreshPacksIfNeeded()
    }
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = when {
                    badgeSubPage == BadgeSubPage.PREVIEW &&
                        badgePreviewPackUrl != null ->
                        badgePacks.firstOrNull { it.url == badgePreviewPackUrl }?.name
                            ?: "徽章预览"
                    badgeSubPage == BadgeSubPage.GROUPS &&
                        badgeGroupDetailId != null -> "分组详情"
                    badgeSubPage == BadgeSubPage.GROUPS &&
                        badgeGroupsPackUrl != null -> "徽章分组"
                    else -> badgeSubPage?.title
                        ?: stringResource(R.string.settings_entry_badges)
                },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(
                R.drawable.ic_arrow_left,
                stringResource(R.string.common_back),
                onClick = {
                    if (badgeSubPage != null) badgeBack() else onNavigateBack()
                },
            )
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))
            val subPage = badgeSubPage
            if (subPage == null) {
                SettingsGroup(title = "分级与徽章") {
                    AgeRatingSettingsSection()
                }
                SettingsGroup(title = "评分图标") {
                    RatingIconsSection()
                }
                SettingsGroup(title = "影视徽章") {
                    MediaBadgesSection(
                        onOpenSubPage = {
                            badgePreviewPackUrl = null
                            badgeGroupsPackUrl = null
                            badgeGroupDetailId = null
                            badgeSubPage = it
                        },
                        onOpenGroupsPack = { packUrl ->
                            badgeGroupsPackUrl = packUrl
                            badgeGroupDetailId = null
                            badgeSubPage = BadgeSubPage.GROUPS
                        },
                    )
                }
            } else {
                MediaBadgeSubPageContent(
                    page = subPage,
                    onOpenSubPage = { badgeSubPage = it },
                    previewPackUrl = badgePreviewPackUrl,
                    onPreviewPackChange = { badgePreviewPackUrl = it },
                    groupsPackUrl = badgeGroupsPackUrl,
                    onGroupsPackChange = { badgeGroupsPackUrl = it },
                    groupDetailId = badgeGroupDetailId,
                    onGroupDetailChange = { badgeGroupDetailId = it },
                )
            }
        }
    }
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryStyleSection(
    selectedStyle: HomeSettings.CategoryStyle,
    previewScale: Float = 1f,
    groupRequesters: List<BringIntoViewRequester>? = null,
) {
    val homeSamples by CardPreviewSamples.flow.collectAsStateWithLifecycle()
    var tmdbSamples by remember { mutableStateOf<List<Movie.Video>>(emptyList()) }
    LaunchedEffect(homeSamples.isEmpty()) {
        if (homeSamples.isEmpty() && tmdbSamples.isEmpty()) {
            tmdbSamples = loadTmdbPreviewSamples()
        }
    }
    val posterPool = homeSamples.ifEmpty { tmdbSamples }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "点选样式即可应用到所有接口。自动模式下，已有导航卡片时隐藏全部分类。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        CategoryStyleOptions.forEachIndexed { index, option ->
            CategoryStyleGroupCard(
                option = option,
                selected = selectedStyle == option.style,
                posterPool = posterPool,
                styleIndex = index,
                previewScale = previewScale,
                requester = groupRequesters?.getOrNull(index),
                // 点选即生效并持久化；取消只是关弹层，不另设保存步骤
                onClick = { HomeSettings.categoryStyle = option.style },
            )
        }
    }
}

/** 全部分类样式说明（选择视图分组卡副标题）。 */
private fun categoryStyleDescription(style: HomeSettings.CategoryStyle): String =
    when (style) {
        HomeSettings.CategoryStyle.Auto -> "跟随首页布局，已有导航卡片时自动隐藏"
        HomeSettings.CategoryStyle.SlantGallery -> "斜切拼贴海报，分类名压在左下"
        HomeSettings.CategoryStyle.MidnightLibrary -> "深色片库感，竖版海报配金色短线"
        HomeSettings.CategoryStyle.SlantDuo -> "两张海报斜切拼接，利落醒目"
        HomeSettings.CategoryStyle.StepAlbum -> "海报阶梯叠放，像翻画册"
        HomeSettings.CategoryStyle.GlassCapsule -> "玻璃胶囊，轻盈通透"
        HomeSettings.CategoryStyle.BigPoster -> "大图横幅，分类名更醒目"
        HomeSettings.CategoryStyle.RoundGrid -> "圆形海报网格，圆润紧凑"
    }

/** 全部分类单个样式分组卡：样式名 + 说明 + 单选圈 + 横滑真实海报预览排。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryStyleGroupCard(
    option: CategoryStyleOption,
    selected: Boolean,
    posterPool: List<Movie.Video>,
    styleIndex: Int,
    previewScale: Float = 1f,
    requester: BringIntoViewRequester? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (requester != null) {
                    Modifier.bringIntoViewRequester(requester)
                } else {
                    Modifier
                },
            )
            .then(
                if (selected) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp))
                } else {
                    Modifier
                },
            ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = option.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (selected) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "使用中",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }
                    Text(
                        text = categoryStyleDescription(option.style),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .border(
                            2.dp,
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                    }
                }
            }
            // 「自动」只有一行、无预览（照参考图）
            if (option.style != HomeSettings.CategoryStyle.Auto) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    listOf("热门电影", "热播剧集", "热门动漫", "热门综艺")
                        .forEachIndexed { cardIndex, categoryName ->
                            // 每张卡从海报池不同位置取图，避免一排长得一模一样
                            val videos = posterPool
                                .rotated(styleIndex * 2 + cardIndex * 3)
                                .take(4)
                            ScaledBox(scale = previewScale) {
                                if (option.style == HomeSettings.CategoryStyle.GlassCapsule) {
                                    HomeCategoryGlassCapsule(
                                        name = categoryName,
                                        videos = videos,
                                        onClick = onClick,
                                    )
                                } else {
                                    HomeCategoryCard(
                                        style = option.style,
                                        name = categoryName,
                                        videos = videos,
                                        onClick = onClick,
                                    )
                                }
                            }
                        }
                }
            }
        }
    }
}



/**
 * 首页 … 菜单「卡片选择」大弹层（照截图「选择视图」）：底部大弹层上拉，
 * 取消+标题、顶部胶囊锚点滚动、30 种样式分组卡真实海报大图预览、
 * 选中粉色描边，点选即应用（与设置页卡片预览同一份状态）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CardViewStylePickerSheet(onDismiss: () -> Unit) {
    val cardViewStyle by HomeSettings.cardViewStyleFlow.collectAsStateWithLifecycle()
    val customCard by HomeSettings.customCardFlow.collectAsStateWithLifecycle()
    val cardSize by HomeSettings.cardSizeFlow.collectAsStateWithLifecycle()
    val posterPool = rememberPreviewPosterPool()
    val scope = rememberCoroutineScope()
    val groupRequesters = remember { CardViewStyleOptions.map { BringIntoViewRequester() } }
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 820.dp),
        title = "选择视图",
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CardViewStyleOptions.forEachIndexed { index, option ->
                    val selected = customCard && cardViewStyle == option.style
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer,
                            )
                            .then(
                                if (selected) Modifier else Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    RoundedCornerShape(18.dp),
                                ),
                            )
                            .clickable { scope.launch { groupRequesters[index].bringIntoView() } }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(option.nameRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CardViewStyleOptions.forEachIndexed { index, option ->
                    CardStyleGroupCard(
                        option = option,
                        selected = customCard && cardViewStyle == option.style,
                        videos = posterPool.rotated(index * 3)
                            .take(if (option.style.isWidePreview()) 4 else 6),
                        cardSize = cardSize,
                        requester = groupRequesters[index],
                        previewScale = 1.35f,
                        onSelect = {
                            HomeSettings.cardViewStyle = option.style
                            HomeSettings.customCard = true
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * 全部分类样式「选择视图」大弹层（照人家第二个界面）：
 * 取消 + 选择视图标题、样式胶囊横滑锚点、8 种样式分组卡
 * （分组标题 + 说明 + 真实海报预览卡横滑），选中态描边 + 使用中，
 * 点选即生效；取消只是关弹层、不另设保存。设置页「全部分类」行与
 * 首页 … 菜单「分类设置」共用本弹层，同一份状态。不用下拉菜单、
 * 不在设置页直接展开往下拉。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CategoryStylePickerSheet(onDismiss: () -> Unit) {
    val categoryStyle by HomeSettings.categoryStyleFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val groupRequesters = remember { CategoryStyleOptions.map { BringIntoViewRequester() } }
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 820.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // 顶部：取消 / 选择视图（照人家第二个界面）
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "取消",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onDismiss() }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    text = "选择视图",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                // 右侧留与「取消」等宽的空位，让标题真正居中
                Spacer(Modifier.width(56.dp))
            }
            Spacer(Modifier.height(12.dp))
            // 样式胶囊横滑：点按滚动到对应分组（不直接切换样式）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CategoryStyleOptions.forEachIndexed { index, option ->
                    val selected = categoryStyle == option.style
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer,
                            )
                            .then(
                                if (selected) Modifier else Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    RoundedCornerShape(18.dp),
                                ),
                            )
                            .clickable {
                                scope.launch { groupRequesters[index].bringIntoView() }
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            CategoryStyleSection(
                selectedStyle = categoryStyle,
                previewScale = 1.35f,
                groupRequesters = groupRequesters,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * 预览海报池（卡片选择/全部分类/海报与动效共用）：优先首页已加载影片，
 * TMDB 热门片始终作替换样本追加在后（走现有 TMDB 链路，含图片代理设置）。
 * 只保留带真实图片地址的样本：源站 pic 为空的剔除；已有 TMDB 缓存海报的
 * 换成 TMDB 图（走图片代理/DNS 容错的 Coil 全局 loader）。加载失败时
 * PreviewPosterImage 自动换下一张样本，不留空白占位。
 */
@Composable
internal fun rememberPreviewPosterPool(enabled: Boolean = true): List<Movie.Video> {
    val homeSamples by CardPreviewSamples.flow.collectAsStateWithLifecycle()
    var tmdbSamples by remember { mutableStateOf<List<Movie.Video>>(emptyList()) }
    LaunchedEffect(enabled) {
        if (enabled && tmdbSamples.isEmpty()) {
            tmdbSamples = loadTmdbPreviewSamples()
        }
    }
    return remember(homeSamples, tmdbSamples) {
        val seen = HashSet<String>()
        val pool = ArrayList<Movie.Video>()
        for (video in homeSamples + tmdbSamples) {
            val name = video.name?.trim().orEmpty()
            if (name.isEmpty()) continue
            // 已有 TMDB 缓存海报优先换 TMDB 图（图片代理/DNS 容错生效）
            val tmdbPath = TmdbPoster.cachedPoster(name, video.year, video.en)
                ?.takeIf { it.isNotBlank() }
            val pic = when {
                tmdbPath != null && !tmdbPath.startsWith("http") ->
                    TmdbImages.imageUrl(tmdbPath, true)
                tmdbPath != null -> tmdbPath
                else -> normalizePreviewPic(video.pic)
            } ?: continue
            if (!seen.add(pic)) continue
            pool += Movie.Video().apply {
                this.name = name
                this.en = video.en
                this.pic = pic
                this.year = video.year
                this.note = video.note
                this.area = video.area
            }
            if (pool.size >= 24) break
        }
        pool
    }
}

/** 预览图地址规范化：协议相对补 https，非 http(s) 视为无图。 */
internal fun normalizePreviewPic(raw: String?): String? {
    val pic = raw?.trim().orEmpty()
    return when {
        pic.startsWith("https://") || pic.startsWith("http://") -> pic
        pic.startsWith("//") -> "https:$pic"
        else -> null
    }
}

/**
 * 单张预览海报：从海报池 slot 位置起依次尝试，加载失败自动换下一张样本，
 * 全部失败才落渐变+片名（不留空白）。Coil 全局 loader 带图片代理/DNS 容错。
 */
@Composable
internal fun PreviewPosterImage(
    pool: List<Movie.Video>,
    slot: Int,
    modifier: Modifier = Modifier,
) {
    val candidates = remember(pool, slot) {
        if (pool.isEmpty()) {
            emptyList()
        } else {
            pool.rotated(slot).mapNotNull { video ->
                normalizePreviewPic(video.pic)?.let { it to video.name.orEmpty() }
            }
        }
    }
    var attempt by remember(pool, slot) { mutableStateOf(0) }
    val current = candidates.getOrNull(attempt)
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (current != null) {
            AsyncImage(
                model = current.first,
                contentDescription = current.second,
                contentScale = ContentScale.Crop,
                onError = { if (attempt < candidates.lastIndex) attempt++ },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // 池空/全失败的最后兜底：渐变底+片名，不留空白
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF3B4CC0), Color(0xFF7B2CBF)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = candidates.firstOrNull()?.second ?: "示例影片",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
    }
}

/** 海报与动效大弹层分组卡：大标题 + 说明 + 内容。 */
@Composable
private fun PosterFxGroupCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(14.dp))
        content()
    }
}

/** 大弹层选中描边（与卡片选择/全部分类同款）。 */
private fun Modifier.posterFxSelectedBorder(selected: Boolean, primary: Color): Modifier =
    if (selected) {
        this.border(2.dp, primary, RoundedCornerShape(20.dp))
    } else {
        this
    }

/**
 * 首页 … 菜单「海报与动效」大弹层（照模板底部上拉、大图预览）：
 * 海报样式沉浸/普通大图预览选择、海报排列数、海报入场特效（点进弹层内页，
 * 照模板：右上重播、深色预览区 6 张真实海报 3列2行、特效胶囊两行、
 * 时长滑杆、取消还原/确定保存）、影片艺术字标题、双层氛围背景。
 * 状态与设置页同源（HomeSettings）。entranceOnly=true 时直接打开入场特效页
 * （编辑布局「动效」入口），取消/确定即关弹层。
 */
@Composable
internal fun PosterFxSheet(
    entranceOnly: Boolean = false,
    onDismiss: () -> Unit,
) {
    val layout by HomeSettings.layoutFlow.collectAsStateWithLifecycle()
    val posterColumns by HomeSettings.homePosterColumnsFlow.collectAsStateWithLifecycle()
    val entranceId by HomeSettings.posterEntranceEffectFlow.collectAsStateWithLifecycle()
    val artTitle by HomeSettings.artTitleFlow.collectAsStateWithLifecycle()
    val dualAmbience by HomeSettings.dualAmbienceFlow.collectAsStateWithLifecycle()
    val posterPool = rememberPreviewPosterPool()
    var showEntrance by remember { mutableStateOf(entranceOnly) }
    // 入场特效临时值：点胶囊/滑杆只改临时值并重播预览，确定才保存、取消还原
    var tempEffect by remember {
        mutableStateOf(PosterEntranceEffect.fromId(HomeSettings.posterEntranceEffect))
    }
    var tempDurationMs by remember {
        mutableStateOf(HomeSettings.posterEntranceDurationMs)
    }
    var replayKey by remember { mutableStateOf(0) }
    val previewSession = remember { System.currentTimeMillis() }
    LaunchedEffect(showEntrance) {
        if (showEntrance) {
            tempEffect = PosterEntranceEffect.fromId(HomeSettings.posterEntranceEffect)
            tempDurationMs = HomeSettings.posterEntranceDurationMs
            replayKey++
        }
    }

    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 820.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        if (showEntrance) {
            // —— 海报入场特效页（照模板布局）——
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "海报入场特效",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "重播",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { replayKey++ }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                // 深色圆角预览区：6 张真实海报 3列2行居中大图，点预览重播
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f),
                            RoundedCornerShape(24.dp),
                        )
                        .clickable { replayKey++ }
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    for (rowIndex in 0 until 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            for (colIndex in 0 until 3) {
                                val index = rowIndex * 3 + colIndex
                                PreviewPosterImage(
                                    pool = posterPool,
                                    slot = index,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(2f / 3f)
                                        .posterEntrance(
                                            index = index,
                                            columns = 3,
                                            effect = tempEffect,
                                            durationMs = tempDurationMs,
                                            playKey = previewSession to replayKey,
                                        )
                                        .clip(RoundedCornerShape(14.dp)),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                // 特效胶囊两行多列，选中实色，点选立即重播该特效
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PosterEntranceEffect.entries.chunked(4).forEach { rowEffects ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowEffects.forEach { item ->
                                val selected = tempEffect == item
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceBright
                                            },
                                        )
                                        .clickable {
                                            tempEffect = item
                                            replayKey++
                                        }
                                        .padding(vertical = 13.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                            // 末行不足 4 个时补空位保持胶囊等宽
                            repeat(4 - rowEffects.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = tempEffect.desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "动画时长",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$tempDurationMs ms",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = tempDurationMs.toFloat(),
                    onValueChange = { value ->
                        tempDurationMs =
                            ((value / 50f).roundToInt() * 50).coerceIn(300, 2000)
                    },
                    onValueChangeFinished = { replayKey++ },
                    valueRange = 300f..2000f,
                    steps = 33,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    TextButton(
                        onClick = {
                            // 取消还原：临时值丢弃，不写 HomeSettings
                            if (entranceOnly) onDismiss() else showEntrance = false
                        },
                    ) {
                        Text(
                            text = "取消",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable {
                                HomeSettings.posterEntranceEffect = tempEffect.id
                                HomeSettings.posterEntranceDurationMs = tempDurationMs
                                if (entranceOnly) onDismiss() else showEntrance = false
                            }
                            .padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "确定",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        } else {
            // —— 海报与动效主页 ——
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "海报与动效",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                PosterFxGroupCard(
                    title = "海报样式",
                    subtitle = "沉浸式大海报或普通网格，点选立即生效",
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        // 沉浸：宽幅大图 + 渐隐标题叠字
                        val immersive =
                            layout == HomeSettings.HomeLayout.Horizontal
                        Column(
                            modifier = Modifier
                                .weight(1.25f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .posterFxSelectedBorder(
                                    immersive,
                                    MaterialTheme.colorScheme.primary,
                                )
                                .clickable {
                                    HomeSettings.layout =
                                        HomeSettings.HomeLayout.Horizontal
                                }
                                .padding(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 10f)
                                    .clip(RoundedCornerShape(14.dp)),
                            ) {
                                PreviewPosterImage(
                                    pool = posterPool,
                                    slot = 0,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = 0.72f),
                                                ),
                                            ),
                                        ),
                                )
                                Text(
                                    text = posterPool.firstOrNull()?.name ?: "示例影片",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp),
                                )
                            }
                            Text(
                                text = "沉浸" + if (immersive) " · 使用中" else "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                        // 普通：竖版海报网格
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .posterFxSelectedBorder(
                                    !immersive,
                                    MaterialTheme.colorScheme.primary,
                                )
                                .clickable {
                                    HomeSettings.layout =
                                        HomeSettings.HomeLayout.Vertical
                                }
                                .padding(10.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (index in 0 until 3) {
                                    PreviewPosterImage(
                                        pool = posterPool,
                                        slot = index + 1,
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(2f / 3f)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                }
                            }
                            Text(
                                text = "普通" + if (!immersive) " · 使用中" else "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
                PosterFxGroupCard(
                    title = "海报排列数",
                    subtitle = "首页每行海报列数，自动适配按屏幕宽度",
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0, 3, 4, 5).forEach { columns ->
                            val selected = posterColumns == columns
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                    )
                                    .clickable {
                                        HomeSettings.homePosterColumns = columns
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (columns == 0) "自动适配" else "${columns}列",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    // 排列预览：按所选列数摆真实海报（自动按 3 列示意）
                    val previewColumns = if (posterColumns == 0) 3 else posterColumns
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (index in 0 until previewColumns) {
                            PreviewPosterImage(
                                pool = posterPool,
                                slot = index + 2,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        }
                    }
                }
                PosterFxGroupCard(
                    title = "海报入场特效",
                    subtitle = "海报出现时的动画，点开预览选择",
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { showEntrance = true }
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = PosterEntranceEffect.fromId(entranceId).label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "›",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_art_title),
                        subtitle = stringResource(R.string.settings_art_title_subtitle),
                        checked = artTitle,
                        onCheckedChange = { HomeSettings.artTitle = it },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_dual_ambience),
                        subtitle = stringResource(R.string.settings_dual_ambience_subtitle),
                        checked = dualAmbience,
                        onCheckedChange = { HomeSettings.dualAmbience = it },
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * 「评分图标」一节（仿参考图）：图标大小滑杆（60%–160%，右侧百分比），
 * 下面四列图标格子，点按显示/隐藏（隐藏变灰），长按拖动排序。
 * 大小、隐藏、顺序都即时保存，首页海报与详情页评分标同步生效。
 */
@Composable
private fun RatingIconsSection(collapsible: Boolean = false) {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val order by HomeSettings.ratingBadgeOrderFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
    // 首页与展示里收成一行入口 + 大弹层，不摊开；
    // 分级与徽章页保持原样展开（用户只要求首页与展示）
    var showSheet by remember { mutableStateOf(false) }
    if (collapsible) {
        SettingsCard(SettingsCardPosition.SINGLE) {
            SettingsRow(
                title = "评分图标",
                subtitle = "点开调节大小、显示隐藏与排序",
                valueText = "$scalePercent%",
                onClick = { showSheet = true },
            )
        }
        if (showSheet) {
            AVBoxBottomSheet(
                onDismissRequest = { showSheet = false },
                modifier = Modifier.heightIn(max = 720.dp),
                title = "评分图标",
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                isScrollable = false,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    RatingIconsContent(scalePercent, order, hidden)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        return
    }
    RatingIconsContent(scalePercent, order, hidden)
}

@Composable
private fun RatingIconsContent(
    scalePercent: Int,
    order: List<HomeSettings.RatingBadgeKind>,
    hidden: Set<HomeSettings.RatingBadgeKind>,
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "图标大小",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$scalePercent%",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.width(64.dp),
            )
        }
        Slider(
            value = scalePercent.toFloat(),
            onValueChange = { HomeSettings.ratingBadgeScalePercent = it.roundToInt() },
            valueRange = 60f..160f,
            steps = 19, // 60–160、5% 一档
            modifier = Modifier.fillMaxWidth(),
        )
        RatingIconGrid(order = order, hidden = hidden)
        Text(
            text = "点按显示或隐藏，长按拖动排序",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun RatingIconGrid(
    order: List<HomeSettings.RatingBadgeKind>,
    hidden: Set<HomeSettings.RatingBadgeKind>,
) {
    val columns = 4
    val cellHeight = 64.dp
    val spacing = 8.dp
    var draggingKind by remember { mutableStateOf<HomeSettings.RatingBadgeKind?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val currentOrder by rememberUpdatedState(order)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cellWidth = (maxWidth - spacing * (columns - 1)) / columns
        val density = LocalDensity.current
        val cellWidthPx = with(density) { (cellWidth + spacing).toPx() }
        val cellHeightPx = with(density) { (cellHeight + spacing).toPx() }
        val currentCellWidthPx by rememberUpdatedState(cellWidthPx)
        val currentCellHeightPx by rememberUpdatedState(cellHeightPx)

        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            order.chunked(columns).forEach { rowKinds ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    rowKinds.forEach { kind ->
                        val isDragging = draggingKind == kind
                        Box(
                            modifier = Modifier
                                .width(cellWidth)
                                .height(cellHeight)
                                .zIndex(if (isDragging) 1f else 0f)
                                .offset {
                                    if (isDragging) {
                                        IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt())
                                    } else {
                                        IntOffset.Zero
                                    }
                                }
                                .graphicsLayer {
                                    if (isDragging) {
                                        scaleX = 1.06f
                                        scaleY = 1.06f
                                        shadowElevation = 12f
                                    }
                                }
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .pointerInput(kind) {
                                    // 点按切换显示/隐藏与长按拖动排序并行监听
                                    kotlinx.coroutines.coroutineScope {
                                        launch {
                                            detectTapGestures(
                                                onTap = { HomeSettings.toggleRatingBadge(kind) },
                                            )
                                        }
                                        launch {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggingKind = kind
                                                    dragOffset = Offset.Zero
                                                },
                                                onDragEnd = {
                                                    draggingKind = null
                                                    dragOffset = Offset.Zero
                                                },
                                                onDragCancel = {
                                                    draggingKind = null
                                                    dragOffset = Offset.Zero
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffset += dragAmount
                                                    val currentIndex =
                                                        currentOrder.indexOf(kind)
                                                    if (currentIndex >= 0) {
                                                        val colDelta = (dragOffset.x /
                                                            currentCellWidthPx).roundToInt()
                                                        val rowDelta = (dragOffset.y /
                                                            currentCellHeightPx).roundToInt()
                                                        val target = (currentIndex +
                                                            colDelta + rowDelta * columns)
                                                            .coerceIn(0, currentOrder.lastIndex)
                                                        if (target != currentIndex) {
                                                            HomeSettings.moveRatingBadge(
                                                                kind,
                                                                target,
                                                            )
                                                            // 布局已移动，扣掉格距保持手指下位置连续
                                                            dragOffset -= Offset(
                                                                (target % columns -
                                                                    currentIndex % columns) *
                                                                    currentCellWidthPx,
                                                                (target / columns -
                                                                    currentIndex / columns) *
                                                                    currentCellHeightPx,
                                                            )
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier.alpha(
                                    if (kind in hidden) 0.3f else 1f,
                                ),
                            ) {
                                RatingBadgeIcon(kind = kind)
                            }
                        }
                    }
                    // 最后一行不满时补空位，保持格子等宽
                    repeat(columns - rowKinds.size) {
                        Spacer(Modifier.width(cellWidth))
                    }
                }
            }
        }
    }
}

/**
 * 「卡片预览」一节：一行入口 + 点开第二个界面大弹层，
 * 不在设置页展开摊下来（用户 2026-12-31 定版）。
 * 卡片预览行开 CardViewStylePickerSheet（30 种样式分组预览，
 * 与首页 …「卡片选择」共用同一份状态）；卡片细节行开大弹层
 * 放圆角/标题行数/评分角标/卡片大小，调整即时保存。
 */
@Composable
private fun CardPreviewSection() {
    val customCard by HomeSettings.customCardFlow.collectAsStateWithLifecycle()
    val cornerDp by HomeSettings.cardCornerDpFlow.collectAsStateWithLifecycle()
    val titleLines by HomeSettings.cardTitleLinesFlow.collectAsStateWithLifecycle()
    val showBadge by HomeSettings.cardShowBadgeFlow.collectAsStateWithLifecycle()
    val cardSize by HomeSettings.cardSizeFlow.collectAsStateWithLifecycle()
    val cardViewStyle by HomeSettings.cardViewStyleFlow.collectAsStateWithLifecycle()
    var showStyleSheet by remember { mutableStateOf(false) }
    var showDetailSheet by remember { mutableStateOf(false) }
    val currentStyleName = CardViewStyleOptions
        .firstOrNull { it.style == cardViewStyle }
        ?.let { stringResource(it.nameRes) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SettingsCard(SettingsCardPosition.FIRST) {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_custom_card),
                subtitle = stringResource(R.string.settings_custom_card_subtitle),
                checked = customCard,
                onCheckedChange = { HomeSettings.customCard = it },
            )
        }
        SettingsCard(SettingsCardPosition.MIDDLE) {
            SettingsRow(
                title = stringResource(R.string.settings_card_preview),
                subtitle = stringResource(R.string.settings_card_preview_subtitle),
                valueText = currentStyleName,
                onClick = { showStyleSheet = true },
            )
        }
        SettingsCard(SettingsCardPosition.MIDDLE) {
            SettingsRow(
                title = "卡片细节",
                subtitle = "圆角、标题行数、评分角标、卡片大小",
                onClick = { showDetailSheet = true },
            )
        }
        SettingsCard(SettingsCardPosition.LAST) {
            SettingsRow(
                title = stringResource(R.string.settings_card_reset),
                subtitle = stringResource(R.string.settings_card_reset_subtitle),
                onClick = { HomeSettings.resetCardCustomization() },
            )
        }
    }
    if (showStyleSheet) {
        CardViewStylePickerSheet(onDismiss = { showStyleSheet = false })
    }
    if (showDetailSheet) {
        AVBoxBottomSheet(
            onDismissRequest = { showDetailSheet = false },
            modifier = Modifier.heightIn(max = 720.dp),
            title = "卡片细节",
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            isScrollable = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_card_corner),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${cornerDp}dp",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier.width(64.dp),
                        )
                    }
                    Slider(
                        value = cornerDp.toFloat(),
                        onValueChange = {
                            HomeSettings.cardCornerDp = it.roundToInt()
                        },
                        valueRange = 0f..28f,
                        steps = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CardOptionChipsRow(
                        title = stringResource(R.string.settings_card_title_lines),
                        options = listOf("1", "2"),
                        selectedIndex = titleLines - 1,
                        onSelect = { HomeSettings.cardTitleLines = it + 1 },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_card_show_badge),
                        checked = showBadge,
                        onCheckedChange = { HomeSettings.cardShowBadge = it },
                    )
                    CardOptionChipsRow(
                        title = stringResource(R.string.settings_card_size),
                        options = listOf(
                            stringResource(R.string.settings_card_size_small),
                            stringResource(R.string.settings_card_size_standard),
                            stringResource(R.string.settings_card_size_large),
                        ),
                        selectedIndex = cardSize.ordinal,
                        onSelect = {
                            HomeSettings.cardSize =
                                HomeSettings.CardSize.entries[it]
                        },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** 选择视图的单个样式分组卡：大标题 + 说明 + 横滑真实海报排，选中态描边加「使用中」。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CardStyleGroupCard(
    option: CardViewStyleOption,
    selected: Boolean,
    videos: List<Movie.Video>,
    cardSize: HomeSettings.CardSize,
    requester: BringIntoViewRequester?,
    previewScale: Float = 1f,
    onSelect: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (requester != null) {
                    Modifier.bringIntoViewRequester(requester)
                } else {
                    Modifier
                },
            )
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceBright)
            .then(
                if (selected) {
                    Modifier.border(
                        2.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(28.dp),
                    )
                } else {
                    Modifier
                },
            )
            .clickable { onSelect() }
            .padding(vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(option.nameRes),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(option.descRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "使用中",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .border(
                            2.dp,
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            CircleShape,
                        ),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            videos.forEach { video ->
                VodCard(
                    video = video,
                    onClick = onSelect,
                    onLongClick = {},
                    modifier = Modifier.width(previewCardWidth(option.style, cardSize) * previewScale),
                    style = VodCardStyle.Stacked,
                    forceCustom = true,
                    previewViewStyle = option.style,
                )
            }
        }
    }
}

/** 预览卡宽度：宽幕类大图、横卡类中等、竖卡类跟随卡片大小设置。 */
internal fun previewCardWidth(
    style: HomeSettings.CardViewStyle,
    cardSize: HomeSettings.CardSize,
): androidx.compose.ui.unit.Dp = when (style) {
    HomeSettings.CardViewStyle.Wide,
    HomeSettings.CardViewStyle.ParallaxWide -> 300.dp
    HomeSettings.CardViewStyle.Horizontal,
    HomeSettings.CardViewStyle.DoubleStill,
    HomeSettings.CardViewStyle.BigHorizontal,
    HomeSettings.CardViewStyle.TicketStub,
    HomeSettings.CardViewStyle.CurtainCinema,
    HomeSettings.CardViewStyle.DualScreen,
    HomeSettings.CardViewStyle.SlantDuo,
    HomeSettings.CardViewStyle.SideInfo,
    HomeSettings.CardViewStyle.Summary -> 240.dp
    HomeSettings.CardViewStyle.RetroTv,
    HomeSettings.CardViewStyle.CloseUp -> 180.dp
    else -> when (cardSize) {
        HomeSettings.CardSize.Small -> 104.dp
        HomeSettings.CardSize.Standard -> 124.dp
        HomeSettings.CardSize.Large -> 148.dp
    }
}

internal fun HomeSettings.CardViewStyle.isWidePreview(): Boolean =
    this == HomeSettings.CardViewStyle.Wide ||
        this == HomeSettings.CardViewStyle.ParallaxWide

/** 海报池轮转：每组从不同位置开始排。 */
internal fun <T> List<T>.rotated(offset: Int): List<T> {
    if (size <= 1) return this
    val start = ((offset % size) + size) % size
    return drop(start) + take(start)
}

/**
 * TMDB 热门片海报兜底：首页还没加载出影片时，按片名走现有 TMDB 链路
 * （含缓存与域名容错）查海报拼成预览样本；查不到的跳过，全查不到返回空，
 * 页面回退渐变占位。只在展开选择视图时查一次，不阻塞页面。
 */
internal suspend fun loadTmdbPreviewSamples(): List<Movie.Video> {
    val titles = listOf(
        Triple("流浪地球2", 2023, "8.3"),
        Triple("哈利·波特与魔法石", 2001, "9.2"),
        Triple("肖申克的救赎", 1994, "9.7"),
        Triple("盗梦空间", 2010, "9.4"),
        Triple("星际穿越", 2014, "9.4"),
        Triple("哪吒之魔童闹海", 2025, "8.5"),
        Triple("疯狂动物城", 2016, "9.2"),
        Triple("千与千寻", 2001, "9.4"),
        Triple("你的名字。", 2016, "8.5"),
        Triple("复仇者联盟4：终局之战", 2019, "8.5"),
    )
    return try {
        coroutineScope {
            titles.map { (name, year, note) ->
                async {
                    val path = runCatching { TmdbPoster.resolvePoster(name, year) }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: return@async null
                    Movie.Video().apply {
                        this.name = name
                        this.year = year
                        this.note = note
                        pic = if (path.startsWith("http")) {
                            path
                        } else {
                            TmdbImages.imageUrl(path, false)
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    } catch (e: Exception) {
        emptyList()
    }
}


@Composable
private fun CardOptionChipsRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                        )
                        .then(
                            if (selected) {
                                Modifier
                            } else {
                                Modifier.border(
                                    1.dp,
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    RoundedCornerShape(18.dp),
                                )
                            },
                        )
                        .clickable { onSelect(index) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

/** 选择视图的样式清单：名字/说明与 CardViewStyle 一一对应，顺序照参考图胶囊。 */
internal data class CardViewStyleOption(
    val style: HomeSettings.CardViewStyle,
    val nameRes: Int,
    val descRes: Int,
)

internal val CardViewStyleOptions = listOf(
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Horizontal,
        R.string.settings_card_view_horizontal,
        R.string.settings_card_view_horizontal_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Vertical,
        R.string.settings_card_view_vertical,
        R.string.settings_card_view_vertical_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.SideInfo,
        R.string.settings_card_view_side_info,
        R.string.settings_card_view_side_info_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Summary,
        R.string.settings_card_view_summary,
        R.string.settings_card_view_summary_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Wide,
        R.string.settings_card_view_wide,
        R.string.settings_card_view_wide_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Journal,
        R.string.settings_card_view_journal,
        R.string.settings_card_view_journal_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Arch,
        R.string.settings_card_view_arch,
        R.string.settings_card_view_arch_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.DoubleStill,
        R.string.settings_card_view_double,
        R.string.settings_card_view_double_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.BigHorizontal,
        R.string.settings_card_view_big_horizontal,
        R.string.settings_card_view_big_horizontal_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.SquareGrid,
        R.string.settings_card_view_square,
        R.string.settings_card_view_square_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.GlassCapsule,
        R.string.settings_card_view_glass,
        R.string.settings_card_view_glass_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.SlantDuo,
        R.string.settings_card_view_slant,
        R.string.settings_card_view_slant_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.TicketStub,
        R.string.settings_card_view_ticket,
        R.string.settings_card_view_ticket_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Gallery3D,
        R.string.settings_card_view_gallery3d,
        R.string.settings_card_view_gallery3d_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.ArcShelf,
        R.string.settings_card_view_arc_shelf,
        R.string.settings_card_view_arc_shelf_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.ParallaxWide,
        R.string.settings_card_view_parallax,
        R.string.settings_card_view_parallax_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.MirrorLake,
        R.string.settings_card_view_mirror,
        R.string.settings_card_view_mirror_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Polaroid,
        R.string.settings_card_view_polaroid,
        R.string.settings_card_view_polaroid_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.CurtainCinema,
        R.string.settings_card_view_curtain,
        R.string.settings_card_view_curtain_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.CorridorMirror,
        R.string.settings_card_view_corridor,
        R.string.settings_card_view_corridor_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.DualScreen,
        R.string.settings_card_view_dual_screen,
        R.string.settings_card_view_dual_screen_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.FanShadow,
        R.string.settings_card_view_fan,
        R.string.settings_card_view_fan_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.VinylRecord,
        R.string.settings_card_view_vinyl,
        R.string.settings_card_view_vinyl_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.BlindsLight,
        R.string.settings_card_view_blinds,
        R.string.settings_card_view_blinds_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.ComicPanels,
        R.string.settings_card_view_comic,
        R.string.settings_card_view_comic_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.SpotlightStage,
        R.string.settings_card_view_spotlight,
        R.string.settings_card_view_spotlight_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.HardcoverAlbum,
        R.string.settings_card_view_hardcover,
        R.string.settings_card_view_hardcover_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.RetroTv,
        R.string.settings_card_view_retro_tv,
        R.string.settings_card_view_retro_tv_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.StarTrail,
        R.string.settings_card_view_star_trail,
        R.string.settings_card_view_star_trail_desc,
    ),
    CardViewStyleOption(
        HomeSettings.CardViewStyle.CloseUp,
        R.string.settings_card_view_close_up,
        R.string.settings_card_view_close_up_desc,
    ),
)

/**
 * 「分级与徽章」一节：影视分级标识样式单选（台湾/美国/不显示）、
 * 点播分级角标开关与显示时长（常驻 / 10 秒后淡出）。
 * 「不显示」为总开关：详情页、首页、点播角标都不显示分级，
 * 此时角标开关与时长置灰不可改。
 */
@Composable
private fun AgeRatingSettingsSection() {
    val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    val cornerBadge by HomeSettings.ageRatingCornerBadgeFlow.collectAsStateWithLifecycle()
    val cornerDuration by HomeSettings.ageRatingCornerDurationFlow.collectAsStateWithLifecycle()
    val cornerEnabled = cornerBadge && ageStyle != HomeSettings.AgeRatingStyle.Hidden
    SettingsCard(SettingsCardPosition.FIRST) {
        SettingsOptionMenuRow(
            title = "影视分级标识",
            subtitle = when (ageStyle) {
                HomeSettings.AgeRatingStyle.Taiwan -> "连体拼色，如 15+ 辅15级"
                HomeSettings.AgeRatingStyle.Us -> "单块小标，如 PG-13、TV-MA"
                HomeSettings.AgeRatingStyle.Hidden -> "详情页、首页、播放画面都不显示分级"
            },
            options = HomeSettings.AgeRatingStyle.entries.map { it.label },
            selectedIndex = ageStyle.ordinal,
            onSelect = { index ->
                HomeSettings.ageRatingStyle = HomeSettings.AgeRatingStyle.entries[index]
            },
        )
    }
    SettingsCard(SettingsCardPosition.MIDDLE) {
        SettingsSwitchRow(
            title = "点播分级角标",
            subtitle = "仅在点播画面右下角显示，缺少分级时显示未分级",
            checked = cornerBadge,
            enabled = ageStyle != HomeSettings.AgeRatingStyle.Hidden,
            onCheckedChange = { HomeSettings.ageRatingCornerBadge = it },
        )
    }
    SettingsCard(SettingsCardPosition.LAST) {
        SettingsOptionMenuRow(
            title = "角标显示时长",
            options = HomeSettings.AgeRatingCornerDuration.entries.map { it.label },
            selectedIndex = cornerDuration.ordinal,
            enabled = cornerEnabled,
            onSelect = { index ->
                HomeSettings.ageRatingCornerDuration =
                    HomeSettings.AgeRatingCornerDuration.entries[index]
            },
        )
    }
}

/**
 * 「影视徽章」主页（照模板构造）：启用/播放器展示/跟随控件、当前徽章包、
 * 商店/已安装/自定义源/预览/分组开关入口、多包匹配、18+及发行组、
 * 大小/电影公司图标/双排/轮播/每页最多、按需下载、自动更新、清空图片缓存。
 * 内置 Glass 装上就有；默认只用当前包，一排徽章同一种外观风格不混包。
 */
@Composable
private fun MediaBadgesSection(
    onOpenSubPage: (BadgeSubPage) -> Unit,
    onOpenGroupsPack: (String) -> Unit,
) {
    val settings by MediaBadges.settingsFlow.collectAsStateWithLifecycle()
    val packs by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    val customShop by MediaBadges.customShopFlow.collectAsStateWithLifecycle()
    val toggles by MediaBadges.togglesFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCurrentPackDialog by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var cacheSizeText by remember { mutableStateOf("计算中…") }

    LaunchedEffect(Unit) {
        MediaBadges.ensureBuiltin()
        cacheSizeText = withContext(Dispatchers.IO) {
            formatBadgeCacheSize(badgeImageCacheSize(context))
        }
    }

    val currentPack = remember(packs, settings.currentPackUrl) {
        MediaBadges.currentPack()
    }
    // 分组与单枚开关按包分行（学人家）：多包匹配开时每个参与匹配的包一行，
    // 关时只有当前包一行；点行进该包的徽章分组
    val groupPacks = remember(packs, settings.multiPack, currentPack?.url) {
        if (settings.multiPack) {
            listOfNotNull(currentPack) +
                packs.filter { it.enabled && it.url != currentPack?.url }
        } else {
            listOfNotNull(currentPack)
        }
    }
    val sampleRules = remember(packs, settings, toggles, currentPack?.url) {
        currentPack?.let {
            MediaBadges.previewMatchInPack(it.url, limit = settings.perPageMax)
        }.orEmpty()
    }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // ---- 基础设置 ----
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BadgeGroupHeading("基础设置")
            SettingsCard(SettingsCardPosition.SINGLE) {
                SettingsSwitchRow(
                    title = "启用影视徽章",
                    checked = settings.enabled,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(enabled = value) }
                    },
                )
                SettingsSwitchRow(
                    title = "播放器展示",
                    checked = settings.playerShow,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(playerShow = value) }
                    },
                )
                SettingsSwitchRow(
                    title = "跟随播放控件",
                    subtitle = "开：随控制栏自动隐藏；关：常驻显示",
                    checked = settings.followControls,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(followControls = value) }
                    },
                )
            }
        }

        // ---- 徽章包管理 ----
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BadgeGroupHeading("徽章包管理")
            SettingsCard(SettingsCardPosition.SINGLE) {
                SettingsRow(
                    title = "当前徽章包",
                    valueText = currentPack?.name ?: "无",
                    onClick = { showCurrentPackDialog = true },
                )
                SettingsRow(
                    title = "徽章商店",
                    valueText = "${MediaBadges.SHOP_PACKS.size + customShop.size} 个包",
                    onClick = { onOpenSubPage(BadgeSubPage.SHOP) },
                )
                SettingsRow(
                    title = "已安装徽章包",
                    valueText = "${packs.size} 个",
                    onClick = { onOpenSubPage(BadgeSubPage.INSTALLED) },
                )
                SettingsRow(
                    title = "自定义徽章源",
                    valueText = if (customShop.isEmpty()) null else "${customShop.size} 个",
                    onClick = { onOpenSubPage(BadgeSubPage.CUSTOM) },
                )
                SettingsRow(
                    title = "徽章预览",
                    subtitle = "按包分开预览，点包名进去只看这个包",
                    valueText = "${packs.size} 个包",
                    onClick = { onOpenSubPage(BadgeSubPage.PREVIEW) },
                )
                SettingsSwitchRow(
                    title = "多包匹配",
                    subtitle = "当前包优先，其他已安装包补充",
                    checked = settings.multiPack,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(multiPack = value) }
                    },
                )
            }
        }

        // ---- 识别与展示 ----
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BadgeGroupHeading("识别与展示")
            SettingsCard(SettingsCardPosition.SINGLE) {
                if (groupPacks.isEmpty()) {
                    SettingsRow(
                        title = "分组与单枚开关",
                        subtitle = "还没安装徽章包，去徽章商店装一个",
                        onClick = { onOpenSubPage(BadgeSubPage.SHOP) },
                    )
                }
                groupPacks.forEach { pack ->
                    SettingsRow(
                        title = "分组与单枚开关",
                        valueText = pack.name,
                        onClick = { onOpenGroupsPack(pack.url) },
                    )
                }
                SettingsSwitchRow(
                    title = "显示 18+ 及发行组徽章",
                    checked = settings.showAdultRelease,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(showAdultRelease = value) }
                    },
                )
                if (sampleRules.isNotEmpty()) {
                    MediaBadgeRow(
                        rules = sampleRules,
                        badgeHeight = settings.badgeSizeDp.dp,
                        doubleRow = settings.doubleRow,
                        perRowMax = settings.perRowMax,
                        perPageMax = settings.perPageMax,
                        studioPercent = settings.studioPercent,
                        uniformSize = settings.uniformSize,
                        cornerRadius = settings.cornerRadiusDp.dp,
                        opacityPercent = settings.opacityPercent,
                        fontPercent = settings.fontPercent,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                BadgeSliderRow(
                    title = "播放页徽章大小",
                    value = settings.badgeSizeDp,
                    valueText = "${settings.badgeSizeDp} dp",
                    valueRange = 14f..40f,
                    steps = 25,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(badgeSizeDp = value) }
                    },
                )
                BadgeSliderRow(
                    title = "电影公司图标",
                    value = settings.studioPercent,
                    valueText = "${settings.studioPercent}% · " +
                        "${(settings.badgeSizeDp * settings.studioPercent / 100f).roundToInt()} dp",
                    valueRange = 40f..120f,
                    steps = 15,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(studioPercent = value) }
                    },
                )
                SettingsSwitchRow(
                    title = "大小统一",
                    subtitle = "开：一排徽章大小整齐；关：按原图比例",
                    checked = settings.uniformSize,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(uniformSize = value) }
                    },
                )
                BadgeSliderRow(
                    title = "圆角",
                    value = settings.cornerRadiusDp,
                    valueText = "${settings.cornerRadiusDp} dp",
                    valueRange = 0f..16f,
                    steps = 15,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(cornerRadiusDp = value) }
                    },
                )
                BadgeSliderRow(
                    title = "不透明度",
                    value = settings.opacityPercent,
                    valueText = "${settings.opacityPercent}%",
                    valueRange = 30f..100f,
                    steps = 13,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(opacityPercent = value) }
                    },
                )
                BadgeSliderRow(
                    title = "字体大小",
                    value = settings.fontPercent,
                    valueText = "${settings.fontPercent}%",
                    valueRange = 70f..130f,
                    steps = 11,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(fontPercent = value) }
                    },
                )
                HomeDisplayOptionRow(
                    title = "排列顺序",
                    options = listOf("置顶优先", "类型顺序", "包内顺序"),
                    selectedIndex = settings.orderMode,
                    onSelect = { index ->
                        MediaBadges.updateSettings { it.copy(orderMode = index) }
                    },
                )
                SettingsSwitchRow(
                    title = "双排显示",
                    subtitle = "两行显示，每排最多 ${settings.perRowMax} 枚、每页最多 ${settings.perPageMax} 枚",
                    checked = settings.doubleRow,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(doubleRow = value) }
                    },
                )
                BadgeSliderRow(
                    title = "每排最多",
                    value = settings.perRowMax,
                    valueText = "${settings.perRowMax} 枚",
                    valueRange = 3f..16f,
                    steps = 12,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(perRowMax = value) }
                    },
                )
                SettingsSwitchRow(
                    title = "自动轮播",
                    subtitle = "多页时每 ${settings.carouselSec} 秒切换",
                    checked = settings.autoCarousel,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(autoCarousel = value) }
                    },
                )
                BadgeSliderRow(
                    title = "轮播间隔",
                    value = settings.carouselSec,
                    valueText = "${settings.carouselSec} 秒",
                    valueRange = 1f..10f,
                    steps = 8,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(carouselSec = value) }
                    },
                )
                BadgeSliderRow(
                    title = "每页最多",
                    value = settings.perPageMax,
                    valueText = "${settings.perPageMax} 枚",
                    valueRange = 4f..24f,
                    steps = 19,
                    onChange = { value ->
                        MediaBadges.updateSettings { it.copy(perPageMax = value) }
                    },
                )
            }
        }

        // ---- 下载与缓存 ----
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BadgeGroupHeading("下载与缓存")
            SettingsCard(SettingsCardPosition.SINGLE) {
                SettingsSwitchRow(
                    title = "按需下载",
                    subtitle = "开：徽章图用到才下；关：装包后预下载徽章图",
                    checked = settings.onDemand,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(onDemand = value) }
                    },
                )
                SettingsSwitchRow(
                    title = "自动更新",
                    subtitle = "每天检查一次已装订阅包有没有新版（内置包不刷）",
                    checked = settings.autoUpdate,
                    onCheckedChange = { value ->
                        MediaBadges.updateSettings { it.copy(autoUpdate = value) }
                    },
                )
                SettingsRow(
                    title = "清空图片缓存",
                    subtitle = "清掉已下载的徽章图等图片缓存，下次用到重新下",
                    valueText = cacheSizeText,
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { clearBadgeImageCache(context) }
                            cacheSizeText = formatBadgeCacheSize(0L)
                            statusText = "图片缓存已清空"
                        }
                    },
                )
            }
        }

        statusText?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    if (showCurrentPackDialog) {
        AlertDialog(
            onDismissRequest = { showCurrentPackDialog = false },
            title = { Text("当前徽章包") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (packs.isEmpty()) {
                        Text(
                            text = "还没安装徽章包，去徽章商店装一个。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    packs.forEach { pack ->
                        val isCurrent = pack.url == currentPack?.url
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    MediaBadges.setCurrentPack(pack.url)
                                    showCurrentPackDialog = false
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pack.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                )
                                Text(
                                    text = "${pack.rules.size} 条规则 · ${pack.groupCount} 组" +
                                        if (pack.builtin) " · 内置" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isCurrent) {
                                Text(
                                    text = "当前",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrentPackDialog = false }) { Text("关闭") }
            },
        )
    }
}

/** 徽章设置分组小标题（基础设置/徽章包管理/识别与展示/下载与缓存，照人家样式）。 */
@Composable
private fun BadgeGroupHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun BadgeSliderRow(
    title: String,
    value: Int,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Int) -> Unit,
) {
    SettingsSliderRow(
        title = title,
        value = value.toFloat(),
        valueText = valueText,
        valueRange = valueRange,
        steps = steps,
        onValueChange = { onChange(it.roundToInt()) },
        onValueChangeFinished = {},
    )
}

/** Coil 图片缓存大小（字节），读不到返回 0。 */
private fun badgeImageCacheSize(context: android.content.Context): Long = try {
    SingletonImageLoader.get(context).diskCache?.size ?: 0L
} catch (e: Exception) {
    0L
}

/** 真清 Coil 内存+磁盘图片缓存。 */
private fun clearBadgeImageCache(context: android.content.Context) {
    try {
        val loader = SingletonImageLoader.get(context)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
    } catch (e: Exception) {
        // 清缓存失败不崩，状态文案由调用处给出
    }
}

private fun formatBadgeCacheSize(bytes: Long): String = when {
    bytes <= 0L -> "0KB"
    bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)}KB"
    else -> "%.1fMB".format(bytes / (1024f * 1024f))
}

/**
 * 安装一个徽章包（商店/自定义共用）：内置 Glass 读 assets，其余拉订阅地址。
 * 按需下载关时，装好后把该包徽章图预下载进 Coil 缓存（上限 600 张）。
 */
private fun launchBadgeInstall(
    scope: kotlinx.coroutines.CoroutineScope,
    context: android.content.Context,
    url: String,
    name: String?,
    builtin: Boolean,
    setBusy: (Boolean) -> Unit,
    setStatus: (String) -> Unit,
    setCurrent: Boolean = true,
) {
    setBusy(true)
    setStatus(if (setCurrent) "正在安装徽章包…" else "正在更新徽章包…")
    scope.launch {
        val result = if (builtin) {
            MediaBadges.installBuiltinPack(url)
        } else {
            MediaBadges.addPack(url, name)
        }
        setBusy(false)
        result.fold(
            onSuccess = { pack ->
                // 商店/自定义装包即设为当前包，装完直接就是这个风格；
                // 商店「更新」不切换当前包（setCurrent=false）
                if (setCurrent) MediaBadges.setCurrentPack(pack.url)
                if (!MediaBadges.settings.onDemand) {
                    val loader = SingletonImageLoader.get(context)
                    pack.rules.filter { it.imageURL.isNotBlank() }.take(600).forEach { rule ->
                        val request = ImageRequest.Builder(context)
                            .data(rule.imageURL)
                            .build()
                        loader.enqueue(request)
                    }
                    setStatus(if (setCurrent) "已安装并设为当前「${pack.name}」，${pack.rules.size} 条规则，徽章图预下载中" else "已更新「${pack.name}」，${pack.rules.size} 条规则，徽章图预下载中")
                } else {
                    setStatus(if (setCurrent) "已安装并设为当前「${pack.name}」，${pack.rules.size} 条规则" else "已更新「${pack.name}」，${pack.rules.size} 条规则")
                }
            },
            onFailure = { setStatus(it.message ?: "安装失败") },
        )
    }
}

@Composable
private fun MediaBadgeSubPageContent(
    page: BadgeSubPage,
    onOpenSubPage: (BadgeSubPage) -> Unit,
    previewPackUrl: String?,
    onPreviewPackChange: (String?) -> Unit,
    groupsPackUrl: String?,
    onGroupsPackChange: (String?) -> Unit,
    groupDetailId: String?,
    onGroupDetailChange: (String?) -> Unit,
) {
    when (page) {
        BadgeSubPage.SHOP -> BadgeShopPage(
            onOpenSubPage = onOpenSubPage,
            onPreviewPack = { packUrl ->
                onPreviewPackChange(packUrl)
                onOpenSubPage(BadgeSubPage.PREVIEW)
            },
        )
        BadgeSubPage.INSTALLED -> BadgeInstalledPage(
            onOpenSubPage = onOpenSubPage,
            onPreviewPack = { packUrl ->
                onPreviewPackChange(packUrl)
                onOpenSubPage(BadgeSubPage.PREVIEW)
            },
        )
        BadgeSubPage.CUSTOM -> BadgeCustomPage()
        BadgeSubPage.PREVIEW -> BadgePreviewPage(
            selectedPackUrl = previewPackUrl,
            onSelectPack = onPreviewPackChange,
            onOpenSubPage = onOpenSubPage,
        )
        BadgeSubPage.GROUPS -> BadgeGroupsPage(
            selectedPackUrl = groupsPackUrl,
            onSelectPack = onGroupsPackChange,
            detailGroupId = groupDetailId,
            onDetailGroupChange = onGroupDetailChange,
            onOpenSubPage = onOpenSubPage,
        )
    }
}

/**
 * 徽章商店（照人家样式）：顶部「添加仓库或 JSON 地址」，每包一张卡
 * （包名 + 使用中/已安装/可安装 + 规则数 + 样例徽章一排），
 * 未装「安装并使用」，已装「使用 / 预览 / 更新 / 卸载」。
 * 样例只用已安装包的真实规则图，没装的包不编造样例。
 */
@Composable
private fun BadgeShopPage(
    onOpenSubPage: (BadgeSubPage) -> Unit,
    onPreviewPack: (String) -> Unit,
) {
    val packs by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    val settings by MediaBadges.settingsFlow.collectAsStateWithLifecycle()
    val customShop by MediaBadges.customShopFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busyUrl by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var packToDelete by remember { mutableStateOf<MediaBadgePack?>(null) }

    LaunchedEffect(Unit) { MediaBadges.ensureBuiltin() }
    val currentPack = remember(packs, settings.currentPackUrl) {
        MediaBadges.currentPack()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = { onOpenSubPage(BadgeSubPage.CUSTOM) }) {
            Text("添加仓库或 JSON 地址")
        }
        (MediaBadges.SHOP_PACKS + customShop).forEach { entry ->
            val installedPack = remember(packs, entry.url) {
                packs.firstOrNull { it.url == entry.url }
                    ?: if (entry.url == MediaBadges.GLASS_URL) {
                        packs.firstOrNull { it.url == MediaBadges.BUILTIN_URL }
                    } else {
                        null
                    }
            }
            val isCurrent = installedPack != null &&
                installedPack.url == currentPack?.url
            val statusLabel = when {
                isCurrent -> "使用中"
                installedPack != null -> "已安装"
                else -> "可安装"
            }
            val sampleRules = remember(installedPack?.url, installedPack?.rules) {
                val rules = installedPack?.rules.orEmpty()
                val preferred = listOf("8K", "4K", "1080", "720", "480")
                val picked = preferred.mapNotNull { key ->
                    rules.firstOrNull { it.name.contains(key, ignoreCase = true) }
                }.distinctBy { it.id }
                (picked + rules).distinctBy { it.id }.take(5)
            }
            SettingsCard(SettingsCardPosition.SINGLE) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = "${entry.name}  $statusLabel",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Text(
                        text = when {
                            installedPack != null ->
                                "${installedPack.rules.size} 条规则 · ${installedPack.groupCount} 组"
                            entry.ruleCount > 0 ->
                                "${entry.ruleCount} 条规则 · ${entry.groupCount} 组"
                            else -> "自定义徽章源 · 安装后显示规则数"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    if (sampleRules.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 10.dp),
                        ) {
                            sampleRules.forEach { rule ->
                                MediaBadgeImage(
                                    rule = rule,
                                    height = 22.dp,
                                    slotWidth = 64.dp,
                                    cornerRadius = settings.cornerRadiusDp.dp,
                                    opacityPercent = settings.opacityPercent,
                                    fontPercent = settings.fontPercent,
                                )
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        if (installedPack == null) {
                            TextButton(
                                onClick = {
                                    launchBadgeInstall(
                                        scope = scope,
                                        context = context,
                                        url = entry.url,
                                        name = entry.name,
                                        builtin = entry.builtin,
                                        setBusy = { busy ->
                                            busyUrl = if (busy) entry.url else null
                                        },
                                        setStatus = { statusText = it },
                                    )
                                },
                                enabled = busyUrl == null,
                            ) {
                                Text(if (busyUrl == entry.url) "安装中…" else "安装并使用")
                            }
                        } else {
                            if (!isCurrent) {
                                TextButton(
                                    onClick = {
                                        MediaBadges.setCurrentPack(installedPack.url)
                                        statusText = "已切换到「${installedPack.name}」"
                                    },
                                ) { Text("使用") }
                            }
                            TextButton(onClick = { onPreviewPack(installedPack.url) }) {
                                Text("预览")
                            }
                            TextButton(
                                onClick = {
                                    launchBadgeInstall(
                                        scope = scope,
                                        context = context,
                                        url = entry.url,
                                        name = entry.name,
                                        builtin = entry.builtin,
                                        setBusy = { busy ->
                                            busyUrl = if (busy) entry.url else null
                                        },
                                        setStatus = { statusText = it },
                                        setCurrent = false,
                                    )
                                },
                                enabled = busyUrl == null,
                            ) {
                                Text(if (busyUrl == entry.url) "更新中…" else "更新")
                            }
                            TextButton(onClick = { packToDelete = installedPack }) {
                                Text(
                                    text = "卸载",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
        statusText?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    packToDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { packToDelete = null },
            title = { Text("卸载徽章包") },
            text = {
                Text(
                    text = "卸载「${pack.name}」？之后可在徽章商店重新安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        MediaBadges.removePack(pack.url)
                        statusText = "已卸载「${pack.name}」"
                        packToDelete = null
                    },
                ) { Text("卸载", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { packToDelete = null }) { Text("取消") }
            },
        )
    }
}

/** 已安装徽章包：当前标记、设为当前、置顶、启用开关、删除。 */
@Composable
private fun BadgeInstalledPage(
    onOpenSubPage: (BadgeSubPage) -> Unit,
    onPreviewPack: (String) -> Unit,
) {
    val packs by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    val settings by MediaBadges.settingsFlow.collectAsStateWithLifecycle()
    var packToDelete by remember { mutableStateOf<MediaBadgePack?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { MediaBadges.ensureBuiltin() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (packs.isEmpty()) {
            SettingsCard(SettingsCardPosition.SINGLE) {
                SettingsRow(
                    title = "还没安装徽章包",
                    subtitle = "去徽章商店装一个，Glass 内置包也在商店里",
                    onClick = { onOpenSubPage(BadgeSubPage.SHOP) },
                )
            }
        }
        packs.forEach { pack ->
            val isCurrent = pack.url == settings.currentPackUrl ||
                (settings.currentPackUrl.isBlank() && pack.url == MediaBadges.currentPack()?.url)
            SettingsCard(SettingsCardPosition.SINGLE) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pack.name + when {
                                    isCurrent -> " · 当前"
                                    pack.builtin -> " · 内置"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = "${pack.rules.size} 条规则 · ${pack.groupCount} 组" +
                                    if (pack.builtin) " · 内置包" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Switch(
                            checked = pack.enabled,
                            onCheckedChange = { MediaBadges.setPackEnabled(pack.url, it) },
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        TextButton(
                            onClick = {
                                MediaBadges.setCurrentPack(pack.url)
                                statusText = "当前徽章包已换成「${pack.name}」"
                            },
                            enabled = !isCurrent,
                        ) { Text(if (isCurrent) "当前包" else "设为当前") }
                        TextButton(
                            onClick = {
                                MediaBadges.pinPack(pack.url)
                                statusText = "「${pack.name}」已置顶"
                            },
                        ) { Text("置顶") }
                        TextButton(onClick = { onPreviewPack(pack.url) }) {
                            Text("预览")
                        }
                        TextButton(onClick = { packToDelete = pack }) {
                            Text(
                                text = "删除",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
        statusText?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    packToDelete?.let { pack ->
        AlertDialog(
            onDismissRequest = { packToDelete = null },
            title = { Text("删除徽章包") },
            text = {
                Text(
                    text = if (pack.builtin) {
                        "删掉内置 Glass？删后不会自动装回，想用时去徽章商店重新安装。"
                    } else {
                        "删掉「${pack.name}」？之后可在徽章商店或自定义源重新安装。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        MediaBadges.removePack(pack.url)
                        statusText = "已删除「${pack.name}」"
                        packToDelete = null
                    },
                ) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { packToDelete = null }) { Text("取消") }
            },
        )
    }
}

/** 自定义徽章源：粘贴 URL，同步到商店 / 直接安装 / 移除自定义目录。 */
@Composable
private fun BadgeCustomPage() {
    val customShop by MediaBadges.customShopFlow.collectAsStateWithLifecycle()
    val packs by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsCard(SettingsCardPosition.SINGLE) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "徽章包地址",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "粘贴徽章包 JSON 地址（groups/filters 结构）。同步到商店后会出现在商店列表里；直接安装则马上拉取缓存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("https://…/badges.json") },
                    singleLine = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    TextButton(
                        onClick = {
                            val result = MediaBadges.addCustomShop(input)
                            statusText = result.fold(
                                onSuccess = { "已同步到商店：「${it.name}」，去徽章商店安装" },
                                onFailure = { it.message ?: "同步失败" },
                            )
                            if (result.isSuccess) input = ""
                        },
                        enabled = input.isNotBlank() && !busy,
                    ) { Text("同步到商店") }
                    TextButton(
                        onClick = {
                            launchBadgeInstall(
                                scope = scope,
                                context = context,
                                url = input.trim(),
                                name = null,
                                builtin = false,
                                setBusy = { busy = it },
                                setStatus = { statusText = it },
                            )
                        },
                        enabled = input.isNotBlank() && !busy,
                    ) { Text("直接安装") }
                }
            }
        }

        if (customShop.isNotEmpty()) {
            Text(
                text = "已同步到商店的自定义源",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            customShop.forEach { entry ->
                val installed = packs.any { it.url == entry.url }
                SettingsCard(SettingsCardPosition.SINGLE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = entry.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        TextButton(
                            onClick = {
                                launchBadgeInstall(
                                    scope = scope,
                                    context = context,
                                    url = entry.url,
                                    name = entry.name,
                                    builtin = false,
                                    setBusy = { busy = it },
                                    setStatus = { statusText = it },
                                )
                            },
                            enabled = !installed && !busy,
                        ) { Text(if (installed) "已安装" else "安装") }
                        TextButton(
                            onClick = {
                                MediaBadges.removeCustomShop(entry.url)
                                statusText = "已移除自定义源「${entry.name}」"
                            },
                        ) {
                            Text(
                                text = "移除",
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            SettingsCard(SettingsCardPosition.SINGLE) {
                SettingsRow(
                    title = "移除自定义目录",
                    subtitle = "清掉全部自定义商店条目，已安装的包不受影响",
                    onClick = {
                        MediaBadges.clearCustomShop()
                        statusText = "自定义目录已移除"
                    },
                )
            }
        }

        statusText?.let { status ->
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/**
 * 徽章预览（分包预览，学人家样式）：先按包分行列出已安装的包
 * （包名 + 规则数/组数/使用状态 + › 箭头），点包名进去只看这个包：
 * 该包效果预览 + 在这个包里搜索 + 按分组展示 + 加载更多。
 * 当前使用中、多包匹配选中的包在行上标明状态，不再所有包混在一起
 * 整个预览。返回键/顶栏返回先回包列表（状态在 RatingBadgesSettingsScreen）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BadgePreviewPage(
    selectedPackUrl: String?,
    onSelectPack: (String?) -> Unit,
    onOpenSubPage: (BadgeSubPage) -> Unit,
) {
    val settings by MediaBadges.settingsFlow.collectAsStateWithLifecycle()
    val packs by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var visibleCount by remember { mutableIntStateOf(60) }

    LaunchedEffect(Unit) { MediaBadges.ensureBuiltin() }
    // 换包/回包列表时搜索与分页重置，不串到下一个包
    LaunchedEffect(selectedPackUrl) {
        query = ""
        visibleCount = 60
    }
    LaunchedEffect(query) { visibleCount = 60 }

    val selectedPack = packs.firstOrNull { it.url == selectedPackUrl }
    val currentPack = remember(packs, settings.currentPackUrl) {
        MediaBadges.currentPack()
    }

    fun packStatus(pack: MediaBadgePack): String = when {
        pack.url == currentPack?.url -> "当前使用中"
        settings.multiPack && pack.enabled -> "多包匹配中"
        pack.enabled -> "已启用"
        else -> "已安装 · 未启用"
    }

    if (selectedPack == null) {
        // 包列表：按包分行，包名 + 箭头，点进去预览这个包
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "按包分开预览，点包名进去只看这个包的徽章。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (packs.isEmpty()) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsRow(
                        title = "还没安装徽章包",
                        subtitle = "去徽章商店装一个再来预览",
                        onClick = { onOpenSubPage(BadgeSubPage.SHOP) },
                    )
                }
            }
            packs.forEach { pack ->
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsRow(
                        title = pack.name,
                        subtitle = "${pack.rules.size} 枚 · ${pack.groupCount} 组 · " +
                            packStatus(pack) +
                            if (pack.builtin) " · 内置" else "",
                        valueText = "预览",
                        onClick = { onSelectPack(pack.url) },
                    )
                }
            }
        }
        return
    }

    // 单个包预览（照人家样式）：搜索名称或分组 + 包名·数量 + 徽章流式排布 + 加载更多
    val hits = remember(query, packs, selectedPack.url) {
        MediaBadges.searchRules(query, packUrl = selectedPack.url)
    }
    val visibleHits = hits.take(visibleCount)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("搜索名称或分组") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = "${selectedPack.name} · ${hits.size}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (hits.isEmpty()) {
            Text(
                text = "这个包里没有搜到这个徽章，换个关键词试试",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        } else {
            SettingsCard(SettingsCardPosition.SINGLE) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        visibleHits.forEach { hit ->
                            MediaBadgeImage(
                                rule = hit.rule,
                                height = 26.dp,
                                slotWidth = if (settings.uniformSize) {
                                    26.dp * 3.2f
                                } else {
                                    26.dp * 4.6f
                                },
                                cornerRadius = settings.cornerRadiusDp.dp,
                                opacityPercent = settings.opacityPercent,
                                fontPercent = settings.fontPercent,
                            )
                        }
                    }
                    if (visibleHits.size < hits.size) {
                        Surface(
                            onClick = { visibleCount += 60 },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = "加载更多",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(
                                    horizontal = 18.dp,
                                    vertical = 8.dp,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}


/**
 * 分组与单枚开关（学人家样式）：主页按包分行点进来是该包的「徽章分组」
 * 列表（组名 · N枚 › + 置顶 + 开关），点组进「分组详情」
 * （显示本组开关 + 每枚徽章图+名字+开关）。没指定包时先按包分行选包。
 * 返回键先回分组列表、再回包列表/徽章主页（状态在 RatingBadgesSettingsScreen）。
 */
@Composable
private fun BadgeGroupsPage(
    selectedPackUrl: String?,
    onSelectPack: (String?) -> Unit,
    detailGroupId: String?,
    onDetailGroupChange: (String?) -> Unit,
    onOpenSubPage: (BadgeSubPage) -> Unit,
) {
    val packs by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    val settings by MediaBadges.settingsFlow.collectAsStateWithLifecycle()
    val toggles by MediaBadges.togglesFlow.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { MediaBadges.ensureBuiltin() }

    val pack = packs.firstOrNull { it.url == selectedPackUrl }
    val currentPack = remember(packs, settings.currentPackUrl) {
        MediaBadges.currentPack()
    }

    if (pack == null) {
        // 没指定包：按包分行，包名 + 箭头点进去
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "按包分开设置，点包名进去开关它的分组和单枚徽章。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            if (packs.isEmpty()) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsRow(
                        title = "还没安装徽章包",
                        subtitle = "去徽章商店装一个再来设置分组开关",
                        onClick = { onOpenSubPage(BadgeSubPage.SHOP) },
                    )
                }
            }
            packs.forEach { candidate ->
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsRow(
                        title = "分组与单枚开关",
                        subtitle = "${candidate.rules.size} 枚 · ${candidate.groupCount} 组",
                        valueText = candidate.name,
                        onClick = { onSelectPack(candidate.url) },
                    )
                }
            }
        }
        return
    }

    val detailGroup = pack.groups.firstOrNull { it.id == detailGroupId }
    if (detailGroup != null) {
        // 分组详情：显示本组 + 单枚开关
        val groupRules = remember(pack.url, detailGroup.id) {
            pack.rules.filter { it.groupId == detailGroup.id }
        }
        val groupEnabled = remember(toggles, pack.url, detailGroup.id) {
            MediaBadges.isGroupEnabled(pack.url, detailGroup.id)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BadgeGroupHeading(MediaBadges.groupDisplayName(detailGroup.name))
            SettingsCard(SettingsCardPosition.SINGLE) {
                SettingsSwitchRow(
                    title = "显示本组",
                    checked = groupEnabled,
                    onCheckedChange = {
                        MediaBadges.setGroupEnabled(pack.url, detailGroup.id, it)
                    },
                )
                if (groupRules.isEmpty()) {
                    Text(
                        text = "这个分组里没有徽章",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                groupRules.forEach { rule ->
                    val ruleEnabled = MediaBadges.isRuleEnabled(rule)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        MediaBadgeImage(
                            rule = rule,
                            height = 24.dp,
                            cornerRadius = settings.cornerRadiusDp.dp,
                            opacityPercent = settings.opacityPercent,
                            fontPercent = settings.fontPercent,
                        )
                        Text(
                            text = rule.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                        )
                        Switch(
                            checked = ruleEnabled,
                            onCheckedChange = {
                                MediaBadges.setRuleEnabled(rule, it)
                            },
                        )
                    }
                }
            }
        }
        return
    }

    // 徽章分组列表：组名 · N枚 › + 置顶 + 开关
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BadgeGroupHeading(
            pack.name + if (pack.url == currentPack?.url) " · 当前使用中" else "",
        )
        SettingsCard(SettingsCardPosition.SINGLE) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                pack.groups.forEach { group ->
                    val groupCount = remember(pack.url, group.id) {
                        pack.rules.count { it.groupId == group.id }
                    }
                    val groupEnabled = remember(toggles, pack.url, group.id) {
                        MediaBadges.isGroupEnabled(pack.url, group.id)
                    }
                    val groupPinned = remember(toggles, pack.url, group.id) {
                        MediaBadges.isGroupPinned(pack.url, group.id)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Text(
                            text = "${MediaBadges.groupDisplayName(group.name)} · $groupCount 枚 ›",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onDetailGroupChange(group.id) }
                                .padding(vertical = 8.dp),
                        )
                        TextButton(
                            onClick = {
                                MediaBadges.setGroupPinned(pack.url, group.id, !groupPinned)
                            },
                        ) {
                            Text(
                                text = if (groupPinned) "已置顶" else "置顶",
                                color = if (groupPinned) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Switch(
                            checked = groupEnabled,
                            onCheckedChange = {
                                MediaBadges.setGroupEnabled(pack.url, group.id, it)
                            },
                        )
                    }
                }
            }
        }
        Text(
            text = "关掉的分组/单枚徽章不再显示；置顶分组的徽章排在最前面。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}


/**
 * 「首页栏目」一节（照模板栏目行）：栏目名 + 第N栏 + 显示开关 + › 进选择视图，
 * 与首页编辑布局同源（同一份按片源保存的 homeLayoutSections）。
 * 当前片源 key 取 ApiConfig.homeSourceBean()（与首页 currentSource 同源）；
 * 设置页拿不到源站分区清单，defaults 只列固定栏目，读存档时
 * keepUnknownStored 保留源站分区行，保存不冲掉它们的顺序/风格。
 * 无存档时先显示固定栏目，源站分区回首页后按默认位置补入。
 */
@Composable
private fun HomeSectionsSettingsSection() {
    val layoutVersion by HomeSettings.homeLayoutVersionFlow
        .collectAsStateWithLifecycle()
    val sourceKey = remember(layoutVersion) {
        runCatching { ApiConfig.get().homeSourceBean().key.orEmpty() }
            .getOrDefault("")
    }
    val defaults = remember {
        buildList {
            // 与首页默认顺序一致：添加的四分区拆开间隔放、不连着排，
            // 中间穿插 TMDB 栏目（设置页拿不到源站分区，源站分区回首页按默认位置补入）；
            // 播出平台/热门榜单/平台热榜默认关闭、厂牌默认开启，在这里可开关
            add("cats" to "全部分类")
            add("rec" to "推荐")
            add(HomeSettings.SECTION_TMDB_TV_HOT to "热播剧集")
            add(HomeSettings.HomeExtraSection.Platform.key to "播出平台")
            add(HomeSettings.SECTION_TMDB_ANIME to "热门动漫")
            add(HomeSettings.HomeExtraSection.Hot.key to "热门榜单")
            add(HomeSettings.SECTION_TMDB_VARIETY to "热播综艺")
            add(HomeSettings.HomeExtraSection.Studio.key to "影视与动画厂牌")
            add(HomeSettings.SECTION_TMDB_MOVIE_HOT to "热门电影")
            add(HomeSettings.HomeExtraSection.PlatformHot.key to "平台热榜")
            add(HomeSettings.SECTION_TMDB_MOVIE_FILTER to "电影筛选")
            add(HomeSettings.SECTION_TMDB_TV_FILTER to "电视筛选")
            add(HomeSettings.SECTION_TMDB_ANIME_FILTER to "动漫筛选")
            add(HomeSettings.SECTION_TMDB_MOVIE_CHART to "电影榜单")
            add(HomeSettings.SECTION_TMDB_TV_CHART to "电视剧榜单")
        }
    }
    val sections = remember(sourceKey, defaults, layoutVersion) {
        HomeSettings.homeLayoutSections(
            sourceKey,
            defaults,
            keepUnknownStored = true,
        )
    }
    var pickerSectionId by remember { mutableStateOf<String?>(null) }
    // 首页与展示里收成一行入口 + 大弹层，不摊开长列
    var showSheet by remember { mutableStateOf(false) }
    SettingsCard(SettingsCardPosition.LAST) {
        SettingsRow(
            title = "首页栏目",
            subtitle = "点开开关栏目、给单个栏目换视图风格",
            valueText = "${sections.count { !it.hidden }} 个显示",
            onClick = { showSheet = true },
        )
    }
    if (showSheet && pickerSectionId == null) {
        AVBoxBottomSheet(
            onDismissRequest = { showSheet = false },
            modifier = Modifier.heightIn(max = 820.dp),
            title = "首页栏目",
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            isScrollable = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        sections.forEachIndexed { index, section ->
            SettingsCard(
                when {
                    sections.size == 1 -> SettingsCardPosition.SINGLE
                    index == 0 -> SettingsCardPosition.FIRST
                    index == sections.lastIndex -> SettingsCardPosition.LAST
                    else -> SettingsCardPosition.MIDDLE
                },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (section.hidden) 0.5f else 1f),
                    ) {
                        Text(
                            text = section.name.ifBlank { "未命名" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "第${index + 1}栏 · " +
                                if (HomeSettings.sectionStyleApplicable(section.id)) {
                                    cardViewStyleLabel(section.viewStyle)
                                } else {
                                    "专用大卡"
                                },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Switch(
                        checked = !section.hidden,
                        onCheckedChange = { visible ->
                            HomeSettings.saveHomeLayoutSections(
                                sourceKey,
                                sections.map {
                                    if (it.id == section.id) {
                                        it.copy(hidden = !visible)
                                    } else {
                                        it
                                    }
                                },
                            )
                        },
                    )
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { pickerSectionId = section.id }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
        Text(
            text = "点 › 给单个栏目换视图风格；排序和改名在首页右上角 …「编辑布局」。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
            }
        }
    }

    val pickerId = pickerSectionId
    if (pickerId != null) {
        SectionStylePickerSheet(
            sections = sections,
            initialSectionId = pickerId,
            onApply = { updated ->
                HomeSettings.saveHomeLayoutSections(sourceKey, updated)
            },
            onDismiss = { pickerSectionId = null },
        )
    }
}

/**
 * 「分类平台与榜单大小」一节：全部分类/播出平台/热门榜单/平台热榜/厂牌榜单
 * 各小中大，预览卡随大小缩放。真生效：全部分类 chips/卡尺寸、
 * 首页平台/榜单/厂牌大卡宽度按大小缩放（StudioHomeSections）。
 */
@Composable
private fun SectionSizesSettingsSection() {
    val sizes by HomeSettings.sectionCardSizesFlow.collectAsStateWithLifecycle()
    val sampleVideo = remember {
        Movie.Video().apply {
            name = "示例影片"
            note = "8.9"
            year = 2026
            area = "大陆"
        }
    }
    val posterPool = rememberPreviewPosterPool().ifEmpty { listOf(sampleVideo) }
    // 首页与展示里收成一行入口 + 大弹层，不摊开预览长列
    var showSheet by remember { mutableStateOf(false) }
    SettingsCard(SettingsCardPosition.SINGLE) {
        SettingsRow(
            title = "栏目大小",
            subtitle = "点开调分类、平台与榜单卡片大小",
            onClick = { showSheet = true },
        )
    }
    if (showSheet) {
        AVBoxBottomSheet(
            onDismissRequest = { showSheet = false },
            modifier = Modifier.heightIn(max = 820.dp),
            title = "分类平台与榜单大小",
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            isScrollable = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        HomeSettings.SectionSizeTarget.entries.forEachIndexed { index, target ->
            val size = sizes[target] ?: HomeSettings.CardSize.Standard
            SettingsCard(
                when {
                    index == 0 -> SettingsCardPosition.FIRST
                    index == HomeSettings.SectionSizeTarget.entries.lastIndex ->
                        SettingsCardPosition.LAST
                    else -> SettingsCardPosition.MIDDLE
                },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = target.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                HomeSettings.CardSize.Small to "小",
                                HomeSettings.CardSize.Standard to "中",
                                HomeSettings.CardSize.Large to "大",
                            ).forEach { (option, label) ->
                                val selected = size == option
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme
                                                    .surfaceContainer
                                            },
                                        )
                                        .clickable {
                                            HomeSettings.setSectionCardSize(
                                                target,
                                                option,
                                            )
                                        }
                                        .padding(horizontal = 18.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // 效果预览：预览卡宽随小中大缩放
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        posterPool.rotated(index * 2).take(4).forEach { video ->
                            VodCard(
                                video = video,
                                onClick = {},
                                onLongClick = {},
                                modifier = Modifier.width(110.dp * size.scale),
                                style = VodCardStyle.Stacked,
                                forceCustom = true,
                                previewViewStyle =
                                    HomeSettings.CardViewStyle.Vertical,
                            )
                        }
                    }
                }
            }
        }
    }
            }
        }
    }
}
