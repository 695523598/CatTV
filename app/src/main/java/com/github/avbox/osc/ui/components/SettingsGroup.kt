package com.github.avbox.osc.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.theme.cardContainer

private val RowLeadingIconSize = 24.dp

private val RowLeadingIconGap = 16.dp

private val PasswordTransformation = PasswordVisualTransformation()

private val TestButtonContentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)

private val TextFieldShape = RoundedCornerShape(22.dp)

private val TextFieldHeight = 40.dp

private val TextFieldIconSize = 20.dp

enum class SettingsCardPosition {
    SINGLE,
    FIRST,
    MIDDLE,
    LAST,
}

private fun shapeFor(position: SettingsCardPosition): Shape = when (position) {
    SettingsCardPosition.SINGLE -> RoundedCornerShape(32.dp)
    SettingsCardPosition.FIRST -> RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomEnd = 4.dp, bottomStart = 4.dp)
    SettingsCardPosition.MIDDLE -> RoundedCornerShape(4.dp)
    SettingsCardPosition.LAST -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomEnd = 32.dp, bottomStart = 32.dp)
}

@Composable
fun SettingsCard(
    position: SettingsCardPosition,
    modifier: Modifier = Modifier,
    color: Color? = null,
    shape: Shape? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape ?: shapeFor(position),
        color = color ?: MaterialTheme.colorScheme.cardContainer,
    ) {
        Column(content = content)
    }
}

@Composable
fun SettingsGroup(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        title?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
        }
        content()
    }
}

@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueText: String? = null,
    enabled: Boolean = true,
    iconRes: Int? = null,
    leadingIconRes: Int? = null,
    leading: (@Composable () -> Unit)? = null,
    // 行左彩色图标只在设置主页显示；打开进去的各子页不显示（用户 2026-12-31 定版）
    showLeadingIcon: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(
                if (onClick != null) {
                    Modifier.clickable(enabled = enabled, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 行左彩色圆角方块图标只在设置主页（showLeadingIcon=true）渲染：
        // 调用方给了 leading/图标就用给的，没给按标题自动配；子页一律不画
        if (showLeadingIcon) {
            when {
                leading != null -> {
                    leading()
                    Spacer(Modifier.width(12.dp))
                }
                leadingIconRes != null -> RowLeadingIcon(leadingIconRes, enabled)
                iconRes != null -> RowLeadingIcon(iconRes, enabled)
                else -> SettingsAutoIconBadge(title, enabled)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            RowTitle(title = title, enabled = enabled)
            if (subtitle != null) {
                RowSubtitle(text = subtitle, enabled = enabled)
            }
        }
        if (valueText != null) {
            RowValue(text = valueText, enabled = enabled)
        }
        if (onClick != null) {
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsIconBadge(@DrawableRes iconRes: Int, contentDescription: String? = null) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(MaterialShapes.Cookie7Sided.toShape())
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun SettingsSliderRow(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    valueText: String? = null,
    leadingIconRes: Int? = null,
    showLeadingIcon: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showLeadingIcon) {
                if (leadingIconRes != null) {
                    RowLeadingIcon(leadingIconRes, enabled = true)
                } else {
                    SettingsAutoIconBadge(title, enabled = true)
                }
            }
            RowTitle(title = title, enabled = true, modifier = Modifier.weight(1f))
            if (valueText != null) {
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
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        )
    }
}

@Composable
fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        } else null,
    )
}

@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleMaxLines: Int = Int.MAX_VALUE,
    valueText: String? = null,
    enabled: Boolean = true,
    leadingIconRes: Int? = null,
    showLeadingIcon: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(
                if (onCheckedChange != null) {
                    Modifier.clickable(enabled = enabled, onClick = { onCheckedChange(!checked) })
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showLeadingIcon) {
            if (leadingIconRes != null) {
                RowLeadingIcon(leadingIconRes, enabled)
            } else {
                SettingsAutoIconBadge(title, enabled)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            RowTitle(title = title, enabled = enabled)
            if (subtitle != null) {
                RowSubtitle(text = subtitle, enabled = enabled, maxLines = subtitleMaxLines)
            }
        }
        if (valueText != null) {
            RowValue(text = valueText, enabled = enabled, modifier = Modifier.padding(end = 8.dp))
        }
        SettingsSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SettingsOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
        RadioButton(selected = selected, onClick = null)
    }
}

/**
 * 设置行左彩色图标：圆角方块彩色底 + 白色图标（照原作者版截图），
 * 字号不动。enabled=false 时底色变淡。
 */
@Composable
fun SettingsColorIconBadge(icon: ImageVector, color: Color, enabled: Boolean = true) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) color else color.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
    Spacer(Modifier.width(12.dp))
}

