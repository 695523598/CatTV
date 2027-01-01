package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.Image
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transitionFactory
import coil3.size.Precision
import coil3.transition.Transition
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.TMDB_SOURCE_KEY
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.withPermit
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.util.VodImages
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.osc.util.HomeSettings
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private const val UnnamedPosterKey = "！"

internal val LocalTmdbPosterLookup = staticCompositionLocalOf<(String?, Int, String?) -> String?> {
    { _, _, _ -> null }
}

@Composable
internal fun ProvideTmdbPosterLookup(cache: TmdbPosterCache, content: @Composable () -> Unit) {
    val lookup = remember(cache) {
        { name: String?, year: Int, altName: String? -> cache.tmdbCachedPoster(name, year, altName) }
    }
    CompositionLocalProvider(LocalTmdbPosterLookup provides lookup, content = content)
}

internal enum class PosterSize { THUMB, LARGE, WIDE, FULL }

internal const val HERO_IMAGE_LARGE_MAX_WIDTH_PX = 800

internal const val HERO_IMAGE_WIDE_MAX_WIDTH_PX = 1400

internal data class HeroImageSizes(val poster: PosterSize, val backdrop: PosterSize)

internal fun heroPosterSize(widthPx: Int): PosterSize = PosterSize.FULL // 首页大海报一律原图高清

internal fun heroBackdropSize(widthPx: Int): PosterSize = PosterSize.FULL // 背景大图一律原图高清

@Composable
internal fun rememberHeroImageSizes(): HeroImageSizes {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    return remember(widthPx) {
        HeroImageSizes(heroPosterSize(widthPx), heroBackdropSize(widthPx))
    }
}

private const val POSTER_CHAR_WIDTH_RATIO = 0.46f

private val PosterPalette = intArrayOf(
    0xFFEF5350.toInt(),
    0xFFEC407A.toInt(),
    0xFFAB47BC.toInt(),
    0xFF7E57C2.toInt(),
    0xFF5C6BC0.toInt(),
    0xFF42A5F5.toInt(),
    0xFF29B6F6.toInt(),
    0xFF26C6DA.toInt(),
    0xFF26A69A.toInt(),
    0xFF66BB6A.toInt(),
    0xFF9CCC65.toInt(),
    0xFFD4E157.toInt(),
    0xFFFFEE58.toInt(),
    0xFFFFCA28.toInt(),
    0xFFFFA726.toInt(),
    0xFFFF7043.toInt(),
    0xFF8D6E63.toInt(),
    0xFFBDBDBD.toInt(),
    0xFF78909C.toInt(),
)

internal fun posterSeedColor(name: String?): Int {
    val key = posterFirstChar(name)
    return PosterPalette[(key.hashCode() and Int.MAX_VALUE) % PosterPalette.size]
}

internal fun posterFirstChar(name: String?): String {
    val text = name?.trim().orEmpty()
    // 跳过符号/颜文字开头，取第一个汉字或字母数字；没有就用占位符
    val idx = text.indexOfFirst { it.isLetterOrDigit() }
    if (idx < 0) return UnnamedPosterKey
    val rest = text.substring(idx)
    return rest.take(if (rest[0].isHighSurrogate()) 2 else 1)
}

private val posterResolveSemaphore = Semaphore(4)

