package com.github.avbox.osc.ui.player

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.R
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.ui.components.MediaBadgeRow
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.util.MediaBadges
import com.github.avbox.osc.util.PlaybackPrefs
import com.github.avbox.osc.util.PlayerButton

private val TopBarLineHeight = 36.dp

private val PreviewTopPadding = 4.dp

private val FullscreenTopPadding = 12.dp

private val TopBarSysInfoMinHeight = 16.dp

private val TopBarBatteryIconSize = 16.dp

internal val TopBarActionSize = 42.dp

internal val TopBarActionIconSize = 28.dp

@Composable
internal fun PlayerActionIcons(
    actions: PlayerActions,
    danmuOpen: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = playerDim(R.dimen.vs_60),
    iconSize: Dp = playerDim(R.dimen.vs_40),
    spread: Boolean = false,
    buttons: List<PlayerButton>? = null,
    speed: Float = 1.0f,
) {
    // 按钮布局（播放偏好里可排上排/下排顺序）；不传 buttons 时渲染上排
    val layout = PlaybackPrefs.buttonLayout
    val rowButtons = buttons ?: layout.top
    Row(
        modifier,
        horizontalArrangement = if (spread) Arrangement.Start else Arrangement.spacedBy(playerDim(R.dimen.vs_8)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        rowButtons.forEach { button ->
            when (button) {
                PlayerButton.CAST -> PlayerActionIconButton(
                    iconRes = R.drawable.ic_detail_cast,
                    contentDescription = stringResource(R.string.common_cast),
                    box = size, iconSize = iconSize, expand = spread,
                    onClick = actions::onCastClicked,
                )
                PlayerButton.DANMU -> DanmuCircleButton(
                    open = danmuOpen,
                    contentDescription = stringResource(R.string.player_menu_danmu),
                    box = size, iconSize = iconSize, expand = spread,
                    onClick = actions::onDanmuSettingClicked,
                    onLongClick = actions::onDanmuSettingLongClicked,
                )
                PlayerButton.SUBTITLE -> PlayerActionIconButton(
                    iconRes = R.drawable.player_ic_menu_subtitle,
                    contentDescription = stringResource(R.string.player_menu_subtitle),
                    box = size, iconSize = iconSize, expand = spread,
                    onClick = actions::onSubtitleClicked,
                    onLongClick = actions::onSubtitleLongClicked,
                )
                PlayerButton.AUDIO -> PlayerActionIconButton(
                    iconRes = R.drawable.player_ic_menu_audio,
                    contentDescription = stringResource(R.string.player_menu_audio_track),
                    box = size, iconSize = iconSize, expand = spread,
                    onClick = actions::onAudioTrackClicked,
                )
                PlayerButton.VIDEO -> PlayerActionIconButton(
                    iconRes = R.drawable.player_ic_menu_video,
                    contentDescription = stringResource(R.string.player_menu_video_track),
                    box = size, iconSize = iconSize, expand = spread,
                    onClick = actions::onVideoTrackClicked,
                )
                PlayerButton.EPISODES -> PlayerActionIconButton(
                    iconRes = R.drawable.player_ic_menu_episodes,
                    contentDescription = stringResource(R.string.detail_episodes),
                    box = size, iconSize = iconSize, expand = spread,
                    onClick = actions::onEpisodeClicked,
                )
                PlayerButton.SPEED -> SpeedTextButton(
                    speed = speed, box = size, expand = spread,
                    onClick = actions::onSpeedClicked,
                    onLongClick = actions::onSpeedLongClicked,
                )
                PlayerButton.PARAMS -> PlayerActionIconButton(
                    iconRes = R.drawable.player_ic_params,
                    contentDescription = stringResource(R.string.player_menu_more),
                    box = size, iconSize = iconSize, expand = spread,
                    onClick = actions::onParamsClicked,
                )
            }
        }
    }
}

/** 倍速文案按钮：点按选倍速，长按回 1.0x。 */
@Composable
private fun RowScope.SpeedTextButton(
    speed: Float,
    box: Dp,
    expand: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        if (expand) Modifier.weight(1f).height(box) else Modifier.height(box),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = formatPlayerSpeed(speed),
            color = Color.White,
            fontSize = playerTextSize(R.dimen.ts_20),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.playerPressEffect(onTap = onClick, onLongClick = onLongClick),
        )
    }
}

