package com.github.avbox.osc.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.util.OpenEffect
import com.github.avbox.osc.util.PlaybackPrefs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * 开播特效层：播放开始（首帧出画/缓冲转播放）时在画面上播一层
 * 海报遮罩过渡动画，播完自动消失。无 pointerInput，不吃点击；
 * 动画与播放并行，不阻塞出画面。
 */
@Composable
internal fun OpenEffectLayer(state: PlayerUiState) {
    val effect = PlaybackPrefs.openEffect
    val durationMs = PlaybackPrefs.openEffectDurationMs
    if (effect == OpenEffect.NONE || state.previewMode) return
    val vod = state.sessionVod
    val sessionKey = remember(vod?.id, vod?.playFlag, vod?.playIndex, state.title) {
        "${vod?.id}|${vod?.playFlag}|${vod?.playIndex}|${state.title}"
    }
    var progress by remember(sessionKey) { mutableStateOf<Float?>(null) }
    LaunchedEffect(sessionKey) {
        // 等真正开播再播特效；最多等 15 秒，超时放弃不打扰
        var waited = 0
        while (!state.playbackActive && waited < 15_000) {
            delay(100)
            waited += 100
        }
        if (!state.playbackActive) return@LaunchedEffect
        val anim = Animatable(0f)
        progress = 0f
        anim.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) {
            progress = value
        }
        progress = null
    }
    val p = progress ?: return
    OpenEffectVisual(
        effect = effect,
        progress = p,
        posterUrl = vod?.pic,
        title = state.title,
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * 特效画面本体，播放页与设置页预览共用。progress 0→1。
 * 海报层做遮罩动画，底下是真实播放画面（预览时是深色底）。
 */
@Composable
internal fun OpenEffectVisual(
    effect: OpenEffect,
    progress: Float,
    posterUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
) {
    if (effect == OpenEffect.NONE || progress >= 1f) return
    val p = progress.coerceIn(0f, 1f)
    Box(modifier) {
        when (effect) {
            OpenEffect.NONE -> Unit
            OpenEffect.SOFT_FOCUS -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize()
                    .alpha(1f - p)
                    .blur(((1f - p) * 24).dp))
            }
            OpenEffect.FLIP_CARD -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize()
                    .alpha(1f - p * p)
                    .graphicsLayer {
                        rotationY = p * 82f
                        cameraDistance = 14f * density
                        scaleX = 1f - p * 0.12f
                        scaleY = 1f - p * 0.12f
                    })
            }
            OpenEffect.POSTER_VINYL -> {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (1f - p) * 0.85f)))
                PosterLayer(posterUrl, title, Modifier.fillMaxSize()
                    .alpha(1f - p)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .graphicsLayer {
                        rotationZ = p * 160f
                        val s = 1f - p * 0.55f
                        scaleX = s; scaleY = s
                    })
            }
            OpenEffect.FILMSTRIP -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize()
                    .alpha(1f - p)
                    .graphicsLayer {
                        translationX = -p * size.width * 0.6f
                        scaleX = 1.06f; scaleY = 1.06f
                    })
                FilmHoles(p)
            }
            OpenEffect.CAT_SHADOW -> {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (1f - p) * 0.9f)))
                PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha((1f - p) * 0.55f))
                Text(
                    text = "🐾",
                    fontSize = (44 + p * 60).sp,
                    modifier = Modifier.align(Alignment.Center).alpha(1f - p),
                )
            }
            OpenEffect.AURORA -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - p))
                Canvas(Modifier.fillMaxSize()) {
                    val sweep = size.width * (p * 1.6f - 0.3f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF37E6A0).copy(alpha = 0.45f * (1f - p)),
                                Color(0xFF7B5CFF).copy(alpha = 0.5f * (1f - p)),
                                Color(0xFFFF5CA8).copy(alpha = 0.4f * (1f - p)),
                                Color.Transparent,
                            ),
                            startX = sweep - size.width * 0.45f,
                            endX = sweep + size.width * 0.45f,
                        ),
                    )
                }
            }
            OpenEffect.FILM_LEAK -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - p))
                Canvas(Modifier.fillMaxSize()) {
                    val sweep = size.width * (p * 1.5f - 0.25f)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFFF7A1A).copy(alpha = 0.65f * (1f - p)),
                                Color(0xFFFFD23F).copy(alpha = 0.55f * (1f - p)),
                                Color.Transparent,
                            ),
                            startX = sweep - size.width * 0.35f,
                            endX = sweep + size.width * 0.35f,
                        ),
                    )
                }
            }
            OpenEffect.STARFIELD -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize()
                    .alpha(1f - p)
                    .graphicsLayer { val s = 1f + p * 0.35f; scaleX = s; scaleY = s })
                Canvas(Modifier.fillMaxSize()) {
                    val cx = size.width / 2; val cy = size.height / 2
                    for (i in 0 until 90) {
                        val angle = (i * 137.5f) % 360f * Math.PI.toFloat() / 180f
                        val dist = ((i * 53) % 100) / 100f
                        val r0 = dist * hypot(cx, cy) * (0.25f + p * 0.9f)
                        val len = 14f + p * 90f * dist
                        val dx = cos(angle); val dy = sin(angle)
                        drawLine(
                            color = Color.White.copy(alpha = (1f - p) * 0.9f),
                            start = Offset(cx + dx * r0, cy + dy * r0),
                            end = Offset(cx + dx * (r0 + len), cy + dy * (r0 + len)),
                            strokeWidth = 2.2f,
                        )
                    }
                }
            }
            OpenEffect.INK -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize()
                    .alpha(1f - p)
                    .graphicsLayer { val s = 1f + p * 0.08f; scaleX = s; scaleY = s })
                Canvas(Modifier.fillMaxSize()) {
                    // 墨迹：几团扩散的黑晕，随进度变淡
                    val blobs = listOf(
                        Triple(0.30f, 0.42f, 0.55f), Triple(0.58f, 0.35f, 0.42f),
                        Triple(0.72f, 0.62f, 0.5f), Triple(0.42f, 0.68f, 0.36f),
                    )
                    blobs.forEach { (fx, fy, fr) ->
                        val center = Offset(size.width * fx, size.height * fy)
                        val radius = size.maxDimension * fr * (0.35f + p * 0.85f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.55f * (1f - p)),
                                    Color.Black.copy(alpha = 0.28f * (1f - p)),
                                    Color.Transparent,
                                ),
                                center = center, radius = radius,
                            ),
                            radius = radius, center = center,
                        )
                    }
                }
            }
            OpenEffect.CINEMA -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize()
                    .alpha(1f - p * 0.9f)
                    .graphicsLayer { val s = 1.1f - p * 0.1f; scaleX = s; scaleY = s })
                Canvas(Modifier.fillMaxSize()) {
                    val bar = size.height * 0.5f * (1f - p)
                    drawRect(Color.Black, size = Size(size.width, bar))
                    drawRect(Color.Black, topLeft = Offset(0f, size.height - bar),
                        size = Size(size.width, bar))
                }
            }
            OpenEffect.DIAGONAL -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - p * 0.85f))
                Canvas(Modifier.fillMaxSize()) {
                    val shift = size.width * 1.25f * p
                    val slant = size.width * 0.28f
                    val left = Path().apply {
                        moveTo(-shift, 0f); lineTo(size.width / 2 + slant - shift, 0f)
                        lineTo(size.width / 2 - slant - shift, size.height)
                        lineTo(-shift, size.height); close()
                    }
                    val right = Path().apply {
                        moveTo(size.width + shift, 0f)
                        lineTo(size.width / 2 + slant + shift, 0f)
                        lineTo(size.width / 2 - slant + shift, size.height)
                        lineTo(size.width + shift, size.height); close()
                    }
                    drawPath(left, Color.Black.copy(alpha = 0.92f))
                    drawPath(right, Color.Black.copy(alpha = 0.92f))
                }
            }
            OpenEffect.CIRCLE, OpenEffect.APERTURE -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - p * 0.8f))
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2, size.height / 2)
                    val maxR = hypot(size.width, size.height) / 2
                    val holeR = maxR * p
                    val path = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
                        addOval(androidx.compose.ui.geometry.Rect(
                            center.x - holeR, center.y - holeR,
                            center.x + holeR, center.y + holeR))
                    }
                    drawPath(path, Color.Black.copy(alpha = 0.94f))
                    if (effect == OpenEffect.APERTURE && holeR > 4f) {
                        // 光圈叶片感：洞口一圈刻度线
                        for (i in 0 until 12) {
                            val a = i * 30f * Math.PI.toFloat() / 180f
                            drawLine(
                                Color.White.copy(alpha = 0.5f * (1f - p)),
                                start = Offset(center.x + cos(a) * holeR, center.y + sin(a) * holeR),
                                end = Offset(center.x + cos(a) * (holeR + 26f),
                                    center.y + sin(a) * (holeR + 26f)),
                                strokeWidth = 3f,
                            )
                        }
                    }
                }
            }
            OpenEffect.BLINDS -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - p * 0.85f))
                Canvas(Modifier.fillMaxSize()) {
                    val rows = 9
                    val rowH = size.height / rows
                    for (i in 0 until rows) {
                        val local = (p * 1.5f - i * 0.06f).coerceIn(0f, 1f)
                        val h = rowH * (1f - local)
                        if (h > 0f) {
                            drawRect(
                                Color.Black.copy(alpha = 0.94f),
                                topLeft = Offset(0f, i * rowH),
                                size = Size(size.width, h),
                            )
                        }
                    }
                }
            }
            OpenEffect.STAR_GRID -> {
                PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - p * 0.85f))
                Canvas(Modifier.fillMaxSize()) {
                    val cols = 8; val rows = 5
                    val cw = size.width / cols; val ch = size.height / rows
                    for (r in 0 until rows) for (c in 0 until cols) {
                        val order = ((r * cols + c) * 37 % (cols * rows)).toFloat() / (cols * rows)
                        val local = ((p - order * 0.7f) / 0.3f).coerceIn(0f, 1f)
                        if (local < 1f) {
                            drawRect(
                                Color.Black.copy(alpha = 0.94f * (1f - local)),
                                topLeft = Offset(c * cw, r * ch),
                                size = Size(cw + 1f, ch + 1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterLayer(posterUrl: String?, title: String, modifier: Modifier) {
    if (!posterUrl.isNullOrBlank()) {
        AsyncImage(
            model = posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.background(Color.Black),
        )
    } else {
        Box(
            modifier.background(
                Brush.linearGradient(listOf(Color(0xFF2B2340), Color(0xFF101018)))
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (title.isNotBlank()) {
                Text(title, color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun FilmHoles(p: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val barW = size.width * 0.045f
        val alpha = (1f - p) * 0.95f
        drawRect(Color.Black.copy(alpha = alpha), size = Size(barW, size.height))
        drawRect(Color.Black.copy(alpha = alpha),
            topLeft = Offset(size.width - barW, 0f), size = Size(barW, size.height))
        val holeH = size.height / 12f
        for (i in 0 until 12) {
            val y = i * holeH + holeH * 0.25f
            drawRoundRect(
                Color.White.copy(alpha = alpha * 0.85f),
                topLeft = Offset(barW * 0.22f, y),
                size = Size(barW * 0.56f, holeH * 0.5f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
            )
            drawRoundRect(
                Color.White.copy(alpha = alpha * 0.85f),
                topLeft = Offset(size.width - barW * 0.78f, y),
                size = Size(barW * 0.56f, holeH * 0.5f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
            )
        }
    }
}
