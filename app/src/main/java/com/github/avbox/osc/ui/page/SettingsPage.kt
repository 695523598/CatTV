@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui.page

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.OndemandVideo
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.R
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.HomeDisplaySettingsActivity
import com.github.avbox.osc.ui.RatingBadgesSettingsActivity
import com.github.avbox.osc.ui.SubtitleAudioSettingsActivity
import com.github.avbox.osc.ui.PlaySettingsActivity
import com.github.avbox.osc.ui.PreferenceSettingsActivity
import com.github.avbox.osc.ui.RuntimeComponentsActivity
import com.github.avbox.osc.ui.ThemeSettingsActivity
import com.github.avbox.osc.ui.components.AVBoxAlertDialog
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.settings.UiSettingsState
import coil3.compose.AsyncImage
import com.github.avbox.osc.util.AppIconState
import com.github.avbox.osc.util.DefaultConfig
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.util.SpiderStorageNotice
import com.github.avbox.osc.api.TmdbPoster
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CACHE_SIZE_REFRESH_MIN_INTERVAL_MS = 60_000L

data class SettingsState(
    val cacheSizeText: String = "",
)

class SettingsViewModel : ViewModel() {
    private var cacheSizeText: String = ""
    private var cacheSizeRefreshedAt = 0L

    private val _state = mutableStateOf(loadState())

    init {
        refresh()
    }

    val state: androidx.compose.runtime.State<SettingsState> = _state

    fun refresh() {
        UiSettingsState.reload()
        _state.value = loadState()
        refreshCacheSize()
    }

    fun refreshState() {
        UiSettingsState.reload()
        _state.value = loadState()
    }

    fun refreshCacheSize() {
        cacheSizeRefreshedAt = SystemClock.elapsedRealtime()
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) { cacheSizeText() }
            applyCacheSizeText(text)
        }
    }

    fun refreshCacheSizeIfStale() {
        if (SystemClock.elapsedRealtime() - cacheSizeRefreshedAt < CACHE_SIZE_REFRESH_MIN_INTERVAL_MS) return
        refreshCacheSize()
    }

    fun clearCache(onCleared: () -> Unit = {}) {
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                FileUtils.clearCache()
                TmdbPoster.clearCachedPosters()
                cacheSizeText()
            }
            applyCacheSizeText(text)
            onCleared()
        }
    }

    private fun cacheSizeText(): String =
        FileUtils.formatCacheSize(FileUtils.cacheSize())

    private fun applyCacheSizeText(text: String) {
        if (text != cacheSizeText) {
            cacheSizeText = text
            _state.value = _state.value.copy(cacheSizeText = text)
        }
    }

    private fun loadState(): SettingsState = SettingsState(
        cacheSizeText = cacheSizeText,
    )
}

