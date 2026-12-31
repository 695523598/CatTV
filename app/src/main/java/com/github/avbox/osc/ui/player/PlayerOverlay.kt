package com.github.avbox.osc.ui.player

import android.content.res.Configuration
import android.content.res.Resources
import android.util.TypedValue
import androidx.annotation.DimenRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.alpha
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.R
import com.github.avbox.osc.player.state.ParamsChoice
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.ui.components.AgeRatingCornerBadge
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.PlaybackPrefs
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.osc.api.TmdbPoster
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import com.github.avbox.osc.player.gesture.VideoGestureHandler
import com.github.avbox.osc.player.gesture.VideoGestureSession
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun PlayerOverlay(
    state: PlayerUiState,
    actions: PlayerActions,
    decodeChoice: ParamsChoice,
    gestureHandler: VideoGestureHandler,
    gestureSession: (width: Int, height: Int, screenWidth: Int, downY: Float) -> VideoGestureSession,
    onTapPending: () -> Unit,
) {
    val screenWidthPx = LocalContext.current.resources.displayMetrics.widthPixels
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .behaviorSwipeLayer(state, actions)
            .videoGestureLayer(
                handler = gestureHandler,
                sessionProvider = { size, downY ->
                    val sizeW = size.width
                    val sizeH = size.height
                    if (state.overlayPanelOpen || sizeW <= 0 || sizeH <= 0) {
                        null
                    } else {
                        gestureSession(sizeW, sizeH, screenWidthPx, downY)
                    }
                },
                onTapPending = onTapPending,
            ),
    ) {
        val iconBox = playerIconBox(maxWidth - playerEdgePadding() * 2)
        OpenEffectLayer(state)
        PlayerTipLayer(state)
        PlayerSlideVisibility(
            visible = state.topLeftVisible || (state.topRightVisible && !state.previewMode),
            fromTop = true,
        ) {
            PlayerTopBar(state, actions)
        }
        // 影视徽章独立层：跟随播放控件关时常驻左上角（控制栏隐藏徽章仍在），
        // 位置与顶栏内那份一致（标题正下方下移，不被标题挡住）不跳；
        // 只动徽章，右边图标不动。跟随开时本层不渲染、走顶栏内那份。
        if (!state.previewMode) {
            PlayerTopMediaBadges(
                state = state,
                standalone = true,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = playerEdgePadding() + 46.dp, end = playerEdgePadding(), top = 50.dp),
            )
        }
        // 播放时常显时间：控制栏收起后右上角仍显示时钟（顶栏那份随控制栏走）
        if (PlaybackPrefs.alwaysShowTime && !state.controlsVisible && !state.previewMode &&
            state.sysTime.isNotBlank()
        ) {
            Text(
                text = state.sysTime,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(end = playerEdgePadding(), top = 12.dp)
                    .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        // TMDB 艺术字常驻：控制栏收起后左上角仍显示片名艺术字（只读缓存，无艺术字不显示）
        if (PlaybackPrefs.logoResident && !state.controlsVisible && !state.previewMode) {
            val vod = state.sessionVod
            val logoPath = remember(state.title, vod?.year, vod?.en) {
                TmdbPoster.cachedLogo(state.title, vod?.year ?: 0, vod?.en)
            }
            if (!logoPath.isNullOrBlank()) {
                AsyncImage(
                    model = TmdbImages.logoUrl(logoPath),
                    contentDescription = state.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = playerEdgePadding(), top = 12.dp)
                        .height(36.dp)
                        .widthIn(max = 180.dp),
                )
            }
        }
        PlayerSlideVisibility(
            visible = state.controlsVisible,
            fromTop = false,
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            PlayerBottomBar(state, actions)
        }
        // 点播分级角标：右下角，样式跟随分级标识设置，缺分级显示「未分级」。
        // 常驻模式控制栏隐藏也显示；淡出模式开播/切集/唤出控制栏时显示，
        // 控制栏隐藏后 10 秒淡出。跳过胶囊出现时角标上移一格不重叠。
        AgeRatingCornerLayer(state)
        // 片头/片尾跳过倒计时胶囊：不随控制栏显隐，右下角避开底部控制栏与弹幕区。
        if (state.skipCapsuleText.isNotEmpty()) {
            SkipCountdownCapsule(
                text = state.skipCapsuleText,
                onCancel = state::cancelSkipCapsule,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = playerEdgePadding(), bottom = 84.dp),
            )
        }
        PlayerSlideHint(state)
        PlayerSeekHint(state)
        PlayerFadeVisibility(
            visible = state.loadingVisible && !state.tipVisible,
            enterMs = PLAYER_OSD_IN_MS,
            exitMs = if (state.tipVisible) 0 else PLAYER_OSD_OUT_MS,
        ) {
            PlayerLoadingLayer(state)
        }
        PlayerNetSpeedCenter(state)
        PlayerSideButtons(state, actions, iconBox)
        PlayerFadeVisibility(
            visible = state.infoOsdVisible,
            enterMs = PLAYER_OSD_IN_MS,
            exitMs = PLAYER_OSD_OUT_MS,
        ) {
            PlayerInfoOsd(state, actions, maxWidth)
        }
        PlayerSpeedBoostHint(state)

        state.selectDialog?.let { dialogState ->
            PlayerSelectDialog(
                dialogState = dialogState,
                onDismiss = state::dismissSelectDialog,
            )
        }

        state.paramsSheet?.let { sheet ->
            PlayerParamsSheet(
                sheet = sheet,
                decodeChoice = decodeChoice,
                tab = state.paramsTab,
                onTabSelected = state::selectParamsTab,
                osdVisible = state.infoOsdVisible,
                onToggleOsd = actions::onInfoOsdClicked,
                slideFromEnd = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE,
                onDismiss = state::dismissParamsSheet,
            )
        }

        state.danmuSettingSheet?.let { sheet ->
            DanmuSettingSheet(sheet) { state.dismissDanmuSettingSheet() }
        }
        state.danmuSearchSheet?.let { sheet ->
            DanmuSearchSheet(sheet) { state.dismissDanmuSearchSheet() }
        }
        state.subtitleSheet?.let { sheet ->
            SubtitleSheet(sheet) { state.dismissSubtitleSheet() }
        }
        state.subtitleSearchSheet?.let { sheet ->
            SubtitleSearchSheet(sheet) { state.dismissSubtitleSearchSheet() }
        }
    }

    LaunchedEffect(state.seekHintVisible, state.seekHintText) {
        if (state.seekHintVisible) {
            delay(1000)
            actions.hideSeekHint()
        }
    }
    LaunchedEffect(state.slideHintVisible, state.slideHintText) {
        if (state.slideHintVisible) {
            delay(1000)
            actions.hideSlideHint()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { actions.refreshSystemInfo() }
                .onFailure { AppLog.e("echo-osd-refresh-failed: $it") }
            delay(1000)
        }
    }
}