/** 倍速文案：1.0x / 1.25x / 2.0x，去掉多余的 0。 */
internal fun formatPlayerSpeed(speed: Float): String {
    val value = if (speed > 0f) speed else 1.0f
    var text = "%.2f".format(value).trimEnd('0').trimEnd('.')
    if (!text.contains('.')) text += ".0"
    return text + "x"
}

/** 弹幕按钮：圆圈里一个「弹」字，开=白圈白字带底，关=灰圈灰字。 */
@Composable
private fun RowScope.DanmuCircleButton(
    open: Boolean,
    contentDescription: String,
    box: Dp,
    iconSize: Dp,
    expand: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val tint = if (open) Color.White else Color.White.copy(alpha = 0.45f)
    Box(
        if (expand) Modifier.weight(1f).height(box) else Modifier.size(box),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(iconSize)
                .background(
                    if (open) Color.White.copy(alpha = 0.18f) else Color.Transparent,
                    CircleShape,
                )
                .border(1.5.dp, tint, CircleShape)
                .playerPressEffect(onTap = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "弹",
                color = tint,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RowScope.PlayerActionIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    box: Dp,
    iconSize: Dp,
    expand: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        if (expand) Modifier.weight(1f).height(box) else Modifier.size(box),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier
                .size(iconSize)
                .playerPressEffect(onTap = onClick, onLongClick = onLongClick),
        )
    }
}

internal const val TOP_BAR_ROOT_TAG = "playerTopBarRoot"

internal const val TOP_BAR_BACK_TAG = "playerTopBarBack"

@Composable
fun PlayerTopBar(state: PlayerUiState, actions: PlayerActions) {
    val configuration = LocalConfiguration.current
    val showActionsInTopBar = configuration.orientation != Configuration.ORIENTATION_PORTRAIT
    val rightVisible = state.topRightVisible && !state.previewMode
    val edge = playerEdgePadding()
    val topPad = if (state.previewMode) PreviewTopPadding else FullscreenTopPadding
    val batteryIconSize = if (configuration.smallestScreenWidthDp >= 600) {
        playerDim(R.dimen.vs_24)
    } else {
        TopBarBatteryIconSize
    }
    val density = LocalDensity.current
    val topInset = if (LocalConfiguration.current.screenWidthDp >= 600) {
        WindowInsets.displayCutout
    } else {
        WindowInsets.safeDrawing
    }
    val topInsetPx = topInset.getTop(density)
    var barTopPx by remember { mutableStateOf(Float.NaN) }
    val extraTop = if (barTopPx.isNaN()) {
        0.dp
    } else {
        with(density) { (topInsetPx - barTopPx).coerceIn(0f, topInsetPx.toFloat()).toDp() }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .testTag(TOP_BAR_ROOT_TAG)
            .onGloballyPositioned {
                barTopPx = it.positionInWindow().y
            }
    ) {
        Box {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(playerDim(R.dimen.vs_140) + 56.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.65f),
                                0.45f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Transparent,
                            )
                        )
                )
                Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = edge,
                            end = edge,
                            top = topPad + extraTop,
                            bottom = playerDim(R.dimen.vs_5),
                        ),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (state.topLeftVisible) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier
                                .size(TopBarLineHeight)
                                .playerPressEffect(onTap = { actions.onBackClicked() }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.player_ic_close),
                                contentDescription = stringResource(R.string.common_back),
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag(TOP_BAR_BACK_TAG),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = playerDim(R.dimen.vs_10)),
                        ) {
                            val sizeLine = if (state.videoQuality.isBlank()) {
                                state.videoSize
                            } else {
                                state.videoSize + " · " + state.videoQuality
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = state.title,
                                    color = Color.White,
                                    fontSize = playerTextSize(R.dimen.ts_26),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (sizeLine.isNotBlank()) {
                                    Text(
                                        text = sizeLine,
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = playerTextSize(R.dimen.ts_18),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 10.dp),
                                    )
                                }
                            }
                            // 媒体徽章排：紧贴影片标题正下方再上移，
                            // 使右边设置图标排（不动）正好落在徽章两行中间
                            // （用户 2026-12-31 纠正：改徽章位置、不改图标）。
                            // 跟随播放控件开时与控制栏
                            // 同显同隐；关时改走 PlayerOverlay 独立层常驻（本处
                            // 不渲染，避免两份）。预览模式不显示；无匹配不占位。
                            if (state.controlsVisible && !state.previewMode) {
                                PlayerTopMediaBadges(
                                    state = state,
                                    modifier = Modifier
                                        .offset(y = (-14).dp)
                                        .padding(end = edge),
                                )
                            }
                            if (!state.previewMode) {
                                PlayerTopGenres(state)
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (rightVisible) {
                    Column(horizontalAlignment = Alignment.End) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.heightIn(min = TopBarSysInfoMinHeight),
                        ) {
                            if (state.batteryPercent in 0..100) {
                                Text(
                                    text = "${state.batteryPercent}%",
                                    color = Color.White,
                                    fontSize = playerTextSize(R.dimen.ts_18),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                                Image(
                                    painter = painterResource(batteryIcon(state)),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(start = 4.dp, end = playerDim(R.dimen.vs_10))
                                        .size(batteryIconSize),
                                )
                            }
                            Text(
                                text = state.sysTime,
                                color = Color.White,
                                fontSize = playerTextSize(R.dimen.ts_18),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                        if (showActionsInTopBar) {
                            PlayerActionIcons(actions = actions, danmuOpen = state.danmuOpen, speed = state.speedOld)
                        }
                    }
                }
                }
                }
            }
        }
}

