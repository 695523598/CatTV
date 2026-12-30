package com.github.avbox.osc.ui.page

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
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.settings.UiSettingsState
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.CardPreviewSamples
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.osc.ui.components.MediaBadgeRow
import com.github.avbox.osc.ui.components.PosterEntranceEffect
import com.github.avbox.osc.ui.components.posterEntrance
import coil3.compose.AsyncImage
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.MediaBadges
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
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
                    SettingsOptionMenuRow(
                        title = stringResource(R.string.tmdb_poster_style),
                        leadingIconRes = R.drawable.ic_config_poster_style,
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

            SettingsGroup(title = "全部分类样式") {
                CategoryStyleSection(selectedStyle = categoryStyle)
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
                    SettingsOptionMenuRow(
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
                    SettingsOptionMenuRow(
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
                    SettingsOptionMenuRow(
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
                    SettingsOptionMenuRow(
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
 * 「全部分类样式」一节（照参考图布置）：说明文字 + 8 种样式每种一个
 * 大圆角分组卡（样式名 + 右侧单选圈 + 横滑一排真实海报预览卡，
 * 卡下示例分类名）；「自动」只有一行、无预览。点分组即应用并持久化
 * （HomeSettings.categoryStyle，沿用原逻辑），选中态主色描边 + 单选填充。
 * 海报用 CardPreviewSamples 样本池（当前源首页真实海报），为空时走
 * TMDB 热门片兜底，再不行组件内渐变占位，不阻塞页面。
 */
/**
 * 「分级与徽章」独立设置页：影视分级标识 / 点播分级角标 / 角标显示时长 /
 * 评分图标 / 媒体徽章订阅。设置主页入口直达本页，不再跳首页与展示页
 * 靠滚动定位（落点时页顶时评分节、不稳定）。状态与原节同源
 * （HomeSettings / MediaBadges），首页与展示页已移除这三节避免重复。
 */
@Composable
fun RatingBadgesSettingsScreen(onNavigateBack: () -> Unit) {
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(R.string.settings_entry_badges),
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))
            SettingsGroup(title = "分级与徽章") {
                AgeRatingSettingsSection()
            }
            SettingsGroup(title = "评分图标") {
                RatingIconsSection()
            }
            SettingsGroup(title = "媒体徽章") {
                MediaBadgesSection()
            }
        }
    }
}

@Composable
private fun CategoryStyleSection(
    selectedStyle: HomeSettings.CategoryStyle,
    previewScale: Float = 1f,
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
                onClick = { HomeSettings.categoryStyle = option.style },
            )
        }
    }
}