/**
 * 点播分级角标层。仅点播（previewMode 不显示，直播不走此 overlay），
 * 开关关或样式「不显示」时不渲染；分级还没查完（未 resolved）先不显示，
 * 查完无分级才显示「未分级」，避免开播先闪未分级再跳成真分级。
 */
@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.AgeRatingCornerLayer(
    state: PlayerUiState,
) {
    val cornerBadge by HomeSettings.ageRatingCornerBadgeFlow.collectAsStateWithLifecycle()
    val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    val duration by HomeSettings.ageRatingCornerDurationFlow.collectAsStateWithLifecycle()
    val enabled = cornerBadge &&
        ageStyle != HomeSettings.AgeRatingStyle.Hidden &&
        !state.previewMode &&
        state.ageRatingResolved
    var fadeVisible by remember { mutableStateOf(true) }
    // 淡出计时：切集（title 变）/分级到达/唤出控制栏都重新显示；
    // 控制栏可见期间不计时，隐藏后 10 秒淡出
    LaunchedEffect(
        state.title,
        state.ageRating,
        state.ageRatingResolved,
        state.controlsVisible,
        duration,
        enabled,
    ) {
        if (!enabled) return@LaunchedEffect
        fadeVisible = true
        if (duration == HomeSettings.AgeRatingCornerDuration.Fade10s &&
            !state.controlsVisible
        ) {
            delay(10_000)
            fadeVisible = false
        }
    }
    val visible = enabled &&
        (duration == HomeSettings.AgeRatingCornerDuration.Resident || fadeVisible)
    val badgeAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(400),
        label = "ageRatingCornerAlpha",
    )
    if (badgeAlpha <= 0f) return
    BoxWithConstraintsBadge(state, badgeAlpha)
}

@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.BoxWithConstraintsBadge(
    state: PlayerUiState,
    badgeAlpha: Float,
) {
    // 跳过倒计时胶囊同在右下角（bottom 84dp），出现时角标上移避开
    val bottomPadding = if (state.skipCapsuleText.isNotEmpty()) 132.dp else 84.dp
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = playerEdgePadding(), bottom = bottomPadding)
            .alpha(badgeAlpha),
    ) {
        AgeRatingCornerBadge(ageRating = state.ageRating, mediaType = state.ageMediaType)
    }
}

private const val PLAYER_DESIGN_WIDTH = 1280f

@Composable
private fun playerMmScale(): Float {
    val container = LocalWindowInfo.current.containerSize
    val longEdgePx = if (container.width > 0 && container.height > 0) {
        maxOf(container.width, container.height).toFloat()
    } else {
        val conf = LocalConfiguration.current
        maxOf(conf.screenWidthDp, conf.screenHeightDp) * LocalDensity.current.density
    }
    return if (longEdgePx > 0f) longEdgePx / PLAYER_DESIGN_WIDTH else 1f
}

private fun rawMm(resources: Resources, @DimenRes id: Int): Float? {
    val tv = TypedValue()
    try {
        resources.getValue(id, tv, true)
    } catch (e: Resources.NotFoundException) {
        return null
    }
    if (tv.type != TypedValue.TYPE_DIMENSION) return null
    if ((tv.data and TypedValue.COMPLEX_UNIT_MASK) != TypedValue.COMPLEX_UNIT_MM) return null
    return TypedValue.complexToFloat(tv.data)
}

