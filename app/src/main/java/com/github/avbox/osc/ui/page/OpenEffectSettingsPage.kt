package com.github.avbox.osc.ui.page

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.player.OpenEffectVisual
import com.github.avbox.osc.util.OpenEffect
import com.github.avbox.osc.util.PlaybackPrefs
import com.github.avbox.osc.util.TmdbImages

/**
 * 开播特效整页（照用户截图）：全屏一页，不再底部弹层来回翻。
 * 顶部「‹ 返回 播放偏好」，标题+重播预览，沉浸海报预览区，
 * 四分组胶囊、动画时长胶囊，底部取消/确定。
 * 取消/返回还原进入前的值（不落盘），确定才保存，与旧弹窗语义一致。
 */
@Composable
fun OpenEffectSettingsScreen(onNavigateBack: () -> Unit) {
    var selected by remember { mutableStateOf(PlaybackPrefs.openEffect) }
    var duration by remember { mutableIntStateOf(PlaybackPrefs.openEffectDurationMs) }
    var replayKey by remember { mutableIntStateOf(0) }

    BackHandler { onNavigateBack() }

    AppTopBarScaffold(
        titleContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.common_back),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.settings_entry_play_preference),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        navigationIcon = {
            TopBarActionBox(R.drawable.ic_arrow_left, stringResource(R.string.common_back), onClick = onNavigateBack)
        },
    ) { topPad, _ ->
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(Modifier.height(topPad + 10.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_open_effect),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.settings_open_effect_replay),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { replayKey++ }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))

                // 沉浸海报预览：真实海报/backdrop 铺满，特效就在这张图上播
                OpenEffectImmersivePreview(
                    effect = selected,
                    durationMs = duration,
                    replayKey = replayKey,
                )

                OpenEffect.CATEGORIES.forEach { category ->
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = category,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OpenEffect.entries.filter { it.category == category }
                        .chunked(3)
                        .forEach { rowEffects ->
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowEffects.forEach { effect ->
                                    OpenEffectChip(
                                        label = effect.label,
                                        isSelected = effect == selected,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        selected = effect
                                        replayKey++
                                    }
                                }
                                repeat(3 - rowEffects.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_open_effect_duration),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "$duration ms",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlaybackPrefs.OPEN_EFFECT_DURATIONS.forEach { ms ->
                        OpenEffectChip(
                            label = "$ms",
                            isSelected = ms == duration,
                            modifier = Modifier.weight(1f),
                        ) {
                            duration = ms
                            replayKey++
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            // 底部取消/确定（照截图：取消文字钮 + 确定实色大胶囊）
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onNavigateBack) {
                    Text(
                        stringResource(R.string.common_cancel),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Button(
                    onClick = {
                        PlaybackPrefs.setOpenEffect(selected)
                        PlaybackPrefs.setOpenEffectDurationMs(duration)
                        onNavigateBack()
                    },
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        stringResource(R.string.common_confirm),
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

/** 特效/时长胶囊：选中实色主题色，未选描边透明底，字不大。 */
@Composable
private fun OpenEffectChip(
    label: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
            )
            .border(
                width = 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            maxLines = 1,
            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 沉浸海报预览区：共享海报池（首页已加载优先、TMDB 热门兜底）取真实
 * 影片图，优先横版 backdrop 剧照，没有用海报裁切铺满；底部渐变压暗
 * + 主题氛围色晕染，片名小字叠左下，特效动画在这张沉浸海报上播。
 * 加载失败自动换下一张，全失败才渐变占位，不留空白。
 */
@Composable
private fun OpenEffectImmersivePreview(
    effect: OpenEffect,
    durationMs: Int,
    replayKey: Int,
) {
    val pool = rememberPreviewPosterPool()
    val candidates = remember(pool) {
        pool.mapNotNull { video ->
            val backdrop = TmdbPoster.cachedBackdrops(video.name, video.year, video.en)
                ?.firstOrNull { it.isNotBlank() }
            val url = when {
                backdrop != null && backdrop.startsWith("http") -> backdrop
                backdrop != null -> TmdbImages.imageUrl(backdrop, false)
                else -> normalizePreviewPic(video.pic)
            } ?: return@mapNotNull null
            url to video.name.orEmpty()
        }.distinctBy { it.first }
    }
    var attempt by remember(pool) { mutableIntStateOf(0) }
    val current = candidates.getOrNull(attempt)

    var progress by remember(replayKey, effect) { mutableStateOf(0f) }
    LaunchedEffect(replayKey, effect, durationMs) {
        if (effect == OpenEffect.NONE) {
            progress = 1f
            return@LaunchedEffect
        }
        val anim = Animatable(0f)
        progress = 0f
        anim.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing)) {
            progress = value
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                        Color(0xFF14161F),
                    ),
                    start = Offset.Zero,
                    end = Offset.Infinite,
                )
            ),
    ) {
        if (current != null) {
            AsyncImage(
                model = current.first,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { attempt++ },
            )
        }
        // 氛围色晕染：主题色从左下淡淡漫上来（沉浸海报同思路）
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                            Color.Transparent,
                        ),
                        center = Offset(0f, 1200f),
                        radius = 900f,
                    )
                ),
        )
        // 底部渐变压暗，片名和特效都压得住
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.62f),
                    )
                ),
        )
        // 特效动画就在这张沉浸海报上播
        OpenEffectVisual(
            effect = effect,
            progress = progress,
            posterUrl = current?.first,
            title = current?.second.orEmpty(),
            modifier = Modifier.fillMaxSize(),
        )
        if (effect == OpenEffect.NONE) {
            Text(
                stringResource(R.string.settings_open_effect_none_hint),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        // 片名小字左下（字不要太大）
        val title = current?.second.orEmpty()
        if (title.isNotBlank()) {
            Text(
                text = title,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 12.dp, end = 14.dp),
            )
        }
    }
}