@Composable
fun SettingsPage(
    vm: SettingsViewModel = viewModel(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    val state by vm.state
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshState()
        vm.refreshCacheSizeIfStale()
    }
    val context = LocalContext.current
    val versionName = remember { DefaultConfig.appVersionName(context) ?: "" }
    var aboutSheet by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var posterStyle by remember {
        mutableStateOf(TmdbPosterStyle.of(KV.get(KVKeys.TMDB_POSTER_STYLE, 0)))
    }

    // 设置项清单：标题 + 搜索关键词 + 彩色图标 + 行内容，搜索框按标题/关键词真过滤。
    val groups: List<Pair<Int, List<SettingsEntry>>> = listOf(
        R.string.settings_group_resources to listOf(
            entry(R.string.settings_entry_vod, "点播 配置 接口 源 订阅 vod", Icons.Filled.OndemandVideo, Color(0xFF2E7CF6)) {
                ColorSettingsRow(it) { ConfigManageActivity.start(context, "Vod") }
            },
            entry(R.string.settings_entry_live, "直播 频道 live", Icons.Filled.LiveTv, Color(0xFFE5484D)) {
                ColorSettingsRow(it) { ConfigManageActivity.start(context, "Live") }
            },
            entry(R.string.settings_entry_tmdb, "tmdb 海报 刮削 评分 mdblist", Icons.Filled.Movie, Color(0xFF0FA3A3)) {
                ColorSettingsRow(it) { ConfigManageActivity.start(context, "Tmdb") }
            },
            entry(R.string.tmdb_poster_style, "海报展示样式 随机 固定 轮播 tmdb", Icons.Filled.Movie, Color(0xFF0FA3A3)) {
                SettingsOptionMenuRow(
                    title = stringResource(R.string.tmdb_poster_style),
                    valueText = stringResource(posterStyle.labelRes()),
                    options = TmdbPosterStyle.entries.map { stringResource(it.labelRes()) },
                    selectedIndex = posterStyle.ordinal,
                    onSelect = { index ->
                        val style = TmdbPosterStyle.of(index)
                        posterStyle = style
                        KV.put(KVKeys.TMDB_POSTER_STYLE, style.ordinal)
                        TmdbPoster.notifyConfigChanged()
                    },
                )
            },
        ),
        R.string.settings_group_playback to listOf(
            entry(R.string.settings_entry_player, "播放器 内核 media3 mpv 解码 渲染 anime4k", Icons.Filled.PlayCircle, Color(0xFF22B573)) {
                ColorSettingsRow(it) { PlaySettingsActivity.start(context) }
            },
            entry(R.string.settings_entry_play_preference, "播放偏好 偏好 弹幕 倍速 缓冲 换线", Icons.Filled.Tune, Color(0xFFF59E0B)) {
                ColorSettingsRow(it) { PreferenceSettingsActivity.start(context) }
            },
            entry(R.string.settings_entry_subtitle_audio, "字幕 音轨 字幕位置 偏移 字号 颜色 描边 延迟 aac", Icons.Filled.Subtitles, Color(0xFFEC4899)) {
                // 独立页面：字幕画面调节只在设置里调，播放页只选轨道
                ColorSettingsRow(it) { SubtitleAudioSettingsActivity.start(context) }
            },
        ),
        R.string.settings_group_personal to listOf(
            entry(R.string.settings_entry_theme, "外观 主题 颜色 深色 浅色", Icons.Filled.Palette, Color(0xFF8B5CF6)) {
                ColorSettingsRow(it) { ThemeSettingsActivity.start(context) }
            },
            entry(R.string.settings_home_display, "首页 展示 海报 卡片 分类 评分图标 氛围 艺术字", Icons.Filled.GridView, Color(0xFFEC4899)) {
                ColorSettingsRow(it) { HomeDisplaySettingsActivity.start(context) }
            },
            entry(R.string.settings_entry_badges, "分级 徽章 评分 图标 大小 排序", Icons.Filled.Star, Color(0xFFF59E0B)) {
                // 独立页面直达，不再跳首页与展示页靠滚动定位（落点不稳定）
                ColorSettingsRow(it) { RatingBadgesSettingsActivity.start(context) }
            },
        ),
        R.string.settings_group_system to listOf(
            entry(R.string.settings_entry_network, "网络 doh dns 代理", Icons.Filled.Wifi, Color(0xFF0FA3A3)) {
                val uiConfig = UiSettingsState.config
                SettingsOptionMenuRow(
                    title = stringResource(it.titleRes),
                    iconRes = null,
                    valueText = if (uiConfig.dohIndex == 0) stringResource(R.string.common_off)
                    else HttpClients.dnsHttpsList.getOrNull(uiConfig.dohIndex)
                        ?: stringResource(R.string.common_off),
                    options = HttpClients.dnsHttpsList.mapIndexed { index, name ->
                        if (index == 0) context.getString(R.string.common_off) else name
                    },
                    selectedIndex = uiConfig.dohIndex,
                    onSelect = { idx -> UiSettingsState.dohIndex = idx },
                )
            },
            entry(R.string.settings_entry_storage, "存储 缓存 清除 空间", Icons.Filled.Delete, Color(0xFFF97316)) {
                var showClearCacheDialog by rememberSaveable { mutableStateOf(false) }
                ColorSettingsRow(it, valueText = state.cacheSizeText) { showClearCacheDialog = true }
                if (showClearCacheDialog) {
                    val dismissThen = LocalSheetDismissThen.current
                    AVBoxAlertDialog(
                        onDismissRequest = { showClearCacheDialog = false },
                        title = { Text(stringResource(R.string.settings_clear_cache)) },
                        text = { Text(stringResource(R.string.settings_clear_cache_confirm_text)) },
                        dismissButton = {
                            TextButton(onClick = { showClearCacheDialog = false }) {
                                Text(stringResource(R.string.common_cancel))
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                showClearCacheDialog = false
                                dismissThen {
                                    vm.clearCache {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.toast_cache_cleared),
                                            Toast.LENGTH_LONG,
                                        ).show()
                                    }
                                }
                            }) {
                                Text(stringResource(R.string.common_confirm))
                            }
                        },
                    )
                }
            },
            entry(R.string.settings_default_page, "默认 启动页 首页 点播 直播", Icons.Filled.Home, Color(0xFF6366F1)) {
                val uiConfig = UiSettingsState.config
                SettingsOptionMenuRow(
                    title = stringResource(it.titleRes),
                    iconRes = null,
                    valueText = stringResource(if (uiConfig.defaultLoadLive) R.string.common_live else R.string.common_vod),
                    options = listOf(
                        stringResource(R.string.common_vod),
                        stringResource(R.string.common_live),
                    ),
                    selectedIndex = if (uiConfig.defaultLoadLive) 1 else 0,
                    onSelect = { idx ->
                        UiSettingsState.defaultLoadLive = idx == 1
                        HomeSettings.defaultStartPage = if (idx == 1) {
                            HomeSettings.DefaultStartPage.Live
                        } else {
                            HomeSettings.DefaultStartPage.Vod
                        }
                    },
                )
            },
            entry(R.string.settings_history_limit, "历史 记录 上限 条数", Icons.Filled.History, Color(0xFF64748B)) {
                SettingsOptionMenuRow(
                    title = stringResource(it.titleRes),
                    iconRes = null,
                    valueText = stringResource(
                        R.string.settings_history_limit_value,
                        HistoryHelper.getHisNum(SearchSettingsState.config.historyNumIndex),
                    ),
                    // 显示顺序 10/30/50/100 条，对应存储 index 3/0/1/2
                    options = listOf(3, 0, 1, 2).map { i ->
                        stringResource(R.string.settings_history_limit_value, HistoryHelper.getHisNum(i))
                    },
                    selectedIndex = listOf(3, 0, 1, 2)
                        .indexOf(SearchSettingsState.config.historyNumIndex)
                        .coerceAtLeast(0),
                    onSelect = { idx ->
                        SearchSettingsState.historyNumIndex = listOf(3, 0, 1, 2)[idx]
                    },
                )
            },
            entry(R.string.settings_entry_advanced, "高级 偏好 隐私 无痕 手势 语言", Icons.Filled.Code, Color(0xFF6366F1)) {
                ColorSettingsRow(it) { PreferenceSettingsActivity.start(context) }
            },
            entry(R.string.settings_entry_runtime_components, "运行 组件 node quickjs python mpv ffmpeg 内核", Icons.Filled.Extension, Color(0xFF0E7490)) {
                ColorSettingsRow(it) { RuntimeComponentsActivity.start(context) }
            },
            entry(R.string.settings_entry_feedback, "联系 反馈 问题 github", Icons.Filled.ChatBubble, Color(0xFF2E7CF6)) {
                ColorSettingsRow(it) { openExternalUrl(context, GITHUB_REPO_URL) }
            },
            entry(R.string.settings_entry_update, "更新 版本 升级 github 发行版", Icons.Filled.SystemUpdate, Color(0xFF2E7CF6)) {
                ColorSettingsRow(it, valueText = versionName) {
                    openExternalUrl(context, GITHUB_RELEASES_URL)
                }
            },
            entry(R.string.settings_entry_about_cattv, "关于 版本 cattv", Icons.Filled.Info, Color(0xFF94A3B8)) {
                ColorSettingsRow(it, valueText = versionName) { aboutSheet = true }
            },
        ),
    )

    val q = query.trim().lowercase()
    val visibleGroups = groups.map { (titleRes, entries) ->
        titleRes to entries.filter { e ->
            q.isEmpty() ||
                context.getString(e.titleRes).lowercase().contains(q) ||
                e.keywords.lowercase().contains(q)
        }
    }.filter { it.second.isNotEmpty() }

    AppTopBarScaffold(
        topBarStartInset = navStart,
        titleContent = {
            Text(
                text = stringResource(R.string.tab_mine),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(start = navStart, bottom = 8.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))

            // 顶部：CatTV + 版本号（照参考视频）
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 应用内图标：自定义图片优先，其次当前预置图标
                val iconKey by AppIconState.currentKey.collectAsState()
                val customIcon by AppIconState.customPath.collectAsState()
                LaunchedEffect(Unit) { AppIconState.refresh(context) }
                val custom = customIcon
                if (custom != null) {
                    AsyncImage(
                        model = java.io.File(custom.substringBefore("?")),
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                } else {
                    Image(
                        painter = painterResource(AppIconState.option(iconKey).previewRes),
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "CatTV",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (versionName.isNotEmpty()) {
                        Text(
                            text = versionName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // 搜索设置：输入即过滤下面的设置项
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                shape = RoundedCornerShape(28.dp),
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    }
                } else {
                    null
                },
            )

            if (visibleGroups.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_search_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }

            visibleGroups.forEach { (titleRes, entries) ->
                SettingsGroup(title = stringResource(titleRes)) {
                    entries.forEachIndexed { index, e ->
                        val position = when {
                            entries.size == 1 -> SettingsCardPosition.SINGLE
                            index == 0 -> SettingsCardPosition.FIRST
                            index == entries.lastIndex -> SettingsCardPosition.LAST
                            else -> SettingsCardPosition.MIDDLE
                        }
                        SettingsCard(position) { e.content(e) }
                    }
                }
            }
        }
    }

    if (aboutSheet) {
        AboutSheet(versionName = versionName, onDismiss = { aboutSheet = false })
    }
}

private class SettingsEntry(
    val titleRes: Int,
    val keywords: String,
    val icon: ImageVector,
    val color: Color,
    val content: @Composable (SettingsEntry) -> Unit,
)

private fun entry(
    titleRes: Int,
    keywords: String,
    icon: ImageVector,
    color: Color,
    content: @Composable (SettingsEntry) -> Unit,
) = SettingsEntry(titleRes, keywords, icon, color, content)

@Composable
private fun ColorSettingsRow(
    e: SettingsEntry,
    valueText: String? = null,
    onClick: () -> Unit,
) {
    SettingsRow(
        title = stringResource(e.titleRes),
        valueText = valueText,
        onClick = onClick,
    )
}

@Composable
private fun AboutSheet(versionName: String, onDismiss: () -> Unit) {
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.settings_about),
        modifier = Modifier.fillMaxHeight(AboutSheetHeightFraction),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            if (versionName.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.settings_about_version, versionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.settings_about_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private const val AboutSheetHeightFraction = 0.6f

private const val GITHUB_REPO_URL = "https://github.com/695523598/CatTV/issues"

private const val GITHUB_RELEASES_URL = "https://github.com/695523598/CatTV/releases"

private fun openExternalUrl(context: Context, url: String) {
    try {
        SpiderStorageNotice.suppress()
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        Toast.makeText(context, context.getString(R.string.toast_no_app_for_link), Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun TextEditDialog(
    title: String,
    initialText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initialText) }
    AVBoxAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.dialog_api_url_hint)) },
            )
        },
        confirmButton = {
            val dismissThen = LocalSheetDismissThen.current
            TextButton(onClick = { dismissThen { onConfirm(text.trim()) } }) {
                Text(stringResource(R.string.common_confirm))
            }
        },
    )
}
