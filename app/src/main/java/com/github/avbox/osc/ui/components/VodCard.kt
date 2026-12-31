package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.api.RatingLookup
import com.github.avbox.osc.bean.Movie
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.github.avbox.osc.util.HomeSettings

enum class VodCardStyle { Overlay, Stacked }

/**
 * 首页列表卡片。自定义首页卡片开启时按「选择视图」样式渲染：
 * 竖向卡片（2:3 海报+图下标题年份）/ 横向卡片（16:9 封面+图上标题年份）/
 * 宽幕选映（大图横滑）/ 电影手记 / 拱窗海报 / 双排剧照，
 * 并应用圆角、标题行数、评分角标设置。自定义关时与原来一致（竖向、圆角16、标题1行）。
 * forceCustom 供设置页预览，previewViewStyle 供预览列表逐个展示每种视图。
 */
@Composable
fun VodCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: VodCardStyle = VodCardStyle.Overlay,
    forceCustom: Boolean = false,
    previewViewStyle: HomeSettings.CardViewStyle? = null,
) {
    val customCard by HomeSettings.customCardFlow.collectAsStateWithLifecycle()
    val cardCornerDp by HomeSettings.cardCornerDpFlow.collectAsStateWithLifecycle()
    val cardTitleLines by HomeSettings.cardTitleLinesFlow.collectAsStateWithLifecycle()
    val cardShowBadge by HomeSettings.cardShowBadgeFlow.collectAsStateWithLifecycle()
    val cardViewStyle by HomeSettings.cardViewStyleFlow.collectAsStateWithLifecycle()
    val useCustom = customCard || forceCustom
    val corner = if (useCustom) cardCornerDp.dp else 16.dp
    val titleLines = if (useCustom) cardTitleLines else 1
    val showBadge = !useCustom || cardShowBadge
    val viewStyle = previewViewStyle
        ?: if (useCustom) cardViewStyle else HomeSettings.CardViewStyle.Vertical

    if (style == VodCardStyle.Stacked) {
        when (viewStyle) {
            HomeSettings.CardViewStyle.Horizontal ->
                LandscapeCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge, wide = false)
            HomeSettings.CardViewStyle.Wide ->
                LandscapeCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge, wide = true)
            HomeSettings.CardViewStyle.Journal ->
                JournalCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.Arch ->
                ArchCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.DoubleStill ->
                DoubleStillCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.BigHorizontal ->
                BigHorizontalCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.SquareGrid ->
                SquareGridCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.GlassCapsule ->
                GlassCapsuleCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.SlantDuo ->
                SlantDuoCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.TicketStub ->
                TicketStubCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.Gallery3D ->
                Gallery3DCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.ArcShelf ->
                ArcShelfCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.ParallaxWide ->
                ParallaxWideCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.MirrorLake ->
                MirrorLakeCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.Polaroid ->
                PolaroidCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.CurtainCinema ->
                CurtainCinemaCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.CorridorMirror ->
                CorridorMirrorCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.DualScreen ->
                DualScreenCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.FanShadow ->
                FanShadowCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.VinylRecord ->
                VinylRecordCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.BlindsLight ->
                BlindsLightCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.ComicPanels ->
                ComicPanelsCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.SpotlightStage ->
                SpotlightStageCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.HardcoverAlbum ->
                HardcoverAlbumCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.RetroTv ->
                RetroTvCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.StarTrail ->
                StarTrailCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.CloseUp ->
                CloseUpCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.SideInfo ->
                SideInfoCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.Summary ->
                SummaryCard(video, onClick, onLongClick, modifier, corner, titleLines, showBadge)
            HomeSettings.CardViewStyle.Vertical ->
                VerticalCard(
                    video, onClick, onLongClick, modifier, corner, titleLines, showBadge,
                    showYear = useCustom,
                )
        }
        return
    }

    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Box(modifier = Modifier.aspectRatio(2f / 3f)) {
            CardPoster(video)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.8f),
                        )
                    ),
            )
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = Color.White,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = videoMeta(video)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CardPoster(video: Movie.Video) {
    VodPoster(
        video.name, video.pic,
        year = video.year, sourceKey = video.sourceKey,
        tmdbCacheOnly = true, altName = video.en,
    )
}

