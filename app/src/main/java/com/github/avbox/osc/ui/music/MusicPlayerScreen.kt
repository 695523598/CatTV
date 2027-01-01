package com.github.avbox.osc.ui.music

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.player.CastSheet
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.ImagePalette
import com.github.avbox.osc.ui.components.LocalTopBarGlassBackdrop
import com.github.avbox.osc.ui.components.PosterBackdrop
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.components.glassTopBarSurface
import com.github.avbox.osc.ui.player.PlayerTipState
import com.github.avbox.osc.ui.theme.AppThemeState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 音乐播放页（照用户三张截图）：模糊封面氛围背景 + 大黑胶唱片与唱针，
 * 播放时唱片旋转、唱针落下，暂停停转抬起；右滑呈现居中歌词、左滑回唱片；
 * 标题行带睡眠定时与收藏，底部循环/上一首/播放暂停/下一首/播放列表五控制。
 */
@Composable
fun MusicPlayerScreen(
    state: MusicPlayerState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSelectQueue: (Int) -> Unit,
    onCyclePlayMode: () -> Unit,
    onToggleCollect: () -> Unit,
    onCast: () -> Unit,
) {
    var queueVisible by remember { mutableStateOf(false) }
    var timerVisible by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var seed by remember { mutableStateOf<Int?>(null) }
    // 睡眠定时（真功能）：选分钟数后倒计时，到时若还在播放就暂停
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var sleepLeftSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(sleepMinutes) {
        if (sleepMinutes <= 0) {
            sleepLeftSec = 0
            return@LaunchedEffect
        }
        sleepLeftSec = sleepMinutes * 60
        while (sleepLeftSec > 0) {
            delay(1000L)
            sleepLeftSec -= 1
        }
        if (state.playing) onTogglePlay()
        sleepMinutes = 0
    }
    val darkTheme = AppThemeState.isDark(isSystemInDarkTheme())
    val colorScheme = seed?.let { argb ->
        remember(argb, darkTheme) {
            AppThemeState.customScheme(argb, darkTheme, AppThemeState.config.style)
        }
    } ?: MaterialTheme.colorScheme
    val hasLyrics = state.lyrics.isNotEmpty()
    val lyricsShown = showLyrics && hasLyrics

    MaterialTheme(colorScheme = colorScheme) {
        val backdrop = rememberLayerBackdrop(onDraw = { drawContent() })
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                PosterBackdrop(state.artwork)
            }
            // 压暗渐变，保证歌词与标题在亮封面上也看得清
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.18f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.42f),
                            ),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                CompositionLocalProvider(LocalTopBarGlassBackdrop provides backdrop) {
                    MusicTopBar(
                        sourceName = state.sourceName,
                        onBack = { if (lyricsShown) showLyrics = false else onBack() },
                        onCast = onCast,
                    )
                }

                if (lyricsShown) {
                    // 歌词页：标题在顶部，歌词区在下面居中滚动，互不重叠
                    MusicInfo(
                        title = state.title,
                        subtitle = state.subtitle,
                        collected = state.collected,
                        sleepLeftSec = sleepLeftSec,
                        onOpenTimer = { timerVisible = true },
                        onToggleCollect = onToggleCollect,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .swipeLyrics(hasLyrics) { show -> showLyrics = show },
                    ) {
                        MusicLyrics(
                            lines = state.lyrics,
                            positionMs = state.positionMs,
                            onSeekLine = onSeek,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .swipeLyrics(hasLyrics) { show -> showLyrics = show },
                        contentAlignment = Alignment.Center,
                    ) {
                        // 右边给唱针留位置，唱片略左移
                        val side = minOf(maxWidth - 34.dp, maxHeight)
                        MusicVinyl(
                            artwork = state.artwork,
                            side = side,
                            playing = state.playing,
                            onSeed = { argb -> if (argb != null) seed = argb },
                            onTap = { if (hasLyrics) showLyrics = true },
                            modifier = Modifier.offset(x = (-14).dp),
                        )
                    }
                    // 当前与下一句歌词（制作人名单那两行就是歌词行），单层文字不重影
                    MusicLyricPeek(
                        lines = state.lyrics,
                        positionMs = state.positionMs,
                    )
                    MusicInfo(
                        title = state.title,
                        subtitle = state.subtitle,
                        collected = state.collected,
                        sleepLeftSec = sleepLeftSec,
                        onOpenTimer = { timerVisible = true },
                        onToggleCollect = onToggleCollect,
                    )
                }

                MusicProgress(
                    positionMs = state.positionMs,
                    durationMs = state.durationMs,
                    onSeek = onSeek,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(top = 10.dp),
                )

                MusicControls(
                    playing = state.playing,
                    buffering = state.buffering,
                    playMode = state.playMode,
                    onTogglePlay = onTogglePlay,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onCyclePlayMode = onCyclePlayMode,
                    onOpenQueue = { queueVisible = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 8.dp, bottom = 20.dp),
                )
            }

            MusicTipOverlay(state.tip)
        }

        if (timerVisible) {
            AVBoxBottomSheet(
                onDismissRequest = { timerVisible = false },
                title = "睡眠定时",
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                isScrollable = false,
            ) {
                Column(modifier = Modifier.padding(bottom = 16.dp)) {
                    listOf(0, 15, 30, 45, 60).forEach { minutes ->
                        val selected = sleepMinutes == minutes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    sleepMinutes = minutes
                                    timerVisible = false
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (minutes == 0) {
                                    "关闭定时"
                                } else {
                                    "$minutes 分钟后暂停"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected && minutes > 0) {
                                Text(
                                    text = "还剩 " + formatDuration(sleepLeftSec * 1000L),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (queueVisible) {
            AVBoxBottomSheet(
                onDismissRequest = { queueVisible = false },
                title = stringResource(R.string.music_queue),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                isScrollable = false,
            ) {
                val queueListState = rememberLazyListState()
                LaunchedEffect(Unit) {
                    if (state.queueIndex in state.queue.indices) {
                        queueListState.scrollToItem(state.queueIndex)
                    }
                }
                LazyColumn(
                    state = queueListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    itemsIndexed(state.queue) { index, name ->
                        val current = index == state.queueIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    queueVisible = false
                                    onSelectQueue(index)
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = name.ifEmpty { stringResource(R.string.music_song_index, index + 1) },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (current) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (current) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        MusicCastOverlay(state)
    }
}

/** 向右滑动呈现歌词，向左滑动回到唱片（之前定版的方向，不改）。 */
private fun Modifier.swipeLyrics(hasLyrics: Boolean, onShow: (Boolean) -> Unit): Modifier =
    pointerInput(hasLyrics) {
        var totalDrag = 0f
        detectHorizontalDragGestures(
            onDragStart = { totalDrag = 0f },
            onDragEnd = {
                if (totalDrag > 80f && hasLyrics) {
                    onShow(true)
                } else if (totalDrag < -80f) {
                    onShow(false)
                }
            },
            onHorizontalDrag = { change, dragAmount ->
                totalDrag += dragAmount
                if (kotlin.math.abs(totalDrag) > 24f) change.consume()
            },
        )
    }

@Composable
private fun MusicCastOverlay(state: MusicPlayerState) {
    state.castSheet?.let { sheet ->
        CastSheet(sheet) { state.dismissCastSheet() }
    }
}

@Composable
private fun MusicTopBar(sourceName: String, onBack: () -> Unit, onCast: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopBarActionBox(R.drawable.ic_arrow_left, stringResource(R.string.common_back), onClick = onBack)
        Spacer(Modifier.weight(1f))
        if (sourceName.isNotEmpty()) {
            MusicSourcePill(sourceName)
            Spacer(Modifier.width(10.dp))
        }
        TopBarActionBox(
            R.drawable.ic_detail_cast,
            stringResource(R.string.common_cast),
            onClick = onCast,
        )
    }
}

@Composable
private fun MusicSourcePill(sourceName: String) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .glassTopBarSurface(CapsuleShape, MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = sourceName,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 170.dp),
        )
    }
}

/**
 * 黑胶唱片：银灰盘面纹理 + 中心圆形封面，播放时整盘旋转；
 * 右侧唱针播放时落下、暂停时抬起。点唱片（有歌词时）进歌词页。
 */
@Composable
private fun MusicVinyl(
    artwork: String,
    side: Dp,
    playing: Boolean,
    onSeed: (Int?) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            // 约 14 秒一圈，慢转有唱片感；暂停即停在当前角度
            angle = (angle + (now - last) / 1_000_000f * 360f / 14_000f) % 360f
            last = now
        }
    }
    val armAngle by animateFloatAsState(
        targetValue = if (playing) 0f else -26f,
        animationSpec = tween(durationMillis = 600),
        label = "tonearm",
    )
    Box(
        modifier = modifier
            .size(side)
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .rotate(angle)
                .shadow(28.dp, CircleShape)
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF3A3A3E),
                            Color(0xFF8E8E93),
                            Color(0xFFD8D2CC),
                            Color(0xFF9A938C),
                            Color(0xFFE6E0D8),
                        ),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                )
                // 盘面纹理圈
                var ring = radius * 0.96f
                while (ring > radius * 0.46f) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f),
                        radius = ring,
                        style = Stroke(width = 1.2f),
                    )
                    ring -= radius * 0.045f
                }
                // 中心黑圈衬底，封面压在上面
                drawCircle(color = Color(0xFF111113), radius = radius * 0.44f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.25f),
                    radius = radius * 0.44f,
                    style = Stroke(width = 1.5f),
                )
            }
            val coverSide = side * 0.42f
            Box(
                modifier = Modifier
                    .size(coverSide)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (artwork.isNotEmpty()) {
                    AsyncImage(
                        model = artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        onSuccess = { result ->
                            val image = result.result.image
                            scope.launch {
                                val argb = withContext(Dispatchers.Default) {
                                    ImagePalette.seedOf(image)
                                }
                                onSeed(argb)
                            }
                        },
                        onError = { onSeed(null) },
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp),
                    )
                }
            }
            // 中心轴点
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE8E4DE)),
            )
        }
        // 唱针：以右上转轴为原点摆动
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = armAngle
                    transformOrigin = TransformOrigin(0.94f, 0.06f)
                },
        ) {
            val pivot = Offset(size.width * 0.94f, size.height * 0.06f)
            val elbow = Offset(size.width * 0.86f, size.height * 0.48f)
            val head = Offset(size.width * 0.76f, size.height * 0.63f)
            drawLine(
                color = Color(0xFFF2F5F8),
                start = pivot,
                end = elbow,
                strokeWidth = size.minDimension * 0.016f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = Color(0xFFF2F5F8),
                start = elbow,
                end = head,
                strokeWidth = size.minDimension * 0.016f,
                cap = StrokeCap.Round,
            )
            // 唱头
            drawLine(
                color = Color.White,
                start = head,
                end = Offset(head.x - size.width * 0.055f, head.y + size.height * 0.045f),
                strokeWidth = size.minDimension * 0.045f,
                cap = StrokeCap.Round,
            )
        }
        // 转轴座（不随唱针转）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.94f, size.height * 0.06f)
            drawCircle(color = Color(0xFFC9D4DE), radius = size.minDimension * 0.052f, center = pivot)
            drawCircle(color = Color.White, radius = size.minDimension * 0.038f, center = pivot)
            drawCircle(
                color = Color(0xFF9FB2C4),
                radius = size.minDimension * 0.038f,
                center = pivot,
                style = Stroke(width = 2f),
            )
        }
    }
}

