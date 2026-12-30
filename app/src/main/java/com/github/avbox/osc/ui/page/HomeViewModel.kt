package com.github.avbox.osc.ui.page

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.avbox.osc.R
import com.github.avbox.osc.api.AppBootstrap
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.api.SortAdjuster
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.sourcedata.SourceRuntimeState
import com.github.avbox.osc.sourcedata.SourceViewModel
import com.github.avbox.osc.boot.BootGuard
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.ui.components.toVodInfo
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class HomeViewModel : ViewModel(), TmdbPosterCache {

    override fun tmdbCachedPoster(name: String?, year: Int, altName: String?): String? =
        TmdbPoster.cachedPoster(name, year, altName)

    private fun str(resId: Int, vararg args: Any): String {
        val context = AppContextHolder.context() ?: return ""
        return LanguageManager.localized(context).getString(resId, *args)
    }

    sealed interface PartitionState {
        data object Idle : PartitionState
        data object Loading : PartitionState
        data object Empty : PartitionState
        data object Ready : PartitionState
        data object Error : PartitionState
    }

    data class Partition(
        val sort: MovieSort.SortData,
        val state: PartitionState,
        val videos: List<Movie.Video>,
        val nextPage: Int,
        val maxPage: Int,
        val errorMsg: String? = null,
    ) {
        companion object {
            const val FIRST_PAGE = 1
        }

        val hasMore: Boolean get() = !(maxPage > 0 && nextPage > maxPage)
    }

    data class Rec(val state: PartitionState, val videos: List<Movie.Video>)

    companion object {
        const val HERO_VIDEO_COUNT = 5
    }

    private val _currentSource = MutableStateFlow<SourceBean?>(null)
    val currentSource = _currentSource.asStateFlow()
    private val _sources = MutableStateFlow<List<SourceBean>>(emptyList())
    val sources = _sources.asStateFlow()
    private val _subscribeItems = MutableStateFlow<List<SubscribeSource>>(emptyList())
    val subscribeItems = _subscribeItems.asStateFlow()
    private val _activeSubscribeIndex = MutableStateFlow(-1)
    val activeSubscribeIndex = _activeSubscribeIndex.asStateFlow()
    private val _allSorts = MutableStateFlow<List<MovieSort.SortData>>(emptyList())
    val allSorts = _allSorts.asStateFlow()
    private val _sorts = MutableStateFlow<List<MovieSort.SortData>>(emptyList())
    val sorts = _sorts.asStateFlow()
    private val _rec = MutableStateFlow(Rec(PartitionState.Loading, emptyList()))
    val rec = _rec.asStateFlow()
    private val _partitions = MutableStateFlow<List<Partition>>(emptyList())
    val partitions = _partitions.asStateFlow()

    private val _pageLoading = MutableStateFlow(true)
    val pageLoading = _pageLoading.asStateFlow()
    private val sortsLoaded = MutableStateFlow(false)
    private val bootReady = MutableStateFlow(false)
    private val _pageErrorEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val pageErrorEvents: SharedFlow<String> = _pageErrorEvents.asSharedFlow()

    private val _sortLoadFailed = MutableStateFlow(false)
    val sortLoadFailed = _sortLoadFailed.asStateFlow()
    private var sortRetried = false
    private val listRetried = HashSet<String>()

    private val scope = viewModelScope
    private val sortViewModel = SourceViewModel()
    private val actionViewModel = SourceViewModel()
    private val recViewModel = SourceViewModel()
    private val loaders = HashMap<String, PartitionLoader>()
    private val loadSemaphore = Semaphore(2)
    private var loadGeneration = 0
    private var loadingSourceKey: String? = null
    private var configReloading = false
    private var watchdogJob: Job? = null

    private val _activeSortId = MutableStateFlow<String?>(null)
    val activeSortId: StateFlow<String?> = _activeSortId.asStateFlow()

    var defaultLiveLaunched = false
        private set

    var lastBackTime = 0L
        private set

    fun markDefaultLiveLaunched() {
        defaultLiveLaunched = true
    }

    fun onBackPressedOnce(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastBackTime < 2000) return true
        lastBackTime = now
        return false
    }

    suspend fun isVideoCollected(video: Movie.Video): Boolean = withContext(Dispatchers.IO) {
        AppGraph.collectRepository.isVodCollect(video.sourceKey, video.id)
    }

    fun toggleVideoCollect(video: Movie.Video, toCollect: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (toCollect) {
                AppGraph.collectRepository.insertVodCollect(video.sourceKey, toVodInfo(video))
            } else {
                AppGraph.collectRepository.deleteVodCollect(video.sourceKey, toVodInfo(video))
            }
        }
    }

    private val _actionMessages = MutableSharedFlow<String>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val actionMessages: SharedFlow<String> = _actionMessages.asSharedFlow()

    init {
        scope.launch { sortViewModel.sortResult.flow.collect { onSortResult(it) } }
        scope.launch { recViewModel.sortResult.flow.collect { onRecResult(it) } }
        scope.launch {
            actionViewModel.actionResult.flow.collect { json ->
                val msg = json?.optString("msg").orEmpty()
                if (msg.isNotEmpty()) _actionMessages.tryEmit(msg)
            }
        }
        scope.launch {
            AppBootstrap.subscriptionCid.drop(1).collect {
                configReloading = true
                reload()
            }
        }
        _sources.value = ApiConfig.get().switchSourceBeanList()
        _currentSource.value = ApiConfig.get().homeSourceBean()
        refreshSubscribes()
        // 冷启动期限独立看门狗：配置加载/Boot 一直不 Ready 时也要切失败态，
        // 不能只在 loadHome 里启动（Boot 卡住时 loadHome 永远不被调用，
        // 首页就无限黑屏转圈）。
        armWatchdog()
        scope.launch {
            AppBootstrap.state.collect {
                bootReady.value = it is AppBootstrap.Boot.Ready
                if (it is AppBootstrap.Boot.Ready) {
                    configReloading = false
                    loadHome()
                } else if (it is AppBootstrap.Boot.Error) {
                    // 配置加载失败：停转圈出页面内失败态，不弹窗，
                    // 不让 pageLoading 永远 true 把首页盖成黑屏。
                    if (_rec.value.state == PartitionState.Loading) {
                        _rec.value = Rec(PartitionState.Error, emptyList())
                    }
                    _sortLoadFailed.value = true
                    _pageLoading.value = false
                }
            }
        }
        scope.launch {
            combine(bootReady, rec, sortsLoaded) { ready, r, loaded ->
                ready && loaded && r.state != PartitionState.Loading
            }.collect { ready ->
                if (ready && _pageLoading.value) {
                    _pageLoading.value = false
                }
            }
        }
    }

    override fun onCleared() {
        val staleLoaders = ArrayList(loaders.values)
        loaders.clear()
        staleLoaders.forEach { it.release() }
    }

    fun reload() {
        AppLog.i("echo--sort-reload")
        SourceRuntimeState.clearRuntimeCache()
        loadHome()
    }

    fun switchSource(bean: SourceBean) {
        AppLog.i("echo--sort-switch: key=${bean.key}")
        ApiConfig.get().setSourceBean(bean)
        _currentSource.value = bean
        loadHome()
    }

    fun isSubscribeDisabled(item: SubscribeSource): Boolean = BootGuard.isDisabledSource(item.url)

    fun switchSubscribe(item: SubscribeSource) {
        AppBootstrap.switchVodSubscription(item.url)
    }

    fun refreshSubscribes() {
        val items = vodSubscribes()
        val active = KV.get(KVKeys.API_URL, "")
        _subscribeItems.value = items
        _activeSubscribeIndex.value = items.indexOfFirst {
            it.url == active || HistoryHelper.isApiLineSourceOf(it.url, active)
        }
    }

    fun loadHome() {
        _sources.value = ApiConfig.get().switchSourceBeanList()
        refreshSubscribes()
        val home = ApiConfig.get().homeSourceBean()
        loadingSourceKey = if (home.key.isNullOrEmpty()) null else home.key
        AppLog.i("echo--sort-loadHome: key=${loadingSourceKey} name=${home.name} srcCount=${_sources.value.size}")
        _currentSource.value = home
        if (_sources.value.isEmpty()) {
            // 没源（没缓存/配置还没拉到）：直接出空状态页，不转圈等看门狗；
            // 后台补拉成功发 Ready 会再走 loadHome 补齐
            watchdogJob?.cancel()
            _pageLoading.value = false
            sortsLoaded.value = true
            _sortLoadFailed.value = false
            _rec.value = Rec(PartitionState.Empty, emptyList())
            _partitions.value = emptyList()
            val staleLoaders = ArrayList(loaders.values)
            loaders.clear()
            staleLoaders.forEach { it.release() }
            loadGeneration++
            return
        }
        _pageLoading.value = true
        sortsLoaded.value = false
        _sortLoadFailed.value = false
        sortRetried = false
        listRetried.clear()
        _rec.value = Rec(PartitionState.Loading, emptyList())
        _partitions.value = emptyList()
        val staleLoaders = ArrayList(loaders.values)
        loaders.clear()
        staleLoaders.forEach { it.release() }
        loadGeneration++
        armWatchdog()
        sortViewModel.getSort(loadingSourceKey, HomeSettings.layout == HomeSettings.HomeLayout.Horizontal)
    }

    private fun onHomeLoadTimeout(graceExpired: Boolean = false) {
        val recLoading = _rec.value.state == PartitionState.Loading
        val partitionLoading = _partitions.value.any { it.state == PartitionState.Loading }
        if (!recLoading && !partitionLoading && !_pageLoading.value) return
        // 两段式看门狗：15 秒先停全屏转圈让已加载栏目（历史/平台/榜单）
        // 露出来；Boot 已就绪、源站分类/分区还在加载或自动重试中时
        // （getSort 单次期限 15 秒、失败自动重试一次，最长约 30 秒），
        // 不立刻判失败挂「加载失败」行，宽限再 15 秒，仍没回来才判失败。
        // Boot 本身没就绪（配置卡住）不宽限，15 秒照常出失败态。
        if (!graceExpired && bootReady.value &&
            (recLoading || partitionLoading || !sortsLoaded.value)
        ) {
            _pageLoading.value = false
            val gen = loadGeneration
            watchdogJob?.cancel()
            watchdogJob = scope.launch {
                delay(15_000)
                if (gen == loadGeneration) onHomeLoadTimeout(graceExpired = true)
            }
            return
        }
        // 分类一直没回来（getSort 不发射/Boot 不 Ready）：明确失败态+重试入口
        if (!sortsLoaded.value) {
            _sortLoadFailed.value = true
            sortsLoaded.value = true
        }
        if (recLoading) {
            _rec.value = Rec(PartitionState.Error, emptyList())
        }
        if (partitionLoading) {
            _partitions.value = _partitions.value.map { p ->
                if (p.state == PartitionState.Loading) p.copy(state = PartitionState.Error) else p
            }
        }
        _pageErrorEvents.tryEmit(
            if (recLoading) str(R.string.home_load_failed)
            else str(R.string.home_load_partial_timeout)
        )
        _pageLoading.value = false
    }

    fun retryPartition(partition: Partition) {
        if (partition.state != PartitionState.Error) return
        listRetried.remove(partition.sort.id)
        _partitions.value = _partitions.value.map {
            if (it.sort.id == partition.sort.id) it.copy(state = PartitionState.Loading) else it
        }
        requestPartition(partition, Partition.FIRST_PAGE)
    }

    fun retrySort() {
        val key = loadingSourceKey ?: run { reload(); return }
        AppLog.i("echo--sort-manual-retry: key=$key")
        _sortLoadFailed.value = false
        sortRetried = true
        _rec.value = Rec(PartitionState.Loading, emptyList())
        sortsLoaded.value = false
        _pageLoading.value = true
        armWatchdog()
        sortViewModel.getSort(key, HomeSettings.layout == HomeSettings.HomeLayout.Horizontal)
    }

    fun ensureLoaded(sortId: String) {
        _activeSortId.value = sortId
        val current = _partitions.value.firstOrNull { it.sort.id == sortId } ?: return
        if (current.state != PartitionState.Idle) return
        _partitions.value = _partitions.value.map {
            if (it.sort.id == sortId) it.copy(state = PartitionState.Loading) else it
        }
        requestPartition(current, Partition.FIRST_PAGE)
    }

    fun onLayoutChanged() {
        if (HomeSettings.layout != HomeSettings.HomeLayout.Horizontal) return
        val idle = _partitions.value.filter { it.state == PartitionState.Idle }
        if (idle.isNotEmpty()) {
            _partitions.value = _partitions.value.map {
                if (it.state == PartitionState.Idle) it.copy(state = PartitionState.Loading) else it
            }
            idle.forEach { p -> requestPartition(p, Partition.FIRST_PAGE) }
        }
        val key = loadingSourceKey
        val hasRecSort = _allSorts.value.any { it.id == "my0" }
        if (key != null && hasRecSort && _rec.value.videos.isEmpty() &&
            _rec.value.state != PartitionState.Loading
        ) {
            _rec.value = Rec(PartitionState.Loading, emptyList())
            recViewModel.getSort(key, true)
        }
    }

    private fun onSortResult(absXml: AbsSortXml?) {
        val key = loadingSourceKey
        if (key == null) {
            AppLog.i("echo--sort-null-key: srcName=${_currentSource.value?.name} srcCount=${_sources.value.size} absXml=${absXml != null} reloading=$configReloading")
            if (configReloading) return
            _rec.value = Rec(PartitionState.Empty, emptyList())
            _partitions.value = emptyList()
            _sorts.value = emptyList()
            _allSorts.value = emptyList()
            sortsLoaded.value = true
            _pageLoading.value = false
            return
        }
        if (absXml?.sourceKey != null && absXml.sourceKey != key) {
            AppLog.i("echo--sort-stale-drop: key=$key absKey=${absXml.sourceKey}")
            return
        }

        if (absXml != null && absXml.loadFailed) {
            if (!sortRetried) {
                sortRetried = true
                AppLog.i("echo--sort-retry: src=$key")
                sortViewModel.getSort(key, HomeSettings.layout == HomeSettings.HomeLayout.Horizontal)
                return
            }
            AppLog.i("echo--sort-failed: src=$key")
            _sortLoadFailed.value = true
            _rec.value = Rec(PartitionState.Empty, emptyList())
            _partitions.value = emptyList()
            _sorts.value = emptyList()
            _allSorts.value = emptyList()
            sortsLoaded.value = true
            // 分类已判定失败：直接停全屏转圈出失败态，不只靠
            // bootReady 组合条件解除（加源路径下状态交错时可能漏解除）
            _pageLoading.value = false
            return
        }

        AppLog.i("echo--sort-result: src=$key hasClasses=${absXml?.classes?.sortList != null} sortSize=${absXml?.classes?.sortList?.size}")
        val sortList = absXml?.classes?.sortList
        val adjusted = if (sortList != null) {
            SortAdjuster.adjustSort(key, sortList, true)
        } else {
            SortAdjuster.adjustSort(key, ArrayList(), true)
        }
        _allSorts.value = adjusted

        val recSort = adjusted.firstOrNull { it.id == "my0" }
        if (recSort != null) {
            loadRec(absXml)
        } else {
            _rec.value = Rec(PartitionState.Empty, emptyList())
        }

        val visible = adjusted.filter { it.id != "my0" }
        if (visible.isEmpty() && absXml != null && absXml.videoList.isNullOrEmpty()) {
            if (!sortRetried) {
                sortRetried = true
                AppLog.i("echo--sort-empty-retry: src=$key sortSize=${absXml.classes?.sortList?.size}")
                val gen = loadGeneration
                scope.launch {
                    delay(2000)
                    if (loadingSourceKey == key && loadGeneration == gen) {
                        sortViewModel.getSort(key, HomeSettings.layout == HomeSettings.HomeLayout.Horizontal)
                    }
                }
                return
            }
            AppLog.i("echo--sort-empty-final: src=$key sortSize=${absXml.classes?.sortList?.size}")
            _sortLoadFailed.value = true
            _rec.value = Rec(PartitionState.Empty, emptyList())
            _partitions.value = emptyList()
            _sorts.value = emptyList()
            _allSorts.value = emptyList()
            sortsLoaded.value = true
            // 分类已判定失败：直接停全屏转圈出失败态，不只靠
            // bootReady 组合条件解除（加源路径下状态交错时可能漏解除）
            _pageLoading.value = false
            return
        }
        _sorts.value = visible
        // 分类成功回来（含看门狗判失败后自动重试迟到成功）：清失败行，
        // 否则分区都出来了顶部还挂一行「加载失败，请检查网络」。
        _sortLoadFailed.value = false
        val vertical = HomeSettings.layout == HomeSettings.HomeLayout.Vertical
        val active = _activeSortId.value?.takeIf { id -> visible.any { it.id == id } } ?: visible.firstOrNull()?.id
        _activeSortId.value = active
        val newPartitions = visible.map { sort ->
            if (vertical && sort.id != active) {
                Partition(sort, PartitionState.Idle, emptyList(), Partition.FIRST_PAGE, 0)
            } else {
                Partition(sort, PartitionState.Loading, emptyList(), Partition.FIRST_PAGE, 0)
            }
        }
        _partitions.value = newPartitions
        AppLog.i("echo--sort-partitions: n=${newPartitions.size}")
        sortsLoaded.value = true
        newPartitions
            .filter { it.state == PartitionState.Loading }
            .forEach { p -> requestPartition(p, Partition.FIRST_PAGE) }
    }

    private fun loadRec(absXml: AbsSortXml?) {
        val videos = absXml?.videoList ?: emptyList()
        _rec.value = if (videos.isEmpty()) Rec(PartitionState.Empty, videos) else Rec(PartitionState.Ready, videos)
    }

    private fun onRecResult(absXml: AbsSortXml?) {
        val key = loadingSourceKey ?: return
        if (absXml?.sourceKey != null && absXml.sourceKey != key) return
        loadRec(absXml)
    }

    private class LoaderResult(val stale: Boolean, val absXml: AbsXml?)

    private fun armWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            // 冷启动/整页加载总期限 15 秒：到点必出内容或失败态，不无限转圈。
            // 分区逐个启动不再重置（旧版每启动一个分区就重置 20 秒，
            // 分区慢慢一个个超时启动时转圈被无限续命）。
            delay(15_000)
            onHomeLoadTimeout()
        }
    }

    private fun requestPartition(current: Partition, page: Int) {
        val generation = loadGeneration
        val sourceKey = loadingSourceKey
        val loader = loaders.getOrPut(current.sort.id.orEmpty()) { PartitionLoader(sourceKey, current.sort) }
        scope.launch {
            loadSemaphore.withPermit {
                if (generation != loadGeneration || loader.released || loader.sourceKey != loadingSourceKey) return@withPermit
                // 源站请求加超时兜底：蜘蛛源/站点挂住不回结果时，
                // 不能把 loadSemaphore(2) 的名额永久占死、连带所有分区
                // 和重试都排队打不开。超时按失败走原有重试一次逻辑。
                val result = withTimeoutOrNull(30_000) {
                    suspendCancellableCoroutine<LoaderResult> { cont ->
                        loader.request(page) { r -> if (cont.isActive) cont.resume(r) }
                    }
                } ?: LoaderResult(stale = false, absXml = null)
                if (!result.stale) {
                    applyPartitionResult(current.sort.id.orEmpty(), page, result.absXml)
                }
            }
        }
    }

    private fun applyPartitionResult(sortId: String, page: Int, absXml: AbsXml?) {
        if (absXml == null && page == Partition.FIRST_PAGE) {
            if (listRetried.add(sortId)) {
                AppLog.i("echo--list-retry: sort=$sortId pg=$page")
                val current = _partitions.value.firstOrNull { it.sort.id == sortId } ?: return
                requestPartition(current, Partition.FIRST_PAGE)
            } else {
                AppLog.i("echo--list-failed: sort=$sortId pg=$page")
                _partitions.value = _partitions.value.map { p ->
                    if (p.sort.id == sortId) p.copy(state = PartitionState.Error) else p
                }
            }
            return
        }
        val videos = absXml?.movie?.videoList ?: emptyList()
        AppLog.i("echo--list-result: src=${loadingSourceKey} sort=$sortId pg=$page n=${videos.size}")
        var maxPage = absXml?.movie?.pagecount ?: 0
        val errorMsg = absXml?.msg?.takeIf { it.isNotEmpty() }
        if (videos.isEmpty() && page == Partition.FIRST_PAGE && errorMsg != null) {
            _pageErrorEvents.tryEmit(errorMsg)
        }
        _partitions.value = _partitions.value.map { p ->
            if (p.sort.id != sortId) {
                p
            } else if (videos.isEmpty() && page == Partition.FIRST_PAGE) {
                Partition(p.sort, PartitionState.Empty, emptyList(), Partition.FIRST_PAGE, maxPage, errorMsg)
            } else {
                // 去重合并 + 翻页终止(空页/整页重复/不足一页/已达 total)
                val base = if (page == 0 || page == Partition.FIRST_PAGE) emptyList() else p.videos
                val seen = HashSet<String>()
                val merged = ArrayList<Movie.Video>()
                for (video in base + videos) {
                    val key = video.id?.takeIf { it.isNotEmpty() }
                        ?: ((video.name ?: "") + "|" + (video.pic ?: ""))
                    if (seen.add(key)) merged.add(video)
                }
                val pageSize = absXml?.movie?.pagesize ?: 0
                val total = absXml?.movie?.recordcount ?: 0
                val exhausted = videos.isEmpty() || merged.size <= base.size ||
                    (maxPage <= 0 && pageSize > 0 && videos.size < pageSize) ||
                    (total > 0 && merged.size >= total)
                val effectiveMax = if (exhausted && (maxPage <= 0 || maxPage > page)) page else maxPage
                Partition(p.sort, PartitionState.Ready, merged, page + 1, effectiveMax)
            }
        }
        fillRecFromPartition()
    }

    private fun fillRecFromPartition() {
        if (_rec.value.videos.isNotEmpty()) return
        val first = _partitions.value.firstOrNull {
            it.state == PartitionState.Ready && it.videos.isNotEmpty()
        } ?: return
        _rec.value = Rec(PartitionState.Ready, first.videos.take(HERO_VIDEO_COUNT))
    }

    fun loadMorePartition(partition: Partition) {
        if (partition.state != PartitionState.Ready || !partition.hasMore) return
        val loader = loaders[partition.sort.id] ?: return
        if (loader.busy) return
        requestPartition(partition, partition.nextPage)
    }

    fun applyFilter(partition: Partition, filterSelect: Map<String, String>) {
        partition.sort.filterSelect = HashMap(filterSelect)
        _partitions.value = _partitions.value.map {
            if (it.sort.id == partition.sort.id) {
                Partition(it.sort, PartitionState.Loading, emptyList(), Partition.FIRST_PAGE, 0)
            } else {
                it
            }
        }
        requestPartition(partition.copy(sort = partition.sort), Partition.FIRST_PAGE)
    }

    fun handleAction(video: Movie.Video) {
        actionViewModel.action(video.sourceKey, video.action)
    }

    fun refreshPartitions() {
        val vertical = HomeSettings.layout == HomeSettings.HomeLayout.Vertical
        val active = _activeSortId.value
        val targets = if (vertical) {
            _partitions.value.filter { it.sort.id == active }
        } else {
            _partitions.value
        }
        _partitions.value = _partitions.value.map { p ->
            if (targets.any { it.sort.id == p.sort.id }) {
                Partition(p.sort, PartitionState.Loading, emptyList(), Partition.FIRST_PAGE, 0)
            } else {
                p
            }
        }
        targets.forEach { p -> requestPartition(p, Partition.FIRST_PAGE) }
    }

    private inner class PartitionLoader(val sourceKey: String?, val sort: MovieSort.SortData) {
        private val svm = SourceViewModel()
        @Volatile
        private var pending: ((LoaderResult) -> Unit)? = null

        @Volatile
        var busy: Boolean = false
            private set

        @Volatile
        var released: Boolean = false
            private set

        private val observeScope = CoroutineScope(
            SupervisorJob(viewModelScope.coroutineContext[Job]) + Dispatchers.Main.immediate
        )

        init {
            observeScope.launch {
                svm.listResult.flow.collect { abs ->
                    val current = pending
                    pending = null
                    busy = false
                    current?.invoke(LoaderResult(stale = false, absXml = abs))
                }
            }
        }

        fun request(page: Int, onDone: (LoaderResult) -> Unit) {
            pending?.invoke(LoaderResult(stale = true, absXml = null))
            pending = onDone
            busy = true
            svm.getList(sourceKey, sort, page)
        }

        fun release() {
            released = true
            pending?.invoke(LoaderResult(stale = true, absXml = null))
            pending = null
            busy = false
            observeScope.cancel()
        }
    }
}