private fun videoMeta(video: Movie.Video): String = buildString {
    if (video.year > 0) append(video.year)
    if (!video.area.isNullOrBlank()) {
        if (isNotEmpty()) append(" / ")
        append(video.area)
    }
}


/** 侧边信息卡：左侧 2:3 海报，右侧标题/年份地区/备注信息，整卡底色。 */
@Composable
private fun SideInfoCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.34f)
                    .aspectRatio(2f / 3f),
            ) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = videoMeta(video)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!video.note.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = video.note.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** 图文摘要：16:9 横版封面，下方标题/年份地区/备注信息区。 */
@Composable
private fun SummaryCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Box(modifier = Modifier.aspectRatio(16f / 9f)) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOf(videoMeta(video), video.note.orEmpty())
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 竖向卡片：2:3 海报，图下居中标题（自定义时带年份）。 */
@Composable
private fun VerticalCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
    showYear: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = RoundedCornerShape(corner),
        ) {
            Box(modifier = Modifier.aspectRatio(2f / 3f)) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
        }
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
        if (showYear && video.year > 0) {
            Text(
                text = video.year.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 横向卡片 / 宽幕选映：16:9 横版封面，标题年份压图左下，宽幕字更大。 */
@Composable
private fun LandscapeCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
    wide: Boolean,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Box(modifier = Modifier.aspectRatio(16f / 9f)) {
            CardPoster(video)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.4f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.82f),
                        )
                    ),
            )
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(if (wide) 16.dp else 12.dp),
            ) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = if (wide) 20.sp else 16.sp,
                    lineHeight = if (wide) 26.sp else 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = videoMeta(video)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = if (wide) 13.sp else 12.sp,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 电影手记：2:3 海报，图下左对齐标题 + 年份/地区小字，像手记条目。 */
@Composable
private fun JournalCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = RoundedCornerShape(corner),
        ) {
            Box(modifier = Modifier.aspectRatio(2f / 3f)) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
        }
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        )
        val meta = videoMeta(video)
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
            )
        }
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth(0.35f)
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
        )
    }
}

/** 拱窗海报：顶部拱形窗框裁切海报，图下居中标题年份。 */
@Composable
private fun ArchCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = RoundedCornerShape(
                topStart = 999.dp,
                topEnd = 999.dp,
                bottomStart = corner,
                bottomEnd = corner,
            ),
        ) {
            Box(modifier = Modifier.aspectRatio(2f / 3f)) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
        }
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
        if (video.year > 0) {
            Text(
                text = video.year.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 双排剧照：上下两张 16:9 剧照拼一张卡（同封面，第二张压暗区分），图下标题年份。 */
@Composable
private fun DoubleStillCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = RoundedCornerShape(corner),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(modifier = Modifier.aspectRatio(16f / 9f)) {
                    CardPoster(video)
                    if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                }
                Box(modifier = Modifier.aspectRatio(16f / 9f)) {
                    CardPoster(video)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f)),
                    )
                }
            }
        }
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
        val meta = videoMeta(video)
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 大海报横卡：左 2:3 海报，右标题/年份地区/评分，横着一张大卡。 */
@Composable
private fun BigHorizontalCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.38f)
                    .aspectRatio(2f / 3f),
            ) {
                CardPoster(video)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = videoMeta(video)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showBadge) {
                    Box {
                        RatingBadge(video)
                    }
                }
            }
        }
    }
}

