package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.github.avbox.osc.bean.Movie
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
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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
                .verticalScroll(rememberScrollState())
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
                Text(
                    text = "点选样式即可应用到所有接口；自动为现在的文字胶囊按钮。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryStyleOptions.forEach { option ->
                        CategoryStyleOptionRow(
                            option = option,
                            selected = categoryStyle == option.style,
                            previewVideos = emptyList(),
                            previewCategoryName = "电影",
                            onClick = { HomeSettings.categoryStyle = option.style },
                        )
                    }
                }
            }

            SettingsGroup(title = "评分图标") {
                RatingIconsSection()
            }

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

/** 全部分类样式选项行：左侧真实海报预览，中间名称说明，右侧单选圈，点选即保存应用。 */
@Composable
private fun CategoryStyleOptionRow(
    option: CategoryStyleOption,
    selected: Boolean,
    previewVideos: List<Movie.Video>,
    previewCategoryName: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Box(modifier = Modifier.padding(end = 12.dp).widthIn(max = 180.dp)) {
                when (option.style) {
                    HomeSettings.CategoryStyle.Auto -> Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 18.dp),
                    ) {
                        listOf(previewCategoryName, "剧集").forEach { label ->
                            Box(
                                modifier = Modifier
                                    .background(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                        RoundedCornerShape(18.dp),
                                    )
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    HomeSettings.CategoryStyle.GlassCapsule -> Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                    ) {
                        HomeCategoryGlassCapsule(
                            name = previewCategoryName,
                            videos = previewVideos,
                            onClick = onClick,
                        )
                    }
                    else -> HomeCategoryCard(
                        style = option.style,
                        name = previewCategoryName,
                        videos = previewVideos,
                        onClick = onClick,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = option.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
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
                            .size(10.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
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
            )
        }
        Slider(
            value = scalePercent.toFloat(),
            onValueChange = { HomeSettings.ratingBadgeScalePercent = it.roundToInt() },
            valueRange = 60f..160f,
            steps = 9,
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
 * 「卡片预览」一节（仿参考图）：自定义首页卡片开关、卡片预览（展开实时预览+调整）、
 * 恢复默认卡片。调整即时保存；自定义开启时首页卡片同步生效，预览始终按自定义值渲染。
 */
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
            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_card_choose_view),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CardViewStyleOptions.forEach { option ->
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
                                    .clickable {
                                        HomeSettings.cardViewStyle = option.style
                                        HomeSettings.customCard = true
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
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
                    CardViewStyleOptions.forEach { option ->
                        val selected = cardViewStyle == option.style
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .then(
                                    if (selected) {
                                        Modifier.border(
                                            1.5.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(20.dp),
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    HomeSettings.cardViewStyle = option.style
                                    HomeSettings.customCard = true
                                }
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(option.nameRes),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(option.descRes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .border(
                                            2.dp,
                                            if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                    .copy(alpha = 0.4f)
                                            },
                                            CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .background(
                                                    MaterialTheme.colorScheme.primary,
                                                    CircleShape,
                                                ),
                                        )
                                    }
                                }
                            }
                            VodCard(
                                video = sampleVideo,
                                onClick = {
                                    HomeSettings.cardViewStyle = option.style
                                    HomeSettings.customCard = true
                                },
                                onLongClick = {},
                                modifier = Modifier.width(
                                    when (option.style) {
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
                                            HomeSettings.CardSize.Small -> 92.dp
                                            HomeSettings.CardSize.Standard -> 110.dp
                                            HomeSettings.CardSize.Large -> 132.dp
                                        }
                                    },
                                ),
                                style = VodCardStyle.Stacked,
                                forceCustom = true,
                                previewViewStyle = option.style,
                            )
                        }
                    }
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
            }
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
private data class CardViewStyleOption(
    val style: HomeSettings.CardViewStyle,
    val nameRes: Int,
    val descRes: Int,
)

private val CardViewStyleOptions = listOf(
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
        HomeSettings.CardViewStyle.Horizontal,
        R.string.settings_card_view_horizontal,
        R.string.settings_card_view_horizontal_desc,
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
    CardViewStyleOption(
        HomeSettings.CardViewStyle.Vertical,
        R.string.settings_card_view_vertical,
        R.string.settings_card_view_vertical_desc,
    ),
)
