package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.api.MdbListApi

/**
 * 评分徽章行（首页沉浸海报与详情页共用）：液态玻璃胶囊，居中自动换行。
 *
 * 玻璃效果用半透明深色衬底 + 品牌色半透明渐变 + 顶部高光 + 细亮边框 + 轻阴影模拟，
 * 不走 libs:backdrop 真模糊：现有 backdrop 只记录顶栏区域/详情页顶栏按钮，
 * 徽章所在位置不在记录层内，且一排七八个胶囊各做一次 blur+lens 在轮播滑动时太重。
 * 品牌色保留辨识度：标签文字用品牌亮色（IMDb 黄、豆绿等），数字白色加粗带文字阴影，
 * 压在海报上也读得清。顺序：年龄分级、IMDb、TMDB、豆瓣、Trakt、烂番茄、爆米花、MC，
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
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (!ageRating.isNullOrEmpty()) {
            GlassRatingCapsule(accent = AgeRatingAccent) {
                GlassBadgeText(text = ageRating, color = Color.White, bold = true)
            }
            GlassRatingCapsule(accent = Color.White) {
                GlassBadgeText(text = "限制级", color = Color.White)
            }
        }
        badges.forEach { badge ->
            val style = ratingBadgeStyle(badge.label)
            GlassRatingCapsule(accent = style.accent) {
                GlassBadgeText(text = style.label, color = style.accent, bold = true)
                GlassBadgeText(
                    text = badge.valueText,
                    color = Color.White,
                    bold = true,
                    modifier = Modifier.padding(start = 5.dp),
                )
            }
        }
    }
}

private val AgeRatingAccent = Color(0xFFE5484D)

private class RatingBadgeStyle(val label: String, val accent: Color)

/** 品牌标签与亮色：深色玻璃底上用比原品牌色更亮的一档，保证可读。 */
private fun ratingBadgeStyle(label: String): RatingBadgeStyle = when (label) {
    "IMDb" -> RatingBadgeStyle("IMDb", Color(0xFFF5C518))
    "TMDB" -> RatingBadgeStyle("TMDB", Color(0xFF2EC5F0))
    "豆瓣" -> RatingBadgeStyle("豆", Color(0xFF3DDC68))
    "Trakt" -> RatingBadgeStyle("✓", Color(0xFFC77DFF))
    "烂番茄" -> RatingBadgeStyle("🍅", Color(0xFFFF6B5E))
    "爆米花" -> RatingBadgeStyle("🍿", Color(0xFFFFC94D))
    "MC" -> RatingBadgeStyle("MC", Color(0xFF7ED957))
    "Letterboxd" -> RatingBadgeStyle("LB", Color(0xFF40BCF4))
    else -> RatingBadgeStyle(label, Color(0xFFB8BDC7))
}

/** 液态玻璃胶囊：半透明衬底、品牌色渐变、顶部高光、细亮边框、轻阴影。 */
@Composable
private fun GlassRatingCapsule(
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.35f),
            )
            .clip(shape)
            // 深色半透明衬底，保证压在亮海报上数字也读得清
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1A1D24).copy(alpha = 0.42f),
                        Color.Black.copy(alpha = 0.34f),
                    ),
                ),
            )
            // 品牌色半透明玻璃层，上浓下淡
            .background(
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = 0.40f),
                        accent.copy(alpha = 0.14f),
                    ),
                ),
            )
            // 顶部高光，液态玻璃的反光感
            .background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.38f),
                    0.45f to Color.White.copy(alpha = 0.06f),
                    0.6f to Color.Transparent,
                ),
            )
            // 细亮边框：上亮下暗，带一点品牌色
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.75f),
                        Color.White.copy(alpha = 0.18f),
                        accent.copy(alpha = 0.45f),
                    ),
                ),
                shape = shape,
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        content = content,
    )
}

@Composable
private fun GlassBadgeText(
    text: String,
    color: Color,
    bold: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall.copy(
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.45f),
                offset = Offset(0f, 1f),
                blurRadius = 3f,
            ),
        ),
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        color = color,
        maxLines = 1,
        modifier = modifier,
    )
}
