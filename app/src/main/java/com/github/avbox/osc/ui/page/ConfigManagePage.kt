package com.github.avbox.osc.ui.page

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.R
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.components.AVBoxAlertDialog
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.SettingsOptionRow
import com.github.avbox.osc.ui.components.SettingsSwitch
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.components.glassSurface
import com.github.avbox.osc.ui.theme.cardContainer
import com.github.avbox.osc.util.HistoryHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

private fun badgeText(name: String, url: String, emptyText: String): String = when {
    name.isNotEmpty() -> name
    url.isEmpty() -> emptyText
    else -> url.substringAfter("://").substringBefore('/').ifEmpty { url }
}

enum class SourceCategory { All, TvBox, Py, Js, Cat }

internal fun sourceCategory(item: SubscribeSource): SourceCategory {
    val name = item.name.lowercase()
    val url = item.url.lowercase().substringBefore('?').substringBefore(';')
    return when {
        name.startsWith("py合集") -> SourceCategory.Py
        name.startsWith("js合集") -> SourceCategory.Js
        url.endsWith(".py") || name.endsWith(".py") || "/py/" in url ||
            name.startsWith("py_") || "/spider_" in url -> SourceCategory.Py
        url.endsWith(".js") || name.endsWith("js") || "/js/" in url ||
            name.startsWith("js_") -> SourceCategory.Js
        "猫源" in item.name || "catvod" in url || "/cat/" in url -> SourceCategory.Cat
        else -> SourceCategory.TvBox
    }
}

