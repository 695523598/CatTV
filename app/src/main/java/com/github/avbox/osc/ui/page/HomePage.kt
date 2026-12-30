@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.github.avbox.osc.ui.page

import com.github.avbox.osc.api.SearchSourcesState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.github.avbox.osc.ui.theme.NavCustomState
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.net.SiteSearch
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.PartitionListActivity
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AVBoxOptionMenuAction
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.HeroSpotlight
import com.github.avbox.osc.ui.components.HomeBackdrop
import com.github.avbox.osc.ui.components.HomeCategoryCard
import com.github.avbox.osc.ui.components.HomeCategoryGlassCapsule
import com.github.avbox.osc.ui.components.HomeHeroBackdrop
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.homeHeroBackdropSupported
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.ui.components.SearchSettingsSheet
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.components.SkeletonBox
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardMenu
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.glassTopBarSurface
import com.github.avbox.osc.ui.components.heroSpotlightHeight
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.page.jumpToSearch
import com.github.avbox.osc.ui.theme.AppThemeState
import com.github.avbox.osc.ui.theme.cardContainer
import com.github.avbox.osc.util.CardPreviewSamples
import com.github.avbox.osc.util.HomeSettings
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.roundToInt

private val HomeSourceCapsuleMaxWidth = 240.dp

private const val CapsuleLogoZoom = 1.5f

private val HomeTopBarControlSpacing = 8.dp

private val HomeCapsuleArrowInset = 5.dp

