package com.github.avbox.osc.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/**
 * 开屏动画覆盖层：深色氛围背景 + 发光播放三角汇聚成我们自己的应用图标（猫）+ CatTV 字样。
 * 只盖在首页上面播约 1.5 秒，首页在底下照常组合加载，不堵配置/首页数据时序。
 * 冷启动只播一次（进程内标记，旋转/重组不重播）。
 */
object SplashGate {
    var played: Boolean = false
}

private const val SPLASH_TOTAL_MS = 1500

/** 阶段进度：把总进度 p 映射到 [start,end] 区间内的 0..1。 */
private fun phase(p: Float, start: Float, end: Float): Float =
    ((p - start) / (end - start)).coerceIn(0f, 1f)

/** 缓出：快进慢停。 */
private fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t) * (1f - t)

/** 带一点过冲的缓出，落位轻弹。 */
private fun easeOutBack(t: Float): Float {
    val c = 1.70158f
    val u = t - 1f
    return 1f + (c + 1f) * u * u * u + c * u * u
}

/** 取当前桌面应用图标（用户在主题设置里换的猫图标也跟随），转成位图显示。 */
@Composable
private fun rememberAppIconBitmap(): ImageBitmap? {
    val context = LocalContext.current
    return remember {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            val size = 384
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}

@Composable
fun SplashOverlay(onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(SPLASH_TOTAL_MS, easing = LinearEasing))
        if (!finished) {
            finished = true
            onFinished()
        }
    }
    val p = progress.value
    // 全屏淡出：最后 18% 整层透明度降到 0，露出底下已在加载的首页。
    val layerAlpha = 1f - phase(p, 0.82f, 1f)
    // 三角：0~30% 汇聚放大发光，38~55% 淡出让位给猫图标。
    val triIn = easeOutBack(phase(p, 0f, 0.30f))
    val triOut = phase(p, 0.38f, 0.55f)
    val triAlpha = (phase(p, 0f, 0.12f) * (1f - triOut)).coerceIn(0f, 1f)
    val triScale = (0.55f + 0.45f * triIn) * (1f + 0.25f * triOut)
    // 猫图标：40~68% 放大过冲落位。
    val catIn = phase(p, 0.40f, 0.68f)
    val catAlpha = phase(p, 0.40f, 0.52f)
    val catScale = 0.6f + 0.4f * easeOutBack(catIn)
    // 字样：58~82% 淡入上浮。
    val textIn = easeOut(phase(p, 0.58f, 0.82f))
    val icon = rememberAppIconBitmap()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = layerAlpha }
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF3A0E2E), Color(0xFF160614), Color(0xFF07030A)),
                    radius = 1400f,
                )
            )
            // 动画期间吃掉点击，避免误触底下首页；不拦截加载。
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center,
    ) {
        // 星光点缀：固定伪随机星点，透明度随时间闪烁。
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            for (i in 0 until 70) {
                val fx = ((i * 2654435761L) % 1000L) / 1000f
                val fy = ((i * 40503L + 12345L) % 1000L) / 1000f
                val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin((p * 6f + i * 1.7f) * PI.toFloat()))
                val starAlpha = twinkle * phase(p, 0.05f, 0.35f) * 0.8f
                if (starAlpha <= 0.01f) continue
                val r = if (i % 9 == 0) 3.2f else 1.8f
                drawCircle(
                    color = Color(0xFFFFD9EC).copy(alpha = starAlpha),
                    radius = r,
                    center = Offset(fx * w, fy * h),
                )
                if (i % 9 == 0) {
                    // 大星加十字光芒。
                    val cx = fx * w
                    val cy = fy * h
                    val len = 14f * twinkle
                    drawLine(Color(0xFFFFD9EC).copy(alpha = starAlpha * 0.7f), Offset(cx - len, cy), Offset(cx + len, cy), strokeWidth = 1.6f)
                    drawLine(Color(0xFFFFD9EC).copy(alpha = starAlpha * 0.7f), Offset(cx, cy - len), Offset(cx, cy + len), strokeWidth = 1.6f)
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(168.dp)) {
                // 发光播放三角（我们自己的画法：粉红渐变+多层光晕+光环）。
                Canvas(
                    modifier = Modifier
                        .size(150.dp)
                        .graphicsLayer {
                            alpha = triAlpha
                            scaleX = triScale
                            scaleY = triScale
                        }
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    // 中心光晕。
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFF4D7E).copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = size.minDimension * 0.52f,
                        ),
                        radius = size.minDimension * 0.52f,
                        center = Offset(cx, cy),
                    )
                    // 汇聚光环：随三角汇聚收拢。
                    val ringR = size.minDimension * (0.62f - 0.20f * triIn)
                    drawCircle(
                        color = Color(0xFFFF8FB3).copy(alpha = 0.5f * (1f - triOut)),
                        radius = ringR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5f),
                    )
                    // 圆角播放三角。
                    val tw = size.width * 0.34f
                    val th = size.height * 0.40f
                    val path = Path().apply {
                        moveTo(cx - tw * 0.62f, cy - th / 2f)
                        lineTo(cx + tw * 0.78f, cy)
                        lineTo(cx - tw * 0.62f, cy + th / 2f)
                        close()
                    }
                    // 光晕层：放大半透明叠两层。
                    for ((scale, a) in listOf(1.35f to 0.20f, 1.18f to 0.30f)) {
                        drawContext.canvas.save()
                        drawContext.canvas.translate(cx, cy)
                        drawContext.canvas.scale(scale, scale)
                        drawContext.canvas.translate(-cx, -cy)
                        drawPath(path, color = Color(0xFFFF4D7E).copy(alpha = a))
                        drawContext.canvas.restore()
                    }
                    drawPath(
                        path = path,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFF7A59), Color(0xFFFF2E63), Color(0xFFB537F2)),
                            start = Offset(cx - tw, cy - th),
                            end = Offset(cx + tw, cy + th),
                        ),
                    )
                    // 高光描边。
                    drawPath(path, color = Color.White.copy(alpha = 0.35f), style = Stroke(width = 2f))
                }
                // 我们自己的猫图标：三角淡出后放大落位。
                if (icon != null && catAlpha > 0f) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(132.dp)
                            .graphicsLayer {
                                alpha = catAlpha
                                scaleX = catScale
                                scaleY = catScale
                            },
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "CatTV",
                color = Color.White.copy(alpha = textIn),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                modifier = Modifier.offset(y = ((1f - textIn) * 14f).dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "好 片 随 心 看",
                color = Color(0xFFFFC7DA).copy(alpha = textIn * 0.85f),
                fontSize = 13.sp,
                letterSpacing = 6.sp,
            )
        }
    }
}
