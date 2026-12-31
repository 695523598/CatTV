package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.util.CardPreviewSamples
import com.github.avbox.osc.util.HomeSettings
import kotlinx.coroutines.launch

/**
 * 栏目独立换风格两步弹层（照模板）：
 * 第一步「选择视图」：顶部胶囊（宽幕选映/电影手记/拱窗海报/双排剧照快捷定位）+
 * 分组样式卡（横向 16:9 / 竖向 2:3 / 宽幕 / 手记 / 拱窗 / 双排，其余 24 种
 * 归入横向/竖向组），每种带真实海报预览（复用设置页 CardStyleGroupCard 与
 * CardPreviewSamples 样本池），选中描边；另有「跟随全局样式」清掉栏目独立风格。
 * 第二步「选择数据源」：顶部该视图真实海报预览、显示标题/年份开关、小中大、
 * 批量添加开关（勾选多个栏目都用刚选视图）、栏目列表单选/多选，
 * 底部「应用到主页」保存到所选栏目并刷新首页。
 * 全部分类/播出平台/热门榜单/厂牌/平台热榜是专用大卡，视图不适用，
 * 数据源列表里置灰标注（大小在「分类平台与榜单大小」里调），不造假效果。
 */

/** 样式显示名（复用设置页选择视图文案）；null = 跟随全局。 */
@Composable
internal fun cardViewStyleLabel(style: HomeSettings.CardViewStyle?): String {
    if (style == null) return "跟随全局"
    val option = CardViewStyleOptions.firstOrNull { it.style == style }
    return if (option != null) stringResource(option.nameRes) else style.name
}

/**
 * 卡片展示副本：隐藏标题/年份时给 VodCard 一份改过的副本
 * （VodCard 在 staging 外无 showTitle 参数，只能在分区层包装）。
 * 点击/长按仍用原片（调用方闭包捕获原 video），不影响进详情/聚合搜索。
 * 标题置空后若站点封面缺失、海报靠片名刮削，该卡可能无图（有封面不受影响）。
 */
internal fun Movie.Video.displayCopy(
    showTitle: Boolean,
    showYear: Boolean,
): Movie.Video {
    if (showTitle && showYear) return this
    val source = this
    return Movie.Video().apply {
        name = if (showTitle) source.name else ""
        en = source.en
        year = if (showYear) source.year else 0
        pic = source.pic
        note = source.note
        area = source.area
        sourceKey = source.sourceKey
    }
}

private data class SectionStyleGroup(
    val title: String,
    val styles: List<HomeSettings.CardViewStyle>,
)

// 30 种分组：六类主推各成组（横向/竖向/宽幕/手记/拱窗/双排），
// 其余 24 种按横竖归入横向/竖向组，不丢样式
private val SectionStyleGroups = listOf(
    SectionStyleGroup(
        "横向卡片 16:9",
        listOf(
            HomeSettings.CardViewStyle.Horizontal,
            HomeSettings.CardViewStyle.SideInfo,
            HomeSettings.CardViewStyle.Summary,
            HomeSettings.CardViewStyle.BigHorizontal,
            HomeSettings.CardViewStyle.SlantDuo,
            HomeSettings.CardViewStyle.TicketStub,
            HomeSettings.CardViewStyle.CurtainCinema,
            HomeSettings.CardViewStyle.DualScreen,
        ),
    ),
    SectionStyleGroup(
        "竖向卡片 2:3",
        listOf(
            HomeSettings.CardViewStyle.Vertical,
            HomeSettings.CardViewStyle.SquareGrid,
            HomeSettings.CardViewStyle.GlassCapsule,
            HomeSettings.CardViewStyle.Gallery3D,
            HomeSettings.CardViewStyle.ArcShelf,
            HomeSettings.CardViewStyle.MirrorLake,
            HomeSettings.CardViewStyle.Polaroid,
            HomeSettings.CardViewStyle.CorridorMirror,
            HomeSettings.CardViewStyle.FanShadow,
            HomeSettings.CardViewStyle.VinylRecord,
            HomeSettings.CardViewStyle.BlindsLight,
            HomeSettings.CardViewStyle.ComicPanels,
            HomeSettings.CardViewStyle.SpotlightStage,
            HomeSettings.CardViewStyle.HardcoverAlbum,
            HomeSettings.CardViewStyle.RetroTv,
            HomeSettings.CardViewStyle.StarTrail,
            HomeSettings.CardViewStyle.CloseUp,
        ),
    ),
    SectionStyleGroup(
        "宽幕选映",
        listOf(
            HomeSettings.CardViewStyle.Wide,
            HomeSettings.CardViewStyle.ParallaxWide,
        ),
    ),
    SectionStyleGroup(
        "电影手记",
        listOf(HomeSettings.CardViewStyle.Journal),
    ),
    SectionStyleGroup(
        "拱窗海报",
        listOf(HomeSettings.CardViewStyle.Arch),
    ),
    SectionStyleGroup(
        "双排剧照",
        listOf(HomeSettings.CardViewStyle.DoubleStill),
    ),
)

