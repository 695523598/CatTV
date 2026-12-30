@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.github.avbox.osc.ui.page

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.isCanceled
import androidx.compose.ui.input.pointer.changedToUpOrCanceled
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.AppIconActivity
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.CapsuleSegmentedButton
import com.github.avbox.osc.ui.components.PhoneMockupPreview
import com.github.avbox.osc.ui.components.RowLeadingIcon
import com.github.avbox.osc.ui.components.SegmentOption
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsSwitch
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.ThemeColorPickerSheet
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.theme.AppThemeState
import com.github.avbox.osc.ui.theme.LiquidGlassState
import com.github.avbox.osc.ui.theme.NavCustomState
import com.github.avbox.osc.ui.theme.NavEntry
import com.github.avbox.osc.ui.theme.PaletteStyles
import com.github.avbox.osc.ui.theme.PresetSeeds
import com.github.avbox.osc.ui.theme.ThemeMode
import com.github.avbox.osc.ui.theme.ThemeSource
import com.github.avbox.osc.ui.theme.filterChipColors
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.ContentScale
import com.github.avbox.osc.ui.components.AppWallpaper
import com.github.avbox.osc.ui.components.LocalWallpaperActive
import com.github.avbox.osc.util.AppIconState
import com.github.avbox.osc.util.WallpaperState
import com.materialkolor.PaletteStyle
import java.io.File
import kotlin.math.roundToInt

private const val DisabledAlpha = 0.45f

private val PresetSeedCardSpacing = 12.dp

private val PresetSeedMinCardWidth = 80.dp

private const val PresetSeedNarrowColumns = 4

private const val PresetSeedWideColumns = 8

