package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.R
import com.github.avbox.osc.player.BasePlayerView
import com.github.avbox.osc.player.PlaybackService
import com.github.avbox.osc.player.controller.PlayerTextFormat
import com.github.avbox.osc.player.effect.anime4k.Anime4kTier
import com.github.avbox.osc.player.state.PlaybackSettingsState
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.ui.components.AVBoxAlertDialog
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsSliderRow
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.settings.UiSettingsState
import com.github.avbox.osc.util.PlaybackPrefs
import com.github.avbox.osc.util.SUBTITLE_COLOR_PALETTE
import kotlin.math.roundToInt

private const val DecodeHard = "硬解码" // i18n: keep
private const val DecodeSoft = "软解码" // i18n: keep

/**
 * 播放器设置页：照参考图分组卡片式（分组小标题 + 一张深色圆角卡装整组行）。
 * 分组：内核与画面 / 解码与输出 / 预载与缓存 / 播放行为 / 智能跳过片头片尾。
 * 「片头片尾自动跳过」是总开关；智能跳过组管源没给时间段时的外部识别与跳法。
 * 现有选项全部保留，持久化键不变；参考图里我们没有的功能不造假开关。
 */
@Composable
fun PlaySettingsScreen(onNavigateBack: () -> Unit) {
    val config = PlaybackSettingsState.config
    val context = LocalContext.current
    var showPrewarmWarning by remember { mutableStateOf(false) }
    var sliderPreloadDuration by remember(config.preloadDuration) { mutableStateOf(config.preloadDuration) }
    var sliderCacheSize by remember(config.exoCacheSizeMb) { mutableStateOf(config.exoCacheSizeMb) }
    val listState = rememberScrollState()
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(R.string.settings_player_page_title),
                style = MaterialTheme.typography.headlineMedium,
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

            val playerTypes = PlayerCatalog.all() // 自动/Media3/MPV/系统播放器 固定顺序
            val currentPlayType = PlayerCatalog.normalize(config.playType)
            // 解码方式/Anime4K 是 Media3 专属；自动模式先走 Media3，同样可改
            val media3OptionsEnabled = currentPlayType == PlayerCatalog.TYPE_MEDIA3 ||
                currentPlayType == PlayerCatalog.TYPE_AUTO

            SettingsGroup(title = stringResource(R.string.settings_group_play_picture)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsOptionMenuRow(
                        title = stringResource(R.string.settings_play_kernel),
                        valueText = PlayerCatalog.name(currentPlayType),
                        options = playerTypes.map { PlayerCatalog.name(it) },
                        selectedIndex = playerTypes.indexOf(currentPlayType).coerceAtLeast(0),
                        onSelect = { idx -> PlaybackSettingsState.playType = playerTypes[idx] },
                    )
                    SettingsOptionMenuRow(
                        title = stringResource(R.string.settings_play_render),
                        valueText = PlayerTextFormat.renderName(config.playRender),
                        options = listOf("SurfaceView", "TextureView"),
                        selectedIndex = 1 - config.playRender,
                        onSelect = { idx ->
                            val render = 1 - idx
                            if (render == 0 && config.playTunnel) PlaybackSettingsState.playTunnel = false
                            PlaybackSettingsState.playRender = render
                        },
                    )
                    SettingsOptionMenuRow(
                        title = stringResource(R.string.settings_play_scale),
                        valueText = PlayerTextFormat.scaleName(config.playScale),
                        options = listOf(
                            stringResource(R.string.common_default),
                            "16:9",
                            "4:3",
                            stringResource(R.string.player_scale_fill),
                            stringResource(R.string.player_scale_origin),
                            stringResource(R.string.player_scale_crop),
                        ),
                        selectedIndex = listOf(
                            BasePlayerView.SCREEN_SCALE_DEFAULT,
                            BasePlayerView.SCREEN_SCALE_16_9,
                            BasePlayerView.SCREEN_SCALE_4_3,
                            BasePlayerView.SCREEN_SCALE_MATCH_PARENT,
                            BasePlayerView.SCREEN_SCALE_ORIGINAL,
                            BasePlayerView.SCREEN_SCALE_CENTER_CROP,
                        ).indexOf(config.playScale).coerceAtLeast(0),
                        onSelect = { idx ->
                            PlaybackSettingsState.playScale = listOf(
                                BasePlayerView.SCREEN_SCALE_DEFAULT,
                                BasePlayerView.SCREEN_SCALE_16_9,
                                BasePlayerView.SCREEN_SCALE_4_3,
                                BasePlayerView.SCREEN_SCALE_MATCH_PARENT,
                                BasePlayerView.SCREEN_SCALE_ORIGINAL,
                                BasePlayerView.SCREEN_SCALE_CENTER_CROP,
                            )[idx]
                        },
                    )
                    val codec = config.exoDecode
                    val decodeLabels = listOf(
                        stringResource(R.string.player_decode_hard),
                        stringResource(R.string.player_decode_soft),
                    )
                    SettingsOptionMenuRow(
                        title = stringResource(R.string.settings_play_decode),
                        valueText = when (codec) {
                            DecodeSoft -> decodeLabels[1]
                            DecodeHard -> decodeLabels[0]
                            else -> codec
                        },
                        enabled = media3OptionsEnabled,
                        options = decodeLabels,
                        selectedIndex = if (codec == DecodeSoft) 1 else 0,
                        onSelect = { idx -> PlaybackSettingsState.exoDecode = if (idx == 1) DecodeSoft else DecodeHard },
                    )
                    val tiers = Anime4kTier.entries
                    val labels = tiers.map { stringResource(it.labelRes) }
                    val selected = tiers.indexOfFirst { it.name == config.anime4kTier }.coerceAtLeast(0)
                    SettingsOptionMenuRow(
                        title = stringResource(R.string.settings_play_anime4k),
                        valueText = labels[selected],
                        enabled = media3OptionsEnabled,
                        options = labels,
                        selectedIndex = selected,
                        onSelect = { idx -> PlaybackSettingsState.anime4kTier = tiers[idx].name },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(R.string.settings_group_decode_output)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_play_kernel_prewarm),
                        subtitle = stringResource(R.string.settings_play_kernel_prewarm_subtitle),
                        checked = config.kernelPrewarm,
                        onCheckedChange = { checked ->
                            if (checked) {
                                showPrewarmWarning = true
                            } else {
                                PlaybackSettingsState.kernelPrewarm = false
                                PlaybackService.onPrewarmPreferenceChanged(context, false)
                            }
                        },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_play_tunnel),
                        checked = config.playTunnel,
                        onCheckedChange = { checked ->
                            if (checked && config.playRender != 1) PlaybackSettingsState.playRender = 1
                            PlaybackSettingsState.playTunnel = checked
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(R.string.settings_group_preload_cache)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.preload_next_episode),
                        subtitle = stringResource(R.string.preload_next_episode_subtitle),
                        checked = config.preloadNextEpisode,
                        onCheckedChange = { PlaybackSettingsState.preloadNextEpisode = it },
                    )
                    SettingsSliderRow(
                        title = stringResource(R.string.preload_duration),
                        value = sliderPreloadDuration.toFloat(),
                        valueText = "${sliderPreloadDuration}s",
                        valueRange = 20f..120f,
                        steps = 9,
                        onValueChange = { sliderPreloadDuration = ((it - 20) / 10).roundToInt() * 10 + 20 },
                        onValueChangeFinished = {
                            if (sliderPreloadDuration != config.preloadDuration) {
                                PlaybackSettingsState.preloadDuration = sliderPreloadDuration
                            }
                        },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.preload_play_cache),
                        subtitle = stringResource(R.string.preload_play_cache_subtitle),
                        checked = config.playCache,
                        onCheckedChange = { PlaybackSettingsState.playCache = it },
                    )
                    SettingsSliderRow(
                        title = stringResource(R.string.preload_cache_size),
                        value = sliderCacheSize.toFloat(),
                        valueText = if (sliderCacheSize >= 1024) "%.1fGB".format(sliderCacheSize / 1024f) else "${sliderCacheSize}MB",
                        valueRange = 128f..4096f,
                        steps = 30,
                        onValueChange = { sliderCacheSize = ((it - 128) / 128).roundToInt() * 128 + 128 },
                        onValueChangeFinished = {
                            if (sliderCacheSize != config.exoCacheSizeMb) {
                                PlaybackSettingsState.exoCacheSizeMb = sliderCacheSize
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(R.string.settings_group_play_behavior)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_auto_skip_segments),
                        subtitle = stringResource(R.string.settings_auto_skip_segments_subtitle),
                        checked = config.autoSkipSegments,
                        onCheckedChange = { PlaybackSettingsState.autoSkipSegments = it },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_music_page),
                        subtitle = stringResource(R.string.settings_music_page_subtitle),
                        checked = UiSettingsState.config.musicAutoOpenPage,
                        onCheckedChange = { UiSettingsState.musicAutoOpenPage = it },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(R.string.settings_smart_skip_group)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_skip_recognize_opening),
                        checked = config.skipRecognizeOpening,
                        enabled = config.autoSkipSegments,
                        onCheckedChange = { PlaybackSettingsState.skipRecognizeOpening = it },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_skip_recognize_ending),
                        checked = config.skipRecognizeEnding,
                        enabled = config.autoSkipSegments,
                        onCheckedChange = { PlaybackSettingsState.skipRecognizeEnding = it },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_skip_auto_opening),
                        checked = config.skipAutoOpening,
                        enabled = config.autoSkipSegments,
                        onCheckedChange = { PlaybackSettingsState.skipAutoOpening = it },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_skip_auto_ending),
                        checked = config.skipAutoEnding,
                        enabled = config.autoSkipSegments,
                        onCheckedChange = { PlaybackSettingsState.skipAutoEnding = it },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_skip_show_prompt),
                        checked = config.skipShowPrompt,
                        enabled = config.autoSkipSegments,
                        onCheckedChange = { PlaybackSettingsState.skipShowPrompt = it },
                    )
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_skip_tvmaze_match),
                        subtitle = stringResource(R.string.settings_skip_tvmaze_match_subtitle),
                        checked = config.skipTvmazeMatch,
                        enabled = config.autoSkipSegments,
                        onCheckedChange = { PlaybackSettingsState.skipTvmazeMatch = it },
                    )
                    Text(
                        text = stringResource(R.string.settings_skip_tvmaze_credit),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            Spacer(Modifier.height(64.dp))
        }
    }

    if (showPrewarmWarning) {
        AVBoxAlertDialog(
            onDismissRequest = { showPrewarmWarning = false },
            title = { Text(stringResource(R.string.dialog_kernel_prewarm_title)) },
            text = { Text(stringResource(R.string.dialog_kernel_prewarm_message)) },
            dismissButton = {
                val dismiss = LocalSheetDismiss.current
                TextButton(onClick = { dismiss() }) {
                    Text(stringResource(R.string.dialog_kernel_prewarm_cancel))
                }
            },
            confirmButton = {
                val dismissThen = LocalSheetDismissThen.current
                TextButton(onClick = {
                    dismissThen {
                        PlaybackSettingsState.kernelPrewarm = true
                        PlaybackService.onPrewarmPreferenceChanged(context, true)
                        showPrewarmWarning = false
                    }
                }) {
                    Text(stringResource(R.string.dialog_kernel_prewarm_confirm))
                }
            },
        )
    }
}

