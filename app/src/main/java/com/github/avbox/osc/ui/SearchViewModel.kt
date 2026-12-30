package com.github.avbox.osc.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.catvod.crawler.JsLoader
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.net.SearchSettings
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.sourcedata.SearchFailureRegistry
import com.github.avbox.osc.sourcedata.SourceViewModel
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.UserAgentPool
import com.github.avbox.osc.api.SearchSourcesState
import com.github.avbox.osc.util.net.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.ui.components.toVodInfo

class SearchViewModel(initialTitle: String? = null) : ViewModel(), TmdbPosterCache {

    override fun tmdbCachedPoster(name: String?, year: Int, altName: String?): String? =
        TmdbPoster.cachedPoster(name, year, altName)

    // Timeout/Failed 是终态：超时源不再永远停在 Pending，
    // 失败与「真没结果」（Done + 空列表）在 UI 上分开显示。
    enum class ResultState { Pending, Done, Timeout, Failed }

    // 失败原因（大白话文案在 UI 层按此映射，避免 Composable 直引 sourcedata）。
    enum class FailureReason { NoSource, UnknownType, SpiderEmpty, SpiderError, ApiError, Generic }

    data class SourceResult(
        val sourceKey: String,
        val sourceName: String,
        val state: ResultState,
        val videos: List<Movie.Video>,
        val arrivedAt: Int = Int.MAX_VALUE,
        val failureReason: FailureReason? = null,
    )

    private val _results = MutableStateFlow<List<SourceResult>>(emptyList())
    val results = _results.asStateFlow()
    private val _running = MutableStateFlow(false)
    val running = _running.asStateFlow()
    private val _searchedTitle = MutableStateFlow("")
    val searchedTitle = _searchedTitle.asStateFlow()
    private val _exactMatch = MutableStateFlow(false)
    val exactMatch = _exactMatch.asStateFlow()
    private val _sitesEmpty = MutableStateFlow(false)
    val sitesEmpty = _sitesEmpty.asStateFlow()

    private val _hotSearch = MutableStateFlow<List<String>>(emptyList())
    val hotSearch = _hotSearch.asStateFlow()

    private val _suggest = MutableStateFlow<List<String>>(emptyList())
    val suggest = _suggest.asStateFlow()

    private val _searchHistory = MutableStateFlow<List<String>>(readSearchHistory())
    val searchHistory: StateFlow<List<String>> = _searchHistory.asStateFlow()

    fun clearSearchHistory() {
        HistoryHelper.clearSearchHistory()
        _searchHistory.value = readSearchHistory()
    }

    fun removeSearchHistory(keyword: String) {
        HistoryHelper.removeSearchHistory(keyword)
        _searchHistory.value = readSearchHistory()
    }

    private fun readSearchHistory(): List<String> = KV.get(KVKeys.SEARCH_HISTORY, ArrayList())

    suspend fun isVideoCollected(video: Movie.Video): Boolean = withContext(Dispatchers.IO) {
        AppGraph.collectRepository.isVodCollect(video.sourceKey, video.id)
    }

    fun toggleVideoCollect(video: Movie.Video, toCollect: Boolean) {
        scope.launch(Dispatchers.IO) {
            if (toCollect) {
                AppGraph.collectRepository.insertVodCollect(video.sourceKey, toVodInfo(video))
            } else {
                AppGraph.collectRepository.deleteVodCollect(video.sourceKey, toVodInfo(video))
            }
        }
    }

    private var suggestJob: Job? = null

    private var token = 0
    private var arriveSeq = 0
    private var semaphorePermits = SearchSettingsState.config.searchThreads
    private var semaphore = Semaphore(semaphorePermits)
    private val pendingSources = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<Unit>>()
    private val scope = viewModelScope
    private val searchCaller = SourceViewModel()

    companion object {
        private val SEARCH_SEQ = java.util.concurrent.atomic.AtomicInteger(0)

        private const val SEARCH_TIMEOUT_MS = 30_000L

        private const val DOUBAN_HOT_URL =
            "https://movie.douban.com/j/new_search_subjects?sort=U&range=0,10&tags=&playable=1&start=0&year_range="

        private const val HOT_SEARCH_LIMIT = 20

        private const val DOUBAN_REFERER = "https://movie.douban.com/"

        private const val SUGGEST_URL = "https://suggest.video.iqiyi.com/?if=mobile&key="

        private const val SUGGEST_LIMIT = 20

        private const val SUGGEST_TIMEOUT_MS = 2_000L
    }

    init {
        scope.launch {
            searchCaller.searchResult.flow.collect { onSearchResult(it) }
        }
        fetchHotSearch()
        SearchSourcesState.refresh()
        val initial = initialTitle?.trim().orEmpty()
        if (initial.isNotEmpty()) {
            search(initial)
        }
    }

