package com.github.avbox.osc.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.util.OpenEffect
import com.github.avbox.osc.util.PlaybackPrefs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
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
 * 特效画面本体，播放页与设置页预览共用，保证预览与实际开播一致。
 * progress 0→1（调用方已用 FastOutSlowIn 缓动），内部再做分段重映射，
 * 让每种特效有自己的进出节奏，不线性生硬。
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
            OpenEffect.SOFT_FOCUS -> SoftFocusEffect(p, posterUrl, title)
            OpenEffect.FLIP_CARD -> FlipCardEffect(p, posterUrl, title)
            OpenEffect.POSTER_VINYL -> PosterVinylEffect(p, posterUrl, title)
            OpenEffect.FILMSTRIP -> FilmstripEffect(p, posterUrl, title)
            OpenEffect.CAT_SHADOW -> CatShadowEffect(p, posterUrl, title)
            OpenEffect.AURORA -> AuroraEffect(p, posterUrl, title)
            OpenEffect.FILM_LEAK -> FilmLeakEffect(p, posterUrl, title)
            OpenEffect.STARFIELD -> StarfieldEffect(p, posterUrl, title)
            OpenEffect.INK -> InkEffect(p, posterUrl, title)
            OpenEffect.CINEMA -> CinemaEffect(p, posterUrl, title)
            OpenEffect.DIAGONAL -> DiagonalEffect(p, posterUrl, title)
            OpenEffect.CIRCLE -> CircleEffect(p, posterUrl, title, aperture = false)
            OpenEffect.APERTURE -> CircleEffect(p, posterUrl, title, aperture = true)
            OpenEffect.BLINDS -> BlindsEffect(p, posterUrl, title)
            OpenEffect.STAR_GRID -> StarGridEffect(p, posterUrl, title)
            OpenEffect.INK_WAVE -> InkWaveEffect(p, posterUrl, title)
            OpenEffect.PARTICLE_GATHER -> ParticleGatherEffect(p, posterUrl, title)
            OpenEffect.LIGHT_BEAM -> LightBeamEffect(p, posterUrl, title)
            OpenEffect.DEPTH_PUSH -> DepthPushEffect(p, posterUrl, title)
            OpenEffect.SHARD_ASSEMBLE -> ShardAssembleEffect(p, posterUrl, title)
            OpenEffect.RIPPLE -> RippleEffect(p, posterUrl, title)
            OpenEffect.FLAME_EDGE -> FlameEdgeEffect(p, posterUrl, title)
            OpenEffect.STAR_VORTEX -> StarVortexEffect(p, posterUrl, title)
        }
    }
}

// ---------------------------------------------------------------------------
// 水墨挥毫（重点）：毛笔笔触遮罩擦除海报露出画面。
// 笔锋走向是一条 S 形行笔轨迹，分段描边、宽度起笔重收笔尖；
// 遮罩边缘带羽化层 + 飞白细丝，笔头有墨色晕染团，沿途墨点飞溅，
// 标题字墨迹显形后散去。不是矩形擦除，也不是简单渐变。
// ---------------------------------------------------------------------------

@Composable
private fun InkEffect(p: Float, posterUrl: String?, title: String) {
    // 行笔进度：略晚起笔、提前收笔，尾段时间留给余墨散去
    val sweep = smoothstep(0.02f, 0.78f, p)
    // 海报残角在行笔后段整体溶掉，避免四角留硬块
    val posterAlpha = 1f - smoothstep(0.68f, 1f, p)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .alpha(posterAlpha)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    val s = 1f + p * 0.05f
                    scaleX = s
                    scaleY = s
                }
                .drawWithContent {
                    drawContent()
                    if (sweep > 0f) {
                        val maxWidth = size.height * 0.66f
                        brushChunks(sweep, maxWidth) { segment, t, width ->
                            // 晕染羽化：两层更宽的半透明擦除，边缘墨色由浓到淡
                            drawPath(
                                segment, Color.Black, alpha = 0.13f,
                                style = brushStroke(width * 1.34f),
                                blendMode = BlendMode.DstOut,
                            )
                            drawPath(
                                segment, Color.Black, alpha = 0.30f,
                                style = brushStroke(width * 1.16f),
                                blendMode = BlendMode.DstOut,
                            )
                            // 主笔触：实擦
                            drawPath(
                                segment, Color.Black,
                                style = brushStroke(width),
                                blendMode = BlendMode.DstOut,
                            )
                            // 飞白：笔触边缘断续的细丝，半擦出干笔毛边
                            for (strand in 0 until 4) {
                                val seed = (t * 97f).toInt() * 7 + strand * 31
                                if (hash01(seed) < 0.38f) continue
                                val side = if (strand < 2) -1f else 1f
                                val dy = side * width * (0.40f + 0.10f * (strand % 2))
                                val dry = Path().apply { addPath(segment, Offset(0f, dy)) }
                                drawPath(
                                    dry, Color.Black, alpha = 0.42f,
                                    style = brushStroke(max(width * 0.15f, 1.5f)),
                                    blendMode = BlendMode.DstOut,
                                )
                            }
                        }
                    }
                },
        ) {
            PosterLayer(posterUrl, title, Modifier.fillMaxSize())
        }
        // 宣纸暖晕 + 笔锋墨边 + 墨点飞溅 + 笔头晕染团
        Canvas(Modifier.fillMaxSize()) {
            val washAlpha = (1f - p) * 0.20f
            if (washAlpha > 0.01f) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF3E5C8).copy(alpha = washAlpha * 0.55f),
                            Color(0xFF1A140E).copy(alpha = washAlpha),
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.46f),
                        radius = size.maxDimension * 0.72f,
                    ),
                )
            }
            if (sweep <= 0f) return@Canvas
            val maxWidth = size.height * 0.66f
            val inkFade = 1f - smoothstep(0.72f, 1f, p)
            // 墨边：沿笔触两侧的浓墨细线，断续如干笔拖痕
            brushChunks(sweep, maxWidth) { segment, t, width ->
                for (side in -1..1 step 2) {
                    val seed = (t * 89f).toInt() * 13 + if (side < 0) 3 else 17
                    if (hash01(seed) < 0.30f) continue
                    val dy = side * width * 0.53f
                    val edge = Path().apply { addPath(segment, Offset(0f, dy)) }
                    drawPath(
                        edge,
                        Color(0xFF14100C),
                        alpha = 0.55f * inkFade,
                        style = brushStroke(max(width * 0.055f, 1.2f)),
                    )
                }
            }
            // 笔头晕染：行笔处一团扩散的湿墨
            val measure = PathMeasure().apply { setPath(inkBrushPath(size), false) }
            val head = measure.getPosition(measure.length * sweep.coerceIn(0f, 1f))
            val bloomR = size.height * (0.16f + 0.20f * sweep)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF100D0A).copy(alpha = 0.42f * inkFade),
                        Color(0xFF100D0A).copy(alpha = 0.16f * inkFade),
                        Color.Transparent,
                    ),
                    center = head,
                    radius = bloomR,
                ),
                radius = bloomR,
                center = head,
            )
            // 墨点飞溅：沿轨迹洒落，笔过之后才出现，随后散去
            for (i in 0 until 30) {
                val t = hash01(i * 41 + 5)
                if (t > sweep) continue
                val base = measure.getPosition(measure.length * t)
                val ang = hash01(i * 53 + 9) * PI.toFloat() * 2f
                val dist = size.height * (0.10f + hash01(i * 67 + 3) * 0.30f)
                val dot = Offset(
                    base.x + cos(ang) * dist,
                    base.y + sin(ang) * dist * 0.7f,
                )
                val r = 1.2f + hash01(i * 71 + 7) * size.height * 0.008f
                drawCircle(
                    Color(0xFF14100C),
                    radius = r,
                    center = dot,
                    alpha = 0.65f * inkFade,
                )
            }
        }
        // 标题字墨迹显形：由糊到清浮现，尾段散去
        if (title.isNotBlank()) {
            val appear = smoothstep(0.12f, 0.38f, p)
            val titleAlpha = appear * (1f - smoothstep(0.72f, 0.96f, p))
            if (titleAlpha > 0.01f) {
                Text(
                    text = title,
                    color = Color.White.copy(alpha = titleAlpha * 0.92f),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = titleAlpha * 0.75f),
                            offset = Offset(0f, 2f),
                            blurRadius = 10f,
                        ),
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 54.dp, start = 24.dp, end = 24.dp)
                        .blur(((1f - appear) * 7f).dp),
                )
            }
        }
    }
}

