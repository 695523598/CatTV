package com.github.avbox.osc.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.R
import com.github.avbox.osc.api.RatingLookup
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TMDB_SOURCE_KEY
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.TmdbImages
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val HERO_SPOTLIGHT_PAGES_PER_SET = 100_000

private const val HERO_SPOTLIGHT_HEIGHT_RATIO = 0.62f

internal val HeroSpotlightFadeStops = arrayOf(
    0.45f to 0f,
    0.55f to 0.22f,
    0.65f to 0.47f,
    0.75f to 0.70f,
    0.85f to 0.90f,
    0.93f to 0.975f,
    1f to 1f,
)

private val HeroSpotlightMinHeight = 380.dp

private val HeroSpotlightMaxHeight = 600.dp

// 信息区固定槽位高度：异步数据（logo/徽章/简介）到没到都占同样高度，
// 加载完成只淡入、不改布局尺寸，海报区不跳（仿参考视频）。
private val HeroTitleSlotHeight = 88.dp // 艺术字加大，照人家大字
private val HeroOverviewSlotHeight = 42.dp // 顶部间距 4 + 两行简介 38，照模板紧凑
private val HeroDotsSlotHeight = 20.dp // 顶部间距 6 + 点高 6 + 底部留白 8

/** 徽章槽位高度：顶部间距 6 + 预留行数（分级单独一行 + 徽章行，放大档徽章可能换到 3 行）。 */
private fun heroBadgesSlotHeight(scalePercent: Int): Dp {
    val scale = scalePercent / 100f
    val rows = if (scale > 1.2f) 4 else 3
    return (4f + rows * 18f * scale + (rows - 1) * 4f * scale).dp
}

internal fun heroSpotlightHeight(screenHeightDp: Int): Dp =
    (screenHeightDp * HERO_SPOTLIGHT_HEIGHT_RATIO).dp
        .coerceIn(HeroSpotlightMinHeight, HeroSpotlightMaxHeight)

