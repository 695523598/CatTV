package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.github.avbox.osc.util.MediaBadgeRule
import com.github.avbox.osc.util.MediaBadges
import kotlinx.coroutines.delay

/**
 * 媒体徽章排：按匹配到的规则横排显示徽章图（Coil 加载，PNG/SVG 都认，
 * SVG 靠 coil-svg 自动注册解码）。图加载失败时退化为同名文字小标，不留空洞。
 *
 * 照模板的展示设置：双排/单排、每排最多、每页最多、自动轮播分页（带指示点）、
 * 电影公司类徽章按百分比缩放。默认参数保持旧调用（单排一页）不变。
 */
@Composable
fun MediaBadgeRow(
    rules: List<MediaBadgeRule>,
    modifier: Modifier = Modifier,
    badgeHeight: Dp = 22.dp,
    centered: Boolean = false,
    doubleRow: Boolean = false,
    perRowMax: Int = 10,
    perPageMax: Int = 12,
    autoCarousel: Boolean = false,
    carouselSec: Int = 2,
    studioPercent: Int = 100,
) {
    if (rules.isEmpty()) return
    val rowMax = perRowMax.coerceIn(1, 16)
    // 双排时一页最多两排；单排时一页一排，其余进下一页轮播
    val pageSize = if (doubleRow) {
        minOf(perPageMax.coerceIn(1, 24), rowMax * 2)
    } else {
        minOf(perPageMax.coerceIn(1, 24), rowMax)
    }.coerceAtLeast(1)
    val pages = remember(rules, pageSize) { rules.chunked(pageSize) }
    var page by remember(rules, pageSize) { mutableIntStateOf(0) }
    val safePage = if (pages.isEmpty()) 0 else page % pages.size

    LaunchedEffect(safePage, pages.size, autoCarousel, carouselSec) {
        if (autoCarousel && pages.size > 1) {
            delay(carouselSec.coerceIn(1, 10) * 1000L)
            page = (safePage + 1) % pages.size
        }
    }

    // 统一槽位：每个徽章占一样宽的槽（宽=高×3.2，按 Glass 胶囊实际比例定），
    // 图 ContentScale.Fit 居中放进槽位——宽图缩小适配、窄图不拉伸但占位一致，
    // 整排大小整齐不参差。一排塞不下时槽宽按可用宽度等比收窄，不溢出屏幕。
    BoxWithConstraints(modifier = modifier) {
        val pageRules = pages.getOrElse(safePage) { emptyList() }
        val maxRowCount = pageRules.chunked(rowMax).maxOfOrNull { it.size } ?: 1
        val idealSlotWidth = badgeHeight * BADGE_SLOT_RATIO
        val slotWidth = if (maxWidth == Dp.Infinity || maxRowCount <= 0) {
            idealSlotWidth
        } else {
            minOf(
                idealSlotWidth,
                (maxWidth - 6.dp * (maxRowCount - 1)) / maxRowCount,
            ).coerceAtLeast(24.dp)
        }
        Column(
            horizontalAlignment = if (centered) Alignment.CenterHorizontally
            else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            pageRules.chunked(rowMax).forEach { rowRules ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowRules.forEach { rule ->
                        // 电影公司图标以同一槽位为基准按百分比缩放，仍居中对齐
                        val scale = if (MediaBadges.isStudioRule(rule)) {
                            studioPercent.coerceIn(40, 120) / 100f
                        } else {
                            1f
                        }
                        Box(
                            modifier = Modifier
                                .width(slotWidth)
                                .height(badgeHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            MediaBadgeImage(
                                rule = rule,
                                height = badgeHeight * scale,
                                slotWidth = slotWidth * scale,
                            )
                        }
                    }
                }
            }
            if (pages.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 2.dp),
                ) {
                    pages.indices.forEach { index ->
                        Box(
                            modifier = Modifier
                                .size(if (index == safePage) 6.dp else 4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index == safePage) {
                                        Color.White.copy(alpha = 0.9f)
                                    } else {
                                        Color.White.copy(alpha = 0.35f)
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

/** 徽章统一槽位宽高比（Glass 胶囊图高固定、宽高比约 2.2–4.1，取中间值）。 */
const val BADGE_SLOT_RATIO = 3.2f

/**
 * 单枚徽章图（设置页预览列表也用）：统一槽位宽高，图 Fit 居中不拉伸，
 * 窄图两侧留白但占位与同排一致；加载失败退化为同槽位文字小标。
 */
@Composable
fun MediaBadgeImage(
    rule: MediaBadgeRule,
    height: Dp,
    slotWidth: Dp = height * BADGE_SLOT_RATIO,
) {
    // 自家原生绘制徽章：不走图片，填满整个槽位，又大又彩，离线也能出
    if (rule.badgeStyle.isNotBlank()) {
        NativeBadge(rule = rule, height = height, slotWidth = slotWidth)
        return
    }
    var failed by remember(rule.imageURL) { mutableStateOf(false) }
    if (failed) {
        Box(
            modifier = Modifier
                .width(slotWidth)
                .height(height)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = rule.name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
    } else {
        AsyncImage(
            model = rule.imageURL,
            contentDescription = rule.name,
            contentScale = ContentScale.Fit,
            onState = { state ->
                if (state is AsyncImagePainter.State.Error) failed = true
            },
            modifier = Modifier
                .width(slotWidth)
                .height(height),
        )
    }
}

/** 解析 #AARRGGBB / #RRGGBB 颜色，坏了退天蓝。 */
private fun parseBadgeColor(raw: String): Color {
    val hex = raw.trim().removePrefix("#")
    val value = hex.toLongOrNull(16) ?: return Color(0xFF38BDF8)
    return when (hex.length) {
        8 -> Color(value)
        6 -> Color(0xFF000000 or value)
        else -> Color(0xFF38BDF8)
    }
}

private fun Color.darken(factor: Float): Color = Color(
    red = red * factor, green = green * factor, blue = blue * factor, alpha = alpha,
)

private fun Color.lighten(factor: Float): Color = Color(
    red = red + (1f - red) * factor,
    green = green + (1f - green) * factor,
    blue = blue + (1f - blue) * factor,
    alpha = alpha,
)

/**
 * 自家徽章原生绘制，五种风格共用一套版式（主标+小副标，填满槽位）：
 * rainbow 彩虹胶囊渐变 / neon 霓虹描边发光 / gold 金色典藏 /
 * graffiti 涂鸦斜字 / candy 糖果贴纸浅底。
 */
@Composable
private fun NativeBadge(rule: MediaBadgeRule, height: Dp, slotWidth: Dp) {
    val base = parseBadgeColor(rule.color)
    val label = rule.label.ifBlank { rule.name }
    val sub = rule.subLabel
    // 字号随徽章高度走，长标签自动缩小，保证一枚里塞得下
    val fit = when {
        label.length + sub.length > 14 -> 0.34f
        label.length + sub.length > 10 -> 0.40f
        label.length > 6 -> 0.44f
        else -> 0.50f
    }
    val labelSize = (height.value * fit).sp
    val subSize = (height.value * fit * 0.58f).sp
    val shape = RoundedCornerShape(height * 0.32f)

    val textColor: Color
    val subColor: Color
    var modifier = Modifier.width(slotWidth).height(height)
    when (rule.badgeStyle) {
        "neon" -> {
            textColor = base.lighten(0.25f); subColor = base.copy(alpha = 0.85f)
            modifier = modifier
                .shadow(6.dp, shape, ambientColor = base, spotColor = base)
                .clip(shape)
                .background(Color.Black.copy(alpha = 0.62f))
                .border(1.5.dp, base, shape)
        }
        "gold" -> {
            textColor = Color(0xFFF5C451); subColor = Color(0xFFD9A441)
            modifier = modifier
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF3A2A0E), Color(0xFF171106), Color(0xFF3A2A0E)),
                    ),
                )
                .border(1.dp, Color(0xFFB8860B), shape)
        }
        "graffiti" -> {
            textColor = base.lighten(0.15f); subColor = Color.White.copy(alpha = 0.9f)
            modifier = modifier.graphicsLayer { rotationZ = -2f }
        }
        "candy" -> {
            textColor = base.darken(0.45f); subColor = base.darken(0.25f)
            modifier = modifier
                .shadow(3.dp, shape)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(base.lighten(0.78f), base.lighten(0.62f)),
                    ),
                )
                .border(1.5.dp, Color.White.copy(alpha = 0.9f), shape)
        }
        else -> { // rainbow
            textColor = Color.White; subColor = Color.White.copy(alpha = 0.88f)
            modifier = modifier
                .shadow(4.dp, shape, ambientColor = base, spotColor = base)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(base.lighten(0.18f), base, base.darken(0.72f)),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.35f), shape)
        }
    }

    if (rule.badgeStyle == "graffiti") {
        // 涂鸦街头（俏皮版）：每个字歪一点、上下错开弯弯扭扭，粗黑描边，
        // 颜色逐字跳，头上顶个小皇冠，照模板那种涂鸦字
        val palette = listOf(
            Color(0xFFFBBF24), Color(0xFF38BDF8), Color(0xFFF472B6),
            Color(0xFF4ADE80), Color(0xFFA78BFA), Color(0xFFFB923C),
        )
        val charSize = (height.value * if (label.length > 7) 0.42f else 0.56f).sp
        Box(
            modifier = Modifier.width(slotWidth).height(height),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "♛",
                        color = Color(0xFFFBBF24),
                        fontSize = (height.value * 0.34f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.graphicsLayer {
                            rotationZ = -14f
                            translationY = -height.value * 0.10f
                        },
                        maxLines = 1,
                    )
                    label.forEachIndexed { index, ch ->
                        val tilt = listOf(-7f, 5f, -4f, 8f, -6f, 4f, -8f, 6f)[index % 8]
                        val lift = listOf(-0.06f, 0.05f, -0.03f, 0.07f, -0.05f, 0.04f)[index % 6]
                        Box(
                            modifier = Modifier.graphicsLayer {
                                rotationZ = tilt
                                translationY = height.value * lift
                            },
                        ) {
                            // 粗黑描边：四向错位垫底
                            listOf(-2f to 0f, 2f to 0f, 0f to -2f, 0f to 2f).forEach { (dx, dy) ->
                                Text(
                                    text = ch.toString(),
                                    color = Color.Black.copy(alpha = 0.9f),
                                    fontSize = charSize,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontStyle = FontStyle.Italic,
                                    modifier = Modifier.graphicsLayer {
                                        translationX = dx
                                        translationY = dy
                                    },
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = ch.toString(),
                                color = palette[index % palette.size],
                                fontSize = charSize,
                                fontWeight = FontWeight.ExtraBold,
                                fontStyle = FontStyle.Italic,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = (height.value * 0.28f).sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(
                            shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(1f, 1f), 0f),
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }
    if (rule.badgeStyle == "clear") {
        // 透明字标（照模板）：没底色，主标白字粗体，副标彩色小字在下面一行
        Box(
            modifier = Modifier.width(slotWidth).height(height),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = (height.value * if (label.length > 7) 0.40f else 0.52f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(
                        shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 3f),
                    ),
                    maxLines = 1,
                )
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        color = base.lighten(0.2f),
                        fontSize = (height.value * 0.30f).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }
    Box(modifier = modifier.padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (rule.badgeStyle == "gold") {
                Text("✦", color = subColor, fontSize = subSize, maxLines = 1)
            }
            if (rule.badgeStyle == "graffiti") {
                Text("★", color = Color(0xFFFBBF24), fontSize = subSize, maxLines = 1)
            }
            Text(
                text = label,
                color = textColor,
                fontSize = labelSize,
                fontWeight = FontWeight.ExtraBold,
                fontStyle = if (rule.badgeStyle == "graffiti") {
                    FontStyle.Italic
                } else {
                    FontStyle.Normal
                },
                fontFamily = if (rule.badgeStyle == "gold") {
                    FontFamily.Serif
                } else {
                    FontFamily.Default
                },
                style = TextStyle(
                    shadow = when (rule.badgeStyle) {
                        "neon" -> Shadow(base, Offset.Zero, 8f)
                        "graffiti" -> Shadow(Color.Black.copy(alpha = 0.85f), Offset(2f, 2f), 0f)
                        "rainbow" -> Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 2f)
                        else -> null
                    },
                ),
                maxLines = 1,
            )
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    color = subColor,
                    fontSize = subSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            if (rule.badgeStyle == "gold") {
                Text("✦", color = subColor, fontSize = subSize, maxLines = 1)
            }
        }
    }
}