private fun batteryIcon(state: PlayerUiState): Int = when {
    state.batteryCharging -> R.drawable.ic_battery_charging
    state.batteryPercent <= 16 -> R.drawable.ic_battery_1
    state.batteryPercent <= 33 -> R.drawable.ic_battery_2
    state.batteryPercent <= 50 -> R.drawable.ic_battery_3
    state.batteryPercent <= 66 -> R.drawable.ic_battery_4
    state.batteryPercent <= 83 -> R.drawable.ic_battery_5
    else -> R.drawable.ic_battery_6
}

/**
 * 媒体徽章排（播放页左上角）：复用影视徽章包匹配。匹配文本以真实流规格词
 * 打头（编码/帧率/HDR/音频/声道，控制器从当前音视频轨组装），再拼实际
 * 分辨率派生词、播放地址容器扩展名、片名/集名/线路/备注/类型/语言/地区/
 * 年份/状态等 VodInfo 真实字段，各种类型尽量都出（目标七八枚），
 * 拿不到的规格不编造。规格词放最前，防匹配文本截断把规格挤掉。
 * 展示全按影视徽章设置：播放器展示开关、大小、双排/每排最多/每页最多、
 * 自动轮播分页、电影公司图标百分比。
 * [standalone]=true 是 PlayerOverlay 的独立层（跟随播放控件关时常驻，
 * 控制栏隐藏徽章仍在）；false 是顶栏内渲染（跟随开时与控制栏同显同隐）。
 */
