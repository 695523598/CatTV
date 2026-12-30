package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.net.RatingHttp
import com.google.gson.JsonParser
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/**
 * 豆瓣评分（详情页用），无 key、无第三方 apikey。
 *
 * 两步，都是豆瓣网页端自己的接口（2026-12-29 实测可用）：
 * 1. GET https://movie.douban.com/j/subject_suggest?q=片名
 *    返回 [{id, title, sub_title, year, episode, type}]，没有评分。
 * 2. GET https://movie.douban.com/j/subject_abstract?subject_id=id
 *    返回 {subject: {rate: "9.7", release_year: "1994", ...}}。
 *
 * 匹配放宽（2026-12-30）：主名/别名/英文名及各自清理版（去国语/4K/季集等后缀、
 * 繁简对齐，复用 TmdbPoster.nameCandidates）依次都试；suggest 结果按标题
 * 完全一致/包含/相似度打分，年份相等加分、±1 容错、差太多扣分，
 * 续集数字不一致（含单边有续集号）重扣防串片（沙丘≠沙丘2、沙丘2≠沙丘3），
 * 过阈值才取，排前三名依次查评分（新片条目可能还没评分，跳过查下一个）。
 *
 * 风控保护（R2/R3/R17）：落盘缓存 6 小时内新鲜直用不再发请求；
 * 全局信号量 2 + 请求最小间隔 350ms；同一片并发只发一份；
 * 候选已过线但条目没评分时提前收尾，不再换候选名连环 suggest。
 * 失败/风控只记 60 秒负缓存静默不显示，下次进页自动重试，不锁死；
 * 失败时落盘旧缓存兜底显示保留。
 */
object DoubanApi {

    private const val SUGGEST_URL = "https://movie.douban.com/j/subject_suggest"
    private const val ABSTRACT_URL = "https://movie.douban.com/j/subject_abstract"
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0 Mobile Safari/537.36"

    // 内存负缓存只留 60 秒：网络失败/风控不能把「查不到」锁死，稍后可重试
    private val negativeAt = ConcurrentHashMap<String, Long>()

    // 落盘缓存（7 天）：开 VPN 查过一次后，不开 VPN 也能先显示；
    // 6 小时内算新鲜直接用（与 MDBList 对齐），不再每次进详情都打豆瓣
    private const val CACHE_PREFIX = "cache_douban_"
    private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val CACHE_FRESH_MS = 7L * 24 * 60 * 60 * 1000 // 看过的片 7 天内直用缓存零请求
    private const val NEGATIVE_TTL_MS = 60_000L
    private const val MIN_REQUEST_INTERVAL_MS = 350L

    // 独立作用域跑请求：调用方取消不影响去重共享的那一份
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<String?>>()
    private val semaphore = Semaphore(2)
    private val intervalMutex = Mutex()
    private val nextRequestAt = AtomicLong(0L)

    /** 落盘缓存原始读：返回评分与写入时间，过期顺手删。 */
    private fun readCachedEntry(name: String, year: Int): Pair<String, Long>? {
        return try {
            val key = CACHE_PREFIX + cacheName(name) + "|" + year
            val raw = KV.get<String>(key) ?: return null
            val parts = raw.split("|", limit = 2)
            if (parts.size != 2) return null
            val at = parts[0].toLongOrNull() ?: return null
            if (System.currentTimeMillis() - at > CACHE_TTL_MS) {
                try {
                    KV.delete(key)
                } catch (e: Exception) {
                    AppLog.e("DoubanApi", e)
                }
                null
            } else {
                parts[1].takeIf { it.isNotBlank() }?.let { it to at }
            }
        } catch (e: Exception) {
            AppLog.e("DoubanApi", e)
            null
        }
    }

    /** 同步读落盘缓存（未过期才返回），给界面先显示、再后台刷新。 */
    fun cachedRating(name: String, year: Int): String? = readCachedEntry(name, year)?.first

    /** 返回形如 "8.7" 的豆瓣评分，查不到/失败返回 null。不抛异常。 */
    suspend fun rating(name: String, altName: String?, year: Int): String? {
        val cacheKey = "${cacheName(name)}|$year"
        // 新鲜缓存直用：7 天内查过就不再打豆瓣，风控主通道先堵住
        readCachedEntry(name, year)?.takeIf {
            System.currentTimeMillis() - it.second <= CACHE_FRESH_MS
        }?.let { return it.first }
        val negative = negativeAt[cacheKey]
        if (negative != null && System.currentTimeMillis() - negative < NEGATIVE_TTL_MS) {
            return cachedRating(name, year)
        }
        // 同一片并发只发一份（详情与首页同时查也只打一轮豆瓣）
        val deferred = inFlight.computeIfAbsent(cacheKey) {
            scope.async { semaphore.withPermit { fetchRating(name, altName, year, cacheKey) } }
        }
        deferred.invokeOnCompletion { inFlight.remove(cacheKey, deferred) }
        return deferred.await()
    }