@Composable
fun HomePage(
    vm: HomeViewModel,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onOpenStudioPage: () -> Unit = {},
    onStudioClick: (Studio) -> Unit = {},
    onOpenTmdbList: (TmdbHomeListRequest) -> Unit = {},
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val context = LocalContext.current
    val currentSource by vm.currentSource.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val rec by vm.rec.collectAsStateWithLifecycle()
    val partitions by vm.partitions.collectAsStateWithLifecycle()
    val sorts by vm.sorts.collectAsStateWithLifecycle()
    val vodMenu = rememberVodCardMenuState(
        lookupCollected = vm::isVideoCollected,
        onCollectToggle = vm::toggleVideoCollect,
    )

    val listState = rememberLazyListState()

    val pullState = rememberPullToRefreshState()

    val pageLoading by vm.pageLoading.collectAsStateWithLifecycle()
    val sortLoadFailed by vm.sortLoadFailed.collectAsStateWithLifecycle()
    val homeLayout by HomeSettings.layoutFlow.collectAsStateWithLifecycle()
    val categoryStyle by HomeSettings.categoryStyleFlow.collectAsStateWithLifecycle()
    val immersiveHero by HomeSettings.immersiveHeroFlow.collectAsStateWithLifecycle()
    val dualAmbience by HomeSettings.dualAmbienceFlow.collectAsStateWithLifecycle()
    LaunchedEffect(homeLayout) { vm.onLayoutChanged() }
    // 把已加载的真实影片发布给卡片样式预览（设置页选择视图用真海报渲染）
    LaunchedEffect(rec.videos, partitions) {
        CardPreviewSamples.publish(rec.videos + partitions.flatMap { it.videos })
    }
    LaunchedEffect(vm) {
        vm.pageErrorEvents.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(vm) {
        vm.actionMessages.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.refreshPartitions()
        }
    }

    var showSourceSheet by remember { mutableStateOf(false) }
    var showSearchSettings by remember { mutableStateOf(false) }
    var showEditLayout by remember { mutableStateOf(false) }
    // 编辑布局：全部分区（全部分类/推荐/新加四分区/源站分区）按片源保存顺序/改名/显隐
    val layoutVersion by HomeSettings.homeLayoutVersionFlow.collectAsStateWithLifecycle()
    val layoutSourceKey = currentSource?.key.orEmpty()
    val catsTitle = stringResource(R.string.home_all_categories)
    val recTitle = stringResource(R.string.home_recommend)
    val platformTitle = stringResource(R.string.home_platform_section)
    val hotTitle = stringResource(R.string.home_hot_section)
    val studioTitle = stringResource(R.string.home_studio_section)
    val platformHotTitle = stringResource(R.string.home_platform_hot_section)
    val layoutDefaults = remember(
        partitions.map { (it.sort.id.orEmpty()) + "|" + (it.sort.name.orEmpty()) },
        catsTitle, recTitle, platformTitle, hotTitle, studioTitle, platformHotTitle,
    ) {
        buildList {
            add("cats" to catsTitle)
            add("rec" to recTitle)
            add(HomeSettings.HomeExtraSection.Platform.key to platformTitle)
            add(HomeSettings.HomeExtraSection.Hot.key to hotTitle)
            add(HomeSettings.HomeExtraSection.Studio.key to studioTitle)
            add(HomeSettings.HomeExtraSection.PlatformHot.key to platformHotTitle)
            partitions.forEach { partition ->
                add(homeSortSectionId(partition.sort) to (partition.sort.name ?: ""))
            }
        }.distinctBy { it.first }
    }
    val layoutSections = remember(layoutSourceKey, layoutDefaults, layoutVersion) {
        HomeSettings.homeLayoutSections(layoutSourceKey, layoutDefaults)
    }
    var backdropSeed by remember { mutableStateOf<Int?>(null) }
    var backdropPic by remember { mutableStateOf("") }
    // 双层氛围背景关时不渲染模糊海报层，只剩主色单层背景，沉浸海报自带渐隐到主色。
    // 设了应用壁纸时也不渲染模糊海报层（会把壁纸盖严实），氛围主色改半透明罩在壁纸上。
    val wallpaper by com.github.avbox.osc.util.WallpaperState.config.collectAsStateWithLifecycle()
    val heroBackdropEnabled = immersiveHero && dualAmbience && !wallpaper.active &&
        homeLayout == HomeSettings.HomeLayout.Horizontal &&
        homeHeroBackdropSupported
    val darkTheme = AppThemeState.isDark(isSystemInDarkTheme())
    val backdropContainer by animateColorAsState(
        targetValue = backdropSeed
            ?.takeIf { immersiveHero && homeLayout == HomeSettings.HomeLayout.Horizontal }
            ?.let { Color(HomeBackdrop.surfaceOf(it, darkTheme)) }
            ?: MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(600),
        label = "homeBackdrop",
    )

    AppTopBarScaffold(
        collapseEnabled = false,
        topBarStartInset = navStart,
        topScrimEnabled = homeLayout != HomeSettings.HomeLayout.Horizontal,
        containerColor = backdropContainer,
        titleContent = {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .widthIn(
                            max = minOf(
                                HomeSourceCapsuleMaxWidth,
                                maxWidth - HomeTopBarControlSpacing,
                            ),
                        )
                        .glassTopBarSurface(ContinuousCapsule, MaterialTheme.colorScheme.cardContainer)
                        .heightIn(min = 40.dp)
                        .clickable {
                            vm.refreshSubscribes()
                            showSourceSheet = true
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val capsuleLogo = remember { ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground) }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .drawBehind {
                                capsuleLogo?.let { drawable ->
                                    val w = size.width
                                    val h = size.height
                                    drawable.setBounds(
                                        (w / 2 - w * CapsuleLogoZoom / 2).roundToInt(),
                                        (h / 2 - h * CapsuleLogoZoom / 2).roundToInt(),
                                        (w / 2 + w * CapsuleLogoZoom / 2).roundToInt(),
                                        (h / 2 + h * CapsuleLogoZoom / 2).roundToInt(),
                                    )
                                    drawable.draw(drawContext.canvas.nativeCanvas)
                                }
                            },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = currentSource?.name?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.home_subscription_source),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_down),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        actions = {
            val navCustom = NavCustomState.config
            val topButtonDp = (40f * navCustom.topButtonPct / 100f).dp
            // 放大镜已挪到底部导航右侧圆按钮，顶部只留搜索设置入口
            Row(
                modifier = Modifier
                    .height(topButtonDp)
                    .glassTopBarSurface(ContinuousCapsule, MaterialTheme.colorScheme.surfaceBright),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(topButtonDp),
                    contentAlignment = Alignment.Center,
                ) {
                    AVBoxOptionMenuAction(
                        options = listOf("编辑布局", stringResource(R.string.search_settings)),
                        selectedIndex = -1,
                        onSelect = { index ->
                            if (index == 0) showEditLayout = true
                            else showSearchSettings = true
                        },
                        contentDescription = stringResource(R.string.search_settings),
                    )
                }
            }
        },
    ) { topPad, _ ->
        if (heroBackdropEnabled && backdropPic.isNotEmpty()) {
            HomeHeroBackdrop(pic = backdropPic, scrimColor = backdropContainer)
        }
        when {
            pageLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ContainedLoadingIndicator(Modifier.size(64.dp))
                }
            }
            sources.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topPad, bottom = navBottom),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            painter = painterResource(R.drawable.ic_empty_record),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.home_no_source),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { ConfigManageActivity.start(context) }) {
                            Text(stringResource(R.string.config_add_subscribe))
                        }
                    }
                }
            }
            else -> {
            if (homeLayout == HomeSettings.HomeLayout.Vertical) {
                ProvideTmdbPosterLookup(vm) {
                    HomeGridLayout(
                        vm = vm,
                        topPadding = topPad,
                        contentPadding = contentPadding,
                        pullState = pullState,
                        onCardClick = { video -> handleCardClick(vm, video, context) },
                        onCardLongClick = { video -> vodMenu.show(video) },
                    )
                }
            } else LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pullToRefresh(
                        isRefreshing = false,
                        state = pullState,
                        onRefresh = { vm.reload() },
                    ),
                contentPadding = PaddingValues(
                    start = 0.dp,
                    top = 0.dp,
                    bottom = 88.dp + navBottom,
                ),
            ) {
                item(key = "hero") {
                    when {
                        immersiveHero && rec.state == HomeViewModel.PartitionState.Ready && rec.videos.isNotEmpty() -> {
                            ProvideTmdbPosterLookup(vm) {
                                HeroSpotlight(
                                    videos = rec.videos.take(HomeViewModel.HERO_VIDEO_COUNT),
                                    backdropColor = backdropContainer,
                                    onBackdropSeed = { argb -> backdropSeed = argb },
                                    onPosterPic = { pic -> backdropPic = pic },
                                    onCardClick = { video -> handleCardClick(vm, video, context) },
                                    fadeToBackdrop = heroBackdropEnabled,
                                )
                            }
                        }
                        immersiveHero && rec.state == HomeViewModel.PartitionState.Loading -> {
                            SkeletonBox(
                                modifier = Modifier
                                    .fillParentMaxWidth()
                                    .height(heroSpotlightHeight(screenHeightDp)),
                            )
                        }
                        immersiveHero && rec.state == HomeViewModel.PartitionState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillParentMaxWidth()
                                    .height(heroSpotlightHeight(screenHeightDp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                LoadStateBox(
                                    state = LoadState.Error(),
                                    emptyText = "",
                                    errorText = stringResource(R.string.home_load_timeout),
                                    retryText = stringResource(R.string.common_retry),
                                    onRetry = { vm.loadHome() },
                                )
                            }
                        }
                        else -> {
                            Spacer(modifier = Modifier.height(topPad + 8.dp))
                        }
                    }
                }
                if (sortLoadFailed) {
                    item(key = "sort_error") {
                        Row(
                            modifier = Modifier
                                .fillParentMaxWidth()
                                .padding(start = navStart)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.common_load_failed_network),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { vm.retrySort() }) {
                                Text(text = stringResource(R.string.common_retry))
                            }
                        }
                    }
                }
                // 编辑布局：全部分区按保存的顺序/改名/显隐渲染
                items(
                    layoutSections.filter { !it.hidden },
                    key = { it.id },
                ) { section ->
                    when (section.id) {
                        "cats" -> ProvideTmdbPosterLookup(vm) {
                            HomeCategoryChips(
                                title = section.name,
                                sorts = sorts,
                                style = categoryStyle,
                                postersOf = { sort ->
                                    partitions.firstOrNull { it.sort.id == sort.id }
                                        ?.videos.orEmpty()
                                },
                                onOpenSort = { sort ->
                                    PartitionListActivity.startForPartition(context, sort)
                                },
                                modifier = Modifier.padding(start = navStart),
                            )
                        }
                        "rec" -> {
                            if (rec.state != HomeViewModel.PartitionState.Empty &&
                                (rec.state == HomeViewModel.PartitionState.Loading ||
                                    rec.videos.size >
                                    if (immersiveHero) HomeViewModel.HERO_VIDEO_COUNT else 0)
                            ) {
                                ProvideTmdbPosterLookup(vm) {
                                    PartitionSection(
                                        title = section.name,
                                        state = rec.state,
                                        videos = if (immersiveHero) {
                                            rec.videos.drop(HomeViewModel.HERO_VIDEO_COUNT)
                                        } else {
                                            rec.videos
                                        },
                                        onLoadMore = {},
                                        onCardClick = { video ->
                                            handleCardClick(vm, video, context)
                                        },
                                        onCardLongClick = { video -> vodMenu.show(video) },
                                        modifier = Modifier.padding(start = navStart),
                                    )
                                }
                            }
                        }
                        HomeSettings.HomeExtraSection.Platform.key,
                        HomeSettings.HomeExtraSection.Hot.key,
                        HomeSettings.HomeExtraSection.Studio.key,
                        HomeSettings.HomeExtraSection.PlatformHot.key,
                        -> StudioHomeSections(
                            onOpenStudioPage = onOpenStudioPage,
                            onStudioClick = onStudioClick,
                            onOpenList = onOpenTmdbList,
                            onFilmClick = { hit -> context.jumpToSearch(hit.title) },
                            modifier = Modifier.padding(start = navStart, top = 8.dp),
                            onlySection = HomeSettings.HomeExtraSection.entries
                                .first { it.key == section.id },
                            titleOverride = section.name,
                        )
                        else -> {
                            val partition = partitions.firstOrNull {
                                homeSortSectionId(it.sort) == section.id
                            }
                            if (partition != null) {
                                ProvideTmdbPosterLookup(vm) {
                                    PartitionSection(
                                        title = section.name,
                                        state = partition.state,
                                        videos = partition.videos,
                                        onLoadMore = { vm.loadMorePartition(partition) },
                                        onCardClick = { video ->
                                            handleCardClick(vm, video, context)
                                        },
                                        onCardLongClick = { video -> vodMenu.show(video) },
                                        onOpenAll = {
                                            PartitionListActivity.startForPartition(
                                                context,
                                                partition.sort,
                                            )
                                        },
                                        onRetry = { vm.retryPartition(partition) },
                                        modifier = Modifier.padding(start = navStart),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        if (sources.isNotEmpty() && homeLayout == HomeSettings.HomeLayout.Horizontal) {
            HomePullRefreshIndicator(
                state = pullState,
                isRefreshing = false,
                topPadding = topPad,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }

    if (showSourceSheet) {
        AVBoxBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            modifier = Modifier.heightIn(max = (screenHeightDp * 0.9f).dp),
            title = stringResource(R.string.home_subscription_source),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            isScrollable = false,
        ) {
            val dismissAnimated = LocalSheetDismiss.current
            val keyboard = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            val subscribes by vm.subscribeItems.collectAsStateWithLifecycle()
            val activeSubscribeIndex by vm.activeSubscribeIndex.collectAsStateWithLifecycle()
            var query by remember { mutableStateOf("") }
            val filtered = remember(sources, query) { SiteSearch.filter(sources, query) }
            val subscribeOptions = remember(subscribes) { subscribes.map { it.name.ifEmpty { it.url } } }
            val listState = rememberLazyListState()
            val selectedIndex = filtered.indexOfFirst { it.key == currentSource?.key }
            LaunchedEffect(query.isEmpty()) {
                if (query.isEmpty() && selectedIndex > 0) listState.scrollToItem(selectedIndex)
            }
            fun switchSubscribe(item: SubscribeSource) {
                if (vm.isSubscribeDisabled(item)) {
                    Toast.makeText(context, R.string.toast_source_auto_disabled, Toast.LENGTH_LONG).show()
                } else {
                    dismissAnimated()
                    vm.switchSubscribe(item)
                }
            }
            SearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = { keyboard?.hide() },
                hint = stringResource(R.string.home_site_search_hint),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                trailing = if (subscribeOptions.isEmpty()) {
                    null
                } else {
                    {
                        AVBoxOptionMenuAction(
                            options = subscribeOptions,
                            selectedIndex = activeSubscribeIndex,
                            onSelect = { index -> subscribes.getOrNull(index)?.let(::switchSubscribe) },
                            contentDescription = stringResource(R.string.home_subscription_source),
                        )
                    }
                },
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clearFocusOnDrag(focusManager)
                    .pointerInput(focusManager) {
                        detectTapGestures(onTap = { focusManager.clearFocus() })
                    },
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                if (filtered.isEmpty()) {
                    item {
                        LoadStateBox(
                            state = LoadState.Empty,
                            emptyText = stringResource(
                                if (query.isEmpty()) R.string.config_empty_subscribe else R.string.home_site_search_empty,
                            ),
                            errorText = "",
                            retryText = "",
                            emptyIconRes = R.drawable.ic_empty_record,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                        )
                    }
                }
                itemsIndexed(filtered) { index, bean ->
                    val selected = bean.key == currentSource?.key
                    SettingsCard(
                        position = when {
                            filtered.size == 1 -> SettingsCardPosition.SINGLE
                            index == 0 -> SettingsCardPosition.FIRST
                            index == filtered.size - 1 -> SettingsCardPosition.LAST
                            else -> SettingsCardPosition.MIDDLE
                        },
                        modifier = Modifier.padding(bottom = if (index == filtered.lastIndex) 0.dp else 2.dp),
                        color = MaterialTheme.colorScheme.surfaceBright,
                    ) {
                        SettingsOptionRow(
                            title = bean.name ?: bean.key.orEmpty(),
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    vm.switchSource(bean)
                                }
                                dismissAnimated()
                            },
                        )
                    }
                }
                item {
                    SettingsGroup(title = null, modifier = Modifier.padding(top = 20.dp)) {
                        SettingsCard(
                            position = SettingsCardPosition.SINGLE,
                            color = MaterialTheme.colorScheme.surfaceBright,
                        ) {
                            SettingsRow(
                                title = stringResource(R.string.settings_config_manage),
                                onClick = {
                                    dismissAnimated()
                                    ConfigManageActivity.start(context)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditLayout) {
        HomeEditLayoutSheet(
            sourceKey = layoutSourceKey,
            defaults = layoutDefaults,
            onDismiss = { showEditLayout = false },
        )
    }

    if (showSearchSettings) {
        val searchSources by SearchSourcesState.state.collectAsStateWithLifecycle()
        SearchSettingsSheet(
            sources = searchSources.sources,
            selected = searchSources.pickedKeys,
            onApplySelection = { SearchSourcesState.applySelection(it) },
            onDismiss = { showSearchSettings = false },
        )
    }

    val menuContext = LocalContext.current
    VodCardMenu(vodMenu) { menuContext.jumpToSearch(it) }
}


/** 源站分区在编辑布局里的稳定 id：分类 id 优先，缺失用分类名。 */
private fun homeSortSectionId(sort: MovieSort.SortData): String =
    "sort:" + (sort.id?.takeIf { it.isNotBlank() } ?: sort.name.orEmpty())

/**
 * 「编辑布局」底部弹层（照模板）：点栏目名改名，拖动右侧手柄排序，
 * 开关控制显隐，保存后按片源持久化、首页立即按新布局渲染。
 * 分区动效选择未做（海报入场动画为统一效果），不放假按钮。
 */
@Composable
private fun HomeEditLayoutSheet(
    sourceKey: String,
    defaults: List<Pair<String, String>>,
    onDismiss: () -> Unit,
) {
    var sections by remember(sourceKey, defaults) {
        mutableStateOf(HomeSettings.homeLayoutSections(sourceKey, defaults))
    }
    val currentSections by rememberUpdatedState(sections)
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    val rowHeight = 56.dp
    val spacing = 8.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val rowStepPx = with(density) { (rowHeight + spacing).toPx() }
    val currentRowStepPx by rememberUpdatedState(rowStepPx)

    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 720.dp),
        title = "编辑布局",
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        val dismissAnimated = LocalSheetDismiss.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "点栏目名改名，拖动右侧手柄排序",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    HomeSettings.resetHomeLayoutSections(sourceKey)
                    sections = HomeSettings.homeLayoutSections(sourceKey, defaults)
                },
            ) {
                Text(text = "恢复默认")
            }
            TextButton(
                onClick = {
                    HomeSettings.saveHomeLayoutSections(sourceKey, sections)
                    dismissAnimated()
                },
            ) {
                Text(text = "保存", fontWeight = FontWeight.Bold)
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            items(sections, key = { it.id }) { section ->
                val isDragging = draggingId == section.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .zIndex(if (isDragging) 1f else 0f)
                        .offset {
                            if (isDragging) {
                                IntOffset(0, dragOffsetY.roundToInt())
                            } else {
                                IntOffset.Zero
                            }
                        }
                        .graphicsLayer {
                            if (isDragging) {
                                scaleX = 1.02f
                                scaleY = 1.02f
                                shadowElevation = 12f
                            }
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceBright)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = section.name.ifBlank { "未命名" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .alpha(if (section.hidden) 0.5f else 1f)
                            .clickable {
                                renamingId = section.id
                                renameText = section.name
                            }
                            .padding(vertical = 12.dp),
                    )
                    Switch(
                        checked = !section.hidden,
                        onCheckedChange = { visible ->
                            sections = sections.map {
                                if (it.id == section.id) it.copy(hidden = !visible) else it
                            }
                        },
                    )
                    // 右侧拖动手柄：长按后上下拖动排序
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .pointerInput(section.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingId = section.id
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        draggingId = null
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggingId = null
                                        dragOffsetY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount.y
                                        val currentIndex = currentSections
                                            .indexOfFirst { it.id == section.id }
                                        if (currentIndex >= 0) {
                                            val rowDelta =
                                                (dragOffsetY / currentRowStepPx).roundToInt()
                                            val target = (currentIndex + rowDelta)
                                                .coerceIn(0, currentSections.lastIndex)
                                            if (target != currentIndex) {
                                                sections = currentSections
                                                    .toMutableList()
                                                    .apply {
                                                        add(target, removeAt(currentIndex))
                                                    }
                                                dragOffsetY -=
                                                    (target - currentIndex) * currentRowStepPx
                                            }
                                        }
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "☰",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    val renaming = sections.firstOrNull { it.id == renamingId }
    if (renaming != null) {
        AlertDialog(
            onDismissRequest = { renamingId = null },
            title = { Text(text = "栏目改名") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = renameText.trim()
                        if (name.isNotEmpty()) {
                            sections = sections.map {
                                if (it.id == renaming.id) it.copy(name = name) else it
                            }
                        }
                        renamingId = null
                    },
                ) {
                    Text(text = "确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingId = null }) {
                    Text(text = "取消")
                }
            },
        )
    }
}

@Composable
fun HomePullRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    topPadding: Dp,
    modifier: Modifier = Modifier,
) {
    PullToRefreshDefaults.IndicatorBox(
        state = state,
        isRefreshing = isRefreshing,
        modifier = modifier
            .offset(y = topPadding)
            .size(48.dp),
        shape = RectangleShape,
        containerColor = Color.Transparent,
        elevation = 0.dp,
    ) {
        Crossfade(targetState = isRefreshing) { refreshing ->
            if (refreshing) {
                ContainedLoadingIndicator(modifier = Modifier.size(48.dp))
            } else {
                ContainedLoadingIndicator(
                    progress = { state.distanceFraction },
                    modifier = Modifier
                        .size(48.dp)
                        .drawWithContent {
                            val progress = state.distanceFraction
                            if (progress > 1f) {
                                rotate(degrees = -(progress - 1f) * 180f) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        },
                )
            }
        }
    }
}

private fun handleCardClick(vm: HomeViewModel, video: Movie.Video, context: android.content.Context) {
    context.dispatchVodCardClick(video, onAction = { vm.handleAction(it) })
}

@Composable
private fun PartitionSection(
    title: String,
    state: HomeViewModel.PartitionState,
    videos: List<Movie.Video>,
    onLoadMore: () -> Unit,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    cardWidth: Dp = 110.dp,
    modifier: Modifier = Modifier,
) {
    val customCard by HomeSettings.customCardFlow.collectAsStateWithLifecycle()
    val cardSize by HomeSettings.cardSizeFlow.collectAsStateWithLifecycle()
    val cardViewStyle by HomeSettings.cardViewStyleFlow.collectAsStateWithLifecycle()
    // 自定义卡片：大小档位定基准宽，视图样式定宽倍率（横向/双排约2倍、宽幕约2.7倍大图横滑）
    val effectiveCardWidth = if (!customCard) {
        cardWidth
    } else {
        val baseWidth = when (cardSize) {
            HomeSettings.CardSize.Small -> 92.dp
            HomeSettings.CardSize.Standard -> 110.dp
            HomeSettings.CardSize.Large -> 132.dp
        }
        when (cardViewStyle) {
            HomeSettings.CardViewStyle.Horizontal,
            HomeSettings.CardViewStyle.DoubleStill,
            HomeSettings.CardViewStyle.CurtainCinema,
            HomeSettings.CardViewStyle.DualScreen,
            HomeSettings.CardViewStyle.SlantDuo -> baseWidth * 2f
            HomeSettings.CardViewStyle.BigHorizontal,
            HomeSettings.CardViewStyle.TicketStub -> baseWidth * 2.2f
            HomeSettings.CardViewStyle.SquareGrid,
            HomeSettings.CardViewStyle.Gallery3D,
            HomeSettings.CardViewStyle.FanShadow,
            HomeSettings.CardViewStyle.VinylRecord,
            HomeSettings.CardViewStyle.ComicPanels,
            HomeSettings.CardViewStyle.HardcoverAlbum,
            HomeSettings.CardViewStyle.ArcShelf -> baseWidth * 1.1f
            HomeSettings.CardViewStyle.CorridorMirror -> baseWidth * 1.3f
            HomeSettings.CardViewStyle.RetroTv,
            HomeSettings.CardViewStyle.CloseUp -> baseWidth * 1.4f
            HomeSettings.CardViewStyle.Wide,
            HomeSettings.CardViewStyle.ParallaxWide -> baseWidth * 2.7f
            else -> baseWidth
        }
    }
    val visibleVideos = remember(videos) { videos.filterNot { isJunkHomeVideo(it) } }
    Column(modifier = modifier.padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (onOpenAll != null) {
                HomeCapsule(
                    text = stringResource(R.string.common_all),
                    onClick = onOpenAll,
                    trailingArrow = true,
                )
            }
        }
        when (state) {
            HomeViewModel.PartitionState.Idle -> Unit

            HomeViewModel.PartitionState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(3) {
                        SkeletonBox(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(16.dp)),
                            shape = RoundedCornerShape(16.dp),
                        )
                    }
                }
            }

            HomeViewModel.PartitionState.Empty -> Text(
                text = stringResource(R.string.common_empty_content),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            HomeViewModel.PartitionState.Error -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.common_load_failed_network),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onRetry?.invoke() }) {
                        Text(text = stringResource(R.string.common_retry))
                    }
                }
            }

            HomeViewModel.PartitionState.Ready -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(visibleVideos) { index, video ->
                    VodCard(
                        video = video,
                        onClick = { onCardClick(video) },
                        onLongClick = { onCardLongClick(video) },
                        modifier = Modifier.width(effectiveCardWidth),
                        style = VodCardStyle.Stacked,
                    )
                }
                item(key = "more_$title") {
                    LaunchedEffect(visibleVideos.size) { onLoadMore() }
                }
            }
        }
    }
}