@Composable
internal fun PlayerTopMediaBadges(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
    standalone: Boolean = false,
) {
    val badgeSettings by MediaBadges.settingsFlow.collectAsState()
    if (!badgeSettings.enabled || !badgeSettings.playerShow) return
    if (standalone == badgeSettings.followControls) return
    val vod = state.sessionVod
    val episode = vod?.let {
        it.seriesMap?.get(it.playFlag)?.getOrNull(it.playIndex)
    }
    val episodeName = episode?.name.orEmpty()
    // 容器只取播放地址扩展名（m3u8=WEB 流、mkv/mp4/ts 等），不拿整条地址匹配防误伤
    val containerWord = remember(episode?.url) {
        val ext = episode?.url.orEmpty()
            .substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "")
            .lowercase()
        when (ext) {
            "m3u8" -> "WEB"
            "mkv", "mp4", "m4v", "m2ts", "ts", "mov", "webm", "avi", "flv", "iso", "strm" -> ext
            else -> ""
        }
    }
    val packs by MediaBadges.packsFlow.collectAsState()
    val toggles by MediaBadges.togglesFlow.collectAsState()
    val pageSize = if (badgeSettings.doubleRow) {
        minOf(badgeSettings.perPageMax, badgeSettings.perRowMax * 2)
    } else {
        minOf(badgeSettings.perPageMax, badgeSettings.perRowMax)
    }.coerceAtLeast(1)
    // 轮播时多取几页的量（最多 4 页），不轮播只取一页
    val matchLimit = if (badgeSettings.autoCarousel) {
        (pageSize * 4).coerceAtMost(48)
    } else {
        pageSize
    }
    val badgeRules = remember(
        state.streamInfoText, containerWord, state.title, episodeName,
        vod?.playFlag, vod?.note, vod?.type, vod?.lang, vod?.area, vod?.year,
        vod?.state, vod?.en, vod?.playNote, vod?.sourceName,
        state.videoSize, state.videoQuality, state.infoOsdLeft,
        packs, toggles, badgeSettings,
    ) {
        val text = listOf(
            // 真实流规格词打头：分辨率/编码/帧率/HDR/音频/声道各种类型都靠它
            state.streamInfoText,
            resolutionBadgeWords(state.videoSize, state.videoQuality),
            containerWord,
            state.title, episodeName, vod?.playFlag.orEmpty(), vod?.note.orEmpty(),
            vod?.type.orEmpty(), vod?.lang.orEmpty(), vod?.area.orEmpty(),
            if ((vod?.year ?: 0) > 0) vod?.year.toString() else "",
            vod?.state.orEmpty(), vod?.en.orEmpty(), vod?.playNote.orEmpty(),
            vod?.sourceName.orEmpty(), state.videoSize, state.videoQuality,
            // 信息面板的视频/音频两行作补充（面板开过才有，重复词无害）
            state.infoOsdLeft.take(3).joinToString(" ") { it.second },
            // TMDB 缓存里的类型+出品公司（详情页查过才有，只读缓存不发请求）：
            // 出阿里影业/中影集团这类公司徽章和动作/剧情类型徽章
            TmdbPoster.cachedDetail(state.title, vod?.year ?: 0, vod?.en)
                ?.let { detail ->
                    (detail.genres + detail.companies.orEmpty()).joinToString(" ")
                }.orEmpty(),
        ).filter { it.isNotBlank() }.joinToString(" ")
        MediaBadges.match(text, limit = matchLimit)
    }
    if (badgeRules.isNotEmpty()) {
        MediaBadgeRow(
            rules = badgeRules,
            badgeHeight = badgeSettings.badgeSizeDp.dp,
            doubleRow = badgeSettings.doubleRow,
            perRowMax = badgeSettings.perRowMax,
            perPageMax = badgeSettings.perPageMax,
            autoCarousel = badgeSettings.autoCarousel,
            carouselSec = badgeSettings.carouselSec,
            studioPercent = badgeSettings.studioPercent,
            uniformSize = badgeSettings.uniformSize,
            cornerRadius = badgeSettings.cornerRadiusDp.dp,
            opacityPercent = badgeSettings.opacityPercent,
            fontPercent = badgeSettings.fontPercent,
            modifier = modifier,
        )
    }
}

/**
 * 实际分辨率派生规格词：videoSize（如 3840x2160）解析宽高映射到
 * 2160p/4K、1440p/2K、1080p、720p、576p、480p、360p，让分辨率徽章
 * 不靠片名带词也必出。宽高任一达标即算（宽银幕 3840x1600 算 4K，
 * 竖屏 1080x1920 算 1080p）。解析不到退回 videoQuality 原文。
 */
private fun resolutionBadgeWords(videoSize: String, videoQuality: String): String {
    val numbers = Regex("\\d+").findAll(videoSize).map { it.value.toInt() }.toList()
    if (numbers.size < 2) return videoQuality
    val width = numbers[0]
    val height = numbers[1]
    return when {
        width >= 3800 || height >= 2100 -> "2160p 4K UHD"
        width >= 2500 || height >= 1400 -> "1440p 2K QHD"
        width >= 1900 || height >= 1000 -> "1080p FHD"
        width >= 1200 || height >= 700 -> "720p HD"
        height >= 540 -> "576p"
        height >= 460 -> "480p SD"
        height > 0 -> "360p"
        else -> videoQuality
    }
}

/** 类型胶囊（源自带 type），仍在片名下方。 */
@Composable
private fun PlayerTopGenres(state: PlayerUiState) {
    val vod = state.sessionVod
    val genres = remember(vod?.type) {
        vod?.type.orEmpty()
            .split(',', '，', '/', '、', '|', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(4)
    }
    if (genres.isNotEmpty()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp),
        ) {
            // 照截图：类型纯白字无胶囊底（剧情 / 科幻奇幻），带阴影压得住画面
            genres.forEach { genre ->
                Text(
                    text = genre,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            Color.Black.copy(alpha = 0.8f),
                            androidx.compose.ui.geometry.Offset(0f, 1f), 3f,
                        ),
                    ),
                )
            }
        }
    }
}