    private suspend fun fetchRating(
        name: String,
        altName: String?,
        year: Int,
        cacheKey: String,
    ): String? {
        // 排队期间可能已被另一路查到并落盘，进信号量后再看一眼新鲜缓存
        readCachedEntry(name, year)?.takeIf {
            System.currentTimeMillis() - it.second <= CACHE_FRESH_MS
        }?.let { return it.first }
        val result = try {
            // 候选名都试：清理版优先（原名带后缀时 suggest 往往搜不到），
            // 最多试 5 个防触发风控，查到评分立刻停；
            // 某候选已过线匹配到条目但没评分（新片未开分）也提前收尾，
            // 换候选名大概率还是同一条目，连环 suggest 只会招风控
            val candidates = doubanCandidates(name, altName)
            var found: String? = null
            for (candidate in candidates) {
                when (val outcome = lookup(candidate, candidates, year)) {
                    is LookupOutcome.Found -> {
                        found = outcome.rate
                        break
                    }
                    // 已过线匹配到条目但没评分：换候选名还是同一条目，提前收尾防风控
                    LookupOutcome.MatchedNoRate -> break
                    // 豆瓣 403/429 风控：立刻停，不连环请求加重风控，负缓存后重试
                    LookupOutcome.Blocked -> break
                    LookupOutcome.NoMatch -> Unit
                }
            }
            found
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("DoubanApi", e)
            null
        }
        if (result != null) {
            negativeAt.remove(cacheKey)
            try {
                KV.put(CACHE_PREFIX + cacheKey, System.currentTimeMillis().toString() + "|" + result)
            } catch (e: Exception) {
                AppLog.e("DoubanApi", e)
            }
            return result
        }
        // 失败只记 60 秒负缓存，并用落盘缓存兜底显示
        negativeAt[cacheKey] = System.currentTimeMillis()
        return cachedRating(name, year)
    }

    /** 单个候选名的查询结果：区分没匹配/匹配无分/被风控，决定要不要换候选名继续。 */
    private sealed interface LookupOutcome {
        data class Found(val rate: String) : LookupOutcome
        data object MatchedNoRate : LookupOutcome
        data object NoMatch : LookupOutcome
        data object Blocked : LookupOutcome
    }

    /**
     * 豆瓣候选名（最多 7 个，防风控）：主名清理版、别名清理版优先保证多样性
     * （旧版按 nameCandidates 顺序截 5 个，英文别名常被挤掉），
     * 再补原始标题、斜杠拆分、副标题前短名（长标题 suggest 常搜空/触发风控，
     * 如「哈利·波特与魔法石 4K修复版」搜空、短名能搜到）。
     */
    private fun doubanCandidates(name: String, altName: String?): List<String> {
        val result = LinkedHashSet<String>()
        for (raw in listOf(name, altName)) {
            val cleaned = TmdbApi.cleanTitle(raw)
            if (cleaned.isNotEmpty()) result.add(cleaned)
        }
        result.addAll(TmdbPoster.nameCandidates(name, altName))
        // 短名兜底：冒号/破折号前的主标题、去尾部规格词
        for (raw in listOf(name, altName)) {
            val cleaned = TmdbApi.cleanTitle(raw)
            val short = cleaned.split('：', ':', '—', '–').firstOrNull()?.trim().orEmpty()
            if (short.length >= 2 && short != cleaned) result.add(short)
        }
        return result.filter { it.isNotBlank() }.take(7)
    }