@Composable
internal fun VodPoster(
    name: String?,
    pic: String?,
    modifier: Modifier = Modifier,
    size: PosterSize = PosterSize.THUMB,
    year: Int = 0,
    sourceKey: String? = null,
    resolveTmdb: Boolean = true,
    tmdbCacheOnly: Boolean = false,
    altName: String? = null,
    tmdbPath: String? = null,
    onImage: ((Image) -> Unit)? = null,
) {
    val preferLarge = size != PosterSize.THUMB
    val tmdbUrl = if (resolveTmdb && (!tmdbPath.isNullOrEmpty() ||
            (!name.isNullOrBlank() && sourceKey != TMDB_SOURCE_KEY))) {
        val path = tmdbPath ?: if (tmdbCacheOnly) LocalTmdbPosterLookup.current(name, year, altName) else null
        path?.takeIf { it.isNotEmpty() }?.let { tmdbUrlOf(it, size) }
    } else {
        null
    }
    val siteUrl = if (preferLarge) VodImages.largePosterUrl(pic) else pic
    // 小海报刮削只影响列表/卡片小图（THUMB）；大海报/详情页保持原样。
    // 开启：TMDB 小图优先；关闭：站点封面优先，缺图时才用 TMDB 补。
    val smallPosterScrape by HomeSettings.smallPosterScrapeFlow.collectAsStateWithLifecycle()
    val preferTmdb = preferLarge || smallPosterScrape
    // 小海报刮削全覆盖：缓存里没有 TMDB 海报时异步现查（限并发、不阻塞列表），
    // 源图为空/刮削开启时查到直接用；源图加载失败时也用它补。
    var resolvedTmdbUrl by remember(name, year, altName) { mutableStateOf<String?>(null) }
    var resolveTried by remember(name, year, altName) { mutableStateOf(false) }
    val effectiveTmdbUrl = tmdbUrl ?: resolvedTmdbUrl
    var showFallback by remember(pic) { mutableStateOf(false) }
    var retryCount by remember(pic, name) { mutableStateOf(0) }
    var posterUrl by remember(pic, siteUrl, tmdbUrl, preferTmdb) {
        mutableStateOf(
            if (preferTmdb) {
                tmdbUrl ?: siteUrl
            } else {
                siteUrl?.takeIf { it.isNotEmpty() } ?: tmdbUrl
            },
        )
    }
    LaunchedEffect(name, year, altName, pic, preferTmdb, tmdbUrl) {
        // TMDB 关时零刮削请求：源海报直显，不排队等信号量
        if (!resolveTmdb || !TmdbImages.isActive() || name.isNullOrBlank() || sourceKey == TMDB_SOURCE_KEY) return@LaunchedEffect
        if (tmdbUrl != null || resolvedTmdbUrl != null || resolveTried) return@LaunchedEffect
        // 源图已有且刮削关时先不查，等源图失败再补（见 onState）；其余情况直接刮
        if (!preferTmdb && !pic.isNullOrEmpty()) return@LaunchedEffect
        resolveTried = true
        // 刮削排队+查询总期限 8 秒，队列不长期占名额拖海报
        val path = withTimeoutOrNull(8_000) {
            posterResolveSemaphore.withPermit {
                runCatching { TmdbPoster.resolvePoster(name, year, altName) }.getOrNull()
            }
        }
        if (!path.isNullOrEmpty()) {
            resolvedTmdbUrl = tmdbUrlOf(path, size)
            if (posterUrl.isNullOrEmpty() || preferTmdb || showFallback) {
                posterUrl = resolvedTmdbUrl
                showFallback = false
            }
        }
    }
    // 源图失败后补查 TMDB（刮削关时上面没查的那批）
    LaunchedEffect(showFallback, name, year, altName) {
        if (!showFallback || !resolveTmdb || !TmdbImages.isActive() || name.isNullOrBlank() || sourceKey == TMDB_SOURCE_KEY) return@LaunchedEffect
        if (effectiveTmdbUrl != null) {
            if (posterUrl != effectiveTmdbUrl) { posterUrl = effectiveTmdbUrl; showFallback = false }
            return@LaunchedEffect
        }
        if (resolveTried) return@LaunchedEffect
        resolveTried = true
        // 刮削排队+查询总期限 8 秒，队列不长期占名额拖海报
        val path = withTimeoutOrNull(8_000) {
            posterResolveSemaphore.withPermit {
                runCatching { TmdbPoster.resolvePoster(name, year, altName) }.getOrNull()
            }
        }
        if (!path.isNullOrEmpty()) {
            resolvedTmdbUrl = tmdbUrlOf(path, size)
            posterUrl = resolvedTmdbUrl
            showFallback = false
        }
    }
    val context = LocalPlatformContext.current
    val request = remember(context, posterUrl, preferLarge) {
        ImageRequest.Builder(context)
            .data(posterUrl)
            .apply {
                if (preferLarge) {
                    crossfade(400)
                    // 大海报原图高清解码（竖版海报/横版剧照都够），别被控件尺寸压糊
                    size(1920, 2880)
                    precision(Precision.INEXACT)
                } else transitionFactory(Transition.Factory.NONE)
            }
            .build()
    }
    val baseRequest = remember(context, pic) {
        ImageRequest.Builder(context)
            .data(pic)
            .transitionFactory(Transition.Factory.NONE)
            .build()
    }
    val baseUnderlay = preferLarge && !pic.isNullOrEmpty() && posterUrl != pic && !showFallback

    Box(modifier = modifier) {
        if (showFallback) PosterFallback(name)
        if (baseUnderlay) {
            AsyncImage(
                model = baseRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = PosterVividFilter,
                modifier = Modifier.fillMaxSize(),
            )
        }
        AsyncImage(
            model = request,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            colorFilter = PosterVividFilter,
            onState = { state ->
                if (state is AsyncImagePainter.State.Error) {
                    val fallback = when {
                        effectiveTmdbUrl != null && posterUrl == effectiveTmdbUrl -> siteUrl
                        // 刮削关闭时站点封面加载失败，用 TMDB 补图
                        !preferTmdb && effectiveTmdbUrl != null && posterUrl != effectiveTmdbUrl -> effectiveTmdbUrl
                        posterUrl != pic -> pic
                        else -> null
                    }
                    when {
                        fallback != null && fallback != posterUrl -> posterUrl = fallback
                        // 同一地址失败先重试一次（加 cache-buster 参数绕过失败缓存）
                        retryCount == 0 && !posterUrl.isNullOrEmpty() -> {
                            retryCount = 1
                            val u = posterUrl!!
                            posterUrl = u + if (u.contains('?')) "&_retry=1" else "?_retry=1"
                        }
                        else -> showFallback = true
                    }
                } else {
                    showFallback = false
                    if (state is AsyncImagePainter.State.Success) onImage?.invoke(state.result.image)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

internal fun tmdbUrlOf(posterPath: String, size: PosterSize): String = when (size) {
    PosterSize.THUMB -> TmdbImages.imageUrl(posterPath, false)
    PosterSize.LARGE -> TmdbImages.imageUrl(posterPath, true)
    PosterSize.WIDE -> TmdbImages.backdropUrl(posterPath)
    PosterSize.FULL -> TmdbImages.fullPosterUrl(posterPath)
}

@Composable
private fun PosterFallback(name: String?) {
    val seed = Color(posterSeedColor(name))
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(seed.copy(alpha = 0.85f), seed.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.55f)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val title = name?.trim().orEmpty().ifEmpty { "未命名" }
        // 先捕获 BoxWithConstraints 的尺寸：内层 Column 是 @DslMarker 作用域，
        // 在里面直接用 maxWidth/maxHeight 隐式 receiver 会 DSL_SCOPE_VIOLATION 编译失败
        val posterMinSize = minOf(maxWidth, maxHeight)
        val titleSize = with(LocalDensity.current) { (posterMinSize * 0.14f).toSp() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(posterMinSize * 0.28f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "▶",
                    color = Color.White.copy(alpha = 0.9f),
                    style = TextStyle(
                        fontSize = titleSize,
                        lineHeight = titleSize,
                        textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = TextStyle(
                    color = Color.White,
                    fontSize = titleSize,
                    lineHeight = titleSize * 1.25f,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 4,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}