@Composable
internal fun SectionStylePickerSheet(
    sections: List<HomeSettings.HomeLayoutSection>,
    initialSectionId: String,
    onApply: (List<HomeSettings.HomeLayoutSection>) -> Unit,
    onDismiss: () -> Unit,
) {
    val initial = sections.firstOrNull { it.id == initialSectionId }
    val initialApplicable = initial != null &&
        HomeSettings.sectionStyleApplicable(initial.id)
    // step 0 = 选择视图，1 = 选择数据源
    var step by remember { mutableStateOf(0) }
    var pickedStyle by remember {
        mutableStateOf(if (initialApplicable) initial?.viewStyle else null)
    }
    var showTitle by remember {
        mutableStateOf(if (initialApplicable) initial?.showTitle ?: true else true)
    }
    var showYear by remember {
        mutableStateOf(if (initialApplicable) initial?.showYear ?: true else true)
    }
    var cardSize by remember {
        mutableStateOf(
            if (initialApplicable) {
                initial?.cardSize ?: HomeSettings.CardSize.Standard
            } else {
                HomeSettings.CardSize.Standard
            },
        )
    }
    var batch by remember { mutableStateOf(false) }
    var selectedIds by remember {
        mutableStateOf(
            if (initialApplicable) setOf(initialSectionId) else emptySet(),
        )
    }
    val globalStyle by HomeSettings.cardViewStyleFlow.collectAsStateWithLifecycle()
    val globalCardSize by HomeSettings.cardSizeFlow.collectAsStateWithLifecycle()

    // 真实海报池：首页已加载影片优先，空时 TMDB 热门片兜底，再不行样片占位
    val homeSamples by CardPreviewSamples.flow.collectAsStateWithLifecycle()
    var tmdbSamples by remember { mutableStateOf<List<Movie.Video>>(emptyList()) }
    LaunchedEffect(homeSamples.isEmpty()) {
        if (homeSamples.isEmpty() && tmdbSamples.isEmpty()) {
            tmdbSamples = loadTmdbPreviewSamples()
        }
    }
    val sampleVideo = remember {
        Movie.Video().apply {
            name = "示例影片"
            note = "8.9"
            year = 2026
            area = "大陆"
        }
    }
    val posterPool = homeSamples.ifEmpty { tmdbSamples }.ifEmpty { listOf(sampleVideo) }

    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 760.dp),
        title = if (step == 0) "选择视图" else "选择数据源",
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        val dismissAnimated = LocalSheetDismiss.current
        if (step == 0) {
            SectionStyleViewStep(
                pickedStyle = pickedStyle,
                globalStyle = globalStyle,
                posterPool = posterPool,
                cardSize = globalCardSize,
                onPick = { style ->
                    pickedStyle = style
                    step = 1
                },
            )
        } else {
            SectionStyleDataStep(
                sections = sections,
                pickedStyle = pickedStyle,
                effectiveStyle = pickedStyle ?: globalStyle,
                posterPool = posterPool,
                showTitle = showTitle,
                onShowTitle = { showTitle = it },
                showYear = showYear,
                onShowYear = { showYear = it },
                cardSize = cardSize,
                onCardSize = { cardSize = it },
                batch = batch,
                onBatch = { value ->
                    batch = value
                    if (!value && selectedIds.size > 1) {
                        // 关批量回单选：保留最初进入的栏目（不在已选里则留第一个）
                        selectedIds = if (initialSectionId in selectedIds) {
                            setOf(initialSectionId)
                        } else {
                            setOf(selectedIds.first())
                        }
                    }
                },
                selectedIds = selectedIds,
                onToggleSection = { id ->
                    selectedIds = if (batch) {
                        if (id in selectedIds) selectedIds - id else selectedIds + id
                    } else {
                        setOf(id)
                    }
                },
                onBack = { step = 0 },
                onApply = {
                    onApply(
                        sections.map { section ->
                            if (section.id in selectedIds) {
                                section.copy(
                                    viewStyle = pickedStyle,
                                    showTitle = showTitle,
                                    showYear = showYear,
                                    cardSize = cardSize,
                                )
                            } else {
                                section
                            }
                        },
                    )
                    dismissAnimated()
                },
            )
        }
    }
}