    private suspend fun lookup(
        query: String,
        candidates: List<String>,
        year: Int,
    ): LookupOutcome {
        val suggest = when (val response = getText(SUGGEST_URL, "q" to query)) {
            is TextOutcome.Ok -> response.text
            TextOutcome.Blocked -> return LookupOutcome.Blocked
            TextOutcome.Failed -> return LookupOutcome.NoMatch
        }
        val ids = pickSubjectIds(suggest, candidates, year)
        if (ids.isEmpty()) return LookupOutcome.NoMatch
        // 排前三名依次查：第一名是新片条目还没评分时，继续试后面的同名条目。
        // abstract 被风控（403）不再误判「匹配无分」提前收尾锁死本轮，
        // 记 Blocked 停手，负缓存到期后整轮重试（实测 abstract 会间歇 403）。
        var sawSubject = false
        for (id in ids) {
            when (val response = getText(ABSTRACT_URL, "subject_id" to id)) {
                is TextOutcome.Ok -> {
                    if (hasSubject(response.text)) sawSubject = true
                    parseRate(response.text)?.let { return LookupOutcome.Found(it) }
                }
                TextOutcome.Blocked -> return LookupOutcome.Blocked
                TextOutcome.Failed -> Unit
            }
        }
        return if (sawSubject) LookupOutcome.MatchedNoRate else LookupOutcome.NoMatch
    }

    /** abstract 是否真回了条目（区分条目没评分与请求失败/风控页）。 */
    private fun hasSubject(json: String): Boolean = try {
        val root = JsonParser.parseString(json)
        root.isJsonObject && root.asJsonObject.get("subject")?.isJsonObject == true
    } catch (e: Exception) {
        false
    }

    private sealed interface TextOutcome {
        data class Ok(val text: String) : TextOutcome
        data object Blocked : TextOutcome
        data object Failed : TextOutcome
    }

    private suspend fun getText(url: String, param: Pair<String, String>): TextOutcome {
        // 全局最小间隔：先预约一个请求时刻，等待在锁外做，不堵其他协程预约
        val waitMs = intervalMutex.withLock {
            val now = System.currentTimeMillis()
            val at = maxOf(now, nextRequestAt.get())
            nextRequestAt.set(at + MIN_REQUEST_INTERVAL_MS)
            at - now
        }
        if (waitMs > 0) delay(waitMs)
        // 走评分容错网络层：DoH 解析 + 15 秒超时 + 失败重试
        val response = RatingHttp.getRaw(url) {
            params(param.first, param.second)
            headers("User-Agent", USER_AGENT)
            headers("Referer", "https://movie.douban.com/")
        }
        if (response.code !in 200..299) {
            AppLog.i("echo-douban http code=${response.code}")
            return if (response.code == 403 || response.code == 429) {
                TextOutcome.Blocked
            } else {
                TextOutcome.Failed
            }
        }
        return TextOutcome.Ok(String(response.body, Charsets.UTF_8))
    }

