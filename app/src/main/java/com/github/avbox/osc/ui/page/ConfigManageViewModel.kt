package com.github.avbox.osc.ui.page

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.avbox.osc.R
import com.github.avbox.osc.api.AppBootstrap
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.api.ConfigRepository
import com.github.avbox.osc.io.buildCombinedCustomConfig
import com.github.avbox.osc.io.readCombinedLines
import com.github.avbox.osc.io.removeLocalCopy
import com.github.avbox.osc.util.ApiLineSignal
import com.github.avbox.osc.boot.BootGuard
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.api.TmdbApi
import com.github.avbox.osc.api.TmdbPoster
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SubscribeSource(val name: String, val url: String)

data class SourceSet(val id: String, val name: String)

data class BatchImportResult(val name: String, val url: String, val ok: Boolean, val message: String)

internal const val DEFAULT_SOURCE_SET_ID = "default"

data class PendingSwitch(val item: SubscribeSource, val vod: Boolean)

enum class ConfigMode { Vod, Tmdb, Live }

enum class SubscribeMode { Vod, Live }

enum class TmdbPosterStyle {
    Fixed, Random, Roll;

    @StringRes
    fun labelRes(): Int = when (this) {
        Fixed -> R.string.tmdb_poster_style_fixed
        Random -> R.string.tmdb_poster_style_random
        Roll -> R.string.tmdb_poster_style_roll
    }

    companion object {
        fun of(value: Int): TmdbPosterStyle = entries.getOrElse(value) { Fixed }
    }
}

@Immutable
data class ConfigTmdbState(
    val enabled: Boolean,
    val posterStyle: TmdbPosterStyle,
    val apiKey: String,
    val apiBase: String,
    val imageBase: String,
    val apiBaseError: Boolean = false,
    val imageBaseError: Boolean = false,
    val mdblistApiKey: String = "",
)

@Immutable
data class ConfigTmdbActions(
    val setEnabled: (Boolean) -> Unit,
    val setPosterStyle: (TmdbPosterStyle) -> Unit,
    val setApiKey: (String) -> Unit,
    val setApiBase: (String) -> Unit,
    val setImageBase: (String) -> Unit,
    val commitApiBase: () -> Unit,
    val commitImageBase: () -> Unit,
    val testApi: () -> Unit,
    val testImage: () -> Unit,
    val setMdbListApiKey: (String) -> Unit = {},
)

enum class TmdbTest { None, Api, Image }

internal fun sanitizeConfigText(value: String): String =
    value.filterNot { it.isISOControl() }.trim()

internal fun parseSubscribe(value: String): SubscribeSource {
    val index = value.indexOf(SUBSCRIBE_SPLIT)
    return if (index < 0) {
        val cleaned = sanitizeConfigText(value)
        SubscribeSource(cleaned, cleaned)
    } else {
        SubscribeSource(
            sanitizeConfigText(value.substring(0, index)),
            sanitizeConfigText(value.substring(index + SUBSCRIBE_SPLIT.length)),
        )
    }
}

internal const val SUBSCRIBE_SPLIT = "\t"

internal fun loadSourceSets(): List<SourceSet> =
    KV.get(KVKeys.SOURCE_SETS, ArrayList<String>()).mapNotNull { entry ->
        val index = entry.indexOf(SUBSCRIBE_SPLIT)
        if (index <= 0) null else SourceSet(entry.substring(0, index), entry.substring(index + 1))
    }

internal fun activeSourceSetId(): String =
    KV.get(KVKeys.SOURCE_SET_ACTIVE, DEFAULT_SOURCE_SET_ID).ifEmpty { DEFAULT_SOURCE_SET_ID }

internal fun sourceSetMemberUrls(setId: String): List<String> =
    KV.get(KVKeys.SOURCE_SET_MEMBERS, ArrayList<String>())
        .filter { it.startsWith(setId + SUBSCRIBE_SPLIT) }
        .map { it.substring(setId.length + SUBSCRIBE_SPLIT.length) }

internal fun sourceSetDisabledUrls(setId: String): Set<String> =
    KV.get(KVKeys.SOURCE_SET_DISABLED, ArrayList<String>())
        .filter { it.startsWith(setId + SUBSCRIBE_SPLIT) }
        .map { it.substring(setId.length + SUBSCRIBE_SPLIT.length) }
        .toSet()

/** 是不是自定义 PY/JS 线路（合集入口本身不算，口径和页面分类一致）。 */
internal fun isCustomSpider(item: SubscribeSource): Boolean {
    if ("combined_" in item.url) return false
    val name = item.name.lowercase()
    val url = item.url.lowercase().substringBefore('?').substringBefore(';')
    return url.endsWith(".py") || name.endsWith(".py") || "/py/" in url ||
        name.startsWith("py_") || "/spider_" in url ||
        url.endsWith(".js") || name.endsWith("js") || "/js/" in url ||
        name.startsWith("js_")
}

/**
 * 旧数据自动归入默认套装；无成员关系的站源补进默认套装。
 * 另外把合集配置里面的线路读回订阅列表：批量导入时单个 PY/JS
 * 只写进了 combined.json、没进订阅列表，自定义站源页按订阅列表
 * 数线路就全是 0。读回后线路归合集所在的套装（没有就默认套装），
 * 按地址去重，重复打开不重复添加，旧数据只增不丢。
 */