@Composable
private fun HomeCategoryChips(
    title: String,
    sorts: List<MovieSort.SortData>,
    style: HomeSettings.CategoryStyle,
    postersOf: (MovieSort.SortData) -> List<Movie.Video>,
    onOpenSort: (MovieSort.SortData) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (sorts.isEmpty()) return
    Column(modifier = modifier.padding(top = 16.dp, bottom = 10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        )
        when (style) {
            // 自动：保持原来的文字胶囊按钮
            HomeSettings.CategoryStyle.Auto -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sorts) { sort ->
                    HomeCapsule(
                        text = sort.name ?: "",
                        onClick = { onOpenSort(sort) },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            HomeSettings.CategoryStyle.GlassCapsule -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sorts) { sort ->
                    HomeCategoryGlassCapsule(
                        name = sort.name ?: "",
                        videos = postersOf(sort),
                        onClick = { onOpenSort(sort) },
                    )
                }
            }
            // 其余样式：一排海报拼贴卡，点卡进对应分类
            else -> LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sorts) { sort ->
                    HomeCategoryCard(
                        style = style,
                        name = sort.name ?: "",
                        videos = postersOf(sort),
                        onClick = { onOpenSort(sort) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    trailingArrow: Boolean = false,
    fontWeight: FontWeight = FontWeight.Medium,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .clickable(onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = fontWeight,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (trailingArrow) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .offset(x = HomeCapsuleArrowInset),
            )
        }
    }
}

/** 保守过滤首页垃圾条目：标题全是符号/颜文字，或无海报且标题异常（符号开头、有效字太少）。 */
private fun isJunkHomeVideo(video: Movie.Video): Boolean {
    val title = video.name?.trim().orEmpty()
    if (title.isEmpty()) return true
    val meaningful = title.count { it.isLetterOrDigit() }
    if (meaningful == 0) return true
    val hasPoster = !video.pic.isNullOrBlank()
    if (!hasPoster) {
        // 如「\( 'ω')/当配...」：符号开头且有效字 <=3
        if (!title.first().isLetterOrDigit() && meaningful <= 3) return true
        if (meaningful <= 1) return true
    }
    return false
}
