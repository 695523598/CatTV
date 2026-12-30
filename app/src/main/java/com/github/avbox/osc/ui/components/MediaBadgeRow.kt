package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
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
