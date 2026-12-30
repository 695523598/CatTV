@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TmdbPosterCache
import com.github.avbox.osc.util.SearchSettingsState
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.ProvideTmdbPosterLookup
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.ui.components.VodCardMenu
import com.github.avbox.osc.ui.components.glassTopBarSurface
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.page.jumpToSearch
import com.github.avbox.osc.ui.page.openVodCardOrDetail
import kotlinx.coroutines.delay

private const val SuggestDebounceMs = 120L

@Composable
private fun rememberSearchViewModel(): SearchViewModel {
    val activity = LocalContext.current as? android.app.Activity
    val initialTitle = activity?.intent?.getStringExtra("title").orEmpty()
    return viewModel(initializer = { SearchViewModel(initialTitle) })
}

@Composable
fun SearchScreen(vm: SearchViewModel = rememberSearchViewModel()) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val focusManager = LocalFocusManager.current
    val results by vm.results.collectAsState()
    val running by vm.running.collectAsState()
    val hotSearch by vm.hotSearch.collectAsState()
    val suggest by vm.suggest.collectAsState()
    var query by remember {
        mutableStateOf(activity?.intent?.getStringExtra("title").orEmpty())
    }
    var selectedSource by remember { mutableStateOf<String?>(null) }
    val history by vm.searchHistory.collectAsState()
    val searchedTitle by vm.searchedTitle.collectAsState()
    val exactMatch by vm.exactMatch.collectAsState()
    val sitesEmpty by vm.sitesEmpty.collectAsState()
    val vodMenu = rememberVodCardMenuState(
        lookupCollected = vm::isVideoCollected,
        onCollectToggle = vm::toggleVideoCollect,
    )
    var resultLayout by remember { mutableStateOf(SearchSettingsState.resultLayout) }

    LaunchedEffect(query) {
        val t = query.trim()
        if (t.isEmpty()) {
            vm.clearSuggest()
        } else {
            if (t.length > 1) delay(SuggestDebounceMs)
            vm.fetchSuggest(t)
        }
    }

    val resultListState = rememberLazyListState()

    LaunchedEffect(resultLayout) {
        selectedSource = null
    }

    fun submit(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        query = t
        hideIme(activity)
        selectedSource = null
        vm.search(t)
    }

    AppTopBarScaffold(
        collapseEnabled = false,
        titleContent = {
            SearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = { submit(query) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp),
                trailing = {
                    LayoutSwitchAction(
                        selected = resultLayout,
                        onSelect = {
                            resultLayout = it
                            SearchSettingsState.resultLayout = it
                        },
                    )
                },
            )
        },
        navigationIcon = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .glassTopBarSurface(CircleShape, MaterialTheme.colorScheme.surfaceBright)
                    .clickable { activity?.finish() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_left),
                    contentDescription = stringResource(R.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
    ) { topPad, _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                },
        ) {
            if (results.isEmpty() && !running && sitesEmpty) {
                SearchEmptyBox(topPad = topPad, text = stringResource(R.string.search_no_site))
            } else if (results.isEmpty() && !running) {
                SearchIdleContent(
                    history = history,
                    hotSearch = hotSearch,
                    suggest = suggest,
                    query = query,
                    topPad = topPad,
                    onSearch = { submit(it) },
                    onClearHistory = { vm.clearSearchHistory() },
                    onRemoveHistory = { word -> vm.removeSearchHistory(word) },
                )
            } else {
                SearchResultsContent(
                    tmdbCache = vm,
                    results = results,
                    running = running,
                    selectedSource = selectedSource,
                    onSelectSource = {
                        focusManager.clearFocus()
                        selectedSource = it
                    },
                    resultLayout = resultLayout,
                    listState = resultListState,
                    searchedTitle = searchedTitle,
                    exactMatch = exactMatch,
                    topPad = topPad,
                    onCardClick = {
                        focusManager.clearFocus()
                        context.openVodCardOrDetail(it)
                    },
                    onCardLongClick = { vodMenu.show(it) },
                    onRetryFailed = { vm.retryFailed() },
                )
            }
        }
    }

    val menuContext = LocalContext.current
    VodCardMenu(vodMenu) { menuContext.jumpToSearch(it) }
}

@Composable
private fun SearchEmptyBox(topPad: Dp, text: String) {
    LoadStateBox(
        state = LoadState.Empty,
        emptyText = text,
        errorText = "",
        retryText = "",
        modifier = Modifier
            .fillMaxSize()
            .padding(top = topPad),
    )
}

