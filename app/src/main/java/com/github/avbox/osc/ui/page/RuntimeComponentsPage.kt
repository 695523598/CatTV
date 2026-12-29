package com.github.avbox.osc.ui.page

import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.util.NodeComponentManager
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 运行组件管理页（照参考图布置）：逐项显示真实内置情况。
 * 版本与 gradle/libs.versions.toml、pyramid/build.gradle.kts 同步：
 * QuickJS Wrapper 3.2.3、Python 3.10（Chaquopy 插件 17.1.0）、
 * libmpv 1.5.1（io.github.midasvo）、Media3 1.11.1 + FFmpeg 解码器 1.9.0+1。
 * Node.js 确实未内置，如实标「未内置」，不造假。
 * 大小运行时实测：统计 nativeLibraryDir 里对应 .so 合计，
 * 目录为空时回退读 APK 内 lib/<abi>/ 条目大小。
 */
private data class RuntimeComponent(
    val name: String,
    val version: String,
    val descRes: Int,
    val icon: ImageVector,
    val builtIn: Boolean,
    /** native 库文件名包含的关键字（小写匹配），用于实测大小。 */
    val libKeywords: List<String>,
)

private val components = listOf(
    RuntimeComponent(
        name = "Node.js",
        version = "",
        descRes = R.string.runtime_component_node_desc,
        icon = Icons.Filled.Dns,
        builtIn = false,
        libKeywords = listOf("node"),
    ),
    RuntimeComponent(
        name = "QuickJS",
        version = "Wrapper 3.2.3",
        descRes = R.string.runtime_component_quickjs_desc,
        icon = Icons.Filled.Dns,
        builtIn = true,
        libKeywords = listOf("quickjs"),
    ),
    RuntimeComponent(
        name = "Python",
        version = "Python 3.10 · Chaquopy 17.1.0",
        descRes = R.string.runtime_component_python_desc,
        icon = Icons.Filled.Dns,
        builtIn = true,
        libKeywords = listOf("python", "chaquopy"),
    ),
    RuntimeComponent(
        name = "MPV",
        version = "libmpv 1.5.1",
        descRes = R.string.runtime_component_mpv_desc,
        icon = Icons.Filled.Extension,
        builtIn = true,
        libKeywords = listOf("mpv"),
    ),
    RuntimeComponent(
        name = "FFmpeg",
        version = "Media3 1.11.1 · FFmpeg 解码器 1.9.0+1",
        descRes = R.string.runtime_component_ffmpeg_desc,
        icon = Icons.Filled.Extension,
        builtIn = true,
        libKeywords = listOf("ffmpeg"),
    ),
)

@Composable
fun RuntimeComponentsScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val sizes by produceState<Map<String, Long>>(initialValue = emptyMap(), context) {
        value = withContext(Dispatchers.IO) { measureNativeLibSizes(context) }
    }
    val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: ""

    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(R.string.settings_entry_runtime_components),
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))

            components.forEach { component ->
                if (component.name == "Node.js") {
                    NodeComponentCard()
                } else {
                    ComponentCard(component, sizes[component.name])
                }
            }

            Text(
                text = stringResource(R.string.runtime_components_footer, abi),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun ComponentCard(component: RuntimeComponent, sizeBytes: Long?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF141414))
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = component.icon,
                contentDescription = null,
                tint = Color.White,
            )
            Text(
                text = component.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (component.builtIn) Color(0xFF6B4A3A) else Color(0xFF3A3A3A))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(
                        if (component.builtIn) R.string.runtime_component_builtin
                        else R.string.runtime_component_not_builtin,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (component.builtIn) Color(0xFFF3D9C8) else Color(0xFFBDBDBD),
                )
            }
        }
        if (component.builtIn) {
            Text(
                text = listOf(component.version, formatSize(sizeBytes))
                    .filter { it.isNotEmpty() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFE8E8E8),
            )
        }
        Text(
            text = stringResource(component.descRes),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFCFCFCF),
        )
    }
}