/** 毛笔行笔轨迹：左下起笔、S 形行至右上收笔。 */
private fun inkBrushPath(size: Size, yOffset: Float = 0f): Path {
    val w = size.width
    val h = size.height
    return Path().apply {
        moveTo(-0.10f * w, 0.64f * h + yOffset)
        cubicTo(
            0.24f * w, 0.30f * h + yOffset,
            0.42f * w, 0.80f * h + yOffset,
            0.60f * w, 0.50f * h + yOffset,
        )
        cubicTo(
            0.76f * w, 0.24f * h + yOffset,
            0.92f * w, 0.68f * h + yOffset,
            1.10f * w, 0.38f * h + yOffset,
        )
    }
}

private fun brushStroke(width: Float): Stroke =
    Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/**
 * 沿笔触轨迹分段回调（每段给出子路径、段中点进度 t、该处笔宽）。
 * 笔宽曲线：起笔顿笔最重，行笔渐收，收笔成尖。
 * 分段数克制（24 段），900ms 内每帧绘制量可控。
 */
private inline fun DrawScope.brushChunks(
    sweep: Float,
    maxWidth: Float,
    action: (segment: Path, t: Float, width: Float) -> Unit,
) {
    val measure = PathMeasure().apply { setPath(inkBrushPath(size), false) }
    val length = measure.length
    if (length <= 0f) return
    val chunks = 24
    for (i in 0 until chunks) {
        val t0 = i.toFloat() / chunks
        if (t0 >= sweep) break
        val t1 = min((i + 1).toFloat() / chunks, sweep)
        val segment = Path()
        if (!measure.getSegment(length * t0, length * t1, segment, true)) continue
        val t = (t0 + t1) / 2f
        val taper = 0.16f + 0.84f * Math.pow((1f - t).toDouble(), 0.55).toFloat()
        val press = 0.92f + 0.08f * sin(t * PI.toFloat() * 2.2f)
        action(segment, t, maxWidth * taper * press)
    }
}

// ---------------------------------------------------------------------------
// 海报动效
// ---------------------------------------------------------------------------

@Composable
private fun PosterVinylEffect(p: Float, posterUrl: String?, title: String) {
    val spin = easeOutCubic(p)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFF2A2A33).copy(alpha = (1f - p) * 0.92f),
                            Color.Black.copy(alpha = (1f - p) * 0.96f),
                        ),
                    ),
                ),
        )
        val disc = Modifier
            .align(Alignment.Center)
            .fillMaxHeight(0.94f)
            .aspectRatio(1f)
            .alpha(1f - smoothstep(0.55f, 1f, p))
            .graphicsLayer {
                rotationZ = spin * 200f
                val s = 1f - easeOutCubic(p) * 0.52f
                scaleX = s
                scaleY = s
            }
        PosterLayer(
            posterUrl, title,
            disc.clip(androidx.compose.foundation.shape.CircleShape),
        )
        // 唱片纹路 + 高光 + 中心标，随盘一起转
        Canvas(disc) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f
            for (i in 1..7) {
                drawCircle(
                    Color.Black,
                    radius = radius * (0.34f + i * 0.09f),
                    center = center,
                    alpha = 0.20f,
                    style = Stroke(width = 1.4f),
                )
            }
            drawArc(
                Color.White,
                startAngle = -52f,
                sweepAngle = 74f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.86f, center.y - radius * 0.86f),
                size = Size(radius * 1.72f, radius * 1.72f),
                alpha = 0.34f,
                style = Stroke(width = radius * 0.10f, cap = StrokeCap.Round),
            )
            drawArc(
                Color.White,
                startAngle = 128f,
                sweepAngle = 54f,
                useCenter = false,
                topLeft = Offset(center.x - radius * 0.70f, center.y - radius * 0.70f),
                size = Size(radius * 1.40f, radius * 1.40f),
                alpha = 0.20f,
                style = Stroke(width = radius * 0.07f, cap = StrokeCap.Round),
            )
            drawCircle(Color(0xFF191920), radius = radius * 0.20f, center = center, alpha = 0.92f)
            drawCircle(
                Color.White, radius = radius * 0.20f, center = center,
                alpha = 0.35f, style = Stroke(width = 1.6f),
            )
            drawCircle(Color.Black, radius = radius * 0.045f, center = center)
        }
    }
}

@Composable
private fun FlipCardEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.42f * sin(p * PI.toFloat())),
                        ),
                    ),
                ),
        )
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.62f, 1f, p))
                .graphicsLayer {
                    rotationY = easeOutCubic(p) * 84f
                    rotationX = sin(p * PI.toFloat()) * 4f
                    cameraDistance = 13f * density
                    val s = 1f - p * 0.10f
                    scaleX = s
                    scaleY = s
                    shadowElevation = 24f * sin(p * PI.toFloat())
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val shade = sin(p * PI.toFloat())
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.38f * shade),
                    ),
                ),
            )
            val edgeX = size.width * (0.5f + 0.5f * cos(p * PI.toFloat() * 0.94f))
            drawLine(
                Color.White,
                start = Offset(edgeX, size.height * 0.06f),
                end = Offset(edgeX, size.height * 0.94f),
                strokeWidth = 2.4f,
                cap = StrokeCap.Round,
                alpha = 0.55f * shade,
            )
        }
    }
}

@Composable
private fun FilmstripEffect(p: Float, posterUrl: String?, title: String) {
    val travel = easeOutCubic(p)
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.6f, 1f, p))
                .graphicsLayer {
                    translationX = -travel * size.width * 0.72f
                    scaleX = 1.05f
                    scaleY = 1.05f
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val frameW = size.width * 0.72f
            val offset = -travel * size.width * 0.72f
            var x = offset % frameW
            while (x < size.width) {
                drawLine(
                    Color.Black,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = size.width * 0.012f,
                    alpha = (1f - p) * 0.9f,
                )
                drawLine(
                    Color.White,
                    start = Offset(x + size.width * 0.008f, 0f),
                    end = Offset(x + size.width * 0.008f, size.height),
                    strokeWidth = 1.4f,
                    alpha = (1f - p) * 0.28f,
                )
                x += frameW
            }
            drawRect(
                brush = Brush.radialGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = (1f - p) * 0.45f)),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.maxDimension * 0.72f,
                ),
            )
        }
        FilmHoles(p)
    }
}

// ---------------------------------------------------------------------------
// CatTV精选
// ---------------------------------------------------------------------------