@Composable
fun ThemeSettingsScreen(onNavigateBack: () -> Unit) {
    val config = AppThemeState.config
    val isCustom = config.source == ThemeSource.CUSTOM
    var seedPickerOpen by remember { mutableStateOf(false) }
    var navBarPickerOpen by remember { mutableStateOf(false) }
    val glassConfig = LiquidGlassState.config
    var blurValue by remember(glassConfig.blurDp) { mutableStateOf(glassConfig.blurDp.roundToInt().toFloat()) }
    var distortionValue by remember(glassConfig.distortionDp) { mutableStateOf(glassConfig.distortionDp.roundToInt().toFloat()) }
    var translucencyValue by remember(glassConfig.translucency) { mutableStateOf((glassConfig.translucency * 20f).roundToInt() / 20f) }

    val listState = rememberScrollState()
    val wallpaperContext = LocalContext.current
    val wallpaper by WallpaperState.config.collectAsState()
    LaunchedEffect(Unit) { WallpaperState.refresh(wallpaperContext) }

    // 本页也垫壁纸，调模糊/暗化时边调边看效果
    Box(modifier = Modifier.fillMaxSize()) {
        AppWallpaper()
        CompositionLocalProvider(LocalWallpaperActive provides wallpaper.active) {
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(R.string.settings_theme),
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
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))

            SettingsCard(SettingsCardPosition.SINGLE) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    PhoneMockupPreview()
                }
            }

            // 应用图标（照模板视频顶部一行）：六个预置图标 + 自定义图片
            SettingsCard(SettingsCardPosition.SINGLE) {
                val context = LocalContext.current
                val iconKey by AppIconState.currentKey.collectAsState()
                val customIcon by AppIconState.customPath.collectAsState()
                LaunchedEffect(Unit) { AppIconState.refresh(context) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { AppIconActivity.start(context) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val custom = customIcon
                    if (custom != null) {
                        AsyncImage(
                            model = File(custom.substringBefore("?")),
                            contentDescription = null,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    } else {
                        Image(
                            painter = painterResource(AppIconState.option(iconKey).previewRes),
                            contentDescription = null,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.theme_app_icon),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.theme_app_icon_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = ">",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 壁纸：选自己相册图片当应用背景，模糊/暗化即时生效
            SettingsGroup(title = stringResource(R.string.theme_wallpaper)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    WallpaperSection()
                }
            }

            SettingsGroup(title = stringResource(R.string.theme_color)) {
                ThemeCard(SettingsCardPosition.FIRST) {
                    CustomThemeSwitchRow(
                        checked = isCustom,
                        onCheckedChange = { checked ->
                            AppThemeState.source =
                                if (checked) ThemeSource.CUSTOM else ThemeSource.SYSTEM
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.theme_pure_black),
                        checked = config.pureBlack,
                        onCheckedChange = { AppThemeState.pureBlack = it },
                    )
                }
                ThemeCard(SettingsCardPosition.MIDDLE) {
                    ThemeModeRow(
                        currentMode = config.mode,
                        onModeSelected = { AppThemeState.mode = it },
                    )
                }
                ThemeCard(SettingsCardPosition.MIDDLE, enabled = isCustom) {
                    PresetSeedsRow(
                        currentSeed = config.seedArgb,
                        style = config.style,
                        enabled = isCustom,
                        onSeedSelected = { AppThemeState.seed = it },
                    )
                }
                ThemeCard(SettingsCardPosition.MIDDLE, enabled = isCustom) {
                    CustomSeedRow(
                        seedArgb = config.seedArgb,
                        enabled = isCustom,
                        onClick = { seedPickerOpen = true },
                    )
                }
                ThemeCard(SettingsCardPosition.LAST, enabled = isCustom) {
                    VariantSelectorRow(
                        currentStyle = config.style,
                        enabled = isCustom,
                        onStyleSelected = { AppThemeState.style = it },
                    )
                }
            }

            SettingsGroup(title = stringResource(R.string.theme_app_effects)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    NavCustomEditor()
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    NavBarColorRow(onCustomClick = { navBarPickerOpen = true })
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RowLeadingIcon(R.drawable.ic_theme_liquid_glass, enabled = true)
                            Text(
                                text = stringResource(R.string.theme_liquid_glass),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { LiquidGlassState.restoreDefaults() }) {
                                Text(stringResource(R.string.theme_reset))
                            }
                        }
                        Text(
                            text = stringResource(R.string.theme_liquid_glass_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.theme_nav_bar),
                        checked = glassConfig.navbarEnabled,
                        onCheckedChange = { LiquidGlassState.navbarEnabled = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.theme_app_controls),
                        checked = glassConfig.controlsEnabled,
                        onCheckedChange = { LiquidGlassState.controlsEnabled = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    GlassSliderRow(
                        title = stringResource(R.string.theme_blur),
                        value = blurValue,
                        valueRange = LiquidGlassState.BLUR_RANGE,
                        steps = 39,
                        onValueChange = { blurValue = it.roundToInt().toFloat() },
                        onValueChangeFinished = { LiquidGlassState.blurDp = blurValue },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    GlassSliderRow(
                        title = stringResource(R.string.theme_distortion),
                        value = distortionValue,
                        valueRange = LiquidGlassState.DISTORTION_RANGE,
                        steps = 29,
                        onValueChange = { distortionValue = it.roundToInt().toFloat() },
                        onValueChangeFinished = { LiquidGlassState.distortionDp = distortionValue },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    GlassSliderRow(
                        title = stringResource(R.string.theme_translucency),
                        value = translucencyValue,
                        valueRange = LiquidGlassState.TRANSLUCENCY_RANGE,
                        steps = 19,
                        onValueChange = { translucencyValue = (it * 20f).roundToInt() / 20f },
                        onValueChangeFinished = { LiquidGlassState.translucency = translucencyValue },
                        valueText = "${(translucencyValue * 100f).roundToInt()}%",
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.theme_dispersion),
                        checked = glassConfig.dispersion,
                        onCheckedChange = { LiquidGlassState.dispersion = it },
                    )
                }
            }

            SettingsGroup(title = stringResource(R.string.theme_control_sizes)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_control_sizes),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { NavCustomState.resetSizes() }) {
                            Text(stringResource(R.string.theme_reset))
                        }
                    }
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    PercentSliderRow(
                        title = stringResource(R.string.theme_icon_spacing),
                        value = NavCustomState.config.iconSpacingDp,
                        range = NavCustomState.SPACING_RANGE,
                        suffix = "dp",
                        step = 2,
                        onChange = { NavCustomState.iconSpacingDp = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    PercentSliderRow(
                        title = stringResource(R.string.theme_top_button_size),
                        value = NavCustomState.config.topButtonPct,
                        range = NavCustomState.TOP_BUTTON_PCT_RANGE,
                        suffix = "%",
                        onChange = { NavCustomState.topButtonPct = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    PercentSliderRow(
                        title = stringResource(R.string.theme_nav_height),
                        value = NavCustomState.config.navHeightPct,
                        range = NavCustomState.HEIGHT_PCT_RANGE,
                        suffix = "%",
                        onChange = { NavCustomState.navHeightPct = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    PercentSliderRow(
                        title = stringResource(R.string.theme_nav_icon_size),
                        value = NavCustomState.config.navIconPct,
                        range = NavCustomState.ICON_PCT_RANGE,
                        suffix = "%",
                        onChange = { NavCustomState.navIconPct = it },
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    PercentSliderRow(
                        title = stringResource(R.string.theme_search_button_size),
                        value = NavCustomState.config.searchButtonPct,
                        range = NavCustomState.SEARCH_PCT_RANGE,
                        suffix = "%",
                        onChange = { NavCustomState.searchButtonPct = it },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    PercentSliderRow(
                        title = stringResource(R.string.theme_search_icon_size),
                        value = NavCustomState.config.searchIconPct,
                        range = NavCustomState.SEARCH_PCT_RANGE,
                        suffix = "%",
                        onChange = { NavCustomState.searchIconPct = it },
                    )
                }
            }

            Spacer(Modifier.height(36.dp))
        }
    }

    if (navBarPickerOpen) {
        ThemeColorPickerSheet(
            title = stringResource(R.string.theme_nav_bar_color),
            initialColor = if (NavCustomState.config.barColorArgb != 0) {
                NavCustomState.config.barColorArgb
            } else {
                0xFF6750A4.toInt()
            },
            onConfirm = { argb ->
                NavCustomState.barColorArgb = argb
            },
            onDismiss = { navBarPickerOpen = false },
        )
    }

    if (seedPickerOpen) {
        ThemeColorPickerSheet(
            title = stringResource(R.string.theme_custom_color),
            initialColor = config.seedArgb,
            onConfirm = { argb ->
                AppThemeState.seed = argb
            },
            onDismiss = { seedPickerOpen = false },
        )
    }
        }
    }
}

@Composable
private fun ThemeCard(
    position: SettingsCardPosition,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    SettingsCard(
        position = position,
        modifier = Modifier.then(if (enabled) Modifier else Modifier.alpha(DisabledAlpha)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun CustomThemeSwitchRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLeadingIcon(R.drawable.ic_theme_custom, enabled = true)
        Text(
            text = stringResource(R.string.theme_custom_theme),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(16.dp))
        SettingsSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun GlassSliderRow(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueText: String = value.roundToInt().toString(),
    steps: Int = 0,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(16.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 56.dp)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                disabledThumbColor = MaterialTheme.colorScheme.outline,
                disabledActiveTrackColor = MaterialTheme.colorScheme.outline,
                disabledInactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
    }
}

@Composable
private fun ThemeModeRow(currentMode: Int, onModeSelected: (Int) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.theme_mode),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        CapsuleSegmentedButton(
            options = listOf(
                SegmentOption(
                    label = stringResource(R.string.theme_mode_auto),
                    value = ThemeMode.FOLLOW_SYSTEM,
                    iconPainter = painterResource(R.drawable.ic_brightness_auto),
                ),
                SegmentOption(
                    label = stringResource(R.string.theme_mode_light),
                    value = ThemeMode.LIGHT,
                    iconPainter = painterResource(R.drawable.ic_light_mode),
                ),
                SegmentOption(
                    label = stringResource(R.string.theme_mode_dark),
                    value = ThemeMode.DARK,
                    iconPainter = painterResource(R.drawable.ic_dark_mode),
                ),
            ),
            selectedValue = currentMode,
            onOptionSelected = onModeSelected,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CustomSeedRow(seedArgb: Int, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.theme_custom_color),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(16.dp))
        val seedShape = MaterialTheme.shapes.small
        Surface(
            modifier = Modifier
                .size(40.dp)
                .clip(seedShape)
                .clickable(enabled = enabled, onClick = onClick),
            shape = seedShape,
            color = Color(seedArgb),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {}
    }
}

@Composable
private fun VariantSelectorRow(
    currentStyle: PaletteStyle,
    enabled: Boolean,
    onStyleSelected: (PaletteStyle) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.theme_palette_style),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaletteStyles.filter { (style, _) ->
                style in listOf(
                    PaletteStyle.TonalSpot,
                    PaletteStyle.Vibrant,
                    PaletteStyle.Expressive,
                    PaletteStyle.Neutral,
                    PaletteStyle.Monochrome,
                ) || style == currentStyle
            }.forEach { (style, labelRes) ->
                FilterChip(
                    selected = currentStyle == style,
                    onClick = { onStyleSelected(style) },
                    enabled = enabled,
                    label = { Text(stringResource(labelRes)) },
                    colors = MaterialTheme.colorScheme.filterChipColors(),
                )
            }
        }
    }
}

@Composable
private fun PresetSeedsRow(
    currentSeed: Int,
    style: PaletteStyle,
    enabled: Boolean,
    onSeedSelected: (Int) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val wideColumnsMinWidth = PresetSeedMinCardWidth * PresetSeedWideColumns +
            PresetSeedCardSpacing * (PresetSeedWideColumns - 1)
        val columns =
            if (maxWidth >= wideColumnsMinWidth) PresetSeedWideColumns
            else PresetSeedNarrowColumns
        Column {
            PresetSeeds.chunked(columns).forEachIndexed { rowIndex, rowItems ->
                if (rowIndex > 0) Spacer(Modifier.height(PresetSeedCardSpacing))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PresetSeedCardSpacing),
                ) {
                    rowItems.forEach { (nameRes, argb) ->
                        key(argb, style) {
                            PresetSeedCard(
                                nameRes = nameRes,
                                seedArgb = argb,
                                selected = currentSeed == argb,
                                style = style,
                                enabled = enabled,
                                onClick = { onSeedSelected(argb) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetSeedCard(
    nameRes: Int,
    seedArgb: Int,
    selected: Boolean,
    style: PaletteStyle,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewScheme by produceState(
        initialValue = MaterialTheme.colorScheme,
        key1 = seedArgb,
        key2 = style,
    ) {
        value = AppThemeState.previewScheme(seedArgb, style)
    }
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val cardShape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .aspectRatio(1f)
            .clip(cardShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = cardShape,
        color = previewScheme.surfaceContainer,
        border = BorderStroke(2.dp, borderColor),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val unit = maxWidth
            val barHeight = unit * 0.14f
            val gap = unit * 0.05f
            val blockCorner = unit * 0.04f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(unit * 0.08f),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(0.6f)
                        .height(barHeight)
                        .background(previewScheme.primary, RoundedCornerShape(barHeight / 2)),
                )
                if (selected) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(unit * 0.25f),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(unit * 0.04f),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(barHeight)
                                .background(previewScheme.secondary, RoundedCornerShape(blockCorner)),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(barHeight)
                                .background(previewScheme.tertiary, RoundedCornerShape(blockCorner)),
                        )
                    }
                    Spacer(Modifier.height(gap))
                    Text(
                        text = stringResource(nameRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = previewScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private fun NavEntry.labelRes(): Int = when (this) {
    NavEntry.HOME -> R.string.tab_home
    NavEntry.STUDIO -> R.string.tab_studio
    NavEntry.RECORDS -> R.string.tab_records
    NavEntry.LIVE -> R.string.common_live
    NavEntry.FOLLOWING -> R.string.tab_following
    NavEntry.SETTINGS -> R.string.tab_mine
}

private fun NavEntry.iconRes(): Int = when (this) {
    NavEntry.HOME -> R.drawable.ic_tab_home
    NavEntry.STUDIO -> R.drawable.ic_tab_studio
    NavEntry.RECORDS -> R.drawable.ic_tab_records
    NavEntry.LIVE -> R.drawable.ic_live_fab
    NavEntry.FOLLOWING -> R.drawable.ic_tab_following
    NavEntry.SETTINGS -> R.drawable.ic_tab_mine
}

@Composable
private fun PercentSliderRow(
    title: String,
    value: Int,
    range: IntRange,
    suffix: String,
    onChange: (Int) -> Unit,
    // 分段步进：百分比 5 一档、间距 2dp 一档、字号 1sp 一档，不出零碎值
    step: Int = 5,
) {
    fun snap(raw: Float): Int {
        val stepsFromStart = ((raw - range.first) / step).roundToInt()
        return (range.first + stepsFromStart * step).coerceIn(range.first, range.last)
    }
    var local by remember(value) { mutableFloatStateOf(snap(value.toFloat()).toFloat()) }
    GlassSliderRow(
        title = title,
        value = local,
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
        onValueChange = { local = snap(it).toFloat() },
        onValueChangeFinished = { onChange(local.roundToInt()) },
        valueText = "${local.roundToInt()}$suffix",
    )
}

@Composable
private fun NavCustomEditor() {
    val config = NavCustomState.config
    val entries = config.entries
    var selected by remember { mutableIntStateOf(0) }
    if (selected > entries.lastIndex) selected = entries.lastIndex

    // 拖动中的本地顺序：松手才写回 NavCustomState 保存，拖动过程邻居靠它让位
    var order by remember { mutableStateOf(entries) }
    var dragging by remember { mutableStateOf<NavEntry?>(null) }
    if (dragging == null && order != entries) order = entries
    val selectedEntry = order[selected.coerceIn(0, order.lastIndex)]

    fun move(from: Int, to: Int) {
        if (to !in order.indices || from == to) return
        val next = order.toMutableList()
        val item = next.removeAt(from)
        next.add(to, item)
        order = next
        NavCustomState.entries = next
        selected = to
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.theme_nav_custom),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                NavCustomState.resetEntries()
                order = NavCustomState.entries
                selected = 0
            }) {
                Text(stringResource(R.string.theme_reset))
            }
        }
        Spacer(Modifier.height(10.dp))

        // 预览胶囊：点选位置；直接横向拖按钮实时跟手，拖过邻居中心邻居平滑让位，松手落位保存
        val capsuleColor = if (config.barColorArgb != 0) {
            Color(config.barColorArgb)
        } else {
            MaterialTheme.colorScheme.primary
        }
        val onCapsule = if (config.barColorArgb != 0 && NavCustomState.isLightBarColor(config.barColorArgb)) {
            Color.Black
        } else if (config.barColorArgb != 0) {
            Color.White
        } else {
            MaterialTheme.colorScheme.onPrimary
        }
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = capsuleColor,
            modifier = Modifier.fillMaxWidth(),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val itemWidthPx = with(density) { maxWidth.toPx() } / order.size.coerceAtLeast(1)
                val itemWidthDp = maxWidth / order.size.coerceAtLeast(1)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                ) {
                    order.forEachIndexed { index, entry ->
                        key(entry) {
                            var dragTotal by remember { mutableFloatStateOf(0f) }
                            var dragStartIndex by remember { mutableIntStateOf(index) }
                            val isDragging = dragging == entry
                            val isSelected = index == selected || isDragging
                            // 非拖动项：目标槽位变化时平滑滑动让位；拖动项：位移=手指位移实时跟手
                            val slotX by androidx.compose.animation.core.animateFloatAsState(
                                targetValue = index * itemWidthPx,
                                animationSpec = androidx.compose.animation.core.tween(220),
                                label = "navSlotX",
                            )
                            val visualX = if (isDragging) {
                                (dragStartIndex * itemWidthPx + dragTotal)
                                    .coerceIn(0f, (order.size - 1) * itemWidthPx)
                            } else {
                                slotX
                            }
                            Column(
                                modifier = Modifier
                                    .width(itemWidthDp)
                                    .height(58.dp)
                                    .offset { IntOffset(visualX.roundToInt(), 0) }
                                    .zIndex(if (isDragging) 1f else 0f)
                                    .graphicsLayer {
                                        if (isDragging) {
                                            scaleX = 1.06f
                                            scaleY = 1.06f
                                            shadowElevation = 12f
                                        }
                                    }
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(
                                        if (isSelected) {
                                            onCapsule.copy(alpha = 0.28f)
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .clickable { selected = order.indexOf(entry) }
                                    .pointerInput(entry, itemWidthPx) {
                                        // 自定义手势：横向一动就跟手（不等长按），纵向为主则放行页面滚动
                                        awaitPointerEventScope {
                                            while (true) {
                                                val down = awaitPointerEvent(
                                                    androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                                ).changes.firstOrNull { it.changedToDown() }
                                                    ?: continue
                                                var totalX = 0f
                                                var totalY = 0f
                                                var active = false
                                                var cancelled = false
                                                while (true) {
                                                    val event = awaitPointerEvent(
                                                        androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                                    )
                                                    val change = event.changes
                                                        .firstOrNull { it.id == down.id } ?: break
                                                    if (change.changedToUpOrCanceled()) {
                                                        cancelled = change.isCanceled
                                                        break
                                                    }
                                                    val delta = change.positionChange()
                                                    totalX += delta.x
                                                    totalY += delta.y
                                                    if (!active) {
                                                        if (kotlin.math.abs(totalY) > kotlin.math.abs(totalX) &&
                                                            kotlin.math.abs(totalY) > viewConfiguration.touchSlop
                                                        ) {
                                                            // 纵向滚动意图：不抢手势
                                                            break
                                                        }
                                                        if (kotlin.math.abs(totalX) > viewConfiguration.touchSlop / 2f &&
                                                            kotlin.math.abs(totalX) >= kotlin.math.abs(totalY)
                                                        ) {
                                                            active = true
                                                            dragStartIndex = order.indexOf(entry)
                                                            dragTotal = totalX
                                                            dragging = entry
                                                            selected = dragStartIndex
                                                        }
                                                    }
                                                    if (active) {
                                                        change.consume()
                                                        dragTotal = totalX
                                                        // 拖过邻居中心：本地顺序互换，邻居动画让位
                                                        val center = dragStartIndex * itemWidthPx +
                                                            dragTotal + itemWidthPx / 2f
                                                        val target = (center / itemWidthPx).toInt()
                                                            .coerceIn(0, order.lastIndex)
                                                        val current = order.indexOf(entry)
                                                        if (target != current) {
                                                            val next = order.toMutableList()
                                                            next.removeAt(current)
                                                            next.add(target, entry)
                                                            order = next
                                                            selected = target
                                                        }
                                                    }
                                                }
                                                if (active) {
                                                    // 松手落位保存（取消也按当前顺序保存，避免顺序丢失）
                                                    NavCustomState.entries = order
                                                    selected = order.indexOf(entry)
                                                    dragging = null
                                                    dragTotal = 0f
                                                }
                                            }
                                        }
                                    }
                                    .padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    painter = painterResource(entry.iconRes()),
                                    contentDescription = stringResource(entry.labelRes()),
                                    tint = if (config.labelColorArgb != 0) {
                                        Color(config.labelColorArgb)
                                    } else {
                                        onCapsule
                                    },
                                    modifier = Modifier.size((24f * config.navIconPct / 100f).dp),
                                )
                                Text(
                                    text = stringResource(entry.labelRes()),
                                    fontSize = config.labelFontSp.sp,
                                    fontWeight = if (config.labelBold) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    color = if (config.labelColorArgb != 0) {
                                        Color(config.labelColorArgb)
                                    } else {
                                        onCapsule
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.theme_nav_replace, selected + 1),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    val next = order - selectedEntry
                    order = next
                    NavCustomState.entries = next
                    selected = (selected - 1).coerceAtLeast(0)
                },
                enabled = order.size > NavCustomState.MIN_ENTRIES &&
                    selectedEntry != NavEntry.SETTINGS,
            ) { Text(stringResource(R.string.theme_nav_remove)) }
            val missing = NavEntry.entries.firstOrNull { it !in order }
            TextButton(
                onClick = {
                    if (missing != null) {
                        val next = order + missing
                        order = next
                        NavCustomState.entries = next
                        selected = next.lastIndex
                    }
                },
                enabled = missing != null && order.size < NavCustomState.MAX_ENTRIES,
            ) { Text(stringResource(R.string.theme_nav_add)) }
        }
        Spacer(Modifier.height(8.dp))

        // 功能格子 3 列：现有全部可添加入口（首页/厂牌/记录/我的/直播/追剧）
        NavEntry.entries.chunked(3).forEach { rowEntries ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowEntries.forEach { entry ->
                    val cellSelected = entry == selectedEntry
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (cellSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            )
                            .clickable {
                                val existing = order.indexOf(entry)
                                val next = order.toMutableList()
                                if (existing >= 0) {
                                    // 已显示：与当前位置互换
                                    next[existing] = selectedEntry
                                    next[selected] = entry
                                } else {
                                    next[selected] = entry
                                }
                                order = next
                                NavCustomState.entries = next
                            }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(entry.iconRes()),
                            contentDescription = stringResource(entry.labelRes()),
                            tint = if (cellSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(entry.labelRes()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (cellSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                        )
                    }
                }
                // 不满 3 个时补空位保持格子等宽
                repeat(3 - rowEntries.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(10.dp))
        }

        Text(
            text = stringResource(R.string.theme_nav_custom_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { move(selected, selected - 1) },
                enabled = selected > 0,
            ) { Text("← " + stringResource(R.string.theme_nav_move_left)) }
            TextButton(
                onClick = { move(selected, selected + 1) },
                enabled = selected < order.lastIndex,
            ) { Text(stringResource(R.string.theme_nav_move_right) + " →") }
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.theme_nav_bold),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(8.dp))
            SettingsSwitch(
                checked = config.labelBold,
                onCheckedChange = { NavCustomState.labelBold = it },
            )
        }

        PercentSliderRow(
            title = stringResource(R.string.theme_nav_font_size),
            value = config.labelFontSp,
            range = NavCustomState.FONT_RANGE,
            suffix = " sp",
            step = 1,
            onChange = { NavCustomState.labelFontSp = it },
        )

        // 颜色圆点：A 自动 / 白 / 黑 / 蓝 / 绿 / 粉 / 橙
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val dots = listOf(
                0,
                0xFFFFFFFF.toInt(),
                0xFF000000.toInt(),
                0xFF1B6EF3.toInt(),
                0xFF2FA84F.toInt(),
                0xFFE56B9F.toInt(),
                0xFFE07A00.toInt(),
            )
            dots.forEach { argb ->
                val dotSelected = config.labelColorArgb == argb
                Surface(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { NavCustomState.labelColorArgb = argb },
                    shape = CircleShape,
                    color = if (argb == 0) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        Color(argb)
                    },
                    border = BorderStroke(
                        width = if (dotSelected) 2.dp else 1.dp,
                        color = if (dotSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
                ) {
                    if (argb == 0) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "A",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 导航栏颜色：跟随主题（默认）/ 预置色板 / 自定义取色。
 * 选回跟随主题即恢复默认；生效范围底部导航栏 + 搜索圆按钮（见 MainScreen/FloatingNavBar）。
 */
@Composable
private fun NavBarColorRow(onCustomClick: () -> Unit) {
    val current = NavCustomState.config.barColorArgb
    val presets = listOf(
        0xFF111111.toInt(), // 黑
        0xFFFFFFFF.toInt(), // 白
        0xFF1B2A4A.toInt(), // 深蓝
        0xFF123B2F.toInt(), // 墨绿
        0xFF5C1A24.toInt(), // 酒红
        0xFFD6336C.toInt(), // 粉
        0xFF4B2E83.toInt(), // 紫
        0xFFE07A00.toInt(), // 橙
        0xFF0E7490.toInt(), // 青
        0xFF3A3A3C.toInt(), // 灰
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.theme_nav_bar_color),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.theme_nav_bar_color_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(
                selected = current == 0,
                onClick = { NavCustomState.barColorArgb = 0 },
                label = { Text(stringResource(R.string.theme_nav_bar_color_follow)) },
                colors = MaterialTheme.colorScheme.filterChipColors(),
            )
            presets.forEach { argb ->
                val selected = current == argb
                Surface(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable { NavCustomState.barColorArgb = argb },
                    shape = CircleShape,
                    color = Color(argb),
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                    ),
                ) {
                    if (selected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (NavCustomState.isLightBarColor(argb)) {
                                    Color.Black
                                } else {
                                    Color.White
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            val customSelected = current != 0 && current !in presets
            Surface(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onCustomClick() },
                shape = CircleShape,
                color = if (customSelected) {
                    Color(current)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    width = if (customSelected) 2.dp else 1.dp,
                    color = if (customSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                ),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (customSelected) {
                            if (NavCustomState.isLightBarColor(current)) {
                                Color.Black
                            } else {
                                Color.White
                            }
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            TextButton(onClick = onCustomClick) {
                Text(stringResource(R.string.theme_custom_color))
            }
        }
    }
}

/**
 * 壁纸一节：预览小图 + 选图/换一张 + 模糊滑杆 + 暗化滑杆 + 恢复默认。
 * 滑杆拖动即时写 WallpaperState（StateFlow），本页和首页背景立刻跟着变。
 */
@Composable
private fun WallpaperSection() {
    val context = LocalContext.current
    val wallpaper by WallpaperState.config.collectAsState()
    var blurValue by remember(wallpaper.blurDp) { mutableFloatStateOf(wallpaper.blurDp.toFloat()) }
    var dimValue by remember(wallpaper.dimPct) { mutableFloatStateOf(wallpaper.dimPct.toFloat()) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val ok = WallpaperState.saveImage(context, uri)
            Toast.makeText(
                context,
                if (ok) R.string.theme_wallpaper_saved else R.string.theme_wallpaper_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val path = wallpaper.path
            if (path != null) {
                AsyncImage(
                    model = File(path.substringBefore("?")),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 54.dp, height = 96.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 54.dp, height = 96.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.theme_wallpaper_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.theme_wallpaper),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.theme_wallpaper_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { pickImage.launch("image/*") }) {
                    Text(
                        stringResource(
                            if (wallpaper.active) {
                                R.string.theme_wallpaper_change
                            } else {
                                R.string.theme_wallpaper_pick
                            },
                        ),
                    )
                }
            }
        }
        GlassSliderRow(
            title = stringResource(R.string.theme_wallpaper_blur),
            value = blurValue,
            valueRange = 0f..WallpaperState.MAX_BLUR_DP.toFloat(),
            steps = WallpaperState.MAX_BLUR_DP / 2 - 1,
            onValueChange = {
                blurValue = ((it / 2f).roundToInt() * 2).toFloat()
                WallpaperState.setBlurDp(blurValue.roundToInt())
            },
            onValueChangeFinished = { WallpaperState.setBlurDp(blurValue.roundToInt()) },
            valueText = "${blurValue.roundToInt()}dp",
        )
        GlassSliderRow(
            title = stringResource(R.string.theme_wallpaper_dim),
            value = dimValue,
            valueRange = 0f..WallpaperState.MAX_DIM_PCT.toFloat(),
            steps = WallpaperState.MAX_DIM_PCT / 5 - 1,
            onValueChange = {
                dimValue = ((it / 5f).roundToInt() * 5).toFloat()
                WallpaperState.setDimPct(dimValue.roundToInt())
            },
            onValueChangeFinished = { WallpaperState.setDimPct(dimValue.roundToInt()) },
            valueText = "${dimValue.roundToInt()}%",
        )
        if (wallpaper.active) {
            TextButton(onClick = { WallpaperState.clear(context) }) {
                Text(stringResource(R.string.theme_wallpaper_reset))
            }
        }
    }
}