/** 圆角方格：方形大圆角海报，图下居中标题年份。 */
@Composable
private fun SquareGridCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = RoundedCornerShape(maxOf(corner, 24.dp)),
        ) {
            Box(modifier = Modifier.aspectRatio(1f)) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
        }
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
        if (video.year > 0) {
            Text(
                text = video.year.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 玻璃胶囊：2:3 海报，底部半透明玻璃胶囊里放标题。 */
@Composable
private fun GlassCapsuleCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Box(modifier = Modifier.aspectRatio(2f / 3f)) {
            CardPoster(video)
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 斜切双封：斜线切开两张封面拼一张横卡，标题年份压图左下。 */
@Composable
private fun SlantDuoCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    val leftShape = GenericShape { size, _ ->
        moveTo(0f, 0f)
        lineTo(size.width * 0.62f, 0f)
        lineTo(size.width * 0.38f, size.height)
        lineTo(0f, size.height)
        close()
    }
    val rightShape = GenericShape { size, _ ->
        moveTo(size.width * 0.65f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(size.width * 0.41f, size.height)
        close()
    }
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Box(modifier = Modifier.aspectRatio(16f / 10f)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(leftShape),
            ) {
                CardPoster(video)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(rightShape),
            ) {
                CardPoster(video)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f)),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.82f),
                        )
                    ),
            )
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
            ) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = videoMeta(video)
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 电影票根：左横版封面压标题，中间齿孔虚线，右侧票根区放年份/评分/地区。 */
@Composable
private fun TicketStubCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2.2f)
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                CardPoster(video)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.4f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.82f),
                            )
                        ),
                )
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp),
                )
            }
            // 齿孔虚线
            Column(
                modifier = Modifier
                    .width(14.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                repeat(7) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            ),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .width(64.dp)
                    .fillMaxHeight()
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (video.year > 0) {
                    Text(
                        text = video.year.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                val badge = if (showBadge) rememberRatingBadgeText(video) else null
                if (badge != null) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (!video.area.isNullOrBlank()) {
                    Text(
                        text = video.area ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

/** 立体画廊：2:3 海报轻微透视倾斜 + 投影，像挂在画廊墙上，图下居中标题年份。 */
@Composable
private fun Gallery3DCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    Column(modifier = modifier.padding(horizontal = 4.dp)) {
        Box(
            modifier = Modifier
                .shadow(14.dp, RoundedCornerShape(corner), clip = false)
                .graphicsLayer {
                    rotationY = -10f
                    cameraDistance = 18f * density
                },
        ) {
            PressableCard(
                onClick = onClick,
                onLongClick = onLongClick,
                shape = RoundedCornerShape(corner),
            ) {
                Box(modifier = Modifier.aspectRatio(2f / 3f)) {
                    CardPoster(video)
                    // 侧面受光渐变，强化立体感
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0f to Color.White.copy(alpha = 0.14f),
                                    0.35f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.22f),
                                )
                            ),
                    )
                    if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                }
            }
        }
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        )
        if (video.year > 0) {
            Text(
                text = video.year.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 弧形展架：海报坐在一条弧形底座上，图下居中标题年份。 */
@Composable
private fun ArcShelfCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = RoundedCornerShape(
                topStart = corner,
                topEnd = corner,
                bottomStart = 4.dp,
                bottomEnd = 4.dp,
            ),
        ) {
            Box(modifier = Modifier.aspectRatio(2f / 3f)) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
        }
        // 弧形底座
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .offset(y = (-2).dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 4.dp,
                        topEnd = 4.dp,
                        bottomStart = 999.dp,
                        bottomEnd = 999.dp,
                    )
                )
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        )
                    )
                ),
        )
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )
        if (video.year > 0) {
            Text(
                text = video.year.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 视差宽幕：21:9 大宽卡，封面放大错层偏移营造视差，左下金线+年份+大标题。 */
@Composable
private fun ParallaxWideCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Box(modifier = Modifier.aspectRatio(21f / 9f)) {
            // 封面放大并左移，前景文字层不动，形成错层视差感（静态，不随滑动重绘）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = (-16).dp)
                    .graphicsLayer {
                        scaleX = 1.18f
                        scaleY = 1.18f
                    },
            ) {
                CardPoster(video)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.55f),
                            0.55f to Color.Transparent,
                        )
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.8f),
                        )
                    ),
            )
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFD8B26A)),
                )
                if (video.year > 0) {
                    Text(
                        text = video.year.toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** 镜湖倒影：竖卡标题年份压图，下方翻转倒影渐隐进背景。 */
@Composable
private fun MirrorLakeCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    val background = MaterialTheme.colorScheme.background
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = RoundedCornerShape(corner),
    ) {
        Column {
            Box(modifier = Modifier.aspectRatio(2f / 3f)) {
                CardPoster(video)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.5f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.78f),
                            )
                        ),
                )
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                ) {
                    if (video.year > 0) {
                        Text(
                            text = video.year.toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = video.name ?: "",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = titleLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // 倒影：同封面上下翻转，渐隐进页面背景
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 1.05f),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleY = -1f
                            alpha = 0.55f
                        },
                ) {
                    CardPoster(video)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to background.copy(alpha = 0.35f),
                                1f to background,
                            )
                        ),
                )
            }
        }
    }
}