@Composable
private fun CatShadowEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (1f - p) * 0.92f)))
        PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha((1f - p) * 0.5f))
        Canvas(Modifier.fillMaxSize()) {
            val appear = smoothstep(0.04f, 0.34f, p)
            val fade = 1f - smoothstep(0.68f, 1f, p)
            val alpha = appear * fade
            if (alpha <= 0.01f) return@Canvas
            val cx = size.width / 2f
            // 弹跳入场：猫头从下方弹起、过冲回落，再随尾段上浮散去
            val bounce = easeOutBack(smoothstep(0.02f, 0.42f, p))
            val cy = size.height * (0.5f + 0.16f * (1f - bounce) - 0.05f * smoothstep(0.68f, 1f, p))
            val r = size.minDimension * (0.20f + 0.10f * easeOutCubic(p)) * (0.72f + 0.28f * bounce)
            val head = catHeadPath(cx, cy, r)
            drawPath(head, Color(0xFFFF9EC4), alpha = 0.16f * alpha, style = Stroke(width = r * 0.22f, join = StrokeJoin.Round))
            drawPath(head, Color(0xFF14101A), alpha = 0.55f * alpha)
            drawPath(head, Color(0xFFFFC7DC), alpha = 0.95f * alpha, style = Stroke(width = max(r * 0.035f, 2f), join = StrokeJoin.Round))
            val eyeY = cy - r * 0.08f
            // 眨眼：中段眼睛压成弯线再睁开
            val blink = 1f - 0.85f * sin(smoothstep(0.42f, 0.62f, p) * PI.toFloat())
            for (side in -1..1 step 2) {
                drawOval(
                    Color(0xFFFFE3EE),
                    topLeft = Offset(cx + side * r * 0.36f - r * 0.075f, eyeY - r * 0.075f * blink),
                    size = Size(r * 0.15f, r * 0.15f * blink),
                    alpha = alpha,
                )
            }
            // 周围星光闪烁 + 小爪印逐个浮现
            for (i in 0 until 18) {
                val a = hash01(i * 41 + 6) * PI.toFloat() * 2f
                val dist = r * (1.35f + hash01(i * 53) * 1.1f)
                val sx = cx + cos(a) * dist
                val sy = cy + sin(a) * dist * 0.8f
                val tw = 0.35f + 0.65f * (0.5f + 0.5f * sin(p * 11f + i * 1.9f))
                val arm = r * 0.09f * tw
                drawLine(Color(0xFFFFE3EE), Offset(sx - arm, sy), Offset(sx + arm, sy),
                    strokeWidth = 1.6f, cap = StrokeCap.Round, alpha = alpha * tw)
                drawLine(Color(0xFFFFE3EE), Offset(sx, sy - arm), Offset(sx, sy + arm),
                    strokeWidth = 1.6f, cap = StrokeCap.Round, alpha = alpha * tw)
            }
            for (i in 0 until 5) {
                val appearPaw = smoothstep(0.15f + i * 0.11f, 0.3f + i * 0.11f, p)
                if (appearPaw <= 0f) continue
                val px = cx + (i - 2) * r * 0.85f
                val py = cy + r * (1.35f + (i % 2) * 0.28f)
                val pr = r * 0.11f * appearPaw
                drawOval(Color(0xFFFFC7DC), topLeft = Offset(px - pr, py - pr * 0.8f),
                    size = Size(pr * 2f, pr * 1.6f), alpha = 0.8f * alpha * appearPaw)
                for (toe in -1..1) {
                    drawCircle(Color(0xFFFFC7DC), radius = pr * 0.42f,
                        center = Offset(px + toe * pr * 0.95f, py - pr * 1.15f),
                        alpha = 0.8f * alpha * appearPaw)
                }
            }
            val nose = Path().apply {
                moveTo(cx - r * 0.09f, cy + r * 0.22f)
                lineTo(cx + r * 0.09f, cy + r * 0.22f)
                lineTo(cx, cy + r * 0.34f)
                close()
            }
            drawPath(nose, Color(0xFFFF9EC4), alpha = alpha)
            for (side in -1..1 step 2) {
                for (i in 0 until 3) {
                    val y0 = cy + r * (0.16f + i * 0.14f)
                    drawLine(
                        Color.White,
                        start = Offset(cx + side * r * 0.52f, y0),
                        end = Offset(cx + side * r * 1.12f, y0 + (i - 1) * r * 0.10f),
                        strokeWidth = max(r * 0.022f, 1.2f),
                        cap = StrokeCap.Round,
                        alpha = 0.75f * alpha,
                    )
                }
            }
        }
    }
}

private fun catHeadPath(cx: Float, cy: Float, r: Float): Path = Path().apply {
    moveTo(cx - r * 0.78f, cy - r * 0.38f)
    lineTo(cx - r * 0.92f, cy - r * 1.08f)
    lineTo(cx - r * 0.28f, cy - r * 0.78f)
    cubicTo(
        cx - r * 0.10f, cy - r * 0.88f,
        cx + r * 0.10f, cy - r * 0.88f,
        cx + r * 0.28f, cy - r * 0.78f,
    )
    lineTo(cx + r * 0.92f, cy - r * 1.08f)
    lineTo(cx + r * 0.78f, cy - r * 0.38f)
    cubicTo(
        cx + r * 1.02f, cy + r * 0.30f,
        cx + r * 0.58f, cy + r * 0.92f,
        cx, cy + r * 0.92f,
    )
    cubicTo(
        cx - r * 0.58f, cy + r * 0.92f,
        cx - r * 1.02f, cy + r * 0.30f,
        cx - r * 0.78f, cy - r * 0.38f,
    )
    close()
}

@Composable
private fun AuroraEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - smoothstep(0.25f, 1f, p)))
        Canvas(Modifier.fillMaxSize()) {
            val fade = sin(min(p * 1.15f, 1f) * PI.toFloat())
            val ribbons = listOf(
                Triple(Color(0xFF37E6A0), 0.30f, 0.050f),
                Triple(Color(0xFF4FC3FF), 0.44f, 0.040f),
                Triple(Color(0xFF7B5CFF), 0.58f, 0.046f),
                Triple(Color(0xFFFF5CA8), 0.70f, 0.034f),
            )
            ribbons.forEachIndexed { index, (color, baseY, amp) ->
                val path = Path()
                val steps = 42
                for (i in 0..steps) {
                    val fx = i.toFloat() / steps
                    val x = fx * size.width
                    val wave = sin((fx * 2.1f + p * 1.6f + index * 0.35f) * PI.toFloat() * 2f)
                    val y = size.height * (baseY + amp * wave) -
                        size.height * 0.16f * easeOutCubic(p)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path, color,
                    alpha = 0.16f * fade,
                    style = Stroke(width = size.height * 0.11f, cap = StrokeCap.Round),
                )
                drawPath(
                    path, color,
                    alpha = 0.42f * fade,
                    style = Stroke(width = size.height * 0.045f, cap = StrokeCap.Round),
                )
                drawPath(
                    path, Color.White,
                    alpha = 0.30f * fade,
                    style = Stroke(width = size.height * 0.012f, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
private fun StarfieldEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.2f, 0.95f, p))
                .graphicsLayer {
                    val s = 1f + easeOutCubic(p) * 0.38f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = hypot(cx, cy)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color(0xFF8FB7FF).copy(alpha = 0.30f * sin(p * PI.toFloat())),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = size.minDimension * 0.42f,
                ),
                radius = size.minDimension * 0.42f,
                center = Offset(cx, cy),
            )
            for (i in 0 until 110) {
                val angle = hash01(i * 37 + 1) * PI.toFloat() * 2f
                val seedDist = 0.06f + hash01(i * 53 + 7) * 0.94f
                val r0 = seedDist * maxR * (0.18f + easeOutCubic(p) * 1.05f)
                if (r0 > maxR * 1.05f) continue
                val dx = cos(angle)
                val dy = sin(angle)
                val len = (6f + p * 110f) * seedDist
                val twinkle = 0.55f + 0.45f * sin((p * 6f + hash01(i * 71) * 6.28f))
                val alpha = (1f - smoothstep(0.72f, 1f, p)) * twinkle
                drawLine(
                    Color.White,
                    start = Offset(cx + dx * r0, cy + dy * r0),
                    end = Offset(cx + dx * (r0 + len), cy + dy * (r0 + len)),
                    strokeWidth = 1f + seedDist * 2.2f,
                    cap = StrokeCap.Round,
                    alpha = alpha * 0.9f,
                )
                drawCircle(
                    Color.White,
                    radius = 1f + seedDist * 1.8f,
                    center = Offset(cx + dx * (r0 + len), cy + dy * (r0 + len)),
                    alpha = alpha,
                )
            }
        }
    }
}

