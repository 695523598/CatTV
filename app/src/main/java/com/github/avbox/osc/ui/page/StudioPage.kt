@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.api.TmdbApi
import com.github.avbox.osc.bean.TmdbSearchHit
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.TmdbImages
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 厂牌（出品公司/平台）条目。公司 ID 不内置，运行时用 TMDB search/company 现查。 */
private data class Studio(
    val nameCn: String,
    val logoText: String,
    val tagline: String,
    val categories: Set<String>,
    val companyQuery: String,
    val colorStart: Long,
    val colorEnd: Long,
)

private val STUDIO_CATEGORIES = listOf("全部", "影视", "动画", "流媒体", "华语", "日韩", "香港", "台湾")

private val STUDIOS = listOf(
    Studio("漫威影业", "MARVEL", "超级英雄宇宙", setOf("影视"), "Marvel Studios", 0xFF8E0E00, 0xFF3B0000),
    Studio("A24", "A24", "独立电影新势力", setOf("影视"), "A24", 0xFF2B2B2B, 0xFF000000),
    Studio("皮克斯", "PIXAR", "动画长片标杆", setOf("动画", "影视"), "Pixar", 0xFF1D6FB8, 0xFF0B2A4A),
    Studio("Netflix", "NETFLIX", "流媒体原创", setOf("流媒体", "影视"), "Netflix", 0xFFB00610, 0xFF1A0000),
    Studio("华纳兄弟", "WARNER BROS.", "百年影业", setOf("影视"), "Warner Bros. Pictures", 0xFF1B3A6B, 0xFF081426),
    Studio("梦工厂动画", "DreamWorks", "动画喜剧", setOf("动画"), "DreamWorks Animation", 0xFF2E7FC2, 0xFF123A5E),
    Studio("派拉蒙影业", "Paramount", "星环标志", setOf("影视"), "Paramount Pictures", 0xFF14477D, 0xFF06182E),
    Studio("环球影业", "UNIVERSAL", "大片制造机", setOf("影视"), "Universal Pictures", 0xFF0F4C81, 0xFF041E33),
    Studio("哥伦比亚影业", "Columbia", "火炬女神", setOf("影视"), "Columbia Pictures", 0xFF3A6EA5, 0xFF16283D),
    Studio("迪士尼", "Disney", "童话与真人", setOf("影视", "动画"), "Walt Disney Pictures", 0xFF27408B, 0xFF0A1430),
    Studio("迪士尼动画", "Disney Animation", "经典动画", setOf("动画"), "Walt Disney Animation Studios", 0xFF3B5BDB, 0xFF14204D),
    Studio("照明娱乐", "illumination", "小黄人之家", setOf("动画"), "Illumination Entertainment", 0xFFF2B705, 0xFF8A5A00),
    Studio("传奇影业", "LEGENDARY", "怪兽与科幻", setOf("影视"), "Legendary Pictures", 0xFF4A3721, 0xFF17100A),
    Studio("狮门影业", "LIONSGATE", "动作与惊悚", setOf("影视"), "Lionsgate", 0xFF6B4F12, 0xFF241A04),
    Studio("HBO", "HBO", "美剧天花板", setOf("流媒体"), "HBO", 0xFF222222, 0xFF000000),
    Studio("Apple TV+", "Apple TV+", "精品原创", setOf("流媒体"), "Apple Studios", 0xFF3A3A3C, 0xFF101012),
    Studio("亚马逊米高梅", "amazon MGM", "流媒体+老牌", setOf("流媒体", "影视"), "Amazon MGM Studios", 0xFF146EB4, 0xFF06263F),
    Studio("吉卜力", "STUDIO GHIBLI", "手绘动画", setOf("动画", "日韩"), "Studio Ghibli", 0xFF3E7C4F, 0xFF14301E),
    Studio("东宝", "TOHO", "日本影业巨头", setOf("日韩", "影视"), "Toho Company", 0xFF7A1F1F, 0xFF2A0808),
    Studio("CJ ENM", "CJ ENM", "韩国影视", setOf("日韩"), "CJ ENM", 0xFFB23A48, 0xFF3D0E14),
    Studio("Studio Dragon", "STUDIO DRAGON", "韩剧制作", setOf("日韩", "流媒体"), "Studio Dragon", 0xFF5B4B8A, 0xFF1E1838),
    Studio("博纳影业", "博纳影业", "华语大片", setOf("华语", "影视"), "Bona Film Group", 0xFF8C2B2B, 0xFF2E0D0D),
    Studio("华谊兄弟", "华谊兄弟", "华语商业片", setOf("华语", "影视"), "Huayi Brothers", 0xFF9A6B1F, 0xFF332207),
    Studio("光线传媒", "光线传媒", "国产动画崛起", setOf("华语", "动画"), "Beijing Enlight Pictures", 0xFFC75109, 0xFF401A02),
    Studio("英皇电影", "英皇电影", "港片代表", setOf("香港", "华语"), "Emperor Motion Pictures", 0xFF6E1423, 0xFF24060C),
    Studio("寰亚电影", "寰亚电影", "港片经典", setOf("香港", "华语"), "Media Asia Films", 0xFF205E63, 0xFF0A2426),
    Studio("嘉禾电影", "嘉禾电影", "功夫片传奇", setOf("香港", "华语"), "Golden Harvest Company", 0xFF7A5C00, 0xFF2A2000),
    Studio("三立电视", "三立电视", "台湾电视剧", setOf("台湾", "华语"), "Sanlih E-Television", 0xFF2F6690, 0xFF102A3D),
)