internal fun ensureSourceSets(defaultName: String) {
    var sets = loadSourceSets()
    if (sets.none { it.id == DEFAULT_SOURCE_SET_ID }) {
        sets = listOf(SourceSet(DEFAULT_SOURCE_SET_ID, defaultName)) + sets
        KV.put(KVKeys.SOURCE_SETS, ArrayList(sets.map { it.id + SUBSCRIBE_SPLIT + it.name }))
    }
    if (sets.none { it.id == activeSourceSetId() }) {
        KV.put(KVKeys.SOURCE_SET_ACTIVE, DEFAULT_SOURCE_SET_ID)
    }
    val subscribes = ArrayList(KV.get(KVKeys.SUBSCRIBE_LIST, ArrayList<String>()))
    val members = ArrayList(KV.get(KVKeys.SOURCE_SET_MEMBERS, ArrayList<String>()))
    var subscribesChanged = false
    var membersChanged = false
    // 合集线路读回：线路条目补进订阅列表，成员关系补进合集所在的套装。
    subscribes.toList().forEach { value ->
        val combined = parseSubscribe(value)
        if ("combined_" !in combined.url) return@forEach
        val ownerSets = members
            .filter { it.substringAfter(SUBSCRIBE_SPLIT) == combined.url }
            .map { it.substringBefore(SUBSCRIBE_SPLIT) }
            .ifEmpty { listOf(DEFAULT_SOURCE_SET_ID) }
        readCombinedLines(combined.url).forEach { (lineName, lineUrl) ->
            if (subscribes.none { parseSubscribe(it).url == lineUrl }) {
                subscribes.add(lineName + SUBSCRIBE_SPLIT + lineUrl)
                subscribesChanged = true
            }
            ownerSets.forEach { setId ->
                val entry = setId + SUBSCRIBE_SPLIT + lineUrl
                if (entry !in members) {
                    members.add(entry)
                    membersChanged = true
                }
            }
        }
    }
    if (subscribesChanged) KV.put(KVKeys.SUBSCRIBE_LIST, subscribes)
    val knownUrls = members.map { it.substringAfter(SUBSCRIBE_SPLIT) }.toSet()
    subscribes.forEach { value ->
        val url = parseSubscribe(value).url
        if (url.isNotEmpty() && url !in knownUrls) {
            members.add(DEFAULT_SOURCE_SET_ID + SUBSCRIBE_SPLIT + url)
            membersChanged = true
        }
    }
    if (membersChanged) KV.put(KVKeys.SOURCE_SET_MEMBERS, members)
    // 当前停在默认套装、默认套装里一条 PY/JS 都没有、别的套装里有：
    // 多半是旧版把使用中的套装重置回了默认套装，旧 PY 全在别的套装里，
    // 打开自定义站源就显示 0。切回有 PY/JS 的那个套装，数据一条不动。
    // 用户自己新建的空套装不是默认套装，不受影响。
    if (activeSourceSetId() == DEFAULT_SOURCE_SET_ID) {
        val byUrl = subscribes.map { parseSubscribe(it) }.associateBy { it.url }
        fun setHasCustom(setId: String): Boolean =
            sourceSetMemberUrls(setId).any { url -> byUrl[url]?.let { isCustomSpider(it) } == true }
        if (!setHasCustom(DEFAULT_SOURCE_SET_ID)) {
            sets.firstOrNull { it.id != DEFAULT_SOURCE_SET_ID && setHasCustom(it.id) }?.let { target ->
                KV.put(KVKeys.SOURCE_SET_ACTIVE, target.id)
            }
        }
    }
}

/** 当前套装内的点播接口（按套装顺序，含已停用的，页面开关用）。 */
internal fun filteredVodSubscribeValues(): List<String> {
    val all = KV.get(KVKeys.SUBSCRIBE_LIST, ArrayList<String>()).toList()
    if (loadSourceSets().isEmpty()) return all
    val byUrl = all.associateBy { parseSubscribe(it).url }
    return sourceSetMemberUrls(activeSourceSetId()).mapNotNull { byUrl[it] }
}

internal fun vodSubscribes(): List<SubscribeSource> {
    val all = KV.get(KVKeys.SUBSCRIBE_LIST, ArrayList<String>()).map { parseSubscribe(it) }
    if (loadSourceSets().isEmpty()) return all
    val disabled = sourceSetDisabledUrls(activeSourceSetId())
    val byUrl = all.associateBy { it.url }
    return sourceSetMemberUrls(activeSourceSetId())
        .filter { it !in disabled }
        .mapNotNull { byUrl[it] }
}