/** 拍立得：白边纸质相框、底部留白写标题年份，整卡轻微倾斜。 */
@Composable
private fun PolaroidCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier,
    corner: androidx.compose.ui.unit.Dp,
    titleLines: Int,
    showBadge: Boolean,
) {
    Box(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .rotate(-2f)
            .shadow(10.dp, RoundedCornerShape(4.dp), clip = false),
    ) {
        PressableCard(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = RoundedCornerShape(4.dp),
        ) {
            Column(
                modifier = Modifier
                    .background(Color(0xFFF7F3EA))
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
            ) {
                Box(modifier = Modifier.aspectRatio(4f / 5f)) {
                    CardPoster(video)
                    if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                }
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2B2620),
                    maxLines = titleLines,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                )
                if (video.year > 0) {
                    Text(
                        text = video.year.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8A7F70),
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                    )
                }
            }
        }
    }
}

/** 图下居中标题+年份，多款竖卡共用。 */
@Composable
private fun CardTitleBelow(video: Movie.Video, titleLines: Int) {
    Text(
        text = video.name ?: "",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = titleLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    )
    if (video.year > 0) {
        Text(
            text = video.year.toString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 压图左下标题+年份地区，横卡共用。 */
@Composable
private fun CardTitleOverlay(
    video: Movie.Video,
    titleLines: Int,
    modifier: Modifier = Modifier,
    titleSize: Int = 16,
    center: Boolean = false,
) {
    Column(modifier = modifier.padding(12.dp)) {
        Text(
            text = video.name ?: "",
            style = MaterialTheme.typography.titleLarge,
            fontSize = titleSize.sp,
            lineHeight = (titleSize + 6).sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (center) TextAlign.Center else TextAlign.Start,
            modifier = if (center) Modifier.fillMaxWidth() else Modifier,
        )
        val meta = videoMeta(video)
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (center) TextAlign.Center else TextAlign.Start,
                modifier = if (center) Modifier.fillMaxWidth() else Modifier,
            )
        }
    }
}

@Composable
private fun BottomGradient() {
    Box(
        modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))
        ),
    )
}

/** 折幕影院：16:9 银幕，两侧深红幕布边+金色收边，标题压图。 */
@Composable
private fun CurtainCinemaCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    PressableCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = RoundedCornerShape(corner)) {
        Box(modifier = Modifier.aspectRatio(16f / 9f)) {
            CardPoster(video)
            BottomGradient()
            // 左幕布：深红褶皱渐变 + 内侧金边
            Box(
                modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth(0.13f).fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF4A0E14), Color(0xFF8E1F2C), Color(0xFF5C121B), Color(0xFFD8B26A))
                        )
                    ),
            )
            Box(
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.13f).fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFFD8B26A), Color(0xFF5C121B), Color(0xFF8E1F2C), Color(0xFF4A0E14))
                        )
                    ),
            )
            // 顶部幕帘
            Box(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(10.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFF8E1F2C), Color(0xFFD8B26A)))),
            )
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd).padding(end = 22.dp))
            CardTitleOverlay(video, titleLines, Modifier.align(Alignment.BottomCenter), center = true)
        }
    }
}

/** 回廊镜像：中间海报，左右窄条镜像反射，图下标题年份。 */
@Composable
private fun CorridorMirrorCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(onClick = onClick, onLongClick = onLongClick, shape = RoundedCornerShape(corner)) {
            Row(modifier = Modifier.aspectRatio(1f / 1.25f)) {
                Box(
                    modifier = Modifier.weight(0.22f).fillMaxHeight()
                        .graphicsLayer { scaleX = -1f; alpha = 0.45f },
                ) { CardPoster(video) }
                Box(modifier = Modifier.weight(0.56f).fillMaxHeight()) {
                    CardPoster(video)
                    if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                }
                Box(
                    modifier = Modifier.weight(0.22f).fillMaxHeight()
                        .graphicsLayer { scaleX = -1f; alpha = 0.45f },
                ) { CardPoster(video) }
            }
        }
        CardTitleBelow(video, titleLines)
    }
}

