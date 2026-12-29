package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.util.HomeSettings

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Slider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val SourceCardShapeLeft = RoundedCornerShape(
    topStart = 28.dp,
    bottomStart = 28.dp,
    topEnd = 4.dp,
    bottomEnd = 4.dp,
)

private val SourceCardShapeRight = RoundedCornerShape(
    topStart = 4.dp,
    bottomStart = 4.dp,
    topEnd = 28.dp,
    bottomEnd = 28.dp,
)

private val ExactCardShape = RoundedCornerShape(28.dp)

@Composable
fun SearchSettingsSheet(
    sources: List<SourceBean>,
    selected: Set<String>,
    onApplySelection: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
    previewVideos: List<Movie.Video> = emptyList(),
    previewCategoryName: String = "电影",
) {
    val allKeys = remember(sources) { sources.map { it.key.orEmpty() }.toSet() }
    val homeLayout by HomeSettings.layoutFlow.collectAsStateWithLifecycle()
    val categoryStyle by HomeSettings.categoryStyleFlow.collectAsStateWithLifecycle()
    var exactMatch by remember { mutableStateOf(SearchSettingsState.exactMatch) }

    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp

    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.search_settings),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.heightIn(max = maxSheetHeight),
        headerContent = {
            Text(
                text = stringResource(R.string.search_home_poster),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
            CapsuleSegmentedButton(
                options = listOf(
                    SegmentOption(
                        label = stringResource(R.string.search_layout_horizontal),
                        value = HomeSettings.HomeLayout.Horizontal,
                        iconPainter = painterResource(R.drawable.ic_layout_horizontal),
                    ),
                    SegmentOption(
                        label = stringResource(R.string.search_layout_vertical),
                        value = HomeSettings.HomeLayout.Vertical,
                        iconPainter = painterResource(R.drawable.ic_layout_vertical),
                    ),
                ),
                selectedValue = homeLayout,
                onOptionSelected = { HomeSettings.layout = it },
                style = SegmentStyle.Separated,
                containerColor = MaterialTheme.colorScheme.surfaceBright,
                pressMorph = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            )
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            SettingsGroup(title = null) {
                SettingsCard(
                    position = SettingsCardPosition.SINGLE,
                    color = MaterialTheme.colorScheme.surfaceBright,
                    shape = ExactCardShape,
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.search_exact),
                        checked = exactMatch,
                        onCheckedChange = {
                            exactMatch = it
                            SearchSettingsState.exactMatch = it
                        },
                    )
                }
            }
            Text(
                text = "全部分类样式",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                text = "点选样式即可应用到所有接口；自动为现在的文字胶囊按钮。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CategoryStyleOptions.forEach { option ->
                    CategoryStyleOptionRow(
                        option = option,
                        selected = categoryStyle == option.style,
                        previewVideos = previewVideos,
                        previewCategoryName = previewCategoryName,
                        onClick = { HomeSettings.categoryStyle = option.style },
                    )
                }
            }
            RatingIconsSection()
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.search_sites),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (selected.isEmpty()) {
                            stringResource(R.string.search_sites_none_hint)
                        } else {
                            stringResource(R.string.search_sites_selected_hint, selected.size, allKeys.size)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { onApplySelection(allKeys) }) { Text(stringResource(R.string.common_select_all)) }
                TextButton(onClick = { onApplySelection(allKeys - selected) }) { Text(stringResource(R.string.common_invert_selection)) }
            }
            if (sources.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_sites_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    sources.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val left = pair[0]
                            val leftKey = left.key.orEmpty()
                            SourceCard(
                                name = left.name?.takeIf { it.isNotEmpty() } ?: leftKey,
                                selected = leftKey in selected,
                                dotOnLeft = true,
                                shape = SourceCardShapeLeft,
                                onClick = {
                                    onApplySelection(
                                        if (leftKey in selected) selected - leftKey else selected + leftKey,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                            val right = pair.getOrNull(1)
                            if (right != null) {
                                val rightKey = right.key.orEmpty()
                                SourceCard(
                                    name = right.name?.takeIf { it.isNotEmpty() } ?: rightKey,
                                    selected = rightKey in selected,
                                    dotOnLeft = false,
                                    shape = SourceCardShapeRight,
                                    onClick = {
                                        onApplySelection(
                                            if (rightKey in selected) selected - rightKey else selected + rightKey,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceCard(
    name: String,
    selected: Boolean,
    dotOnLeft: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(if (dotOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 12.dp)
                        .size(14.dp)
                        .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        }
    }
}

/** 全部分类样式选项行：左侧真实海报预览，中间名称说明，右侧单选圈，点选即保存应用。 */
@Composable
private fun CategoryStyleOptionRow(
    option: CategoryStyleOption,
    selected: Boolean,
    previewVideos: List<Movie.Video>,
    previewCategoryName: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) {
                    Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Box(modifier = Modifier.padding(end = 12.dp).widthIn(max = 180.dp)) {
                when (option.style) {
                    HomeSettings.CategoryStyle.Auto -> Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(vertical = 18.dp),
                    ) {
                        listOf(previewCategoryName, "剧集").forEach { label ->
                            Box(
                                modifier = Modifier
                                    .background(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                        RoundedCornerShape(18.dp),
                                    )
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    HomeSettings.CategoryStyle.GlassCapsule -> Box(
                        modifier = Modifier.padding(vertical = 12.dp),
                    ) {
                        HomeCategoryGlassCapsule(
                            name = previewCategoryName,
                            videos = previewVideos,
                            onClick = onClick,
                        )
                    }
                    else -> HomeCategoryCard(
                        style = option.style,
                        name = previewCategoryName,
                        videos = previewVideos,
                        onClick = onClick,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = option.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .border(
                        2.dp,
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        },
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        }
    }
}

/**
 * 「评分图标」一节（仿参考图）：图标大小滑杆（60%–160%，右侧百分比），
 * 下面四列图标格子，点按显示/隐藏（隐藏变灰），长按拖动排序。
 * 大小、隐藏、顺序都即时保存，首页海报与详情页评分标同步生效。
 */
@Composable
private fun RatingIconsSection() {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val order by HomeSettings.ratingBadgeOrderFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()

    Text(
        text = "评分图标",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 20.dp),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceBright)
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "图标大小",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$scalePercent%",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = scalePercent.toFloat(),
            onValueChange = { HomeSettings.ratingBadgeScalePercent = it.roundToInt() },
            valueRange = 60f..160f,
            steps = 9,
            modifier = Modifier.fillMaxWidth(),
        )
        RatingIconGrid(order = order, hidden = hidden)
        Text(
            text = "点按显示或隐藏，长按拖动排序",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
private fun RatingIconGrid(
    order: List<HomeSettings.RatingBadgeKind>,
    hidden: Set<HomeSettings.RatingBadgeKind>,
) {
    val columns = 4
    val cellHeight = 64.dp
    val spacing = 8.dp
    var draggingKind by remember { mutableStateOf<HomeSettings.RatingBadgeKind?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val currentOrder by rememberUpdatedState(order)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cellWidth = (maxWidth - spacing * (columns - 1)) / columns
        val density = LocalDensity.current
        val cellWidthPx = with(density) { (cellWidth + spacing).toPx() }
        val cellHeightPx = with(density) { (cellHeight + spacing).toPx() }
        val currentCellWidthPx by rememberUpdatedState(cellWidthPx)
        val currentCellHeightPx by rememberUpdatedState(cellHeightPx)

        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            order.chunked(columns).forEach { rowKinds ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    rowKinds.forEach { kind ->
                        val isDragging = draggingKind == kind
                        Box(
                            modifier = Modifier
                                .width(cellWidth)
                                .height(cellHeight)
                                .zIndex(if (isDragging) 1f else 0f)
                                .offset {
                                    if (isDragging) {
                                        IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt())
                                    } else {
                                        IntOffset.Zero
                                    }
                                }
                                .graphicsLayer {
                                    if (isDragging) {
                                        scaleX = 1.06f
                                        scaleY = 1.06f
                                        shadowElevation = 12f
                                    }
                                }
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .pointerInput(kind) {
                                    // 点按切换显示/隐藏与长按拖动排序并行监听
                                    kotlinx.coroutines.coroutineScope {
                                        launch {
                                            detectTapGestures(
                                                onTap = { HomeSettings.toggleRatingBadge(kind) },
                                            )
                                        }
                                        launch {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    draggingKind = kind
                                                    dragOffset = Offset.Zero
                                                },
                                                onDragEnd = {
                                                    draggingKind = null
                                                    dragOffset = Offset.Zero
                                                },
                                                onDragCancel = {
                                                    draggingKind = null
                                                    dragOffset = Offset.Zero
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffset += dragAmount
                                                    val currentIndex =
                                                        currentOrder.indexOf(kind)
                                                    if (currentIndex >= 0) {
                                                        val colDelta = (dragOffset.x /
                                                            currentCellWidthPx).roundToInt()
                                                        val rowDelta = (dragOffset.y /
                                                            currentCellHeightPx).roundToInt()
                                                        val target = (currentIndex +
                                                            colDelta + rowDelta * columns)
                                                            .coerceIn(0, currentOrder.lastIndex)
                                                        if (target != currentIndex) {
                                                            HomeSettings.moveRatingBadge(
                                                                kind,
                                                                target,
                                                            )
                                                            // 布局已移动，扣掉格距保持手指下位置连续
                                                            dragOffset -= Offset(
                                                                (target % columns -
                                                                    currentIndex % columns) *
                                                                    currentCellWidthPx,
                                                                (target / columns -
                                                                    currentIndex / columns) *
                                                                    currentCellHeightPx,
                                                            )
                                                        }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier.alpha(
                                    if (kind in hidden) 0.3f else 1f,
                                ),
                            ) {
                                RatingBadgeIcon(kind = kind)
                            }
                        }
                    }
                    // 最后一行不满时补空位，保持格子等宽
                    repeat(columns - rowKinds.size) {
                        Spacer(Modifier.width(cellWidth))
                    }
                }
            }
        }
    }
}