/** 全部分类单个样式分组卡：样式名 + 单选圈 + 横滑真实海报预览排。 */
@Composable
private fun CategoryStyleGroupCard(
    option: CategoryStyleOption,
    selected: Boolean,
    posterPool: List<Movie.Video>,
    styleIndex: Int,
    previewScale: Float = 1f,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier
            .fillMaxWidth()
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
                Text(
                    text = option.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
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
 * 取消+标题、顶部胶囊锚点滚动、28 种样式分组卡真实海报大图预览、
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
 * 首页 … 菜单「分类设置」大弹层（照截图「全部分类」）：底部大弹层上拉，
 * 返回+标题、说明、自动单选行、8 种样式分组卡（单选圈+热门电影/
 * 热播剧集/热门动漫真实海报拼大图预览横滑），点选应用到所有接口，
 * 与设置页全部分类样式同一份状态。
 */
@Composable
internal fun CategoryStylePickerSheet(onDismiss: () -> Unit) {
    val categoryStyle by HomeSettings.categoryStyleFlow.collectAsStateWithLifecycle()
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 820.dp),
        title = "全部分类",
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            CategoryStyleSection(selectedStyle = categoryStyle, previewScale = 1.35f)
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
                Spacer(Modifier.height(22.dp))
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
private fun RatingIconsSection() {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val order by HomeSettings.ratingBadgeOrderFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()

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
 * 「卡片预览」一节（照参考图「选择视图」布置）：
 * 自定义首页卡片开关、卡片预览（展开为选择视图）、恢复默认卡片。
 * 选择视图：顶部「取消 / 选择视图」，样式胶囊横滑点按滚动到对应分组；
 * 下面 28 种样式每种一个大圆角分组卡（样式名大标题 + 一行说明 +
 * 横滑一排真实海报卡），点分组卡或海报即应用该样式并自动开自定义开关。
 * 海报优先用当前源首页已加载的影片（CardPreviewSamples），
 * 拿不到时用 TMDB 热门片海报兜底，再不行渐变占位。
 * 圆角/标题行数/评分角标/卡片大小设置保留在分组下方，调整即时保存。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardPreviewSection() {
    val customCard by HomeSettings.customCardFlow.collectAsStateWithLifecycle()
    val cornerDp by HomeSettings.cardCornerDpFlow.collectAsStateWithLifecycle()
    val titleLines by HomeSettings.cardTitleLinesFlow.collectAsStateWithLifecycle()
    val showBadge by HomeSettings.cardShowBadgeFlow.collectAsStateWithLifecycle()
    val cardSize by HomeSettings.cardSizeFlow.collectAsStateWithLifecycle()
    val cardViewStyle by HomeSettings.cardViewStyleFlow.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    val sampleTitle = stringResource(R.string.settings_card_sample_title)
    val sampleVideo = remember(sampleTitle) {
        Movie.Video().apply {
            name = sampleTitle
            note = "8.9"
            year = 2026
            area = "大陆"
        }
    }
    // 真实海报池：首页已加载影片优先，TMDB 热门片作替换样本（展开后才查）
    val posterPool = rememberPreviewPosterPool(enabled = expanded)
        .ifEmpty { listOf(sampleVideo) }
    val scope = rememberCoroutineScope()
    val groupRequesters = remember {
        CardViewStyleOptions.map { BringIntoViewRequester() }
    }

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
                onClick = { expanded = !expanded },
            )
        }
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            // 顶部：取消 / 选择视图（照参考图）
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
                        .clickable { expanded = false }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
                Text(
                    text = stringResource(R.string.settings_card_choose_view),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                // 右侧留与「取消」等宽的空位，让标题真正居中
                Spacer(Modifier.width(56.dp))
            }
            Spacer(Modifier.height(10.dp))
            // 样式胶囊横滑：点按滚动到对应分组（不直接切换样式）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CardViewStyleOptions.forEachIndexed { index, option ->
                    val selected = cardViewStyle == option.style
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
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                            .copy(alpha = 0.4f),
                                        RoundedCornerShape(18.dp),
                                    )
                                },
                            )
                            .clickable {
                                scope.launch {
                                    groupRequesters[index].bringIntoView()
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(option.nameRes),
                            style = MaterialTheme.typography.bodyMedium,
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
            // 28 种样式：每种一个大圆角分组卡，横滑真实海报排
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                CardViewStyleOptions.forEachIndexed { index, option ->
                    CardStyleGroupCard(
                        option = option,
                        selected = cardViewStyle == option.style,
                        // 每组从海报池不同位置起排，避免 28 组长得一模一样
                        videos = posterPool.rotated(index * 3)
                            .take(if (option.style.isWidePreview()) 4 else 6),
                        cardSize = cardSize,
                        requester = groupRequesters[index],
                        onSelect = {
                            HomeSettings.cardViewStyle = option.style
                            HomeSettings.customCard = true
                        },
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            // 圆角 / 标题行数 / 评分角标 / 卡片大小（原有设置保留）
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
                    onValueChange = { HomeSettings.cardCornerDp = it.roundToInt() },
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
                        HomeSettings.cardSize = HomeSettings.CardSize.entries[it]
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
        }
        SettingsCard(SettingsCardPosition.LAST) {
            SettingsRow(
                title = stringResource(R.string.settings_card_reset),
                subtitle = stringResource(R.string.settings_card_reset_subtitle),
                onClick = { HomeSettings.resetCardCustomization() },
            )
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
    HomeSettings.CardViewStyle.SlantDuo -> 240.dp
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
 * 「媒体徽章」一节（影视徽章包）：总开关、已添加包列表（名称/规则数/
 * 启用开关/删除）、添加订阅地址、内置 Obsidian 黑金包一键添加、
 * 效果预览（示例文件名匹配出的徽章图横排）。
 * 详情页按片名/备注/线路名匹配同一批规则显示徽章排。
 */
@Composable
private fun MediaBadgesSection() {
    val enabled by MediaBadges.enabledFlow.collectAsStateWithLifecycle()
    val packs by MediaBadges.packsFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }

    fun addPack(url: String, presetName: String? = null) {
        if (busy) return
        busy = true
        statusText = "正在拉取徽章包…"
        scope.launch {
            val result = MediaBadges.addPack(url, presetName)
            busy = false
            statusText = result.fold(
                onSuccess = { "已添加「${it.name}」，${it.rules.size} 条规则" },
                onFailure = { it.message ?: "添加失败" },
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SettingsCard(SettingsCardPosition.FIRST) {
            SettingsSwitchRow(
                title = "媒体徽章",
                subtitle = "按资源名匹配 4K、HDR、杜比等徽章图，显示在详情页",
                checked = enabled,
                onCheckedChange = { MediaBadges.enabled = it },
            )
        }
        packs.forEach { pack ->
            SettingsCard(SettingsCardPosition.MIDDLE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pack.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "${pack.rules.size} 条规则" +
                                if (pack.groupCount > 0) " · ${pack.groupCount} 组" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        Text(
                            text = "删除",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { MediaBadges.removePack(pack.url) }
                                .padding(top = 6.dp, end = 8.dp, bottom = 2.dp),
                        )
                    }
                    Switch(
                        checked = pack.enabled,
                        onCheckedChange = { MediaBadges.setPackEnabled(pack.url, it) },
                    )
                }
            }
        }
        if (!MediaBadges.hasPack(MediaBadges.OBSIDIAN_URL)) {
            SettingsCard(SettingsCardPosition.MIDDLE) {
                SettingsRow(
                    title = "添加 Obsidian 黑金徽章包",
                    subtitle = "内置预置，黑金胶囊风，260 条规则",
                    onClick = { addPack(MediaBadges.OBSIDIAN_URL, MediaBadges.OBSIDIAN_NAME) },
                )
            }
        }
        SettingsCard(SettingsCardPosition.MIDDLE) {
            SettingsRow(
                title = "添加订阅地址",
                subtitle = "粘贴徽章包 JSON 地址（groups/filters 结构）",
                onClick = { showAddDialog = true },
            )
        }
        SettingsCard(SettingsCardPosition.LAST) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "效果预览",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = MediaBadges.PREVIEW_SAMPLE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                // packs/enabled 变化时重算预览匹配
                val previewRules = remember(packs, enabled) {
                    MediaBadges.match(MediaBadges.PREVIEW_SAMPLE)
                }
                if (previewRules.isEmpty()) {
                    Text(
                        text = if (packs.isEmpty()) {
                            "还没添加徽章包，添加后这里能看到效果"
                        } else {
                            "当前启用的包没有匹配到示例文件名的徽章"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                } else {
                    MediaBadgeRow(
                        rules = previewRules,
                        badgeHeight = 26.dp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                statusText?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("添加徽章包订阅") },
            text = {
                Column {
                    Text(
                        text = "粘贴徽章包 JSON 的订阅地址，拉取后会缓存在本地。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAddDialog = false
                        addPack(input)
                    },
                    enabled = input.isNotBlank() && !busy,
                ) { Text("添加") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("取消") }
            },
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
            add("cats" to "全部分类")
            add("rec" to "推荐")
            add(HomeSettings.HomeExtraSection.Platform.key to "播出平台")
            add(HomeSettings.HomeExtraSection.Hot.key to "热门榜单")
            add(HomeSettings.HomeExtraSection.Studio.key to "影视与动画厂牌")
            add(HomeSettings.HomeExtraSection.PlatformHot.key to "平台热榜")
            addAll(HomeSettings.tmdbSectionDefaults)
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