/**
 * 「字幕与音轨」独立设置页：设置主页「播放与观看」组入口直达。
 * 字幕画面调节（位置/字号/颜色/描边/背景/延迟）与 AAC 优先全在本页；
 * 播放页只保留选字幕轨/音轨，不放调节面板。
 */
@Composable
fun SubtitleAudioSettingsScreen(onNavigateBack: () -> Unit) {
    val config = PlaybackSettingsState.config
    // 字幕画面调节只在设置里调（PlaybackPrefs.subtitleAdjust），播放页不放调节面板
    val subtitleAdjust = PlaybackPrefs.subtitleAdjust
    var sliderSubtitleOffsetX by remember(subtitleAdjust.offsetXPercent) {
        mutableStateOf(subtitleAdjust.offsetXPercent)
    }
    var sliderSubtitleOffsetY by remember(subtitleAdjust.offsetYPercent) {
        mutableStateOf(subtitleAdjust.offsetYPercent)
    }
    var sliderSubtitleFontScale by remember(subtitleAdjust.fontScalePercent) {
        mutableStateOf(subtitleAdjust.fontScalePercent)
    }
    var sliderSubtitleEdgeWidth by remember(subtitleAdjust.edgeWidth) {
        mutableStateOf(subtitleAdjust.edgeWidth)
    }
    var sliderSubtitleBgAlpha by remember(subtitleAdjust.bgAlphaPercent) {
        mutableStateOf(subtitleAdjust.bgAlphaPercent)
    }
    var sliderSubtitleDelayMs by remember(subtitleAdjust.delayMs) {
        mutableStateOf(subtitleAdjust.delayMs)
    }

    AppTopBarScaffold(
        titleContent = {
            Text(
                text = "字幕与音轨",
                style = MaterialTheme.typography.headlineMedium,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        ) {
            Spacer(Modifier.height(topPad + 8.dp))

            // 字幕与音轨：位置偏移 -50%..50%（0% 正中、5% 一档吸附，量程对称
            // 故滑杆 0% 天然居中）；字号/颜色/描边/背景/延迟同页调节，播放页不放调节面板。
            SettingsGroup(title = "字幕位置") {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsSliderRow(
                        title = "字幕水平偏移",
                        value = sliderSubtitleOffsetX.toFloat(),
                        valueText = formatSignedPercent(sliderSubtitleOffsetX),
                        valueRange = -50f..50f,
                        steps = 19,
                        onValueChange = { sliderSubtitleOffsetX = (it / 5).roundToInt() * 5 },
                        onValueChangeFinished = {
                            PlaybackPrefs.setSubtitleOffsetX(sliderSubtitleOffsetX)
                        },
                    )
                    SettingsSliderRow(
                        title = "字幕垂直偏移",
                        value = sliderSubtitleOffsetY.toFloat(),
                        valueText = formatSignedPercent(sliderSubtitleOffsetY),
                        valueRange = -50f..50f,
                        steps = 19,
                        onValueChange = { sliderSubtitleOffsetY = (it / 5).roundToInt() * 5 },
                        onValueChangeFinished = {
                            PlaybackPrefs.setSubtitleOffsetY(sliderSubtitleOffsetY)
                        },
                    )
                    TextButton(
                        onClick = {
                            sliderSubtitleOffsetX = 0
                            sliderSubtitleOffsetY = 0
                            PlaybackPrefs.resetSubtitleOffset()
                        },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        Text("恢复默认位置")
                    }
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = "字幕样式") {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsSliderRow(
                        title = "字幕字号",
                        value = sliderSubtitleFontScale.toFloat(),
                        valueText = "${sliderSubtitleFontScale}%",
                        valueRange = 50f..200f,
                        steps = 29,
                        onValueChange = { sliderSubtitleFontScale = (it / 5).roundToInt() * 5 },
                        onValueChangeFinished = {
                            PlaybackPrefs.setSubtitleFontScale(sliderSubtitleFontScale)
                        },
                    )
                    SettingsOptionMenuRow(
                        title = "字幕颜色",
                        valueText = SUBTITLE_COLOR_PALETTE
                            .firstOrNull { it.second == subtitleAdjust.textColorArgb }?.first
                            ?: SUBTITLE_COLOR_PALETTE.first().first,
                        options = SUBTITLE_COLOR_PALETTE.map { it.first },
                        selectedIndex = SUBTITLE_COLOR_PALETTE
                            .indexOfFirst { it.second == subtitleAdjust.textColorArgb }
                            .coerceAtLeast(0),
                        onSelect = { idx ->
                            PlaybackPrefs.setSubtitleTextColor(SUBTITLE_COLOR_PALETTE[idx].second)
                        },
                    )
                    SettingsSwitchRow(
                        title = "字幕描边",
                        checked = subtitleAdjust.edgeEnabled,
                        onCheckedChange = { PlaybackPrefs.setSubtitleEdgeEnabled(it) },
                    )
                    SettingsSliderRow(
                        title = "描边粗细",
                        value = sliderSubtitleEdgeWidth.toFloat(),
                        valueText = "$sliderSubtitleEdgeWidth",
                        valueRange = 0f..10f,
                        steps = 9,
                        onValueChange = { sliderSubtitleEdgeWidth = it.roundToInt() },
                        onValueChangeFinished = {
                            PlaybackPrefs.setSubtitleEdgeWidth(sliderSubtitleEdgeWidth)
                        },
                    )
                    SettingsSliderRow(
                        title = "字幕背景透明度",
                        value = sliderSubtitleBgAlpha.toFloat(),
                        valueText = "${sliderSubtitleBgAlpha}%",
                        valueRange = 0f..100f,
                        steps = 19,
                        onValueChange = { sliderSubtitleBgAlpha = (it / 5).roundToInt() * 5 },
                        onValueChangeFinished = {
                            PlaybackPrefs.setSubtitleBgAlpha(sliderSubtitleBgAlpha)
                        },
                    )
                    SettingsSliderRow(
                        title = "字幕延迟",
                        value = sliderSubtitleDelayMs.toFloat(),
                        valueText = formatSubtitleDelay(sliderSubtitleDelayMs),
                        valueRange = -5000f..5000f,
                        steps = 19,
                        onValueChange = { sliderSubtitleDelayMs = (it / 500).roundToInt() * 500 },
                        onValueChangeFinished = {
                            PlaybackPrefs.setSubtitleDelayMs(sliderSubtitleDelayMs)
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = "音轨") {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_play_prefer_aac),
                        subtitle = "多音轨时优先选 AAC 编码，手动选过的音轨不覆盖",
                        checked = config.preferAac,
                        onCheckedChange = { PlaybackSettingsState.preferAac = it },
                    )
                }
            }

            Spacer(Modifier.height(64.dp))
        }
    }
}

/** 偏移数值标签：0% / +10% / -15%。 */
private fun formatSignedPercent(value: Int): String = when {
    value > 0 -> "+$value%"
    value < 0 -> "$value%"
    else -> "0%"
}

/** 延迟数值标签：0s / +1.5s / -0.5s（正值字幕推迟）。 */
private fun formatSubtitleDelay(delayMs: Int): String {
    if (delayMs == 0) return "0s"
    val seconds = delayMs / 1000f
    val text = if (delayMs % 1000 == 0) "${delayMs / 1000}" else "%.1f".format(seconds)
    return if (delayMs > 0) "+${text}s" else "${text}s"
}
