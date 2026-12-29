package com.github.avbox.osc.ui.page

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.util.AppIconState
import java.io.File

/** 应用图标选择页：六个预置图标切换桌面图标 + 自定义图片（应用内显示/桌面快捷方式）。 */
@Composable
fun AppIconScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val currentKey by AppIconState.currentKey.collectAsState()
    val customPath by AppIconState.customPath.collectAsState()

    LaunchedEffect(Unit) { AppIconState.refresh(context) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val ok = AppIconState.saveCustomImage(context, uri)
            Toast.makeText(
                context,
                if (ok) R.string.app_icon_custom_saved else R.string.app_icon_custom_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(R.string.theme_app_icon),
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))

            SettingsGroup(title = stringResource(R.string.theme_app_icon)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AppIconState.options.chunked(3).forEach { rowOptions ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                rowOptions.forEach { option ->
                                    val selected = option.key == (currentKey ?: AppIconState.options.first().key)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.clickable {
                                            AppIconState.switchTo(context, option.key)
                                            Toast.makeText(
                                                context,
                                                R.string.app_icon_switched,
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        },
                                    ) {
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            Image(
                                                painter = painterResource(option.previewRes),
                                                contentDescription = stringResource(option.labelRes),
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .clip(RoundedCornerShape(20.dp))
                                                    .then(
                                                        if (selected) {
                                                            Modifier.border(
                                                                2.dp,
                                                                MaterialTheme.colorScheme.primary,
                                                                RoundedCornerShape(20.dp),
                                                            )
                                                        } else {
                                                            Modifier
                                                        },
                                                    ),
                                            )
                                            if (selected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.primary),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        Icons.Filled.Check,
                                                        contentDescription = stringResource(R.string.app_icon_current),
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(option.labelRes),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (selected) {
                                            Text(
                                                text = stringResource(R.string.app_icon_current),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SettingsGroup(title = stringResource(R.string.app_icon_custom)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_icon_custom_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val custom = customPath
                        if (custom != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = File(custom.substringBefore("?")),
                                    contentDescription = stringResource(R.string.app_icon_custom),
                                    modifier = Modifier
                                        .size(76.dp)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(20.dp)),
                                )
                                Spacer(Modifier.size(16.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        val ok = AppIconState.requestPinShortcut(context)
                                        Toast.makeText(
                                            context,
                                            if (ok) R.string.app_icon_pin_requested else R.string.app_icon_pin_unsupported,
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }) {
                                        Text(stringResource(R.string.app_icon_pin_shortcut))
                                    }
                                    OutlinedButton(onClick = { pickImage.launch("image/*") }) {
                                        Text(stringResource(R.string.app_icon_custom_change))
                                    }
                                    OutlinedButton(onClick = { AppIconState.clearCustomImage(context) }) {
                                        Text(stringResource(R.string.app_icon_custom_clear))
                                    }
                                }
                            }
                        } else {
                            Button(onClick = { pickImage.launch("image/*") }) {
                                Text(stringResource(R.string.app_icon_custom_pick))
                            }
                        }
                        Text(
                            text = stringResource(R.string.app_icon_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