    /**
     * 从 suggest 结果里按打分挑条目（最多 3 个 id，分数高在前）：
     * 标题/副标题与任一候选名规范化后完全一致 100、包含按比例 70~95、
     * 二元组相似度×85；年份相等 +10、±1 +4、未知 0、差 >1 年 -25；
     * 续集数字（尾数/罗马数字）不一致 -40 防串片，单边有续集号也扣
     * （沙丘3 不能串到沙丘、沙丘也不能串到沙丘2）。
     * 过线规则：有年份时总分 ≥70；年份差 >1 还要求标题完全一致；
     * 无年份时总分 ≥85 且与第二名拉开 10 分（或完全一致且唯一）。
     */
    internal fun pickSubjectIds(json: String, candidates: List<String>, year: Int): List<String> {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            return emptyList() // 风控时返回的是 HTML 登录提示，不是 JSON
        }
        if (!root.isJsonArray) return emptyList()
        val wanted = candidates.map { TmdbApi.normalizeForMatch(it) }
            .filter { it.isNotEmpty() }.distinct()
        if (wanted.isEmpty()) return emptyList()
        data class Scored(val id: String, val score: Double, val exact: Boolean, val yearDiff: Int)
        val scored = root.asJsonArray.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val id = item.get("id")?.takeIf { it.isJsonPrimitive }?.asString
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val rawTitles = listOf("title", "sub_title").mapNotNull { key ->
                item.get(key)?.takeIf { it.isJsonPrimitive }?.asString
                    ?.takeIf { it.isNotBlank() }
            }
            val titles = rawTitles.map { TmdbApi.normalizeForMatch(it) }
                .filter { it.isNotEmpty() }
            if (titles.isEmpty()) return@mapNotNull null
            var best = 0.0
            var exact = false
            for (title in titles) {
                for (want in wanted) {
                    val score = titleScore(title, want)
                    if (score > best) best = score
                    if (title == want) exact = true
                }
            }
            if (best <= 0.0) return@mapNotNull null
            // 续集数字不一致重扣：双方都有且不同扣，单边有也扣。
            // 完全一致时续集号必然相同，不会误扣；候选名里任一带对的续集号就算对上。
            // 续集号从原始标题提取：「沙丘：第二部」的「第二部」会被清洗掉，
            // 只看规范化标题会误判与「沙丘2」续集不一致重扣（实测豆瓣副标题 Dune: Part Two）
            val wantSequels = candidates.mapNotNull { TmdbApi.sequelNumberOfRaw(it) }.toSet()
            val titleSequels = rawTitles.mapNotNull { TmdbApi.sequelNumberOfRaw(it) }.toSet()
            val sequelMismatch = when {
                wantSequels.isEmpty() && titleSequels.isEmpty() -> false
                wantSequels.isEmpty() || titleSequels.isEmpty() -> true
                else -> wantSequels.intersect(titleSequels).isEmpty()
            }
            if (sequelMismatch && !exact) {
                best -= 40.0
            }
            val itemYear = item.get("year")?.takeIf { it.isJsonPrimitive }?.asString
                ?.filter { it.isDigit() }?.take(4)?.toIntOrNull() ?: 0
            val yearDiff = if (year > 0 && itemYear > 0) kotlin.math.abs(year - itemYear) else -1
            // 年份容错放宽：首映/上映/季播年份差 2 年很常见，旧版差>1 直接 -25 大面积漏
            best += when {
                yearDiff == 0 -> 10.0
                yearDiff == 1 -> 4.0
                yearDiff == 2 -> -6.0
                yearDiff == 3 -> -14.0
                yearDiff > 3 -> -25.0
                else -> 0.0
            }
            Scored(id, best, exact, yearDiff)
        }.sortedByDescending { it.score }
        if (scored.isEmpty()) return emptyList()
        val top = scored.first()
        val pass = when {
            year > 0 && top.yearDiff > 3 -> top.exact && top.score >= 70.0
            year > 0 -> top.score >= 68.0
            // 无年份放宽：完全一致直接过（同名多条取 suggest 相关性第一名，
            // 与其他壳子行为一致）；包含/相似过 78 且拉开 8 分也过，
            // 旧版 85+拉开10 把大量无年份源标题挡在门外
            else -> top.exact || (top.score >= 78.0 &&
                (scored.size == 1 || top.score - scored[1].score >= 8.0))
        }
        if (!pass) return emptyList()
        // 只保留与第一名同档的候选（差 15 分内），依次试查评分
        return scored.filter { it.score >= top.score - 15.0 && it.score >= 60.0 }
            .take(3).map { it.id }
    }

    /** 标题打分：完全一致 100；包含按长度比 70~95（短标题 <2 字不算包含）；否则二元组相似度×85。 */
    private fun titleScore(title: String, want: String): Double {
        if (title == want) return 100.0
        val shorter = minOf(title.length, want.length)
        val longer = maxOf(title.length, want.length)
        if (shorter >= 2 && (title.contains(want) || want.contains(title))) {
            return 70.0 + 25.0 * shorter / longer
        }
        return bigramSimilarity(title, want) * 85.0
    }

    private fun bigramSimilarity(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
        val gramsA = a.windowed(2).toSet()
        val gramsB = b.windowed(2).toSet()
        val common = gramsA.intersect(gramsB).size
        return 2.0 * common / (gramsA.size + gramsB.size)
    }

    internal fun parseRate(json: String): String? {
        val root = try {
            JsonParser.parseString(json)
        } catch (e: Exception) {
            return null
        }
        if (!root.isJsonObject) return null
        val subject = root.asJsonObject.get("subject")
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val rate = subject.get("rate")?.takeIf { it.isJsonPrimitive }?.asString
            ?.toDoubleOrNull() ?: return null
        // 豆瓣定死 0-10 量程：异常值（如 87）宁可不显示，不能显示成 87.0
        if (rate <= 0.0 || rate > 10.0 || rate.isNaN()) return null
        return String.format(Locale.US, "%.1f", rate)
    }

    /** 去掉空格和常见标点、转小写，便于标题比对（如“流浪地球 2”与“流浪地球2”）。 */
    internal fun normalize(title: String): String =
        title.lowercase(Locale.US).filter { it.isLetterOrDigit() }

    /** 缓存键用归一化主名：带（剧版）/更新至等后缀的源标题与主名共用一份豆瓣分。 */
    private fun cacheName(name: String): String =
        TmdbApi.normalizeForMatch(name).ifEmpty { normalize(name) }
}