    override fun onCleared() {
        try {
            searchCaller.cancelSearch()
        } catch (ignored: Throwable) {
            AppLog.d("SearchViewModel", "cancel search requests failed")
        }
    }

    private fun fetchHotSearch() {
        scope.launch(Dispatchers.IO) {
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                .format(java.util.Date())
            val cached = KV.get(KVKeys.HOME_HOT, "")
            if (KV.get(KVKeys.HOME_HOT_DAY, "") == today && cached.isNotEmpty()) {
                val titles = parseHotTitles(cached)
                if (titles.isNotEmpty()) {
                    _hotSearch.value = titles
                    return@launch
                }
            }
            val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
            try {
                val body = Http.get(DOUBAN_HOT_URL + year + "," + year) {
                    headers("User-Agent", UserAgentPool.random())
                    headers("Referer", DOUBAN_REFERER)
                }
                val titles = parseHotTitles(body)
                if (titles.isNotEmpty()) {
                    KV.put(KVKeys.HOME_HOT, body)
                    KV.put(KVKeys.HOME_HOT_DAY, today)
                }
                _hotSearch.value = titles
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _hotSearch.value = parseHotTitles(KV.get(KVKeys.HOME_HOT, ""))
            }
        }
    }

    private fun parseHotTitles(json: String): List<String> = try {
        val arr = org.json.JSONObject(json).optJSONArray("data") ?: return emptyList()
        (0 until minOf(arr.length(), HOT_SEARCH_LIMIT))
            .mapNotNull { arr.optJSONObject(it)?.optString("title")?.takeIf { t -> t.isNotEmpty() } }
    } catch (_: Throwable) {
        emptyList()
    }

