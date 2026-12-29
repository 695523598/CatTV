package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

/**
 * 媒体徽章排：按匹配到的规则横排显示徽章图（Coil 加载，PNG/SVG 都认，
 * SVG 靠 coil-svg 自动注册解码）。图加载失败时退化为同名文字小标，不留空洞。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaBadgeRow(
    rules: List<MediaBadgeRule>,
    modifier: Modifier = Modifier,
    badgeHeight: Dp = 22.dp,
    centered: Boolean = false,
) {
    if (rules.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(
            6.dp,
            if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        rules.forEach { rule ->
            MediaBadgeImage(rule = rule, height = badgeHeight)
        }
    }
}

@Composable
private fun MediaBadgeImage(rule: MediaBadgeRule, height: Dp) {
    var failed by remember(rule.imageURL) { mutableStateOf(false) }
    if (failed) {
        Box(
            modifier = Modifier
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
                color = Color(0xFFC9A227),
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
                .height(height)
                .widthIn(max = 120.dp),
        )
    }
}
