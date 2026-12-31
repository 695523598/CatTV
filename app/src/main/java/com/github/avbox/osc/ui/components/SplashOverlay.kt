package com.github.avbox.osc.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/**
 * 开屏动画覆盖层：只留一个图——我们自己的应用图标（猫）。
 * 奶白粉氛围背景（配纯白底可爱图标）+ 粉色星光 + 图标光晕呼吸放大落位 + 星影渐变字样。
 * 系统开屏不显示图标（白底图已去掉、不闪现），只有淡粉背景衔接到这个动画。
 * 只盖在首页上面播约 1.4 秒，首页在底下照常组合加载，不堵配置/首页数据时序。
 * 冷启动只播一次（进程内标记，旋转/重组不重播）。
 */
object SplashGate {
    var played: Boolean = false
}

private const val SPLASH_TOTAL_MS = 1400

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

/** 取当前桌面应用图标（用户在主题设置里换的图标也跟随），转成位图显示。 */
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
    // 唯一的图标：0~55% 淡入放大过冲落位，之后光晕轻轻呼吸。
    val iconIn = phase(p, 0f, 0.55f)
    val iconAlpha = phase(p, 0f, 0.25f)
    val breathe = 1f + 0.02f * sin(phase(p, 0.55f, 1f) * PI.toFloat())
    val iconScale = (0.72f + 0.28f * easeOutBack(iconIn)) * breathe
    // 光环：随图标落位扩散淡出。
    val ringIn = easeOut(phase(p, 0.10f, 0.70f))
    val ringAlpha = (1f - ringIn) * 0.55f
    // 字样：45~78% 淡入上浮。
    val textIn = easeOut(phase(p, 0.45f, 0.78f))
    val icon = rememberAppIconBitmap()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = layerAlpha }
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFFFEFF5), Color(0xFFFFE9F1), Color(0xFFFFE3EC)),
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
                    color = Color(0xFFFF9FBE).copy(alpha = starAlpha),
                    radius = r,
                    center = Offset(fx * w, fy * h),
                )
                if (i % 9 == 0) {
                    val cx = fx * w
                    val cy = fy * h
                    val len = 14f * twinkle
                    drawLine(Color(0xFFFF9FBE).copy(alpha = starAlpha * 0.7f), Offset(cx - len, cy), Offset(cx + len, cy), strokeWidth = 1.6f)
                    drawLine(Color(0xFFFF9FBE).copy(alpha = starAlpha * 0.7f), Offset(cx, cy - len), Offset(cx, cy + len), strokeWidth = 1.6f)
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(190.dp)) {
                // 图标背后的粉紫光晕和扩散光环（衬托唯一的图标，不是第二个图）。
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFFFB3CC).copy(alpha = 0.55f * iconAlpha), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = size.minDimension * 0.52f,
                        ),
                        radius = size.minDimension * 0.52f,
                        center = Offset(cx, cy),
                    )
                    if (ringAlpha > 0.01f) {
                        drawCircle(
                            color = Color(0xFFFF8FB3).copy(alpha = ringAlpha),
                            radius = size.minDimension * (0.34f + 0.18f * ringIn),
                            center = Offset(cx, cy),
                            style = Stroke(width = 2.5f),
                        )
                    }
                }
                if (icon != null && iconAlpha > 0f) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(128.dp)
                            .graphicsLayer {
                                alpha = iconAlpha
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                            .shadow(18.dp, RoundedCornerShape(30.dp), ambientColor = Color(0xFFFF8FB3), spotColor = Color(0xFFFF8FB3))
                            .clip(RoundedCornerShape(30.dp))
                            .border(1.5.dp, Color(0xFFFFC7DA), RoundedCornerShape(30.dp)),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "星影",
                style = TextStyle(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFFFF8A5B), Color(0xFFFF4D7E), Color(0xFFFF7BAC)),
                    ),
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 6.sp,
                ),
                modifier = Modifier
                    .graphicsLayer { alpha = textIn }
                    .offset(y = ((1f - textIn) * 14f).dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "好 片 随 心 看",
                color = Color(0xFFC26A86).copy(alpha = textIn * 0.9f),
                fontSize = 13.sp,
                letterSpacing = 6.sp,
            )
        }
    }
}
