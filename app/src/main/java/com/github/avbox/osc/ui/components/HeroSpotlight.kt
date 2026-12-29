package com.github.avbox.osc.ui.components

import androidx.compose.animation.animateContentSize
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TMDB_SOURCE_KEY
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.TmdbImages
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HERO_SPOTLIGHT_PAGES_PER_SET = 100_000

private const val HERO_SPOTLIGHT_HEIGHT_RATIO = 0.62f

// 轮播停稳多久后才查评分/logo/简介，快速滑过的不发请求
private const val HERO_RATINGS_SETTLE_DELAY_MS = 350L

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
) {
    if (videos.isEmpty()) return
    val count = videos.size
    val pagerState = rememberPagerState(
        initialPage = count * (HERO_SPOTLIGHT_PAGES_PER_SET / 2),
        pageCount = { count * HERO_SPOTLIGHT_PAGES_PER_SET },
    )
    val heroHeight = heroSpotlightHeight(LocalConfiguration.current.screenHeightDp)
    val current = videos[pagerState.currentPage % count]
    val scope = rememberCoroutineScope()
    var pendingPic by remember { mutableStateOf<String?>(null) }
    var settledPage by remember { mutableStateOf(pagerState.settledPage) }

    LaunchedEffect(pagerState, videos) {
        snapshotFlow { pagerState.settledPage }.collect { settledPage = it }
    }

    val settledVideo = videos[settledPage % count]

    // 沉浸海报评分徽章：只查轮播停稳的那一条，滑动中不发请求；
    // 结果带片名键，标题已切到下一条时不显示上一条的徽章，避免串片。
    var heroRatings by remember { mutableStateOf<Pair<String, RatingLookup.Result>?>(null) }
    val settledRatingsKey = listOf(
        settledVideo.name.orEmpty(),
        settledVideo.en.orEmpty(),
        settledVideo.year.toString(),
    ).joinToString("|")
    LaunchedEffect(settledRatingsKey) {
        val name = settledVideo.name
        if (name.isNullOrBlank()) {
            heroRatings = null
            return@LaunchedEffect
        }
        // 缓存命中直接显示；没缓存先等停稳再查，快速滑过的不发请求
        RatingLookup.cached(name, settledVideo.en, settledVideo.year)?.let { cached ->
            heroRatings = settledRatingsKey to cached
            return@LaunchedEffect
        }
        delay(HERO_RATINGS_SETTLE_DELAY_MS)
        val result = RatingLookup.lookup(name, settledVideo.en, settledVideo.year)
        heroRatings = settledRatingsKey to result
    }
    val currentRatingsKey = listOf(
        current.name.orEmpty(),
        current.en.orEmpty(),
        current.year.toString(),
    ).joinToString("|")
    val currentRatings = heroRatings?.takeIf { it.first == currentRatingsKey }?.second
    val settledPic = settledVideo.pic
    val heroSize = rememberHeroImageSizes().poster
    val settledTmdbPath = if (settledVideo.sourceKey == TMDB_SOURCE_KEY) {
        null
    } else {
        LocalTmdbPosterLookup.current(settledVideo.name, settledVideo.year, settledVideo.en)
    }
    val settledUrl = settledTmdbPath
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
                VodPoster(
                    name = video.name,
                    pic = video.pic,
                    modifier = Modifier.fillMaxSize(),
                    size = heroSize,
                    year = video.year,
                    sourceKey = video.sourceKey,
                    tmdbCacheOnly = true,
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
                .fillMaxWidth()
                .animateContentSize(tween(200))
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HeroSpotlightCaption(video = current, ratings = currentRatings)
            if (count > 1) {
                HeroSpotlightDots(
                    count = count,
                    selected = pagerState.currentPage % count,
                )
            }
        }
    }
}

/**
 * 海报下部信息区（仿参考截图分布）：艺术字标题 → 分级+评分徽章 → 两行简介，
 * 指示点在调用处紧随其后。有 TMDB 官方 logo 就显示艺术字图，没有回退粗体文字标题；
 * 简介优先 TMDB overview，其次源自带 des，都没有就不显示这一行。
 */
@Composable
private fun HeroSpotlightCaption(video: Movie.Video, ratings: RatingLookup.Result?) {
    val logoPath = ratings?.logoPath
    // logo 图加载失败时回退文字标题，别留空白
    var logoFailed by remember(logoPath) { mutableStateOf(false) }
    if (!logoPath.isNullOrEmpty() && !logoFailed) {
        HeroSpotlightLogoTitle(
            title = video.name ?: "",
            logoPath = logoPath,
            onError = { logoFailed = true },
        )
    } else {
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.headlineSmall.copy(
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
                .padding(start = 24.dp, end = 24.dp),
        )
    }
    if (ratings != null && (ratings.badges.isNotEmpty() || !ratings.ageRating.isNullOrEmpty())) {
        RatingBadgesRow(
            badges = ratings.badges,
            ageRating = ratings.ageRating,
            modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp),
        )
    } else {
        val rating = ratingBadgeText(video.note)
        if (!rating.isNullOrBlank()) {
            Text(
                text = if (rating != video.note?.trim()) stringResource(R.string.detail_rating, rating) else rating,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 24.dp, end = 24.dp),
            )
        }
    }
    val overview = ratings?.overview?.takeIf { it.isNotBlank() }
        ?: cleanHeroOverview(video.des)
    if (!overview.isNullOrBlank()) {
        Text(
            text = overview,
            style = MaterialTheme.typography.bodyMedium.copy(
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
                .padding(top = 8.dp, start = 20.dp, end = 20.dp),
        )
    }
}

/** 艺术字标题：TMDB 官方 logo 图居中显示，底层垫一层黑色剪影当阴影，压亮海报也可读。 */
@Composable
private fun HeroSpotlightLogoTitle(title: String, logoPath: String, onError: () -> Unit = {}) {
    val model = TmdbImages.logoUrl(logoPath)
    Box(
        modifier = Modifier
            .fillMaxWidth(0.72f)
            .height(64.dp),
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
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val active = index == selected
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = if (active) 18.dp else 6.dp, height = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
                        },
                    ),
            )
        }
    }
}
