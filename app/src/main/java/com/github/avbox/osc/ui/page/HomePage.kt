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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.github.avbox.osc.ui.theme.NavCustomState
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.TMDB_SOURCE_KEY
import com.github.avbox.osc.api.AppBootstrap
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.data.EpisodeTotals
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.util.HistoryHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import com.github.avbox.osc.net.SiteSearch
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.PartitionListActivity
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.HeroSpotlight
import com.github.avbox.osc.ui.components.HomeBackdrop
import com.github.avbox.osc.ui.components.HomeCategoryCard
import com.github.avbox.osc.ui.components.HomeCategoryGlassCapsule
import com.github.avbox.osc.ui.components.HomeHeroBackdrop
import com.github.avbox.osc.ui.components.PosterVividFilter
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.homeHeroBackdropSupported
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.CapsuleSegmentedButton
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.ui.components.SearchSitesSection
import com.github.avbox.osc.ui.components.SegmentOption
import com.github.avbox.osc.ui.components.SegmentStyle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Surface
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionRow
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

/** … 小浮窗多级子页（照模板浮窗内展开，← 回上一级）。 */
private enum class HomeMenuPage {
    Main, Display, Carousel, EditLayout,
    Rating,
    HeroSource, HeroCount, HeroInterval,
}

private val HomeSourceCapsuleMaxWidth = 216.dp

private const val CapsuleLogoZoom = 1.5f

private val HomeTopBarControlSpacing = 8.dp

