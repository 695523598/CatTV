package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.api.MdbListApi
import com.github.avbox.osc.util.HomeSettings

/**
 * 评分徽章行（首页沉浸海报与详情页共用）：渐变小徽章，居中自动换行。
 *
 * 仿模板图的排布：分级徽章（年龄段色块 + 白底分级名拼在一起）单独一行居中在徽章行正上方，
 * 接着 IMDb 黄底黑字、TMDB 青绿底黑字、豆绿底白字、Trakt 紫色圆对勾、
 * 烂番茄/爆米花用 emoji、MC 绿底白字，徽章后跟加粗数字，尺寸不大不小。
 * 有哪个显示哪个，全部没有时不占位。
 *
 * 大小由设置「评分图标」滑杆控制（60%–160%，默认 100%=原大小），
 * 显示/隐藏与顺序也按该设置（点按隐藏、长按拖动排序），
 * 标签字号、数字字号、徽章高度、内边距、间距整体等比缩放，
 * 整排统一高度垂直居中，放大缩小都保持对齐不弯。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatingBadgesRow(
    badges: List<MdbListApi.Rating>,
    ageRating: String? = null,
    modifier: Modifier = Modifier,
    // 评分缺失原因小字（详情页用）：没填 key/额度用完等，显示在徽章行下方
    hint: String? = null,
) {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val order by HomeSettings.ratingBadgeOrderFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
    val metrics = BadgeMetrics(scalePercent / 100f)
    val byLabel = badges.associateBy { it.label }
    val knownLabels = HomeSettings.RatingBadgeKind.entries.map { it.label }.toSet()
    val hasVisible = order.any { kind ->
        kind !in hidden && when (kind) {
            HomeSettings.RatingBadgeKind.Age -> !ageRating.isNullOrEmpty()
            else -> byLabel.containsKey(kind.label)
        }
    } || badges.any { it.label !in knownLabels }
    if (!hasVisible && hint.isNullOrBlank()) return
    // 分级标单独一行居中，放在评分徽章行正上方中间（仿模板图），
    // 徽章多换行时分级仍居中不被挤到边上；隐藏设置照常生效
    val showAge = !ageRating.isNullOrEmpty() &&
        HomeSettings.RatingBadgeKind.Age !in hidden
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(metrics.rowSpacing),
    ) {
        if (showAge) {
            AgeRatingBadge(ageRating = ageRating!!, metrics = metrics)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(metrics.itemSpacing, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(metrics.rowSpacing),
            modifier = Modifier.fillMaxWidth(),
        ) {
            order.forEach { kind ->
                if (kind in hidden || kind == HomeSettings.RatingBadgeKind.Age) return@forEach
                byLabel[kind.label]?.let { badge ->
                    SolidRatingBadge(badge = badge, metrics = metrics)
                }
            }
            // 未知来源（以后新增的评分）不丢，排在最后照常显示
            badges.filter { it.label !in knownLabels }.forEach { badge ->
                SolidRatingBadge(badge = badge, metrics = metrics)
            }
        }
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                fontSize = 11.sp,
                color = Color(0xFF8A8A8A),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

/**
 * 徽章全部尺寸按同一倍数缩放：标准档（1f）即原尺寸
 * （高 18dp、标签 10sp、emoji 13sp、数字 12sp、行高 18sp）。
 */
private class BadgeMetrics(val scale: Float) {
    // 整排徽章统一高度：标签块/圆标/emoji/分级/数字全部同高垂直居中，避免高低不齐「弯了」
    val height: Dp = (18f * scale).dp
    val corner: Dp = (4f * scale).dp
    val labelPadding: Dp = (4f * scale).dp
    val valueStartPadding: Dp = (3f * scale).dp
    val itemSpacing: Dp = (8f * scale).dp
    val rowSpacing: Dp = (4f * scale).dp
    val shadowElevation: Dp = (1.5f * scale).dp
    val highlightWidth: Dp = (0.7f * scale).dp