@Composable
internal fun playerDim(@DimenRes id: Int): Dp {
    val res = LocalContext.current.resources
    val raw = rawMm(res, id)
    val px = if (raw != null) raw * playerMmScale() else res.getDimension(id)
    val pxInt = if (px == 0f) 0 else px.roundToInt().coerceAtLeast(1)
    return with(LocalDensity.current) { pxInt.toFloat().toDp() }
}

@Composable
internal fun playerTextSize(@DimenRes id: Int): TextUnit {
    val res = LocalContext.current.resources
    val raw = rawMm(res, id)
    val px = if (raw != null) raw * playerMmScale() else res.getDimension(id)
    val safePx = if (px.isFinite()) px.coerceAtLeast(0f) else 0f
    return with(LocalDensity.current) { safePx.toSp() }
}

@Composable
internal fun playerEdgePadding(): Dp =
    if (LocalConfiguration.current.screenWidthDp >= 600) 48.dp else 16.dp

/**
 * 跳过倒计时胶囊：半透明深色底、全圆角、白字，整颗可点=取消本次跳过。
 * 用 detectTapGestures 消费点击，不被外层视频手势层吞掉；字号不大（13sp）。
 */
@Composable
private fun SkipCountdownCapsule(
    text: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 照截图：右侧半胶囊深色半透明底，白字「跳过片头」+ 右边 ×，整颗点=取消
    val shape = RoundedCornerShape(topStart = 50.dp, bottomStart = 50.dp, topEnd = 12.dp, bottomEnd = 12.dp)
    androidx.compose.foundation.layout.Row(
        modifier = modifier
            .pointerInput(onCancel) {
                detectTapGestures(onTap = { onCancel() })
            }
            .background(Color.Black.copy(alpha = 0.45f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.25f), shape)
            .padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 14.sp,
            maxLines = 1,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "  ✕",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 14.sp,
            maxLines = 1,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun PlayerMenuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    textColor: Color = Color.White,
    @DimenRes textSizeId: Int = R.dimen.ts_20,
) {
    var pressed by remember { mutableStateOf(false) }
    val buttonModifier = modifier
        .pointerInput(onClick, onLongClick) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onTap = { onClick() },
                onLongPress = onLongClick?.let { cb -> { cb() } },
            )
        }
        .background(
            if (pressed) Color.White.copy(alpha = 0.16f) else Color.Transparent,
            RoundedCornerShape(playerDim(R.dimen.vs_5)),
        )
        .padding(horizontal = playerDim(R.dimen.vs_10), vertical = playerDim(R.dimen.vs_5))
    Text(
        text = text,
        color = textColor,
        fontSize = playerTextSize(textSizeId),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = if (pressed) FontWeight.Bold else FontWeight.Medium,
        modifier = buttonModifier,
    )
}

internal const val ICON_TO_BOX_RATIO = 0.55f

private const val PILL_MAX_ICONS = 8

@Composable
internal fun playerIconBox(availableWidth: Dp): Dp {
    val gap = playerDim(R.dimen.vs_8)
    return minOf(
        playerDim(R.dimen.vs_70),
        (availableWidth - gap * (PILL_MAX_ICONS + 1)) / PILL_MAX_ICONS,
    ).coerceAtLeast(1.dp)
}

/**
 * 播放行为竖滑手势（Initial 通道观察，不消费事件、不抢原有亮度/音量/进度手势）：
 * - 短剧模式（竖屏全屏）：上滑下一集、下滑上一集，优先于下滑全屏；
 * - 下滑全屏播放（小窗）：任意区域下滑进全屏。
 * 竖直位移过阈值且竖直占优才触发，每次触摸只触发一次；面板打开时不触发。
 */
private fun Modifier.behaviorSwipeLayer(
    state: PlayerUiState,
    actions: PlayerActions,
): Modifier = this.pointerInput(state.previewMode) {
    val thresholdPx = 110.dp.toPx()
    awaitPointerEventScope {
        while (true) {
            val downEvent = awaitPointerEvent(PointerEventPass.Initial)
            val down = downEvent.changes.firstOrNull { it.pressed } ?: continue
            val startX = down.position.x
            val startY = down.position.y
            var fired = false
            var tracking = true
            while (tracking) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    tracking = false
                    break
                }
                if (fired || state.overlayPanelOpen) continue
                val dx = change.position.x - startX
                val dy = change.position.y - startY
                if (kotlin.math.abs(dy) < thresholdPx) continue
                if (kotlin.math.abs(dy) < kotlin.math.abs(dx) * 1.5f) continue
                val portrait = size.height > size.width
                when {
                    PlaybackPrefs.shortDramaMode && !state.previewMode && portrait -> {
                        fired = true
                        if (dy < 0) actions.onNextClicked() else actions.onPreClicked()
                    }
                    PlaybackPrefs.swipeDownFullscreen && state.previewMode && dy > 0 -> {
                        fired = true
                        PlaybackPrefs.onRequestFullscreen?.invoke()
                    }
                }
            }
        }
    }
}