/** 厂牌页内存缓存（6 小时），避免来回切页反复发 TMDB 请求。 */
private object StudioCache {
    private const val TTL_MS = 6L * 60 * 60 * 1000
    private val companyIds = mutableMapOf<String, Pair<Int, Long>>()
    private val lists = mutableMapOf<String, Pair<List<TmdbSearchHit>, Long>>()

    fun companyId(query: String): Int? =
        companyIds[query]?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }?.first

    fun putCompanyId(query: String, id: Int) {
        companyIds[query] = id to System.currentTimeMillis()
    }

    fun list(key: String): List<TmdbSearchHit>? =
        lists[key]?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }?.first

    fun putList(key: String, value: List<TmdbSearchHit>) {
        lists[key] = value to System.currentTimeMillis()
    }
}

private fun tmdbReady(): Boolean = try {
    KV.get(KVKeys.TMDB_ENABLE, false) && KV.get(KVKeys.TMDB_API_KEY, "").isNotBlank()
} catch (e: Exception) {
    false
}

private fun tmdbKey(): String = KV.get(KVKeys.TMDB_API_KEY, "").trim()
private fun tmdbBase(): String = KV.get(KVKeys.TMDB_API_BASE, "")

@Composable
fun StudioPage(contentPadding: PaddingValues) {
    val context = LocalContext.current
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    var category by remember { mutableStateOf(STUDIO_CATEGORIES.first()) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Studio?>(null) }
    var hotMovies by remember { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var hotTv by remember { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    val ready = remember { tmdbReady() }

    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        val client = TmdbApi.DefaultTmdbClient()
        StudioCache.list("trending_movie")?.let { hotMovies = it }
        StudioCache.list("trending_tv")?.let { hotTv = it }
        if (hotMovies.isEmpty()) {
            runCatching { client.trending(tmdbKey(), tmdbBase(), "movie") }
                .onSuccess {
                    hotMovies = it.take(3)
                    StudioCache.putList("trending_movie", hotMovies)
                }
        }
        if (hotTv.isEmpty()) {
            runCatching { client.trending(tmdbKey(), tmdbBase(), "tv") }
                .onSuccess {
                    hotTv = it.take(3)
                    StudioCache.putList("trending_tv", hotTv)
                }
        }
    }

    val filtered = STUDIOS.filter { studio ->
        (category == "全部" || category in studio.categories) &&
            (query.isBlank() ||
                studio.nameCn.contains(query.trim(), ignoreCase = true) ||
                studio.logoText.contains(query.trim(), ignoreCase = true) ||
                studio.companyQuery.contains(query.trim(), ignoreCase = true))
    }

    AppTopBarScaffold(
        topBarStartInset = navStart,
        titleContent = {
            Text(
                text = stringResource(R.string.tab_studio),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    ) { topPad, _ ->
        val current = selected
        if (current != null) {
            StudioWorks(
                studio = current,
                ready = ready,
                topPad = topPad,
                navBottom = navBottom,
                onBack = { selected = null },
                onFilmClick = { hit -> context.jumpToSearch(hit.title) },
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp + navStart,
                    end = 16.dp,
                    top = topPad + 8.dp,
                    bottom = 88.dp + navBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "search") {
                    SearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = {},
                        hint = stringResource(R.string.studio_search_hint),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    )
                }
                item(key = "categories") {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        STUDIO_CATEGORIES.forEach { item ->
                            FilterChip(
                                selected = item == category,
                                onClick = { category = item },
                                label = { Text(item, fontSize = 13.sp) },
                            )
                        }
                    }
                }
                if (!ready) {
                    item(key = "no_tmdb") {
                        Text(
                            text = stringResource(R.string.studio_no_tmdb),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (hotMovies.isNotEmpty() || hotTv.isNotEmpty()) {
                    item(key = "hot") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (hotMovies.isNotEmpty()) {
                                HotCard(
                                    title = stringResource(R.string.studio_hot_movies),
                                    hits = hotMovies,
                                    modifier = Modifier.weight(1f),
                                    onClick = { hit -> context.jumpToSearch(hit.title) },
                                )
                            }
                            if (hotTv.isNotEmpty()) {
                                HotCard(
                                    title = stringResource(R.string.studio_hot_tv),
                                    hits = hotTv,
                                    modifier = Modifier.weight(1f),
                                    onClick = { hit -> context.jumpToSearch(hit.title) },
                                )
                            }
                        }
                    }
                }
                // 两列网格（LazyColumn 内手动分行，避免嵌套滚动）
                items(filtered.chunked(2), key = { row -> row.joinToString("|") { it.nameCn } }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { studio ->
                            StudioCard(
                                studio = studio,
                                modifier = Modifier.weight(1f),
                                onClick = { selected = studio },
                            )
                        }
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
                if (filtered.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(R.string.studio_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HotCard(
    title: String,
    hits: List<TmdbSearchHit>,
    modifier: Modifier = Modifier,
    onClick: (TmdbSearchHit) -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        hits.forEachIndexed { index, hit ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick(hit) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                if (hit.posterPath.isNotBlank()) {
                    AsyncImage(
                        model = TmdbImages.imageUrl(hit.posterPath, false),
                        contentDescription = hit.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 28.dp, height = 40.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = hit.title,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StudioCard(studio: Studio, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier = modifier.clickable { onClick() }) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(studio.colorStart), Color(studio.colorEnd)),
                    ),
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = studio.logoText,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = studio.nameCn,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = studio.tagline,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StudioWorks(
    studio: Studio,
    ready: Boolean,
    topPad: androidx.compose.ui.unit.Dp,
    navBottom: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    onFilmClick: (TmdbSearchHit) -> Unit,
) {
    var works by remember(studio) { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var loading by remember(studio) { mutableStateOf(false) }
    var failed by remember(studio) { mutableStateOf(false) }
    var page by remember(studio) { mutableIntStateOf(1) }
    var retryTick by remember(studio) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    suspend fun loadPage(targetPage: Int): List<TmdbSearchHit> {
        val client = TmdbApi.DefaultTmdbClient()
        val companyId = StudioCache.companyId(studio.companyQuery) ?: run {
            val companies = client.searchCompany(tmdbKey(), tmdbBase(), studio.companyQuery)
            val exact = companies.firstOrNull {
                it.name.equals(studio.companyQuery, ignoreCase = true)
            } ?: companies.firstOrNull()
                ?: return emptyList()
            StudioCache.putCompanyId(studio.companyQuery, exact.id)
            exact.id
        }
        return coroutineScope {
            val movies = async {
                runCatching {
                    client.discoverByCompany(tmdbKey(), tmdbBase(), "movie", companyId, targetPage)
                }.getOrDefault(emptyList())
            }
            val tv = async {
                runCatching {
                    client.discoverByCompany(tmdbKey(), tmdbBase(), "tv", companyId, targetPage)
                }.getOrDefault(emptyList())
            }
            (movies.await() + tv.await())
                .distinctBy { it.mediaType + "_" + it.id }
                .sortedByDescending { it.popularity }
        }
    }

    LaunchedEffect(studio, ready, retryTick) {
        if (!ready) return@LaunchedEffect
        val cached = StudioCache.list("works_" + studio.companyQuery)
        if (cached != null && retryTick == 0) {
            works = cached
            return@LaunchedEffect
        }
        loading = true
        failed = false
        runCatching { loadPage(1) }
            .onSuccess {
                works = it
                page = 1
                if (it.isNotEmpty()) StudioCache.putList("works_" + studio.companyQuery, it)
            }
            .onFailure { failed = true }
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = topPad + 8.dp,
            bottom = 88.dp + navBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "head") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹ 返回") }
                Column {
                    Text(
                        text = studio.nameCn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.studio_tap_hint),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        when {
            !ready -> item(key = "no_tmdb") {
                Text(
                    text = stringResource(R.string.studio_no_tmdb),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            loading && works.isEmpty() -> item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                }
            }
            failed && works.isEmpty() -> item(key = "failed") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.studio_load_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { retryTick++ }) {
                        Text(stringResource(R.string.studio_retry))
                    }
                }
            }
            works.isEmpty() -> item(key = "empty") {
                Text(
                    text = stringResource(R.string.studio_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                items(works.chunked(3), key = { row ->
                    row.joinToString("|") { it.mediaType + "_" + it.id }
                }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { hit ->
                            FilmCard(hit = hit, modifier = Modifier.weight(1f)) {
                                onFilmClick(hit)
                            }
                        }
                        repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
                item(key = "more") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(
                            enabled = !loading,
                            onClick = {
                                scope.launch {
                                    loading = true
                                    runCatching { loadPage(page + 1) }
                                        .onSuccess { more ->
                                            if (more.isNotEmpty()) {
                                                page += 1
                                                works = (works + more)
                                                    .distinctBy { it.mediaType + "_" + it.id }
                                            }
                                        }
                                        .onFailure { failed = true }
                                    loading = false
                                }
                            },
                        ) {
                            Text(
                                if (loading) {
                                    stringResource(R.string.studio_loading)
                                } else {
                                    stringResource(R.string.studio_load_more)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilmCard(hit: TmdbSearchHit, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier = modifier.clickable { onClick() }) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (hit.posterPath.isNotBlank()) {
                AsyncImage(
                    model = TmdbImages.imageUrl(hit.posterPath, false),
                    contentDescription = hit.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = hit.title,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(8.dp),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = hit.title,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = listOf(
            hit.year.takeIf { it > 0 }?.toString().orEmpty(),
            if (hit.voteAverage > 0) "★ %.1f".format(hit.voteAverage) else "",
        ).filter { it.isNotBlank() }.joinToString(" · ")
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