@Composable
fun HeroSpotlight(
    videos: List<Movie.Video>,
    backdropColor: Color,
    onBackdropSeed: (Int?) -> Unit,
    onPosterPic: (String) -> Unit,
    onCardClick: (Movie.Video) -> Unit,
    modifier: Modifier = Modifier,
    fadeToBackdrop: Boolean = false,
    // 自动轮播间隔秒数，0 关闭（大海报设置里可调，默认 5 秒）
    autoIntervalSec: Int = 5,
) {
    if (videos.isEmpty()) return
    val count = videos.size
    val pagerState = rememberPagerState(
        initialPage = count * (HERO_SPOTLIGHT_PAGES_PER_SET / 2),
        pageCount = { count * HERO_SPOTLIGHT_PAGES_PER_SET },
    )
    val heroHeight = heroSpotlightHeight(LocalConfiguration.current.screenHeightDp)
    val scope = rememberCoroutineScope()
    var pendingPic by remember { mutableStateOf<String?>(null) }
    var settledPage by remember { mutableStateOf(pagerState.settledPage) }

    LaunchedEffect(pagerState, videos) {
        snapshotFlow { pagerState.settledPage }.collect { settledPage = it }
    }

    // 自动轮播：停稳后等间隔翻下一张；手动滑动会改变 settledPage 重新计时，
    // 滑动中（isScrollInProgress）不翻页。间隔 0 或只有一张时关闭。
    LaunchedEffect(pagerState, count, autoIntervalSec, settledPage) {
        if (autoIntervalSec <= 0 || count <= 1) return@LaunchedEffect
        delay(autoIntervalSec * 1000L)
        if (!pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(pagerState.settledPage + 1)
        }
    }

    val settledVideo = videos[settledPage % count]

    // 评分图标/分级/艺术字全隐藏时跳过评分查询，不白烧 MDBList 额度、也不打豆瓣。
    // 艺术字开着时仍要查（logo 来自同一查询），简介回退源自带 des。
    val ratingBadgeHidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
    val ageStyleForSkip by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    val artTitleForSkip by HomeSettings.artTitleFlow.collectAsStateWithLifecycle()
    val skipRatingsLookup = !artTitleForSkip &&
        ratingBadgeHidden.containsAll(HomeSettings.RatingBadgeKind.entries.toSet()) &&
        ageStyleForSkip == HomeSettings.AgeRatingStyle.Hidden

    // 从设置页填完 key 回首页时重查：页面恢复可见就 bump 一次，
    // 不用杀进程才看到完整评分。首页无 key 保持不打扰（不弹任何提示）。
    var resumeTick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 沉浸海报评分徽章：按片缓存整轮播（滑走再滑回零请求、第一帧就显示，
    // 不再每滑一下先空/先显 note 再刷新出徽章跳一下）。
    // 根因：旧版只有一份 settledRatings，滑到下一张即被覆盖，滑回要等 effect
    // 重跑才从缓存填回；不完整结果又不入 hero 缓存、每次停稳都重新 lookup。
    val heroRatingsByKey =
        remember { mutableStateMapOf<String, RatingLookup.Result>() }
    // 本会话已查过的片：不完整也只查一次，不随轮播反复刷新烧额度/跳徽章；
    // 查到空结果的允许回首页（resume）后重试一次。
    val heroRatingsAttempted = remember { mutableStateMapOf<String, Boolean>() }
    fun heroBaseKey(video: Movie.Video): String = listOf(
        video.name.orEmpty(),
        video.en.orEmpty(),
        video.year.toString(),
    ).joinToString("|")
    val settledRatingsBaseKey = heroBaseKey(settledVideo)
    // 同步种子：组合第一帧就读缓存（内存/落盘/完整索引），徽章直接在位不闪
    val settledSeed = remember(settledRatingsBaseKey, skipRatingsLookup) {
        if (skipRatingsLookup) null
        else RatingLookup.cachedForDisplay(settledVideo.name, settledVideo.en, settledVideo.year)
    }
    val settledRatingsResult = if (skipRatingsLookup) {
        null
    } else {
        val shown = heroRatingsByKey[settledRatingsBaseKey]
        when {
            shown == null -> settledSeed
            settledSeed == null -> shown
            else -> RatingLookup.mergeResults(settledSeed, shown)
        }
    }
    // 整轮播预取：进首页后逐张查（缓存优先、够用零请求），
    // 自动翻页/手动滑到时评分已在位，不现场刷新跳动。顺序查不并发烧额度。
    LaunchedEffect(videos, skipRatingsLookup, resumeTick) {
        if (skipRatingsLookup) return@LaunchedEffect
        delay(600)
        for (video in videos) {
            val name = video.name
            if (name.isNullOrBlank()) continue
            val key = heroBaseKey(video)
            RatingLookup.cachedForDisplay(name, video.en, video.year)?.let { cached ->
                heroRatingsByKey[key] = RatingLookup.mergeResults(heroRatingsByKey[key], cached)
            }
            if (RatingLookup.hasFreshRating(name, video.en, video.year)) continue
            val attempted = heroRatingsAttempted[key] == true
            val hasResult = heroRatingsByKey[key]?.let { !it.isEmpty } == true
            if (attempted && hasResult) continue
            heroRatingsAttempted[key] = true
            val result = RatingLookup.lookup(name, video.en, video.year)
            if (!result.isEmpty) {
                heroRatingsByKey[key] =
                    RatingLookup.mergeResults(heroRatingsByKey[key], result)
            }
        }
        // 第二轮补查：第一轮只有 TMDB/缺豆瓣等不完整结果，等负缓存过期（65 秒）
        // 再查一次补全套；旧版查一次就标记已查，补到的全套整会话显示不出来。
        val incomplete = videos.filter { video ->
            val name = video.name
            !name.isNullOrBlank() && !RatingLookup.hasFreshRating(name, video.en, video.year)
        }
        if (incomplete.isNotEmpty()) {
            delay(65_000)
            for (video in incomplete) {
                val name = video.name ?: continue
                val key = heroBaseKey(video)
                val result = RatingLookup.lookup(name, video.en, video.year)
                if (!result.isEmpty) {
                    heroRatingsByKey[key] =
                        RatingLookup.mergeResults(heroRatingsByKey[key], result)
                }
            }
        }
    }
    // 多图轮播：每部片拉 TMDB 海报+剧照多张（缓存优先、顺序查不抢首屏），
    // 打乱后随机起一张；轮播每转回来换下一张，停留久（间隔关/长）也定时换图。
    // 随机性更大：同一部片每次看到的海报不一样，不再只有一张壁纸。
    val heroImagesByKey = remember { mutableStateMapOf<String, List<String>>() }
    val heroImageIndexByKey = remember { mutableStateMapOf<String, Int>() }
    LaunchedEffect(videos) {
        delay(1_500)
        for (video in videos) {
            val name = video.name
            if (name.isNullOrBlank()) continue
            val key = heroBaseKey(video)
            if (heroImagesByKey.containsKey(key)) continue
            val cached = (TmdbPoster.cachedImages(name, video.year, video.en).orEmpty() +
                TmdbPoster.cachedBackdrops(name, video.year, video.en).orEmpty())
                .filter { it.isNotEmpty() }.distinct()
            val paths = if (cached.size >= 2) {
                cached
            } else {
                runCatching {
                    (TmdbPoster.resolveImages(name, video.year, video.en) +
                        TmdbPoster.resolveBackdrops(name, video.year, video.en))
                        .filter { it.isNotEmpty() }.distinct()
                }.getOrDefault(cached)
            }
            if (paths.isNotEmpty()) {
                val shuffled = paths.shuffled().take(8)
                heroImagesByKey[key] = shuffled
                heroImageIndexByKey[key] = shuffled.indices.random()
            }
        }
    }
    // 转回同一部片换下一张图；停留超过轮播间隔（关/长间隔）每 6 秒换一张
    LaunchedEffect(settledPage, autoIntervalSec) {
        val key = heroBaseKey(videos[settledPage % count])
        val size = heroImagesByKey[key]?.size ?: 0
        if (size > 1) {
            heroImageIndexByKey[key] = ((heroImageIndexByKey[key] ?: 0) + 1) % size
        }
        if (autoIntervalSec in 1..8) return@LaunchedEffect
        while (true) {
            delay(6_000)
            val currentSize = heroImagesByKey[key]?.size ?: 0
            if (currentSize > 1) {
                heroImageIndexByKey[key] =
                    ((heroImageIndexByKey[key] ?: 0) + 1) % currentSize
            }
        }
    }
    fun heroImagePath(video: Movie.Video): String? {
        val key = heroBaseKey(video)
        val images = heroImagesByKey[key] ?: return null
        if (images.isEmpty()) return null
        return images[(heroImageIndexByKey[key] ?: 0).mod(images.size)]
    }

    val settledPic = settledVideo.pic
    val heroSize = rememberHeroImageSizes().poster
    val settledTmdbPath = if (settledVideo.sourceKey == TMDB_SOURCE_KEY) {
        null
    } else {
        LocalTmdbPosterLookup.current(settledVideo.name, settledVideo.year, settledVideo.en)
    }
    val settledUrl = (heroImagePath(settledVideo) ?: settledTmdbPath)
        ?.takeIf { it.isNotEmpty() }
        ?.let { tmdbUrlOf(it, heroSize) }
        ?: settledPic

    LaunchedEffect(settledPage, settledUrl) {
        val hit = HomeBackdrop.has(settledPic)
        AppLog.i("echo-home-backdrop settle page=$settledPage hit=$hit pic=${settledPic.orEmpty().takeLast(24)}")
        onPosterPic(settledUrl.orEmpty())
        if (hit) {
            onBackdropSeed(HomeBackdrop.seedOf(settledPic))
        } else {
            pendingPic = settledPic
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { page ->
            val video = videos[page % count]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (fadeToBackdrop) {
                            Modifier
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            *HeroSpotlightFadeStops
                                                .map { (position, alpha) ->
                                                    position to Color.White.copy(alpha = 1f - alpha)
                                                }
                                                .toTypedArray(),
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onCardClick(video) },
            ) {
                // 入场/轮播动画：停稳页 Ken Burns 缓推，滑动时海报视差滞后+轻微缩放淡出。
                // 只动 graphicsLayer，不改布局尺寸，海报刮削/评分逻辑不受影响。
                val kenBurns = remember(page) { Animatable(1f) }
                LaunchedEffect(page, settledPage) {
                    if (page == settledPage) {
                        kenBurns.snapTo(1f)
                        // 推近收小（1.05），放大太多海报会糊，时长 5 秒内，
                        // 赶在自动轮播翻页前推完，效果更明显
                        kenBurns.animateTo(
                            targetValue = 1.05f,
                            animationSpec = tween(5000, easing = LinearEasing),
                        )
                    } else {
                        kenBurns.snapTo(1f)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val distance = abs(offset).coerceIn(0f, 1f)
                            val scale = (1.02f - 0.02f * distance) * kenBurns.value // 少放大保清晰
                            scaleX = scale
                            scaleY = scale
                            translationX = offset * size.width * 0.08f
                            alpha = 1f - 0.15f * distance
                        },
                ) {
                VodPoster(
                    name = video.name,
                    pic = video.pic,
                    modifier = Modifier.fillMaxSize(),
                    size = heroSize,
                    year = video.year,
                    sourceKey = video.sourceKey,
                    tmdbCacheOnly = true,
                    tmdbPath = heroImagePath(video),
                    altName = video.en,
                    onImage = { image ->
                        val pic = video.pic
                        if (!HomeBackdrop.has(pic)) {
                            scope.launch {
                                val seed = withContext(Dispatchers.Default) { ImagePalette.seedOf(image) }
                                HomeBackdrop.put(pic, seed)
                                AppLog.i("echo-home-backdrop seed=${seed ?: -1} pic=${pic.orEmpty().takeLast(24)}")
                                if (pic == pendingPic) onBackdropSeed(seed)
                            }
                        }
                    },
                )
                }
                if (!fadeToBackdrop) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    *HeroSpotlightFadeStops
                                        .map { (position, alpha) ->
                                            position to backdropColor.copy(alpha = alpha)
                                        }
                                        .toTypedArray(),
                                ),
                            ),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 信息区错峰淡入只在每部片第一次出现时播：旧版按绝对页码 remember，
            // 每滑一下（含滑回同一张）都从 0 重播，评分徽章跟着淡出淡入跳一下。
            val entranceSeen = remember { mutableStateMapOf<String, Boolean>() }
            val entrance = remember(settledRatingsBaseKey) {
                Animatable(if (entranceSeen[settledRatingsBaseKey] == true) 1f else 0f)
            }
            LaunchedEffect(settledRatingsBaseKey) {
                if (entrance.value < 1f) {
                    entrance.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(700, easing = FastOutSlowInEasing),
                    )
                }
                entranceSeen[settledRatingsBaseKey] = true
            }
            val loadedLogos = remember { mutableStateMapOf<String, Boolean>() }
            HeroSpotlightCaption(
                video = settledVideo,
                ratings = settledRatingsResult,
                entrance = { entrance.value },
                loadedLogos = loadedLogos,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HeroDotsSlotHeight),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (count > 1) {
                    HeroSpotlightDots(
                        count = count,
                        selected = pagerState.currentPage % count,
                    )
                }
            }
        }
    }
}

