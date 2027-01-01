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
import com.github.avbox.osc.io.CustomPyStore
import com.github.avbox.osc.io.PyLine
import com.github.avbox.osc.io.PySet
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

/**
 * 点播订阅列表：普通订阅 + 每套自定义 PY 的一个合集入口。
 * 单条 PY 线路只存在合集的线路清单里，绝不进这个列表，
 * 所以选源时只看到一个合集源，源里面切换的是 PY 线路。
 */
internal fun vodSubscribes(): List<SubscribeSource> {
    CustomPyStore.ensureSynced()
    return KV.get(KVKeys.SUBSCRIBE_LIST, ArrayList<String>()).map { parseSubscribe(it) }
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
    private val _pySets = MutableStateFlow<List<PySet>>(emptyList())
    val pySets = _pySets.asStateFlow()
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
        CustomPyStore.ensureSynced()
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
        if (vod) {
            // 删的是合集入口：整套合集一起删（只剩一套时清空它的线路），
            // 不能只删入口留下线路清单，下次同步又冒出来。
            val (sets, _) = CustomPyStore.load()
            targetUrls.forEach { url ->
                sets.firstOrNull { it.combinedUrl == url }?.let { set ->
                    if (sets.size > 1) CustomPyStore.deleteSet(set.id)
                    else CustomPyStore.updateLines(set.id, emptyList())
                }
            }
        }
        val remaining = items.filterNot { parseSubscribe(it).url in targetUrls }
        KV.put(subscribeKeyOf(mode), ArrayList(remaining))
        BootGuard.forgetSources(targetUrls)
        _disabledUrls.value = _disabledUrls.value - targetUrls
        val copyUrls = targetUrls.filterNot {
            activeInEitherMode(it) || referencedBySubscribes(it) || referencedByRepo(it)
        }
        if (copyUrls.isNotEmpty()) {
            copyCleanupScope.launch { copyUrls.forEach { removeLocalCopy(it) } }
        }
        if (vod) {
            refreshSets()
            if (_vodItems.value.isEmpty()) {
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
        if (vod && (CustomPyStore.isSpiderLine(name, url) || CustomPyStore.isCombinedEntry(url))) {
            // 单条 PY 或合集都进当前合集的线路清单，不单独进订阅列表。
            addLinesToActiveSet(name, url)
            if (_vodItems.value.size == 1) switchToVod(parseSubscribe(_vodItems.value.first()))
            return
        }
        val mode = if (vod) SubscribeMode.Vod else SubscribeMode.Live
        val newItems = saveSubscribe(mode, name, url)
        if (vod) {
            refreshSets()
            if (_vodItems.value.size == 1) switchToVod(parseSubscribe(_vodItems.value.first()))
        } else {
            _liveItems.value = newItems
            if (newItems.size == 1) switchToLive(parseSubscribe(newItems.first()))
        }
    }

    fun addLocalSource(name: String, url: String): Boolean {
        val (sets, activeId) = CustomPyStore.load()
        val existed = sets.firstOrNull { it.id == activeId }
            ?.lines?.any { it.url == url } == true ||
            loadSubscribes(SubscribeMode.Vod).any { parseSubscribe(it).url == url }
        addLinesToActiveSet(name, url)
        return existed
    }

    /** 把一条 PY 线路（或一个合集里的全部线路）加进当前合集清单。 */
    private fun addLinesToActiveSet(name: String, url: String) {
        val (_, activeId) = CustomPyStore.load()
        if (CustomPyStore.isCombinedEntry(url)) {
            CustomPyStore.addLines(
                activeId,
                readCombinedLines(url).map { (n, u) -> PyLine(n, u, true) },
            )
        } else {
            CustomPyStore.addLines(activeId, listOf(PyLine(name.ifEmpty { url }, url, true)))
        }
        refreshSets()
    }

    // ---- 自定义 PY 合集：一套 = 一份线路清单，对外只有一个源 ----

    private fun refreshSets() {
        val (sets, activeId) = CustomPyStore.ensureSynced()
        _pySets.value = sets
        _sourceSets.value = sets.map { SourceSet(it.id, it.name) }
        _activeSetId.value = activeId
        _setDisabledUrls.value = sets.firstOrNull { it.id == activeId }
            ?.lines?.filterNot { it.enabled }?.map { it.url }?.toSet() ?: emptySet()
        _vodItems.value = loadSubscribes(SubscribeMode.Vod)
    }

    fun createSourceSet(name: String) {
        val cleanName = sanitizeConfigText(name).ifEmpty {
            str(R.string.config_source_set_numbered, _pySets.value.size + 1)
        }
        CustomPyStore.createSet(cleanName)
        refreshSets()
    }

    fun renameSourceSet(id: String, name: String) {
        val cleanName = sanitizeConfigText(name)
        if (cleanName.isEmpty()) return
        CustomPyStore.renameSet(id, cleanName)
        refreshSets()
    }

    fun deleteSourceSet(id: String) {
        if (_pySets.value.size <= 1) {
            _toastEvent.value = str(R.string.config_source_set_delete_denied)
            return
        }
        val deletedUrl = _pySets.value.firstOrNull { it.id == id }?.combinedUrl.orEmpty()
        CustomPyStore.deleteSet(id)
        refreshSets()
        if (deletedUrl.isNotEmpty() && deletedUrl == _activeUrl.value) {
            _vodItems.value.firstOrNull()?.let { switchToVod(parseSubscribe(it)) }
        }
    }

    /** 切到另一套编辑（影视一套、音乐一套），不换正在用的源。 */
    fun switchSourceSet(id: String) {
        CustomPyStore.switchActive(id)
        refreshSets()
    }

    /**
     * 手动保存草稿：顺序/开关/删除/改名写回当前合集的线路清单，
     * 然后重新合成一个源。取消不调用，草稿丢弃。
     * 草稿为空又没删任何线路时不写，防止页面没读到数据时把线路清掉。
     */
    fun applyCustomDraft(
        orderedUrls: List<String>,
        disabledUrls: Set<String>,
        removedUrls: Set<String> = emptySet(),
        renames: Map<String, String> = emptyMap(),
    ) {
        if (orderedUrls.isEmpty() && removedUrls.isEmpty()) return
        val (sets, activeId) = CustomPyStore.load()
        val set = sets.firstOrNull { it.id == activeId } ?: return
        val byUrl = set.lines.associateBy { it.url }
        val lines = orderedUrls
            .filter { it !in removedUrls }
            .mapNotNull { url ->
                byUrl[url]?.copy(
                    name = renames[url]?.let { sanitizeConfigText(it) }
                        ?.ifEmpty { null } ?: byUrl[url]!!.name,
                    enabled = url !in disabledUrls,
                )
            }
        // 草稿里没有的旧线路（比如刚导入还没进草稿的）保留在后面，不丢。
        val kept = set.lines.filter { it.url !in orderedUrls && it.url !in removedUrls }
        CustomPyStore.updateLines(activeId, lines + kept)
        refreshSets()
    }

    /**
     * 保存并使用：切到当前合集这一个源。源里面每条 PY 是一条线路，
     * 详情/播放换线路就是换 PY，和平时一个站源多条线路一个意思。
     */
    fun saveAndUseCombinedCustom(enabledItems: List<SubscribeSource>): Boolean {
        val (sets, activeId) = CustomPyStore.ensureSynced()
        val set = sets.firstOrNull { it.id == activeId } ?: return false
        if (set.combinedUrl.isEmpty()) return false
        refreshSets()
        switchToVod(SubscribeSource(set.combinedName, set.combinedUrl))
        return true
    }

    // ---- 批量导入：PY 文件直接进当前合集的线路清单 ----

    fun batchImportOne(name: String, url: String): BatchImportResult {
        val cleanUrl = sanitizeConfigText(url)
        if (!isSupportedSourceUrl(cleanUrl)) {
            return BatchImportResult(name, cleanUrl, false, str(R.string.config_batch_import_bad_url))
        }
        val (sets, activeId) = CustomPyStore.load()
        val activeSet = sets.firstOrNull { it.id == activeId }
        val existed = when {
            CustomPyStore.isCombinedEntry(cleanUrl) -> {
                val lines = readCombinedLines(cleanUrl)
                lines.isNotEmpty() && lines.all { (_, u) ->
                    activeSet?.lines?.any { it.url == u } == true
                }
            }
            CustomPyStore.isSpiderLine(name, cleanUrl) ->
                activeSet?.lines?.any { it.url == cleanUrl } == true
            else -> loadSubscribes(SubscribeMode.Vod).any { parseSubscribe(it).url == cleanUrl }
        }
        when {
            CustomPyStore.isCombinedEntry(cleanUrl) ||
                CustomPyStore.isSpiderLine(name, cleanUrl) ->
                addLinesToActiveSet(name.ifEmpty { deriveSourceName(cleanUrl) }, cleanUrl)
            else -> {
                saveSubscribe(SubscribeMode.Vod, name.ifEmpty { deriveSourceName(cleanUrl) }, cleanUrl)
                refreshSets()
            }
        }
        if (_activeUrl.value.isEmpty()) {
            _vodItems.value.firstOrNull()?.let { switchToVod(parseSubscribe(it)) }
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
        // 粘贴的多个 PY/JS 地址直接进当前合集清单，每条是一条线路。
        if (spiderLines.isNotEmpty()) {
            val (_, activeId) = CustomPyStore.load()
            val added = CustomPyStore.addLines(
                activeId,
                spiderLines.map { PyLine(it.name, it.url, true) },
            )
            refreshSets()
            spiderLines.forEach { line ->
                results.add(
                    BatchImportResult(
                        line.name, line.url, true,
                        str(
                            if (added > 0) R.string.config_batch_import_ok
                            else R.string.config_batch_import_existed
                        ),
                    ),
                )
            }
            if (_activeUrl.value.isEmpty()) {
                _vodItems.value.firstOrNull()?.let { switchToVod(parseSubscribe(it)) }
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
        if (vod && CustomPyStore.isCombinedEntry(target.url)) {
            // 合集入口不能改地址；改名就是改套装名，线路在自定义站源里编辑。
            val (sets, _) = CustomPyStore.load()
            sets.firstOrNull { it.combinedUrl == target.url }?.let { set ->
                if (name.isNotBlank()) CustomPyStore.renameSet(set.id, sanitizeConfigText(name))
            }
            refreshSets()
            closeEdit()
            return
        }
        val mode = if (vod) SubscribeMode.Vod else SubscribeMode.Live
        val newValue = (name.ifEmpty { url }) + SUBSCRIBE_SPLIT + url
        val oldValue = _selected.value.firstOrNull { parseSubscribe(it).url == target.url }
        val updated = updateSubscribe(mode, target, name, url)
        if (vod) {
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