/** 双景银幕：上下双画面分屏，金线分隔，标题压下景。 */
@Composable
private fun DualScreenCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    PressableCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = RoundedCornerShape(corner)) {
        Column {
            Box(modifier = Modifier.aspectRatio(21f / 9f)) {
                CardPoster(video)
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
            Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(Color(0xFFD8B26A)))
            Box(modifier = Modifier.aspectRatio(21f / 9f)) {
                Box(
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = 1.25f; scaleY = 1.25f
                    },
                ) { CardPoster(video) }
                BottomGradient()
                CardTitleOverlay(video, titleLines, Modifier.align(Alignment.BottomStart))
            }
        }
    }
}

/** 悬浮扇影：海报居中，后面两张扇形展开的影子卡，图下标题年份。 */
@Composable
private fun FanShadowCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    Column(modifier = modifier.padding(horizontal = 8.dp)) {
        Box(modifier = Modifier.aspectRatio(2f / 3f)) {
            Box(
                modifier = Modifier.fillMaxSize().rotate(-9f)
                    .clip(RoundedCornerShape(corner))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            )
            Box(
                modifier = Modifier.fillMaxSize().rotate(9f)
                    .clip(RoundedCornerShape(corner))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            )
            Box(
                modifier = Modifier.fillMaxSize()
                    .shadow(12.dp, RoundedCornerShape(corner), clip = false),
            ) {
                PressableCard(onClick = onClick, onLongClick = onLongClick, shape = RoundedCornerShape(corner)) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        CardPoster(video)
                        if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                    }
                }
            }
        }
        CardTitleBelow(video, titleLines)
    }
}

/** 黑胶唱片：黑色圆盘+沟纹，海报压成圆形唱片标，中心孔，图下标题年份。 */
@Composable
private fun VinylRecordCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(onClick = onClick, onLongClick = onLongClick, shape = RoundedCornerShape(corner)) {
            Box(
                modifier = Modifier.aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(0.94f).clip(CircleShape)
                        .background(Color(0xFF111114)),
                    contentAlignment = Alignment.Center,
                ) {
                    // 沟纹
                    listOf(0.92f, 0.8f, 0.68f).forEach { fraction ->
                        Box(
                            modifier = Modifier.fillMaxSize(fraction).clip(CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                        )
                    }
                    Box(
                        modifier = Modifier.fillMaxSize(0.56f).clip(CircleShape),
                    ) { CardPoster(video) }
                    Box(
                        modifier = Modifier.size(14.dp).clip(CircleShape)
                            .background(Color(0xFFF2EDE3))
                            .border(2.dp, Color(0xFF333338), CircleShape),
                    )
                }
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
        }
        CardTitleBelow(video, titleLines)
    }
}

/** 百叶光幕：海报上横向百叶条纹光影，标题压图。 */
@Composable
private fun BlindsLightCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    PressableCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = RoundedCornerShape(corner)) {
        Box(modifier = Modifier.aspectRatio(2f / 3f)) {
            CardPoster(video)
            Column(modifier = Modifier.fillMaxSize()) {
                repeat(9) { index ->
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .background(
                                if (index % 2 == 0) {
                                    Color.Black.copy(alpha = 0.28f)
                                } else {
                                    Color.White.copy(alpha = 0.10f)
                                }
                            ),
                    )
                }
            }
            BottomGradient()
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            CardTitleOverlay(video, titleLines, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** 漫画分镜：白底粗黑边框，海报上分格线，底部标题条。 */
@Composable
private fun ComicPanelsCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    PressableCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = RoundedCornerShape(corner.coerceAtMost(8.dp))) {
        Column(
            modifier = Modifier.background(Color.White)
                .border(3.dp, Color.Black, RoundedCornerShape(corner.coerceAtMost(8.dp)))
                .padding(5.dp),
        ) {
            Box(modifier = Modifier.aspectRatio(2f / 3f).border(2.dp, Color.Black)) {
                CardPoster(video)
                // 分格线：竖线 + 横线
                Box(
                    modifier = Modifier.align(Alignment.Center).width(3.dp).fillMaxHeight()
                        .background(Color.Black),
                )
                Box(
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth().height(3.dp)
                        .background(Color.Black),
                )
                if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            }
            Text(
                text = video.name ?: "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.Black,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            if (video.year > 0) {
                Text(
                    text = video.year.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF555555),
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                )
            }
        }
    }
}

