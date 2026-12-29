package com.github.avbox.osc.ui.page

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.event.UiChange
import com.github.avbox.osc.event.UiEvents
import com.github.avbox.osc.player.state.PlaybackSettingsState
import com.github.avbox.osc.ui.components.AVBoxAlertDialog
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.components.SettingsSliderRow
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.player.OpenEffectVisual
import com.github.avbox.osc.ui.settings.UiSettingsState
import com.github.avbox.osc.util.AppLanguage
import com.github.avbox.osc.util.CardPreviewSamples
import com.github.avbox.osc.util.DanmuSettingsState
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.util.OpenEffect
import com.github.avbox.osc.util.PlaybackPrefs
import com.github.avbox.osc.util.PlayerButton
import com.github.avbox.osc.util.PlayerButtonLayout
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.util.restartApp
import kotlin.math.roundToInt

@Composable
fun PreferenceSettingsScreen(onNavigateBack: () -> Unit) {
    val uiConfig = UiSettingsState.config
    val playbackConfig = PlaybackSettingsState.config
    val danmuConfig = DanmuSettingsState.config
    val searchConfig = SearchSettingsState.config
    var sliderSpeed by remember(uiConfig.longPressSpeed) { mutableStateOf(uiConfig.longPressSpeed) }
    var sliderBuffer by remember(playbackConfig.bufferTimes) { mutableStateOf(playbackConfig.bufferTimes) }
    var sliderThreads by remember(searchConfig.searchThreads) { mutableStateOf(searchConfig.searchThreads) }
    var danmuApiDialog by remember { mutableStateOf(false) }
    var buttonLayoutDialog by remember { mutableStateOf(false) }
    var openEffectDialog by remember { mutableStateOf(false) }

    val listState = rememberScrollState()
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(R.string.settings_preference_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(R.drawable.ic_arrow_left, stringResource(R.string.common_back), onClick = onNavigateBack)
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(listState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        ) {
            Spacer(Modifier.height(topPad + 8.dp))

            // 播放行为（照参考视频分组；无对应功能的开关不造假）
            SettingsGroup(title = stringResource(R.string.settings_group_play_behavior)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsRow(
                        title = stringResource(R.string.settings_button_layout),
                        leadingIconRes = R.drawable.ic_layout_horizontal,
                        valueText = stringResource(R.string.settings_button_layout_value),
                        onClick = { buttonLayoutDialog = true },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsRow(
                        title = stringResource(R.string.settings_open_effect),
                        leadingIconRes = R.drawable.ic_pref_nav_animation,
                        valueText = PlaybackPrefs.openEffect.label,
                        onClick = { openEffectDialog = true },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    val durations = PlaybackPrefs.OPEN_EFFECT_DURATIONS
                    SettingsOptionMenuRow(
                        title = stringResource(R.string.settings_open_effect_duration),
                        leadingIconRes = R.drawable.ic_pref_buffer_time,
                        valueText = "${PlaybackPrefs.openEffectDurationMs}ms",
                        options = durations.map { "${it}ms" },
                        selectedIndex = durations.indexOf(PlaybackPrefs.openEffectDurationMs),
                        onSelect = { idx -> PlaybackPrefs.setOpenEffectDurationMs(durations[idx]) },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_gesture_disable),
                        leadingIconRes = R.drawable.ic_pref_gesture,
                        subtitle = stringResource(R.string.settings_gesture_disable_subtitle),
                        checked = uiConfig.gestureControlDisabled,
                        onCheckedChange = { UiSettingsState.gestureControlDisabled = it },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSliderRow(
                        title = stringResource(R.string.settings_long_press_speed),
                        leadingIconRes = R.drawable.ic_pref_long_press_speed,
                        value = sliderSpeed.toFloat(),
                        valueText = "${sliderSpeed}x",
                        valueRange = 2f..10f,
                        steps = 7,
                        onValueChange = { sliderSpeed = (it - 2).roundToInt() + 2 },
                        onValueChangeFinished = {
                            if (sliderSpeed != uiConfig.longPressSpeed) {
                                UiSettingsState.longPressSpeed = sliderSpeed
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(R.string.settings_group_history_privacy)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_history_merge),
                        leadingIconRes = R.drawable.ic_pref_history_merge,
                        checked = searchConfig.historyMerge,
                        onCheckedChange = {
                            SearchSettingsState.historyMerge = it
                            UiEvents.post(UiChange.HistoryChanged)
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_incognito),
                        leadingIconRes = R.drawable.ic_pref_incognito,
                        checked = uiConfig.incognito,
                        onCheckedChange = {
                            UiSettingsState.incognito = it
                            UiEvents.post(UiChange.HistoryChanged)
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(R.string.settings_group_play_search)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_auto_switch_line),
                        leadingIconRes = R.drawable.ic_pref_auto_switch_line,
                        checked = playbackConfig.autoSwitchLine,
                        onCheckedChange = { PlaybackSettingsState.autoSwitchLine = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_m3u8_purify),
                        leadingIconRes = R.drawable.ic_pref_m3u8_purify,
                        checked = playbackConfig.m3u8Purify,
                        onCheckedChange = { PlaybackSettingsState.m3u8Purify = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_danmu_switch),
                        leadingIconRes = R.drawable.ic_pref_danmu,
                        checked = danmuConfig.open,
                        onCheckedChange = { DanmuSettingsState.open = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsRow(
                        title = stringResource(R.string.settings_danmu_api),
                        leadingIconRes = R.drawable.ic_pref_danmu_api,
                        valueText = stringResource(if (danmuConfig.api.isEmpty()) R.string.settings_danmu_api_builtin else R.string.common_set),
                        onClick = { danmuApiDialog = true },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSliderRow(
                        title = stringResource(R.string.settings_buffer_time),
                        leadingIconRes = R.drawable.ic_pref_buffer_time,
                        value = sliderBuffer.toFloat(),
                        valueText = "${sliderBuffer}x",
                        valueRange = 1f..10f,
                        steps = 8,
                        onValueChange = { sliderBuffer = (it - 1).roundToInt() + 1 },
                        onValueChangeFinished = {
                            if (sliderBuffer != playbackConfig.bufferTimes) {
                                PlaybackSettingsState.bufferTimes = sliderBuffer
                            }
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSliderRow(
                        title = stringResource(R.string.settings_search_threads),
                        leadingIconRes = R.drawable.ic_pref_search_threads,
                        value = sliderThreads.toFloat(),
                        valueText = "$sliderThreads",
                        valueRange = 16f..64f,
                        steps = 2,
                        onValueChange = { sliderThreads = ((it - 16) / 16).roundToInt() * 16 + 16 },
                        onValueChangeFinished = {
                            if (sliderThreads != searchConfig.searchThreads) {
                                SearchSettingsState.searchThreads = sliderThreads
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(R.string.settings_group_language_layout)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    LanguageRow()
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    CollectColumnsRow(
                        columns = uiConfig.collectColumns,
                        onSelect = { columns -> UiSettingsState.collectColumns = columns },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_hide_status_bar),
                        leadingIconRes = R.drawable.ic_pref_hide_status_bar,
                        subtitle = stringResource(R.string.settings_hide_status_bar_subtitle),
                        checked = uiConfig.hideStatusBar,
                        onCheckedChange = { UiSettingsState.hideStatusBar = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_nav_animation_disable),
                        leadingIconRes = R.drawable.ic_pref_nav_animation,
                        checked = uiConfig.navAnimationDisabled,
                        onCheckedChange = { UiSettingsState.navAnimationDisabled = it },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_nav_live_hidden),
                        leadingIconRes = R.drawable.ic_pref_nav_live_hidden,
                        checked = uiConfig.navLiveHidden,
                        onCheckedChange = { UiSettingsState.navLiveHidden = it },
                    )
                }
            }

            Spacer(Modifier.height(64.dp))
        }
    }

    if (danmuApiDialog) {
        TextEditDialog(
            title = stringResource(R.string.settings_danmu_api),
            initialText = danmuConfig.api,
            onDismiss = { danmuApiDialog = false },
            onConfirm = { text ->
                DanmuSettingsState.api = text
                danmuApiDialog = false
            },
        )
    }
    if (buttonLayoutDialog) {
        ButtonLayoutDialog(onDismiss = { buttonLayoutDialog = false })
    }
    if (openEffectDialog) {
        OpenEffectDialog(onDismiss = { openEffectDialog = false })
    }
}

/** 按钮图标资源（布局预览用）；弹幕用圆圈「弹」字，倍速用文案。 */
private fun playerButtonIconRes(button: PlayerButton): Int? = when (button) {
    PlayerButton.CAST -> R.drawable.ic_detail_cast
    PlayerButton.SUBTITLE -> R.drawable.player_ic_menu_subtitle
    PlayerButton.AUDIO -> R.drawable.player_ic_menu_audio
    PlayerButton.VIDEO -> R.drawable.player_ic_menu_video
    PlayerButton.EPISODES -> R.drawable.player_ic_menu_episodes
    PlayerButton.PARAMS -> R.drawable.player_ic_params
    PlayerButton.DANMU, PlayerButton.SPEED -> null
}

@Composable
private fun PlayerButtonPreviewIcon(button: PlayerButton) {
    val iconRes = playerButtonIconRes(button)
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
        when {
            iconRes != null -> Image(
                painter = painterResource(iconRes),
                contentDescription = button.label,
                modifier = Modifier.size(24.dp),
            )
            button == PlayerButton.DANMU -> Box(
                Modifier.size(24.dp).border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("弹", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            else -> Text("1.0x", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * 按钮布局弹窗（照参考视频）：顶部预览条，上排/下排列表，
 * 每行 ↑↓ 调顺序、⇧⇩ 跨排移动，恢复默认/保存。
 */
@Composable
private fun ButtonLayoutDialog(onDismiss: () -> Unit) {
    var top by remember { mutableStateOf(PlaybackPrefs.buttonLayout.top) }
    var bottom by remember { mutableStateOf(PlaybackPrefs.buttonLayout.bottom) }

    fun moveWithin(isTop: Boolean, index: Int, delta: Int) {
        val list = (if (isTop) top else bottom).toMutableList()
        val target = index + delta
        if (target !in list.indices) return
        val item = list.removeAt(index)
        list.add(target, item)
        if (isTop) top = list else bottom = list
    }

    fun moveAcross(isTop: Boolean, index: Int) {
        if (isTop) {
            val item = top[index]
            top = top - item
            bottom = bottom + item
        } else {
            val item = bottom[index]
            bottom = bottom - item
            top = top + item
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(18.dp),
        ) {
            Text(
                stringResource(R.string.settings_button_layout),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.settings_button_layout_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            // 预览条：上排一行、下排一行，照播放页样子
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    top.forEach { PlayerButtonPreviewIcon(it) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    bottom.forEach { PlayerButtonPreviewIcon(it) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    stringResource(R.string.settings_button_layout_top),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                top.forEachIndexed { index, button ->
                    ButtonLayoutRow(
                        button = button,
                        canUp = index > 0,
                        canDown = index < top.lastIndex,
                        acrossLabel = "⇩",
                        onUp = { moveWithin(true, index, -1) },
                        onDown = { moveWithin(true, index, 1) },
                        onAcross = { moveAcross(true, index) },
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.settings_button_layout_bottom),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                bottom.forEachIndexed { index, button ->
                    ButtonLayoutRow(
                        button = button,
                        canUp = index > 0,
                        canDown = index < bottom.lastIndex,
                        acrossLabel = "⇧",
                        onUp = { moveWithin(false, index, -1) },
                        onDown = { moveWithin(false, index, 1) },
                        onAcross = { moveAcross(false, index) },
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = {
                    top = PlayerButtonLayout.DEFAULT.top
                    bottom = PlayerButtonLayout.DEFAULT.bottom
                }) { Text(stringResource(R.string.settings_restore_default)) }
                Row {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.common_cancel))
                    }
                    TextButton(onClick = {
                        PlaybackPrefs.setButtonLayout(PlayerButtonLayout(top, bottom))
                        onDismiss()
                    }) { Text(stringResource(R.string.common_save)) }
                }
            }
        }
    }
}

@Composable
private fun ButtonLayoutRow(
    button: PlayerButton,
    canUp: Boolean,
    canDown: Boolean,
    acrossLabel: String,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onAcross: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) { PlayerButtonPreviewIcon(button) }
        Text(
            button.label,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
        LayoutArrow("↑", canUp, onUp)
        LayoutArrow("↓", canDown, onDown)
        LayoutArrow(acrossLabel, true, onAcross)
    }
}

@Composable
private fun LayoutArrow(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 18.sp,
            color = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
        )
    }
}

/**
 * 开播特效弹窗（照参考视频）：顶部预览+重播，分类特效卡，
 * 开播动画时长 400/680/900/1200ms，取消/确定。
 */
@Composable
private fun OpenEffectDialog(onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(PlaybackPrefs.openEffect) }
    var duration by remember { mutableStateOf(PlaybackPrefs.openEffectDurationMs) }
    var replayKey by remember { mutableStateOf(0) }
    val samples by CardPreviewSamples.flow.collectAsState()
    val sample = samples.firstOrNull()

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(18.dp),
        ) {
            Text(
                stringResource(R.string.settings_open_effect),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(12.dp))
            // 预览：样本池真实海报（没有就渐变+片名），点选特效自动重播
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
            ) {
                OpenEffectPreview(
                    effect = selected,
                    durationMs = duration,
                    replayKey = replayKey,
                    posterUrl = sample?.pic,
                    title = sample?.name.orEmpty(),
                )
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { replayKey++ }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        stringResource(R.string.settings_open_effect_replay),
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                OpenEffect.CATEGORIES.forEach { category ->
                    Text(
                        category,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                    val effects = OpenEffect.entries.filter { it.category == category }
                    effects.chunked(3).forEach { rowEffects ->
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowEffects.forEach { effect ->
                                val isSelected = effect == selected
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        )
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp),
                                        )
                                        .clickable {
                                            selected = effect
                                            replayKey++
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        effect.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                    )
                                }
                            }
                            repeat(3 - rowEffects.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.settings_open_effect_duration),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackPrefs.OPEN_EFFECT_DURATIONS.forEach { ms ->
                        val isSelected = ms == duration
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .clickable {
                                    duration = ms
                                    replayKey++
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${ms}ms",
                                fontSize = 13.sp,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
                TextButton(onClick = {
                    PlaybackPrefs.setOpenEffect(selected)
                    PlaybackPrefs.setOpenEffectDurationMs(duration)
                    onDismiss()
                }) { Text(stringResource(R.string.common_confirm)) }
            }
        }
    }
}

@Composable
private fun OpenEffectPreview(
    effect: OpenEffect,
    durationMs: Int,
    replayKey: Int,
    posterUrl: String?,
    title: String,
) {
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
    Box(Modifier.fillMaxSize()) {
        // 预览底：海报静图，上面叠特效动画
        if (!posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        OpenEffectVisual(
            effect = effect,
            progress = progress,
            posterUrl = posterUrl,
            title = title,
            modifier = Modifier.fillMaxSize(),
        )
        if (effect == OpenEffect.NONE) {
            Text(
                stringResource(R.string.settings_open_effect_none_hint),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}
@Composable
private fun CollectColumnsRow(columns: Int, onSelect: (Int) -> Unit) {
    val options = listOf(
        stringResource(R.string.settings_collect_columns_three),
        stringResource(R.string.settings_collect_columns_two),
        stringResource(R.string.settings_collect_columns_list),
    )
    val selectedIndex = when (columns) {
        3 -> 0
        1 -> 2
        else -> 1
    }
    SettingsOptionMenuRow(
        title = stringResource(R.string.settings_collect_columns),
        leadingIconRes = R.drawable.ic_pref_collect_columns,
        valueText = options[selectedIndex],
        options = options,
        selectedIndex = selectedIndex,
        onSelect = { idx -> onSelect(when (idx) { 0 -> 3; 2 -> 1; else -> 2 }) },
    )
}

@Composable
private fun LanguageRow() {
    val available = LanguageManager.available()
    val current = LanguageManager.current()
    val context = LocalContext.current
    var pending by remember { mutableStateOf<AppLanguage?>(null) }
    var rollback by remember { mutableStateOf(AppLanguage.System) }
    var restarting by remember { mutableStateOf(false) }
    SettingsOptionMenuRow(
        title = stringResource(R.string.settings_language),
        leadingIconRes = R.drawable.ic_pref_language,
        valueText = stringResource(languageLabelRes(current)),
        options = available.map { stringResource(languageLabelRes(it)) },
        selectedIndex = available.indexOf(current),
        onSelect = { idx ->
            val target = available.getOrNull(idx)
            if (target != null && target != current) {
                rollback = current
                LanguageManager.set(target)
                pending = target
            }
        },
    )
    val cancel = {
        LanguageManager.set(rollback)
        pending = null
    }
    pending?.let {
        AVBoxAlertDialog(
            onDismissRequest = cancel,
            text = { Text(stringResource(R.string.settings_language_restart_message)) },
            dismissButton = {
                val dismissAnimated = LocalSheetDismiss.current
                TextButton(onClick = { dismissAnimated() }) { Text(stringResource(R.string.common_cancel)) }
            },
            confirmButton = {
                val dismissThen = LocalSheetDismissThen.current
                TextButton(onClick = {
                    dismissThen {
                        pending = null
                        restarting = true
                    }
                }) { Text(stringResource(R.string.common_confirm)) }
            },
        )
    }
    if (restarting) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            withFrameNanos { }
            restartApp(context.applicationContext)
        }
    }
}

private fun languageLabelRes(lang: AppLanguage): Int = when (lang) {
    AppLanguage.System -> R.string.settings_language_system
    AppLanguage.SimplifiedChinese -> R.string.settings_language_zh_hans
    AppLanguage.English -> R.string.settings_language_en
    AppLanguage.TraditionalTW -> R.string.settings_language_zh_hant_tw
    AppLanguage.TraditionalHK -> R.string.settings_language_zh_hant_hk
}