/**
 * 海报下部信息区（仿参考截图分布）：艺术字标题 → 分级（居中一行）→ 评分徽章 → 两行简介，
 * 指示点在调用处紧随其后。有 TMDB 官方 logo 就显示艺术字图，没有回退粗体文字标题；
 * 简介优先 TMDB overview，其次源自带 des。三个槽位高度恒定，异步数据只淡入不改布局。
 */
@Composable
private fun HeroSpotlightCaption(
    video: Movie.Video,
    ratings: RatingLookup.Result?,
    entrance: () -> Float = { 1f },
    // 已加载过的艺术字 logo：滑回同一张直接显示，不再文字→logo 闪换跳动
    loadedLogos: MutableMap<String, Boolean> = mutableMapOf(),
) {
    // 错峰窗口：标题 0–0.45、徽章 0.25–0.7、简介 0.45–1，只动 alpha/位移不改槽位高度
    fun stagger(start: Float, end: Float): Modifier = Modifier.graphicsLayer {
        val p = ((entrance() - start) / (end - start)).coerceIn(0f, 1f)
        alpha = p
        translationY = (1f - p) * 14.dp.toPx()
    }
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val artTitle by HomeSettings.artTitleFlow.collectAsStateWithLifecycle()
    val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 标题槽：固定 64dp。先显示文字标题，logo 加载成功后在同一槽位淡入替换，
        // 两者永不同时显示（不重叠），高度不变。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(HeroTitleSlotHeight)
                .then(stagger(0f, 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            // 艺术字开关关时忽略 logo 结果，只显示普通文字标题，槽位高度不变
            val logoPath = if (artTitle) ratings?.logoPath else null
            var logoLoaded by remember(logoPath) {
                mutableStateOf(logoPath != null && loadedLogos[logoPath] == true)
            }
            var logoFailed by remember(logoPath) { mutableStateOf(false) }
            val logoAlpha by animateFloatAsState(
                targetValue = if (logoLoaded && !logoFailed) 1f else 0f,
                animationSpec = tween(300),
                label = "heroLogoAlpha",
            )
            if (logoAlpha < 1f) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.55f),
                            offset = Offset(0f, 2f),
                            blurRadius = 6f,
                        ),
                    ),
                    fontWeight = FontWeight(800),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(1f - logoAlpha)
                        .padding(start = 24.dp, end = 24.dp),
                )
            }
            if (!logoPath.isNullOrEmpty() && !logoFailed) {
                HeroSpotlightLogoTitle(
                    title = video.name ?: "",
                    logoPath = logoPath,
                    onSuccess = { logoLoaded = true; logoPath?.let { loadedLogos[it] = true } },
                    onError = { logoFailed = true },
                    modifier = Modifier.alpha(logoAlpha),
                )
            }
        }
        // 徽章槽：固定高度预留。徽章没到时显示 note 评分（同槽居中），
        // 徽章到了淡入替换 note，两者不叠加；都没有也占位不塌陷。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroBadgesSlotHeight(scalePercent))
                .padding(top = 4.dp)
                .then(stagger(0.25f, 0.7f)),
            // 垂直居中：note 一行与分级+徽章两行同中心，替换时不上下跳
            contentAlignment = Alignment.Center,
        ) {
            val hasBadges = ratings != null &&
                (ratings.badges.isNotEmpty() ||
                    (isRecognizedAgeRating(ratings.ageRating) &&
                        ageStyle != HomeSettings.AgeRatingStyle.Hidden))
            val badgesAlpha by animateFloatAsState(
                targetValue = if (hasBadges) 1f else 0f,
                animationSpec = tween(300),
                label = "heroBadgesAlpha",
            )
            if (!hasBadges) {
                val rating = ratingBadgeText(video.note)
                if (!rating.isNullOrBlank()) {
                    Text(
                        text = if (rating != video.note?.trim()) {
                            stringResource(R.string.detail_rating, rating)
                        } else {
                            rating
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(1f - badgesAlpha)
                            .padding(start = 24.dp, end = 24.dp),
                    )
                }
            }
            if (hasBadges) {
                RatingBadgesRow(
                    badges = ratings!!.badges,
                    ageRating = ratings.ageRating,
                    mediaType = ratings.mediaType,
                    modifier = Modifier
                        .alpha(badgesAlpha)
                        .padding(start = 16.dp, end = 16.dp),
                )
            }
        }
        // 简介槽：固定两行高度。没简介也占位，简介到了只淡入。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(HeroOverviewSlotHeight)
                .padding(top = 4.dp, start = 24.dp, end = 24.dp)
                .then(stagger(0.45f, 1f)),
            contentAlignment = Alignment.TopStart,
        ) {
            val overview = ratings?.overview?.takeIf { it.isNotBlank() }
                ?: cleanHeroOverview(video.des)
            val overviewAlpha by animateFloatAsState(
                targetValue = if (!overview.isNullOrBlank()) 1f else 0f,
                animationSpec = tween(300),
                label = "heroOverviewAlpha",
            )
            if (!overview.isNullOrBlank()) {
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = MaterialTheme.typography.bodyMedium.fontSize * 1.4f,
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.55f),
                            offset = Offset(0f, 1f),
                            blurRadius = 4f,
                        ),
                    ),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(overviewAlpha),
                )
            }
        }
    }
}