@Composable
private fun CircleEffect(p: Float, posterUrl: String?, title: String, aperture: Boolean) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.55f, 1f, p))
                .graphicsLayer {
                    val s = 1.06f - easeOutCubic(p) * 0.06f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = hypot(size.width, size.height) / 2f
            val holeR = maxR * easeOutCubic(smoothstep(0.04f, 0.96f, p))
            val path = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                addOval(Rect(center.x - holeR, center.y - holeR, center.x + holeR, center.y + holeR))
            }
            drawPath(path, Color.Black, alpha = 0.95f)
            if (holeR <= 4f) return@Canvas
            if (aperture) {
                val blades = 9
                val rotate = easeOutCubic(p) * 46f
                for (i in 0 until blades) {
                    val a0 = (i * 360f / blades + rotate) * PI.toFloat() / 180f
                    val a1 = a0 + 52f * PI.toFloat() / 180f
                    val blade = Path().apply {
                        moveTo(center.x + cos(a0) * holeR, center.y + sin(a0) * holeR)
                        lineTo(
                            center.x + cos(a0) * (holeR + size.minDimension * 0.30f),
                            center.y + sin(a0) * (holeR + size.minDimension * 0.30f),
                        )
                        lineTo(
                            center.x + cos(a1) * (holeR + size.minDimension * 0.30f),
                            center.y + sin(a1) * (holeR + size.minDimension * 0.30f),
                        )
                        lineTo(center.x + cos(a1) * holeR, center.y + sin(a1) * holeR)
                        close()
                    }
                    drawPath(blade, Color(0xFF101014), alpha = 0.55f * (1f - p))
                    drawLine(
                        Color.White,
                        start = Offset(center.x + cos(a0) * holeR, center.y + sin(a0) * holeR),
                        end = Offset(
                            center.x + cos(a0) * (holeR + size.minDimension * 0.30f),
                            center.y + sin(a0) * (holeR + size.minDimension * 0.30f),
                        ),
                        strokeWidth = 2f,
                        alpha = 0.45f * (1f - p),
                    )
                }
                drawCircle(
                    Color.White, radius = holeR, center = center,
                    alpha = 0.65f * (1f - p), style = Stroke(width = 2.6f),
                )
            } else {
                drawCircle(
                    Color.White, radius = holeR + 10f, center = center,
                    alpha = 0.28f * (1f - p), style = Stroke(width = 10f),
                )
                drawCircle(
                    Color.White, radius = holeR + 26f, center = center,
                    alpha = 0.12f * (1f - p), style = Stroke(width = 16f),
                )
                drawCircle(
                    Color.White, radius = holeR, center = center,
                    alpha = 0.55f * (1f - p), style = Stroke(width = 2.2f),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 电影感
// ---------------------------------------------------------------------------

@Composable
private fun CinemaEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.5f, 1f, p))
                .graphicsLayer {
                    val s = 1.10f - easeOutCubic(p) * 0.10f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val bar = size.height * 0.5f * (1f - easeOutCubic(smoothstep(0.03f, 0.97f, p)))
            if (bar <= 0f) return@Canvas
            val folds = 26
            val foldW = size.width / folds
            for (i in 0 until folds) {
                val shade = 0.5f + 0.5f * sin(i * PI.toFloat() * 0.9f + p * 2f)
                val color = Color(
                    red = 0.05f + shade * 0.10f,
                    green = 0.03f + shade * 0.05f,
                    blue = 0.05f + shade * 0.07f,
                )
                drawRect(color, topLeft = Offset(i * foldW, 0f), size = Size(foldW + 1f, bar))
                drawRect(
                    color,
                    topLeft = Offset(i * foldW, size.height - bar),
                    size = Size(foldW + 1f, bar),
                )
            }
            val trimAlpha = 0.85f * (1f - p)
            drawLine(
                Color(0xFFD9A441),
                start = Offset(0f, bar), end = Offset(size.width, bar),
                strokeWidth = 2.6f, alpha = trimAlpha,
            )
            drawLine(
                Color(0xFFD9A441),
                start = Offset(0f, size.height - bar), end = Offset(size.width, size.height - bar),
                strokeWidth = 2.6f, alpha = trimAlpha,
            )
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f * (1f - p))),
                    startY = bar, endY = bar + size.height * 0.08f,
                ),
                topLeft = Offset(0f, bar),
                size = Size(size.width, size.height * 0.08f),
            )
        }
    }
}

@Composable
private fun SoftFocusEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.15f, 1f, p))
                .blur((easeOutCubic(p) * 26f).dp)
                .graphicsLayer {
                    val s = 1f + easeOutCubic(p) * 0.05f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val glow = sin(p * PI.toFloat())
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color(0xFFFFF2DF).copy(alpha = 0.34f * glow),
                        Color.Transparent,
                    ),
                    center = Offset(size.width / 2f, size.height * 0.44f),
                    radius = size.maxDimension * (0.34f + p * 0.30f),
                ),
                radius = size.maxDimension * (0.34f + p * 0.30f),
                center = Offset(size.width / 2f, size.height * 0.44f),
            )
            // 漂移光斑：大小不一的 bokeh 缓缓上浮横移，焦外感拉满
            val bokehColors = listOf(Color(0xFFFFD9A8), Color(0xFFFFB7C9), Color(0xFFBFE0FF), Color.White)
            for (i in 0 until 26) {
                val bx = (hash01(i * 43 + 4) + p * 0.05f * (hash01(i * 59) - 0.3f)) * size.width
                val by = (hash01(i * 67 + 8) - p * 0.10f) * size.height
                val br = size.minDimension * (0.025f + hash01(i * 73) * 0.075f) * (0.7f + p * 0.6f)
                drawCircle(
                    bokehColors[i % bokehColors.size],
                    radius = br,
                    center = Offset(bx, by),
                    alpha = 0.16f * glow * (0.5f + hash01(i * 83) * 0.5f),
                )
                drawCircle(
                    bokehColors[i % bokehColors.size],
                    radius = br,
                    center = Offset(bx, by),
                    alpha = 0.22f * glow,
                    style = Stroke(width = 1.4f),
                )
            }
            // 对焦环：自大而小收拢对焦，合焦瞬间闪一下
            val focus = smoothstep(0.08f, 0.72f, p)
            val focusR = size.minDimension * (0.34f - 0.20f * easeOutCubic(focus))
            val focusAlpha = (1f - smoothstep(0.74f, 0.95f, p)) * smoothstep(0f, 0.15f, p)
            drawCircle(
                Color.White, radius = focusR,
                center = Offset(size.width / 2f, size.height * 0.46f),
                alpha = 0.55f * focusAlpha, style = Stroke(width = 2f),
            )
            for (k in 0 until 4) {
                val a = k * PI.toFloat() / 2f + PI.toFloat() / 4f
                val fx = size.width / 2f + cos(a) * focusR
                val fy = size.height * 0.46f + sin(a) * focusR
                drawCircle(Color.White, radius = 3f, center = Offset(fx, fy), alpha = 0.8f * focusAlpha)
            }
        }
    }
}

