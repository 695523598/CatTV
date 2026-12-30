@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ripple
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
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
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.github.avbox.osc.R
import com.github.avbox.osc.api.TmdbApi
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TMDB_SOURCE_KEY
import com.github.avbox.osc.bean.TmdbSearchHit
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.TmdbImages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** 厂牌（出品公司/平台）条目。公司 ID 不内置，运行时用 TMDB search/company 现查。 */
data class Studio(
    val nameCn: String,
    val logoText: String,
    val tagline: String,
    val categories: Set<String>,
    val companyQuery: String,
    val colorStart: Long,
    val colorEnd: Long,
)

private val STUDIO_CATEGORIES = listOf("全部", "影视", "动画", "流媒体", "华语", "日韩", "香港", "台湾")

internal val STUDIOS = listOf(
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

/**
 * 厂牌/首页分区内存缓存（6 小时），避免来回切页反复发 TMDB 请求。
 * 同步 + LRU 上限（多协程并发读写）；同 key 请求 in-flight 合并，
 * 首页四分区/大海报/厂牌页共用一次请求，不再并发双发。
 */
internal object StudioCache {
    private const val TTL_MS = 6L * 60 * 60 * 1000
    private const val PLATFORMS_TTL_MS = 30L * 60 * 1000
    private const val PLATFORMS_NEGATIVE_MS = 5L * 60 * 1000
    private const val MAX_LISTS = 96
    private const val MAX_COMPANIES = 64

    /** TMDB discover/trending 全局并发上限，避免四分区 burst 抢带宽。 */
    val requestSemaphore = Semaphore(4)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val companyIds =
        object : LinkedHashMap<String, Pair<Int, Long>>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Pair<Int, Long>>?,
            ): Boolean = size > MAX_COMPANIES
        }
    private val lists =
        object : LinkedHashMap<String, Pair<List<TmdbSearchHit>, Long>>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Pair<List<TmdbSearchHit>, Long>>?,
            ): Boolean = size > MAX_LISTS
        }
    private val providers = mutableMapOf<String, Pair<List<TmdbApi.TmdbProvider>, Long>>()
    private val inFlight = mutableMapOf<String, Deferred<List<TmdbSearchHit>>>()

    private var platformsCache: Pair<List<HomePlatform>, Long>? = null
    private var platformsFailedAt = 0L
    private var platformsInFlight: Deferred<List<HomePlatform>>? = null

    fun companyId(query: String): Int? = synchronized(companyIds) {
        companyIds[query]?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }?.first
    }

    fun putCompanyId(query: String, id: Int) {
        synchronized(companyIds) { companyIds[query] = id to System.currentTimeMillis() }
    }

    fun list(key: String): List<TmdbSearchHit>? = synchronized(lists) {
        lists[key]?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }?.first
    }

    fun putList(key: String, value: List<TmdbSearchHit>) {
        synchronized(lists) { lists[key] = value to System.currentTimeMillis() }
    }

    /** watch provider 官方列表缓存 6 小时（此前每次 loadHomePlatforms 都重查 CN+US）。 */
    fun providers(region: String): List<TmdbApi.TmdbProvider>? = synchronized(providers) {
        providers[region]?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }?.first
    }

    fun putProviders(region: String, value: List<TmdbApi.TmdbProvider>) {
        synchronized(providers) { providers[region] = value to System.currentTimeMillis() }
    }

    /**
     * 带缓存 + in-flight 合并的列表加载：同 key 并发只发一次请求，
     * 非空结果写 6 小时缓存；失败抛给调用方区分「失败/无数据」，不写缓存。
     * forceRefresh 时跳过缓存读（重试按钮用），仍与 in-flight 合并。
     */
    suspend fun loadList(
        key: String,
        forceRefresh: Boolean = false,
        loader: suspend () -> List<TmdbSearchHit>,
    ): List<TmdbSearchHit> {
        if (!forceRefresh) list(key)?.let { return it }
        val deferred = synchronized(inFlight) {
            inFlight[key] ?: scope.async {
                loader().also { if (it.isNotEmpty()) putList(key, it) }
            }.also { inFlight[key] = it }
        }
        try {
            return deferred.await()
        } finally {
            synchronized(inFlight) {
                if (inFlight[key] === deferred && deferred.isCompleted) inFlight.remove(key)
            }
        }
    }

    /**
     * 播出平台全量数据单例合并：播出平台/平台热榜/大海报 platform 来源共用一次；
     * 结果缓存 30 分钟，失败负缓存 5 分钟（断网回首页不反复重试），
     * forceRefresh（重试按钮）绕过负缓存。
     */
    suspend fun loadPlatforms(
        forceRefresh: Boolean,
        loader: suspend () -> List<HomePlatform>,
    ): List<HomePlatform> {
        val deferred = synchronized(this) {
            val now = System.currentTimeMillis()
            val cached = platformsCache
            if (!forceRefresh && cached != null && now - cached.second < PLATFORMS_TTL_MS) {
                return cached.first
            }
            if (!forceRefresh && platformsFailedAt > 0L &&
                now - platformsFailedAt < PLATFORMS_NEGATIVE_MS
            ) {
                throw IllegalStateException("home platforms load failed recently")
            }
            platformsInFlight ?: scope.async {
                try {
                    loader().also {
                        synchronized(this@StudioCache) {
                            platformsCache = it to System.currentTimeMillis()
                            platformsFailedAt = 0L
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    synchronized(this@StudioCache) {
                        platformsFailedAt = System.currentTimeMillis()
                    }
                    throw e
                }
            }.also { platformsInFlight = it }
        }
        try {
            return deferred.await()
        } finally {
            synchronized(this) {
                if (platformsInFlight === deferred && deferred.isCompleted) {
                    platformsInFlight = null
                }
            }
        }
    }
}

internal fun tmdbReady(): Boolean = try {
    KV.get(KVKeys.TMDB_ENABLE, false) && KV.get(KVKeys.TMDB_API_KEY, "").isNotBlank()
} catch (e: Exception) {
    false
}

internal fun tmdbKey(): String = KV.get(KVKeys.TMDB_API_KEY, "").trim()
internal fun tmdbBase(): String = KV.get(KVKeys.TMDB_API_BASE, "")

/**
 * TMDB 就绪状态：页面每次回到前台（切回 tab/从配置管理返回）重读，
 * 填完 key 回来分区立刻出现。此前 remember 一次性缓存，填 key 回来
 * 仍显示无 key，要杀进程才恢复。Pager 页生命周期由 MainScreen 按
 * targetPage 给 RESUMED/STARTED，切回目标页即触发 ON_RESUME。
 */
@Composable
internal fun rememberTmdbReady(): Boolean {
    var ready by remember { mutableStateOf(tmdbReady()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ready = tmdbReady() }
    return ready
}

/**
 * 厂牌作品一页（公司 ID 现查+缓存，电影+剧集 discover 合并），厂牌页与首页大卡共用。
 * 电影+剧集双路都失败时抛错，让调用方区分「加载失败重试」与「暂无作品」；
 * 单路失败用另一路结果。
 */
internal suspend fun loadStudioWorksPage(studio: Studio, targetPage: Int): List<TmdbSearchHit> {
    val client = TmdbApi.DefaultTmdbClient()
    val companyId = StudioCache.companyId(studio.companyQuery) ?: run {
        val companies = StudioCache.requestSemaphore.withPermit {
            client.searchCompany(tmdbKey(), tmdbBase(), studio.companyQuery)
        }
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
                StudioCache.requestSemaphore.withPermit {
                    client.discoverByCompany(tmdbKey(), tmdbBase(), "movie", companyId, targetPage)
                }
            }
        }
        val tv = async {
            runCatching {
                StudioCache.requestSemaphore.withPermit {
                    client.discoverByCompany(tmdbKey(), tmdbBase(), "tv", companyId, targetPage)
                }
            }
        }
        val movieResult = movies.await()
        val tvResult = tv.await()
        if (movieResult.isFailure && tvResult.isFailure) {
            throw movieResult.exceptionOrNull()
                ?: IllegalStateException("discover by company failed")
        }
        (movieResult.getOrDefault(emptyList()) + tvResult.getOrDefault(emptyList()))
            .distinctBy { it.mediaType + "_" + it.id }
            .sortedByDescending { it.popularity }
    }
}

