package com.github.avbox.osc.ui.player

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.R
import com.github.avbox.osc.api.DanmakuApi
import com.github.avbox.osc.api.DanmuMatchState
import com.github.avbox.osc.bean.DanmuSearchResult
import com.github.avbox.osc.player.danmu.DanmuLocalImport
import com.github.avbox.osc.player.state.DanmuSearchSheetState
import com.github.avbox.osc.player.state.DanmuSettingSheetState
import com.github.avbox.osc.util.DanmuColorMode
import com.github.avbox.osc.util.DanmuEffects
import com.github.avbox.osc.util.DanmuSettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val DANMU_SPEEDS = listOf(2.4f, 1.8f, 1.5f, 1.0f)
private val DanmuPink = Color(0xFFFF4D7E)

/**
 * 弹幕设置面板：照参考视频四页签 显示/样式/特效/来源，
 * 顶部「弹幕设置 重置 完成」，选中页签粉色胶囊。
 */
@Composable
fun DanmuSettingSheet(sheet: DanmuSettingSheetState, onDismiss: () -> Unit) {
    PlayerDialog(onDismiss = onDismiss) {
        val dismiss = LocalPlayerSheetDismiss.current
        val dismissThen = LocalPlayerSheetDismissThen.current
        var tab by remember { mutableIntStateOf(0) }
        // 本地状态镜像，重置后整表刷新
        var refreshKey by remember { mutableIntStateOf(0) }
        val apply: (Boolean) -> Unit = { reload -> sheet.onSettingsApplied(reload) }

        SheetPanel(width = playerDim(R.dimen.vs_640)) {
            Spacer(Modifier.height(playerDim(R.dimen.vs_20)))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = playerDim(R.dimen.vs_30)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.danmu_settings),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = playerTextSize(R.dimen.ts_26),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                SheetTextAction(
                    text = stringResource(R.string.theme_reset),
                    padding = 0.dp,
                    fontSizeRes = R.dimen.ts_20,
                    onClick = {
                        sheet.onReset()
                        refreshKey++
                    },
                )
                Spacer(Modifier.width(playerDim(R.dimen.vs_15)))
                SheetTextAction(
                    text = stringResource(R.string.danmu_done),
                    padding = 0.dp,
                    fontSizeRes = R.dimen.ts_20,
                    onClick = { dismiss() },
                )
            }
            Spacer(Modifier.height(playerDim(R.dimen.vs_12)))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = playerDim(R.dimen.vs_30)),
                horizontalArrangement = Arrangement.spacedBy(playerDim(R.dimen.vs_10)),
            ) {
                listOf(
                    R.string.danmu_tab_display,
                    R.string.danmu_tab_style,
                    R.string.danmu_tab_effect,
                    R.string.danmu_tab_source,
                ).forEachIndexed { index, labelRes ->
                    val selected = tab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (selected) DanmuPink else MaterialTheme.colorScheme.surfaceBright,
                                RoundedCornerShape(50),
                            )
                            .clickable { tab = index }
                            .padding(vertical = playerDim(R.dimen.vs_8)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                            fontSize = playerTextSize(R.dimen.ts_20),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(playerDim(R.dimen.vs_12)))
            Column(
                Modifier
                    .heightIn(max = playerDim(R.dimen.vs_480))
                    .verticalScroll(rememberScrollState()),
            ) {
                when (tab) {
                    0 -> DanmuDisplayTab(sheet, refreshKey, apply, dismissThen, dismiss)
                    1 -> DanmuStyleTab(refreshKey, apply)
                    2 -> DanmuEffectTab(refreshKey, apply)
                    else -> DanmuSourceTab(sheet, apply, dismissThen, dismiss)
                }
                Spacer(Modifier.height(playerDim(R.dimen.vs_20)))
            }
        }
    }
}

