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
 * 电影公司类徽章按百分比缩放。默认双排、每排最多6、每页最多12。
 */
@Composable
fun MediaBadgeRow(
    rules: List<MediaBadgeRule>,
    modifier: Modifier = Modifier,
    badgeHeight: Dp = 22.dp,
    centered: Boolean = false,
    doubleRow: Boolean = true,
    perRowMax: Int = 6,
    perPageMax: Int = 12,
    autoCarousel: Boolean = false,
    carouselSec: Int = 2,
    studioPercent: Int = 100,
    uniformSize: Boolean = true,
    cornerRadius: Dp = 6.dp,
    opacityPercent: Int = 100,
    fontPercent: Int = 100,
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
        // 大小统一开：统一槽位整齐；关：宽槽按原图比例、宽图少缩小
        // 透明字标（星影多彩/透明字标）照截图紧凑整齐：槽位收窄，一排六个不拖长
        val wordmark = pageRules.all {
            it.badgeStyle == "vivid" || it.badgeStyle == "clear"
        }
        val idealSlotWidth = badgeHeight * when {
            wordmark -> 2.45f
            uniformSize -> BADGE_SLOT_RATIO
            else -> BADGE_SLOT_RATIO_WIDE
        }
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
                                cornerRadius = cornerRadius,
                                opacityPercent = opacityPercent,
                                fontPercent = fontPercent,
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

/** 大小统一关时的宽槽比例（按原图比例，宽图少缩小）。 */
const val BADGE_SLOT_RATIO_WIDE = 4.6f

/**
 * 单枚徽章图（设置页预览列表也用）：统一槽位宽高，图 Fit 居中不拉伸，
 * 窄图两侧留白但占位与同排一致；加载失败退化为同槽位文字小标。
 */
@Composable
fun MediaBadgeImage(
    rule: MediaBadgeRule,
    height: Dp,
    slotWidth: Dp = height * BADGE_SLOT_RATIO,
    cornerRadius: Dp = 6.dp,
    opacityPercent: Int = 100,
    fontPercent: Int = 100,
) {
    val alpha = opacityPercent.coerceIn(30, 100) / 100f
    // 自家原生绘制徽章：不走图片，填满整个槽位，又大又彩，离线也能出
    if (rule.badgeStyle.isNotBlank()) {
        Box(modifier = Modifier.graphicsLayer { this.alpha = alpha }) {
            NativeBadge(
                rule = rule,
                height = height,
                slotWidth = slotWidth,
                cornerRadius = cornerRadius,
                fontPercent = fontPercent,
            )
        }
        return
    }
    var failed by remember(rule.imageURL) { mutableStateOf(false) }
    if (failed) {
        Box(
            modifier = Modifier
                .width(slotWidth)
                .height(height)
                .clip(RoundedCornerShape(cornerRadius))
                .background(Color.Black.copy(alpha = 0.55f * alpha))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = rule.name,
                style = MaterialTheme.typography.labelSmall,
                fontSize = MaterialTheme.typography.labelSmall.fontSize *
                    (fontPercent.coerceIn(70, 130) / 100f),
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = alpha),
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
                .height(height)
                .graphicsLayer { this.alpha = alpha }
                .clip(RoundedCornerShape(cornerRadius)),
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
private fun NativeBadge(
    rule: MediaBadgeRule,
    height: Dp,
    slotWidth: Dp,
    cornerRadius: Dp = 6.dp,
    fontPercent: Int = 100,
) {
    val fontScale = fontPercent.coerceIn(70, 130) / 100f
    val base = parseBadgeColor(rule.color)
    val base2 = if (rule.color2.isBlank()) {
        base.lighten(0.25f)
    } else {
        parseBadgeColor(rule.color2)
    }
    val label = rule.label.ifBlank { rule.name }
    val sub = rule.subLabel
    // 字号随徽章高度走，长标签自动缩小，保证一枚里塞得下
    val fit = when {
        label.length + sub.length > 14 -> 0.34f
        label.length + sub.length > 10 -> 0.40f
        label.length > 6 -> 0.44f
        else -> 0.50f
    }
    val labelSize = (height.value * fit * fontScale).sp
    val subSize = (height.value * fit * 0.58f * fontScale).sp
    // 星影多彩 / 透明字标：照截图透明字标样式（无底胶囊）
    if (rule.badgeStyle == "vivid" || rule.badgeStyle == "clear") {
        WordmarkBadge(rule, height, slotWidth, fontScale, base, base2, label, sub)
        return
    }
    // 圆角设置：默认 6dp 时接近原形状，调大更圆、调小更方
    val shape = RoundedCornerShape(cornerRadius)

    val textColor: Color
    val subColor: Color
    var modifier = Modifier.width(slotWidth).height(height)
    when (rule.badgeStyle) {
        "neon" -> {
            // 霓虹：彩色深底（本组色压暗）+ 双色发光边，不再黑底单调
            textColor = base.lighten(0.45f); subColor = base2.lighten(0.35f)
            modifier = modifier
                .shadow(6.dp, shape, ambientColor = base, spotColor = base2)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(base.darken(0.28f), base2.darken(0.32f)),
                    ),
                )
                .border(2.dp, base.lighten(0.2f), shape)
        }
        "gold" -> {
            // 典藏：本组色压暗打底 + 金字金边，不再整包一个黑金样
            textColor = Color(0xFFFFD970); subColor = Color(0xFFF5C451)
            modifier = modifier
                .shadow(4.dp, shape, ambientColor = base, spotColor = base2)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(base.darken(0.38f), base2.darken(0.45f), base.darken(0.38f)),
                    ),
                )
                .border(1.dp, Color(0xFFF5C451), shape)
        }
        "graffiti" -> {
            textColor = base.lighten(0.15f); subColor = Color.White.copy(alpha = 0.9f)
            modifier = modifier.graphicsLayer { rotationZ = -2f }
        }
        "candy" -> {
            textColor = base.darken(0.45f); subColor = base.darken(0.25f)
            modifier = modifier
                .shadow(3.dp, shape, ambientColor = base, spotColor = base2)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(base.lighten(0.72f), base2.lighten(0.58f)),
                    ),
                )
                .border(1.5.dp, Color.White.copy(alpha = 0.9f), shape)
        }
        "vivid" -> {
            // 星影多彩主样式：本组双色对角渐变 + 白字 + 彩色光晕，鲜艳醒目
            textColor = Color.White; subColor = Color.White.copy(alpha = 0.92f)
            modifier = modifier
                .shadow(5.dp, shape, ambientColor = base, spotColor = base2)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(base.lighten(0.12f), base, base2),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.5f), shape)
        }
        else -> { // rainbow 双色渐变
            textColor = Color.White; subColor = Color.White.copy(alpha = 0.9f)
            modifier = modifier
                .shadow(4.dp, shape, ambientColor = base, spotColor = base2)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(base.lighten(0.15f), base, base2),
                    ),
                )
                .border(1.dp, Color.White.copy(alpha = 0.4f), shape)
        }
    }

    if (rule.badgeStyle == "graffiti") {
        // 涂鸦街头（俏皮版）：每个字歪一点、上下错开弯弯扭扭，粗黑描边，
        // 颜色逐字跳，头上顶个小皇冠，照模板那种涂鸦字
        val palette = listOf(
            Color(0xFFFBBF24), Color(0xFF38BDF8), Color(0xFFF472B6),
            Color(0xFF4ADE80), Color(0xFFA78BFA), Color(0xFFFB923C),
        )
        val charSize = (height.value * (if (label.length > 7) 0.42f else 0.56f) * fontScale).sp
        Box(
            modifier = Modifier.width(slotWidth).height(height),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "♛",
                        color = Color(0xFFFBBF24),
                        fontSize = (height.value * 0.34f * fontScale).sp,
                        fontWeight = FontWeight.Black,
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
                            listOf(-2.8f to 0f, 2.8f to 0f, 0f to -2.8f, 0f to 2.8f, -2f to -2f, 2f to -2f, -2f to 2f, 2f to 2f).forEach { (dx, dy) ->
                                Text(
                                    text = ch.toString(),
                                    color = Color.Black.copy(alpha = 0.9f),
                                    fontSize = charSize,
                                    fontWeight = FontWeight.Black,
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
                                fontWeight = FontWeight.Black,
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
                        fontSize = (height.value * 0.28f * fontScale).sp,
                        fontWeight = FontWeight.Black,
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
        // 透明字标：没底色，主标本组色粗体，副标第二色小字在下面一行，不再白字单调
        Box(
            modifier = Modifier.width(slotWidth).height(height),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = label,
                    color = base.lighten(0.3f),
                    fontSize = (height.value * (if (label.length > 7) 0.40f else 0.52f) * fontScale).sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(
                        shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 3f),
                    ),
                    maxLines = 1,
                )
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        color = base2.lighten(0.3f),
                        fontSize = (height.value * 0.30f * fontScale).sp,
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
                // 镂空描边（neon）稍微粗体，涂鸦也粗体
                fontWeight = if (rule.badgeStyle == "neon" ||
                    rule.badgeStyle == "graffiti"
                ) {
                    FontWeight.Black
                } else {
                    FontWeight.ExtraBold
                },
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
                        "rainbow", "vivid" ->
                            Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 2f)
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

/**
 * 透明字标（照播放页截图）：透明底、无胶囊，主标白字带本组彩色光晕，
 * 副标彩色小字居中在下面一行（1080p / -FULL HD-、HEVC / H.265），
 * 8 BIT 下面一排彩条，AAC 左边均衡器彩条，类型（剧情/科幻奇幻）白字加彩色短线。
 * 大小整齐：一排六个、双排，槽位由 MediaBadgeRow 统一。
 */
@Composable
private fun WordmarkBadge(
    rule: MediaBadgeRule,
    height: Dp,
    slotWidth: Dp,
    fontScale: Float,
    base: Color,
    base2: Color,
    label: String,
    sub: String,
) {
    val upper = label.uppercase()
    // 截图里 SDR 下面有小字说明；没副标的常见标补一句小副标，其余用彩色短线
    val effectiveSub = sub.ifBlank {
        when (upper) {
            "SDR" -> "STANDARD DYNAMIC RANGE"
            "HDR" -> "HIGH DYNAMIC RANGE"
            "HDR10" -> "HIGH DYNAMIC RANGE"
            "AAC" -> ""
            else -> ""
        }
    }
    val isBit = upper.contains("BIT")
    val isAudio = upper in setOf("AAC", "AC3", "EAC3", "DTS", "FLAC", "MP3", "OPUS", "TRUEHD") ||
        upper.contains("ATMOS")
    val isCodec = upper in setOf("HEVC", "AVC", "AV1", "VP9", "H.264", "H.265", "X264", "X265")
    val mainSize = (height.value * when {
        label.length > 8 -> 0.38f
        label.length > 5 -> 0.46f
        else -> 0.56f
    } * fontScale).sp
    val subSize = (height.value * (if (effectiveSub.length > 12) 0.20f else 0.27f) * fontScale).sp
    val accent = base.lighten(0.25f)
    val accent2 = base2.lighten(0.25f)
    Box(
        modifier = Modifier.width(slotWidth).height(height),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (isAudio) {
                    // AAC 左边均衡器彩条
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                    ) {
                        listOf(0.32f, 0.52f, 0.40f, 0.60f).forEachIndexed { i, f ->
                            Box(
                                Modifier
                                    .width(2.5.dp)
                                    .height(height * f)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(if (i % 2 == 0) accent else accent2),
                            )
                        }
                    }
                }
                if (isCodec) {
                    Text(
                        "⌜", color = accent, fontSize = subSize,
                        fontWeight = FontWeight.Black, maxLines = 1,
                    )
                }
                Text(
                    text = label,
                    fontSize = mainSize,
                    fontWeight = FontWeight.Black,
                    fontStyle = if (label.all { it.code < 128 }) {
                        FontStyle.Italic
                    } else {
                        FontStyle.Normal
                    },
                    style = TextStyle(
                        brush = Brush.horizontalGradient(
                            listOf(Color.White, accent.lighten(0.45f), Color.White),
                        ),
                        shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.5f), 3.5f),
                    ),
                    maxLines = 1,
                )
                if (isCodec) {
                    Text(
                        "⌟", color = accent2, fontSize = subSize,
                        fontWeight = FontWeight.Black, maxLines = 1,
                    )
                }
            }
            when {
                isBit -> {
                    // 8 BIT 下面一排彩条
                    Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                        listOf(
                            0xFF38BDF8, 0xFF4ADE80, 0xFFFACC15, 0xFFFB923C,
                            0xFFF472B6, 0xFFA78BFA, 0xFF38BDF8, 0xFF4ADE80,
                        ).forEach { c ->
                            Box(
                                Modifier
                                    .width(5.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(Color(c)),
                            )
                        }
                    }
                }
                effectiveSub.isNotBlank() -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            Modifier.width(8.dp).height(2.dp)
                                .background(accent.copy(alpha = 0.9f)),
                        )
                        Text(
                            text = effectiveSub,
                            color = accent2,
                            fontSize = subSize,
                            fontWeight = FontWeight.Black,
                            style = TextStyle(
                                shadow = Shadow(
                                    Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), 2f,
                                ),
                            ),
                            maxLines = 1,
                        )
                        Box(
                            Modifier.width(8.dp).height(2.dp)
                                .background(accent2.copy(alpha = 0.9f)),
                        )
                    }
                }
                else -> {
                    // 剧情/科幻奇幻等文字标：下面一条彩色渐变短线
                    Box(
                        Modifier
                            .width(height * 1.1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Brush.horizontalGradient(listOf(accent, accent2))),
                    )
                }
            }
        }
    }
}