@Composable
internal fun RowLeadingIcon(@DrawableRes iconRes: Int, enabled: Boolean) {
    val palette = listOf(
        Color(0xFF2E7CF6), Color(0xFFE5484D), Color(0xFF0FA3A3),
        Color(0xFF22B573), Color(0xFFF59E0B), Color(0xFFEC4899),
        Color(0xFF8B5CF6), Color(0xFF6366F1),
    )
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                palette[(iconRes and Int.MAX_VALUE) % palette.size]
                    .let { if (enabled) it else it.copy(alpha = 0.35f) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
    Spacer(Modifier.width(12.dp))
}

/** 没传图标的设置行按标题关键词自动配彩色图标，每行都有、颜色照截图口径。 */
@Composable
internal fun SettingsAutoIconBadge(title: String, enabled: Boolean) {
    val (icon, color) = when {
        title.contains("点播") || title.contains("订阅") || title.contains("接口") ->
            Icons.Filled.OndemandVideo to Color(0xFF2E7CF6)
        title.contains("直播") || title.contains("频道") || title.contains("换台") ->
            Icons.Filled.LiveTv to Color(0xFFE5484D)
        title.contains("TMDB", ignoreCase = true) || title.contains("海报") ||
            title.contains("刮削") ->
            Icons.Filled.Movie to Color(0xFF0FA3A3)
        title.contains("Emby", ignoreCase = true) || title.contains("媒体库") ->
            Icons.Filled.Storage to Color(0xFF22B573)
        title.contains("字幕") ->
            Icons.Filled.Subtitles to Color(0xFFEC4899)
        title.contains("音轨") || title.contains("音频") || title.contains("AAC") ->
            Icons.Filled.Audiotrack to Color(0xFFEC4899)
        title.contains("弹幕") ->
            Icons.Filled.ChatBubble to Color(0xFF06B6D4)
        title.contains("播放偏好") || title.contains("偏好") ->
            Icons.Filled.Tune to Color(0xFFF59E0B)
        title.contains("播放") || title.contains("内核") || title.contains("解码") ||
            title.contains("渲染") || title.contains("倍速") || title.contains("缓冲") ->
            Icons.Filled.PlayCircle to Color(0xFF22B573)
        title.contains("主题") || title.contains("外观") || title.contains("颜色") ||
            title.contains("深色") || title.contains("液态玻璃") ->
            Icons.Filled.Palette to Color(0xFF8B5CF6)
        title.contains("首页") || title.contains("栏目") || title.contains("分类") ||
            title.contains("布局") || title.contains("卡片") ->
            Icons.Filled.GridView to Color(0xFFEC4899)
        title.contains("评分") || title.contains("徽章") || title.contains("分级") ->
            Icons.Filled.Star to Color(0xFFF59E0B)
        title.contains("网络") || title.contains("DNS", ignoreCase = true) ||
            title.contains("代理") || title.contains("DoH", ignoreCase = true) ->
            Icons.Filled.Wifi to Color(0xFF0FA3A3)
        title.contains("缓存") || title.contains("存储") || title.contains("清除") ->
            Icons.Filled.Delete to Color(0xFFF97316)
        title.contains("历史") ->
            Icons.Filled.History to Color(0xFF64748B)
        title.contains("搜索") ->
            Icons.Filled.Search to Color(0xFF2E7CF6)
        title.contains("收藏") || title.contains("追剧") ->
            Icons.Filled.Favorite to Color(0xFFE5484D)
        title.contains("导航") || title.contains("图标") || title.contains("控件") ->
            Icons.Filled.Widgets to Color(0xFF6366F1)
        title.contains("组件") || title.contains("Node", ignoreCase = true) ||
            title.contains("Python", ignoreCase = true) ->
            Icons.Filled.Extension to Color(0xFF0E7490)
        title.contains("下载") ->
            Icons.Filled.Download to Color(0xFF22B573)
        title.contains("更新") || title.contains("升级") ->
            Icons.Filled.SystemUpdate to Color(0xFF2E7CF6)
        title.contains("语言") ->
            Icons.Filled.Language to Color(0xFF6366F1)
        title.contains("隐私") || title.contains("无痕") || title.contains("手势") ->
            Icons.Filled.Lock to Color(0xFF64748B)
        title.contains("高级") || title.contains("代码") ->
            Icons.Filled.Code to Color(0xFF6366F1)
        title.contains("关于") || title.contains("版本") ->
            Icons.Filled.Info to Color(0xFF94A3B8)
        title.contains("反馈") || title.contains("联系") ->
            Icons.Filled.ChatBubble to Color(0xFF2E7CF6)
        title.contains("默认") || title.contains("启动") ->
            Icons.Filled.Home to Color(0xFF6366F1)
        title.contains("电影") || title.contains("影视") || title.contains("动漫") ||
            title.contains("综艺") || title.contains("榜单") || title.contains("厂牌") ->
            Icons.Filled.Movie to Color(0xFF8B5CF6)
        else -> Icons.Filled.Settings to Color(0xFF64748B)
    }
    SettingsColorIconBadge(icon = icon, color = color, enabled = enabled)
}

@Composable
private fun RowTitle(title: String, enabled: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        },
        modifier = modifier,
    )
}

@Composable
private fun RowSubtitle(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (enabled) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        },
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(top = 4.dp),
    )
}

@Composable
private fun RowValue(text: String, enabled: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (enabled) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        },
        modifier = modifier,
    )
}

@Composable
fun SettingsTextFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    errorText: String? = null,
    enabled: Boolean = true,
    masked: Boolean = false,
    clearable: Boolean = false,
) {
    var revealed by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    ClearFocusOnImeDismiss(focusManager, focused)
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
        )
        Surface(
            shape = TextFieldShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TextFieldHeight)
                    .padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focused = it.isFocused },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    visualTransformation = if (masked && !revealed) PasswordTransformation else VisualTransformation.None,
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (value.isEmpty() && placeholder != null) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        }
                    },
                )
                if (masked) {
                    TextFieldIcon(
                        imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        enabled = enabled,
                        onClick = { revealed = !revealed },
                    )
                } else if (clearable && value.isNotEmpty()) {
                    TextFieldIcon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.common_clear),
                        enabled = enabled,
                        onClick = { onValueChange("") },
                    )
                }
            }
        }
        if (errorText != null) {
            Text(
                text = errorText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun TextFieldIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(6.dp)
            .size(TextFieldIconSize),
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsTestButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.pressScale(interactionSource),
        enabled = enabled && !loading,
        shapes = PressMorphButtonShapes,
        contentPadding = TestButtonContentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        interactionSource = interactionSource,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(text)
    }
}