@Composable
private fun SearchResultsContent(
    tmdbCache: TmdbPosterCache,
    results: List<SearchViewModel.SourceResult>,
    running: Boolean,
    selectedSource: String?,
    onSelectSource: (String?) -> Unit,
    resultLayout: SearchSettingsState.SearchLayout,
    listState: LazyListState,
    searchedTitle: String,
    exactMatch: Boolean,
    topPad: Dp,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onRetryFailed: () -> Unit,
) {
    val hits = SearchHits.sources(results)
    val timeoutSources = results.filter { it.state == SearchViewModel.ResultState.Timeout }
    val failedSources = results.filter { it.state == SearchViewModel.ResultState.Failed }
    val hasTerminalFailure = timeoutSources.isNotEmpty() || failedSources.isNotEmpty()
    if (hits.isEmpty() && !running) {
        if (!hasTerminalFailure) {
            SearchEmptyBox(
                topPad = topPad,
                text = if (exactMatch) {
                    stringResource(R.string.search_no_exact_result, searchedTitle)
                } else {
                    stringResource(R.string.search_no_result, searchedTitle)
                },
            )
        } else {
            // 全军覆没也要说清：是真没结果，还是源超时/打不开。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topPad, start = 16.dp, end = 16.dp),
            ) {
                Text(
                    text = if (exactMatch) {
                        stringResource(R.string.search_no_exact_result, searchedTitle)
                    } else {
                        stringResource(R.string.search_no_result, searchedTitle)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
                SearchSourceSummary(results, timeoutSources, failedSources, onRetryFailed)
            }
        }
        return
    }
    val railState = rememberLazyListState()
    val railResultState = rememberLazyListState()
    val showSummary = !running && hasTerminalFailure
    val contentTopPad = if (showSummary) 0.dp else topPad
    Column(modifier = Modifier.fillMaxSize()) {
        if (showSummary) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = topPad, start = 16.dp, end = 16.dp),
            ) {
                SearchSourceSummary(results, timeoutSources, failedSources, onRetryFailed)
            }
        }
        Box(modifier = Modifier.weight(1f)) {
    AnimatedContent(
        targetState = resultLayout,
        transitionSpec = {
            val toVertical = targetState == SearchSettingsState.SearchLayout.Vertical
            (slideInHorizontally(spring(stiffness = Spring.StiffnessMedium)) { full ->
                if (toVertical) full / 4 else -full / 4
            } + fadeIn(spring(stiffness = Spring.StiffnessMedium))).togetherWith(
                slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { full ->
                    if (toVertical) -full / 4 else full / 4
                } + fadeOut(spring(stiffness = Spring.StiffnessMedium)),
            )
        },
        label = "searchResultLayout",
    ) { layout ->
        if (layout == SearchSettingsState.SearchLayout.Vertical) {
            ProvideTmdbPosterLookup(tmdbCache) {
                RailResults(
                    hits = hits,
                    running = running,
                    selectedSource = selectedSource,
                    onSelectSource = onSelectSource,
                    topPad = contentTopPad,
                    railState = railState,
                    listState = railResultState,
                    onCardClick = onCardClick,
                    onCardLongClick = onCardLongClick,
                )
            }
        } else {
            ProvideTmdbPosterLookup(tmdbCache) {
                SearchListResults(
                    done = hits,
                    running = running,
                    selectedSource = selectedSource,
                    onSelectSource = onSelectSource,
                    listState = listState,
                    topPad = contentTopPad,
                    onCardClick = onCardClick,
                    onCardLongClick = onCardLongClick,
                )
            }
        }
    }
        }
    }
}

@Composable
private fun SearchSourceSummary(
    results: List<SearchViewModel.SourceResult>,
    timeoutSources: List<SearchViewModel.SourceResult>,
    failedSources: List<SearchViewModel.SourceResult>,
    onRetryFailed: () -> Unit,
) {
    val doneCount = results.count { it.state == SearchViewModel.ResultState.Done }
    val emptyCount = results.count {
        it.state == SearchViewModel.ResultState.Done && it.videos.isEmpty()
    }
    Text(
        text = stringResource(
            R.string.search_source_summary,
            doneCount,
            emptyCount,
            timeoutSources.size,
            failedSources.size,
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (failedSources.isNotEmpty()) {
        // stringResource 是 @Composable，不能在 joinToString 的 lambda 里调用；
        // 先在 composable 上下文里用 for 循环逐条拼好再 join。
        val nameParts = mutableListOf<String>()
        for (result in failedSources) {
            nameParts.add(
                result.sourceName + "（" + stringResource(searchFailureRes(result.failureReason)) + "）",
            )
        }
        val names = nameParts.joinToString("、")
        Text(
            text = stringResource(R.string.search_source_failed_names, names),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    if (timeoutSources.isNotEmpty()) {
        Text(
            text = stringResource(
                R.string.search_source_timeout_names,
                timeoutSources.joinToString("、") { it.sourceName },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    TextButton(onClick = onRetryFailed) {
        Text(text = stringResource(R.string.search_retry_failed))
    }
}

/** 失败原因对应的文案资源 id；非 composable，调用方在 composable 上下文里 stringResource 取文案。 */
private fun searchFailureRes(reason: SearchViewModel.FailureReason?): Int = when (reason) {
    SearchViewModel.FailureReason.NoSource -> R.string.search_fail_no_source
    SearchViewModel.FailureReason.UnknownType -> R.string.search_fail_unknown_type
    SearchViewModel.FailureReason.SpiderEmpty -> R.string.search_fail_spider_empty
    SearchViewModel.FailureReason.SpiderError -> R.string.search_fail_spider_error
    SearchViewModel.FailureReason.ApiError -> R.string.search_fail_api_error
    else -> R.string.search_fail_generic
}