/** Node.js 卡片：未内置，可自主下载安装（预置包或自定义 URL），可卸载。 */
@Composable
private fun NodeComponentCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf(NodeComponentManager.installedInfo(context)) }
    var progress by remember { mutableStateOf<NodeComponentManager.Progress?>(null) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var customUrl by remember { mutableStateOf("") }
    val busy = progress is NodeComponentManager.Progress.Downloading ||
        progress is NodeComponentManager.Progress.Verifying ||
        progress is NodeComponentManager.Progress.Extracting

    fun startInstall(url: String?) {
        if (busy) return
        scope.launch(Dispatchers.IO) {
            NodeComponentManager.install(context, url) { p ->
                scope.launch(Dispatchers.Main) {
                    progress = p
                    if (p is NodeComponentManager.Progress.Done) installed = p.info
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xFF141414))
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = Icons.Filled.Dns, contentDescription = null, tint = Color.White)
            Text(
                text = "Node.js",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(start = 12.dp).weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (installed != null) Color(0xFF2E5B3A) else Color(0xFF3A3A3A))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(
                        if (installed != null) R.string.runtime_component_installed
                        else R.string.runtime_component_not_builtin,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (installed != null) Color(0xFFD8F3DC) else Color(0xFFBDBDBD),
                )
            }
        }
        installed?.let { info ->
            Text(
                text = "v${info.version} · ${formatSize(info.sizeBytes)}",
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFFE8E8E8),
            )
        }
        Text(
            text = stringResource(
                if (installed != null) R.string.runtime_component_node_installed_desc
                else R.string.runtime_component_node_desc,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFCFCFCF),
        )
        when (val p = progress) {
            is NodeComponentManager.Progress.Downloading -> {
                if (p.total > 0) {
                    LinearProgressIndicator(
                        progress = { (p.done.toFloat() / p.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(
                            R.string.runtime_component_downloading,
                            formatSize(p.done), formatSize(p.total),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCFCFCF),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            is NodeComponentManager.Progress.Verifying -> Text(
                text = stringResource(R.string.runtime_component_verifying),
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFCFCFCF),
            )
            is NodeComponentManager.Progress.Extracting -> Text(
                text = stringResource(R.string.runtime_component_extracting),
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFCFCFCF),
            )
            is NodeComponentManager.Progress.Failed -> Text(
                text = p.message,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFB4A2),
            )
            else -> Unit
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (installed == null) {
                Button(onClick = { startInstall(null) }, enabled = !busy) {
                    Text(stringResource(R.string.runtime_component_download_install))
                }
                OutlinedButton(onClick = { showCustomDialog = true }, enabled = !busy) {
                    Text(stringResource(R.string.runtime_component_custom_url))
                }
            } else {
                OutlinedButton(
                    onClick = {
                        NodeComponentManager.uninstall(context)
                        installed = null
                        progress = null
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.runtime_component_uninstall))
                }
            }
        }
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text(stringResource(R.string.runtime_component_custom_url)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.runtime_component_custom_url_hint))
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it },
                        singleLine = true,
                        placeholder = { Text("https://…/nodejs-mobile-android.zip") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCustomDialog = false
                        startInstall(customUrl)
                    },
                    enabled = customUrl.isNotBlank(),
                ) { Text(stringResource(R.string.runtime_component_download_install)) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

private fun formatSize(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return ""
    val mb = bytes / 1024.0 / 1024.0
    return if (mb >= 0.1) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}

/** 实测各组件 native 库大小：先 nativeLibraryDir，空则读 APK 内 lib 条目。 */
private fun measureNativeLibSizes(context: Context): Map<String, Long> {
    val libSizes = mutableMapOf<String, Long>()
    runCatching {
        val dir = File(context.applicationInfo.nativeLibraryDir)
        dir.listFiles()?.forEach { file ->
            if (file.isFile) libSizes[file.name.lowercase()] = file.length()
        }
    }
    if (libSizes.isEmpty()) {
        runCatching {
            ZipFile(context.applicationInfo.sourceDir).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name
                    if (name.startsWith("lib/") && name.endsWith(".so")) {
                        libSizes[name.substringAfterLast('/').lowercase()] = entry.size
                    }
                }
            }
        }
    }
    return components.associate { component ->
        component.name to libSizes.entries
            .filter { (fileName, _) -> component.libKeywords.any { it in fileName } }
            .sumOf { it.value }
    }
}