    // 徽章字号偏小紧凑（仿截图不大不小的比例），不跟随主题大字号；行高与徽章同高
    private val lineHeight: TextUnit = (18f * scale).sp
    val labelStyle = TextStyle(
        fontSize = (10f * scale).sp,
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val emojiStyle = TextStyle(
        fontSize = (13f * scale).sp,
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val valueStyle = TextStyle(
        fontSize = (12f * scale).sp,
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        shadow = Shadow(
            color = Color.Black.copy(alpha = 0.55f),
            offset = Offset(0f, 1f),
            blurRadius = 3f,
        ),
    )
}

/**
 * 分级徽章：年龄段实色块 + 白底分级名左右拼合；分级名拿不到就只显示年龄段。
 * 详情页元信息行单独调用时同样跟随「评分图标」设置（大小与隐藏）。
 */
@Composable
internal fun AgeRatingBadge(ageRating: String) {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
    if (HomeSettings.RatingBadgeKind.Age in hidden) return
    AgeRatingBadge(ageRating = ageRating, metrics = BadgeMetrics(scalePercent / 100f))
}

/**
 * 设置「评分图标」格子里的单个图标（只有色块/emoji，没有数字），
 * 样子与徽章行一致，大小跟随滑杆百分比（格子里再放大一点方便看清）。
 */
@Composable
internal fun RatingBadgeIcon(kind: HomeSettings.RatingBadgeKind) {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val metrics = BadgeMetrics(scalePercent / 100f * 1.4f)
    if (kind == HomeSettings.RatingBadgeKind.Age) {
        AgeRatingBadge(ageRating = "12+", metrics = metrics)
        return
    }
    val style = ratingBadgeStyle(kind.label)
    when {
        style.emoji -> Box(
            modifier = Modifier.height(metrics.height),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = style.label, style = metrics.emojiStyle, maxLines = 1)
        }
        style.circle -> Box(
            modifier = Modifier
                .size(metrics.height)
                .gradientBadge(style.badgeColor, metrics, circle = true),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = style.label,
                style = metrics.labelStyle,
                fontWeight = FontWeight.Bold,
                color = style.labelColor,
                maxLines = 1,
            )
        }
        else -> Box(
            modifier = Modifier
                .height(metrics.height)
                .gradientBadge(style.badgeColor, metrics)
                .padding(horizontal = metrics.labelPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = style.label,
                style = metrics.labelStyle,
                fontWeight = FontWeight.Bold,
                color = style.labelColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * 渐变质感：同色系上亮下深 + 顶部细高光边，仿参考截图标签块的细腻渐变。
 * 只换底色画法，尺寸/对齐/缩放逻辑不变。
 */
private fun gradientBrush(base: Color): Brush = Brush.verticalGradient(
    colorStops = arrayOf(
        0f to lerp(base, Color.White, 0.28f),
        0.45f to base,
        1f to lerp(base, Color.Black, 0.18f),
    ),
)

/** 标签块修饰：轻阴影 + 圆角裁切 + 渐变底 + 顶部高光细边。 */
private fun Modifier.gradientBadge(base: Color, metrics: BadgeMetrics, circle: Boolean = false): Modifier {
    val shape = if (circle) CircleShape else RoundedCornerShape(metrics.corner)
    return this
        .shadow(elevation = metrics.shadowElevation, shape = shape, clip = false)
        .clip(shape)
        .background(gradientBrush(base))
        .border(
            width = metrics.highlightWidth,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.55f),
                    Color.White.copy(alpha = 0.08f),
                    Color.Black.copy(alpha = 0.12f),
                ),
            ),
            shape = shape,
        )
}

@Composable
private fun AgeRatingBadge(ageRating: String, metrics: BadgeMetrics) {
    // 年龄段配色+分级名按区间映射（7+ 属保护级，不再误标限制级）
    val ageNumber = ageRating.filter { it.isDigit() }.toIntOrNull()
    val ageColor = when {
        ageNumber == null -> Color(0xFFF29900)
        ageNumber < 6 -> Color(0xFF00B51D)
        ageNumber < 12 -> Color(0xFFF29900)
        ageNumber < 15 -> Color(0xFFF5C518)
        ageNumber < 18 -> Color(0xFFF29900)
        else -> Color(0xFFE5484D)
    }
    val ageTextColor = if (ageNumber != null && ageNumber in 12..14) Color.Black else Color.White
    val ageName = when {
        ageNumber == null -> null
        ageNumber < 6 -> "普遍级"
        ageNumber < 12 -> "保护级"
        ageNumber < 15 -> "辅12级"
        ageNumber < 18 -> "辅15级"
        else -> "限制级"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(metrics.height)
            .shadow(
                elevation = metrics.shadowElevation,
                shape = RoundedCornerShape(metrics.corner),
                clip = false,
            )
            .clip(RoundedCornerShape(metrics.corner))
            .border(
                width = metrics.highlightWidth,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.08f),
                        Color.Black.copy(alpha = 0.12f),
                    ),
                ),
                shape = RoundedCornerShape(metrics.corner),
            ),
    ) {
        Box(
            modifier = Modifier
                .height(metrics.height)
                .background(gradientBrush(ageColor))
                .padding(horizontal = metrics.labelPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = ageRating,
                style = metrics.labelStyle,
                fontWeight = FontWeight.Bold,
                color = ageTextColor,
                maxLines = 1,
            )
        }
        if (ageName != null) {
            Box(
                modifier = Modifier
                    .height(metrics.height)
                    .background(gradientBrush(Color(0xFFF2F2F2)))
                    .padding(horizontal = metrics.labelPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ageName,
                    style = metrics.labelStyle,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF222222),
                    maxLines = 1,
                )
            }
        }
    }
}