/** 唱片页标题上方两行歌词（当前句 + 下一句），没有歌词时留等高空位不跳动。 */
@Composable
private fun MusicLyricPeek(lines: List<LyricLine>, positionMs: Long) {
    val current = remember(lines, positionMs) { lyricIndex(lines, positionMs) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        if (current >= 0) {
            Text(
                text = lines[current].text,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val next = lines.getOrNull(current + 1)
            if (next != null) {
                Text(
                    text = next.text,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun MusicInfo(
    title: String,
    subtitle: String,
    collected: Boolean,
    sleepLeftSec: Int,
    onOpenTimer: () -> Unit,
    onToggleCollect: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp)
            .padding(top = 10.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            // 睡眠定时：点开选分钟数，倒计时中显示剩余时间
            Box(
                modifier = Modifier
                    .clip(CapsuleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                    .clickable(onClick = onOpenTimer)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (sleepLeftSec > 0) {
                        "定时 " + formatDuration(sleepLeftSec * 1000L)
                    } else {
                        "定时"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (sleepLeftSec > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(onClick = onToggleCollect),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (collected) R.drawable.ic_tab_collect_filled else R.drawable.ic_tab_collect,
                    ),
                    contentDescription = stringResource(
                        if (collected) R.string.detail_uncollect else R.string.common_collect,
                    ),
                    tint = if (collected) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

/** 歌词页：居中大字、当前行高亮放大、上下行渐淡、自动滚动到中间、点行跳转。 */
@Composable
private fun MusicLyrics(
    lines: List<LyricLine>,
    positionMs: Long,
    onSeekLine: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val current = remember(lines, positionMs) { lyricIndex(lines, positionMs) }
    LaunchedEffect(current) {
        if (current >= 0) listState.animateScrollToItem(current)
    }
    BoxWithConstraints(modifier = modifier) {
        // 上下各留半屏，当前行能滚到正中间，第一行和最后一行也一样
        val pad = (maxHeight / 2 - 30.dp).coerceAtLeast(0.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = pad, bottom = pad),
        ) {
            itemsIndexed(lines) { index, line ->
                val distance = kotlin.math.abs(index - current)
                val active = index == current
                val alpha = when (distance) {
                    0 -> 1f
                    1 -> 0.78f
                    2 -> 0.58f
                    3 -> 0.42f
                    else -> 0.30f
                }
                Text(
                    text = line.text,
                    fontSize = if (active) 22.sp else 19.sp,
                    lineHeight = 30.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeekLine(line.timeMs) }
                        .padding(horizontal = 8.dp, vertical = 9.dp),
                )
            }
        }
    }
}

@Composable
private fun MusicProgress(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val duration = durationMs.coerceAtLeast(1L)
    val fraction = if (dragging) dragFraction else (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val shownPosition = if (dragging) (dragFraction * durationMs).toLong() else positionMs
    Column(modifier = modifier) {
        Slider(
            value = fraction,
            onValueChange = { dragging = true; dragFraction = it },
            onValueChangeFinished = {
                dragging = false
                if (durationMs > 0) onSeek((dragFraction * durationMs).toLong())
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
            ),
            modifier = Modifier.fillMaxWidth().height(28.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDuration(shownPosition),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 底部五控制：循环模式 / 上一首 / 播放暂停 / 下一首 / 播放列表，全部接现有播放逻辑。 */
@Composable
private fun MusicControls(
    playing: Boolean,
    buffering: Boolean,
    playMode: MusicPlayMode,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCyclePlayMode: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val modeIcon = when (playMode) {
        MusicPlayMode.SINGLE -> R.drawable.ic_repeat_one
        MusicPlayMode.LIST -> R.drawable.ic_repeat
        MusicPlayMode.ORDER -> R.drawable.ic_order_play
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlSlot(
            iconRes = modeIcon,
            label = stringResource(playMode.labelRes),
            iconSize = 28.dp,
            tint = if (playMode != MusicPlayMode.ORDER) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            onClick = onCyclePlayMode,
            modifier = Modifier.weight(1f),
        )
        ControlSlot(
            iconRes = R.drawable.player_ic_prev,
            label = stringResource(R.string.music_previous),
            iconSize = 38.dp,
            onClick = onPrevious,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(72.dp)
                .clickable(onClick = onTogglePlay),
            contentAlignment = Alignment.Center,
        ) {
            if (buffering) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onSurface,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(36.dp),
                )
            } else {
                Icon(
                    painter = painterResource(
                        if (playing) R.drawable.player_ic_pause else R.drawable.player_ic_play,
                    ),
                    contentDescription = stringResource(
                        if (playing) R.string.common_pause else R.string.common_play,
                    ),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(62.dp),
                )
            }
        }
        ControlSlot(
            iconRes = R.drawable.player_ic_next,
            label = stringResource(R.string.music_next),
            iconSize = 38.dp,
            onClick = onNext,
            modifier = Modifier.weight(1f),
        )
        ControlSlot(
            iconRes = R.drawable.ic_music_queue,
            label = stringResource(R.string.music_queue),
            iconSize = 28.dp,
            onClick = onOpenQueue,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ControlSlot(
    @DrawableRes iconRes: Int,
    label: String,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

private val CapsuleShape = RoundedCornerShape(percent = 50)

@Composable
private fun MusicTipOverlay(tip: PlayerTipState) {
    if (tip.msg.isEmpty()) return
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tip.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = tip.msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (tip.err) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

internal fun lyricIndex(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var low = 0
    var high = lines.size - 1
    var result = -1
    while (low <= high) {
        val mid = (low + high) / 2
        if (lines[mid].timeMs <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}

internal fun formatDuration(ms: Long): String {
    val safe = ms.coerceAtLeast(0L) / 1000
    val minute = safe / 60
    val second = safe % 60
    return "%d:%02d".format(minute, second)
}
