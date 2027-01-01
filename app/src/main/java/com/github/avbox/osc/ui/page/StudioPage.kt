@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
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
import com.github.avbox.osc.api.RatingLookup
import com.github.avbox.osc.api.TmdbApi
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.TMDB_SOURCE_KEY
import com.github.avbox.osc.bean.TmdbSearchHit
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.PosterVividFilter
import com.github.avbox.osc.ui.components.RatingBadgesInline
import com.github.avbox.osc.ui.components.SkeletonBox
import com.github.avbox.osc.ui.components.posterEntrance
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    // 动态聚合/现查补齐（精选厂牌默认空，聚合命中或 search/company 后填）：
    val companyId: Int = 0,
    val logoPath: String = "",
    val backdropPath: String = "",
    /** 聚合样本里该厂牌作品数（真实计数，文案「精选 X 部」），0 不显示。 */
    val featuredCount: Int = 0,
    val representative: String = "",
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

    private var dynamicStudiosCache: Pair<List<Studio>, Long>? = null
    private var dynamicStudiosInFlight: Deferred<List<Studio>>? = null

    private var platformsCache: Pair<List<HomePlatform>, Long>? = null
    private val companyLogos = mutableMapOf<String, Pair<String, Long>>()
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

    /** 平台数据同步读缓存（6 小时内直接显示，不等 effect 往返）。 */
    fun cachedPlatforms(): List<HomePlatform>? = synchronized(this) {
        platformsCache
            ?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }
            ?.first
    }

    fun companyLogo(query: String): String? = synchronized(companyLogos) {
        companyLogos[query]
            ?.takeIf { System.currentTimeMillis() - it.second < TTL_MS }
            ?.first
    }

    fun putCompanyLogo(query: String, logoPath: String) {
        if (logoPath.isBlank()) return
        synchronized(companyLogos) {
            companyLogos[query] = logoPath to System.currentTimeMillis()
        }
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

    /** 动态厂牌清单缓存 6 小时 + in-flight 合并（聚合请求多，只跑一次）。 */
    suspend fun loadDynamicStudios(loader: suspend () -> List<Studio>): List<Studio> {
        val deferred = synchronized(this) {
            val cached = dynamicStudiosCache
            if (cached != null && System.currentTimeMillis() - cached.second < TTL_MS) {
                return cached.first
            }
            dynamicStudiosInFlight ?: scope.async {
                loader().also {
                    if (it.size > STUDIOS.size) {
                        synchronized(this@StudioCache) {
                            dynamicStudiosCache = it to System.currentTimeMillis()
                        }
                    }
                }
            }.also { dynamicStudiosInFlight = it }
        }
        try {
            return deferred.await()
        } finally {
            synchronized(this) {
                if (dynamicStudiosInFlight === deferred && deferred.isCompleted) {
                    dynamicStudiosInFlight = null
                }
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
/**
 * 厂牌作品一页的筛选条件（详情页胶囊）：mediaFilter all/movie/tv，
 * year 0=不限，sort popularity/rating/latest。
 * 默认值即旧行为（全部+不限年份+热度），首页大卡/大海报调用不变。
 */
internal suspend fun loadStudioWorksPage(
    studio: Studio,
    targetPage: Int,
    mediaFilter: String = "all",
    year: Int = 0,
    sort: String = "popularity",
): List<TmdbSearchHit> {
    val client = TmdbApi.DefaultTmdbClient()
    val companyId = studio.companyId.takeIf { it > 0 }
        ?: StudioCache.companyId(studio.companyQuery) ?: run {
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
    // 排序映射 discover sort_by：最新电影/剧集字段不同，评分的 vote_count
    // 门槛在 TmdbApi.discoverByCompany 内统一加
    fun sortByOf(mediaType: String): String = when (sort) {
        "rating" -> "vote_average.desc"
        "latest" -> if (mediaType == "tv") "first_air_date.desc"
        else "primary_release_date.desc"
        else -> "popularity.desc"
    }
    suspend fun discover(mediaType: String): Result<List<TmdbSearchHit>> = runCatching {
        StudioCache.requestSemaphore.withPermit {
            client.discoverByCompany(
                tmdbKey(), tmdbBase(), mediaType, companyId, targetPage,
                year = year, sortBy = sortByOf(mediaType),
            )
        }
    }
    return coroutineScope {
        val movies = if (mediaFilter == "tv") null else async { discover("movie") }
        val tv = if (mediaFilter == "movie") null else async { discover("tv") }
        val movieResult = movies?.await()
        val tvResult = tv?.await()
        val results = listOfNotNull(movieResult, tvResult)
        if (results.all { it.isFailure }) {
            throw results.firstNotNullOfOrNull { it.exceptionOrNull() }
                ?: IllegalStateException("discover by company failed")
        }
        val merged = results.flatMap { it.getOrDefault(emptyList()) }
            .distinctBy { it.mediaType + "_" + it.id }
        // 单类型服务端已按所选排序排好，不本地重排（最新排序本地只有年份
        // 粒度，重排会打乱同年内的日期顺序）；全部=两路合并后按所选排序本地再排
        if (mediaFilter != "all") {
            merged
        } else when (sort) {
            "rating" -> merged.sortedWith(
                compareByDescending<TmdbSearchHit> { it.voteAverage }
                    .thenByDescending { it.voteCount },
            )
            "latest" -> merged.sortedWith(
                compareByDescending<TmdbSearchHit> { it.year }
                    .thenByDescending { it.popularity },
            )
            else -> merged.sortedByDescending { it.popularity }
        }
    }
}

private val STUDIO_PALETTE = listOf(
    0xFF8E0E00L to 0xFF3B0000L, 0xFF1D6FB8L to 0xFF0B2A4AL,
    0xFF3E7C4FL to 0xFF14301EL, 0xFF5B4B8AL to 0xFF1E1838L,
    0xFFB23A48L to 0xFF3D0E14L, 0xFF205E63L to 0xFF0A2426L,
    0xFF9A6B1FL to 0xFF332207L, 0xFF27408BL to 0xFF0A1430L,
)

private fun studioCategories(originCountry: String, isNetwork: Boolean, animation: Boolean): Set<String> {
    val cats = mutableSetOf<String>()
    when (originCountry.uppercase()) {
        "CN" -> cats += setOf("华语", "影视")
        "HK" -> cats += setOf("香港", "华语")
        "TW" -> cats += setOf("台湾", "华语")
        "JP", "KR" -> cats += setOf("日韩", "影视")
        else -> cats += "影视"
    }
    if (isNetwork) cats += "流媒体"
    if (animation) cats += "动画"
    return cats
}

private fun normalizeCompanyName(name: String): String =
    name.lowercase().filter { it.isLetterOrDigit() }

/**
 * 动态厂牌清单：trending 电影+剧集各 2 页取热门作品，逐部查详情
 * production_companies/networks 聚合（限并发 4、缓存 6 小时），
 * 精选 28 置顶并用聚合数据补 logo/背景/精选数，未命中的精选再
 * search/company 补 logo；其余动态厂牌按精选数+热度排序。
 * 精选 X 部=聚合样本内真实计数，代表作=样本内最热门一部，不造假。
 * 失败抛错由调用方静默回退精选 28。
 */
internal suspend fun loadDynamicStudios(): List<Studio> {
    val client = TmdbApi.DefaultTmdbClient()
    val key = tmdbKey()
    val base = tmdbBase()
    val titles = coroutineScope {
        listOf("movie" to 1, "movie" to 2, "tv" to 1, "tv" to 2).map { (type, page) ->
            async {
                runCatching {
                    StudioCache.requestSemaphore.withPermit {
                        client.trending(key, base, type, page)
                    }
                }.getOrDefault(emptyList())
            }
        }.flatMap { it.await() }
    }.distinctBy { it.mediaType + "_" + it.id }
        .sortedByDescending { it.popularity }
        .take(64)
    if (titles.isEmpty()) throw IllegalStateException("studio trending empty")
    val credits = coroutineScope {
        titles.map { hit ->
            async {
                runCatching {
                    StudioCache.requestSemaphore.withPermit {
                        client.companyCredits(key, base, hit.mediaType, hit.id)
                    }
                }.getOrDefault(emptyList())
            }
        }.flatMap { it.await() }
    }
    if (credits.isEmpty()) throw IllegalStateException("studio credits empty")

    data class Agg(
        val company: TmdbApi.TmdbCompany,
        val titles: MutableSet<String> = mutableSetOf(),
        var best: TmdbApi.TmdbCompanyCredit? = null,
        var animation: Int = 0,
    )
    val byCompany = linkedMapOf<Pair<Int, Boolean>, Agg>()
    for (credit in credits) {
        val agg = byCompany.getOrPut(credit.company.id to credit.company.isNetwork) {
            Agg(credit.company)
        }
        agg.titles += credit.title
        if (16 in credit.genreIds) agg.animation++
        if (agg.best == null || credit.popularity > agg.best!!.popularity) agg.best = credit
    }
    val dynamic = byCompany.values
        .sortedWith(compareByDescending<Agg> { it.titles.size }
            .thenByDescending { it.best?.popularity ?: 0.0 })
        .take(160)
        .map { agg ->
            val (start, end) = STUDIO_PALETTE[
                (agg.company.id % STUDIO_PALETTE.size + STUDIO_PALETTE.size) % STUDIO_PALETTE.size
            ]
            Studio(
                nameCn = agg.company.name,
                logoText = agg.company.name.uppercase(),
                tagline = agg.best?.let { "代表作《" + it.title + "》" }.orEmpty(),
                categories = studioCategories(
                    agg.company.originCountry,
                    agg.company.isNetwork,
                    agg.animation > 0 && agg.animation * 2 >= agg.titles.size,
                ),
                companyQuery = agg.company.name,
                colorStart = start,
                colorEnd = end,
                companyId = agg.company.id,
                logoPath = agg.company.logoPath,
                backdropPath = agg.best?.backdropPath.orEmpty(),
                featuredCount = agg.titles.size,
                representative = agg.best?.title.orEmpty(),
            )
        }

    // 精选置顶：聚合命中（公司名归一化相等）补数据并去重，未命中 search/company 补 logo/id
    val dynamicByName = dynamic.associateBy { normalizeCompanyName(it.companyQuery) }
    val enrichedCurated = coroutineScope {
        STUDIOS.map { curated ->
            async {
                val hit = dynamicByName[normalizeCompanyName(curated.companyQuery)]
                if (hit != null) {
                    curated.copy(
                        companyId = hit.companyId,
                        logoPath = hit.logoPath,
                        backdropPath = hit.backdropPath,
                        featuredCount = hit.featuredCount,
                        representative = hit.representative,
                    )
                } else {
                    val found = runCatching {
                        StudioCache.requestSemaphore.withPermit {
                            client.searchCompany(key, base, curated.companyQuery)
                        }
                    }.getOrDefault(emptyList())
                    val exact = found.firstOrNull {
                        it.name.equals(curated.companyQuery, ignoreCase = true)
                    } ?: found.firstOrNull()
                    if (exact == null) curated else {
                        StudioCache.putCompanyId(curated.companyQuery, exact.id)
                        curated.copy(companyId = exact.id, logoPath = exact.logoPath)
                    }
                }
            }
        }.map { it.await() }
    }
    val curatedIds = enrichedCurated.map { it.companyId }.filter { it > 0 }.toSet()
    val curatedNames = STUDIOS.map { normalizeCompanyName(it.companyQuery) }.toSet()
    val rest = dynamic.filter {
        it.companyId !in curatedIds &&
            normalizeCompanyName(it.companyQuery) !in curatedNames
    }
    return enrichedCurated + rest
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
    var rankRequest by remember { mutableStateOf<TmdbHomeListRequest?>(null) }
    // 入场特效会话：每次进厂牌页新会话，网格/小榜打开即播（不被已播记录挡）
    val entranceSession = remember { System.nanoTime() }
    // 先显示精选 28，动态聚合（上百厂牌）回来后替换，失败静默保持精选
    var studios by remember { mutableStateOf(STUDIOS) }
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
    BackHandler(enabled = rankRequest != null) { rankRequest = null }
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
        if (studios.size <= STUDIOS.size) {
            runCatching { StudioCache.loadDynamicStudios { loadDynamicStudios() } }
                .onSuccess { if (it.size > STUDIOS.size) studios = it }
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

    val filtered = studios.filter { studio ->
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
        val rank = rankRequest
        if (rank != null) {
            TmdbHomeListPage(
                request = rank,
                contentPadding = PaddingValues(bottom = navBottom),
                onClose = { rankRequest = null },
                onFilmClick = { hit -> context.jumpToSearch(hit.title) },
            )
        } else if (current != null) {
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
                                    modifier = Modifier
                                        .weight(1f)
                                        .posterEntrance(0, 2, "studio_hot_" + entranceSession),
                                    onOpenList = {
                                        rankRequest = TmdbHomeListRequest(
                                            title = "热门电影",
                                            kind = TmdbHomeListKind.HOT_MOVIE,
                                        )
                                    },
                                    onClick = { hit -> context.jumpToSearch(hit.title) },
                                )
                            }
                            if (hotTv.isNotEmpty()) {
                                HotCard(
                                    title = stringResource(R.string.studio_hot_tv),
                                    hits = hotTv,
                                    modifier = Modifier
                                        .weight(1f)
                                        .posterEntrance(1, 2, "studio_hot_" + entranceSession),
                                    onOpenList = {
                                        rankRequest = TmdbHomeListRequest(
                                            title = "热门剧集",
                                            kind = TmdbHomeListKind.HOT_TV,
                                        )
                                    },
                                    onClick = { hit -> context.jumpToSearch(hit.title) },
                                )
                            }
                        }
                    }
                }
                // 两列网格（LazyColumn 内手动分行，避免嵌套滚动）
                itemsIndexed(filtered.chunked(2), key = { _, row ->
                    row.joinToString("|") { it.companyId.toString() + "_" + it.companyQuery }
                }) { rowIndex, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEachIndexed { colIndex, studio ->
                            StudioCard(
                                studio = studio,
                                modifier = Modifier
                                    .weight(1f)
                                    .posterEntrance(
                                        rowIndex * 2 + colIndex,
                                        2,
                                        "studio_grid_" + category + "_" +
                                            entranceSession,
                                        batchSize = 20,
                                    ),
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


/** 名次色：1 金 / 2 银 / 3 铜，其余主题灰（排行榜行与榜单卡共用）。 */
@Composable
private fun rankColor(rank: Int): Color = when (rank) {
    1 -> Color(0xFFF0A500)
    2 -> Color(0xFF9AA0A6)
    3 -> Color(0xFFCD7F32)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** TMDB 类型 id → 中文名（电影/剧集官方类型表合并），未知 id 不显示。 */
private val TMDB_GENRE_NAMES = mapOf(
    28 to "动作", 12 to "冒险", 16 to "动画", 35 to "喜剧", 80 to "犯罪",
    99 to "纪录", 18 to "剧情", 10751 to "家庭", 14 to "奇幻", 36 to "历史",
    27 to "恐怖", 10402 to "音乐", 9648 to "悬疑", 10749 to "爱情",
    878 to "科幻", 10770 to "电视电影", 53 to "惊悚", 10752 to "战争",
    37 to "西部", 10759 to "动作冒险", 10762 to "儿童", 10763 to "新闻",
    10764 to "真人秀", 10765 to "科幻奇幻", 10766 to "肥皂剧",
    10767 to "脱口秀", 10768 to "战争政治",
)

private fun TmdbSearchHit.genreText(): String =
    genreIds.orEmpty().mapNotNull { TMDB_GENRE_NAMES[it] }.distinct().take(2)
        .joinToString(" / ")

/** 排行榜一行：大名次（金银铜）+ 海报 + 片名/年份类型 + 评分徽章小标 + TMDB 分/热度。 */
@Composable
private fun RankRow(
    hit: TmdbSearchHit,
    rank: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // 只读已有评分缓存显示徽章小标，不为榜单逐行发请求烧额度；没缓存只显 TMDB 分
    val cachedBadges = remember(hit.mediaType, hit.id) {
        RatingLookup.cachedForDisplay(hit.title, hit.originalTitle, hit.year)
            ?.badges.orEmpty()
            .filter { it.label != "TMDB" }
    }
    val tint = when (rank) {
        1 -> Color(0xFFF0A500).copy(alpha = 0.14f)
        2 -> Color(0xFF9AA0A6).copy(alpha = 0.14f)
        3 -> Color(0xFFCD7F32).copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tint)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = rank.toString(),
            fontSize = if (rank <= 3) 24.sp else 19.sp,
            fontWeight = FontWeight.ExtraBold,
            fontStyle = FontStyle.Italic,
            color = rankColor(rank),
            textAlign = TextAlign.Center,
            modifier = Modifier.width(38.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 78.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (hit.posterPath.isNotBlank()) {
                AsyncImage(
                    model = TmdbImages.imageUrl(hit.posterPath, false),
                    contentDescription = hit.title,
                    contentScale = ContentScale.Crop,
                    colorFilter = PosterVividFilter,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = hit.title,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = hit.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOf(
                hit.year.takeIf { it > 0 }?.toString().orEmpty(),
                if (hit.mediaType == "tv") "剧集" else "电影",
                hit.genreText(),
            ).filter { it.isNotBlank() }.joinToString(" · ")
            Text(
                text = meta,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (cachedBadges.isNotEmpty()) {
                RatingBadgesInline(badges = cachedBadges)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (hit.voteAverage > 0) {
                Text(
                    text = "★ %.1f".format(hit.voteAverage),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF0A500),
                )
            }
            if (hit.popularity > 0) {
                Text(
                    text = "热度 %.0f".format(hit.popularity),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (hit.voteCount > 0) {
                Text(
                    text = hit.voteCount.toString() + " 人评",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HotCard(
    title: String,
    hits: List<TmdbSearchHit>,
    modifier: Modifier = Modifier,
    onOpenList: () -> Unit = {},
    onClick: (TmdbSearchHit) -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenList() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "🏆 " + title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        hits.forEachIndexed { index, hit ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick(hit) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                    color = rankColor(index + 1),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (hit.posterPath.isNotBlank()) {
                    AsyncImage(
                        model = TmdbImages.imageUrl(hit.posterPath, false),
                        contentDescription = hit.title,
                        contentScale = ContentScale.Crop,
                        colorFilter = PosterVividFilter,
                        modifier = Modifier
                            .size(width = 28.dp, height = 40.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hit.title,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOf(
                        hit.year.takeIf { it > 0 }?.toString().orEmpty(),
                        hit.genreText(),
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (hit.voteAverage > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "★ %.1f".format(hit.voteAverage),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF0A500),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioCard(studio: Studio, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    var logoFailed by remember(studio) { mutableStateOf(false) }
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
                ),
            contentAlignment = Alignment.Center,
        ) {
            // 代表作 backdrop 背景图，暗角保证 logo 可读
            if (studio.backdropPath.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(TmdbImages.backdropUrl(studio.backdropPath))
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
                                    Color.Black.copy(alpha = 0.38f),
                                    Color.Black.copy(alpha = 0.18f),
                                    Color.Black.copy(alpha = 0.55f),
                                ),
                            ),
                        ),
                )
            }
            // 公司 logo 居中叠加，加载失败/无 logo 回退英文大字
            if (studio.logoPath.isNotBlank() && !logoFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(TmdbImages.logoUrl(studio.logoPath))
                        .crossfade(true)
                        .build(),
                    contentDescription = studio.nameCn,
                    contentScale = ContentScale.Fit,
                    onError = { logoFailed = true },
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(46.dp)
                        .padding(horizontal = 8.dp),
                )
            } else {
                Text(
                    text = studio.logoText,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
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
        if (studio.tagline.isNotBlank()) {
            Text(
                text = studio.tagline,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (studio.featuredCount > 0) {
            Text(
                text = "精选 " + studio.featuredCount + " 部",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
    }
}

/** 筛选胶囊一行（横滑）：厂牌详情筛选/年份/排序与榜单 tabs 共用。 */
@Composable
private fun ChipRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                label = { Text(label, fontSize = 13.sp) },
            )
        }
    }
}

/**
 * 厂牌详情顶部大卡：代表作 backdrop 背景 + 暗角 + 公司 logo 居中叠加
 * （logo 无/加载失败回退英文大字，与 StudioCard 同一套回退），
 * 底部厂牌名 + 介绍。backdrop/logo 缺失时用厂牌渐变配色兜底。
 */
@Composable
private fun StudioHeroCard(studio: Studio, backdropPath: String, logoPath: String) {
    val context = LocalContext.current
    var logoFailed by remember(studio, logoPath) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(studio.colorStart), Color(studio.colorEnd)),
                ),
            ),
    ) {
        if (backdropPath.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(TmdbImages.backdropUrl(backdropPath))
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
                                Color.Black.copy(alpha = 0.38f),
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.68f),
                            ),
                        ),
                    ),
            )
        }
        if (logoPath.isNotBlank() && !logoFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(TmdbImages.logoUrl(logoPath))
                    .crossfade(false)
                    .build(),
                contentDescription = studio.nameCn,
                contentScale = ContentScale.Fit,
                onError = { logoFailed = true },
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.62f)
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
            )
        } else {
            Text(
                text = studio.logoText,
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
        ) {
            Text(
                text = studio.nameCn,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val intro = listOf(
                studio.tagline,
                studio.representative.takeIf { it.isNotBlank() }
                    ?.let { "代表作《" + it + "》" }.orEmpty(),
                studio.featuredCount.takeIf { it > 0 }
                    ?.let { "精选 " + it + " 部" }.orEmpty(),
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (intro.isNotBlank()) {
                Text(
                    text = intro,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
    // 入场特效会话：每次点进厂牌作品页新会话，打开即播；筛选切换靠 filterKey 重播
    val entranceSession = remember(studio) { System.nanoTime() }
    var works by remember(studio) { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var loading by remember(studio) { mutableStateOf(false) }
    var failed by remember(studio) { mutableStateOf(false) }
    var page by remember(studio) { mutableIntStateOf(1) }
    var endReached by remember(studio) { mutableStateOf(false) }
    var retryTick by remember(studio) { mutableIntStateOf(0) }
    // 筛选条件：类型 全部/电影/剧集，年份 0=不限，排序 热度/评分/最新
    var mediaFilter by remember(studio) { mutableStateOf("all") }
    var year by remember(studio) { mutableIntStateOf(0) }
    var sort by remember(studio) { mutableStateOf("popularity") }
    // 重试只强制刷新当前筛选条件那一份缓存，切走再切回不重复强刷
    var forceKey by remember(studio) { mutableStateOf<String?>(null) }
    // 大卡背景/logo：厂牌自带优先，缺失时作品首张 backdrop / 现查公司补
    var heroBackdrop by remember(studio) { mutableStateOf(studio.backdropPath) }
    var heroLogo by remember(studio) { mutableStateOf(studio.logoPath) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val filterKey = mediaFilter + "_" + year + "_" + sort
    // 默认条件与首页厂牌卡/大海报共用旧缓存键，点卡进详情不重发第 1 页；
    // 非默认条件缓存键含筛选条件，互不串扰
    val cacheKey = if (filterKey == "all_0_popularity") {
        "works_" + studio.companyQuery
    } else {
        "works_" + studio.companyQuery + "_" + filterKey
    }

    suspend fun loadPage(targetPage: Int): List<TmdbSearchHit> =
        loadStudioWorksPage(studio, targetPage, mediaFilter, year, sort)

    LaunchedEffect(studio, ready) {
        if (!ready || heroLogo.isNotBlank()) return@LaunchedEffect
        val found = runCatching {
            StudioCache.requestSemaphore.withPermit {
                TmdbApi.DefaultTmdbClient().searchCompany(
                    tmdbKey(), tmdbBase(), studio.companyQuery,
                )
            }
        }.getOrDefault(emptyList())
        heroLogo = (found.firstOrNull {
            it.name.equals(studio.companyQuery, ignoreCase = true)
        } ?: found.firstOrNull())?.logoPath.orEmpty()
    }

    LaunchedEffect(studio, ready, retryTick, mediaFilter, year, sort) {
        if (!ready) return@LaunchedEffect
        loading = true
        failed = false
        works = emptyList()
        page = 1
        endReached = false
        try {
            val first = StudioCache.loadList(
                cacheKey,
                forceRefresh = forceKey == filterKey,
            ) { loadPage(1) }
            works = first
            if (heroBackdrop.isBlank()) {
                heroBackdrop = first.firstOrNull {
                    !it.backdropPath.isNullOrBlank()
                }?.backdropPath.orEmpty()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        } finally {
            if (forceKey == filterKey) forceKey = null
        }
        loading = false
    }

    val currentYear = remember {
        java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    }
    val yearOptions = remember(currentYear) {
        listOf(0) + (currentYear downTo currentYear - 11).toList()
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
                Text(
                    text = stringResource(R.string.studio_tap_hint),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "hero") {
            StudioHeroCard(
                studio = studio,
                backdropPath = heroBackdrop,
                logoPath = heroLogo,
            )
        }
        item(key = "filter_media") {
            ChipRow(
                labels = listOf("全部", "电影", "剧集"),
                selectedIndex = when (mediaFilter) {
                    "movie" -> 1
                    "tv" -> 2
                    else -> 0
                },
                onSelect = { index ->
                    mediaFilter = when (index) {
                        1 -> "movie"
                        2 -> "tv"
                        else -> "all"
                    }
                },
            )
        }
        item(key = "filter_year") {
            ChipRow(
                labels = yearOptions.map {
                    if (it == 0) "不限年份" else it.toString()
                },
                selectedIndex = yearOptions.indexOf(year).coerceAtLeast(0),
                onSelect = { index -> year = yearOptions[index] },
            )
        }
        item(key = "filter_sort") {
            ChipRow(
                labels = listOf("热度", "评分", "最新"),
                selectedIndex = when (sort) {
                    "rating" -> 1
                    "latest" -> 2
                    else -> 0
                },
                onSelect = { index ->
                    sort = when (index) {
                        1 -> "rating"
                        2 -> "latest"
                        else -> "popularity"
                    }
                },
            )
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
                    TextButton(onClick = {
                        forceKey = filterKey
                        retryTick++
                    }) {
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
                item(key = "status") {
                    Text(
                        text = "TMDB · 已加载 " + works.size + " 部",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                itemsIndexed(
                    works.chunked(3),
                    key = { _, row ->
                        row.joinToString("|") { it.mediaType + "_" + it.id }
                    },
                ) { rowIndex, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { colIndex, hit ->
                            FilmCard(
                                hit = hit,
                                modifier = Modifier
                                    .weight(1f)
                                    .posterEntrance(
                                        rowIndex * 3 + colIndex,
                                        3,
                                        studio.companyQuery + "_" + filterKey +
                                            "_" + entranceSession,
                                        batchSize = 20,
                                    ),
                            ) {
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
                                    val keyAtStart = filterKey
                                    scope.launch {
                                        loading = true
                                        runCatching { loadPage(page + 1) }
                                            .onSuccess { more ->
                                                // 加载途中切了筛选：旧条件结果不并入新列表
                                                if (keyAtStart != mediaFilter + "_" + year + "_" + sort) {
                                                    return@onSuccess
                                                }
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
                    colorFilter = PosterVividFilter,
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

enum class TmdbHomeListKind {
    HOT_MOVIE, HOT_TV, HOT_ALL, PLATFORM,
    ANIME, VARIETY, MOVIE_CHART, TV_CHART,
    TV_HOT, MOVIE_HOT, MOVIE_FILTER, TV_FILTER, ANIME_FILTER,
}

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
        HomeSettings.SECTION_TMDB_TV_HOT,
        HomeSettings.SECTION_TMDB_MOVIE_HOT,
        HomeSettings.SECTION_TMDB_ANIME,
        HomeSettings.SECTION_TMDB_VARIETY,
        HomeSettings.SECTION_TMDB_MOVIE_FILTER,
        HomeSettings.SECTION_TMDB_TV_FILTER,
        HomeSettings.SECTION_TMDB_ANIME_FILTER,
        HomeSettings.SECTION_TMDB_MOVIE_CHART,
        HomeSettings.SECTION_TMDB_TV_CHART,
        -> runCatching { loadTmdbChartSectionHits(source) }
            .getOrDefault(emptyList())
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

/** 首页热门榜单两路（trending movie/all），栏目渲染与进首页预取共用同一缓存键。 */
private suspend fun loadHomeHotMovies(forceRefresh: Boolean = false): List<TmdbSearchHit> =
    StudioCache.loadList("home_trending_movie", forceRefresh = forceRefresh) {
        StudioCache.requestSemaphore.withPermit {
            TmdbApi.DefaultTmdbClient().trending(tmdbKey(), tmdbBase(), "movie")
        }
    }

private suspend fun loadHomeHotAll(forceRefresh: Boolean = false): List<TmdbSearchHit> =
    StudioCache.loadList("home_trending_all", forceRefresh = forceRefresh) {
        StudioCache.requestSemaphore.withPermit {
            TmdbApi.DefaultTmdbClient().trending(tmdbKey(), tmdbBase(), "all")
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
    // 分类平台与榜单大小：播出平台/热门榜单/平台热榜/厂牌大卡宽按大小缩放
    val sectionSizes by HomeSettings.sectionCardSizesFlow
        .collectAsStateWithLifecycle()
    fun sizeScale(target: HomeSettings.SectionSizeTarget): Float =
        (sectionSizes[target] ?: HomeSettings.CardSize.Standard).scale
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
    // 缓存种子：进首页已预取/6 小时内有缓存时第一帧直接显示，不空白
    var hotMovies by remember {
        mutableStateOf(StudioCache.list("home_trending_movie").orEmpty())
    }
    var hotAll by remember {
        mutableStateOf(StudioCache.list("home_trending_all").orEmpty())
    }
    var platforms by remember {
        mutableStateOf(StudioCache.cachedPlatforms().orEmpty())
    }
    // 播出平台/平台热榜卡片固定打散排法：每次打开顺序都一样，不随机；
    // 国内/国外平台间隔分开，相似的不挨在一起凑成一堆。
    // 两栏目排法不同，避免上下两行顺序完全一致。名单外的平台排最后。
    val shuffledPlatforms = remember(platforms) {
        val order = listOf(
            "Netflix", "腾讯视频", "Disney+", "爱奇艺", "HBO Max",
            "优酷", "Apple TV+", "芒果TV", "Amazon",
        )
        platforms.sortedBy {
            order.indexOf(it.spec.displayName).let { i -> if (i < 0) order.size else i }
        }
    }
    val shuffledPlatformHots = remember(platforms) {
        val order = listOf(
            "Disney+", "芒果TV", "Apple TV+", "腾讯视频", "Amazon",
            "爱奇艺", "Netflix", "优酷", "HBO Max",
        )
        platforms.sortedBy {
            order.indexOf(it.spec.displayName).let { i -> if (i < 0) order.size else i }
        }
    }
    // 加载失败与无数据区分：失败显示重试行，无数据/无 key 静默隐藏且不留空距
    var loadFailed by remember { mutableStateOf(false) }
    var loadFinished by remember { mutableStateOf(false) }
    var retryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(ready, needHot, needPlatforms, retryTick) {
        if (!ready) {
            loadFinished = true
            return@LaunchedEffect
        }
        loadFinished = false
        var failed = false
        // 热门榜单：trending movie / trending all，缓存 6 小时 + in-flight 合并；
        // 分区隐藏时不请求。缓存键与厂牌页统一。
        if (needHot) {
            if (hotMovies.size < 3 || retryTick > 0) {
                runCatching { loadHomeHotMovies(forceRefresh = retryTick > 0) }
                    .onSuccess { hotMovies = it }
                    .onFailure { failed = true }
            }
            if (hotAll.size < 3 || retryTick > 0) {
                runCatching { loadHomeHotAll(forceRefresh = retryTick > 0) }
                    .onSuccess { hotAll = it }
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
        loadFinished = true
    }

    // 首页滑动零卡片动效：四分区数据回来也直接静止显示，不淡入。
    Column(modifier = modifier) {
        // 按用户在设置里排的顺序渲染四分区，隐藏的不渲染
        sectionOrder.forEach { section ->
            when (section) {
                HomeSettings.HomeExtraSection.Platform -> {
        // 播出平台（加载中骨架占位不留空白洞；无 key/查完无数据不渲染）
        if (ready && platforms.isEmpty() && !loadFinished) {
            HomeExtraSkeletonSection(
                title = titleOverride
                    ?: stringResource(R.string.home_platform_section),
                widthScale = sizeScale(HomeSettings.SectionSizeTarget.Platform),
            )
        } else if (platforms.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            HomeSectionHeader(title = titleOverride ?: stringResource(R.string.home_platform_section))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    shuffledPlatforms,
                    key = { _, it -> it.provider.id.toString() + it.region },
                ) { index, platform ->
                    Box {
                    HomePlatformCard(
                        platform = platform,
                        widthScale = sizeScale(
                            HomeSettings.SectionSizeTarget.Platform,
                        ),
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
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
                }
                HomeSettings.HomeExtraSection.Hot -> {
        // 热门榜单（加载中骨架占位）
        if (ready && hotMovies.isEmpty() && hotAll.isEmpty() && !loadFinished) {
            HomeExtraSkeletonSection(
                title = titleOverride
                    ?: stringResource(R.string.home_hot_section),
                widthScale = sizeScale(HomeSettings.SectionSizeTarget.Hot),
            )
        } else if (hotMovies.isNotEmpty() || hotAll.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            HomeSectionHeader(title = titleOverride ?: stringResource(R.string.home_hot_section))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (hotMovies.isNotEmpty()) {
                    item(key = "hot_movie") {
                        Box {
                        HomeRankCard(
                            title = stringResource(R.string.home_hot_movie_card),
                            hits = hotMovies.take(3),
                            widthScale = sizeScale(
                                HomeSettings.SectionSizeTarget.Hot,
                            ),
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
                }
                if (hotAll.isNotEmpty()) {
                    item(key = "hot_all") {
                        Box {
                        HomeRankCard(
                            title = stringResource(R.string.home_hot_tmdb_card),
                            hits = hotAll.take(3),
                            widthScale = sizeScale(
                                HomeSettings.SectionSizeTarget.Hot,
                            ),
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
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
                }
                HomeSettings.HomeExtraSection.Studio -> {
        // 影视与动画厂牌（无 key 也显示渐变卡，点进列表按厂牌页无 key 提示）
        Spacer(modifier = Modifier.height(16.dp))
        // 厂牌标题不带箭头，点标题进厂牌页（用户定版）
        HomeSectionHeader(
            title = titleOverride ?: stringResource(R.string.home_studio_section),
            onMore = onOpenStudioPage,
            showArrow = false,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(STUDIOS, key = { _, it -> it.companyQuery }) { index, studio ->
                Box {
                HomeStudioCard(
                    studio = studio,
                    ready = ready,
                    widthScale = sizeScale(
                        HomeSettings.SectionSizeTarget.Studio,
                    ),
                    onClick = { onStudioClick(studio) },
                )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
                }
                HomeSettings.HomeExtraSection.PlatformHot -> {
        // 平台热榜（加载中骨架占位）
        if (ready && platforms.isEmpty() && !loadFinished) {
            HomeExtraSkeletonSection(
                title = titleOverride
                    ?: stringResource(R.string.home_platform_hot_section),
                widthScale = sizeScale(HomeSettings.SectionSizeTarget.PlatformHot),
            )
        } else if (platforms.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            HomeSectionHeader(title = titleOverride ?: stringResource(R.string.home_platform_hot_section))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    shuffledPlatformHots,
                    key = { _, it -> "hot_" + it.provider.id + it.region },
                ) { index, platform ->
                    Box {
                    HomeRankCard(
                        title = stringResource(
                            R.string.home_platform_hot_card,
                            platform.spec.displayName,
                        ),
                        hits = platform.works.take(3),
                        widthScale = sizeScale(
                            HomeSettings.SectionSizeTarget.PlatformHot,
                        ),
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
                        platformStyle = true,
                    )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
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

/** 添加栏目加载中骨架：标题 + 横滑大卡占位（与真卡同宽同比例，不跳版）。 */
@Composable
private fun HomeExtraSkeletonSection(title: String, widthScale: Float = 1f) {
    Spacer(modifier = Modifier.height(16.dp))
    HomeSectionHeader(title = title)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        items(3) {
            SkeletonBox(
                modifier = Modifier
                    .width(homeBigCardWidth(widthScale))
                    .aspectRatio(16f / 10f),
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
private fun HomeSectionHeader(
    title: String,
    onMore: (() -> Unit)? = null,
    showArrow: Boolean = true,
) {
    // 显示筛选按钮开关（…菜单→首页显示）：关掉藏栏目 › 入口，内容不变
    val showFilterButton by HomeSettings.showFilterButtonFlow
        .collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onMore != null) {
                        Modifier.clickable { onMore() }
                    } else {
                        Modifier
                    },
                ),
        )
        if (onMore != null && showArrow && showFilterButton) {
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

/**
 * 首页大卡宽度：约屏宽 78%，上限 340dp；
 * 「分类平台与榜单大小」小 0.85/中 1/大 1.2 相对缩放，
 * 大档封顶屏宽 92% 不溢出。
 */
@Composable
private fun homeBigCardWidth(scale: Float = 1f): androidx.compose.ui.unit.Dp {
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    return minOf(screenWidth * 0.78f * scale, 340.dp * scale, screenWidth * 0.92f)
}

@Composable
private fun HomeStudioCard(
    studio: Studio,
    ready: Boolean,
    widthScale: Float = 1f,
    onClick: () -> Unit,
) {
    var backdrop by remember(studio) {
        mutableStateOf(
            studio.backdropPath.ifBlank {
                StudioCache.list("works_" + studio.companyQuery)
                    ?.firstOrNull { !it.backdropPath.isNullOrBlank() }
                    ?.backdropPath.orEmpty()
            },
        )
    }
    var logoPath by remember(studio) {
        mutableStateOf(
            studio.logoPath.ifBlank {
                StudioCache.companyLogo(studio.companyQuery).orEmpty()
            },
        )
    }
    var logoFailed by remember(studio) { mutableStateOf(false) }
    val context = LocalContext.current
    // 卡片滑到才异步查背景图（复用厂牌作品缓存/in-flight 合并），不阻塞首页
    LaunchedEffect(studio, ready) {
        if (!ready) return@LaunchedEffect
        val works = runCatching {
            StudioCache.loadList("works_" + studio.companyQuery) {
                loadStudioWorksPage(studio, 1)
            }
        }.getOrDefault(emptyList())
        if (backdrop.isBlank()) {
            backdrop = works.firstOrNull { !it.backdropPath.isNullOrBlank() }?.backdropPath.orEmpty()
        }
        // 首页精选卡补公司 logo（search/company 现查，失败回退大字）
        if (logoPath.isBlank()) {
            val found = runCatching {
                StudioCache.requestSemaphore.withPermit {
                    TmdbApi.DefaultTmdbClient().searchCompany(
                        tmdbKey(), tmdbBase(), studio.companyQuery,
                    )
                }
            }.getOrDefault(emptyList())
            logoPath = (found.firstOrNull {
                it.name.equals(studio.companyQuery, ignoreCase = true)
            } ?: found.firstOrNull())?.logoPath.orEmpty()
            StudioCache.putCompanyLogo(studio.companyQuery, logoPath)
        }
    }
    // 自家样式「猫爪拱门卡」：竖版拱门顶 + 底部信息台 + 猫爪圆点，不照抄模板排版
    Box(
        modifier = Modifier
            .width(homeBigCardWidth(widthScale) * 0.58f)
            .aspectRatio(3f / 4.1f)
            .clip(RoundedCornerShape(topStart = 72.dp, topEnd = 72.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(studio.colorStart), Color(studio.colorEnd)),
                ),
            )
            .border(
                1.dp,
                Color.White.copy(alpha = 0.16f),
                RoundedCornerShape(topStart = 72.dp, topEnd = 72.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            )
            .cardPressEffect { onClick() },
    ) {
        if (backdrop.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(TmdbImages.backdropUrl(backdrop))
                    .crossfade(false)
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
                                Color.Black.copy(alpha = 0.18f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.88f),
                            ),
                        ),
                    ),
            )
        }
        PawDots(
            color = Color.White.copy(alpha = 0.55f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 26.dp, end = 14.dp),
        )
        if (logoPath.isNotBlank() && !logoFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(TmdbImages.logoUrl(logoPath))
                    .crossfade(true)
                    .build(),
                contentDescription = studio.nameCn,
                contentScale = ContentScale.Fit,
                onError = { logoFailed = true },
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.72f)
                    .height(46.dp)
                    .padding(horizontal = 12.dp)
                    .offset(y = (-34).dp),
            )
        } else Text(
            text = studio.logoText,
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 14.dp)
                .offset(y = (-34).dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 13.dp, end = 13.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = studio.nameCn,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = studio.tagline,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (studio.categories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.18f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = studio.categories.take(2).joinToString(" · "),
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 猫爪圆点：自家四栏目统一小标记（一大三小圆点），纯静态装饰。 */
@Composable
private fun PawDots(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(width = 26.dp, height = 20.dp)) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(width = 13.dp, height = 10.dp)
                .clip(CircleShape)
                .background(color),
        )
        listOf(0.dp to 4.dp, 8.dp to 0.dp, 17.dp to 4.dp).forEach { (x, y) ->
            Box(
                modifier = Modifier
                    .offset(x = x, y = y)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun HomePlatformCard(
    platform: HomePlatform,
    widthScale: Float = 1f,
    onClick: () -> Unit,
) {
    // 自家样式「猫爪票根卡」：左品牌票面 + 虚线打孔 + 右海报阶梯排，不照抄模板斜拼贴
    Box(
        modifier = Modifier
            .width(homeBigCardWidth(widthScale))
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(platform.spec.colorStart), Color(platform.spec.colorEnd)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .cardPressEffect { onClick() },
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1.12f)
                    .fillMaxHeight()
                    .padding(start = 16.dp, top = 14.dp, bottom = 12.dp, end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "正在热播",
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = platform.spec.logoText,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = platform.spec.displayName,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PawDots(color = Color.White.copy(alpha = 0.65f))
                    platform.works.firstOrNull()?.let { first ->
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = first.title,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // 票根打孔虚线
            Column(
                modifier = Modifier
                    .width(12.dp)
                    .fillMaxHeight()
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                repeat(7) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.38f)),
                    )
                }
            }
            // 右侧海报阶梯：正放、高低错落、描白边
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy((-10).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                platform.works.take(3).forEachIndexed { index, hit ->
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .aspectRatio(2f / 3f)
                            .offset(y = listOf(10.dp, (-8).dp, 6.dp)[index])
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(9.dp)),
                    ) {
                        if (hit.posterPath.isNotBlank()) {
                            AsyncImage(
                                model = TmdbImages.imageUrl(hit.posterPath, false),
                                contentDescription = hit.title,
                                contentScale = ContentScale.Crop,
                                colorFilter = PosterVividFilter,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeRankCard(
    title: String,
    hits: List<TmdbSearchHit>,
    widthScale: Float = 1f,
    onOpenList: () -> Unit,
    onFilmClick: (TmdbSearchHit) -> Unit,
    platformStyle: Boolean = false,
) {
    // 自家样式「领奖台卡」：第 1 名大行带横图，2/3 名小行带竖海报；
    // 热门榜单金色、平台热榜青色区分。整卡共享按压状态，点开放大淡出再跳。
    val accent = if (platformStyle) Color(0xFF2EC4B6) else Color(0xFFF0A500)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val opening = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(120),
        label = "rankCardPressScale",
    )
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
            .width(homeBigCardWidth(widthScale))
            .graphicsLayer {
                val open = opening.value
                val scale = pressScale * (1f + 0.03f * open)
                scaleX = scale
                scaleY = scale
                alpha = 1f - 0.25f * open
                shadowElevation = (if (pressed) 14f else 6f) + 10f * open
                shape = RoundedCornerShape(20.dp)
            }
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                1.dp,
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                RoundedCornerShape(20.dp),
            )
            .drawWithContent {
                drawContent()
                val highlight = (if (pressed) 0.14f else 0f) + 0.10f * opening.value
                if (highlight > 0f) {
                    drawRect(Color.White.copy(alpha = highlight))
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(accent, accent.copy(alpha = 0.15f)),
                    ),
                ),
        )
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (platformStyle) "平台热播" else "TOP 3",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PawDots(color = accent.copy(alpha = 0.55f))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            hits.forEachIndexed { index, hit ->
                val meta = listOf(
                    hit.year.takeIf { it > 0 }?.toString().orEmpty(),
                    hit.genreText(),
                ).filter { it.isNotBlank() }.joinToString(" · ")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (index == 0) {
                                accent.copy(alpha = 0.10f)
                            } else {
                                Color.Transparent
                            },
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(),
                        ) { openWithEffect { onFilmClick(hit) } }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (index == 0) 26.dp else 22.dp)
                            .clip(CircleShape)
                            .background(rankColor(index + 1).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${index + 1}",
                            fontSize = if (index == 0) 14.sp else 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontStyle = FontStyle.Italic,
                            color = rankColor(index + 1),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .width(if (index == 0) 76.dp else 30.dp)
                            .aspectRatio(if (index == 0) 16f / 10f else 2f / 3f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        val imagePath = if (index == 0) {
                            hit.backdropPath?.takeIf { it.isNotBlank() } ?: hit.posterPath
                        } else {
                            hit.posterPath
                        }
                        if (imagePath.isNotBlank()) {
                            AsyncImage(
                                model = TmdbImages.imageUrl(imagePath, index == 0),
                                contentDescription = hit.title,
                                contentScale = ContentScale.Crop,
                                colorFilter = PosterVividFilter,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = hit.title,
                            fontSize = if (index == 0) 14.sp else 13.sp,
                            fontWeight = if (index == 0) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Normal
                            },
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (hit.voteAverage > 0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "★ %.1f".format(hit.voteAverage),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF0A500),
                        )
                    }
                }
            }
        }
    }
}

/** 榜单/平台卡点开的排行榜列表页（全屏覆盖）：名次行样式，点行走聚合搜索。 */
/**
 * 热门榜单多榜 tabs（照模板）：今日趋势/热门电影/热门剧集/近月综艺/
 * 本周趋势/电影高分榜/剧集高分榜，数据全走 TMDB 真榜单接口，
 * 经 TmdbApi.chartList 通用通道请求。PLATFORM 平台榜单不加 tabs，
 * 保持排行榜行样式。
 */
private data class ChartTab(
    val key: String,
    val label: String,
    val endpoint: String,
    val params: Map<String, String> = emptyMap(),
    val defaultMediaType: String = "",
    val desc: String,
)

/** 近 30 天起始日期 yyyy-MM-dd（近月综艺用；不用 java.time，兼容旧系统）。 */
private fun chartSinceDate(daysAgo: Int): String {
    val cal = java.util.Calendar.getInstance()
    cal.add(java.util.Calendar.DAY_OF_YEAR, -daysAgo)
    return "%04d-%02d-%02d".format(
        cal.get(java.util.Calendar.YEAR),
        cal.get(java.util.Calendar.MONTH) + 1,
        cal.get(java.util.Calendar.DAY_OF_MONTH),
    )
}

private fun chartTabs(): List<ChartTab> = listOf(
    ChartTab(
        key = "trend_day",
        label = "今日趋势",
        endpoint = "trending/all/day",
        desc = "今日趋势 · TMDB 真实榜单顺序，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "movie_popular",
        label = "热门电影",
        endpoint = "movie/popular",
        defaultMediaType = "movie",
        desc = "热门电影 · 按 TMDB 热度排序，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "tv_popular",
        label = "热播剧集",
        endpoint = "tv/popular",
        defaultMediaType = "tv",
        desc = "热播剧集 · 按 TMDB 热度排序，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "anime_popular",
        label = "热门动漫",
        endpoint = "discover/tv",
        params = mapOf(
            // 动画类型 16，按热度（首页热门动漫栏目另合并动画电影）
            "with_genres" to "16",
            "sort_by" to "popularity.desc",
        ),
        defaultMediaType = "tv",
        desc = "热门动漫 · TMDB 动画剧集按热度，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "variety_month",
        label = "近月综艺",
        endpoint = "discover/tv",
        params = mapOf(
            // 真人秀 10764 / 脱口秀 10767，近 30 天首播按热度
            "with_genres" to "10764|10767",
            "first_air_date.gte" to chartSinceDate(30),
            "sort_by" to "popularity.desc",
        ),
        defaultMediaType = "tv",
        desc = "近月综艺 · 近 30 天首播的真人秀/脱口秀按热度，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "movie_filter",
        label = "电影筛选",
        endpoint = "discover/movie",
        params = mapOf(
            "sort_by" to "popularity.desc",
            "vote_count.gte" to "200",
        ),
        defaultMediaType = "movie",
        desc = "电影筛选 · 热度优先且有足够评分人数，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "tv_filter",
        label = "电视筛选",
        endpoint = "discover/tv",
        params = mapOf(
            "sort_by" to "popularity.desc",
            "vote_count.gte" to "100",
        ),
        defaultMediaType = "tv",
        desc = "电视筛选 · 热度优先且有足够评分人数，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "anime_filter",
        label = "动漫筛选",
        endpoint = "discover/tv",
        params = mapOf(
            "with_genres" to "16",
            "sort_by" to "vote_average.desc",
            "vote_count.gte" to "100",
        ),
        defaultMediaType = "tv",
        desc = "动漫筛选 · 动画剧集按评分筛选，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "trend_week",
        label = "本周趋势",
        endpoint = "trending/all/week",
        desc = "本周趋势 · TMDB 真实榜单顺序，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "movie_top",
        label = "电影高分榜",
        endpoint = "movie/top_rated",
        defaultMediaType = "movie",
        desc = "电影高分榜 · 按 TMDB 评分排序，点影片聚合搜索播放",
    ),
    ChartTab(
        key = "tv_top",
        label = "剧集高分榜",
        endpoint = "tv/top_rated",
        defaultMediaType = "tv",
        desc = "剧集高分榜 · 按 TMDB 评分排序，点影片聚合搜索播放",
    ),
)

/** 入口默认 tab：厂牌页/首页榜单卡点进对应榜（HOT_TV→热门剧集等）。 */
private fun defaultChartTabKey(kind: TmdbHomeListKind): String = when (kind) {
    TmdbHomeListKind.HOT_MOVIE -> "movie_popular"
    TmdbHomeListKind.HOT_TV -> "tv_popular"
    TmdbHomeListKind.ANIME -> "anime_popular"
    TmdbHomeListKind.VARIETY -> "variety_month"
    TmdbHomeListKind.MOVIE_CHART -> "movie_top"
    TmdbHomeListKind.TV_CHART -> "tv_top"
    TmdbHomeListKind.TV_HOT -> "tv_popular"
    TmdbHomeListKind.MOVIE_HOT -> "movie_popular"
    TmdbHomeListKind.MOVIE_FILTER -> "movie_filter"
    TmdbHomeListKind.TV_FILTER -> "tv_filter"
    TmdbHomeListKind.ANIME_FILTER -> "anime_filter"
    else -> "trend_day"
}

/**
 * 榜单网格卡（照模板）：海报左上名次角标（1-3 金银铜、其余深色底）、
 * 右下评分角标，片名 + 年份·类型。点卡走聚合搜索，与排行榜行一致。
 */
@Composable
private fun ChartCard(
    hit: TmdbSearchHit,
    rank: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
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
                    colorFilter = PosterVividFilter,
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
            // 左上名次角标
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when (rank) {
                            1 -> Color(0xFFF0A500)
                            2 -> Color(0xFF9AA0A6)
                            3 -> Color(0xFFCD7F32)
                            else -> Color.Black.copy(alpha = 0.62f)
                        },
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = rank.toString(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontStyle = FontStyle.Italic,
                    color = Color.White,
                )
            }
            // 右下评分角标
            if (hit.voteAverage > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "★ %.1f".format(hit.voteAverage),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF5C542),
                    )
                }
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
            hit.genreText().ifBlank { if (hit.mediaType == "tv") "剧集" else "电影" },
        ).filter { it.isNotBlank() }.joinToString(" · ")
        Text(
            text = sub,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun TmdbHomeListPage(
    request: TmdbHomeListRequest,
    contentPadding: PaddingValues,
    onClose: () -> Unit,
    onFilmClick: (TmdbSearchHit) -> Unit,
) {
    val navBottom = contentPadding.calculateBottomPadding()
    val ready = rememberTmdbReady()
    val isPlatform = request.kind == TmdbHomeListKind.PLATFORM
    // 多榜 tabs：默认 tab 按入口映射，PLATFORM 不加 tabs
    var tabKey by remember(request) { mutableStateOf(defaultChartTabKey(request.kind)) }
    val tabs = remember { chartTabs() }
    val selectedTab = tabs.firstOrNull { it.key == tabKey } ?: tabs.first()
    var works by remember(request) { mutableStateOf<List<TmdbSearchHit>>(emptyList()) }
    var loading by remember(request) { mutableStateOf(false) }
    var failed by remember(request) { mutableStateOf(false) }
    var page by remember(request) { mutableIntStateOf(1) }
    var endReached by remember(request) { mutableStateOf(false) }
    var retryTick by remember(request) { mutableIntStateOf(0) }
    // 入场特效会话：每次点进榜单/平台列表新会话，打开即播所选特效；
    // 切 tab 靠 tabKey 重播，加载更多靠 batchSize 新一批也播
    val entranceSession = remember(request) { System.nanoTime() }
    // 重试只强制刷新当前 tab/平台那一份缓存，切走再切回不重复强刷
    var forceKey by remember(request) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // 当前榜单标识：缓存键/重试强刷/加载途中切榜防护共用
    val listKey = if (isPlatform) {
        "platform_" + request.providerId + "_" + request.region
    } else {
        "chart_" + selectedTab.key
    }

    suspend fun loadPage(targetPage: Int, forceRefresh: Boolean = false): List<TmdbSearchHit> {
        if (isPlatform) {
            // 平台榜单第 1 页复用首页分区缓存/in-flight，加载更多直查
            return if (targetPage == 1) {
                StudioCache.loadList(
                    "home_platform_" + request.providerId + "_" + request.region,
                    forceRefresh = forceRefresh,
                ) { loadPlatformWorks(request.providerId, request.region, 1) }
            } else {
                loadPlatformWorks(request.providerId, request.region, targetPage)
            }
        }
        // 榜单缓存键含 tab+page，6 小时（StudioCache.loadList），
        // 切 tab 回来/加载更多翻回都走缓存不重发
        val tab = selectedTab
        return StudioCache.loadList(
            "chart_" + tab.key + "_p" + targetPage,
            forceRefresh = forceRefresh,
        ) {
            StudioCache.requestSemaphore.withPermit {
                TmdbApi.DefaultTmdbClient().chartList(
                    tmdbKey(), tmdbBase(), tab.endpoint,
                    extraParams = tab.params,
                    page = targetPage,
                    defaultMediaType = tab.defaultMediaType,
                )
            }
        }
    }

    BackHandler { onClose() }

    LaunchedEffect(request, ready, retryTick, tabKey) {
        if (!ready) return@LaunchedEffect
        loading = true
        failed = false
        works = emptyList()
        page = 1
        endReached = false
        try {
            works = loadPage(1, forceRefresh = forceKey == listKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        } finally {
            if (forceKey == listKey) forceKey = null
        }
        loading = false
    }

    AppTopBarScaffold(
        titleContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text("‹ 返回") }
                Text(
                    text = "🏆 " + if (isPlatform) request.title else selectedTab.label,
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
            if (!isPlatform) {
                item(key = "chart_tabs") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChipRow(
                            labels = tabs.map { it.label },
                            selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
                            onSelect = { index -> tabKey = tabs[index].key },
                        )
                        Text(
                            text = selectedTab.desc,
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
                        TextButton(onClick = {
                            forceKey = listKey
                            retryTick++
                        }) {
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
                    if (isPlatform) {
                        item(key = "rank_head") {
                            Text(
                                text = "该平台热门作品 · 按 TMDB 热度排序，点影片聚合搜索播放",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        itemsIndexed(
                            works,
                            key = { _, hit -> hit.mediaType + "_" + hit.id },
                        ) { index, hit ->
                            RankRow(
                                hit = hit,
                                rank = index + 1,
                                modifier = Modifier.posterEntrance(
                                    index,
                                    1,
                                    "platform_rank_" + listKey + "_" +
                                        entranceSession,
                                    batchSize = 20,
                                ),
                            ) { onFilmClick(hit) }
                        }
                    } else {
                        itemsIndexed(
                            works.chunked(3),
                            key = { _, row ->
                                row.joinToString("|") { it.mediaType + "_" + it.id }
                            },
                        ) { rowIndex, row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEachIndexed { colIndex, hit ->
                                    val index = rowIndex * 3 + colIndex
                                    ChartCard(
                                        hit = hit,
                                        rank = index + 1,
                                        modifier = Modifier
                                            .weight(1f)
                                            .posterEntrance(
                                                index,
                                                3,
                                                "chart_" + tabKey + "_" +
                                                    entranceSession,
                                                batchSize = 20,
                                            ),
                                    ) {
                                        onFilmClick(hit)
                                    }
                                }
                                repeat(3 - row.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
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
                                        val keyAtStart = listKey
                                        scope.launch {
                                            loading = true
                                            runCatching { loadPage(page + 1) }
                                                .onSuccess { more ->
                                                    // 加载途中切了榜：旧榜结果不并入新榜
                                                    // （读 tabKey 状态最新值，listKey 是组合期捕获的旧值不能比）
                                                    if (!isPlatform &&
                                                        keyAtStart != "chart_" + tabKey
                                                    ) {
                                                        return@onSuccess
                                                    }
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

/**
 * TMDB 真数据栏目数据（热门动漫/热播综艺/电影榜单/电视剧榜单），
 * 全走 TmdbApi.chartList 通用通道 + StudioCache 6 小时缓存/in-flight 合并：
 * - 热门动漫：discover/tv + discover/movie with_genres=16（动画）按热度合并
 * - 热播综艺：discover/tv 真人秀 10764|脱口秀 10767，近 30 天首播按热度
 *   （与榜单页「近月综艺」tab 同口径同缓存键）
 * - 电影榜单：movie/top_rated（TMDB 高分口径，与榜单页电影高分榜同缓存）
 * - 电视剧榜单：tv/top_rated（TMDB 高分口径，与榜单页剧集高分榜同缓存）
 * 无 key/失败抛错由调用方静默隐藏，不造假数据。
 */
internal fun tmdbChartSectionCacheKey(sectionId: String): String = when (sectionId) {
    HomeSettings.SECTION_TMDB_ANIME -> "home_tmdb_anime"
    HomeSettings.SECTION_TMDB_VARIETY -> "chart_variety_month_p1"
    HomeSettings.SECTION_TMDB_MOVIE_CHART -> "chart_movie_top_p1"
    HomeSettings.SECTION_TMDB_TV_CHART -> "chart_tv_top_p1"
    HomeSettings.SECTION_TMDB_TV_HOT -> "chart_tv_popular_p1"
    HomeSettings.SECTION_TMDB_MOVIE_HOT -> "chart_movie_popular_p1"
    HomeSettings.SECTION_TMDB_MOVIE_FILTER -> "chart_movie_filter_p1"
    HomeSettings.SECTION_TMDB_TV_FILTER -> "chart_tv_filter_p1"
    HomeSettings.SECTION_TMDB_ANIME_FILTER -> "chart_anime_filter_p1"
    else -> "home_tmdb_" + sectionId
}

internal suspend fun loadTmdbChartSectionHits(
    sectionId: String,
): List<TmdbSearchHit> {
    val client = TmdbApi.DefaultTmdbClient()
    suspend fun chart(
        cacheKey: String,
        endpoint: String,
        params: Map<String, String> = emptyMap(),
        defaultMediaType: String = "",
    ): List<TmdbSearchHit> = StudioCache.loadList(cacheKey) {
        StudioCache.requestSemaphore.withPermit {
            client.chartList(
                tmdbKey(), tmdbBase(), endpoint,
                extraParams = params,
                page = 1,
                defaultMediaType = defaultMediaType,
            )
        }
    }
    return when (sectionId) {
        HomeSettings.SECTION_TMDB_ANIME -> StudioCache.loadList(
            "home_tmdb_anime",
        ) {
            val tv = StudioCache.requestSemaphore.withPermit {
                client.chartList(
                    tmdbKey(), tmdbBase(), "discover/tv",
                    extraParams = mapOf(
                        "with_genres" to "16",
                        "sort_by" to "popularity.desc",
                    ),
                    page = 1,
                    defaultMediaType = "tv",
                )
            }
            val movie = runCatching {
                StudioCache.requestSemaphore.withPermit {
                    client.chartList(
                        tmdbKey(), tmdbBase(), "discover/movie",
                        extraParams = mapOf(
                            "with_genres" to "16",
                            "sort_by" to "popularity.desc",
                        ),
                        page = 1,
                        defaultMediaType = "movie",
                    )
                }
            }.getOrDefault(emptyList())
            (tv + movie)
                .distinctBy { it.mediaType + "_" + it.id }
                .sortedByDescending { it.popularity }
        }
        HomeSettings.SECTION_TMDB_VARIETY -> chart(
            cacheKey = "chart_variety_month_p1",
            endpoint = "discover/tv",
            params = mapOf(
                "with_genres" to "10764|10767",
                "first_air_date.gte" to chartSinceDate(30),
                "sort_by" to "popularity.desc",
            ),
            defaultMediaType = "tv",
        )
        HomeSettings.SECTION_TMDB_MOVIE_CHART -> chart(
            cacheKey = "chart_movie_top_p1",
            endpoint = "movie/top_rated",
            defaultMediaType = "movie",
        )
        HomeSettings.SECTION_TMDB_TV_CHART -> chart(
            cacheKey = "chart_tv_top_p1",
            endpoint = "tv/top_rated",
            defaultMediaType = "tv",
        )
        HomeSettings.SECTION_TMDB_TV_HOT -> chart(
            cacheKey = "chart_tv_popular_p1",
            endpoint = "tv/popular",
            defaultMediaType = "tv",
        )
        HomeSettings.SECTION_TMDB_MOVIE_HOT -> chart(
            cacheKey = "chart_movie_popular_p1",
            endpoint = "movie/popular",
            defaultMediaType = "movie",
        )
        HomeSettings.SECTION_TMDB_MOVIE_FILTER -> chart(
            cacheKey = "chart_movie_filter_p1",
            endpoint = "discover/movie",
            params = mapOf(
                "sort_by" to "popularity.desc",
                "vote_count.gte" to "200",
            ),
            defaultMediaType = "movie",
        )
        HomeSettings.SECTION_TMDB_TV_FILTER -> chart(
            cacheKey = "chart_tv_filter_p1",
            endpoint = "discover/tv",
            params = mapOf(
                "sort_by" to "popularity.desc",
                "vote_count.gte" to "100",
            ),
            defaultMediaType = "tv",
        )
        HomeSettings.SECTION_TMDB_ANIME_FILTER -> chart(
            cacheKey = "chart_anime_filter_p1",
            endpoint = "discover/tv",
            params = mapOf(
                "with_genres" to "16",
                "sort_by" to "vote_average.desc",
                "vote_count.gte" to "100",
            ),
            defaultMediaType = "tv",
        )
        else -> emptyList()
    }.filter { it.title.isNotBlank() }
}

/**
 * 首页 TMDB 真数据栏目（热门动漫/热播综艺/电影榜单/电视剧榜单）：
 * 横滑海报卡（VodCard，与源站分区同一渲染通道，栏目独立风格真生效）
 * 首页静止显示，点片走聚合搜索，标题 › 进对应榜单列表页（列表页才播入场特效）。
 * 无 TMDB key/加载失败/无数据静默隐藏不留空距。
 */
@Composable
internal fun TmdbChartHomeSection(
    sectionId: String,
    title: String,
    viewStyle: HomeSettings.CardViewStyle? = null,
    showTitle: Boolean = true,
    showYear: Boolean = true,
    sizeScale: Float = 1f,
    onOpenList: (TmdbHomeListRequest) -> Unit,
    onFilmClick: (TmdbSearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = rememberTmdbReady()
    // 缓存种子：预取/6 小时缓存命中第一帧直接显示
    var hits by remember(sectionId) {
        mutableStateOf(
            StudioCache.list(tmdbChartSectionCacheKey(sectionId)).orEmpty(),
        )
    }
    var loadFinished by remember(sectionId) { mutableStateOf(false) }
    LaunchedEffect(ready, sectionId) {
        if (!ready) {
            loadFinished = true
            return@LaunchedEffect
        }
        loadFinished = false
        hits = runCatching { loadTmdbChartSectionHits(sectionId) }
            .getOrDefault(hits)
        loadFinished = true
    }
    val customCard by HomeSettings.customCardFlow.collectAsStateWithLifecycle()
    val globalCardSize by HomeSettings.cardSizeFlow.collectAsStateWithLifecycle()
    val globalViewStyle by HomeSettings.cardViewStyleFlow
        .collectAsStateWithLifecycle()
    if (!ready) return
    if (hits.isEmpty()) {
        // 加载中骨架占位（标题+横滑海报占位），查完无数据才隐藏不留洞
        if (!loadFinished) {
            Column(modifier = modifier) {
                Spacer(modifier = Modifier.height(16.dp))
                HomeSectionHeader(title = title)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    userScrollEnabled = false,
                ) {
                    items(5) {
                        Column {
                            SkeletonBox(
                                modifier = Modifier
                                    .width(110.dp * sizeScale)
                                    .aspectRatio(2f / 3f),
                                shape = RoundedCornerShape(10.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SkeletonBox(
                                modifier = Modifier
                                    .width(72.dp * sizeScale)
                                    .height(12.dp),
                                shape = RoundedCornerShape(4.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
        return
    }

    val effectiveStyle = viewStyle ?: globalViewStyle
    val forceCustom = customCard || viewStyle != null
    val cardWidth = if (!forceCustom) {
        110.dp * sizeScale
    } else {
        val baseWidth = when (globalCardSize) {
            HomeSettings.CardSize.Small -> 92.dp
            HomeSettings.CardSize.Standard -> 110.dp
            HomeSettings.CardSize.Large -> 132.dp
        }
        baseWidth * homeCardStyleWidthFactor(effectiveStyle) * sizeScale
    }
    val listKind = when (sectionId) {
        HomeSettings.SECTION_TMDB_ANIME -> TmdbHomeListKind.ANIME
        HomeSettings.SECTION_TMDB_VARIETY -> TmdbHomeListKind.VARIETY
        HomeSettings.SECTION_TMDB_MOVIE_CHART -> TmdbHomeListKind.MOVIE_CHART
        HomeSettings.SECTION_TMDB_TV_HOT -> TmdbHomeListKind.TV_HOT
        HomeSettings.SECTION_TMDB_MOVIE_HOT -> TmdbHomeListKind.MOVIE_HOT
        HomeSettings.SECTION_TMDB_MOVIE_FILTER -> TmdbHomeListKind.MOVIE_FILTER
        HomeSettings.SECTION_TMDB_TV_FILTER -> TmdbHomeListKind.TV_FILTER
        HomeSettings.SECTION_TMDB_ANIME_FILTER -> TmdbHomeListKind.ANIME_FILTER
        else -> TmdbHomeListKind.TV_CHART
    }

    // 首页滑动零卡片动效：TMDB 栏目直接静止显示，不淡入。
    Column(modifier = modifier) {
        Spacer(modifier = Modifier.height(16.dp))
        HomeSectionHeader(
            title = title,
            onMore = {
                onOpenList(TmdbHomeListRequest(title = title, kind = listKind))
            },
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(
                hits,
                key = { _, hit -> hit.mediaType + "_" + hit.id },
            ) { index, hit ->
                val video = remember(hit, effectiveStyle) {
                    Movie.Video().apply {
                        name = hit.title
                        en = hit.originalTitle
                        year = hit.year
                        // 横卡/宽幕类优先背景图，竖卡用海报
                        pic = if (
                            homeCardStyleWidthFactor(effectiveStyle) >= 2f &&
                            !hit.backdropPath.isNullOrBlank()
                        ) {
                            TmdbImages.backdropUrl(hit.backdropPath)
                        } else {
                            TmdbImages.imageUrl(hit.posterPath, false)
                        }
                        note = if (hit.voteAverage > 0) {
                            String.format(
                                java.util.Locale.US,
                                "%.1f",
                                hit.voteAverage,
                            )
                        } else {
                            null
                        }
                        sourceKey = TMDB_SOURCE_KEY
                    }
                }
                // 首页刷到不播动效，点标题/箭头进列表页才播海报入场特效
                val cardModifier = Modifier.width(cardWidth)
                if (forceCustom) {
                    VodCard(
                        video = video.displayCopy(showTitle, showYear),
                        onClick = { onFilmClick(hit) },
                        onLongClick = {},
                        modifier = cardModifier,
                        style = VodCardStyle.Stacked,
                        forceCustom = true,
                        previewViewStyle = effectiveStyle,
                    )
                } else {
                    VodCard(
                        video = video.displayCopy(showTitle, showYear),
                        onClick = { onFilmClick(hit) },
                        onLongClick = {},
                        modifier = cardModifier,
                        style = VodCardStyle.Stacked,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