private class RatingBadgeStyle(
    val label: String,
    val badgeColor: Color,
    val labelColor: Color,
    val circle: Boolean = false,
    val emoji: Boolean = false,
)

/** 品牌色块：同色系上下渐变底 + 对比色字，和参考截图一致。 */
private fun ratingBadgeStyle(label: String): RatingBadgeStyle = when (label) {
    "IMDb" -> RatingBadgeStyle("IMDb", Color(0xFFF5C518), Color.Black)
    "TMDB" -> RatingBadgeStyle("TMDB", Color(0xFF01B4E4), Color.Black)
    "豆瓣" -> RatingBadgeStyle("豆", Color(0xFF00B51D), Color.White)
    "Trakt" -> RatingBadgeStyle("✓", Color(0xFF9B4DCA), Color.White, circle = true)
    "烂番茄" -> RatingBadgeStyle("🍅", Color.Transparent, Color.White, emoji = true)
    "爆米花" -> RatingBadgeStyle("🍿", Color.Transparent, Color.White, emoji = true)
    "MC" -> RatingBadgeStyle("MC", Color(0xFF66CC33), Color.White)
    else -> RatingBadgeStyle(label, Color(0xFF555555), Color.White)
}

/** 单个评分：小色块（或圆对勾/emoji）+ 加粗数字，数字带轻阴影压海报可读。 */
@Composable
private fun SolidRatingBadge(badge: MdbListApi.Rating, metrics: BadgeMetrics) {
    val style = ratingBadgeStyle(badge.label)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(metrics.height),
    ) {
        when {
            // emoji 装进同高盒子居中，基线与标签块/数字对齐，不再高低不齐
            style.emoji -> Box(
                modifier = Modifier.height(metrics.height),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.label,
                    style = metrics.emojiStyle,
                    maxLines = 1,
                )
            }

            style.circle -> Box(
                modifier = Modifier
                    .size(metrics.height)
                    .gradientBadge(style.badgeColor, metrics, circle = true),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.label,
                    style = metrics.labelStyle,
                    fontWeight = FontWeight.Bold,
                    color = style.labelColor,
                    maxLines = 1,
                )
            }

            else -> Box(
                modifier = Modifier
                    .height(metrics.height)
                    .gradientBadge(style.badgeColor, metrics)
                    .padding(horizontal = metrics.labelPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.label,
                    style = metrics.labelStyle,
                    fontWeight = FontWeight.Bold,
                    color = style.labelColor,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = badge.valueText,
            style = metrics.valueStyle,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(start = metrics.valueStartPadding),
        )
    }
}