@Composable
private fun DanmuRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = playerDim(R.dimen.vs_5), horizontal = playerDim(R.dimen.vs_30)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = playerTextSize(R.dimen.ts_20),
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(playerDim(R.dimen.vs_120)),
        )
        Row(
            Modifier
                .weight(1f)
                .padding(start = playerDim(R.dimen.vs_15)),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

@Composable
private fun DanmuSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    DanmuRow(label) {
        Spacer(Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DanmuSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    steps: Int = 0,
) {
    DanmuRow(label) {
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            steps = steps,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueText,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = playerTextSize(R.dimen.ts_20),
            textAlign = TextAlign.End,
            modifier = Modifier.width(64.dp),
        )
    }
}

@Composable
private fun DanmuDisplayTab(
    sheet: DanmuSettingSheetState,
    refreshKey: Int,
    apply: (Boolean) -> Unit,
    dismissThen: (() -> Unit) -> Unit,
    dismiss: () -> Unit,
) {
    val rematch = rememberDanmuRematch(sheet, dismiss)
    var open by remember(refreshKey) { mutableStateOf(DanmuSettingsState.config.open) }
    var showScroll by remember(refreshKey) { mutableStateOf(DanmuSettingsState.config.showScroll) }
    var showTop by remember(refreshKey) { mutableStateOf(DanmuSettingsState.config.showTop) }
    var showBottom by remember(refreshKey) { mutableStateOf(DanmuSettingsState.config.showBottom) }
    var alpha by remember(refreshKey) { mutableFloatStateOf(DanmuSettingsState.config.alpha * 100f) }
    var delayMs by remember(refreshKey) { mutableLongStateOf(DanmuSettingsState.config.delayMs) }

    DanmuSwitchRow(stringResource(R.string.danmu_show), open) { value ->
        open = value
        DanmuSettingsState.open = value
        apply(true)
    }
    DanmuRow("") {
        listOf(
            stringResource(R.string.danmu_type_scroll) to showScroll,
            stringResource(R.string.danmu_type_top) to showTop,
            stringResource(R.string.danmu_type_bottom) to showBottom,
        ).forEachIndexed { index, (label, selected) ->
            if (index > 0) Spacer(Modifier.width(playerDim(R.dimen.vs_10)))
            SheetButton(
                text = label,
                selected = selected,
                onClick = {
                    when (index) {
                        0 -> {
                            showScroll = !showScroll
                            DanmuSettingsState.showScroll = showScroll
                        }
                        1 -> {
                            showTop = !showTop
                            DanmuSettingsState.showTop = showTop
                        }
                        else -> {
                            showBottom = !showBottom
                            DanmuSettingsState.showBottom = showBottom
                        }
                    }
                    apply(false)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
    DanmuSliderRow(
        label = stringResource(R.string.danmu_opacity),
        valueText = "${alpha.roundToInt()}%",
        value = alpha,
        range = 10f..100f,
        steps = 17,
        onChange = { alpha = it },
        onFinished = {
            DanmuSettingsState.alpha = alpha / 100f
            apply(false)
        },
    )
    DanmuRow(stringResource(R.string.danmu_online)) {
        SheetButton(
            text = stringResource(R.string.danmu_search_action),
            onClick = { dismissThen { sheet.onOpenSearch() } },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(playerDim(R.dimen.vs_10)))
        SheetButton(
            text = stringResource(R.string.danmu_rematch),
            onClick = rematch,
            modifier = Modifier.weight(1f),
        )
    }
    DanmuRow(stringResource(R.string.danmu_delay)) {
        Text(
            text = stringResource(
                R.string.danmu_delay_value,
                String.format(Locale.US, "%+.1f", delayMs / 1000f),
            ),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = playerTextSize(R.dimen.ts_20),
            fontWeight = FontWeight.Medium,
        )
    }
    DanmuRow("") {
        SheetButton(
            text = stringResource(R.string.danmu_delay_early),
            onClick = {
                delayMs -= 500L
                DanmuSettingsState.delayMs = delayMs
                apply(true)
            },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(playerDim(R.dimen.vs_10)))
        SheetButton(
            text = stringResource(R.string.danmu_delay_zero),
            onClick = {
                delayMs = 0L
                DanmuSettingsState.delayMs = 0L
                apply(true)
            },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(playerDim(R.dimen.vs_10)))
        SheetButton(
            text = stringResource(R.string.danmu_delay_late),
            onClick = {
                delayMs += 500L
                DanmuSettingsState.delayMs = delayMs
                apply(true)
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DanmuStyleTab(refreshKey: Int, apply: (Boolean) -> Unit) {
    val config = DanmuSettingsState.config
    var colorMode by remember(refreshKey) { mutableIntStateOf(config.colorMode) }
    var bold by remember(refreshKey) { mutableStateOf(config.bold) }
    var merge by remember(refreshKey) { mutableStateOf(config.mergeDuplicate) }
    var speedIdx by remember(refreshKey) {
        mutableIntStateOf(DANMU_SPEEDS.indexOf(config.speed).coerceAtLeast(0))
    }
    var sizePercent by remember(refreshKey) { mutableFloatStateOf(config.sizeScale * 100f) }
    var lines by remember(refreshKey) { mutableFloatStateOf(config.maxLine.toFloat()) }
    var reserve by remember(refreshKey) { mutableFloatStateOf(config.bottomReserve.toFloat()) }
    var stroke by remember(refreshKey) { mutableFloatStateOf(config.strokeWidth) }
    var marginV by remember(refreshKey) { mutableFloatStateOf(config.marginV.toFloat()) }
    var marginH by remember(refreshKey) { mutableFloatStateOf(config.marginH.toFloat()) }

    // 预览条：按当前颜色/粗体/大小/描边近似渲染
    val previewColor = when (colorMode) {
        DanmuColorMode.WHITE -> Color.White
        DanmuColorMode.RANDOM -> Color(0xFF70F3FF)
        DanmuColorMode.GRADIENT -> Color(0xFF7DF9FF)
        else -> Color.White
    }
    val previewShadow = when (colorMode) {
        DanmuColorMode.GRADIENT -> Color(0xFFFF2E9E)
        else -> Color.Black
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = playerDim(R.dimen.vs_30), vertical = playerDim(R.dimen.vs_5))
            .background(Color(0xFF1A1A1E), RoundedCornerShape(playerDim(R.dimen.vs_12)))
            .padding(vertical = playerDim(R.dimen.vs_15)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.danmu_preview_text),
            color = previewColor,
            fontSize = (20f * sizePercent / 100f).sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            style = TextStyle(
                shadow = Shadow(
                    color = previewShadow,
                    blurRadius = stroke * 1.5f,
                ),
            ),
            maxLines = 1,
        )
    }

    DanmuRow(stringResource(R.string.danmu_color)) {
        SheetChipRow(
            listOf(
                stringResource(R.string.common_default),
                stringResource(R.string.danmu_color_white),
                stringResource(R.string.danmu_color_random),
                stringResource(R.string.danmu_color_gradient),
            ),
            colorMode,
            onSelect = { idx ->
                colorMode = idx
                DanmuSettingsState.colorMode = idx
                apply(true)
            },
        )
    }
    DanmuSwitchRow(stringResource(R.string.danmu_bold), bold) { value ->
        bold = value
        DanmuSettingsState.bold = value
        apply(false)
    }
    DanmuSwitchRow(stringResource(R.string.danmu_merge_duplicate), merge) { value ->
        merge = value
        DanmuSettingsState.mergeDuplicate = value
        apply(false)
    }
    DanmuRow(stringResource(R.string.danmu_speed)) {
        SheetChipRow(
            listOf(
                stringResource(R.string.danmu_speed_very_slow),
                stringResource(R.string.danmu_speed_slow),
                stringResource(R.string.danmu_speed_normal),
                stringResource(R.string.danmu_speed_fast),
            ),
            speedIdx,
            onSelect = { idx ->
                speedIdx = idx
                DanmuSettingsState.speed = DANMU_SPEEDS[idx]
                apply(false)
            },
        )
    }
    DanmuSliderRow(
        label = stringResource(R.string.danmu_size),
        valueText = "${sizePercent.roundToInt()}%",
        value = sizePercent,
        range = 60f..200f,
        steps = 27,
        onChange = { sizePercent = it },
        onFinished = {
            DanmuSettingsState.sizeScale = sizePercent / 100f
            apply(false)
        },
    )
    DanmuSliderRow(
        label = stringResource(R.string.danmu_lines),
        valueText = stringResource(R.string.danmu_lines_value, lines.roundToInt()),
        value = lines,
        range = 1f..15f,
        steps = 13,
        onChange = { lines = it },
        onFinished = {
            DanmuSettingsState.maxLine = lines.roundToInt()
            apply(false)
        },
    )
    DanmuSliderRow(
        label = stringResource(R.string.danmu_bottom_reserve),
        valueText = "${reserve.roundToInt()}%",
        value = reserve,
        range = 0f..50f,
        steps = 9,
        onChange = { reserve = it },
        onFinished = {
            DanmuSettingsState.bottomReserve = reserve.roundToInt()
            apply(false)
        },
    )
    DanmuSliderRow(
        label = stringResource(R.string.danmu_stroke),
        valueText = "${stroke.roundToInt()}px",
        value = stroke,
        range = 0f..10f,
        steps = 9,
        onChange = { stroke = it },
        onFinished = {
            DanmuSettingsState.strokeWidth = stroke
            apply(false)
        },
    )
    DanmuSliderRow(
        label = stringResource(R.string.danmu_margin_v),
        valueText = "${marginV.roundToInt()}dp",
        value = marginV,
        range = 0f..40f,
        steps = 19,
        onChange = { marginV = it },
        onFinished = {
            DanmuSettingsState.marginV = marginV.roundToInt()
            apply(false)
        },
    )
    DanmuSliderRow(
        label = stringResource(R.string.danmu_margin_h),
        valueText = "${marginH.roundToInt()}dp",
        value = marginH,
        range = 0f..40f,
        steps = 19,
        onChange = { marginH = it },
        onFinished = {
            DanmuSettingsState.marginH = marginH.roundToInt()
            apply(true)
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DanmuEffectTab(refreshKey: Int, apply: (Boolean) -> Unit) {
    var mode by remember(refreshKey) { mutableStateOf(DanmuSettingsState.config.effectMode) }
    var probability by remember(refreshKey) {
        mutableFloatStateOf(DanmuSettingsState.config.effectProbability.toFloat())
    }
    var strength by remember(refreshKey) {
        mutableFloatStateOf(DanmuSettingsState.config.effectStrength.toFloat())
    }
    val select: (String) -> Unit = { newMode ->
        mode = newMode
        DanmuSettingsState.effectMode = newMode
        apply(true)
    }

    DanmuRow("") {
        SheetButton(
            text = stringResource(R.string.danmu_effect_off),
            selected = mode == DanmuEffects.MODE_OFF,
            onClick = { select(DanmuEffects.MODE_OFF) },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(playerDim(R.dimen.vs_10)))
        SheetButton(
            text = stringResource(R.string.danmu_effect_mix),
            selected = mode == DanmuEffects.MODE_MIX,
            onClick = { select(DanmuEffects.MODE_MIX) },
            modifier = Modifier.weight(1f),
        )
    }
    DanmuEffects.categories.forEachIndexed { categoryIndex, category ->
        val categorySelected = mode == DanmuEffects.categoryMode(categoryIndex)
        DanmuRow(category.name) {
            if (categorySelected) {
                Text(
                    text = "●",
                    color = DanmuPink,
                    fontSize = playerTextSize(R.dimen.ts_20),
                )
            }
            Spacer(Modifier.weight(1f))
            SheetTextAction(
                text = stringResource(R.string.danmu_effect_mix),
                padding = 0.dp,
                fontSizeRes = R.dimen.ts_18,
                onClick = { select(DanmuEffects.categoryMode(categoryIndex)) },
            )
        }
        FlowRow(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = playerDim(R.dimen.vs_30)),
            horizontalArrangement = Arrangement.spacedBy(playerDim(R.dimen.vs_10)),
            verticalArrangement = Arrangement.spacedBy(playerDim(R.dimen.vs_10)),
        ) {
            category.effects.forEach { effect ->
                val selected = mode == DanmuEffects.effectMode(effect.name)
                Box(
                    modifier = Modifier
                        .background(Color(0xFF1A1A1E), RoundedCornerShape(playerDim(R.dimen.vs_12)))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) DanmuPink else Color(effect.glowColor),
                            shape = RoundedCornerShape(playerDim(R.dimen.vs_12)),
                        )
                        .clickable { select(DanmuEffects.effectMode(effect.name)) }
                        .padding(
                            horizontal = playerDim(R.dimen.vs_12),
                            vertical = playerDim(R.dimen.vs_10),
                        ),
                ) {
                    Text(
                        text = effect.prefix + " " + effect.name,
                        color = Color(effect.textColor),
                        fontSize = playerTextSize(R.dimen.ts_18),
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(
                            shadow = Shadow(color = Color(effect.glowColor), blurRadius = 8f),
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
    DanmuSliderRow(
        label = stringResource(R.string.danmu_effect_probability),
        valueText = "${probability.roundToInt()}%",
        value = probability,
        range = 0f..100f,
        steps = 19,
        onChange = { probability = it },
        onFinished = {
            DanmuSettingsState.effectProbability = probability.roundToInt()
            apply(true)
        },
    )
    DanmuSliderRow(
        label = stringResource(R.string.danmu_effect_strength),
        valueText = "${strength.roundToInt()}%",
        value = strength,
        range = 0f..100f,
        steps = 19,
        onChange = { strength = it },
        onFinished = {
            DanmuSettingsState.effectStrength = strength.roundToInt()
            apply(true)
        },
    )
}

/** 重新匹配：按片名+集名走弹幕 API 自动匹配，成功直接加载。 */
@Composable
private fun rememberDanmuRematch(sheet: DanmuSettingSheetState, dismiss: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    return {
        if (!running) {
            running = true
            scope.launch {
                val url = try {
                    DanmakuApi.search(sheet.title, sheet.episode, force = true)
                } catch (e: Throwable) {
                    null
                }
                running = false
                if (!url.isNullOrBlank()) {
                    sheet.onLoadDanmu(url)
                    Toast.makeText(
                        context,
                        context.getString(R.string.danmu_rematch_ok),
                        Toast.LENGTH_SHORT,
                    ).show()
                    dismiss()
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.danmu_rematch_fail),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }
}

@Composable
private fun DanmuSourceTab(
    sheet: DanmuSettingSheetState,
    apply: (Boolean) -> Unit,
    dismissThen: (() -> Unit) -> Unit,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rematch = rememberDanmuRematch(sheet, dismiss)
    var apiCustom by remember { mutableStateOf(DanmuSettingsState.config.api.isNotBlank()) }
    var autoMatch by remember { mutableStateOf(DanmuSettingsState.config.autoMatch) }
    val matchStatus by DanmakuApi.matchStatus.collectAsState()

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val xml = withContext(Dispatchers.IO) {
                    DanmuLocalImport.readAsXml(context, uri)
                }
                DanmakuApi.markLocalMatched()
                sheet.onLoadDanmu(xml)
                Toast.makeText(
                    context,
                    context.getString(R.string.danmu_import_ok),
                    Toast.LENGTH_SHORT,
                ).show()
                dismiss()
            } catch (e: DanmuLocalImport.ImportException) {
                Toast.makeText(context, e.message ?: "", Toast.LENGTH_SHORT).show()
            } catch (e: Throwable) {
                Toast.makeText(context, e.message ?: "", Toast.LENGTH_SHORT).show()
            }
        }
    }

    DanmuSwitchRow(stringResource(R.string.danmu_auto_match), autoMatch) { value ->
        autoMatch = value
        DanmuSettingsState.autoMatch = value
        // 打开自动匹配且弹幕开着，立刻按当前片匹配一次
        if (value && DanmuSettingsState.config.open) rematch()
    }
    DanmuRow("") {
        Text(
            text = stringResource(R.string.danmu_auto_match_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = playerTextSize(R.dimen.ts_18),
            modifier = Modifier.weight(1f),
        )
    }
    DanmuRow("") {
        Text(
            text = when (matchStatus.state) {
                DanmuMatchState.SEARCHING -> stringResource(R.string.danmu_match_status_searching)
                DanmuMatchState.MATCHED -> stringResource(
                    R.string.danmu_match_status_matched,
                    listOf(matchStatus.animeTitle, matchStatus.episodeTitle)
                        .filter { it.isNotBlank() }.joinToString(" "),
                )
                DanmuMatchState.NOT_FOUND -> stringResource(R.string.danmu_match_status_not_found)
                DanmuMatchState.OFF -> stringResource(R.string.danmu_match_status_off)
                DanmuMatchState.IDLE -> stringResource(R.string.danmu_match_status_idle)
            },
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = playerTextSize(R.dimen.ts_20),
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
    DanmuRow(stringResource(R.string.danmu_online)) {
        SheetButton(
            text = stringResource(R.string.danmu_search_action),
            onClick = { dismissThen { sheet.onOpenSearch() } },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(playerDim(R.dimen.vs_10)))
        SheetButton(
            text = stringResource(R.string.danmu_rematch),
            onClick = rematch,
            modifier = Modifier.weight(1f),
        )
    }
    DanmuRow(stringResource(R.string.danmu_import_local)) {
        Text(
            text = stringResource(R.string.danmu_import_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = playerTextSize(R.dimen.ts_18),
            modifier = Modifier.weight(1f),
        )
        SheetButton(
            text = stringResource(R.string.danmu_import_pick),
            onClick = { importLauncher.launch(arrayOf("*/*")) },
            modifier = Modifier.width(playerDim(R.dimen.vs_120)),
        )
    }
    DanmuRow("") {
        Text(
            text = stringResource(
                if (apiCustom) R.string.danmu_api_status_custom
                else R.string.danmu_api_status_builtin,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = playerTextSize(R.dimen.ts_20),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (apiCustom) {
            SheetButton(
                text = stringResource(R.string.danmu_api_restore_builtin),
                onClick = {
                    DanmuSettingsState.api = ""
                    apiCustom = false
                    apply(true)
                },
                modifier = Modifier.width(playerDim(R.dimen.vs_120)),
            )
        }
    }
}

@Composable
fun DanmuSearchSheet(sheet: DanmuSearchSheetState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var word by remember { mutableStateOf(sheet.searchWord) }
    val showTitle = remember { sheet.searchWord }
    var results by remember { mutableStateOf(emptyList<DanmuSearchResult>()) }
    var loading by remember { mutableStateOf(false) }

    val search: (String) -> Unit = { raw ->
        val w = raw.trim()
        if (w.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.toast_input_empty), Toast.LENGTH_SHORT).show()
        } else {
            loading = true
            results = emptyList()
            scope.launch {
                val list = try {
                    DanmakuApi.searchList(w, sheet.episode)
                } catch (e: DanmakuApi.DanmakuException) {
                    loading = false
                    results = emptyList()
                    Toast.makeText(context, e.message ?: "", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                loading = false
                results = list
                if (list.isEmpty()) {
                    Toast.makeText(context, context.getString(R.string.toast_danmu_not_found), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (sheet.searchWord.isNotBlank()) search(sheet.searchWord)
    }
    DisposableEffect(Unit) {
        onDispose { DanmakuApi.cancel() }
    }

    PlayerDialog(onDismiss = onDismiss) {
        val dismiss = LocalPlayerSheetDismiss.current
        SheetPanel(
                width = playerDim(R.dimen.vs_960),
                modifier = Modifier.height(playerDim(R.dimen.vs_480)),
            ) {
                Spacer(Modifier.height(playerDim(R.dimen.vs_30)))
                Row(
                    Modifier
                        .padding(horizontal = playerDim(R.dimen.vs_30))
                        .height(playerDim(R.dimen.vs_50)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SheetInput(
                        value = word,
                        onValueChange = { word = it },
                        hint = stringResource(R.string.danmu_search_hint),
                        modifier = Modifier.weight(1f),
                        onSubmit = { search(word) },
                    )
                    Spacer(Modifier.width(playerDim(R.dimen.vs_5)))
                    SheetButton(text = stringResource(R.string.common_search), onClick = { search(word) })
                }
                Spacer(Modifier.height(playerDim(R.dimen.vs_10)))
                Box(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = playerDim(R.dimen.vs_30)),
                ) {
                    if (loading) {
                        SheetLoading(size = playerDim(R.dimen.vs_50))
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(playerDim(R.dimen.vs_5))) {
                            itemsIndexed(results) { _, item ->
                                SheetButton(text = item.name, onClick = {
                                    loading = true
                                    scope.launch {
                                        val danmu = try {
                                            DanmakuApi.loadSearchResult(item)
                                        } catch (e: DanmakuApi.DanmakuException) {
                                            loading = false
                                            Toast.makeText(context, e.message ?: "", Toast.LENGTH_SHORT).show()
                                            return@launch
                                        }
                                        DanmakuApi.rememberManualChoice(showTitle, item)
                                        dismiss()
                                        sheet.onLoad(danmu)
                                    }
                                })
                            }
                        }
                    }
                }
                Spacer(Modifier.height(playerDim(R.dimen.vs_30)))
            }
    }
}