class ConfigManageViewModel(
    private val tmdbClientFactory: () -> TmdbApi.TmdbClient,
) : ViewModel() {

    private val _sourceSets = MutableStateFlow<List<SourceSet>>(emptyList())
    val sourceSets = _sourceSets.asStateFlow()
    private val _activeSetId = MutableStateFlow(DEFAULT_SOURCE_SET_ID)
    val activeSetId = _activeSetId.asStateFlow()
    private val _setDisabledUrls = MutableStateFlow<Set<String>>(emptySet())
    val setDisabledUrls = _setDisabledUrls.asStateFlow()
    private val _vodItems = MutableStateFlow<List<String>>(emptyList())
    val vodItems = _vodItems.asStateFlow()
    private val _liveItems = MutableStateFlow(loadSubscribes(SubscribeMode.Live))
    val liveItems = _liveItems.asStateFlow()
    private val _activeUrl = MutableStateFlow(KV.get(KVKeys.API_URL, ""))
    val activeUrl = _activeUrl.asStateFlow()
    private val _liveActiveUrl = MutableStateFlow(KV.get(KVKeys.LIVE_API_URL, ""))
    val liveActiveUrl = _liveActiveUrl.asStateFlow()
    private val _liveFollow = MutableStateFlow(ApiConfig.isLiveFollowVod())
    val liveFollow = _liveFollow.asStateFlow()
    private val _disabledUrls = MutableStateFlow(BootGuard.disabledSources().toSet())
    val disabledUrls = _disabledUrls.asStateFlow()
    private val _selected = MutableStateFlow(emptySet<String>())
    val selected = _selected.asStateFlow()
    private val _manageMode = MutableStateFlow(false)
    val manageMode = _manageMode.asStateFlow()
    private val _editTarget = MutableStateFlow<SubscribeSource?>(null)
    val editTarget: StateFlow<SubscribeSource?> = _editTarget.asStateFlow()
    private val _pendingSwitch = MutableStateFlow<PendingSwitch?>(null)
    val pendingSwitch = _pendingSwitch.asStateFlow()
    private val _toastEvent = MutableStateFlow<String?>(null)
    val toastEvent = _toastEvent.asStateFlow()
    private val tmdbState = MutableStateFlow(
        ConfigTmdbState(
            enabled = KV.get(KVKeys.TMDB_ENABLE, false),
            posterStyle = TmdbPosterStyle.of(KV.get(KVKeys.TMDB_POSTER_STYLE, 0)),
            apiKey = KV.get(KVKeys.TMDB_API_KEY, ""),
            apiBase = KV.get(KVKeys.TMDB_API_BASE, ""),
            imageBase = KV.get(KVKeys.TMDB_IMAGE_BASE, ""),
            mdblistApiKey = KV.get(KVKeys.MDBLIST_API_KEY, ""),
        ),
    )
    private val tmdbTesting = MutableStateFlow(TmdbTest.None)
    private val copyCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        ensureSourceSets(str(R.string.config_source_set_default).ifEmpty { "默认套装" })
        refreshSets()
        viewModelScope.launch {
            ApiLineSignal.version.collect { refreshActiveSnapshot() }
        }
        viewModelScope.launch {
            AppBootstrap.state.collect { boot ->
                if (boot is AppBootstrap.Boot.Ready) refreshActiveSnapshot()
            }
        }
    }

    fun tmdbState(): StateFlow<ConfigTmdbState> = tmdbState.asStateFlow()

    fun tmdbTesting(): StateFlow<TmdbTest> = tmdbTesting.asStateFlow()

    fun tmdbActions(): ConfigTmdbActions = ConfigTmdbActions(
        setEnabled = { value -> updateTmdbEnabled(value) },
        setPosterStyle = { style -> updateTmdbPosterStyle(style) },
        setApiKey = { value -> updateTmdbApiKey(value) },
        setApiBase = { value -> updateTmdbApiBase(value) },
        setImageBase = { value -> updateTmdbImageBase(value) },
        commitApiBase = { commitTmdbApiBase() },
        commitImageBase = { commitTmdbImageBase() },
        testApi = { testTmdbApi() },
        testImage = { testTmdbImage() },
        setMdbListApiKey = { value -> updateMdbListApiKey(value) },
    )

    private fun updateTmdbEnabled(enabled: Boolean) {
        KV.put(KVKeys.TMDB_ENABLE, enabled)
        tmdbState.value = tmdbState.value.copy(enabled = enabled)
        TmdbPoster.notifyConfigChanged()
    }

    private fun updateTmdbPosterStyle(style: TmdbPosterStyle) {
        KV.put(KVKeys.TMDB_POSTER_STYLE, style.ordinal)
        tmdbState.value = tmdbState.value.copy(posterStyle = style)
        TmdbPoster.notifyConfigChanged()
    }

    private fun updateTmdbApiKey(value: String) {
        KV.put(KVKeys.TMDB_API_KEY, value)
        tmdbState.value = tmdbState.value.copy(apiKey = value)
        TmdbPoster.notifyConfigChanged()
    }

    private fun updateMdbListApiKey(value: String) {
        KV.put(KVKeys.MDBLIST_API_KEY, value)
        tmdbState.value = tmdbState.value.copy(mdblistApiKey = value)
    }

    private fun updateTmdbApiBase(value: String) {
        tmdbState.value = tmdbState.value.copy(apiBase = value, apiBaseError = false)
    }

    private fun updateTmdbImageBase(value: String) {
        tmdbState.value = tmdbState.value.copy(imageBase = value, imageBaseError = false)
    }

    private fun commitTmdbApiBase() {
        val normalized = TmdbApi.normalizeBaseUrl(tmdbState.value.apiBase)
        KV.put(KVKeys.TMDB_API_BASE, normalized)
        tmdbState.value = tmdbState.value.copy(
            apiBase = normalized,
            apiBaseError = normalized.isNotEmpty() && !TmdbApi.isValidBaseUrl(normalized),
        )
        TmdbPoster.notifyConfigChanged()
    }

    private fun commitTmdbImageBase() {
        val normalized = TmdbApi.normalizeBaseUrl(tmdbState.value.imageBase)
        KV.put(KVKeys.TMDB_IMAGE_BASE, normalized)
        tmdbState.value = tmdbState.value.copy(
            imageBase = normalized,
            imageBaseError = normalized.isNotEmpty() && !TmdbApi.isValidBaseUrl(normalized),
        )
        TmdbPoster.notifyConfigChanged()
    }

    private fun testTmdbApi() {
        if (!beginTmdbTest(TmdbTest.Api)) return
        tmdbState.value = tmdbState.value.copy(apiBaseError = false)
        val apiKey = tmdbState.value.apiKey.trim()
        if (apiKey.isEmpty()) {
            _toastEvent.value = str(R.string.tmdb_key_required)
            endTmdbTest(TmdbTest.Api)
            return
        }
        viewModelScope.launch {
            val result = try {
                tmdbClientFactory().testApi(apiKey, tmdbState.value.apiBase)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("TmdbApi", e)
                false
            }
            _toastEvent.value = str(
                if (result) R.string.tmdb_test_api_ok else R.string.tmdb_test_api_fail,
            )
            endTmdbTest(TmdbTest.Api)
        }
    }

    private fun testTmdbImage() {
        if (!beginTmdbTest(TmdbTest.Image)) return
        tmdbState.value = tmdbState.value.copy(imageBaseError = false)
        val apiKey = tmdbState.value.apiKey.trim()
        if (apiKey.isEmpty()) {
            _toastEvent.value = str(R.string.tmdb_key_required)
            endTmdbTest(TmdbTest.Image)
            return
        }
        viewModelScope.launch {
            val result = try {
                tmdbClientFactory().testImage(tmdbState.value.imageBase)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("TmdbApi", e)
                false
            }
            _toastEvent.value = str(
                if (result) R.string.tmdb_test_image_ok else R.string.tmdb_test_image_fail,
            )
            endTmdbTest(TmdbTest.Image)
        }
    }

    private fun beginTmdbTest(test: TmdbTest): Boolean {
        if (tmdbTesting.value != TmdbTest.None) return false
        tmdbTesting.value = test
        return true
    }

    private fun endTmdbTest(test: TmdbTest) {
        if (tmdbTesting.value == test) tmdbTesting.value = TmdbTest.None
    }

    private fun str(resId: Int, vararg args: Any): String {
        val context = AppContextHolder.context() ?: return ""
        return LanguageManager.localized(context).getString(resId, *args)
    }

    fun clearToast() {
        _toastEvent.value = null
    }

    fun cancelPendingSwitch() {
        _pendingSwitch.value = null
    }

    private fun refreshActiveSnapshot() {
        _activeUrl.value = KV.get(KVKeys.API_URL, "")
        _liveActiveUrl.value = KV.get(KVKeys.LIVE_API_URL, "")
        _liveFollow.value = ApiConfig.isLiveFollowVod()
    }

    fun openEdit(target: SubscribeSource?) {
        _editTarget.value = target
    }

    fun closeEdit() {
        _editTarget.value = null
    }

    fun onModeChanged() {
        _manageMode.value = false
        _selected.value = emptySet()
        closeEdit()
    }

    fun enterManageMode() {
        _manageMode.value = true
    }

    /** 关闭跟随：切到第一个独立直播源；没有直播源时提示并保持跟随。 */
    fun unfollowLive() {
        val first = _liveItems.value.firstOrNull()?.let { parseSubscribe(it) }
        if (first == null) {
            _toastEvent.value = str(R.string.config_empty_live_source)
        } else {
            requestSwitch(first, false)
        }
    }

    fun exitManageMode() {
        onModeChanged()
    }

    fun toggleSelected(value: String) {
        val cur = _selected.value
        setSelected(if (value in cur) cur - value else cur + value)
    }

    fun longPressSelect(value: String) {
        _selected.value = setOf(value)
        _manageMode.value = true
    }

    private fun setSelected(next: Set<String>) {
        _selected.value = next
        if (next.isEmpty()) _manageMode.value = false
    }

    private fun isInUse(url: String, vod: Boolean): Boolean =
        if (vod) {
            url == _activeUrl.value || HistoryHelper.isApiLineSourceOf(url, _activeUrl.value)
        } else {
            (!_liveFollow.value && url == _liveActiveUrl.value) ||
                (!_liveFollow.value && HistoryHelper.isLiveApiLineSourceOf(url, _liveActiveUrl.value))
        }

    private fun activeInEitherMode(url: String): Boolean {
        val vodApi = KV.get(KVKeys.API_URL, "")
        val liveApi = KV.get(KVKeys.LIVE_API_URL, "")
        return url == vodApi || url == liveApi ||
            HistoryHelper.isApiLineSourceOf(url, vodApi) ||
            HistoryHelper.isLiveApiLineSourceOf(url, liveApi)
    }

    private fun referencedBySubscribes(url: String): Boolean =
        loadSubscribes(SubscribeMode.Vod).any { parseSubscribe(it).url == url } ||
            loadSubscribes(SubscribeMode.Live).any { parseSubscribe(it).url == url }

    private fun referencedByRepo(url: String): Boolean =
        (HistoryHelper.getApiLines().orEmpty() + HistoryHelper.liveApiLines().orEmpty())
            .any { HistoryHelper.apiLineUrl(it) == url }

    private fun switchToVod(item: SubscribeSource) {
        // 合集接口当前子线路在用时，点合集卡片也算点当前接口：
        // 不能当成换接口把已进来的源清掉重新拉一遍
        if (_activeUrl.value == item.url ||
            HistoryHelper.isApiLineSourceOf(item.url, _activeUrl.value)
        ) {
            // 同地址点选：源已进来就发 Ready 让首页重新判定（首页
            // 状态过期时此前直接 return，点卡片完全没用），
            // 源还空着才后台重拉
            AppBootstrap.refreshHomeFromCurrentConfig()
            return
        }
        val followLive = applyVodSource(item)
        _activeUrl.value = item.url
        if (followLive) {
            _liveActiveUrl.value = ""
            _liveFollow.value = true
        }
    }

    private fun switchToLive(item: SubscribeSource) {
        if (!_liveFollow.value && _liveActiveUrl.value == item.url) return
        applyLiveSource(item)
        _liveActiveUrl.value = item.url
        _liveFollow.value = false
    }

    fun requestSwitch(item: SubscribeSource, vod: Boolean) {
        if (item.url in _disabledUrls.value) {
            _pendingSwitch.value = PendingSwitch(item, vod)
        } else if (vod) {
            switchToVod(item)
        } else {
            switchToLive(item)
        }
    }

    fun enableAndSwitch() {
        val pending = _pendingSwitch.value ?: return
        _pendingSwitch.value = null
        BootGuard.enableSource(pending.item.url)
        _disabledUrls.value = _disabledUrls.value - pending.item.url
        if (pending.vod) switchToVod(pending.item) else switchToLive(pending.item)
    }

    fun followLiveNow() {
        applyLiveFollowVod()
        _liveActiveUrl.value = ""
        _liveFollow.value = true
        _toastEvent.value = str(R.string.toast_live_follow_vod)
    }

    fun deleteSelected(mode: SubscribeMode) {
        val vod = mode == SubscribeMode.Vod
        val items = if (vod) loadSubscribes(SubscribeMode.Vod) else _liveItems.value
        val target = _selected.value.filterNot { isInUse(parseSubscribe(it).url, vod) }
        if (target.size != _selected.value.size) {
            _toastEvent.value = str(R.string.toast_source_in_use)
        }
        val targetUrls = target.map { parseSubscribe(it).url }
        // 点播删除只移出当前套装；在其他套装里还有的站源本体保留
        val otherSetUrls = if (vod) {
            loadSourceSets().filterNot { it.id == activeSourceSetId() }
                .flatMap { sourceSetMemberUrls(it.id) }.toSet()
        } else {
            emptySet()
        }
        val removedUrls = if (vod) targetUrls.filter { it !in otherSetUrls } else targetUrls
        val remaining = items.filterNot { parseSubscribe(it).url in removedUrls }
        KV.put(subscribeKeyOf(mode), ArrayList(remaining))
        BootGuard.forgetSources(removedUrls)
        _disabledUrls.value = _disabledUrls.value - removedUrls
        val copyUrls = removedUrls.filterNot {
            activeInEitherMode(it) || referencedBySubscribes(it) || referencedByRepo(it)
        }
        if (copyUrls.isNotEmpty()) {
            copyCleanupScope.launch { copyUrls.forEach { removeLocalCopy(it) } }
        }
        if (vod) {
            removeSetMemberships(activeSourceSetId(), targetUrls)
            refreshSets()
            if (remaining.isEmpty()) {
                ApiConfig.get().clearVodConfig()
                _activeUrl.value = ""
                AppBootstrap.retry()
            }
        } else {
            _liveItems.value = remaining
            if (remaining.isEmpty()) {
                applyLiveFollowVod()
                _liveActiveUrl.value = ""
                _liveFollow.value = true
            }
        }
        setSelected(emptySet())
    }

    fun commitAdd(vod: Boolean, name: String, url: String) {
        val mode = if (vod) SubscribeMode.Vod else SubscribeMode.Live
        val newItems = saveSubscribe(mode, name, url)
        if (vod) {
            addToActiveSet(url)
            refreshSets()
            if (_vodItems.value.size == 1) switchToVod(parseSubscribe(_vodItems.value.first()))
        } else {
            _liveItems.value = newItems
            if (newItems.size == 1) switchToLive(parseSubscribe(newItems.first()))
        }
    }

    fun addLocalSource(name: String, url: String): Boolean {
        val existed = loadSubscribes(SubscribeMode.Vod).any { parseSubscribe(it).url == url }
        saveSubscribe(SubscribeMode.Vod, name, url)
        addToActiveSet(url)
        refreshSets()
        return existed
    }

    // ---- 多套自定义站源 ----

    private fun refreshSets() {
        _sourceSets.value = loadSourceSets()
        _activeSetId.value = activeSourceSetId()
        _setDisabledUrls.value = sourceSetDisabledUrls(_activeSetId.value)
        _vodItems.value = filteredVodSubscribeValues()
    }

    private fun addToActiveSet(url: String) {
        val setId = activeSourceSetId()
        val members = ArrayList(KV.get(KVKeys.SOURCE_SET_MEMBERS, ArrayList<String>()))
        val entry = setId + SUBSCRIBE_SPLIT + url
        if (entry !in members) {
            members.add(entry)
            KV.put(KVKeys.SOURCE_SET_MEMBERS, members)
        }
        val disabled = ArrayList(KV.get(KVKeys.SOURCE_SET_DISABLED, ArrayList<String>()))
        if (disabled.remove(entry)) KV.put(KVKeys.SOURCE_SET_DISABLED, disabled)
    }

    private fun removeSetMemberships(setId: String, urls: List<String>) {
        if (urls.isEmpty()) return
        val prefix = setId + SUBSCRIBE_SPLIT
        val members = KV.get(KVKeys.SOURCE_SET_MEMBERS, ArrayList<String>())
            .filterNot { it.startsWith(prefix) && it.substringAfter(SUBSCRIBE_SPLIT) in urls }
        KV.put(KVKeys.SOURCE_SET_MEMBERS, ArrayList(members))
        val disabled = KV.get(KVKeys.SOURCE_SET_DISABLED, ArrayList<String>())
            .filterNot { it.startsWith(prefix) && it.substringAfter(SUBSCRIBE_SPLIT) in urls }
        KV.put(KVKeys.SOURCE_SET_DISABLED, ArrayList(disabled))
    }

    fun createSourceSet(name: String) {
        val sets = loadSourceSets()
        val cleanName = sanitizeConfigText(name).ifEmpty {
            str(R.string.config_source_set_numbered, sets.size + 1)
        }
        val id = "set_" + System.currentTimeMillis()
        KV.put(
            KVKeys.SOURCE_SETS,
            ArrayList((sets + SourceSet(id, cleanName)).map { it.id + SUBSCRIBE_SPLIT + it.name }),
        )
        switchSourceSet(id)
    }

    fun renameSourceSet(id: String, name: String) {
        val cleanName = sanitizeConfigText(name)
        if (cleanName.isEmpty()) return
        val sets = loadSourceSets().map { if (it.id == id) it.copy(name = cleanName) else it }
        KV.put(KVKeys.SOURCE_SETS, ArrayList(sets.map { it.id + SUBSCRIBE_SPLIT + it.name }))
        refreshSets()
    }

    fun deleteSourceSet(id: String) {
        if (id == DEFAULT_SOURCE_SET_ID || id == activeSourceSetId()) {
            _toastEvent.value = str(R.string.config_source_set_delete_denied)
            return
        }
        val sets = loadSourceSets().filterNot { it.id == id }
        KV.put(KVKeys.SOURCE_SETS, ArrayList(sets.map { it.id + SUBSCRIBE_SPLIT + it.name }))
        val memberUrls = sourceSetMemberUrls(id)
        val otherUrls = sets.flatMap { sourceSetMemberUrls(it.id) }.toSet()
        val exclusive = memberUrls.filter { it !in otherUrls && it != _activeUrl.value }
        val remaining = loadSubscribes(SubscribeMode.Vod)
            .filterNot { parseSubscribe(it).url in exclusive }
        KV.put(KVKeys.SUBSCRIBE_LIST, ArrayList(remaining))
        removeSetMemberships(id, memberUrls)
        BootGuard.forgetSources(exclusive)
        _disabledUrls.value = _disabledUrls.value - exclusive.toSet()
        val copyUrls = exclusive.filterNot {
            activeInEitherMode(it) || referencedBySubscribes(it) || referencedByRepo(it)
        }
        if (copyUrls.isNotEmpty()) {
            copyCleanupScope.launch { copyUrls.forEach { removeLocalCopy(it) } }
        }
        refreshSets()
    }

    fun switchSourceSet(id: String) {
        if (loadSourceSets().none { it.id == id }) return
        KV.put(KVKeys.SOURCE_SET_ACTIVE, id)
        refreshSets()
        val enabled = _vodItems.value
            .map { parseSubscribe(it) }
            .filter { it.url !in _setDisabledUrls.value }
        when {
            enabled.isEmpty() -> {
                if (_activeUrl.value.isNotEmpty()) {
                    ApiConfig.get().clearVodConfig()
                    _activeUrl.value = ""
                    AppBootstrap.retry()
                }
            }
            enabled.none { it.url == _activeUrl.value } -> switchToVod(enabled.first())
        }
    }

    fun toggleSetItemEnabled(url: String, enabled: Boolean) {
        val entry = activeSourceSetId() + SUBSCRIBE_SPLIT + url
        val disabled = ArrayList(KV.get(KVKeys.SOURCE_SET_DISABLED, ArrayList<String>()))
        if (enabled) disabled.remove(entry) else if (entry !in disabled) disabled.add(entry)
        KV.put(KVKeys.SOURCE_SET_DISABLED, disabled)
        refreshSets()
    }

    fun moveSetItemUp(url: String) {
        val setId = activeSourceSetId()
        val members = ArrayList(KV.get(KVKeys.SOURCE_SET_MEMBERS, ArrayList<String>()))
        val indices = members.indices.filter { members[it].startsWith(setId + SUBSCRIBE_SPLIT) }
        val position = indices.indexOfFirst {
            members[it].substring(setId.length + SUBSCRIBE_SPLIT.length) == url
        }
        if (position <= 0) return
        val a = indices[position]
        val b = indices[position - 1]
        val tmp = members[a]
        members[a] = members[b]
        members[b] = tmp
        KV.put(KVKeys.SOURCE_SET_MEMBERS, members)
        refreshSets()
    }

    /**
     * 手动保存草稿：关掉/调序/删除只在按保存时才写入，不自动保存，取消不生效。
     * removedUrls 是草稿里点删除的线路：保存后从当前套装移除；
     * 其他套装里还有同一条线路时只移出当前套装，不动别的套装；
     * 哪个套装都不剩了才把订阅条目一并删掉。
     */
    fun applyCustomDraft(
        orderedUrls: List<String>,
        disabledUrls: Set<String>,
        removedUrls: Set<String> = emptySet(),
        renames: Map<String, String> = emptyMap(),
    ) {
        // 草稿是空的又没删任何线路，说明页面没读到线路
        // （旧数据没读回时点过保存），这时绝不能把当前套装的
        // 成员关系清掉，旧数据只增不丢。真想关掉全部线路走开关，
        // orderedUrls 里仍然有地址，不受影响。
        if (orderedUrls.isEmpty() && removedUrls.isEmpty()) return
        val setId = activeSourceSetId()
        val prefix = setId + SUBSCRIBE_SPLIT
        val allMembers = KV.get(KVKeys.SOURCE_SET_MEMBERS, ArrayList<String>())
        val others = allMembers.filterNot { it.startsWith(prefix) }
        // 当前套装里非 PY/JS 的成员（合集入口、普通订阅）不在草稿范围，
        // 保存时保留，不能被线路草稿顺手清掉。
        val byUrl = loadSubscribes(SubscribeMode.Vod)
            .map { parseSubscribe(it) }.associateBy { it.url }
        val preserved = sourceSetMemberUrls(setId).filter { url ->
            url !in orderedUrls && url !in removedUrls &&
                (byUrl[url]?.let { !isCustomSpider(it) } ?: true)
        }
        KV.put(
            KVKeys.SOURCE_SET_MEMBERS,
            ArrayList(others + (orderedUrls + preserved).map { prefix + it }),
        )
        val otherDisabled = KV.get(KVKeys.SOURCE_SET_DISABLED, ArrayList<String>())
            .filterNot { it.startsWith(prefix) }
        val preservedDisabled = sourceSetDisabledUrls(setId).filter { url ->
            url !in orderedUrls && url !in removedUrls &&
                (byUrl[url]?.let { !isCustomSpider(it) } ?: true)
        }
        KV.put(
            KVKeys.SOURCE_SET_DISABLED,
            ArrayList(
                otherDisabled +
                    (disabledUrls.filter { it in orderedUrls } + preservedDisabled)
                        .map { prefix + it },
            ),
        )
        // 编辑站点里改的名字，保存时写回订阅条目。
        val cleanRenames = renames.filterKeys { it in orderedUrls }
            .mapValues { sanitizeConfigText(it.value) }
            .filterValues { it.isNotEmpty() }
        if (removedUrls.isNotEmpty() || cleanRenames.isNotEmpty()) {
            val stillInOtherSets = others
                .map { it.substringAfter(SUBSCRIBE_SPLIT) }.toSet()
            val goneUrls = removedUrls.filter { it !in stillInOtherSets }
            val updated = loadSubscribes(SubscribeMode.Vod)
                .filterNot { parseSubscribe(it).url in goneUrls }
                .map { value ->
                    val item = parseSubscribe(value)
                    val newName = cleanRenames[item.url]
                    if (newName != null) newName + SUBSCRIBE_SPLIT + item.url else value
                }
            KV.put(KVKeys.SUBSCRIBE_LIST, ArrayList(updated))
        }
        refreshSets()
    }

    /**
     * 保存并使用自定义站源：启用的 PY/JS 全部合成一个合集站源再切过去，
     * 每个 PY/JS 是合集里的一条线路，不再一个个单独用。合不了才退回第一个。
     */
    fun saveAndUseCombinedCustom(enabledItems: List<SubscribeSource>): Boolean {
        if (enabledItems.isEmpty()) return false
        val setLabel = loadSourceSets().firstOrNull { it.id == activeSourceSetId() }?.name.orEmpty()
        val combined = buildCombinedCustomConfig(enabledItems.map { it.name to it.url }, setLabel)
        if (combined == null) {
            requestSwitch(enabledItems.first(), true)
            return false
        }
        val (name, api) = combined
        saveSubscribe(SubscribeMode.Vod, name, api)
        addToActiveSet(api)
        refreshSets()
        switchToVod(SubscribeSource(name, api))
        return true
    }

    /** 保存并使用：切到当前套装第一个启用的站源（当前已启用则保持）。 */
    fun saveAndUseActiveSet(): Int {
        val enabled = _vodItems.value
            .map { parseSubscribe(it) }
            .filter { it.url !in _setDisabledUrls.value }
        if (enabled.isNotEmpty() && enabled.none { it.url == _activeUrl.value }) {
            switchToVod(enabled.first())
        }
        return enabled.size
    }

    // ---- 批量导入 ----

    fun batchImportOne(name: String, url: String): BatchImportResult {
        val cleanUrl = sanitizeConfigText(url)
        if (!isSupportedSourceUrl(cleanUrl)) {
            return BatchImportResult(name, cleanUrl, false, str(R.string.config_batch_import_bad_url))
        }
        val existed = loadSubscribes(SubscribeMode.Vod).any { parseSubscribe(it).url == cleanUrl }
        // 批量导入回调的是合集入口：先把合集里面的每条线路登记进
        // 订阅列表和当前套装，自定义站源页才能数到条数
        // （全部/PY/JS 和底部保存并使用 · N 都按线路数），
        // 不然只剩合集一条、被页面过滤掉，数量永远是 0。
        if ("combined_" in cleanUrl) {
            readCombinedLines(cleanUrl).forEach { (lineName, lineUrl) ->
                saveSubscribe(SubscribeMode.Vod, lineName, lineUrl)
                addToActiveSet(lineUrl)
            }
        }
        saveSubscribe(SubscribeMode.Vod, name.ifEmpty { deriveSourceName(cleanUrl) }, cleanUrl)
        addToActiveSet(cleanUrl)
        refreshSets()
        if (_activeUrl.value.isEmpty()) {
            switchToVod(parseSubscribe(_vodItems.value.firstOrNull { parseSubscribe(it).url == cleanUrl } ?: return BatchImportResult(name, cleanUrl, true, "")))
        }
        return BatchImportResult(
            name.ifEmpty { deriveSourceName(cleanUrl) },
            cleanUrl,
            true,
            str(if (existed) R.string.config_batch_import_existed else R.string.config_batch_import_ok),
        )
    }

    fun batchImportText(text: String): List<BatchImportResult> {
        val results = ArrayList<BatchImportResult>()
        val spiderLines = ArrayList<SubscribeSource>()
        text.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parsed = parseBatchLine(line)
            if (parsed == null) {
                results.add(BatchImportResult(line, line, false, str(R.string.config_batch_import_bad_url)))
            } else {
                val lower = parsed.url.lowercase().substringBefore('?').substringBefore(';')
                if (lower.endsWith(".py") || lower.endsWith(".js")) {
                    spiderLines.add(parsed)
                } else {
                    results.add(batchImportOne(parsed.name, parsed.url))
                }
            }
        }
        // 粘贴的多个 PY/JS 地址也合成一个合集站源，每条是一条线路。
        if (spiderLines.isNotEmpty()) {
            val setLabel = loadSourceSets().firstOrNull { it.id == activeSourceSetId() }?.name.orEmpty()
            val combined = buildCombinedCustomConfig(spiderLines.map { it.name to it.url }, setLabel)
            if (combined == null) {
                spiderLines.forEach { results.add(batchImportOne(it.name, it.url)) }
            } else {
                results.add(batchImportOne(combined.first, combined.second))
            }
        }
        return results
    }

    private fun isSupportedSourceUrl(url: String): Boolean =
        url.startsWith("http://") || url.startsWith("https://") ||
            url.startsWith("clan://") || url.startsWith("file://")

    private fun deriveSourceName(url: String): String {
        val tail = url.substringBefore('?').substringBefore(';').trimEnd('/')
            .substringAfterLast('/')
        val base = tail.substringBeforeLast('.').ifEmpty { tail }
        return base.ifEmpty { url.substringAfter("://").substringBefore('/') }
    }

    private fun parseBatchLine(line: String): SubscribeSource? {
        val separators = listOf(SUBSCRIBE_SPLIT, "|", ",")
        for (separator in separators) {
            val index = line.indexOf(separator)
            if (index > 0) {
                val name = sanitizeConfigText(line.substring(0, index))
                val url = sanitizeConfigText(line.substring(index + separator.length))
                if (isSupportedSourceUrl(url)) return SubscribeSource(name, url)
                val swappedName = sanitizeConfigText(line.substring(index + separator.length))
                val swappedUrl = sanitizeConfigText(line.substring(0, index))
                if (isSupportedSourceUrl(swappedUrl)) return SubscribeSource(swappedName, swappedUrl)
            }
        }
        val parts = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val urlPart = parts.firstOrNull { isSupportedSourceUrl(it) } ?: return null
        val name = parts.filter { it != urlPart }.joinToString(" ")
        return SubscribeSource(name.ifEmpty { deriveSourceName(urlPart) }, urlPart)
    }

    fun commitEdit(vod: Boolean, target: SubscribeSource, name: String, url: String) {
        if (url.isEmpty()) return
        val mode = if (vod) SubscribeMode.Vod else SubscribeMode.Live
        val newValue = (name.ifEmpty { url }) + SUBSCRIBE_SPLIT + url
        val oldValue = _selected.value.firstOrNull { parseSubscribe(it).url == target.url }
        val updated = updateSubscribe(mode, target, name, url)
        if (vod) {
            if (target.url != url) {
                listOf(KVKeys.SOURCE_SET_MEMBERS, KVKeys.SOURCE_SET_DISABLED).forEach { key ->
                    val entries = KV.get(key, ArrayList<String>()).map { entry ->
                        val setId = entry.substringBefore(SUBSCRIBE_SPLIT)
                        val entryUrl = entry.substringAfter(SUBSCRIBE_SPLIT)
                        if (entryUrl == target.url) setId + SUBSCRIBE_SPLIT + url else entry
                    }
                    KV.put(key, ArrayList(entries.distinct()))
                }
            }
            refreshSets()
        } else {
            _liveItems.value = updated
        }
        if (oldValue != null) _selected.value = _selected.value - oldValue + newValue
        closeEdit()
        val item = parseSubscribe(newValue)
        if (vod) {
            if (target.url == _activeUrl.value && url != _activeUrl.value) switchToVod(item)
        } else if (!_liveFollow.value && target.url == _liveActiveUrl.value && url != _liveActiveUrl.value) {
            switchToLive(item)
        }
    }

    private fun applyVodSource(item: SubscribeSource): Boolean =
        AppBootstrap.switchVodSubscription(item.url)

    private fun applyLiveSource(item: SubscribeSource) {
        ConfigRepository.switchLiveSource(item.url)
    }

    private fun applyLiveFollowVod() {
        ConfigRepository.switchLiveSource("")
    }

    private fun subscribeKeyOf(mode: SubscribeMode): String = when (mode) {
        SubscribeMode.Vod -> KVKeys.SUBSCRIBE_LIST
        SubscribeMode.Live -> KVKeys.LIVE_SUBSCRIBE_LIST
    }

    private fun loadSubscribes(mode: SubscribeMode): List<String> =
        KV.get(subscribeKeyOf(mode), ArrayList<String>()).toList()

    private fun saveSubscribe(mode: SubscribeMode, name: String, url: String): List<String> {
        val value = (name.ifEmpty { url }) + SUBSCRIBE_SPLIT + url
        val list = ArrayList(loadSubscribes(mode))
        val existIndex = list.indexOfFirst { parseSubscribe(it).url == url }
        if (existIndex >= 0) list[existIndex] = value else list.add(value)
        KV.put(subscribeKeyOf(mode), list)
        return list
    }

    private fun updateSubscribe(mode: SubscribeMode, original: SubscribeSource, name: String, url: String): List<String> {
        val value = (name.ifEmpty { url }) + SUBSCRIBE_SPLIT + url
        val list = ArrayList(loadSubscribes(mode))
        val index = list.indexOfFirst { parseSubscribe(it).url == original.url }
        if (index < 0) return list
        list[index] = value
        val dupIndex = list.indexOfFirst { it != value && parseSubscribe(it).url == url }
        if (dupIndex >= 0) list.removeAt(dupIndex)
        KV.put(subscribeKeyOf(mode), list)
        return list
    }

    companion object {
        fun defaultFactory(): ViewModelProvider.Factory = viewModelFactory {
            initializer { ConfigManageViewModel { TmdbApi.DefaultTmdbClient() } }
        }
    }
}