@Composable
fun HomePage(
    vm: HomeViewModel,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onOpenStudioPage: () -> Unit = {},
    onStudioClick: (Studio) -> Unit = {},
    onOpenTmdbList: (TmdbHomeListRequest) -> Unit = {},
    onOpenRecords: () -> Unit = {},
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val context = LocalContext.current
    val currentSource by vm.currentSource.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val subscribeItemsTop by vm.subscribeItems.collectAsStateWithLifecycle()
    val activeSubscribeIndexTop by vm.activeSubscribeIndex.collectAsStateWithLifecycle()
    // 当前是自定义站源时，顶部胶囊照模板显示「PY · 当前线路名」。
    val activeCombined = subscribeItemsTop.getOrNull(activeSubscribeIndexTop)
        ?.takeIf { it.name == "自定义站源" || "合集" in it.name || "combined_" in it.url }
    val subscribeItems by vm.subscribeItems.collectAsStateWithLifecycle()
    val rec by vm.rec.collectAsStateWithLifecycle()
    val partitions by vm.partitions.collectAsStateWithLifecycle()
    val sorts by vm.sorts.collectAsStateWithLifecycle()
    // 音乐源判定（照截图改分类页）：宁可漏判不可误判。
    // 旧判定任意两个分类带榜单/MV/音乐就整页切音乐样子，影视源
    // 常有这些分类被误判，推荐与源站分区全变列表行（1.3.55 真机）。
    // 现在：分类或源名只要出现影视词一律按影视；剩下再要求源名
    // 明确带「音乐」，或强音乐分类（歌手/新歌/歌曲/专辑/歌单/
    // 电台等）至少两个且占分类一半以上，才整页用音乐样子。
    // 自定义站源当前线路名未必带音乐/影视，把源名一并算进去：
    // 音乐线路判得到，影视词一票否决，不会误判。
    val musicHome = remember(sorts, currentSource?.name, activeCombined?.name) {
        val names = sorts.mapNotNull { it.name }.filter { it.isNotBlank() }
        val sourceName = currentSource?.name.orEmpty() + " " +
            activeCombined?.name.orEmpty()
        val filmWords = listOf(
            "电影", "电视剧", "剧集", "连续剧", "综艺", "动漫", "动画",
            "番剧", "纪录", "短剧", "影视", "美剧", "韩剧", "日剧",
            "国产剧", "港剧", "台剧", "泰剧", "英剧", "影院", "院线",
        )
        val hasFilm = names.any { name -> filmWords.any { it in name } } ||
            filmWords.any { it in sourceName }
        val strongMusicWords = listOf(
            "歌手", "新歌", "歌曲", "专辑", "歌单", "电台", "听歌", "唱片",
        )
        val musicCount = names.count { name ->
            strongMusicWords.any { it in name }
        }
        !hasFilm && names.isNotEmpty() && (
            "音乐" in sourceName ||
                (musicCount >= 2 && musicCount * 2 >= names.size)
            )
    }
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
    // 分类平台与榜单大小（设置页改完回首页即时生效）
    val sectionCardSizes by HomeSettings.sectionCardSizesFlow
        .collectAsStateWithLifecycle()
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
    var showBrowseSheet by remember { mutableStateOf(false) }
    // 大海报来源/张数/自动轮播间隔（右上角 … → 轮播设置）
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
            // 我们添加的四分区（播出平台/热门榜单/厂牌/平台热榜）拆开间隔放，
            // 不四个凑在一起连着排：中间穿插 TMDB 栏目与源站分区；
            // 播出平台/热门榜单/平台热榜默认关闭、厂牌默认开启（见 HomeSettings），
            // 关闭的在编辑布局/首页与展示里打开才显示；已有存档显隐不冲掉。
            // 旧默认连排存档升级时一次性拆开（HomeSettings 迁移），手动排过的不动。
            // 四个添加栏目两两之间都隔着默认显示的 TMDB 栏目，
            // 源站分区还没加载/没有分区时也不会相邻连排，和人家一样分散
            add("cats" to catsTitle)
            add("rec" to recTitle)
            add(HomeSettings.SECTION_TMDB_TV_HOT to "热播剧集")
            add(HomeSettings.HomeExtraSection.Platform.key to platformTitle)
            add(HomeSettings.SECTION_TMDB_ANIME to "热门动漫")
            add(HomeSettings.HomeExtraSection.Hot.key to hotTitle)
            // 源站第一个分区隔在热门榜单与厂牌之间（无分区时靠热播综艺间隔）
            partitions.firstOrNull()?.let { partition ->
                add(homeSortSectionId(partition.sort) to (partition.sort.name ?: ""))
            }
            add(HomeSettings.SECTION_TMDB_VARIETY to "热播综艺")
            add(HomeSettings.HomeExtraSection.Studio.key to studioTitle)
            add(HomeSettings.SECTION_TMDB_MOVIE_HOT to "热门电影")
            add(HomeSettings.HomeExtraSection.PlatformHot.key to platformHotTitle)
            // 其余源站分区排在平台热榜之后
            partitions.drop(1).forEach { partition ->
                add(homeSortSectionId(partition.sort) to (partition.sort.name ?: ""))
            }
            // 筛选/榜单栏目默认隐藏（编辑布局可打开），排末尾间隔放
            add(HomeSettings.SECTION_TMDB_MOVIE_FILTER to "电影筛选")
            add(HomeSettings.SECTION_TMDB_TV_FILTER to "电视筛选")
            add(HomeSettings.SECTION_TMDB_ANIME_FILTER to "动漫筛选")
            add(HomeSettings.SECTION_TMDB_MOVIE_CHART to "电影榜单")
            add(HomeSettings.SECTION_TMDB_TV_CHART to "电视剧榜单")
        }.distinctBy { it.first }
    }
    val layoutSections = remember(layoutSourceKey, layoutDefaults, layoutVersion) {
        HomeSettings.homeLayoutSections(layoutSourceKey, layoutDefaults)
    }
    // 大海报数据：推荐/源站分区直接用已加载影片；TMDB 四分区异步查（复用分区缓存）。
    // 所选来源无数据（无 key/查不到/分区不存在）回退推荐，不空白；TMDB 来源查空轻提示一次。
    val heroIsTmdbSource = heroSource in setOf(
        "hot", "platform", "studio", "platform_hot",
        HomeSettings.SECTION_TMDB_ANIME,
        HomeSettings.SECTION_TMDB_VARIETY,
        HomeSettings.SECTION_TMDB_TV_HOT,
        HomeSettings.SECTION_TMDB_MOVIE_HOT,
        HomeSettings.SECTION_TMDB_MOVIE_CHART,
        HomeSettings.SECTION_TMDB_TV_CHART,
    )
    var heroTmdbVideos by remember { mutableStateOf<List<Movie.Video>>(emptyList()) }
    var heroTmdbLoadedFor by remember { mutableStateOf("") }
    var heroTmdbLoading by remember { mutableStateOf(false) }
    var heroFallbackToastedFor by remember { mutableStateOf("") }
    // TMDB 就绪状态回前台重读：填完 key 回首页，大海报 TMDB 来源立刻重查
    // （此前只随 heroSource 变化查，无 key 时查空后填 key 也不恢复）
    val heroTmdbReady = rememberTmdbReady()
    // 首页预取已关（恢复 1.3.35：添加栏目滑到才加载）。1.3.36 起
    // 预取发几十个 TMDB 请求与源站 homeContent/首屏海报抢网络
    // 连接，是首页加载回归点之一；栏目本身滑到会自加载，功能不丢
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
    // 海报随机性加大：从来源前 30 部里按天随机抽轮播张数（同一天稳定不跳、
    // 每天换一批、换来源换一批），不再永远固定前几部。池子小就全池打乱顺序。
    val heroPool = heroChosenVideos.ifEmpty { rec.videos }
    val heroPoolKey = heroPool.take(30).joinToString("|") { it.name.orEmpty() + it.year }
    val heroVideos = remember(heroSource, heroCount, heroPoolKey) {
        val daySeed = System.currentTimeMillis() / 86_400_000L
        val seed = daySeed * 31L + heroSource.hashCode()
        heroPool.take(30).shuffled(kotlin.random.Random(seed)).take(heroCount)
    }
    val heroVideoKeys = heroVideos.map {
        it.name.orEmpty() + "|" + it.year + "|" + it.pic.orEmpty()
    }.toSet()
    var backdropSeed by remember { mutableStateOf<Int?>(null) }
    var backdropPic by remember { mutableStateOf("") }
    // 双层氛围背景关时不渲染模糊海报层，只剩主色单层背景，沉浸海报自带渐隐到主色。
    val heroBackdropEnabled = immersiveHero && dualAmbience &&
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

    // 顶部悬浮胶囊+…按钮跟底部导航同一套上下滑信号：上滑滑出隐藏、
    // 下滑/回顶部滑回；只做 offset+淡出，不改顶部间距与内容布局，不跳动。
    val barsVisible = LocalBarsVisible.current
    val topBarHideOffset by animateDpAsState(
        targetValue = if (barsVisible) 0.dp else (-90).dp,
        animationSpec = tween(280),
        label = "topBarHideOffset",
    )
    val topBarHideAlpha by animateFloatAsState(
        targetValue = if (barsVisible) 1f else 0f,
        animationSpec = tween(220),
        label = "topBarHideAlpha",
    )

    AppTopBarScaffold(
        collapseEnabled = false,
        topBarStartInset = navStart,
        topScrimEnabled = homeLayout != HomeSettings.HomeLayout.Horizontal,
        containerColor = backdropContainer,
        titleContent = {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = topBarHideOffset)
                    .graphicsLayer { alpha = topBarHideAlpha },
            ) {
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
                        .clickable(enabled = barsVisible) {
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
                        text = if (activeCombined != null && !currentSource?.name.isNullOrEmpty()) {
                            (if (currentSource?.key?.startsWith("js_") == true) "JS · " else "PY · ") +
                                currentSource?.name.orEmpty()
                        } else {
                            currentSource?.name?.takeIf { it.isNotEmpty() }
                                ?: stringResource(R.string.home_subscription_source)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).widthIn(max = 150.dp),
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
                    .offset(y = topBarHideOffset)
                    .graphicsLayer { alpha = topBarHideAlpha }
                    .height(topButtonDp)
                    .glassTopBarSurface(ContinuousCapsule, MaterialTheme.colorScheme.surfaceBright),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(topButtonDp),
                    contentAlignment = Alignment.Center,
                ) {
                    var menuExpanded by remember { mutableStateOf(false) }
                    var showCardStyleSheet by remember { mutableStateOf(false) }
                    var showCategoryStyleSheet by remember { mutableStateOf(false) }
                    var showPosterFxSheet by remember { mutableStateOf(false) }
                    var posterFxEntranceOnly by remember { mutableStateOf(false) }
                    var posterFxReturnEdit by remember { mutableStateOf(false) }
                    var menuPage by remember { mutableStateOf(HomeMenuPage.Main) }
                    // 编辑布局浮窗内状态：进子页时载入，保存才落盘
                    var editSections by remember {
                        mutableStateOf<List<HomeSettings.HomeLayoutSection>>(emptyList())
                    }
                    var renamingId by remember { mutableStateOf<String?>(null) }
                    var renameText by remember { mutableStateOf("") }
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = "更多",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = barsVisible) {
                                menuPage = HomeMenuPage.Main
                                menuExpanded = true
                            }
                            .padding(4.dp)
                            .size(22.dp),
                    )
                    // … 小浮窗多级子菜单（照模板）：主菜单/首页显示/轮播设置/
                    // 编辑布局在浮窗内展开，← 回上一级；卡片选择/全部分类/
                    // 海报与动效改底部大弹层大图（照截图），不跳整页设置。
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = RoundedCornerShape(20.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        shadowElevation = 6.dp,
                    ) {
                        val showHistory by HomeSettings.showWatchHistoryFlow
                            .collectAsStateWithLifecycle()
                        val showFilter by HomeSettings.showFilterButtonFlow
                            .collectAsStateWithLifecycle()
                        val ratingHidden by HomeSettings.ratingBadgeHiddenFlow
                            .collectAsStateWithLifecycle()
                        val categoryStyleNow by HomeSettings.categoryStyleFlow
                            .collectAsStateWithLifecycle()
                        val cardStyleNow by HomeSettings.cardViewStyleFlow
                            .collectAsStateWithLifecycle()
                        val customCardNow by HomeSettings.customCardFlow
                            .collectAsStateWithLifecycle()
                        val immersiveNow by HomeSettings.immersiveHeroFlow
                            .collectAsStateWithLifecycle()
                        val heroSourceNow by HomeSettings.heroSourceFlow
                            .collectAsStateWithLifecycle()
                        val heroCountNow by HomeSettings.heroCountFlow
                            .collectAsStateWithLifecycle()
                        val heroIntervalNow by HomeSettings.heroIntervalSecFlow
                            .collectAsStateWithLifecycle()
                        // 评分展示计数口径：7 个评分来源（分级单独一项不计入），
                        // 默认全开显示「7项」，与模板一致
                        val ratingEnabledCount = HomeSettings.RatingBadgeKind.entries
                            .count {
                                it != HomeSettings.RatingBadgeKind.Age &&
                                    it !in ratingHidden
                            }
                        val heroSourceName = layoutSections
                            .firstOrNull { it.id == heroSourceNow }?.name
                            ?: if (heroSourceNow == "rec") "推荐" else heroSourceNow

                        Column(
                            modifier = Modifier
                                .width(
                                    if (menuPage == HomeMenuPage.Main) {
                                        224.dp
                                    } else {
                                        304.dp
                                    },
                                )
                                .heightIn(max = 560.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            when (menuPage) {
                                HomeMenuPage.Main -> {
                                    // 竖排网格不读编辑布局/轮播，隐藏不留假入口
                                    if (homeLayout ==
                                        HomeSettings.HomeLayout.Horizontal
                                    ) {
                                        HomeTopMenuItem(
                                            iconRes = R.drawable.ic_edit,
                                            label = "编辑布局",
                                            showArrow = false,
                                        ) {
                                            editSections =
                                                HomeSettings.homeLayoutSections(
                                                    layoutSourceKey,
                                                    layoutDefaults,
                                                )
                                            menuPage = HomeMenuPage.EditLayout
                                        }
                                    }
                                    HomeTopMenuItem(
                                        iconRes = R.drawable.ic_tab_home,
                                        label = "首页显示",
                                        showArrow = true,
                                    ) { menuPage = HomeMenuPage.Display }
                                    HomeTopMenuItem(
                                        iconRes = R.drawable.ic_config_poster_style,
                                        label = "海报与动效",
                                        showArrow = true,
                                    ) {
                                        menuExpanded = false
                                        posterFxEntranceOnly = false
                                        posterFxReturnEdit = false
                                        showPosterFxSheet = true
                                    }
                                    if (homeLayout ==
                                        HomeSettings.HomeLayout.Horizontal
                                    ) {
                                        HomeTopMenuItem(
                                            iconRes =
                                                R.drawable.ic_layout_horizontal,
                                            label = "轮播设置",
                                            showArrow = true,
                                        ) { menuPage = HomeMenuPage.Carousel }
                                    }
                                }
                                HomeMenuPage.Display -> {
                                    HomeMenuHeader("首页显示") {
                                        menuPage = HomeMenuPage.Main
                                    }
                                    HomeMenuValueRow(
                                        label = "卡片选择",
                                        value = if (customCardNow) {
                                            cardViewStyleLabel(cardStyleNow)
                                        } else {
                                            "默认"
                                        },
                                    ) { menuExpanded = false; showCardStyleSheet = true }
                                    HomeMenuValueRow(
                                        label = "分类设置",
                                        value = homeCategoryStyleLabel(
                                            categoryStyleNow,
                                        ),
                                    ) { menuExpanded = false; showCategoryStyleSheet = true }
                                    HomeMenuValueRow(
                                        label = "评分展示",
                                        value = "${ratingEnabledCount}项",
                                    ) { menuPage = HomeMenuPage.Rating }
                                    HomeMenuSwitchRow(
                                        label = "显示观看历史",
                                        checked = showHistory,
                                    ) { HomeSettings.showWatchHistory = it }
                                    HomeMenuSwitchRow(
                                        label = "显示筛选按钮",
                                        checked = showFilter,
                                    ) { HomeSettings.showFilterButton = it }
                                }
                                HomeMenuPage.Rating -> {
                                    HomeMenuHeader("评分展示") {
                                        menuPage = HomeMenuPage.Display
                                    }
                                    HomeSettings.RatingBadgeKind.entries
                                        .forEach { kind ->
                                            HomeMenuSwitchRow(
                                                label = kind.label,
                                                checked = kind !in ratingHidden,
                                            ) {
                                                HomeSettings.toggleRatingBadge(kind)
                                            }
                                        }
                                    Text(
                                        text = "大小与排序在设置 → 分级与徽章里调",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            horizontal = 12.dp,
                                            vertical = 8.dp,
                                        ),
                                    )
                                }
                                HomeMenuPage.Carousel -> {
                                    HomeMenuHeader("轮播设置") {
                                        menuPage = HomeMenuPage.Main
                                    }
                                    HomeMenuSwitchRow(
                                        label = "显示轮播海报",
                                        checked = immersiveNow,
                                    ) { HomeSettings.immersiveHero = it }
                                    HomeMenuValueRow(
                                        label = "轮播列表",
                                        value = heroSourceName,
                                    ) { menuPage = HomeMenuPage.HeroSource }
                                    HomeMenuValueRow(
                                        label = "轮播张数",
                                        value = "${heroCountNow}张",
                                    ) { menuPage = HomeMenuPage.HeroCount }
                                    HomeMenuValueRow(
                                        label = "自动轮播间隔",
                                        value = if (heroIntervalNow == 0) {
                                            "关闭"
                                        } else {
                                            "${heroIntervalNow}秒"
                                        },
                                    ) { menuPage = HomeMenuPage.HeroInterval }
                                }
                                HomeMenuPage.HeroSource -> {
                                    HomeMenuHeader("轮播列表") {
                                        menuPage = HomeMenuPage.Carousel
                                    }
                                    // 全部分类是分类入口不是影片，不作来源
                                    layoutSections.filter { it.id != "cats" }
                                        .forEach { section ->
                                            HomeMenuRadioRow(
                                                label = section.name
                                                    .ifBlank { "未命名" } +
                                                    if (section.hidden) {
                                                        "（已隐藏）"
                                                    } else {
                                                        ""
                                                    },
                                                selected = heroSourceNow == section.id,
                                            ) {
                                                HomeSettings.heroSource = section.id
                                            }
                                        }
                                    Text(
                                        text = "所选来源暂无数据时自动回退推荐",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            horizontal = 12.dp,
                                            vertical = 8.dp,
                                        ),
                                    )
                                }
                                HomeMenuPage.HeroCount -> {
                                    HomeMenuHeader("轮播张数") {
                                        menuPage = HomeMenuPage.Carousel
                                    }
                                    (3..12).forEach { count ->
                                        HomeMenuRadioRow(
                                            label = "${count}张",
                                            selected = heroCountNow == count,
                                        ) { HomeSettings.heroCount = count }
                                    }
                                }
                                HomeMenuPage.HeroInterval -> {
                                    HomeMenuHeader("自动轮播间隔") {
                                        menuPage = HomeMenuPage.Carousel
                                    }
                                    listOf(
                                        0 to "关闭",
                                        3 to "3秒",
                                        5 to "5秒",
                                        8 to "8秒",
                                        10 to "10秒",
                                    ).forEach { (seconds, label) ->
                                        HomeMenuRadioRow(
                                            label = label,
                                            selected = heroIntervalNow == seconds,
                                        ) {
                                            HomeSettings.heroIntervalSec = seconds
                                        }
                                    }
                                }
                                HomeMenuPage.EditLayout -> {
                                    HomeMenuHeader("编辑布局") {
                                        menuPage = HomeMenuPage.Main
                                    }
                                    Text(
                                        text = "点栏目名改名，拖动右侧手柄排序。恢复默认后添加栏目拆开间隔排",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme
                                            .onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            horizontal = 12.dp,
                                            vertical = 10.dp,
                                        ),
                                    )
                                    HomeEditLayoutMenuContent(
                                        sections = editSections,
                                        onSectionsChange = { editSections = it },
                                        onRename = { section ->
                                            renamingId = section.id
                                            renameText = section.name
                                        },
                                        onEntrance = {
                                            menuExpanded = false
                                            posterFxEntranceOnly = true
                                            posterFxReturnEdit = true
                                            showPosterFxSheet = true
                                        },
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 12.dp),
                                        horizontalArrangement =
                                            Arrangement.SpaceBetween,
                                        verticalAlignment =
                                            Alignment.CenterVertically,
                                    ) {
                                        TextButton(
                                            onClick = {
                                                editSections = layoutDefaults
                                                    .map { (id, name) ->
                                                        HomeSettings
                                                            .HomeLayoutSection(
                                                                id = id,
                                                                name = name,
                                                                hidden = id in
                                                                    HomeSettings
                                                                        .defaultHiddenSectionIds,
                                                            )
                                                    }
                                            },
                                        ) { Text(text = "恢复默认") }
                                        TextButton(
                                            onClick = {
                                                HomeSettings.saveHomeLayoutSections(
                                                    layoutSourceKey,
                                                    editSections,
                                                )
                                                menuExpanded = false
                                            },
                                        ) {
                                            Text(
                                                text = "保存",
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        val renaming = editSections
                            .firstOrNull { it.id == renamingId }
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
                                                editSections = editSections.map {
                                                    if (it.id == renaming.id) {
                                                        it.copy(name = name)
                                                    } else {
                                                        it
                                                    }
                                                }
                                            }
                                            renamingId = null
                                        },
                                    ) { Text(text = "确定") }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = { renamingId = null },
                                    ) { Text(text = "取消") }
                                },
                            )
                        }
                    }
                    // 卡片选择/全部分类：底部大弹层上拉（照截图大图预览），
                    // 不再用小浮窗三级单选页
                    if (showCardStyleSheet) {
                        CardViewStylePickerSheet(onDismiss = { showCardStyleSheet = false })
                    }
                    if (showCategoryStyleSheet) {
                        CategoryStylePickerSheet(
                            onDismiss = { showCategoryStyleSheet = false },
                        )
                    }
                    // 海报与动效：底部大弹层大图（入场特效照模板内页，
                    // 编辑布局「动效」直达入场页，关弹层回编辑布局浮窗）
                    if (showPosterFxSheet) {
                        PosterFxSheet(
                            entranceOnly = posterFxEntranceOnly,
                            onDismiss = {
                                showPosterFxSheet = false
                                if (posterFxReturnEdit) {
                                    posterFxReturnEdit = false
                                    menuPage = HomeMenuPage.EditLayout
                                    menuExpanded = true
                                }
                            },
                        )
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
                // 加载中不留纯黑屏：转圈+文字，最多 15 秒必出内容或失败态
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        ContainedLoadingIndicator(Modifier.size(64.dp))
                        Spacer(Modifier.size(14.dp))
                        Text(
                            text = "正在加载首页…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                            // 已添加接口但配置还没进来时别再说尚未配置，误导人
                            text = stringResource(
                                if (subscribeItems.isEmpty()) R.string.home_no_source
                                else R.string.home_source_not_loaded
                            ),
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
                // 栏目之间距离拉远，呼吸感强一点不挤
                verticalArrangement = Arrangement.spacedBy(10.dp),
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
                // 观看历史栏目（…菜单→首页显示开关，默认显示；
                // 无历史/无痕不渲染不留洞，点卡进详情续看）
                item(key = "watch_history") {
                    HomeWatchHistorySection(
                        modifier = Modifier.padding(start = navStart),
                        onOpenAll = onOpenRecords,
                    )
                }
                // 编辑布局：全部分区按保存的顺序/改名/显隐渲染
                items(
                    // 全部分类自动模式：已有导航大卡栏目（播出平台/榜单/厂牌等）
                    // 显示时隐藏全部分类，避免入口重复（照模板说明真生效）
                    layoutSections.filter { section ->
                        !section.hidden && !(
                            section.id == "cats" &&
                                categoryStyle == HomeSettings.CategoryStyle.Auto &&
                                layoutSections.any {
                                    !it.hidden && it.id in setOf(
                                        HomeSettings.HomeExtraSection.Platform.key,
                                        HomeSettings.HomeExtraSection.Hot.key,
                                        HomeSettings.HomeExtraSection.Studio.key,
                                        HomeSettings.HomeExtraSection.PlatformHot.key,
                                    )
                                }
                            )
                    },
                    key = { it.id },
                ) { section ->
                    when (section.id) {
                        "cats" -> ProvideTmdbPosterLookup(vm) {
                            HomeCategoryChips(
                                title = section.name,
                                sorts = sorts,
                                style = categoryStyle,
                                sizeScale = (sectionCardSizes[
                                    HomeSettings.SectionSizeTarget.Cats
                                ] ?: HomeSettings.CardSize.Standard).scale,
                                postersOf = { sort ->
                                    partitions.firstOrNull { it.sort.id == sort.id }
                                        ?.videos.orEmpty()
                                },
                                onOpenSort = { sort ->
                                    PartitionListActivity.startForPartition(context, sort)
                                },
                                onBrowse = { showBrowseSheet = true },
                                musicStyle = musicHome,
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
                                        sectionId = section.id,
                                        viewStyle = section.viewStyle,
                                        showTitle = section.showTitle,
                                        showYear = section.showYear,
                                        sizeScale = section.cardSize.scale,
                                        state = rec.state,
                                        videos = if (recHeroDrop > 0) {
                                            rec.videos.filterNot {
                                                (it.name.orEmpty() + "|" + it.year + "|" +
                                                    it.pic.orEmpty()) in heroVideoKeys
                                            }
                                        } else {
                                            rec.videos
                                        },
                                        onLoadMore = {},
                                        onCardClick = { video ->
                                            handleCardClick(vm, video, context)
                                        },
                                        onCardLongClick = { video -> vodMenu.show(video) },
                                        musicStyle = musicHome,
                                        onOpenAll = {
                                            PartitionListActivity.startForSearch(
                                                context,
                                                rec.videos,
                                                section.name,
                                            )
                                        },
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
                        HomeSettings.SECTION_TMDB_TV_HOT,
                        HomeSettings.SECTION_TMDB_MOVIE_HOT,
                        HomeSettings.SECTION_TMDB_ANIME,
                        HomeSettings.SECTION_TMDB_VARIETY,
                        HomeSettings.SECTION_TMDB_MOVIE_FILTER,
                        HomeSettings.SECTION_TMDB_TV_FILTER,
                        HomeSettings.SECTION_TMDB_ANIME_FILTER,
                        HomeSettings.SECTION_TMDB_MOVIE_CHART,
                        HomeSettings.SECTION_TMDB_TV_CHART,
                        -> ProvideTmdbPosterLookup(vm) {
                            // TMDB 真数据栏目：横滑海报卡静止显示，点片聚合搜索；
                            // 无 key/无数据静默隐藏不留洞；栏目风格同样生效
                            TmdbChartHomeSection(
                                sectionId = section.id,
                                title = section.name,
                                viewStyle = section.viewStyle,
                                showTitle = section.showTitle,
                                showYear = section.showYear,
                                sizeScale = section.cardSize.scale,
                                onOpenList = onOpenTmdbList,
                                onFilmClick = { hit ->
                                    context.jumpToSearch(hit.title)
                                },
                                modifier = Modifier.padding(start = navStart),
                            )
                        }
                        else -> {
                            val partition = partitions.firstOrNull {
                                homeSortSectionId(it.sort) == section.id
                            }
                            if (partition != null) {
                                ProvideTmdbPosterLookup(vm) {
                                    PartitionSection(
                                        title = section.name,
                                        sectionId = section.id,
                                        viewStyle = section.viewStyle,
                                        showTitle = section.showTitle,
                                        showYear = section.showYear,
                                        sizeScale = section.cardSize.scale,
                                        state = partition.state,
                                        errorMsg = partition.errorMsg,
                                        // 该分区喂大海报时跳过已上墙张数防重复
                                        videos = if (immersiveHero &&
                                            heroSource == section.id
                                        ) {
                                            partition.videos.filterNot {
                                                (it.name.orEmpty() + "|" + it.year + "|" +
                                                    it.pic.orEmpty()) in heroVideoKeys
                                            }
                                        } else {
                                            partition.videos
                                        },
                                        onLoadMore = { vm.loadMorePartition(partition) },
                                        onCardClick = { video ->
                                            handleCardClick(vm, video, context)
                                        },
                                        onCardLongClick = { video -> vodMenu.show(video) },
                                        musicStyle = musicHome,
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

    if (showBrowseSheet) {
        HomeBrowseSheet(
            onDismiss = { showBrowseSheet = false },
            onOpenList = { request ->
                showBrowseSheet = false
                onOpenTmdbList(request)
            },
        )
    }

    if (showSourceSheet) {
        // 资源切换（照模板）：标题资源切换、右上管理，站点/接口/Emby
        // 三段，搜索框，小字「自定义站源 · N 个站点」，下面两列网格
        // 胶囊「PY · 名字」，当前选中粉底打勾。切换就是换 PY 线路。
        AVBoxBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            modifier = Modifier.heightIn(max = (screenHeightDp * 0.9f).dp),
            title = stringResource(R.string.home_resource_switch),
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
            val listState = rememberLazyListState()
            val selectedRow = filtered.chunked(2)
                .indexOfFirst { row -> row.any { it.key == currentSource?.key } }
            LaunchedEffect(query.isEmpty()) {
                if (query.isEmpty() && selectedRow > 0) listState.scrollToItem(selectedRow)
            }
            fun switchSubscribe(item: SubscribeSource) {
                if (vm.isSubscribeDisabled(item)) {
                    Toast.makeText(context, R.string.toast_source_auto_disabled, Toast.LENGTH_LONG).show()
                } else {
                    dismissAnimated()
                    vm.switchSubscribe(item)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = stringResource(R.string.home_manage),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        .clickable {
                            dismissAnimated()
                            ConfigManageActivity.start(context)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            var sourceTab by remember { mutableStateOf(0) }
            CapsuleSegmentedButton(
                options = listOf(
                    SegmentOption(label = stringResource(R.string.home_tab_site), value = 0),
                    SegmentOption(label = stringResource(R.string.home_tab_interface), value = 1),
                    SegmentOption(label = "Emby", value = 2),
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
            when (sourceTab) {
                2 -> {
                    // 没有 Emby 功能就不造假入口，如实写暂无。
                    Text(
                        text = "暂无 Emby 服务器",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    )
                }
                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 16.dp),
                    ) {
                        SettingsGroup(
                            title = null,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp),
                        ) {
                            subscribes.forEachIndexed { index, item ->
                                SettingsCard(
                                    position = when {
                                        subscribes.size == 1 -> SettingsCardPosition.SINGLE
                                        index == 0 -> SettingsCardPosition.FIRST
                                        index == subscribes.lastIndex -> SettingsCardPosition.LAST
                                        else -> SettingsCardPosition.MIDDLE
                                    },
                                    color = MaterialTheme.colorScheme.surfaceBright,
                                ) {
                                    SettingsOptionRow(
                                        title = item.name.ifEmpty { item.url },
                                        selected = index == activeSubscribeIndex,
                                        onClick = { switchSubscribe(item) },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        val searchSources by SearchSourcesState.state.collectAsStateWithLifecycle()
                        SearchSitesSection(
                            sources = searchSources.sources,
                            selected = searchSources.pickedKeys,
                            onApplySelection = { SearchSourcesState.applySelection(it) },
                        )
                    }
                }
                else -> {
                    SearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = { keyboard?.hide() },
                        hint = stringResource(R.string.home_site_search_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                    Text(
                        text = if (activeCombined != null) {
                            stringResource(R.string.home_custom_source_sites, sources.size)
                        } else {
                            (subscribes.getOrNull(activeSubscribeIndex)?.name.orEmpty()) +
                                " · " + sources.size + " 个站点"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    )
                    if (filtered.isEmpty()) {
                        LoadStateBox(
                            state = LoadState.Empty,
                            emptyText = stringResource(
                                if (query.isEmpty()) R.string.config_empty_subscribe
                                else R.string.home_site_search_empty,
                            ),
                            errorText = "",
                            retryText = "",
                            emptyIconRes = R.drawable.ic_empty_record,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                        )
                    }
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
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filtered.chunked(2)) { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { bean ->
                                    val selected = bean.key == currentSource?.key
                                    val isJs = bean.key?.startsWith("js_") == true
                                    val label = when {
                                        activeCombined != null && isJs ->
                                            "JS · " + (bean.name ?: bean.key.orEmpty())
                                        activeCombined != null ->
                                            "PY · " + (bean.name ?: bean.key.orEmpty())
                                        else -> bean.name ?: bean.key.orEmpty()
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f)
                                            .clip(RoundedCornerShape(28.dp))
                                            .clickable {
                                                if (!selected) vm.switchSource(bean)
                                                dismissAnimated()
                                            },
                                        shape = RoundedCornerShape(28.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceBright
                                        },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = 12.dp,
                                                vertical = 12.dp,
                                            ),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier.size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        MaterialTheme.colorScheme.primary
                                                            .copy(alpha = 0.55f),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = when {
                                                        activeCombined != null && isJs -> "J"
                                                        activeCombined != null -> "P"
                                                        else -> label.firstOrNull()
                                                            ?.toString() ?: "?"
                                                    },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (selected) {
                                                Text(
                                                    text = "✓",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme
                                                        .onPrimaryContainer,
                                                )
                                            }
                                        }
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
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

/** … 小浮窗子页：← 标题，点返回上一级（浮窗内展开，不跳整页）。 */
@Composable
private fun HomeMenuHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onBack() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "←",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** … 小浮窗子页行：左标签 + 右侧当前值 + ›，点进三级选择页。 */
@Composable
private fun HomeMenuValueRow(label: String, value: String, onClick: () -> Unit) {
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
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 120.dp),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** … 小浮窗开关行：点行或开关都切换，立即生效。 */
@Composable
private fun HomeMenuSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** … 小浮窗单选行：选中打勾，点选立即生效不关浮窗。 */
@Composable
private fun HomeMenuRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Text(
                    text = "✓",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 全部分类样式显示名（浮窗分类设置用，与设置页 8 种样式同一枚举）。 */
private fun homeCategoryStyleLabel(style: HomeSettings.CategoryStyle): String =
    when (style) {
        HomeSettings.CategoryStyle.Auto -> "自动"
        HomeSettings.CategoryStyle.SlantGallery -> "斜影画廊"
        HomeSettings.CategoryStyle.MidnightLibrary -> "午夜片库"
        HomeSettings.CategoryStyle.SlantDuo -> "斜切双封"
        HomeSettings.CategoryStyle.StepAlbum -> "阶梯画册"
        HomeSettings.CategoryStyle.GlassCapsule -> "玻璃胶囊"
        HomeSettings.CategoryStyle.BigPoster -> "大海报"
        HomeSettings.CategoryStyle.RoundGrid -> "圆形网格"
    }

/**
 * 「编辑布局」浮窗子页栏目行：栏目名（点改名）+ 动效 + 隐藏/显示 + 拖动手柄。
 * 栏目多时由外层浮窗 Column 滚动，高度克制不占满屏；长按手柄上下拖动排序，
 * 跨行即时换位，保存才落盘（恢复默认同理）。
 * 栏目单独换风格仍在设置 → 首页与展示 → 首页栏目（› 选择视图），浮窗行不重复放。
 */
@Composable
private fun HomeEditLayoutMenuContent(
    sections: List<HomeSettings.HomeLayoutSection>,
    onSectionsChange: (List<HomeSettings.HomeLayoutSection>) -> Unit,
    onRename: (HomeSettings.HomeLayoutSection) -> Unit,
    onEntrance: () -> Unit,
) {
    val currentSections by rememberUpdatedState(sections)
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableStateOf(0f) }
    // 编辑布局宽松一点：行高与行距加大，呼吸感强，不挤
    val rowHeight = 64.dp
    val spacing = 12.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val rowStepPx = with(density) { (rowHeight + spacing).toPx() }
    val currentRowStepPx by rememberUpdatedState(rowStepPx)

    Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
        sections.forEachIndexed { index, section ->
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
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceBright)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (section.hidden) 0.5f else 1f)
                        .clickable { onRename(section) }
                        .padding(vertical = 10.dp),
                ) {
                    Text(
                        text = section.name.ifBlank { "未命名" } + " ✎",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onEntrance() }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "动效",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable {
                            onSectionsChange(
                                sections.map {
                                    if (it.id == section.id) {
                                        it.copy(hidden = !it.hidden)
                                    } else {
                                        it
                                    }
                                },
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (section.hidden) "显示" else "隐藏",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (section.hidden) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                // 右侧拖动手柄：长按后上下拖动排序
                Box(
                    modifier = Modifier
                        .size(36.dp)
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
                                            (dragOffsetY / currentRowStepPx)
                                                .roundToInt()
                                        val target = (currentIndex + rowDelta)
                                            .coerceIn(
                                                0,
                                                currentSections.lastIndex,
                                            )
                                        if (target != currentIndex) {
                                            onSectionsChange(
                                                currentSections
                                                    .toMutableList()
                                                    .apply {
                                                        add(
                                                            target,
                                                            removeAt(currentIndex),
                                                        )
                                                    },
                                            )
                                            dragOffsetY -=
                                                (target - currentIndex) *
                                                    currentRowStepPx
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


/**
 * 首页历史观看栏目（照模板）：横版 16:9 小卡横滑，卡上左上源名、右上集数
 * （当前/总集数）、右下进度百分比、底部细进度条，片名在卡下方一行。
 * 与记录页同一数据源；进度百分比取 PlaybackProgress 真字段、总集数取
 * EpisodeTotals/note 解析，查不到不造假（无百分比不显示、进度条退集数比例）。
 * 开关与…浮窗/设置同源，关掉/无痕/无历史整栏不渲染。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun HomeWatchHistorySection(
    modifier: Modifier = Modifier,
    onOpenAll: () -> Unit = {},
) {
    val showHistory by HomeSettings.showWatchHistoryFlow
        .collectAsStateWithLifecycle()
    if (!showHistory || HistoryHelper.isIncognito()) return
    val context = LocalContext.current
    val historyFlow = remember {
        AppBootstrap.subscriptionCid.flatMapLatest { cid ->
            AppGraph.historyRepository.observeVodRecords(
                cid,
                HistoryHelper.getHisNum(
                    com.github.avbox.osc.util.SearchSettingsState
                        .config.historyNumIndex,
                ),
            )
        }
    }
    val items by historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    if (items.isEmpty()) return
    val percents by PlaybackProgress.percents.collectAsStateWithLifecycle()
    val episodeTotals = remember(items) { EpisodeTotals.snapshot() }
    // 卡宽约屏宽 42%（缩小一点，照模板布局）
    val cardWidth = (LocalConfiguration.current.screenWidthDp * 0.42f).dp
    Column(modifier = modifier.padding(vertical = 14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "历史观看",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenAll() },
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "历史观看",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(24.dp)
                    .clickable { onOpenAll() },
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items.take(20), key = { (it.sourceKey ?: "") + "|" + (it.id ?: "") }) { item ->
                val key = (item.sourceKey ?: "") + "|" + (item.id ?: "")
                val percent = percents[key]?.takeIf { it in 0..100 }
                val numbered = item.playNote.isEmpty() ||
                    EpisodeTotals.isNumberedEpisode(item.playNote)
                val total = if (numbered) {
                    episodeTotals[key]
                        ?: Regex("(\\d+)\\s*[集期]").find(item.note.orEmpty())
                            ?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..1000 }
                        ?: Regex("(\\d+)\\s*[集期]").find(item.state.orEmpty())
                            ?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 2..1000 }
                } else {
                    null
                }
                val current = (item.playIndex + 1).coerceAtLeast(1)
                val episodeText = when {
                    total != null -> "${current.coerceIn(1, total)}/$total"
                    numbered && current > 1 -> "第${current}集"
                    item.playNote.isNotEmpty() -> item.playNote
                    else -> ""
                }
                val sourceText = item.sourceName.ifEmpty {
                    item.sourceKey?.let { ApiConfig.get().getSource(it)?.name }.orEmpty()
                }
                val barFraction = percent?.let { it / 100f }
                    ?: total?.let { current.coerceIn(1, it).toFloat() / it }
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .clickable {
                            context.jumpToDetail(
                                item.id,
                                item.sourceKey,
                                item.name,
                                item.pic,
                            )
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        if (!item.pic.isNullOrBlank()) {
                            AsyncImage(
                                model = item.pic,
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                colorFilter = PosterVividFilter,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        // 上下轻渐变保证角标小字可读
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.45f),
                                            Color.Transparent,
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.45f),
                                        ),
                                    ),
                                ),
                        )
                        if (sourceText.isNotEmpty()) {
                            Text(
                                text = "◎ $sourceText",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 8.dp, top = 6.dp, end = 44.dp),
                            )
                        }
                        if (episodeText.isNotEmpty()) {
                            Text(
                                text = episodeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 8.dp, top = 6.dp),
                            )
                        }
                        if (percent != null) {
                            Text(
                                text = "$percent%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 8.dp, bottom = 8.dp),
                            )
                        }
                        if (barFraction != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.35f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(barFraction.coerceIn(0f, 1f))
                                        .fillMaxSize()
                                        .background(Color.White),
                                )
                            }
                        }
                    }
                    Text(
                        text = item.name.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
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

/**
 * 视图样式卡宽倍率（相对竖向基准宽）：横向/双排约 2 倍、宽幕约 2.7 倍大图横滑。
 * 首页分区与 TMDB 栏目共用，保证六类（横向/竖向/宽幕/手记/拱窗/双排）真不同。
 */
internal fun homeCardStyleWidthFactor(
    style: HomeSettings.CardViewStyle,
): Float = when (style) {
    HomeSettings.CardViewStyle.Horizontal,
    HomeSettings.CardViewStyle.DoubleStill,
    HomeSettings.CardViewStyle.CurtainCinema,
    HomeSettings.CardViewStyle.DualScreen,
    HomeSettings.CardViewStyle.Summary,
    HomeSettings.CardViewStyle.SlantDuo -> 2f
    HomeSettings.CardViewStyle.BigHorizontal,
    HomeSettings.CardViewStyle.SideInfo,
    HomeSettings.CardViewStyle.TicketStub -> 2.2f
    HomeSettings.CardViewStyle.SquareGrid,
    HomeSettings.CardViewStyle.Gallery3D,
    HomeSettings.CardViewStyle.FanShadow,
    HomeSettings.CardViewStyle.VinylRecord,
    HomeSettings.CardViewStyle.ComicPanels,
    HomeSettings.CardViewStyle.HardcoverAlbum,
    HomeSettings.CardViewStyle.ArcShelf -> 1.1f
    HomeSettings.CardViewStyle.CorridorMirror -> 1.3f
    HomeSettings.CardViewStyle.RetroTv,
    HomeSettings.CardViewStyle.CloseUp -> 1.4f
    HomeSettings.CardViewStyle.Wide,
    HomeSettings.CardViewStyle.ParallaxWide -> 2.7f
    else -> 1f
}

@Composable
private fun PartitionSection(
    title: String,
    // 分区稳定 id（编辑布局 section.id）
    sectionId: String = "",
    // 栏目独立风格：viewStyle null 跟随全局；showTitle/showYear 控标题/年份；
    // sizeScale 相对全局卡宽缩放（小 0.85/中 1/大 1.2）
    viewStyle: HomeSettings.CardViewStyle? = null,
    showTitle: Boolean = true,
    showYear: Boolean = true,
    sizeScale: Float = 1f,
    state: HomeViewModel.PartitionState,
    errorMsg: String? = null,
    videos: List<Movie.Video>,
    onLoadMore: () -> Unit,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    // 音乐源分区：歌手大卡横滑 + 更多列表行（照截图），影视分区不受影响
    musicStyle: Boolean = false,
    cardWidth: Dp = 110.dp,
    modifier: Modifier = Modifier,
) {
    val customCard by HomeSettings.customCardFlow.collectAsStateWithLifecycle()
    val cardSize by HomeSettings.cardSizeFlow.collectAsStateWithLifecycle()
    val globalViewStyle by HomeSettings.cardViewStyleFlow.collectAsStateWithLifecycle()
    // 栏目独立风格优先于全局；栏目设了风格即使全局自定义关也真渲染该风格
    // （VodCard forceCustom + previewViewStyle，与设置页预览同一通道）
    val effectiveStyle = viewStyle ?: globalViewStyle
    val forceCustom = customCard || viewStyle != null
    // 大小档位定基准宽，视图样式定宽倍率，栏目大小再相对缩放
    val effectiveCardWidth = if (!forceCustom) {
        cardWidth * sizeScale
    } else {
        val baseWidth = when (cardSize) {
            HomeSettings.CardSize.Small -> 92.dp
            HomeSettings.CardSize.Standard -> 110.dp
            HomeSettings.CardSize.Large -> 132.dp
        }
        baseWidth * homeCardStyleWidthFactor(effectiveStyle) * sizeScale
    }
    val visibleVideos = remember(videos) { videos.filterNot { isJunkHomeVideo(it) } }
    Column(modifier = modifier.padding(vertical = 14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onOpenAll != null) {
                            Modifier.clickable { onOpenAll() }
                        } else {
                            Modifier
                        },
                    ),
            )
            // 栏目标题右侧统一简单 › 箭头（与全部分类/历史/TMDB 栏目一致，
            // 不再用「全部 ›」胶囊）；点标题/箭头行为不变。
            if (onOpenAll != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable { onOpenAll() },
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

            HomeViewModel.PartitionState.Ready -> if (musicStyle) {
                MusicPartitionBody(
                    title = title,
                    videos = visibleVideos,
                    onLoadMore = onLoadMore,
                    onCardClick = onCardClick,
                    onCardLongClick = onCardLongClick,
                    onOpenAll = onOpenAll,
                )
            } else LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(visibleVideos) { _, video ->
                    // 首页滑动零卡片动效：推荐/源站分区一律静止显示；
                    // 海报入场特效只在点进列表页后播放。
                    val cardModifier = Modifier.width(effectiveCardWidth)
                    if (forceCustom) {
                        VodCard(
                            // 隐藏标题/年份走展示副本，点击仍用原片进详情
                            video = video.displayCopy(showTitle, showYear),
                            onClick = { onCardClick(video) },
                            onLongClick = { onCardLongClick(video) },
                            modifier = cardModifier,
                            style = VodCardStyle.Stacked,
                            forceCustom = true,
                            previewViewStyle = effectiveStyle,
                        )
                    } else {
                        // 全局自定义关且栏目没设风格：与此前完全一致的默认卡
                        VodCard(
                            video = video.displayCopy(showTitle, showYear),
                            onClick = { onCardClick(video) },
                            onLongClick = { onCardLongClick(video) },
                            modifier = cardModifier,
                            style = VodCardStyle.Stacked,
                        )
                    }
                }
                item(key = "more_$title") {
                    LaunchedEffect(visibleVideos.size) { onLoadMore() }
                }
            }
        }
    }
}

/**
 * 音乐分区（照截图）：前排歌手大卡横滑（深红棕大圆角卡、照片居中、左下箭头、名字在卡下），
 * 后面「更多+分类名」列表行（小圆角图 + 名字 + 右箭头圆钮）。
 * 数据与点击都走源站分区原路，不造假、不内置音乐源。
 */
@Composable
private fun MusicPartitionBody(
    title: String,
    videos: List<Movie.Video>,
    onLoadMore: () -> Unit,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (() -> Unit)?,
) {
    val bigCards = videos.take(8)
    val moreRows = videos.drop(8).take(12)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(bigCards) { _, video ->
            Column(
                modifier = Modifier
                    .width(168.dp)
                    .pointerInput(video) {
                        detectTapGestures(
                            onTap = { onCardClick(video) },
                            onLongPress = { onCardLongClick(video) },
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF6E3B44), Color(0xFF3B2329)),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!video.pic.isNullOrBlank()) {
                        AsyncImage(
                            model = video.pic,
                            contentDescription = video.name,
                            contentScale = ContentScale.Crop,
                            colorFilter = PosterVividFilter,
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = video.name ?: "",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
        }
        item(key = "music_more_$title") {
            LaunchedEffect(videos.size) { onLoadMore() }
        }
    }
    if (moreRows.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "更多$title",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onOpenAll != null) {
                            Modifier.clickable { onOpenAll() }
                        } else {
                            Modifier
                        },
                    ),
            )
            if (onOpenAll != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "更多$title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable { onOpenAll() },
                )
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            moreRows.forEach { video ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f),
                        )
                        .pointerInput(video) {
                            detectTapGestures(
                                onTap = { onCardClick(video) },
                                onLongPress = { onCardLongClick(video) },
                            )
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!video.pic.isNullOrBlank()) {
                            AsyncImage(
                                model = video.pic,
                                contentDescription = video.name,
                                contentScale = ContentScale.Crop,
                                colorFilter = PosterVividFilter,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Text(
                        text = video.name ?: "",
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.surfaceContainerHigh
                                    .copy(alpha = 0.8f),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 等比缩放容器：布局尺寸按 scale 补偿、绘制同步缩放，
 * 分类卡/胶囊没有尺寸参数时用它真放大缩小（不重叠不留洞）。
 */
@Composable
internal fun ScaledBox(
    scale: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (scale == 1f) {
        Box(modifier = modifier) { content() }
        return
    }
    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(
                    (placeable.width * scale).roundToInt(),
                    (placeable.height * scale).roundToInt(),
                ) {
                    placeable.place(0, 0)
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            },
    ) {
        content()
    }
}

/**
 * 全部分类 › 浏览内容弹层（照人家那种）：分类胶囊 + 榜单筛选胶囊，
 * 胶囊逐个淡入上浮入场；选好点「查看内容」进对应 TMDB 列表页
 * （列表页带海报入场特效），「返回」关弹层。
 */
@Composable
private fun HomeBrowseSheet(
    onDismiss: () -> Unit,
    onOpenList: (TmdbHomeListRequest) -> Unit,
) {
    val categories = remember {
        listOf(
            "热播剧集" to TmdbHomeListKind.TV_HOT,
            "热门电影" to TmdbHomeListKind.MOVIE_HOT,
            "热播综艺" to TmdbHomeListKind.VARIETY,
            "电影筛选" to TmdbHomeListKind.MOVIE_FILTER,
            "电视筛选" to TmdbHomeListKind.TV_FILTER,
            "动漫筛选" to TmdbHomeListKind.ANIME_FILTER,
            "电影榜单" to TmdbHomeListKind.MOVIE_CHART,
            "电视剧榜单" to TmdbHomeListKind.TV_CHART,
        )
    }
    var selected by remember { mutableStateOf(0) }
    // 榜单筛选：热门/高分，电影与电视剧榜单按此切换口径，其余分类保持自身口径
    var chartSort by remember { mutableStateOf(0) }
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        title = "浏览内容",
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            categories.chunked(4).forEachIndexed { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { colIndex, (label, _) ->
                        val index = rowIndex * 4 + colIndex
                        val progress by animateFloatAsState(
                            targetValue = if (entered) 1f else 0f,
                            animationSpec = tween(
                                durationMillis = 320,
                                delayMillis = index * 45,
                            ),
                            label = "browseChip$index",
                        )
                        val isSelected = selected == index
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .alpha(progress)
                                .offset(y = ((1f - progress) * 14).dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                )
                                .clickable { selected = index }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) {
                                    FontWeight.SemiBold
                                } else {
                                    FontWeight.Medium
                                },
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Text(
                text = "榜单筛选",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("热门", "高分").forEachIndexed { index, label ->
                    val isSelected = chartSort == index
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                            )
                            .clickable { chartSort = index }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onDismiss() }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "返回",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable {
                            val (label, kind) = categories[selected]
                            val finalKind = when {
                                kind == TmdbHomeListKind.MOVIE_CHART &&
                                    chartSort == 0 -> TmdbHomeListKind.MOVIE_HOT
                                kind == TmdbHomeListKind.TV_CHART &&
                                    chartSort == 0 -> TmdbHomeListKind.TV_HOT
                                kind == TmdbHomeListKind.MOVIE_HOT &&
                                    chartSort == 1 -> TmdbHomeListKind.MOVIE_CHART
                                kind == TmdbHomeListKind.TV_HOT &&
                                    chartSort == 1 -> TmdbHomeListKind.TV_CHART
                                else -> kind
                            }
                            onOpenList(
                                TmdbHomeListRequest(title = label, kind = finalKind),
                            )
                        }
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "查看内容",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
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
    onBrowse: () -> Unit = {},
    // 音乐分类：无大卡底、胶囊选中白底黑字（照截图）
    musicStyle: Boolean = false,
    modifier: Modifier = Modifier,
    // 分类平台与榜单大小：全部分类小 0.85/中 1/大 1.2
    sizeScale: Float = 1f,
) {
    if (sorts.isEmpty()) return
    // 全部分类整个塞进一张大卡：标题 + 横滑一行收纳，高度克制，
    // 不摊下来占太大地方（用户 2026-12-31 要求）
    Column(
        modifier = if (musicStyle) {
            modifier.padding(top = 12.dp, bottom = 8.dp)
        } else {
            modifier
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f))
                .padding(vertical = 12.dp)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (musicStyle && (title == "全部分类" || title == "分类")) {
                    "音乐分类"
                } else {
                    title
                },
                style = if (musicStyle) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.titleMedium
                },
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onBrowse() },
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(24.dp)
                    .clickable { onBrowse() },
            )
        }
        if (musicStyle) {
            // 音乐分类胶囊：第一个（下方第一个分区）白底黑字选中态，其余深色
            LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(sorts) { index, sort ->
                    val selected = index == 0
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .background(
                                if (selected) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                        .copy(alpha = 0.75f)
                                },
                            )
                            .clickable { onOpenSort(sort) }
                            .padding(horizontal = 20.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = sort.name ?: "",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (selected) {
                                Color.Black
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        } else when (style) {
            // 自动：保持原来的文字胶囊按钮
            HomeSettings.CategoryStyle.Auto -> LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sorts) { sort ->
                    ScaledBox(scale = sizeScale) {
                        HomeCapsule(
                            text = sort.name ?: "",
                            onClick = { onOpenSort(sort) },
                            contentPadding = PaddingValues(
                                horizontal = 14.dp,
                                vertical = 8.dp,
                            ),
                        )
                    }
                }
            }
            HomeSettings.CategoryStyle.GlassCapsule -> LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sorts) { sort ->
                    ScaledBox(scale = sizeScale * 0.92f) {
                        HomeCategoryGlassCapsule(
                            name = sort.name ?: "",
                            videos = postersOf(sort),
                            onClick = { onOpenSort(sort) },
                        )
                    }
                }
            }
            // 其余样式：一排海报拼贴卡，点卡进对应分类
            else -> LazyRow(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sorts) { sort ->
                    ScaledBox(scale = sizeScale * 0.92f) {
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
}

@Composable
private fun HomeCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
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
