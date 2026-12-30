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
import com.github.avbox.osc.bean.TMDB_SOURCE_KEY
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
import com.github.avbox.osc.ui.components.CapsuleSegmentedButton
import com.github.avbox.osc.ui.components.HomePosterStylePicker
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.ui.components.SearchSitesSection
import com.github.avbox.osc.ui.components.SegmentOption
import com.github.avbox.osc.ui.components.SegmentStyle
import com.github.avbox.osc.ui.HomeDisplaySettingsActivity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Surface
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
    var showPosterStyle by remember { mutableStateOf(false) }
    var showEditLayout by remember { mutableStateOf(false) }
    var showHeroSettings by remember { mutableStateOf(false) }
    // 大海报来源/张数/自动轮播间隔（右上角 … → 大海报设置）
    val heroSource by HomeSettings.heroSourceFlow.collectAsStateWithLifecycle()
    val heroCount by HomeSettings.heroCountFlow.collectAsStateWithLifecycle()
    val heroIntervalSec by HomeSettings.heroIntervalSecFlow.collectAsStateWithLifecycle()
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
    // 大海报数据：推荐/源站分区直接用已加载影片；TMDB 四分区异步查（复用分区缓存）。
    // 所选来源无数据（无 key/查不到/分区不存在）回退推荐，不空白；TMDB 来源查空轻提示一次。
    val heroIsTmdbSource = heroSource in setOf("hot", "platform", "studio", "platform_hot")
    var heroTmdbVideos by remember { mutableStateOf<List<Movie.Video>>(emptyList()) }
    var heroTmdbLoadedFor by remember { mutableStateOf("") }
    var heroTmdbLoading by remember { mutableStateOf(false) }
    var heroFallbackToastedFor by remember { mutableStateOf("") }
    // TMDB 就绪状态回前台重读：填完 key 回首页，大海报 TMDB 来源立刻重查
    // （此前只随 heroSource 变化查，无 key 时查空后填 key 也不恢复）
    val heroTmdbReady = rememberTmdbReady()
    LaunchedEffect(heroSource, immersiveHero, heroTmdbReady) {
        if (!immersiveHero || !heroIsTmdbSource) {
            heroTmdbVideos = emptyList()
            heroTmdbLoading = false
            return@LaunchedEffect
        }
        heroTmdbLoading = true
        val loaded = runCatching { loadHeroTmdbVideos(heroSource) }
            .getOrDefault(emptyList())
        heroTmdbVideos = loaded
        heroTmdbLoadedFor = heroSource
        heroTmdbLoading = false
        if (loaded.isEmpty() && heroFallbackToastedFor != heroSource) {
            heroFallbackToastedFor = heroSource
            Toast.makeText(
                context,
                "大海报来源暂无数据，已回退推荐",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val heroChosenVideos: List<Movie.Video> = when {
        heroSource == "rec" -> rec.videos
        // 切换来源加载期间不串上一来源的片，先回退推荐，查到立即换
        heroIsTmdbSource -> if (heroTmdbLoadedFor == heroSource) {
            heroTmdbVideos
        } else {
            emptyList()
        }
        heroSource.startsWith("sort:") -> partitions
            .firstOrNull { homeSortSectionId(it.sort) == heroSource }
            ?.videos.orEmpty()
        else -> rec.videos
    }
    val heroVideos = heroChosenVideos.ifEmpty { rec.videos }.take(heroCount)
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
            // 放大镜已挪到底部导航右侧圆按钮；… 为锚定右上角的小浮窗菜单
            // （照模板：图标+文字+箭头的小卡片，不是全屏大弹层）。
            // 搜索站点已迁到左边源胶囊弹层，此处不再重复搜索设置入口。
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
                    var menuExpanded by remember { mutableStateOf(false) }
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = "更多",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { menuExpanded = true }
                            .padding(4.dp)
                            .size(22.dp),
                    )
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(20.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        shadowElevation = 6.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .width(224.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            // 竖排网格布局不读编辑布局/大海报设置，隐藏这两项，
                            // 不留改了没效果的假入口（切回横排自动恢复显示）
                            if (homeLayout == HomeSettings.HomeLayout.Horizontal) {
                                HomeTopMenuItem(
                                    iconRes = R.drawable.ic_edit,
                                    label = "编辑布局",
                                    showArrow = false,
                                ) {
                                    menuExpanded = false
                                    showEditLayout = true
                                }
                                HomeTopMenuItem(
                                    iconRes = R.drawable.ic_layout_horizontal,
                                    label = "大海报设置",
                                    showArrow = true,
                                ) {
                                    menuExpanded = false
                                    showHeroSettings = true
                                }
                            }
                            HomeTopMenuItem(
                                iconRes = R.drawable.ic_config_poster_style,
                                label = stringResource(R.string.search_home_poster),
                                showArrow = true,
                            ) {
                                menuExpanded = false
                                showPosterStyle = true
                            }
                            HomeTopMenuItem(
                                iconRes = R.drawable.ic_tab_home,
                                label = "首页显示",
                                showArrow = true,
                            ) {
                                menuExpanded = false
                                HomeDisplaySettingsActivity.start(context)
                            }
                        }
                    }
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
                        immersiveHero && heroVideos.isNotEmpty() -> {
                            ProvideTmdbPosterLookup(vm) {
                                HeroSpotlight(
                                    videos = heroVideos,
                                    backdropColor = backdropContainer,
                                    onBackdropSeed = { argb -> backdropSeed = argb },
                                    onPosterPic = { pic -> backdropPic = pic },
                                    onCardClick = { video ->
                                        // TMDB 来源影片无源站 id，走聚合搜索；源站影片照常进详情
                                        if (video.sourceKey == TMDB_SOURCE_KEY) {
                                            video.name?.let { context.jumpToSearch(it) }
                                        } else {
                                            handleCardClick(vm, video, context)
                                        }
                                    },
                                    fadeToBackdrop = heroBackdropEnabled,
                                    autoIntervalSec = heroIntervalSec,
                                )
                            }
                        }
                        immersiveHero && (rec.state == HomeViewModel.PartitionState.Loading ||
                            heroTmdbLoading) -> {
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
                            // 大海报来源是推荐时，分区跳过已上大海报的张数防重复；
                            // 来源是别的分区时推荐全量显示
                            val recHeroDrop = if (immersiveHero && heroSource == "rec") {
                                heroCount
                            } else {
                                0
                            }
                            if (rec.state != HomeViewModel.PartitionState.Empty &&
                                (rec.state == HomeViewModel.PartitionState.Loading ||
                                    rec.videos.size > recHeroDrop)
                            ) {
                                ProvideTmdbPosterLookup(vm) {
                                    PartitionSection(
                                        title = section.name,
                                        state = rec.state,
                                        videos = rec.videos.drop(recHeroDrop),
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
                            // 顶部间距由分区内部随内容渲染，无 key/无数据不留空距
                            modifier = Modifier.padding(start = navStart),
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
                                        errorMsg = partition.errorMsg,
                                        // 该分区喂大海报时跳过已上墙张数防重复
                                        videos = if (immersiveHero &&
                                            heroSource == section.id
                                        ) {
                                            partition.videos.drop(heroCount)
                                        } else {
                                            partition.videos
                                        },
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
            // 页签：订阅源（单选切源）/ 搜索站点（精准搜索+全选反选多选，
            // 原在右边 … 弹层，现迁到左边源选择里，状态同一份不丢已选）
            var sourceTab by remember { mutableStateOf(0) }
            CapsuleSegmentedButton(
                options = listOf(
                    SegmentOption(
                        label = stringResource(R.string.home_subscription_source),
                        value = 0,
                    ),
                    SegmentOption(
                        label = stringResource(R.string.search_sites),
                        value = 1,
                    ),
                ),
                selectedValue = sourceTab,
                onOptionSelected = { sourceTab = it },
                style = SegmentStyle.Separated,
                containerColor = MaterialTheme.colorScheme.surfaceBright,
                pressMorph = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
            if (sourceTab == 1) {
                val searchSources by SearchSourcesState.state.collectAsStateWithLifecycle()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    SearchSitesSection(
                        sources = searchSources.sources,
                        selected = searchSources.pickedKeys,
                        onApplySelection = { SearchSourcesState.applySelection(it) },
                    )
                }
            } else {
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
    }

    if (showEditLayout) {
        HomeEditLayoutSheet(
            sourceKey = layoutSourceKey,
            defaults = layoutDefaults,
            onDismiss = { showEditLayout = false },
        )
    }

    if (showHeroSettings) {
        HomeHeroSettingsSheet(
            sections = layoutSections,
            onDismiss = { showHeroSettings = false },
        )
    }

    if (showPosterStyle) {
        AVBoxBottomSheet(
            onDismissRequest = { showPosterStyle = false },
            title = stringResource(R.string.search_home_poster),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            HomePosterStylePicker(modifier = Modifier.padding(bottom = 20.dp))
        }
    }

    val menuContext = LocalContext.current
    VodCardMenu(vodMenu) { menuContext.jumpToSearch(it) }
}


/** 右上角 … 小浮窗菜单项（照模板：左图标+文字，子页项右侧箭头）。 */
@Composable
private fun HomeTopMenuItem(
    iconRes: Int,
    label: String,
    showArrow: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showArrow) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** 源站分区在编辑布局里的稳定 id：分类 id 优先，缺失用分类名。 */
private fun homeSortSectionId(sort: MovieSort.SortData): String =
    "sort:" + (sort.id?.takeIf { it.isNotBlank() } ?: sort.name.orEmpty())

/**
 * 「大海报设置」底部弹层（右上角 … 菜单）：大海报来源单选（推荐/热门榜单/
 * 播出平台/厂牌/平台热榜/源站各分区，名称跟随编辑布局改名）、轮播张数、
 * 自动轮播间隔。点选立即生效并持久化。编辑布局里隐藏的分区仍可选作来源
 * （标注已隐藏），隐藏只影响分区本身显不显示，不影响大海报取数。
 */
@Composable
private fun HomeHeroSettingsSheet(
    sections: List<HomeSettings.HomeLayoutSection>,
    onDismiss: () -> Unit,
) {
    val heroSource by HomeSettings.heroSourceFlow.collectAsStateWithLifecycle()
    val heroCount by HomeSettings.heroCountFlow.collectAsStateWithLifecycle()
    val heroIntervalSec by HomeSettings.heroIntervalSecFlow.collectAsStateWithLifecycle()
    // 全部分类是分类入口不是影片，不作来源；其余分区都可作来源
    val sourceOptions = sections.filter { it.id != "cats" }

    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(max = 720.dp),
        title = "大海报设置",
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        ) {
            item(key = "hero_source_title") {
                Text(
                    text = "大海报来源",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
            }
            items(sourceOptions, key = { "hero_src_" + it.id }) { section ->
                SettingsCard(
                    position = when {
                        sourceOptions.size == 1 -> SettingsCardPosition.SINGLE
                        section == sourceOptions.first() -> SettingsCardPosition.FIRST
                        section == sourceOptions.last() -> SettingsCardPosition.LAST
                        else -> SettingsCardPosition.MIDDLE
                    },
                    modifier = Modifier.padding(
                        bottom = if (section == sourceOptions.last()) 0.dp else 2.dp,
                    ),
                    color = MaterialTheme.colorScheme.surfaceBright,
                ) {
                    SettingsOptionRow(
                        title = section.name.ifBlank { "未命名" } +
                            if (section.hidden) "（已隐藏）" else "",
                        selected = heroSource == section.id,
                        onClick = { HomeSettings.heroSource = section.id },
                    )
                }
            }
            item(key = "hero_count") {
                Text(
                    text = "轮播张数",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((3..10).toList(), key = { "hero_count_$it" }) { count ->
                        HeroSettingPill(
                            text = count.toString(),
                            selected = heroCount == count,
                            onClick = { HomeSettings.heroCount = count },
                        )
                    }
                }
            }
            item(key = "hero_interval") {
                Text(
                    text = "自动轮播间隔",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(
                        listOf(0 to "关闭", 3 to "3 秒", 5 to "5 秒", 8 to "8 秒", 10 to "10 秒"),
                        key = { "hero_interval_" + it.first },
                    ) { (seconds, label) ->
                        HeroSettingPill(
                            text = label,
                            selected = heroIntervalSec == seconds,
                            onClick = { HomeSettings.heroIntervalSec = seconds },
                        )
                    }
                }
                Text(
                    text = "所选来源暂无数据时，大海报自动回退推荐。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun HeroSettingPill(text: String, selected: Boolean, onClick: () -> Unit) {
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
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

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
                    // 恢复默认只改弹层状态，点保存才落盘（与拖动/改名/显隐一致）；
                    // 此前立即落盘，下滑关闭布局也已被清
                    sections = defaults.map { (id, name) ->
                        HomeSettings.HomeLayoutSection(id = id, name = name)
                    }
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
    errorMsg: String? = null,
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
                text = errorMsg ?: stringResource(R.string.common_empty_content),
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