@Composable
private fun FilmLeakEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - smoothstep(0.3f, 1f, p)))
        Canvas(Modifier.fillMaxSize()) {
            val sweep = size.width * (easeOutCubic(p) * 1.55f - 0.28f)
            val fade = sin(min(p * 1.2f, 1f) * PI.toFloat())
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFFF5A1A).copy(alpha = 0.55f * fade),
                        Color(0xFFFFB03A).copy(alpha = 0.62f * fade),
                        Color(0xFFFFE9A8).copy(alpha = 0.50f * fade),
                        Color.Transparent,
                    ),
                    startX = sweep - size.width * 0.38f,
                    endX = sweep + size.width * 0.38f,
                ),
            )
            val source = Offset(sweep, size.height * 0.30f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color(0xFFFFF3C4).copy(alpha = 0.75f * fade),
                        Color(0xFFFF7A1A).copy(alpha = 0.35f * fade),
                        Color.Transparent,
                    ),
                    center = source,
                    radius = size.height * 0.55f,
                ),
                radius = size.height * 0.55f,
                center = source,
            )
            for (i in 0 until 80) {
                val x = hash01(i * 43 + 2) * size.width
                val y = hash01(i * 59 + 11) * size.height
                drawCircle(
                    Color.White,
                    radius = 0.8f + hash01(i * 73) * 1.4f,
                    center = Offset(x, y),
                    alpha = 0.20f * fade * hash01(i * 83 + 4),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 经典
// ---------------------------------------------------------------------------

@Composable
private fun DiagonalEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - smoothstep(0.45f, 1f, p)))
        Canvas(Modifier.fillMaxSize()) {
            val shift = size.width * 1.28f * easeOutCubic(smoothstep(0.02f, 0.98f, p))
            val slant = size.width * 0.28f
            val left = Path().apply {
                moveTo(-shift, 0f)
                lineTo(size.width / 2f + slant - shift, 0f)
                lineTo(size.width / 2f - slant - shift, size.height)
                lineTo(-shift, size.height)
                close()
            }
            val right = Path().apply {
                moveTo(size.width + shift, 0f)
                lineTo(size.width / 2f + slant + shift, 0f)
                lineTo(size.width / 2f - slant + shift, size.height)
                lineTo(size.width + shift, size.height)
                close()
            }
            val panelBrush = Brush.linearGradient(
                listOf(Color(0xFF17171F), Color(0xFF050507)),
            )
            drawPath(left, panelBrush, alpha = 0.96f)
            drawPath(right, panelBrush, alpha = 0.96f)
            val edgeAlpha = 0.65f * (1f - p)
            drawLine(
                Color.White,
                start = Offset(size.width / 2f + slant - shift, 0f),
                end = Offset(size.width / 2f - slant - shift, size.height),
                strokeWidth = 2.4f, alpha = edgeAlpha,
            )
            drawLine(
                Color.White,
                start = Offset(size.width / 2f + slant + shift, 0f),
                end = Offset(size.width / 2f - slant + shift, size.height),
                strokeWidth = 2.4f, alpha = edgeAlpha,
            )
            // 斜边流光：一道亮点沿两条斜边自上而下跑
            val runner = smoothstep(0.08f, 0.9f, p)
            for (side in -1..1 step 2) {
                val ex = size.width / 2f + slant - side * shift +
                    (if (side < 0) 0f else 2f * slant)
                val rx = ex - 2f * slant * runner
                val ry = size.height * runner
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.85f * (1f - p)), Color.Transparent),
                        center = Offset(rx, ry),
                        radius = size.height * 0.09f,
                    ),
                    radius = size.height * 0.09f,
                    center = Offset(rx, ry),
                )
            }
        }
    }
}

@Composable
private fun BlindsEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - smoothstep(0.45f, 1f, p)))
        Canvas(Modifier.fillMaxSize()) {
            val rows = 9
            val rowH = size.height / rows
            for (i in 0 until rows) {
                val local = smoothstep(0f, 1f, (p * 1.45f - i * 0.055f).coerceIn(0f, 1f))
                val h = rowH * (1f - easeOutCubic(local))
                if (h <= 0f) continue
                val top = i * rowH
                // 交替方向横向滑出，百叶翻开更有动作
                val slideX = (if (i % 2 == 0) 1f else -1f) * size.width * 0.16f * easeOutCubic(local)
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF23232C), Color(0xFF070709)),
                        startY = top, endY = top + h,
                    ),
                    topLeft = Offset(slideX - size.width * 0.08f, top),
                    size = Size(size.width * 1.16f, h),
                    alpha = 0.96f,
                )
                drawLine(
                    Color.White,
                    start = Offset(0f, top + h),
                    end = Offset(size.width, top + h),
                    strokeWidth = 1.6f,
                    alpha = 0.35f * (1f - local),
                )
            }
        }
    }
}