@Composable
private fun SectionStyleViewStep(
    pickedStyle: HomeSettings.CardViewStyle?,
    globalStyle: HomeSettings.CardViewStyle,
    posterPool: List<Movie.Video>,
    cardSize: HomeSettings.CardSize,
    onPick: (HomeSettings.CardViewStyle?) -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 扁平条目：0 = 跟随全局卡，其后每组 = 组标题 + 各样式卡；胶囊定位到组标题
    val groupStartIndex = remember {
        val starts = mutableListOf<Int>()
        var index = 1
        SectionStyleGroups.forEach { group ->
            starts += index
            index += 1 + group.styles.size
        }
        starts
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        // 顶部胶囊（照模板）：宽幕选映/电影手记/拱窗海报/双排剧照快捷定位
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "宽幕选映" to 2,
                "电影手记" to 3,
                "拱窗海报" to 4,
                "双排剧照" to 5,
            ).forEach { (label, groupIndex) ->
                val groupStyles = SectionStyleGroups[groupIndex].styles
                val selected = pickedStyle != null && pickedStyle in groupStyles
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceBright
                            },
                        )
                        .clickable {
                            scope.launch {
                                listState.animateScrollToItem(
                                    groupStartIndex[groupIndex],
                                )
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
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
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "follow_global") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .then(
                            if (pickedStyle == null) {
                                Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(28.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onPick(null) }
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
                                text = "跟随全局样式",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "当前全局：" + cardViewStyleLabel(globalStyle) +
                                    "，栏目不单独设风格",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        if (pickedStyle == null) {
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
                        posterPool.take(6).forEach { video ->
                            VodCard(
                                video = video,
                                onClick = { onPick(null) },
                                onLongClick = {},
                                modifier = Modifier.width(
                                    previewCardWidth(globalStyle, cardSize),
                                ),
                                style = VodCardStyle.Stacked,
                                forceCustom = true,
                                previewViewStyle = globalStyle,
                            )
                        }
                    }
                }
            }
            SectionStyleGroups.forEachIndexed { groupIndex, group ->
                item(key = "group_" + group.title) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                itemsIndexed(
                    group.styles,
                    key = { _, style -> "style_" + style.name },
                ) { styleIndex, style ->
                    val option = CardViewStyleOptions
                        .first { it.style == style }
                    val videos = posterPool
                        .rotated((groupIndex * 7 + styleIndex) * 3)
                        .take(if (style.isWidePreview()) 8 else 6)
                    if (style == HomeSettings.CardViewStyle.Wide) {
                        WideStyleGroupCard(
                            option = option,
                            selected = pickedStyle == style,
                            videos = videos,
                            onSelect = { onPick(style) },
                        )
                    } else {
                        CardStyleGroupCard(
                            option = option,
                            selected = pickedStyle == style,
                            videos = videos,
                            cardSize = cardSize,
                            requester = null,
                            onSelect = { onPick(style) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 宽幕选映分组卡（照模板）：大图横滑切换 + 1/8 指示 + 缩略图排点选，
 * 点大图选中该视图进选择数据源。
 */
@Composable
private fun WideStyleGroupCard(
    option: CardViewStyleOption,
    selected: Boolean,
    videos: List<Movie.Video>,
    onSelect: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { videos.size })
    val scope = rememberCoroutineScope()
    Column(
        modifier = Modifier
            .fillMaxWidth()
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
            }
        }
        Spacer(Modifier.height(14.dp))
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            VodCard(
                video = videos[page],
                onClick = onSelect,
                onLongClick = {},
                modifier = Modifier.fillMaxWidth(),
                style = VodCardStyle.Stacked,
                forceCustom = true,
                previewViewStyle = HomeSettings.CardViewStyle.Wide,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${pagerState.currentPage + 1}/${videos.size}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                videos.forEachIndexed { index, video ->
                    VodCard(
                        video = video,
                        onClick = {
                            scope.launch { pagerState.animateScrollToPage(index) }
                        },
                        onLongClick = {},
                        modifier = Modifier
                            .width(44.dp)
                            .alpha(if (index == pagerState.currentPage) 1f else 0.55f),
                        style = VodCardStyle.Stacked,
                        forceCustom = true,
                        previewViewStyle = HomeSettings.CardViewStyle.Wide,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionStyleDataStep(
    sections: List<HomeSettings.HomeLayoutSection>,
    pickedStyle: HomeSettings.CardViewStyle?,
    effectiveStyle: HomeSettings.CardViewStyle,
    posterPool: List<Movie.Video>,
    showTitle: Boolean,
    onShowTitle: (Boolean) -> Unit,
    showYear: Boolean,
    onShowYear: (Boolean) -> Unit,
    cardSize: HomeSettings.CardSize,
    onCardSize: (HomeSettings.CardSize) -> Unit,
    batch: Boolean,
    onBatch: (Boolean) -> Unit,
    selectedIds: Set<String>,
    onToggleSection: (String) -> Unit,
    onBack: () -> Unit,
    onApply: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "preview") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .padding(vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "‹ 返回选择视图",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onBack() }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = cardViewStyleLabel(pickedStyle),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    // 该视图真实海报预览：标题/年份/大小调整即时反映
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        posterPool.take(6).forEach { video ->
                            VodCard(
                                video = video.displayCopy(showTitle, showYear),
                                onClick = {},
                                onLongClick = {},
                                modifier = Modifier.width(
                                    previewCardWidth(
                                        effectiveStyle,
                                        HomeSettings.CardSize.Standard,
                                    ) * cardSize.scale,
                                ),
                                style = VodCardStyle.Stacked,
                                forceCustom = true,
                                previewViewStyle = effectiveStyle,
                            )
                        }
                    }
                }
            }
            item(key = "options") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    SettingsSwitchRow(
                        title = "显示标题",
                        checked = showTitle,
                        onCheckedChange = onShowTitle,
                    )
                    SettingsSwitchRow(
                        title = "显示年份",
                        checked = showYear,
                        onCheckedChange = onShowYear,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "卡片大小",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                HomeSettings.CardSize.Small to "小",
                                HomeSettings.CardSize.Standard to "中",
                                HomeSettings.CardSize.Large to "大",
                            ).forEach { (size, label) ->
                                val selected = cardSize == size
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
                                        .clickable { onCardSize(size) }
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
                    SettingsSwitchRow(
                        title = "批量添加",
                        subtitle = "勾选多个栏目，都用刚选的视图",
                        checked = batch,
                        onCheckedChange = onBatch,
                    )
                }
            }
            item(key = "sections_title") {
                Text(
                    text = if (batch) "选择栏目（可多选）" else "选择栏目",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                )
            }
            itemsIndexed(sections, key = { _, section -> section.id }) { index, section ->
                val applicable = HomeSettings.sectionStyleApplicable(section.id)
                val checked = section.id in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .then(
                            if (checked) {
                                Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(20.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable(enabled = applicable) {
                            onToggleSection(section.id)
                        }
                        .alpha(if (applicable) 1f else 0.5f)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = section.name.ifBlank { "未命名" } +
                                if (section.hidden) "（已隐藏）" else "",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (applicable) {
                                "第${index + 1}栏 · 当前：" +
                                    cardViewStyleLabel(section.viewStyle)
                            } else {
                                "第${index + 1}栏 · 专用大卡，视图不适用"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    // 单选圈 / 多选勾（批量时方框打勾）
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .border(
                                2.dp,
                                if (checked) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                        .copy(alpha = 0.4f)
                                },
                                if (batch) RoundedCornerShape(7.dp) else CircleShape,
                            )
                            .background(
                                if (checked && batch) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceBright
                                },
                                if (batch) RoundedCornerShape(7.dp) else CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (checked) {
                            if (batch) {
                                Text(
                                    text = "✓",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primary,
                                            CircleShape,
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
        // 底部「应用到主页」大按钮
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    if (selectedIds.isEmpty()) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
                .clickable(enabled = selectedIds.isNotEmpty()) { onApply() }
                .padding(vertical = 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "应用到主页",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (selectedIds.isEmpty()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onPrimary
                },
            )
        }
    }
}