/** 追光舞台：暗场海报，顶部聚光锥+地面光晕，标题居中压图。 */
@Composable
private fun SpotlightStageCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    val coneShape = GenericShape { size, _ ->
        moveTo(size.width * 0.42f, 0f)
        lineTo(size.width * 0.58f, 0f)
        lineTo(size.width * 0.95f, size.height)
        lineTo(size.width * 0.05f, size.height)
        close()
    }
    PressableCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = RoundedCornerShape(corner)) {
        Box(modifier = Modifier.aspectRatio(2f / 3f)) {
            CardPoster(video)
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
            Box(
                modifier = Modifier.fillMaxSize().clip(coneShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFFFFE9B0).copy(alpha = 0.5f), Color.Transparent)
                        )
                    ),
            )
            // 地面光晕
            Box(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.8f).height(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFE9B0).copy(alpha = 0.35f)),
            )
            BottomGradient()
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            CardTitleOverlay(video, titleLines, Modifier.align(Alignment.BottomCenter), center = true)
        }
    }
}

/** 精装影册：左侧书脊+烫金双线边框，图下标题年份。 */
@Composable
private fun HardcoverAlbumCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    Column(modifier = modifier) {
        PressableCard(onClick = onClick, onLongClick = onLongClick, shape = RoundedCornerShape(corner)) {
            Row(modifier = Modifier.aspectRatio(2f / 3f).background(Color(0xFF2E2118))) {
                // 书脊
                Column(
                    modifier = Modifier.width(14.dp).fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF1C130C), Color(0xFF5A4030), Color(0xFF1C130C))
                            )
                        )
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier.width(8.dp).height(2.dp)
                                .background(Color(0xFFD8B26A)),
                        )
                    }
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight().padding(5.dp)
                        .border(1.5.dp, Color(0xFFD8B26A))
                        .padding(3.dp)
                        .border(0.75.dp, Color(0xFFD8B26A).copy(alpha = 0.7f)),
                ) {
                    CardPoster(video)
                    if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                }
            }
        }
        CardTitleBelow(video, titleLines)
    }
}

/** 复古电视：电视机框+天线+扫描线+底部旋钮条，图下标题年份。 */
@Composable
private fun RetroTvCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    Column(modifier = modifier) {
        // 天线
        Box(modifier = Modifier.fillMaxWidth().height(18.dp)) {
            Box(
                modifier = Modifier.align(Alignment.BottomCenter).offset(x = (-16).dp)
                    .width(2.dp).height(22.dp).rotate(-28f)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant),
            )
            Box(
                modifier = Modifier.align(Alignment.BottomCenter).offset(x = 16.dp)
                    .width(2.dp).height(22.dp).rotate(28f)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
        PressableCard(onClick = onClick, onLongClick = onLongClick, shape = RoundedCornerShape(corner + 6.dp)) {
            Column(
                modifier = Modifier.background(Color(0xFF3A332C)).padding(10.dp),
            ) {
                Box(
                    modifier = Modifier.aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(corner))
                        .border(2.dp, Color(0xFF191512), RoundedCornerShape(corner)),
                ) {
                    CardPoster(video)
                    // 扫描线
                    Column(modifier = Modifier.fillMaxSize()) {
                        repeat(14) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.16f)),
                            )
                            Box(modifier = Modifier.height(1.dp).fillMaxWidth())
                        }
                    }
                    if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(3) {
                            Box(
                                modifier = Modifier.size(8.dp).clip(CircleShape)
                                    .background(Color(0xFFD8B26A).copy(alpha = 0.85f)),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier.width(44.dp).height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.45f)),
                    )
                }
            }
        }
        CardTitleBelow(video, titleLines)
    }
}

/** 星轨放映：海报暗角+星点轨迹点缀+金边，标题压图。 */
@Composable
private fun StarTrailCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    PressableCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = RoundedCornerShape(corner)) {
        Box(
            modifier = Modifier.aspectRatio(2f / 3f)
                .border(1.5.dp, Color(0xFFD8B26A).copy(alpha = 0.8f), RoundedCornerShape(corner)),
        ) {
            CardPoster(video)
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B1026).copy(alpha = 0.45f), Color.Transparent, Color.Black.copy(alpha = 0.82f))
                    )
                ),
            )
            // 星轨：沿弧线排布的星点
            val stars = listOf(
                0.12f to 0.10f, 0.28f to 0.07f, 0.45f to 0.09f, 0.62f to 0.14f,
                0.78f to 0.22f, 0.88f to 0.34f, 0.20f to 0.24f, 0.70f to 0.05f,
            )
            stars.forEachIndexed { index, (x, y) ->
                Box(
                    modifier = Modifier.align(Alignment.TopStart)
                        .offset(x = (x * 110).dp, y = (y * 165).dp)
                        .size(if (index % 3 == 0) 4.dp else 2.5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFE9B0)),
                )
            }
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            CardTitleOverlay(video, titleLines, Modifier.align(Alignment.BottomStart))
        }
    }
}