@Composable
private fun StarGridEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - smoothstep(0.45f, 1f, p)))
        Canvas(Modifier.fillMaxSize()) {
            val cols = 8
            val rows = 5
            val cw = size.width / cols
            val ch = size.height / rows
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val order = ((r * cols + c) * 37 % (cols * rows)).toFloat() / (cols * rows)
                    val local = smoothstep(0f, 1f, ((p - order * 0.68f) / 0.32f).coerceIn(0f, 1f))
                    if (local >= 1f) continue
                    val insetX = cw * 0.5f * easeOutCubic(local)
                    val insetY = ch * 0.5f * easeOutCubic(local)
                    drawRoundRect(
                        Color(0xFF0B0B10),
                        topLeft = Offset(c * cw + insetX, r * ch + insetY),
                        size = Size(max(cw - insetX * 2f, 0f), max(ch - insetY * 2f, 0f)),
                        cornerRadius = CornerRadius(10f * local, 10f * local),
                        alpha = 0.96f * (1f - local * 0.55f),
                    )
                    if (local in 0.25f..0.9f) {
                        val cx = c * cw + cw / 2f
                        val cy = r * ch + ch / 2f
                        val arm = min(cw, ch) * 0.20f * sin(local * PI.toFloat())
                        val sparkAlpha = 0.8f * sin(local * PI.toFloat())
                        drawLine(
                            Color.White,
                            start = Offset(cx - arm, cy), end = Offset(cx + arm, cy),
                            strokeWidth = 1.8f, cap = StrokeCap.Round, alpha = sparkAlpha,
                        )
                        drawLine(
                            Color.White,
                            start = Offset(cx, cy - arm), end = Offset(cx, cy + arm),
                            strokeWidth = 1.8f, cap = StrokeCap.Round, alpha = sparkAlpha,
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 动态（2026-12-31 新增）：动作感强，海报遮罩以运动方式让出画面。
// 全部 Canvas/graphicsLayer，粒子数克制，结束由 progress>=1 整层移除。
// ---------------------------------------------------------------------------

/** 墨浪翻涌：水墨系加强——墨浪前锋自左向右翻卷擦除海报，浪头带飞沫墨点。 */
@Composable
private fun InkWaveEffect(p: Float, posterUrl: String?, title: String) {
    val sweep = smoothstep(0.02f, 0.86f, p)
    val posterAlpha = 1f - smoothstep(0.78f, 1f, p)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .alpha(posterAlpha)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                    val s = 1f + p * 0.04f
                    scaleX = s
                    scaleY = s
                }
                .drawWithContent {
                    drawContent()
                    if (sweep <= 0f) return@drawWithContent
                    // 浪前锋：竖直波浪边，振幅随浪头翻卷呼吸
                    val frontX = size.width * (sweep * 1.25f - 0.12f)
                    val amp = size.width * 0.055f * (0.7f + 0.3f * sin(p * PI.toFloat() * 3f))
                    fun wavePath(extra: Float): Path = Path().apply {
                        moveTo(-size.width * 0.05f, -size.height * 0.05f)
                        val steps = 28
                        for (i in 0..steps) {
                            val fy = i.toFloat() / steps
                            val y = fy * size.height * 1.1f - size.height * 0.05f
                            val x = frontX + extra +
                                sin((fy * 3.2f + p * 2.4f) * PI.toFloat() * 2f) * amp +
                                sin((fy * 7.5f - p * 3.6f) * PI.toFloat() * 2f) * amp * 0.35f
                            lineTo(x, y)
                        }
                        lineTo(-size.width * 0.05f, size.height * 1.05f)
                        close()
                    }
                    drawPath(wavePath(size.width * 0.045f), Color.Black, alpha = 0.28f, blendMode = BlendMode.DstOut)
                    drawPath(wavePath(size.width * 0.02f), Color.Black, alpha = 0.55f, blendMode = BlendMode.DstOut)
                    drawPath(wavePath(0f), Color.Black, blendMode = BlendMode.DstOut)
                },
        ) {
            PosterLayer(posterUrl, title, Modifier.fillMaxSize())
        }
        Canvas(Modifier.fillMaxSize()) {
            val fade = 1f - smoothstep(0.74f, 1f, p)
            if (fade <= 0.01f || sweep <= 0f) return@Canvas
            val frontX = size.width * (sweep * 1.25f - 0.12f)
            val amp = size.width * 0.055f * (0.7f + 0.3f * sin(p * PI.toFloat() * 3f))
            // 浪头浓墨边
            val crest = Path()
            val steps = 28
            for (i in 0..steps) {
                val fy = i.toFloat() / steps
                val y = fy * size.height
                val x = frontX +
                    sin((fy * 3.2f + p * 2.4f) * PI.toFloat() * 2f) * amp +
                    sin((fy * 7.5f - p * 3.6f) * PI.toFloat() * 2f) * amp * 0.35f
                if (i == 0) crest.moveTo(x, y) else crest.lineTo(x, y)
            }
            drawPath(crest, Color(0xFF14100C), alpha = 0.75f * fade, style = brushStroke(size.height * 0.016f))
            drawPath(crest, Color(0xFF3A2E20), alpha = 0.35f * fade, style = brushStroke(size.height * 0.045f))
            // 飞沫墨点：浪头前方溅出，带抛物线下落
            for (i in 0 until 42) {
                val seed = hash01(i * 47 + 3)
                val fy = hash01(i * 59 + 8)
                val born = seed * 0.8f
                if (p < born) continue
                val age = ((p - born) / 0.35f).coerceIn(0f, 1f)
                val x = frontX + size.width * (0.01f + seed * 0.10f) * age
                val y = fy * size.height - size.height * 0.05f * sin(age * PI.toFloat()) +
                    size.height * 0.06f * age * age
                drawCircle(
                    Color(0xFF14100C),
                    radius = 1.2f + hash01(i * 67) * size.height * 0.007f,
                    center = Offset(x, y),
                    alpha = 0.7f * fade * (1f - age * 0.6f),
                )
            }
        }
    }
}

/** 粒子汇聚：星尘自四周螺旋汇入中心成光环，随后散开让出画面。 */
@Composable
private fun ParticleGatherEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.35f, 0.95f, p))
                .graphicsLayer {
                    val s = 0.94f + easeOutCubic(p) * 0.10f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = hypot(cx, cy)
            val gather = smoothstep(0.02f, 0.62f, p)
            val burst = smoothstep(0.62f, 1f, p)
            val ringR = size.minDimension * (0.30f - 0.10f * gather + 0.55f * burst)
            val fade = (1f - smoothstep(0.8f, 1f, p)) * smoothstep(0f, 0.12f, p)
            if (fade <= 0.01f) return@Canvas
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFBFD8FF).copy(alpha = 0.40f * fade * gather), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = ringR * 1.6f,
                ),
                radius = ringR * 1.6f,
                center = Offset(cx, cy),
            )
            drawCircle(
                Color(0xFFDCEBFF), radius = ringR, center = Offset(cx, cy),
                alpha = 0.55f * fade * gather, style = Stroke(width = 2.2f),
            )
            for (i in 0 until 130) {
                val angle0 = hash01(i * 37 + 1) * PI.toFloat() * 2f
                val startR = maxR * (0.55f + hash01(i * 53 + 7) * 0.6f)
                val spin = (1f - gather) * 1.9f + burst * 0.7f
                val angle = angle0 + spin * (0.6f + hash01(i * 71) * 0.8f)
                val r = startR * (1f - gather) + ringR * gather +
                    burst * maxR * (0.3f + hash01(i * 83) * 0.7f)
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r * 0.72f
                val twinkle = 0.6f + 0.4f * sin(p * 9f + hash01(i * 97) * 6.28f)
                drawCircle(
                    if (i % 5 == 0) Color(0xFFFFD98A) else Color.White,
                    radius = 1.1f + hash01(i * 61) * 2.4f,
                    center = Offset(x, y),
                    alpha = fade * twinkle * 0.95f,
                )
            }
        }
    }
}

/** 光束揭幕：斜光束自左向右扫过，光到之处幕布打开，带光晕与尘埃。 */
@Composable
private fun LightBeamEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(posterUrl, title, Modifier.fillMaxSize().alpha(1f - smoothstep(0.55f, 1f, p)))
        Canvas(Modifier.fillMaxSize()) {
            val sweep = easeOutCubic(smoothstep(0.02f, 0.92f, p))
            val beamX = size.width * (sweep * 1.45f - 0.22f)
            val slant = size.width * 0.20f
            // 光束右侧仍是暗幕，左侧已揭开
            val curtain = Path().apply {
                moveTo(beamX + slant, -size.height * 0.05f)
                lineTo(size.width * 1.05f, -size.height * 0.05f)
                lineTo(size.width * 1.05f, size.height * 1.05f)
                lineTo(beamX - slant, size.height * 1.05f)
                close()
            }
            drawPath(
                curtain,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF101016), Color(0xFF050507)),
                    startX = beamX, endX = size.width,
                ),
                alpha = 0.96f * (1f - smoothstep(0.88f, 1f, p)),
            )
            val fade = sin(min(p * 1.25f, 1f) * PI.toFloat())
            if (fade <= 0.01f) return@Canvas
            // 光束本体：宽光晕 + 窄亮芯
            drawLine(
                Color(0xFFFFE9B8),
                start = Offset(beamX + slant, -size.height * 0.05f),
                end = Offset(beamX - slant, size.height * 1.05f),
                strokeWidth = size.width * 0.075f, cap = StrokeCap.Round, alpha = 0.30f * fade,
            )
            drawLine(
                Color.White,
                start = Offset(beamX + slant, -size.height * 0.05f),
                end = Offset(beamX - slant, size.height * 1.05f),
                strokeWidth = size.width * 0.016f, cap = StrokeCap.Round, alpha = 0.92f * fade,
            )
            // 光束里的浮尘
            for (i in 0 until 46) {
                val fy = hash01(i * 43 + 5)
                val off = (hash01(i * 59 + 2) - 0.5f) * size.width * 0.16f
                val x = beamX + slant * (1f - fy * 2f) + off
                val y = fy * size.height + sin(p * 7f + i) * 4f
                drawCircle(
                    Color(0xFFFFF3D6),
                    radius = 0.9f + hash01(i * 71) * 1.8f,
                    center = Offset(x, y),
                    alpha = 0.75f * fade * hash01(i * 83 + 4),
                )
            }
        }
    }
}