@Composable
fun StudioPage(
    contentPadding: PaddingValues,
    externalStudio: Studio? = null,
    onExternalConsumed: () -> Unit = {},
    onClose: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    var category by remember { mutableStateOf(STUDIO_CATEGORIES.first()) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Studio?>(null) }
    var hotMovies by remember { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var hotTv by remember { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    // 填完 key 回来重读就绪状态，不再 remember 一次性缓存到杀进程
    val ready = rememberTmdbReady()
    // 厂牌页首次真正可见才加载热门榜：Pager 预组合（STARTED）时不发请求
    var pageResumed by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { pageResumed = true }

    // 首页厂牌大卡点进来：直接打开该厂牌作品列表
    LaunchedEffect(externalStudio) {
        if (externalStudio != null) {
            selected = externalStudio
            onExternalConsumed()
        }
    }
    // 作品列表层系统返回键先回厂牌网格（此前无 handler，落到全局再按一次退出）
    BackHandler(enabled = selected != null) { selected = null }
    // 全屏打开（导航里没有厂牌页时）且停在厂牌列表层，返回键关闭
    if (onClose != null && selected == null) {
        BackHandler { onClose() }
    }

    LaunchedEffect(ready, pageResumed) {
        if (!ready || !pageResumed) return@LaunchedEffect
        val client = TmdbApi.DefaultTmdbClient()
        // 缓存键与首页热门榜单统一（home_trending_*，存全量、显示取前 3），
        // 同一榜单不再查两遍；loadList 与首页并发时 in-flight 合并
        if (hotMovies.isEmpty()) {
            runCatching {
                StudioCache.loadList("home_trending_movie") {
                    StudioCache.requestSemaphore.withPermit {
                        client.trending(tmdbKey(), tmdbBase(), "movie")
                    }
                }
            }.onSuccess { hotMovies = it.take(3) }
        }
        if (hotTv.isEmpty()) {
            runCatching {
                StudioCache.loadList("home_trending_tv") {
                    StudioCache.requestSemaphore.withPermit {
                        client.trending(tmdbKey(), tmdbBase(), "tv")
                    }
                }
            }.onSuccess { hotTv = it.take(3) }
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onClose != null && selected == null) {
                    TextButton(onClick = onClose) { Text("‹ 返回") }
                }
                Text(
                    text = stringResource(R.string.tab_studio),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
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
                        NoTmdbHint()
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

/** 无 TMDB key 提示 + 去配置管理填 key 的跳转按钮（填完回来页面自动重读就绪状态）。 */
@Composable
private fun NoTmdbHint() {
    val context = LocalContext.current
    Column {
        Text(
            text = stringResource(R.string.studio_no_tmdb),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { ConfigManageActivity.start(context) }) {
            Text("去填 TMDB key")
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
    var endReached by remember(studio) { mutableStateOf(false) }
    var retryTick by remember(studio) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    suspend fun loadPage(targetPage: Int): List<TmdbSearchHit> =
        loadStudioWorksPage(studio, targetPage)

    LaunchedEffect(studio, ready, retryTick) {
        if (!ready) return@LaunchedEffect
        loading = true
        failed = false
        // 第 1 页与首页厂牌卡背景图共用缓存/in-flight，不重复请求；重试时强制刷新
        runCatching {
            StudioCache.loadList(
                "works_" + studio.companyQuery,
                forceRefresh = retryTick > 0,
            ) { loadPage(1) }
        }
            .onSuccess {
                works = it
                page = 1
                endReached = false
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
                NoTmdbHint()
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
                // 到底（空页或全是重复）后按钮消失，不再反复点同一页
                if (!endReached) {
                    item(key = "more") {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(
                                enabled = !loading,
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        runCatching { loadPage(page + 1) }
                                            .onSuccess { more ->
                                                val merged = (works + more)
                                                    .distinctBy { it.mediaType + "_" + it.id }
                                                if (merged.size == works.size) {
                                                    endReached = true
                                                } else {
                                                    page += 1
                                                    works = merged
                                                }
                                            }
                                            .onFailure {
                                                // 已有作品时加载更多失败也要给提示，不静默
                                                Toast.makeText(
                                                    context,
                                                    R.string.studio_load_failed,
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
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

// ---------------------------------------------------------------------------
// 首页分区：播出平台 / 热门榜单 / 影视与动画厂牌 / 平台热榜
// 数据走 TMDB 真数据，异步加载不阻塞首页；失败静默隐藏对应分区/卡。
// ---------------------------------------------------------------------------

enum class TmdbHomeListKind { HOT_MOVIE, HOT_ALL, PLATFORM }

data class TmdbHomeListRequest(
    val title: String,
    val kind: TmdbHomeListKind,
    val providerId: Int = 0,
    val region: String = "CN",
)

internal data class HomePlatformSpec(
    val displayName: String,
    val logoText: String,
    val aliases: List<String>,
    val colorStart: Long,
    val colorEnd: Long,
)

internal data class HomePlatform(
    val spec: HomePlatformSpec,
    val provider: TmdbApi.TmdbProvider,
    val region: String,
    val works: List<TmdbSearchHit>,
)

// 只列想展示的平台，ID 运行时从 TMDB watch provider 官方列表现查匹配，查不到不硬凑
private val HOME_PLATFORM_SPECS = listOf(
    HomePlatformSpec("Netflix", "NETFLIX", listOf("netflix"), 0xFFB00610, 0xFF1A0000),
    HomePlatformSpec("Disney+", "Disney+", listOf("disney plus", "disney+"), 0xFF113CCF, 0xFF050A2E),
    HomePlatformSpec("腾讯视频", "腾讯视频", listOf("tencent video", "腾讯视频"), 0xFF0F4C81, 0xFF041E33),
    HomePlatformSpec("爱奇艺", "爱奇艺", listOf("iqiyi", "爱奇艺"), 0xFF1E9E4A, 0xFF06280F),
    HomePlatformSpec("优酷", "优酷", listOf("youku", "优酷"), 0xFF1B6AC9, 0xFF06182E),
    HomePlatformSpec("芒果TV", "芒果TV", listOf("mango tv", "芒果tv", "芒果"), 0xFFF2790F, 0xFF3D1C02),
    HomePlatformSpec("HBO Max", "Max", listOf("max", "hbo max"), 0xFF2B2B8F, 0xFF0A0A2E),
    HomePlatformSpec("Apple TV+", "Apple TV+", listOf("apple tv plus", "apple tv+"), 0xFF3A3A3C, 0xFF101012),
    HomePlatformSpec("Amazon", "prime video", listOf("amazon prime video", "prime video"), 0xFF146EB4, 0xFF06263F),
)

private fun normalizeProviderName(name: String): String =
    name.lowercase().replace("+", " plus").replace(Regex("[^a-z0-9\\u4e00-\\u9fff]"), "")

private suspend fun loadPlatformWorks(
    providerId: Int,
    region: String,
    targetPage: Int,
): List<TmdbSearchHit> {
    val client = TmdbApi.DefaultTmdbClient()
    return coroutineScope {
        val movies = async {
            runCatching {
                StudioCache.requestSemaphore.withPermit {
                    client.discoverByProvider(
                        tmdbKey(), tmdbBase(), "movie", providerId, region, targetPage,
                    )
                }
            }
        }
        val tv = async {
            runCatching {
                StudioCache.requestSemaphore.withPermit {
                    client.discoverByProvider(
                        tmdbKey(), tmdbBase(), "tv", providerId, region, targetPage,
                    )
                }
            }
        }
        val movieResult = movies.await()
        val tvResult = tv.await()
        // 双路都失败抛错区分「失败重试/暂无作品」，单路失败用另一路
        if (movieResult.isFailure && tvResult.isFailure) {
            throw movieResult.exceptionOrNull()
                ?: IllegalStateException("discover by provider failed")
        }
        (movieResult.getOrDefault(emptyList()) + tvResult.getOrDefault(emptyList()))
            .distinctBy { it.mediaType + "_" + it.id }
            .sortedByDescending { it.popularity }
    }
}

/**
 * 播出平台全量数据（首页播出平台/平台热榜分区与大海报来源共用）：
 * 单例 in-flight 合并 + 结果缓存 30 分钟 + 失败负缓存 5 分钟（见 StudioCache），
 * CN 优先、US 兜底查官方 provider 列表（缓存 6 小时）按名匹配，
 * 作品走 6 小时缓存，匹配不到或无作品的平台不返回、不硬凑。
 * 全部失败时抛错，调用方区分「失败重试」与「无数据隐藏」。
 */
private suspend fun loadHomePlatforms(forceRefresh: Boolean = false): List<HomePlatform> =
    StudioCache.loadPlatforms(forceRefresh) { loadHomePlatformsInternal() }

private suspend fun loadHomePlatformsInternal(): List<HomePlatform> {
    val client = TmdbApi.DefaultTmdbClient()
    suspend fun providersOf(region: String): List<TmdbApi.TmdbProvider>? =
        StudioCache.providers(region) ?: runCatching {
            StudioCache.requestSemaphore.withPermit {
                client.watchProviders(tmdbKey(), tmdbBase(), "tv", region)
            }
        }.getOrNull()?.also { StudioCache.putProviders(region, it) }
    val (cn, us) = coroutineScope {
        val cnDeferred = async { providersOf("CN") }
        val usDeferred = async { providersOf("US") }
        cnDeferred.await() to usDeferred.await()
    }
    if (cn == null && us == null) {
        throw IllegalStateException("watch providers load failed")
    }
    val matched = HOME_PLATFORM_SPECS.mapNotNull { spec ->
        val aliases = spec.aliases.map { normalizeProviderName(it) }
        val inCn = cn?.firstOrNull { normalizeProviderName(it.name) in aliases }
        val inUs = us?.firstOrNull { normalizeProviderName(it.name) in aliases }
        when {
            inCn != null -> Triple(spec, inCn, "CN")
            inUs != null -> Triple(spec, inUs, "US")
            else -> null
        }
    }
    if (matched.isEmpty()) return emptyList()
    val results = coroutineScope {
        matched.map { (spec, provider, region) ->
            async {
                val cacheKey = "home_platform_" + provider.id + "_" + region
                val worksResult = runCatching {
                    StudioCache.loadList(cacheKey) {
                        loadPlatformWorks(provider.id, region, 1)
                    }
                }
                HomePlatform(
                    spec, provider, region, worksResult.getOrDefault(emptyList()),
                ) to worksResult.isFailure
            }
        }.map { it.await() }
    }
    val failures = results.count { it.second }
    val withWorks = results.map { it.first }.filter { it.works.isNotEmpty() }
    // 匹配到的平台全因请求失败无作品：算失败（负缓存+重试入口），不装作无数据
    if (withWorks.isEmpty() && failures == matched.size) {
        throw IllegalStateException("platform discover failed")
    }
    return withWorks
}

/** TMDB 影片转大海报条目：背景图优先，sourceKey 标 tmdb 点击走聚合搜索。 */
private fun TmdbSearchHit.toHeroVideo(): Movie.Video = Movie.Video().apply {
    name = title
    en = originalTitle
    year = this@toHeroVideo.year
    pic = if (!backdropPath.isNullOrBlank()) {
        TmdbImages.backdropUrl(backdropPath)
    } else {
        TmdbImages.imageUrl(posterPath, true)
    }
    note = if (voteAverage > 0) String.format(java.util.Locale.US, "%.1f", voteAverage) else null
    sourceKey = TMDB_SOURCE_KEY
}

/**
 * 大海报 TMDB 来源数据（热门榜单/播出平台/厂牌/平台热榜），复用各分区已有缓存，
 * 不重复大请求；无 key/查不到返回空，首页回退推荐。
 * - hot：trending all（与热门榜单分区同缓存），空时 trending movie 兜底
 * - platform：各平台作品合并按热度
 * - platform_hot：每平台取榜首轮排（平台热榜口径）
 * - studio：前 6 个厂牌各取热门前 2 合并（作品缓存与厂牌卡共用）
 */
internal suspend fun loadHeroTmdbVideos(source: String): List<Movie.Video> {
    if (!tmdbReady()) return emptyList()
    val client = TmdbApi.DefaultTmdbClient()
    val hits: List<TmdbSearchHit> = when (source) {
        "hot" -> {
            val all = runCatching {
                StudioCache.loadList("home_trending_all") {
                    StudioCache.requestSemaphore.withPermit {
                        client.trending(tmdbKey(), tmdbBase(), "all")
                    }
                }
            }.getOrDefault(emptyList())
            all.ifEmpty {
                runCatching {
                    StudioCache.loadList("home_trending_movie") {
                        StudioCache.requestSemaphore.withPermit {
                            client.trending(tmdbKey(), tmdbBase(), "movie")
                        }
                    }
                }.getOrDefault(emptyList())
            }
        }
        "platform" -> runCatching { loadHomePlatforms() }
            .getOrDefault(emptyList())
            .flatMap { it.works }
            .sortedByDescending { it.popularity }
        "platform_hot" -> runCatching { loadHomePlatforms() }
            .getOrDefault(emptyList())
            .flatMap { platform -> platform.works.take(3) }
        "studio" -> coroutineScope {
            STUDIOS.take(6).map { studio ->
                async {
                    val works = runCatching {
                        StudioCache.loadList("works_" + studio.companyQuery) {
                            loadStudioWorksPage(studio, 1)
                        }
                    }.getOrDefault(emptyList())
                    works.take(2)
                }
            }.flatMap { it.await() }
        }.sortedByDescending { it.popularity }
        else -> emptyList()
    }
    return hits
        .filter { it.title.isNotBlank() && (!it.backdropPath.isNullOrBlank() || it.posterPath.isNotBlank()) }
        .distinctBy { it.mediaType + "_" + it.id }
        .take(20)
        .map { it.toHeroVideo() }
}

/**
 * 新加四类卡（厂牌/播出平台/平台热榜/热门榜单）专用点击特效：
 * 按压轻微缩小+高光+阴影，松手回弹；点开时放大淡出再执行跳转，不生硬跳页。
 * 原有影片卡不走这套，保持原样。详情页是独立 Activity，共享元素过渡做不到，
 * 用卡片放大淡出的连贯动画替代。
 */
@Composable
private fun Modifier.cardPressEffect(onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val opening = remember { Animatable(0f) }
    // 防双击：开启动画窗内重复点击不重复触发 onClick（重复开列表/跳搜索）
    var openingInProgress by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(120),
        label = "cardPressScale",
    )
    return this
        .graphicsLayer {
            val open = opening.value
            val scale = pressScale * (1f + 0.03f * open)
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.25f * open
            shadowElevation = (if (pressed) 14f else 6f) + 10f * open
            shape = RoundedCornerShape(16.dp)
        }
        .drawWithContent {
            drawContent()
            val highlight = (if (pressed) 0.14f else 0f) + 0.10f * opening.value
            if (highlight > 0f) {
                drawRect(Color.White.copy(alpha = highlight))
            }
        }
        .clickable(
            interactionSource = interactionSource,
            indication = ripple(),
        ) {
            if (openingInProgress) return@clickable
            openingInProgress = true
            scope.launch {
                try {
                    opening.snapTo(0f)
                    opening.animateTo(1f, animationSpec = tween(160))
                    onClick()
                    delay(60)
                    opening.snapTo(0f)
                } finally {
                    openingInProgress = false
                }
            }
        }
}

@Composable
internal fun StudioHomeSections(
    onOpenStudioPage: () -> Unit,
    onStudioClick: (Studio) -> Unit,
    onOpenList: (TmdbHomeListRequest) -> Unit,
    onFilmClick: (TmdbSearchHit) -> Unit,
    modifier: Modifier = Modifier,
    // 编辑布局：只渲染指定分区（首页按布局顺序逐个排），null 渲染全部四分区；
    // titleOverride 为编辑布局改名后的分区标题。
    onlySection: HomeSettings.HomeExtraSection? = null,
    titleOverride: String? = null,
) {
    // 填完 key 回首页重读就绪状态，三分区立刻出现（此前 remember 一次性缓存）
    val ready = rememberTmdbReady()
    val sectionOrder = if (onlySection != null) {
        listOf(onlySection)
    } else {
        HomeSettings.HomeExtraSection.entries
    }
    val needHot = onlySection == null ||
        onlySection == HomeSettings.HomeExtraSection.Hot
    val needPlatforms = onlySection == null ||
        onlySection == HomeSettings.HomeExtraSection.Platform ||
        onlySection == HomeSettings.HomeExtraSection.PlatformHot
    var hotMovies by remember { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var hotAll by remember { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var platforms by remember { mutableStateOf<List<HomePlatform>>(emptyList()) }
    // 加载失败与无数据区分：失败显示重试行，无数据/无 key 静默隐藏且不留空距
    var loadFailed by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(ready, needHot, needPlatforms, retryTick) {
        if (!ready) return@LaunchedEffect
        val client = TmdbApi.DefaultTmdbClient()
        var failed = false
        // 热门榜单：trending movie / trending all，缓存 6 小时 + in-flight 合并；
        // 分区隐藏时不请求。缓存键与厂牌页统一。
        if (needHot) {
            if (hotMovies.size < 3) {
                runCatching {
                    StudioCache.loadList(
                        "home_trending_movie",
                        forceRefresh = retryTick > 0,
                    ) {
                        StudioCache.requestSemaphore.withPermit {
                            client.trending(tmdbKey(), tmdbBase(), "movie")
                        }
                    }
                }.onSuccess { hotMovies = it }
                    .onFailure { failed = true }
            }
            if (hotAll.size < 3) {
                runCatching {
                    StudioCache.loadList(
                        "home_trending_all",
                        forceRefresh = retryTick > 0,
                    ) {
                        StudioCache.requestSemaphore.withPermit {
                            client.trending(tmdbKey(), tmdbBase(), "all")
                        }
                    }
                }.onSuccess { hotAll = it }
                    .onFailure { failed = true }
            }
        }
        // 播出平台/平台热榜都隐藏时不请求平台数据；
        // 两分区实例与大海报共用 loadHomePlatforms 单例合并，只发一次
        if (needPlatforms) {
            runCatching { loadHomePlatforms(forceRefresh = retryTick > 0) }
                .onSuccess { platforms = it }
                .onFailure { failed = true }
        }
        loadFailed = failed
    }

    Column(modifier = modifier) {
        // 按用户在设置里排的顺序渲染四分区，隐藏的不渲染
        sectionOrder.forEach { section ->
            when (section) {
                HomeSettings.HomeExtraSection.Platform -> {
        // 播出平台（无 key/无数据不渲染也不留空距，间距只随内容出现）
        if (platforms.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            HomeSectionHeader(title = titleOverride ?: stringResource(R.string.home_platform_section))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(platforms, key = { it.provider.id.toString() + it.region }) { platform ->
                    HomePlatformCard(
                        platform = platform,
                        onClick = {
                            onOpenList(
                                TmdbHomeListRequest(
                                    title = platform.spec.displayName,
                                    kind = TmdbHomeListKind.PLATFORM,
                                    providerId = platform.provider.id,
                                    region = platform.region,
                                ),
                            )
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
                }
                HomeSettings.HomeExtraSection.Hot -> {
        // 热门榜单
        if (hotMovies.isNotEmpty() || hotAll.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            HomeSectionHeader(title = titleOverride ?: stringResource(R.string.home_hot_section))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (hotMovies.isNotEmpty()) {
                    item(key = "hot_movie") {
                        HomeRankCard(
                            title = stringResource(R.string.home_hot_movie_card),
                            hits = hotMovies.take(3),
                            onOpenList = {
                                onOpenList(
                                    TmdbHomeListRequest(
                                        title = "热门电影",
                                        kind = TmdbHomeListKind.HOT_MOVIE,
                                    ),
                                )
                            },
                            onFilmClick = onFilmClick,
                        )
                    }
                }
                if (hotAll.isNotEmpty()) {
                    item(key = "hot_all") {
                        HomeRankCard(
                            title = stringResource(R.string.home_hot_tmdb_card),
                            hits = hotAll.take(3),
                            onOpenList = {
                                onOpenList(
                                    TmdbHomeListRequest(
                                        title = "TMDB 热门",
                                        kind = TmdbHomeListKind.HOT_ALL,
                                    ),
                                )
                            },
                            onFilmClick = onFilmClick,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
                }
                HomeSettings.HomeExtraSection.Studio -> {
        // 影视与动画厂牌（无 key 也显示渐变卡，点进列表按厂牌页无 key 提示）
        Spacer(modifier = Modifier.height(8.dp))
        HomeSectionHeader(
            title = titleOverride ?: stringResource(R.string.home_studio_section),
            onMore = onOpenStudioPage,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(STUDIOS, key = { it.companyQuery }) { studio ->
                HomeStudioCard(
                    studio = studio,
                    ready = ready,
                    onClick = { onStudioClick(studio) },
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
                }
                HomeSettings.HomeExtraSection.PlatformHot -> {
        // 平台热榜
        if (platforms.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            HomeSectionHeader(title = titleOverride ?: stringResource(R.string.home_platform_hot_section))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(platforms, key = { "hot_" + it.provider.id + it.region }) { platform ->
                    HomeRankCard(
                        title = stringResource(
                            R.string.home_platform_hot_card,
                            platform.spec.displayName,
                        ),
                        hits = platform.works.take(3),
                        onOpenList = {
                            onOpenList(
                                TmdbHomeListRequest(
                                    title = platform.spec.displayName,
                                    kind = TmdbHomeListKind.PLATFORM,
                                    providerId = platform.provider.id,
                                    region = platform.region,
                                ),
                            )
                        },
                        onFilmClick = onFilmClick,
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
                }
            }
        }
        // 加载失败（断网/key 错）与无数据区分：失败给重试行；
        // 平台热榜与播出平台同数据，不重复出行
        val sectionDataEmpty = (needPlatforms && platforms.isEmpty()) ||
            (needHot && hotMovies.isEmpty() && hotAll.isEmpty())
        if (ready && loadFailed && sectionDataEmpty &&
            onlySection != HomeSettings.HomeExtraSection.PlatformHot &&
            onlySection != HomeSettings.HomeExtraSection.Studio
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.studio_load_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { retryTick++ }) {
                    Text(stringResource(R.string.studio_retry))
                }
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(title: String, onMore: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (onMore != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(24.dp)
                    .clickable { onMore() },
            )
        }
    }
}

/** 首页大卡宽度：约屏宽 78%，上限 340dp。 */
@Composable
private fun homeBigCardWidth(): androidx.compose.ui.unit.Dp {
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    return minOf(screenWidth * 0.78f, 340.dp)
}

@Composable
private fun HomeStudioCard(studio: Studio, ready: Boolean, onClick: () -> Unit) {
    var backdrop by remember(studio) { mutableStateOf("") }
    val context = LocalContext.current
    // 卡片滑到才异步查背景图（复用厂牌作品缓存/in-flight 合并），不阻塞首页
    LaunchedEffect(studio, ready) {
        if (!ready) return@LaunchedEffect
        val works = runCatching {
            StudioCache.loadList("works_" + studio.companyQuery) {
                loadStudioWorksPage(studio, 1)
            }
        }.getOrDefault(emptyList())
        backdrop = works.firstOrNull { !it.backdropPath.isNullOrBlank() }?.backdropPath.orEmpty()
    }
    Box(
        modifier = Modifier
            .width(homeBigCardWidth())
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(studio.colorStart), Color(studio.colorEnd)),
                ),
            )
            .cardPressEffect { onClick() },
    ) {
        if (backdrop.isNotBlank()) {
            AsyncImage(
                // 背景图后到淡入，不再渐变底上硬闪换图
                model = ImageRequest.Builder(context)
                    .data(TmdbImages.backdropUrl(backdrop))
                    .crossfade(true)
                    .build(),
                contentDescription = studio.nameCn,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f),
                            ),
                        ),
                    ),
            )
        }
        Text(
            text = studio.logoText,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 24.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
        ) {
            Text(
                text = studio.nameCn,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = studio.tagline,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomePlatformCard(platform: HomePlatform, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(homeBigCardWidth())
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(platform.spec.colorStart), Color(platform.spec.colorEnd)),
                ),
            )
            .cardPressEffect { onClick() },
    ) {
        // 右侧代表作海报拼贴（斜排三张）
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy((-14).dp),
        ) {
            platform.works.take(3).forEachIndexed { index, hit ->
                if (hit.posterPath.isNotBlank()) {
                    AsyncImage(
                        model = TmdbImages.imageUrl(hit.posterPath, false),
                        contentDescription = hit.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(62.dp)
                            .aspectRatio(2f / 3f)
                            .rotate((index - 1) * 7f)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp, end = 120.dp),
        ) {
            Text(
                text = platform.spec.logoText,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = platform.spec.displayName,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeRankCard(
    title: String,
    hits: List<TmdbSearchHit>,
    onOpenList: () -> Unit,
    onFilmClick: (TmdbSearchHit) -> Unit,
) {
    // 整卡共享按压状态：标题/海报拼贴/片名任一处按下，整卡缩小+高光，点开放大淡出再跳
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val opening = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(120),
        label = "rankCardPressScale",
    )
    // 防双击：整卡三处点击区共用一个开启动画窗标记
    var openingInProgress by remember { mutableStateOf(false) }
    fun openWithEffect(action: () -> Unit) {
        if (openingInProgress) return
        openingInProgress = true
        scope.launch {
            try {
                opening.snapTo(0f)
                opening.animateTo(1f, animationSpec = tween(160))
                action()
                delay(60)
                opening.snapTo(0f)
            } finally {
                openingInProgress = false
            }
        }
    }
    Column(
        modifier = Modifier
            .width(homeBigCardWidth())
            .graphicsLayer {
                val open = opening.value
                val scale = pressScale * (1f + 0.03f * open)
                scaleX = scale
                scaleY = scale
                alpha = 1f - 0.25f * open
                shadowElevation = (if (pressed) 14f else 6f) + 10f * open
                shape = RoundedCornerShape(16.dp)
            }
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .drawWithContent {
                drawContent()
                val highlight = (if (pressed) 0.14f else 0f) + 0.10f * opening.value
                if (highlight > 0f) {
                    drawRect(Color.White.copy(alpha = highlight))
                }
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                ) { openWithEffect(onOpenList) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "🏆 $title",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        // 三张海报斜拼
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                ) { openWithEffect(onOpenList) },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            hits.forEachIndexed { index, hit ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(16f / 11f)
                        .rotate((index - 1) * 3f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    val path = hit.backdropPath.orEmpty().ifBlank { hit.posterPath }
                    if (path.isNotBlank()) {
                        AsyncImage(
                            model = if (hit.backdropPath.isNullOrBlank()) {
                                TmdbImages.imageUrl(path, false)
                            } else {
                                TmdbImages.backdropUrl(path)
                            },
                            contentDescription = hit.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        hits.forEachIndexed { index, hit ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                    ) { openWithEffect { onFilmClick(hit) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = hit.title,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 首页榜单/平台卡点开的通用 TMDB 列表页（全屏覆盖，复用厂牌作品网格样式）。 */
@Composable
internal fun TmdbHomeListPage(
    request: TmdbHomeListRequest,
    contentPadding: PaddingValues,
    onClose: () -> Unit,
    onFilmClick: (TmdbSearchHit) -> Unit,
) {
    val navBottom = contentPadding.calculateBottomPadding()
    val ready = rememberTmdbReady()
    var works by remember(request) { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var loading by remember(request) { mutableStateOf(false) }
    var failed by remember(request) { mutableStateOf(false) }
    var page by remember(request) { mutableIntStateOf(1) }
    var endReached by remember(request) { mutableStateOf(false) }
    var retryTick by remember(request) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    suspend fun loadPage(targetPage: Int): List<TmdbSearchHit> {
        val client = TmdbApi.DefaultTmdbClient()
        return when (request.kind) {
            TmdbHomeListKind.HOT_MOVIE -> StudioCache.requestSemaphore.withPermit {
                client.trending(tmdbKey(), tmdbBase(), "movie", targetPage)
            }
            TmdbHomeListKind.HOT_ALL -> StudioCache.requestSemaphore.withPermit {
                client.trending(tmdbKey(), tmdbBase(), "all", targetPage)
            }
            TmdbHomeListKind.PLATFORM ->
                loadPlatformWorks(request.providerId, request.region, targetPage)
        }
    }

    // 第 1 页复用首页分区缓存/in-flight（点卡进列表不重发同一请求），重试强制刷新
    suspend fun loadFirstPage(): List<TmdbSearchHit> {
        val cacheKey = when (request.kind) {
            TmdbHomeListKind.HOT_MOVIE -> "home_trending_movie"
            TmdbHomeListKind.HOT_ALL -> "home_trending_all"
            TmdbHomeListKind.PLATFORM ->
                "home_platform_" + request.providerId + "_" + request.region
        }
        return StudioCache.loadList(cacheKey, forceRefresh = retryTick > 0) { loadPage(1) }
    }

    BackHandler { onClose() }

    LaunchedEffect(request, ready, retryTick) {
        if (!ready) return@LaunchedEffect
        loading = true
        failed = false
        runCatching { loadFirstPage() }
            .onSuccess {
                works = it
                page = 1
                endReached = false
            }
            .onFailure { failed = true }
        loading = false
    }

    AppTopBarScaffold(
        titleContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text("‹ 返回") }
                Text(
                    text = request.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) { topPad, _ ->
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
            when {
                !ready -> item(key = "no_tmdb") {
                    NoTmdbHint()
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
                    // 到底（空页或全是重复）后按钮消失，不再反复点同一页
                    if (!endReached) {
                        item(key = "more") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(
                                    enabled = !loading,
                                    onClick = {
                                        scope.launch {
                                            loading = true
                                            runCatching { loadPage(page + 1) }
                                                .onSuccess { more ->
                                                    val merged = (works + more)
                                                        .distinctBy {
                                                            it.mediaType + "_" + it.id
                                                        }
                                                    if (merged.size == works.size) {
                                                        endReached = true
                                                    } else {
                                                        page += 1
                                                        works = merged
                                                    }
                                                }
                                                .onFailure {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.studio_load_failed,
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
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
    }
}