/** 艺术字标题：TMDB 官方 logo 图居中显示，底层垫一层黑色剪影当阴影，压亮海报也可读。 */
@Composable
private fun HeroSpotlightLogoTitle(
    title: String,
    logoPath: String,
    onSuccess: () -> Unit = {},
    onError: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalPlatformContext.current
    val model = remember(logoPath) {
        ImageRequest.Builder(context)
            .data(TmdbImages.logoUrl(logoPath))
            .size(1400, 500)
            .precision(Precision.INEXACT)
            .build()
    }
    Box(
        modifier = modifier
            .fillMaxWidth(0.88f)
            .height(HeroTitleSlotHeight),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(Color.Black.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxSize()
                .offset(x = 2.dp, y = 2.dp),
        )
        AsyncImage(
            model = model,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            onSuccess = { onSuccess() },
            onError = { onError() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 源自带简介兜底：去掉 HTML 标签和常见实体，空了就不显示。 */
private fun cleanHeroOverview(des: String?): String? {
    val cleaned = des
        ?.replace(Regex("<[^>]+>"), "")
        ?.replace("&nbsp;", " ")
        ?.replace("&amp;", "&")
        ?.trim()
    return cleaned?.takeIf { it.isNotBlank() }
}

@Composable
private fun HeroSpotlightDots(count: Int, selected: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = index == selected
            val dotWidth by animateDpAsState(
                targetValue = if (active) 18.dp else 6.dp,
                animationSpec = tween(300, easing = FastOutSlowInEasing),
                label = "heroDotWidth",
            )
            val dotColor by animateColorAsState(
                targetValue = if (active) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
                },
                animationSpec = tween(300),
                label = "heroDotColor",
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = dotWidth, height = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(dotColor),
            )
        }
    }
}