/** 景深推镜：镜头由远及近推向海报，取景框四角外扩，中心光圈张开。 */
@Composable
private fun DepthPushEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.45f, 1f, p))
                .blur(((1f - smoothstep(0.05f, 0.55f, p)) * 10f).dp)
                .graphicsLayer {
                    val s = 0.80f + easeOutCubic(p) * 0.48f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val fade = 1f - smoothstep(0.72f, 1f, p)
            if (fade <= 0.01f) return@Canvas
            // 暗角随推镜收拢
            drawRect(
                brush = Brush.radialGradient(
                    listOf(
                        Color.Transparent,
                        Color.Black.copy(alpha = 0.62f * fade),
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.maxDimension * (0.34f + easeOutCubic(p) * 0.42f),
                ),
            )
            // 取景框四角：自中心向外扩
            val grow = easeOutCubic(smoothstep(0.04f, 0.9f, p))
            val insetX = size.width * (0.42f - 0.36f * grow)
            val insetY = size.height * (0.40f - 0.33f * grow)
            val armX = size.width * 0.055f
            val armY = size.height * 0.10f
            val corners = listOf(
                Offset(insetX, insetY) to Offset(1f, 1f),
                Offset(size.width - insetX, insetY) to Offset(-1f, 1f),
                Offset(insetX, size.height - insetY) to Offset(1f, -1f),
                Offset(size.width - insetX, size.height - insetY) to Offset(-1f, -1f),
            )
            corners.forEach { (corner, dir) ->
                drawLine(
                    Color.White, corner,
                    Offset(corner.x + dir.x * armX, corner.y),
                    strokeWidth = 3f, cap = StrokeCap.Round, alpha = 0.85f * fade,
                )
                drawLine(
                    Color.White, corner,
                    Offset(corner.x, corner.y + dir.y * armY),
                    strokeWidth = 3f, cap = StrokeCap.Round, alpha = 0.85f * fade,
                )
            }
            // 中心对焦圈张开
            val focusR = size.minDimension * (0.07f + easeOutCubic(p) * 0.30f)
            drawCircle(
                Color.White, radius = focusR,
                center = Offset(size.width / 2f, size.height / 2f),
                alpha = 0.5f * fade, style = Stroke(width = 2f),
            )
        }
    }
}

/** 碎片拼合：暗色碎片自中心炸开旋转飞散，海报随之拼出又让位画面。 */
@Composable
private fun ShardAssembleEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.5f, 1f, p))
                .graphicsLayer {
                    val s = 1.07f - easeOutCubic(p) * 0.07f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val fly = easeOutCubic(smoothstep(0.03f, 0.95f, p))
            val fade = 1f - smoothstep(0.7f, 1f, p)
            if (fade <= 0.01f) return@Canvas
            for (i in 0 until 54) {
                val angle = hash01(i * 37 + 2) * PI.toFloat() * 2f
                val dist = fly * hypot(cx, cy) * (0.35f + hash01(i * 53 + 6) * 0.95f)
                val x = cx + cos(angle) * dist
                val y = cy + sin(angle) * dist * 0.78f
                val shardSize = size.minDimension * (0.035f + hash01(i * 67) * 0.075f) * (1f - fly * 0.45f)
                val rot = angle + fly * (2.2f + hash01(i * 71) * 3.4f) * if (i % 2 == 0) 1f else -1f
                val shard = Path()
                for (k in 0 until 3) {
                    val a = rot + k * PI.toFloat() * 2f / 3f
                    val rr = shardSize * (0.65f + hash01(i * 83 + k * 13) * 0.6f)
                    val px = x + cos(a) * rr
                    val py = y + sin(a) * rr
                    if (k == 0) shard.moveTo(px, py) else shard.lineTo(px, py)
                }
                shard.close()
                val shade = 0.06f + hash01(i * 97) * 0.16f
                drawPath(
                    shard,
                    Color(shade, shade, shade + 0.05f),
                    alpha = 0.94f * fade,
                )
                drawPath(
                    shard, Color.White,
                    alpha = 0.38f * fade, style = Stroke(width = 1.3f, join = StrokeJoin.Round),
                )
            }
            // 中心闪光
            val flash = sin(min(p * 2.2f, 1f) * PI.toFloat())
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.5f * flash * fade), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = size.minDimension * (0.12f + p * 0.3f),
                ),
                radius = size.minDimension * (0.12f + p * 0.3f),
                center = Offset(cx, cy),
            )
        }
    }
}

/** 涟漪扩散：水波自中心一圈圈扩散，海报随波纹扭动淡出。 */
@Composable
private fun RippleEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.4f, 1f, p))
                .graphicsLayer {
                    val s = 1f + sin(p * PI.toFloat() * 2.2f) * 0.018f + p * 0.05f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = hypot(cx, cy)
            val fade = 1f - smoothstep(0.78f, 1f, p)
            if (fade <= 0.01f) return@Canvas
            for (ring in 0 until 6) {
                val local = ((p * 1.35f - ring * 0.13f) / 0.85f).coerceIn(0f, 1f)
                if (local <= 0f || local >= 1f) continue
                val r = easeOutCubic(local) * maxR * 1.05f
                val alpha = (1f - local) * 0.75f * fade
                // 波纹边带正弦起伏，不是死圆
                val path = Path()
                val steps = 64
                for (i in 0..steps) {
                    val a = i.toFloat() / steps * PI.toFloat() * 2f
                    val wobble = 1f + sin(a * 7f + p * 9f + ring * 1.7f) * 0.022f
                    val x = cx + cos(a) * r * wobble
                    val y = cy + sin(a) * r * 0.78f * wobble
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(
                    path, Color(0xFFBFE6FF),
                    alpha = alpha * 0.45f, style = Stroke(width = size.height * 0.028f),
                )
                drawPath(
                    path, Color.White,
                    alpha = alpha, style = Stroke(width = 2.2f),
                )
            }
            // 落点水花
            val splash = sin(min(p * 2.6f, 1f) * PI.toFloat())
            for (i in 0 until 26) {
                val a = hash01(i * 41 + 3) * PI.toFloat() * 2f
                val dist = size.minDimension * (0.05f + easeOutCubic(p) * 0.30f) * (0.5f + hash01(i * 53))
                drawCircle(
                    Color(0xFFDFF3FF),
                    radius = 1.1f + hash01(i * 67) * 2f,
                    center = Offset(
                        cx + cos(a) * dist,
                        cy + sin(a) * dist * 0.7f - size.height * 0.03f * splash,
                    ),
                    alpha = 0.85f * splash * fade,
                )
            }
        }
    }
}

