package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.api.MdbListApi

/**
 * 评分徽章行（首页沉浸海报与详情页共用）：实色小徽章，居中自动换行。
 *
 * 仿参考截图的紧凑排布：分级徽章（年龄段色块 + 白底分级名拼在一起）在最前，
 * 接着 IMDb 黄底黑字、TMDB 青绿底黑字、豆绿底白字、Trakt 紫色圆对勾、
 * 烂番茄/爆米花用 emoji、MC 绿底白字，徽章后跟加粗数字，尺寸不大不小。
 * 有哪个显示哪个，全部没有时不占位。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatingBadgesRow(
    badges: List<MdbListApi.Rating>,
    ageRating: String? = null,
    modifier: Modifier = Modifier,
) {
    if (badges.isEmpty() && ageRating.isNullOrEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (!ageRating.isNullOrEmpty()) {
            AgeRatingBadge(ageRating = ageRating)
        }
        badges.forEach { badge ->
            SolidRatingBadge(badge = badge)
        }
    }
}

/** 分级徽章：年龄段实色块 + 白底分级名左右拼合；分级名拿不到就只显示年龄段。 */
@Composable
internal fun AgeRatingBadge(ageRating: String) {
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
        modifier = Modifier.clip(RoundedCornerShape(4.dp)),
    ) {
        Box(
            modifier = Modifier
                .background(ageColor)
                .padding(horizontal = 4.dp, vertical = 1.dp),
        ) {
            Text(
                text = ageRating,
                style = BadgeLabelStyle,
                fontWeight = FontWeight.Bold,
                color = ageTextColor,
                maxLines = 1,
            )
        }
        if (ageName != null) {
            Box(
                modifier = Modifier
                    .background(Color.White)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = ageName,
                    style = BadgeLabelStyle,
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

/** 品牌色块：实色底 + 对比色字，和参考截图一致。 */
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
private fun SolidRatingBadge(badge: MdbListApi.Rating) {
    val style = ratingBadgeStyle(badge.label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            style.emoji -> Text(
                text = style.label,
                fontSize = 13.sp,
                maxLines = 1,
            )

            style.circle -> Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(style.badgeColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.label,
                    style = BadgeLabelStyle,
                    fontWeight = FontWeight.Bold,
                    color = style.labelColor,
                    maxLines = 1,
                )
            }

            else -> Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(style.badgeColor)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = style.label,
                    style = BadgeLabelStyle,
                    fontWeight = FontWeight.Bold,
                    color = style.labelColor,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = badge.valueText,
            style = BadgeValueStyle,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(start = 3.dp),
        )
    }
}

// 徽章字号偏小紧凑（仿截图不大不小的比例），不跟随主题大字号
private val BadgeLabelStyle = TextStyle(fontSize = 10.sp, lineHeight = 12.sp)

private val BadgeValueStyle = TextStyle(
    fontSize = 12.sp,
    lineHeight = 14.sp,
    shadow = Shadow(
        color = Color.Black.copy(alpha = 0.55f),
        offset = Offset(0f, 1f),
        blurRadius = 3f,
    ),
)