    fun fetchSuggest(text: String) {
        suggestJob?.cancel()
        suggestJob = scope.launch {
            val body = withTimeoutOrNull(SUGGEST_TIMEOUT_MS) {
                try {
                    Http.once(SUGGEST_URL + java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20"))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            } ?: return@launch
            _suggest.value = withContext(Dispatchers.IO) { parseSuggest(body) }
        }
    }

    fun clearSuggest() {
        suggestJob?.cancel()
        _suggest.value = emptyList()
    }

    private fun parseSuggest(json: String): List<String> = try {
        val arr = org.json.JSONObject(json).optJSONArray("data") ?: return emptyList()
        (0 until minOf(arr.length(), SUGGEST_LIMIT)).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = o.optString("name")
            val title = o.optString("title")
            when {
                name.isNotEmpty() -> name
                title.isNotEmpty() -> title
                else -> null
            }
        }
    } catch (_: Throwable) {
        emptyList()
    }

    fun search(title: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        val configured = SearchSettingsState.config.searchThreads
        if (configured != semaphorePermits) {
            semaphorePermits = configured
            semaphore = Semaphore(configured)
        }
        SearchFailureRegistry.clearToken(token.toString())
        token = SEARCH_SEQ.incrementAndGet()
        val myToken = token
        _searchedTitle.value = t
        _exactMatch.value = SearchSettingsState.exactMatch
        HistoryHelper.setSearchHistory(t)
        _searchHistory.value = readSearchHistory()
        clearSuggest()
        try {
            JsLoader.stopAll()
        } catch (ignored: Throwable) {
            AppLog.d("SearchViewModel", "JsLoader.stopAll failed, continue new search")
        }
        try {
            searchCaller.cancelSearch()
        } catch (ignored: Throwable) {
            AppLog.d("SearchViewModel", "cancel previous search requests failed")
        }
        for (entry in pendingSources) {
            entry.value.complete(Unit)
        }
        pendingSources.clear()
        val home = ApiConfig.get().homeSourceBean()
        val picked = SearchSourcesState.state.value.pickedKeys
        val sources = ApiConfig.get().getSourceBeanList()
            .filter { it.isSearchable() && picked.contains(it.key) }
            .sortedBy { it.key != home.key }
        arriveSeq = 0
        _results.value = sources.map { SourceResult(it.key.orEmpty(), it.name.orEmpty(), ResultState.Pending, emptyList()) }
        _sitesEmpty.value = sources.isEmpty()
        if (sources.isEmpty()) {
            _running.value = false
            return
        }
        _running.value = true
        scope.launch {
            coroutineScope {
                sources.map { bean ->
                    async { runSource(bean, t, myToken) }
                }.awaitAll()
            }
            if (myToken == token) {
                // 兜底：本轮结束时仍 Pending 的一律落 Timeout 终态，不留假「搜索中」。
                markStillPendingAsTimeout(sources.map { it.key.orEmpty() }.toSet())
                _running.value = false
            }
        }
    }

    /** 只重试本轮超时/失败的源，其余结果保持不动。 */
    fun retryFailed() {
        if (_running.value) return
        val title = _searchedTitle.value
        if (title.isEmpty()) return
        val myToken = token
        val targets = _results.value
            .filter { it.state == ResultState.Timeout || it.state == ResultState.Failed }
            .mapNotNull { ApiConfig.get().getSource(it.sourceKey) }
        if (targets.isEmpty()) return
        val targetKeys = targets.map { it.key.orEmpty() }.toSet()
        _results.value = _results.value.map {
            if (it.sourceKey in targetKeys) {
                it.copy(state = ResultState.Pending, videos = emptyList(), failureReason = null)
            } else {
                it
            }
        }
        _running.value = true
        scope.launch {
            coroutineScope {
                targets.map { bean ->
                    async { runSource(bean, title, myToken) }
                }.awaitAll()
            }
            if (myToken == token) {
                markStillPendingAsTimeout(targetKeys)
                _running.value = false
            }
        }
    }

    private suspend fun runSource(bean: SourceBean, title: String, myToken: Int) {
        semaphore.withPermit {
            if (myToken != token) return@withPermit
            val key = bean.key.orEmpty()
            val done = kotlinx.coroutines.CompletableDeferred<Unit>()
            pendingSources[key] = done
            try {
                val finished = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
                    searchCaller.getSearch(bean.key, title, myToken.toString())
                    done.await()
                    true
                }
                if (finished == null && myToken == token) {
                    // 超时落终态；底层 JS/CMS 可能还在跑，迟到结果在
                    // onSearchResult 里只允许把终态升级为有结果的 Done。
                    updateState(key, ResultState.Timeout, null)
                }
            } finally {
                pendingSources.remove(key, done)
            }
        }
    }

    private fun markStillPendingAsTimeout(keys: Set<String>) {
        _results.value = _results.value.map {
            if (it.sourceKey in keys && it.state == ResultState.Pending) {
                it.copy(state = ResultState.Timeout)
            } else {
                it
            }
        }
    }

    private fun updateState(sourceKey: String, state: ResultState, failureReason: FailureReason?) {
        _results.value = _results.value.map {
            if (it.sourceKey == sourceKey && it.state == ResultState.Pending) {
                it.copy(state = state, failureReason = failureReason)
            } else {
                it
            }
        }
    }

    private fun onSearchResult(data: AbsXml?) {
        val data = data ?: return
        val myToken = token
        if (data.searchToken != myToken.toString()) return
        val sourceKey = data.sourceKey ?: return
        if (_results.value.none { it.sourceKey == sourceKey }) return
        pendingSources.remove(sourceKey)?.complete(Unit)
        val failureReason = when (SearchFailureRegistry.consume(data.searchToken, sourceKey)) {
            SearchFailureRegistry.REASON_NO_SOURCE -> FailureReason.NoSource
            SearchFailureRegistry.REASON_UNKNOWN_TYPE -> FailureReason.UnknownType
            SearchFailureRegistry.REASON_SPIDER_EMPTY -> FailureReason.SpiderEmpty
            SearchFailureRegistry.REASON_SPIDER_ERROR -> FailureReason.SpiderError
            SearchFailureRegistry.REASON_API_ERROR -> FailureReason.ApiError
            null -> null
            else -> FailureReason.Generic
        }
        val videos = data.movie?.videoList.orEmpty()
            .filter { !_exactMatch.value || SearchSettings.isExactMatch(it.name, _searchedTitle.value) }
            .sortedByDescending { it.name?.trim() == _searchedTitle.value }
        updateResult(sourceKey, videos, failureReason)
    }

    private fun updateResult(sourceKey: String, videos: List<Movie.Video>, failureReason: FailureReason?) {
        _results.value = _results.value.map {
            if (it.sourceKey != sourceKey) {
                it
            } else if (videos.isNotEmpty()) {
                // 迟到但真有结果：允许从 Timeout/Failed 终态升级。
                SourceResult(sourceKey, it.sourceName, ResultState.Done, videos, ++arriveSeq)
            } else if (it.state == ResultState.Timeout || it.state == ResultState.Failed) {
                // 已落终态的空迟到结果不覆盖终态原因。
                it
            } else if (failureReason != null) {
                it.copy(state = ResultState.Failed, videos = emptyList(), failureReason = failureReason)
            } else {
                SourceResult(sourceKey, it.sourceName, ResultState.Done, videos, ++arriveSeq)
            }
        }
    }
}
