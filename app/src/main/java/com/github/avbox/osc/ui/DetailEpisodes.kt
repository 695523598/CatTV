package com.github.avbox.osc.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.TmdbEpisode
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.EpisodeMatcher
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.theme.filterChipColors
import com.github.avbox.osc.util.TmdbImages
import kotlinx.coroutines.launch

private val EpisodeThumbWidth = 204.dp

private const val EpisodeSheetHeightFraction = 0.6f

@Composable
internal fun EpisodeRow(
    vm: DetailViewModel,
    info: VodInfo,
    episodes: List<VodInfo.VodSeries>,
    playIndex: Int,
    currentFlag: String?,
    fallbackPic: String? = null,
) {
    // 选集布局：横滑大卡（默认）/ 三列网格，标题行右侧图标切换
    var gridLayout by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitleIcon(painterResource(R.drawable.ic_detail_episodes))
            Text(
                text = stringResource(R.string.detail_episodes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            // 右侧纯图标（仿参考图）：排序⇅（正序/倒序）+ 网格⊞（横滑/网格切换）+ 全部
            EpisodeHeaderIcon(
                iconRes = if (info.reverseSort) {
                    R.drawable.ic_episode_order_asc
                } else {
                    R.drawable.ic_episode_reverse
                },
                contentDescription = stringResource(
                    if (info.reverseSort) R.string.detail_order_asc else R.string.detail_order_desc,
                ),
                onClick = { vm.toggleReverse() },
            )
            EpisodeHeaderIcon(
                iconRes = R.drawable.ic_episode_grid_all,
                contentDescription = stringResource(R.string.common_all),
                selected = gridLayout,
                onClick = { gridLayout = !gridLayout },
            )
            PillAction(
                iconRes = R.drawable.ic_episode_grid_all,
                text = stringResource(R.string.common_all),
                onClick = { vm.showEpisodeSheet() },
            )
        }
        val listState = rememberLazyListState()
        var prevReverseSort by remember { mutableStateOf(info.reverseSort) }
        val seasonHint = remember(info.name, currentFlag) {
            vm.seasonHintFor(info.name, currentFlag)
        }
        val episodeNumbers = remember(episodes, info.reverseSort) {
            episodes.map { EpisodeMatcher.extractEpisodeNumber(it.name) }
        }
        val episodeMeta = rememberEpisodeMeta(
            vm,
            info.name,
            info.en,
            info.year,
            episodes.size,
            seasonHint,
            episodeNumbers,
            info.reverseSort,
        )
        LaunchedEffect(playIndex, currentFlag, episodes.size, info.reverseSort) {
            if (episodes.isEmpty()) return@LaunchedEffect
            val reverseChanged = info.reverseSort != prevReverseSort
            prevReverseSort = info.reverseSort
            if (reverseChanged) {
                listState.scrollToItem(0)
            } else if (playIndex >= 0) {
                listState.scrollToItem(minOf(playIndex, episodes.size - 1))
            }
        }
        if (gridLayout) {
            // 三列网格：卡片等宽带图，点按播放逻辑不变
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                episodes.chunked(3).forEachIndexed { rowIndex, rowEpisodes ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowEpisodes.forEachIndexed { colIndex, ep ->
                            val index = rowIndex * 3 + colIndex
                            Box(modifier = Modifier.weight(1f)) {
                                EpisodeCard(
                                    name = ep.name ?: (index + 1).toString(),
                                    episodeNumber = episodeNumbers.getOrNull(index)?.takeIf { it > 0 } ?: (index + 1),
                                    seasonNumber = seasonHint,
                                    episode = episodeMeta?.getOrNull(index),
                                    fallbackPic = fallbackPic,
                                    selected = index == playIndex,
                                    onClick = { vm.onEpisodeClick(index) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        repeat(3 - rowEpisodes.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(episodes) { index, ep ->
                    // 选集一律大卡带图：有 TMDB 集图用集图，没有用海报兜底
                    EpisodeCard(
                        name = ep.name ?: (index + 1).toString(),
                        episodeNumber = episodeNumbers.getOrNull(index)?.takeIf { it > 0 } ?: (index + 1),
                        seasonNumber = seasonHint,
                        episode = episodeMeta?.getOrNull(index),
                        fallbackPic = fallbackPic,
                        selected = index == playIndex,
                        onClick = { vm.onEpisodeClick(index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberEpisodeMeta(
    vm: DetailViewModel,
    name: String?,
    altName: String?,
    year: Int,
    episodeCount: Int,
    seasonHint: Int?,
    episodeNumbers: List<Int>,
    reversed: Boolean,
): List<TmdbEpisode>? {
    val enabled = !name.isNullOrBlank() && episodeCount > 0
    val sourceOrder = remember(episodeNumbers, reversed) {
        if (reversed) episodeNumbers.reversed() else episodeNumbers
    }
    val epoch by TmdbImages.configEpoch.collectAsState()
    LaunchedEffect(vm, name, altName, year, episodeCount, seasonHint, sourceOrder, epoch) {
        vm.ensureTmdbEpisodeMeta(name, altName, year, episodeCount, seasonHint, sourceOrder)
    }
    val meta by vm.tmdbEpisodeMeta.collectAsState()
    if (!enabled) return null
    return if (reversed) meta?.asReversed() else meta
}

@Composable
private fun EpisodeCard(
    name: String,
    episodeNumber: Int,
    seasonNumber: Int?,
    episode: TmdbEpisode?,
    fallbackPic: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stillPath = episode?.stillPath.orEmpty()
    // 缩略图来源：TMDB 集图优先，没有集图用详情海报兜底，再没有留深色底
    val thumbModel: Any? = when {
        stillPath.isNotEmpty() -> TmdbImages.stillUrl(stillPath)
        !fallbackPic.isNullOrEmpty() -> fallbackPic
        else -> null
    }
    val epLabel = "第${episodeNumber}集"
    val title = episode?.name?.takeIf { it.isNotBlank() }?.let { "$epLabel · $it" } ?: name
    val subLine = if (seasonNumber != null && seasonNumber > 0) {
        "第${seasonNumber}季 · $epLabel"
    } else {
        null
    }
    Column(
        modifier = modifier
            .width(EpisodeThumbWidth)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1C1C20))
                .then(
                    if (selected) {
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (thumbModel != null) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // 卡上左下集名（仿参考图）
            Text(
                text = epLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 8.dp),
            )
            // 选中卡右上白色圆形播放钮
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(34.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.player_ic_play),
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        // 卡下集名 + 季集信息，左对齐
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 7.dp),
        )
        if (subLine != null) {
            Text(
                text = subLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun EpisodeHeaderIcon(
    iconRes: Int,
    contentDescription: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun PillAction(iconRes: Int, text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeSheet(vm: DetailViewModel, slideFromEnd: Boolean, showQuality: Boolean) {
    val vodUi by vm.vodUi.collectAsState()
    val show by vm.episodeSheet.collectAsState()
    if (!show) return
    val info = vodUi?.info ?: return
    val currentFlag = info.playFlag
    val episodes = info.seriesMap?.get(currentFlag).orEmpty()
    val playIndex = info.playIndex
    val qualityOptions by vm.qualityOptions.collectAsState()
    val qualitySelected by vm.qualitySelected.collectAsState()

    // 线路 tabs：优先 seriesFlags 顺序，没有就用 seriesMap 的 key
    val flags = remember(info.seriesFlags, info.seriesMap) {
        info.seriesFlags?.mapNotNull { it.name }?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() }
            ?: info.seriesMap?.keys?.filterNotNull()?.filter { it.isNotBlank() }.orEmpty()
    }
    val seasonHint = remember(info.name, currentFlag) {
        vm.seasonHintFor(info.name, currentFlag)
    }
    val episodeNumbers = remember(episodes, info.reverseSort) {
        episodes.map { EpisodeMatcher.extractEpisodeNumber(it.name) }
    }
    // TMDB 集名/集图/集简介，异步加载不阻塞播放；没有就不显示简介、不造假
    val episodeMeta = rememberEpisodeMeta(
        vm,
        info.name,
        info.en,
        info.year,
        episodes.size,
        seasonHint,
        episodeNumbers,
        info.reverseSort,
    )

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var expandOverview by rememberSaveable { mutableStateOf(true) }
    var jumpText by rememberSaveable { mutableStateOf("") }
    var flashIndex by remember { mutableStateOf(-1) }

    LaunchedEffect(show, currentFlag) {
        if (show && playIndex in episodes.indices) {
            listState.scrollToItem(playIndex)
        }
    }

    fun jumpToEpisode() {
        val target = jumpText.trim().toIntOrNull() ?: return
        if (episodes.isEmpty()) return
        val byNumber = episodeNumbers.indexOfFirst { it == target }
        val index = if (byNumber >= 0) byNumber else (target - 1).coerceIn(episodes.indices)
        flashIndex = index
        scope.launch { listState.animateScrollToItem(index) }
    }

    AVBoxBottomSheet(
        onDismissRequest = { vm.dismissEpisodeSheet() },
        title = null,
        isScrollable = false,
        slideFromEnd = slideFromEnd,
        modifier = if (slideFromEnd) {
            Modifier
        } else {
            Modifier.fillMaxHeight(EpisodeSheetHeightFraction)
        },
    ) {
        val dismissAnimated = LocalSheetDismiss.current
        Column(modifier = Modifier.fillMaxWidth()) {
            // 标题行：全部选集 · 总数 | 展开/收起简介 | 完成
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.detail_episodes_all_count, episodes.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        if (expandOverview) {
                            R.string.detail_episodes_collapse_overview
                        } else {
                            R.string.detail_episodes_expand_overview
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expandOverview = !expandOverview }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
                Text(
                    text = stringResource(R.string.detail_episodes_done),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { dismissAnimated() }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            if (showQuality && qualityOptions.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(qualityOptions) { index, option ->
                        FilterChip(
                            selected = index == qualitySelected,
                            onClick = { vm.switchQuality(index) },
                            label = { Text(option) },
                            shape = RoundedCornerShape(20.dp),
                            colors = MaterialTheme.colorScheme.filterChipColors(),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            // 线路 tabs 横滑，选中下划线
            if (flags.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    itemsIndexed(flags) { _, flag ->
                        val selected = flag == currentFlag
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { vm.onFlagClick(flag) }
                                .padding(vertical = 4.dp),
                        ) {
                            Text(
                                text = flag,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(22.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                    ),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            // 跳转到集数 + 定位当前集 / 排序 / 简介展开
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (jumpText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.detail_episodes_jump_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = jumpText,
                        onValueChange = { value ->
                            jumpText = value.filter { it.isDigit() }.take(6)
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(onGo = { jumpToEpisode() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                EpisodeSheetIconButton(
                    contentDescription = stringResource(R.string.detail_episodes_locate_current),
                    onClick = {
                        if (playIndex in episodes.indices) {
                            flashIndex = playIndex
                            scope.launch { listState.animateScrollToItem(playIndex) }
                        }
                    },
                ) {
                    LocateCurrentIcon(color = MaterialTheme.colorScheme.onSurface)
                }
                EpisodeSheetIconButton(
                    contentDescription = stringResource(
                        if (info.reverseSort) R.string.detail_order_asc else R.string.detail_order_desc,
                    ),
                    onClick = { vm.toggleReverse() },
                ) {
                    Icon(
                        painter = painterResource(
                            if (info.reverseSort) {
                                R.drawable.ic_episode_order_asc
                            } else {
                                R.drawable.ic_episode_reverse
                            },
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
                EpisodeSheetIconButton(
                    contentDescription = stringResource(
                        if (expandOverview) {
                            R.string.detail_episodes_collapse_overview
                        } else {
                            R.string.detail_episodes_expand_overview
                        },
                    ),
                    selected = expandOverview,
                    onClick = { expandOverview = !expandOverview },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_filter_alt),
                        contentDescription = null,
                        tint = if (expandOverview) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues()
                        .calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(episodes) { index, ep ->
                    EpisodeSheetRow(
                        number = episodeNumbers.getOrNull(index)?.takeIf { it > 0 } ?: (index + 1),
                        sourceName = ep.name,
                        episode = episodeMeta?.getOrNull(index),
                        fallbackPic = info.pic,
                        expandOverview = expandOverview,
                        selected = index == playIndex,
                        highlighted = index == flashIndex && index != playIndex,
                        onClick = {
                            vm.onEpisodeClick(index)
                            dismissAnimated()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeSheetRow(
    number: Int,
    sourceName: String?,
    episode: TmdbEpisode?,
    fallbackPic: String?,
    expandOverview: Boolean,
    selected: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
) {
    val stillPath = episode?.stillPath.orEmpty()
    val thumbModel: Any? = when {
        stillPath.isNotEmpty() -> TmdbImages.stillUrl(stillPath)
        !fallbackPic.isNullOrEmpty() -> fallbackPic
        else -> null
    }
    // 集名优先 TMDB 集名，没有用源集名，再没有用集号
    val title = episode?.name?.takeIf { it.isNotBlank() }
        ?: sourceName?.takeIf { it.isNotBlank() }
        ?: number.toString()
    val overview = episode?.overview?.takeIf { it.isNotBlank() }
    val containerColor = when {
        selected -> Color(0xFF9E1B1B)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val titleColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (selected) {
        Color.White.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .then(
                when {
                    selected -> Modifier.border(1.5.dp, Color(0xFFFF8A80), RoundedCornerShape(14.dp))
                    highlighted -> Modifier.border(
                        1.5.dp,
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(14.dp),
                    )
                    else -> Modifier
                },
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(
                    if (selected) {
                        Color.White.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (expandOverview && overview != null) {
                Text(
                    text = overview,
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
        }
        // 右侧小海报：TMDB 集图优先，海报兜底
        Box(
            modifier = Modifier
                .width(96.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1C1C20)),
        ) {
            if (thumbModel != null) {
                AsyncImage(
                    model = thumbModel,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun EpisodeSheetIconButton(
    contentDescription: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 定位当前集图标：圆圈+中心点+四向短线（无现成 drawable，手绘） */
@Composable
private fun LocateCurrentIcon(color: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        drawCircle(color = color, radius = size.minDimension * 0.30f, style = Stroke(width = stroke))
        drawCircle(color = color, radius = size.minDimension * 0.07f)
        val c = center
        val inner = size.minDimension * 0.36f
        val outer = size.minDimension * 0.5f
        drawLine(color, Offset(c.x, c.y - outer), Offset(c.x, c.y - inner), stroke)
        drawLine(color, Offset(c.x, c.y + inner), Offset(c.x, c.y + outer), stroke)
        drawLine(color, Offset(c.x - outer, c.y), Offset(c.x - inner, c.y), stroke)
        drawLine(color, Offset(c.x + inner, c.y), Offset(c.x + outer, c.y), stroke)
    }
}