/** 火焰燃开：火圈自中心燃开海报，边缘火舌跳动，火星上飘。 */
@Composable
private fun FlameEdgeEffect(p: Float, posterUrl: String?, title: String) {
    val burn = smoothstep(0.02f, 0.88f, p)
    val posterAlpha = 1f - smoothstep(0.8f, 1f, p)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .alpha(posterAlpha)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (burn <= 0f) return@drawWithContent
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = hypot(cx, cy)
                    val baseR = easeOutCubic(burn) * maxR * 1.08f
                    val hole = Path()
                    val steps = 72
                    for (i in 0..steps) {
                        val a = i.toFloat() / steps * PI.toFloat() * 2f
                        val flicker = 1f +
                            sin(a * 9f + p * 26f) * 0.045f +
                            sin(a * 17f - p * 34f) * 0.03f +
                            (hash01((i % 24) * 31 + 7) - 0.5f) * 0.05f
                        val x = cx + cos(a) * baseR * flicker
                        val y = cy + sin(a) * baseR * 0.82f * flicker
                        if (i == 0) hole.moveTo(x, y) else hole.lineTo(x, y)
                    }
                    hole.close()
                    drawPath(hole, Color.Black, alpha = 0.35f, blendMode = BlendMode.DstOut)
                    // 内圈实烧（略小一圈，边缘留半透明焦痕）
                    val inner = Path()
                    for (i in 0..steps) {
                        val a = i.toFloat() / steps * PI.toFloat() * 2f
                        val flicker = 1f + sin(a * 9f + p * 26f) * 0.045f
                        val x = cx + cos(a) * baseR * 0.94f * flicker
                        val y = cy + sin(a) * baseR * 0.82f * 0.94f * flicker
                        if (i == 0) inner.moveTo(x, y) else inner.lineTo(x, y)
                    }
                    inner.close()
                    drawPath(inner, Color.Black, blendMode = BlendMode.DstOut)
                },
        ) {
            PosterLayer(posterUrl, title, Modifier.fillMaxSize())
        }
        Canvas(Modifier.fillMaxSize()) {
            val fade = 1f - smoothstep(0.76f, 1f, p)
            if (fade <= 0.01f || burn <= 0f) return@Canvas
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = hypot(cx, cy)
            val baseR = easeOutCubic(burn) * maxR * 1.08f
            // 火舌边缘：三层描边（外焰橙、中焰金、内芯白）
            val edge = Path()
            val steps = 72
            for (i in 0..steps) {
                val a = i.toFloat() / steps * PI.toFloat() * 2f
                val flicker = 1f +
                    sin(a * 9f + p * 26f) * 0.045f +
                    sin(a * 17f - p * 34f) * 0.03f +
                    (hash01((i % 24) * 31 + 7) - 0.5f) * 0.05f
                val x = cx + cos(a) * baseR * flicker
                val y = cy + sin(a) * baseR * 0.82f * flicker
                if (i == 0) edge.moveTo(x, y) else edge.lineTo(x, y)
            }
            edge.close()
            drawPath(edge, Color(0xFFFF5A1A), alpha = 0.45f * fade, style = Stroke(width = size.height * 0.05f))
            drawPath(edge, Color(0xFFFFB03A), alpha = 0.8f * fade, style = Stroke(width = size.height * 0.02f))
            drawPath(edge, Color(0xFFFFF3C4), alpha = 0.95f * fade, style = Stroke(width = 2.4f))
            // 火星上飘
            for (i in 0 until 40) {
                val a = hash01(i * 43 + 9) * PI.toFloat() * 2f
                val born = hash01(i * 59 + 4) * 0.75f
                if (p < born) continue
                val age = ((p - born) / 0.4f).coerceIn(0f, 1f)
                val r = baseR * (0.85f + hash01(i * 67) * 0.25f)
                val x = cx + cos(a) * r + sin(p * 12f + i * 2.1f) * 6f
                val y = cy + sin(a) * r * 0.82f - size.height * 0.16f * age
                drawCircle(
                    if (i % 3 == 0) Color(0xFFFFD98A) else Color(0xFFFF8A3A),
                    radius = 1.1f + hash01(i * 73) * 2.2f,
                    center = Offset(x, y),
                    alpha = 0.9f * fade * (1f - age),
                )
            }
        }
    }
}

/** 星尘旋涡：星尘绕中心旋涡加速旋转并外扩，海报随之微旋让位。 */
@Composable
private fun StarVortexEffect(p: Float, posterUrl: String?, title: String) {
    Box(Modifier.fillMaxSize()) {
        PosterLayer(
            posterUrl, title,
            Modifier
                .fillMaxSize()
                .alpha(1f - smoothstep(0.4f, 1f, p))
                .graphicsLayer {
                    rotationZ = easeOutCubic(p) * 5f
                    val s = 1f + easeOutCubic(p) * 0.22f
                    scaleX = s
                    scaleY = s
                },
        )
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = hypot(cx, cy)
            val fade = (1f - smoothstep(0.78f, 1f, p)) * smoothstep(0f, 0.1f, p)
            if (fade <= 0.01f) return@Canvas
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color(0xFF9A7BFF).copy(alpha = 0.34f * fade * sin(p * PI.toFloat())),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = size.minDimension * 0.5f,
                ),
                radius = size.minDimension * 0.5f,
                center = Offset(cx, cy),
            )
            for (i in 0 until 140) {
                val arm = (i % 3) * PI.toFloat() * 2f / 3f
                val seedR = 0.05f + hash01(i * 37 + 3) * 0.95f
                val r = seedR * maxR * (0.35f + easeOutCubic(p) * 0.95f)
                if (r > maxR * 1.08f) continue
                val angle = arm + seedR * 4.6f + easeOutCubic(p) * 3.4f +
                    (hash01(i * 53) - 0.5f) * 0.35f
                val x = cx + cos(angle) * r
                val y = cy + sin(angle) * r * 0.74f
                // 切线拖尾，显出旋转方向
                val tail = 0.10f + p * 0.16f
                val tx = cx + cos(angle - tail) * r * 0.97f
                val ty = cy + sin(angle - tail) * r * 0.74f * 0.97f
                val twinkle = 0.6f + 0.4f * sin(p * 10f + hash01(i * 71) * 6.28f)
                val color = when (i % 4) {
                    0 -> Color(0xFFFFD98A)
                    1 -> Color(0xFFBFA8FF)
                    else -> Color.White
                }
                drawLine(
                    color, Offset(tx, ty), Offset(x, y),
                    strokeWidth = 1f + seedR * 1.8f, cap = StrokeCap.Round,
                    alpha = fade * twinkle * 0.55f,
                )
                drawCircle(
                    color,
                    radius = 1f + seedR * 2.1f,
                    center = Offset(x, y),
                    alpha = fade * twinkle,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 通用件
// ---------------------------------------------------------------------------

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
        val alpha = (1f - smoothstep(0.55f, 1f, p)) * 0.96f
        if (alpha <= 0.01f) return@Canvas
        val barBrush = Brush.horizontalGradient(
            listOf(Color(0xFF1C1C22), Color(0xFF050506)),
        )
        drawRect(barBrush, size = Size(barW, size.height), alpha = alpha)
        drawRect(
            barBrush,
            topLeft = Offset(size.width - barW, 0f),
            size = Size(barW, size.height),
            alpha = alpha,
        )
        val holeH = size.height / 12f
        val travel = (easeOutCubic(p) * holeH * 3f) % holeH
        for (i in -1 until 13) {
            val y = i * holeH + holeH * 0.25f + travel
            drawRoundRect(
                Color.White,
                topLeft = Offset(barW * 0.22f, y),
                size = Size(barW * 0.56f, holeH * 0.5f),
                cornerRadius = CornerRadius(4f, 4f),
                alpha = alpha * 0.85f,
            )
            drawRoundRect(
                Color.White,
                topLeft = Offset(size.width - barW * 0.78f, y),
                size = Size(barW * 0.56f, holeH * 0.5f),
                cornerRadius = CornerRadius(4f, 4f),
                alpha = alpha * 0.85f,
            )
        }
    }
}

/** 平滑阶梯：0→1 两端柔和，避免线性生硬。 */
private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun easeOutBack(x: Float): Float {
    val t = x.coerceIn(0f, 1f) - 1f
    val c = 1.70158f
    return 1f + t * t * ((c + 1f) * t + c)
}

private fun easeOutCubic(x: Float): Float {
    val t = 1f - x.coerceIn(0f, 1f)
    return 1f - t * t * t
}

/** 确定性伪随机 0..1：同一帧重绘结果一致，不闪烁。 */
private fun hash01(seed: Int): Float {
    val v = sin(seed * 12.9898f) * 43758.547f
    return v - kotlin.math.floor(v)
}