private suspend fun measureLatency(url: String): Long? = withContext(Dispatchers.IO) {
    if (!url.startsWith("http")) return@withContext null
    val start = System.currentTimeMillis()
    var conn: HttpURLConnection? = null
    try {
        conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0")
        }
        conn.responseCode
        System.currentTimeMillis() - start
    } catch (e: Exception) {
        null
    } finally {
        conn?.disconnect()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConfigManageScreen(onNavigateBack: () -> Unit, initialMode: String? = null) {
    val context = LocalContext.current
    val vm: ConfigManageViewModel = viewModel(factory = ConfigManageViewModel.defaultFactory())
    var mode by rememberSaveable { mutableStateOf(runCatching { ConfigMode.valueOf(initialMode ?: "") }.getOrDefault(ConfigMode.Vod)) }
    var addDialogOpen by remember { mutableStateOf(false) }
    var customSheetOpen by remember { mutableStateOf(false) }
    var repoSheetOpen by remember { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf(SourceCategory.All) }
    var sortMode by rememberSaveable { mutableStateOf(0) } // 0默认 1名称 2延迟
    val latencies = remember { mutableStateMapOf<String, Long?>() }
    val measuring = remember { mutableStateMapOf<String, Boolean>() }
    val scope = rememberCoroutineScope()
    val vodItems by vm.vodItems.collectAsState()
    val liveItems by vm.liveItems.collectAsState()
    val activeUrl by vm.activeUrl.collectAsState()
    val liveActiveUrl by vm.liveActiveUrl.collectAsState()
    val liveFollow by vm.liveFollow.collectAsState()
    val disabledUrls by vm.disabledUrls.collectAsState()
    val pendingSwitch by vm.pendingSwitch.collectAsState()
    val selected by vm.selected.collectAsState()
    val manageMode by vm.manageMode.collectAsState()
    val editTarget by vm.editTarget.collectAsState()
    val toastEvent by vm.toastEvent.collectAsState()
    val sourceSets by vm.sourceSets.collectAsState()
    val activeSetId by vm.activeSetId.collectAsState()
    val setDisabledUrls by vm.setDisabledUrls.collectAsState()
    val tmdbState by vm.tmdbState().collectAsState()
    val tmdbTesting by vm.tmdbTesting().collectAsState()

    val isVod = mode == ConfigMode.Vod
    val isTmdb = mode == ConfigMode.Tmdb
    val currentItems = if (isVod) vodItems else liveItems

    LaunchedEffect(toastEvent) {
        toastEvent?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            vm.clearToast()
        }
    }

    LaunchedEffect(mode) {
        vm.onModeChanged()
        repoSheetOpen = false
    }

    BackHandler(enabled = manageMode) { vm.exitManageMode() }

    val canSwitchRepo = !isTmdb && if (isVod) {
        HistoryHelper.isApiLineUrl(activeUrl)
    } else {
        ApiConfig.get().isLiveApiLineMode() && HistoryHelper.isLiveApiLineUrl(liveActiveUrl)
    }

    val repoEntries = if (isVod) HistoryHelper.getApiLines() else HistoryHelper.liveApiLines()

    val repoActiveUrl = if (isVod) activeUrl else liveActiveUrl

    val focusManager = LocalFocusManager.current

    val noSourceText = stringResource(R.string.config_no_source)
    val vodBadge = remember(vodItems, activeUrl, noSourceText) {
        badgeText(
            vodItems.firstOrNull { parseSubscribe(it).url == activeUrl }?.let { parseSubscribe(it).name }.orEmpty(),
            activeUrl,
            noSourceText,
        )
    }
    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(
                    when (mode) {
                        ConfigMode.Vod -> R.string.common_vod
                        ConfigMode.Live -> R.string.common_live
                        ConfigMode.Tmdb -> R.string.common_tmdb
                    },
                ),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(
                R.drawable.ic_arrow_left,
                stringResource(R.string.common_back),
                onClick = { if (manageMode) vm.exitManageMode() else onNavigateBack() },
            )
        },
        actions = {
            AnimatedContent(
                targetState = manageMode && currentItems.isNotEmpty() && !isTmdb,
                transitionSpec = {
                    (fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMedium)) +
                        scaleIn(initialScale = 0.8f, animationSpec = spring(stiffness = Spring.StiffnessMedium)))
                        .togetherWith(fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium)))
                },
                label = "configTopAction",
            ) { managing ->
                if (managing) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ManageActionIcon(
                            iconRes = R.drawable.ic_edit,
                            contentDescription = stringResource(R.string.common_edit),
                            enabled = selected.size == 1,
                            onClick = { vm.openEdit(selected.firstOrNull()?.let { parseSubscribe(it) }) },
                        )
                        ManageActionIcon(
                            iconRes = R.drawable.ic_delete,
                            contentDescription = stringResource(R.string.common_delete),
                            enabled = selected.isNotEmpty(),
                            onClick = {
                                vm.deleteSelected(
                                    if (isVod) SubscribeMode.Vod else SubscribeMode.Live,
                                )
                            },
                        )
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isTmdb) {
                            if (currentItems.isNotEmpty()) {
                                TopBarActionBox(
                                    iconRes = R.drawable.ic_episode_grid_all,
                                    contentDescription = stringResource(R.string.config_manage_sources),
                                    onClick = { vm.enterManageMode() },
                                )
                            }
                            if (canSwitchRepo) {
                                TopBarActionBox(
                                    iconRes = R.drawable.ic_switch_repo,
                                    contentDescription = stringResource(R.string.config_switch_repo),
                                    onClick = { repoSheetOpen = true },
                                )
                            }
                            TopBarActionBox(
                                iconRes = R.drawable.ic_subscribe_add,
                                contentDescription = if (isVod) {
                                    stringResource(R.string.config_add_subscribe)
                                } else {
                                    stringResource(R.string.config_add_live_source)
                                },
                                onClick = { addDialogOpen = true },
                            )
                        }
                    }
                }
            }
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                },
        ) {
            if (isVod) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = topPad + 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(28.dp))
                            .clickable { customSheetOpen = true },
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = stringResource(R.string.config_custom_source_py_js),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(vertical = 16.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(28.dp)).clickable {
                            (context as? ConfigManageActivity)?.launchLocalConfig { pickedName, pickedApi ->
                                vm.addLocalSource(pickedName, pickedApi)
                            }
                        },
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = stringResource(R.string.config_import_py),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.config_interface_count, vodItems.size),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(
                            when (sortMode) {
                                1 -> R.string.config_sort_name
                                2 -> R.string.config_sort_latency
                                else -> R.string.config_sort_default
                            },
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp))
                            .clickable { sortMode = (sortMode + 1) % 3 }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(
                        SourceCategory.All to R.string.config_cat_all,
                        SourceCategory.TvBox to R.string.config_cat_tvbox,
                        SourceCategory.Py to R.string.config_cat_py,
                        SourceCategory.Js to R.string.config_cat_js,
                        SourceCategory.Cat to R.string.config_cat_cat,
                    ).forEach { (cat, labelRes) ->
                        val selectedCat = category == cat
                        Surface(
                            modifier = Modifier.clip(RoundedCornerShape(28.dp))
                                .clickable { category = cat },
                            shape = RoundedCornerShape(28.dp),
                            color = if (selectedCat) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceBright,
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                color = if (selectedCat) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(horizontal = 30.dp, vertical = 14.dp),
                            )
                        }
                    }
                }
            }
            if (!isVod) Spacer(Modifier.height(topPad + 8.dp))
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val toRight = targetState.ordinal > initialState.ordinal
                    (
                        slideInHorizontally(spring(stiffness = Spring.StiffnessMedium)) { full ->
                            if (toRight) full / 4 else -full / 4
                        } + fadeIn(spring(stiffness = Spring.StiffnessMedium))
                        ).togetherWith(
                        slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { full ->
                            if (toRight) -full / 4 else full / 4
                        } + fadeOut(spring(stiffness = Spring.StiffnessMedium))
                    )
                },
                label = "configSegment",
            ) { m ->
                val vodMode = m == ConfigMode.Vod
                val configItems = if (vodMode) vodItems else liveItems
                if (m == ConfigMode.Tmdb) {
                    ConfigTmdbScreen(
                        state = tmdbState,
                        actions = remember(vm) { vm.tmdbActions() },
                        testing = tmdbTesting,
                    )
                } else if (configItems.isEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!vodMode) {
                            FollowVodCard(
                                checked = liveFollow,
                                subtitle = if (activeUrl.isEmpty()) {
                                    stringResource(R.string.config_no_vod_source)
                                } else {
                                    stringResource(R.string.config_current_vod_source, vodBadge)
                                },
                                onFollow = { vm.followLiveNow() },
                                onUnfollow = { vm.unfollowLive() },
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp),
                            )
                        }
                        LoadStateBox(
                            state = LoadState.Empty,
                            emptyText = stringResource(
                                if (vodMode) R.string.config_empty_subscribe
                                else R.string.config_empty_live_source
                            ),
                            errorText = "",
                            retryText = "",
                            emptyIconRes = R.drawable.ic_empty_record,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                } else {
                    val ordered = remember(configItems, activeUrl, liveActiveUrl, liveFollow, vodMode, category, sortMode, latencies.toMap()) {
                        val hasCombined = vodMode && configItems.any {
                            val parsed = parseSubscribe(it)
                            "合集" in parsed.name && "combined_" in parsed.url
                        }
                        val visibleItems = if (hasCombined) {
                            // 合集已生成：单独 PY/JS 线路在任何分类都不再一个个列，
                            // 只留合集一个源，线路去自定义站源里编辑。
                            configItems.filter {
                                val parsed = parseSubscribe(it)
                                "combined_" in parsed.url ||
                                    (sourceCategory(parsed) != SourceCategory.Py &&
                                        sourceCategory(parsed) != SourceCategory.Js)
                            }
                        } else configItems
                        val filtered = if (vodMode && category != SourceCategory.All) {
                            visibleItems.filter { sourceCategory(parseSubscribe(it)) == category }
                        } else if (vodMode && visibleItems.any {
                                val parsed = parseSubscribe(it)
                                "合集" in parsed.name && "combined_" in parsed.url
                            }
                        ) {
                            // 已有合集站源时，全部列表只留合集一个入口，
                            // 单独的 PY/JS 线路收进自定义站源里管理。
                            visibleItems.filter {
                                val cat = sourceCategory(parseSubscribe(it))
                                cat != SourceCategory.Py && cat != SourceCategory.Js ||
                                    "combined_" in parseSubscribe(it).url
                            }
                        } else {
                            visibleItems
                        }
                        when {
                            vodMode && sortMode == 1 -> filtered.sortedBy { parseSubscribe(it).name.lowercase() }
                            vodMode && sortMode == 2 -> filtered.sortedBy {
                                latencies[parseSubscribe(it).url] ?: Long.MAX_VALUE
                            }
                            else -> filtered.sortedByDescending {
                                val url = parseSubscribe(it).url
                                if (vodMode) url == activeUrl else !liveFollow && url == liveActiveUrl
                            }
                        }
                    }
                    LazyColumn(
                        state = rememberLazyListState(),
                        modifier = Modifier
                            .fillMaxSize()
                            .clearFocusOnDrag(focusManager),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 24.dp,
                            bottom = 8.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (!vodMode) {
                            item(key = "Live#follow") {
                                FollowVodCard(
                                    checked = liveFollow,
                                    subtitle = if (activeUrl.isEmpty()) {
                                        stringResource(R.string.config_no_vod_source)
                                    } else {
                                        stringResource(R.string.config_current_vod_source, vodBadge)
                                    },
                                    onFollow = { vm.followLiveNow() },
                                onUnfollow = { vm.unfollowLive() },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                        if (ordered.isEmpty()) {
                            item(key = "emptyFilter") {
                                Text(
                                    text = stringResource(R.string.config_empty_subscribe),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 32.dp),
                                )
                            }
                        }
                        items(ordered, key = { "${m.name}#$it" }) { value ->
                            val item = parseSubscribe(value)
                            val inUse = if (vodMode) {
                                item.url == activeUrl || HistoryHelper.isApiLineSourceOf(item.url, activeUrl)
                            } else {
                                !liveFollow && (
                                    item.url == liveActiveUrl ||
                                        HistoryHelper.isLiveApiLineSourceOf(item.url, liveActiveUrl)
                                    )
                            }
                            SubscribeCard(
                                modifier = Modifier.animateItem(),
                                item = item,
                                latencyMs = latencies[item.url],
                                measuring = measuring[item.url] == true,
                                siteCount = if (vodMode && inUse) {
                                    runCatching { ApiConfig.get().getSourceBeanList().size }.getOrNull()
                                } else {
                                    null
                                },
                                onMeasure = {
                                    if (measuring[item.url] != true) {
                                        measuring[item.url] = true
                                        scope.launch {
                                            latencies[item.url] = measureLatency(item.url)
                                            measuring[item.url] = false
                                        }
                                    }
                                },
                                active = inUse,
                                disabled = item.url in disabledUrls,
                                manageMode = manageMode,
                                selected = value in selected,
                                onClick = {
                                    if (manageMode) {
                                        vm.toggleSelected(value)
                                    } else {
                                        vm.requestSwitch(item, vodMode)
                                    }
                                },
                                onLongClick = {
                                    vm.longPressSelect(value)
                                },
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        vm.requestSwitch(item, vodMode)
                                    } else if (!vodMode) {
                                        vm.followLiveNow()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (customSheetOpen) {
        CustomSourceSheet(
            vm = vm,
            items = vodItems,
            sourceSets = sourceSets,
            activeSetId = activeSetId,
            setDisabledUrls = setDisabledUrls,
            onDismiss = { customSheetOpen = false },
            onEditItem = { vm.openEdit(it) },
            onPickFiles = { onResult, onDone ->
                (context as? ConfigManageActivity)?.launchBatchLocalConfig(onResult, onDone)
                    ?: onDone()
            },
        )
    }

    val editing = editTarget
    if (addDialogOpen || editing != null) {
        AddSubscribeDialog(
            title = if (editing != null) {
                if (isVod) stringResource(R.string.config_edit_subscribe) else stringResource(R.string.config_edit_live_source)
            } else {
                if (isVod) stringResource(R.string.config_add_subscribe) else stringResource(R.string.config_add_live_source)
            },
            urlSupportingText = if (isVod) "" else stringResource(R.string.config_live_source_hint),
            initialName = editing?.name.orEmpty(),
            initialUrl = editing?.url.orEmpty(),
            onDismiss = {
                addDialogOpen = false
                vm.closeEdit()
            },
            onSave = { name, url ->
                if (editing != null) vm.commitEdit(isVod, editing, name, url) else vm.commitAdd(isVod, name, url)
                addDialogOpen = false
            },
            onPickFile = { onPicked ->
                (context as? ConfigManageActivity)?.launchLocalConfig { pickedName, pickedApi ->
                    onPicked(pickedName, pickedApi)
                }
            },
        )
    }

    val pending = pendingSwitch
    if (pending != null) {
        AVBoxAlertDialog(
            onDismissRequest = { vm.cancelPendingSwitch() },
            title = { Text(stringResource(R.string.dialog_source_disabled_title)) },
            text = {
                Text(stringResource(R.string.dialog_source_disabled_message, pending.item.name))
            },
            confirmButton = {
                val dismissThen = LocalSheetDismissThen.current
                TextButton(onClick = { dismissThen { vm.enableAndSwitch() } }) {
                    Text(stringResource(R.string.dialog_source_disabled_confirm))
                }
            },
            dismissButton = {
                val dismissAnimated = LocalSheetDismiss.current
                TextButton(onClick = { dismissAnimated() }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    if (repoSheetOpen) {
        RepoSwitchSheet(
            entries = repoEntries,
            activeUrl = repoActiveUrl,
            disabledUrls = disabledUrls,
            onDismiss = { repoSheetOpen = false },
            onSelect = { url ->
                val name = HistoryHelper.apiLineName(
                    repoEntries.firstOrNull { HistoryHelper.apiLineUrl(it) == url }.orEmpty(),
                )
                vm.requestSwitch(SubscribeSource(name, url), isVod)
                if (vm.pendingSwitch.value != null) repoSheetOpen = false
            },
        )
    }
}

@Composable
private fun RepoSwitchSheet(
    entries: List<String>,
    activeUrl: String,
    disabledUrls: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val dismissAnimated = LocalSheetDismiss.current
    var accepted by remember { mutableStateOf(false) }
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.config_switch_repo),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        SettingsGroup(
            title = null,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            entries.forEachIndexed { index, entry ->
                val url = HistoryHelper.apiLineUrl(entry)
                SettingsCard(
                    position = when {
                        entries.size <= 1 -> SettingsCardPosition.SINGLE
                        index == 0 -> SettingsCardPosition.FIRST
                        index == entries.size - 1 -> SettingsCardPosition.LAST
                        else -> SettingsCardPosition.MIDDLE
                    },
                    color = MaterialTheme.colorScheme.surfaceBright,
                ) {
                    SettingsOptionRow(
                        title = HistoryHelper.apiLineName(entry),
                        selected = url == activeUrl,
                        onClick = onClick@{
                            if (accepted) return@onClick
                            accepted = true
                            if (url.isNotEmpty() && url != activeUrl) onSelect(url)
                            dismissAnimated()
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (url in disabledUrls) {
                                    DisabledSourceTag()
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(
                                    text = url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 180.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FollowVodCard(
    checked: Boolean,
    subtitle: String,
    onFollow: () -> Unit,
    onUnfollow: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    SettingsCard(position = SettingsCardPosition.SINGLE, modifier = modifier) {
        SettingsSwitchRow(
            title = stringResource(R.string.live_follow_vod_source),
            subtitle = subtitle,
            subtitleMaxLines = 1,
            checked = checked,
            onCheckedChange = { next -> if (next) onFollow() else onUnfollow() },
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }
}

@Composable
private fun SubscribeCard(
    item: SubscribeSource,
    latencyMs: Long? = null,
    measuring: Boolean = false,
    siteCount: Int? = null,
    onMeasure: () -> Unit = {},
    active: Boolean,
    disabled: Boolean,
    manageMode: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.cardContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.name.trim().firstOrNull()?.toString() ?: "?",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (disabled) {
                        Spacer(Modifier.width(8.dp))
                        DisabledSourceTag()
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = when {
                            measuring -> stringResource(R.string.config_measuring)
                            latencyMs != null -> stringResource(R.string.config_latency_ms, latencyMs)
                            else -> stringResource(R.string.config_speed_test)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            latencyMs == null -> MaterialTheme.colorScheme.primary
                            latencyMs < 500 -> Color(0xFF7BC47F)
                            latencyMs < 1500 -> Color(0xFFD8B45A)
                            else -> Color(0xFFE57373)
                        },
                        maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable { onMeasure() }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    if (siteCount != null && siteCount > 0) {
                        Text(
                            text = stringResource(R.string.config_site_count, siteCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = item.url,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            AnimatedContent(
                targetState = manageMode,
                transitionSpec = {
                    (fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMedium)) +
                        scaleIn(initialScale = 0.7f, animationSpec = spring(stiffness = Spring.StiffnessMedium)))
                        .togetherWith(fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium)))
                },
                label = "configRowControl",
            ) { managing ->
                if (managing) {
                    Checkbox(checked = selected, onCheckedChange = { onClick() })
                } else {
                    SettingsSwitch(checked = active, onCheckedChange = onCheckedChange)
                }
            }
        }
    }
}

@Composable
private fun DisabledSourceTag() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Text(
            text = stringResource(R.string.config_source_disabled_tag),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun AddSubscribeDialog(
    title: String,
    urlSupportingText: String,
    initialName: String,
    initialUrl: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onPickFile: (onPicked: (name: String, api: String) -> Unit) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var url by remember { mutableStateOf(initialUrl) }
    val urlHint: (@Composable () -> Unit)? = if (urlSupportingText.isEmpty()) {
        null
    } else {
        {
            Text(
                text = urlSupportingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    AVBoxAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .glassSurface(CircleShape, MaterialTheme.colorScheme.surfaceBright)
                        .clickable {
                            onPickFile { pickedName, pickedApi ->
                                url = pickedApi
                                if (name.isBlank()) name = pickedName
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_file_choose),
                        contentDescription = stringResource(R.string.config_pick_local),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.config_field_name)) },
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.config_field_url)) },
                    supportingText = urlHint,
                )
            }
        },
        confirmButton = {
            val dismissThen = LocalSheetDismissThen.current
            TextButton(
                onClick = { dismissThen { onSave(name.trim(), url.trim()) } },
                enabled = url.isNotBlank(),
            ) { Text(stringResource(R.string.common_save)) }
        },
    )
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomSourceSheet(
    vm: ConfigManageViewModel,
    items: List<String>,
    sourceSets: List<SourceSet>,
    activeSetId: String,
    setDisabledUrls: Set<String>,
    onDismiss: () -> Unit,
    onEditItem: (SubscribeSource) -> Unit,
    onPickFiles: (
        onResult: (name: String, api: String, ok: Boolean) -> Unit,
        onDone: () -> Unit,
    ) -> Unit,
) {
    var category by remember { mutableStateOf(SourceCategory.All) }
    var batchOpen by remember { mutableStateOf(false) }
    var newSetOpen by remember { mutableStateOf(false) }
    var manageSet by remember { mutableStateOf<SourceSet?>(null) }
    var renameSet by remember { mutableStateOf<SourceSet?>(null) }
    var deleteSet by remember { mutableStateOf<SourceSet?>(null) }

    val customItems = items.map { parseSubscribe(it) }.filter { "combined_" !in it.url }
        .filter { sourceCategory(it) == SourceCategory.Py || sourceCategory(it) == SourceCategory.Js }
    // 草稿：关掉/调序/删除先只改这里，按保存才写入，不自动保存。取消就丢弃。
    var draftOrder by remember(activeSetId) { mutableStateOf(customItems.map { it.url }) }
    var draftDisabled by remember(activeSetId) { mutableStateOf(setDisabledUrls) }
    var draftRemoved by remember(activeSetId) { mutableStateOf(emptySet<String>()) }
    var draftRenames by remember(activeSetId) { mutableStateOf(emptyMap<String, String>()) }
    // 点名字弹「编辑站点」：改名确定保存，移出列表删这条。
    var lineActionTarget by remember { mutableStateOf<SubscribeSource?>(null) }
    // 长按拖动排序：拖动中的线路跟手走，松手落位，顺序记在草稿里。
    var draggingUrl by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val byUrl = customItems.associateBy { it.url }
    val orderedItems = (draftOrder.filter { it in byUrl } +
        customItems.map { it.url }.filter { it !in draftOrder })
        .filter { it !in draftRemoved }
        .mapNotNull { url ->
            byUrl[url]?.let { item ->
                draftRenames[url]?.let { item.copy(name = it) } ?: item
            }
        }
    val shownOrdered = when (category) {
        SourceCategory.Py -> orderedItems.filter { sourceCategory(it) == SourceCategory.Py }
        SourceCategory.Js -> orderedItems.filter { sourceCategory(it) == SourceCategory.Js }
        else -> orderedItems
    }
    // 计数按草稿实时算：导入几条、删掉几条，全部/PY/JS 和
    // 底部保存并使用 · N 立刻跟着变，不等保存。
    val pyCount = orderedItems.count { sourceCategory(it) == SourceCategory.Py }
    val jsCount = orderedItems.count { sourceCategory(it) == SourceCategory.Js }
    val enabledCount = orderedItems.count { it.url !in draftDisabled }
    val latestShownOrdered by rememberUpdatedState(shownOrdered)
    val latestOrderedItems by rememberUpdatedState(orderedItems)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.config_custom_source_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(28.dp)).clickable {
                        vm.applyCustomDraft(orderedItems.map { it.url }, draftDisabled, draftRemoved, draftRenames)
                        vm.saveAndUseCombinedCustom(orderedItems.filter { it.url !in draftDisabled })
                        // 保存后留在本页，想再添加可以继续添加。
                    },
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "保存",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(28.dp)).clickable { batchOpen = true },
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = stringResource(R.string.config_batch_import),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.config_custom_source_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                sourceSets.forEach { set ->
                    val selectedSet = set.id == activeSetId
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(28.dp))
                            .combinedClickable(
                                onClick = { vm.switchSourceSet(set.id) },
                                onLongClick = { manageSet = set },
                            ),
                        shape = RoundedCornerShape(28.dp),
                        color = if (selectedSet) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceBright
                        },
                    ) {
                        Text(
                            text = if (selectedSet) {
                                set.name + " · " + stringResource(R.string.config_source_set_in_use)
                            } else {
                                set.name
                            },
                            color = if (selectedSet) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                    }
                }
                Surface(
                    modifier = Modifier.clip(RoundedCornerShape(28.dp)).clickable { newSetOpen = true },
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.config_source_set_new),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    SourceCategory.All to (stringResource(R.string.config_cat_all) + " " + orderedItems.size),
                    SourceCategory.Py to (stringResource(R.string.config_cat_py) + " " + pyCount),
                    SourceCategory.Js to (stringResource(R.string.config_cat_js) + " " + jsCount),
                ).forEach { (cat, label) ->
                    val selectedCat = category == cat
                    Surface(
                        modifier = Modifier.clip(RoundedCornerShape(28.dp)).clickable { category = cat },
                        shape = RoundedCornerShape(28.dp),
                        color = if (selectedCat) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceBright
                        },
                    ) {
                        Text(
                            text = label,
                            color = if (selectedCat) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (shownOrdered.isEmpty() && draftRemoved.isEmpty()) {
                Text(
                    text = stringResource(R.string.config_custom_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp),
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shownOrdered, key = { it.url }) { item ->
                    val isPy = sourceCategory(item) == SourceCategory.Py
                    val isDragging = draggingUrl == item.url
                    Surface(
                        modifier = Modifier.fillMaxWidth()
                            .animateItem()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                    shadowElevation = 12f
                                }
                            }
                            .pointerInput(item.url, category) {
                                // 长按拖动排序：跟手走，拖过一行就换位，
                                // 松手落位；顺序只记草稿，保存后才生效。
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingUrl = item.url
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        draggingUrl = null
                                        dragOffsetY = 0f
                                    },
                                    onDragCancel = {
                                        draggingUrl = null
                                        dragOffsetY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount.y
                                        val shown = latestShownOrdered
                                        val current = shown.indexOfFirst { it.url == item.url }
                                        if (current >= 0 && shown.size > 1) {
                                            val stepPx = 64.dp.toPx()
                                            val target = (current +
                                                (dragOffsetY / stepPx).roundToInt())
                                                .coerceIn(0, shown.lastIndex)
                                            if (target != current) {
                                                val urls = latestOrderedItems
                                                    .map { it.url }.toMutableList()
                                                urls.remove(item.url)
                                                val targetUrl = shown[target].url
                                                val insertAt = if (target > current) {
                                                    urls.indexOf(targetUrl) + 1
                                                } else {
                                                    urls.indexOf(targetUrl)
                                                }.coerceIn(0, urls.size)
                                                urls.add(insertAt, item.url)
                                                draftOrder = urls
                                                dragOffsetY -= (target - current) * stepPx
                                            }
                                        }
                                    },
                                )
                            },
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isPy) "PY" else "JS",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(40.dp),
                            )
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                    // 点名字弹「编辑站点」，改名或移出列表，不直接删。
                                    .clickable { lineActionTarget = item }
                                    .padding(vertical = 6.dp),
                            )
                            Text(
                                text = "↑",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clip(CircleShape)
                                    .clickable {
                                        val urls = orderedItems.map { it.url }.toMutableList()
                                        val i = urls.indexOf(item.url)
                                        if (i > 0) { urls[i] = urls[i - 1]; urls[i - 1] = item.url; draftOrder = urls }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            )
                            SettingsSwitch(
                                checked = item.url !in draftDisabled,
                                onCheckedChange = { on ->
                                    draftDisabled = if (on) draftDisabled - item.url else draftDisabled + item.url
                                },
                            )
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).clickable { onDismiss() },
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceBright,
                ) {
                    Text(
                        text = stringResource(R.string.common_cancel),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).clickable {
                        // 启用的线路合成一个合集站源使用，不再只用第一个。
                        vm.applyCustomDraft(orderedItems.map { it.url }, draftDisabled, draftRemoved, draftRenames)
                        vm.saveAndUseCombinedCustom(
                            orderedItems.filter { it.url !in draftDisabled },
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = stringResource(R.string.config_custom_save_use, enabledCount),
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
        }
    }

    // 点名字弹「编辑站点」：改名点确定，删这条点移出列表，点外面取消。
    lineActionTarget?.let { target ->
        var editName by remember(target.url) { mutableStateOf(target.name) }
        AVBoxAlertDialog(
            onDismissRequest = { lineActionTarget = null },
            title = { Text("编辑站点") },
            text = {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = editName.trim()
                    if (cleanName.isNotEmpty()) {
                        draftRenames = draftRenames + (target.url to cleanName)
                    }
                    lineActionTarget = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = {
                    // 先从草稿移出，计数立刻变；点保存/保存并使用才真删，
                    // 点底部取消丢弃草稿，这条线路还在。
                    draftRemoved = draftRemoved + target.url
                    draftDisabled = draftDisabled - target.url
                    lineActionTarget = null
                }) {
                    Text(
                        text = "移出列表",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
        )
    }
    if (batchOpen) {
        BatchImportDialog(
            vm = vm,
            onDismiss = { batchOpen = false },
            onPickFiles = onPickFiles,
        )
    }
    if (newSetOpen) {
        SetNameDialog(
            title = stringResource(R.string.config_source_set_new_title),
            initialName = when {
                sourceSets.none { it.name.contains("影视") } -> "影视PY"
                sourceSets.none { it.name.contains("音乐") } -> "音乐PY"
                else -> "PY合集" + (sourceSets.size + 1)
            },
            onDismiss = { newSetOpen = false },
            onSave = { name ->
                vm.createSourceSet(name)
                newSetOpen = false
            },
        )
    }
    manageSet?.let { set ->
        AVBoxAlertDialog(
            onDismissRequest = { manageSet = null },
            title = { Text(set.name) },
            text = { Text(stringResource(R.string.config_custom_source_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    manageSet = null
                    renameSet = set
                }) { Text(stringResource(R.string.config_source_set_rename)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    manageSet = null
                    deleteSet = set
                }) { Text(stringResource(R.string.config_source_set_delete)) }
            },
        )
    }
    renameSet?.let { set ->
        SetNameDialog(
            title = stringResource(R.string.config_source_set_rename),
            initialName = set.name,
            onDismiss = { renameSet = null },
            onSave = { name ->
                vm.renameSourceSet(set.id, name)
                renameSet = null
            },
        )
    }
    deleteSet?.let { set ->
        AVBoxAlertDialog(
            onDismissRequest = { deleteSet = null },
            title = { Text(stringResource(R.string.config_source_set_delete)) },
            text = { Text(stringResource(R.string.config_source_set_delete_message, set.name)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteSourceSet(set.id)
                    deleteSet = null
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteSet = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun SetNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    AVBoxAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.config_source_set_name_hint)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()) }) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("保存") }
        },
    )
}

@Composable
private fun BatchImportDialog(
    vm: ConfigManageViewModel,
    onDismiss: () -> Unit,
    onPickFiles: (
        onResult: (name: String, api: String, ok: Boolean) -> Unit,
        onDone: () -> Unit,
    ) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<BatchImportResult>>(emptyList()) }
    var picking by remember { mutableStateOf(false) }
    val failedText = stringResource(R.string.config_batch_import_failed)
    AVBoxAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.config_batch_import_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.config_custom_source_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 180.dp),
                    label = { Text(stringResource(R.string.config_batch_import_paste_hint)) },
                )
                if (results.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        results.forEach { result ->
                            Text(
                                text = (if (result.ok) "✓ " else "✗ ") + result.name +
                                    if (result.message.isEmpty()) "" else " · " + result.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (result.ok) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(
                    enabled = !picking,
                    onClick = {
                        picking = true
                        onPickFiles(
                            { name, api, ok ->
                                results = results + if (ok) {
                                    vm.batchImportOne(name, api)
                                } else {
                                    BatchImportResult(failedText, "", false, failedText)
                                }
                            },
                            { picking = false },
                        )
                    },
                ) { Text(stringResource(R.string.config_batch_import_files)) }
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        results = results + vm.batchImportText(text)
                        text = ""
                    },
                ) { Text(stringResource(R.string.config_batch_import_paste)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("保存") }
        },
    )
}