/** 特写：封面放大裁切成大特写，大标题压图。 */
@Composable
private fun CloseUpCard(
    video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit,
    modifier: Modifier, corner: androidx.compose.ui.unit.Dp, titleLines: Int, showBadge: Boolean,
) {
    PressableCard(onClick = onClick, onLongClick = onLongClick, modifier = modifier, shape = RoundedCornerShape(corner)) {
        Box(modifier = Modifier.aspectRatio(4f / 5f)) {
            Box(
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.45f; scaleY = 1.45f
                },
            ) { CardPoster(video) }
            BottomGradient()
            if (showBadge) RatingBadge(video, Modifier.align(Alignment.TopEnd))
            CardTitleOverlay(video, titleLines, Modifier.align(Alignment.BottomStart), titleSize = 22)
        }
    }
}


private val ratingBadgeSemaphore = Semaphore(3)

/** 源自带评分优先；没有就异步查 TMDB/豆瓣补（限并发、走缓存、不阻塞列表），查不到为 null。 */
@Composable
private fun rememberRatingBadgeText(video: Movie.Video): String? {
    var asyncBadge by remember(video.name, video.en, video.year) { mutableStateOf<String?>(null) }
    val noteBadge = ratingBadgeText(video.note)
    LaunchedEffect(video.name, video.en, video.year, noteBadge) {
        if (noteBadge != null || video.name.isNullOrBlank()) return@LaunchedEffect
        RatingLookup.cached(video.name, video.en, video.year)?.let { cached ->
            asyncBadge = cached.badges.firstOrNull { it.label == "TMDB" }?.valueText
                ?: cached.badges.firstOrNull { it.label.contains("豆") }?.valueText
                ?: cached.badges.firstOrNull()?.valueText
            if (asyncBadge != null) return@LaunchedEffect
        }
        val result = ratingBadgeSemaphore.withPermit {
            runCatching { RatingLookup.lookup(video.name, video.en, video.year) }.getOrNull()
        } ?: return@LaunchedEffect
        asyncBadge = result.badges.firstOrNull { it.label == "TMDB" }?.valueText
            ?: result.badges.firstOrNull { it.label.contains("豆") }?.valueText
            ?: result.badges.firstOrNull()?.valueText
    }
    return noteBadge ?: asyncBadge
}

@Composable
private fun RatingBadge(video: Movie.Video, modifier: Modifier = Modifier) {
    val badge = rememberRatingBadgeText(video) ?: return
    Text(
        text = badge,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = modifier
            .padding(8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

private val RATING_SCORE_REGEX = Regex("评分[:：]?\\s*(\\d+(?:\\.\\d+)?)") // i18n: keep(源备注评分提取)
private val RATING_SCORE_SUFFIX_REGEX = Regex("^(\\d+(?:\\.\\d+)?)\\s*分$") // i18n: keep(源备注评分提取)

internal fun ratingBadgeText(note: String?): String? {
    val scoreText = note?.trim().orEmpty()
    if (scoreText.isEmpty()) return null
    val scoreMatch = RATING_SCORE_REGEX.find(scoreText)
        ?: RATING_SCORE_SUFFIX_REGEX.find(scoreText)
    if (scoreMatch != null) {
        val num = scoreMatch.groupValues[1]
        return if (num.toFloatOrNull() == 0f) null else num
    }
    return scoreText.takeIf { it.toFloatOrNull() != 0f }
}

internal fun isRatingNote(note: String?): Boolean {
    val scoreText = note?.trim().orEmpty()
    if (scoreText.isEmpty()) return false
    if (scoreText.toFloatOrNull() != null) return true
    return ratingBadgeText(scoreText) != scoreText
}
