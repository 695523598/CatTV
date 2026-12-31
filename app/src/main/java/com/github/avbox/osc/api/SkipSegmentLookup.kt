package com.github.avbox.osc.api

import com.github.avbox.osc.player.PlaySkipSegment
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.net.RatingHttp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

/**
 * 智能跳过识别：源没给 playerContent skips 时，外部查片头/片尾时间段。
 *
 * 数据源（均免 key）：
 * - TheIntroDB v4 `GET https://api.theintrodb.org/v4/media`
 *   参数 tmdb_id / tvdb_id / imdb_id 三选一，剧集再带 season + episode，
 *   可选 duration_ms 按相近片长匹配；返回 intro / credits 数组，
 *   元素 {start_ms, end_ms}，null 分别表示从开头 / 到结尾。
 * - TVmaze 公开 API `GET https://api.tvmaze.com/search/shows?q=`
 *   剧名补充匹配：拿 externals（thetvdb / imdb）和剧集列表补季集，
 *   剧集资料来自 TVmaze · CC BY-SA。
 *
 * 隐私：只发送剧名、季集和外部 id，不发送播放链接、源地址或用户信息。
 * 全程异步、失败静默返回空，不阻塞开播；同剧同集结果落盘缓存
 * （查到 7 天、确认没查到 6 小时），不重复请求。失败/无 id 不落盘，
 * 事后填 TMDB key 或打开 TVmaze 补充能立刻重试（缓存键也含开关/片长档/key 状态）。
 */
object SkipSegmentLookup {

    private const val INTRO_DB_URL = "https://api.theintrodb.org/v4/media"
    private const val TVMAZE_SEARCH_URL = "https://api.tvmaze.com/search/shows"
    private const val CACHE_PREFIX = "cache_skip_segments_"
    private const val CACHE_HIT_MS = 7L * 24 * 60 * 60 * 1000
    private const val CACHE_MISS_MS = 6L * 60 * 60 * 1000

    /** 片头段合理上限：结束点超过 15 分钟大概率是错数据，宁可不跳。 */
    private const val OPENING_MAX_END_MS = 15L * 60 * 1000

    /** 片尾段合理上限长度 20 分钟。 */
    private const val ENDING_MAX_LEN_MS = 20L * 60 * 1000

    data class Query(
        val name: String,
        val enName: String?,
        val year: Int,
        val episodeName: String?,
        /** 当前集在选集列表中的下标（0 起），集号解析不到时的兜底。 */
        val playIndex: Int,
        /** 选集总数，<=1 视为电影/单集。 */
        val seriesCount: Int,
        val durationMs: Long,
        val recognizeOpening: Boolean,
        val recognizeEnding: Boolean,
        val tvmazeMatch: Boolean,
    )

    private data class TvMazeMatch(
        val tvdbId: Int?,
        val imdbId: String?,
        val season: Int?,
        val episode: Int?,
    )

    suspend fun lookup(query: Query): List<PlaySkipSegment> {
        if (!query.recognizeOpening && !query.recognizeEnding) return emptyList()
        val name = query.name.trim()
        if (name.isEmpty()) return emptyList()
        return try {
            lookupInternal(query, name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.i("echo-skip-lookup failed msg=${e.message}")
            emptyList()
        }
    }

    private suspend fun lookupInternal(query: Query, name: String): List<PlaySkipSegment> {
        val parsed = parseSeasonEpisode(query.episodeName)
        var season = parsed.first
            ?: TmdbApi.parseSeasonHint(name)
            ?: TmdbApi.parseSeasonHint(query.enName)
        var episode = parsed.second
        val looksLikeSeries = query.seriesCount > 1 || episode != null || season != null

        // 缓存键含 TVmaze 开关、片长档位（10 分钟一档，换剪辑版不串旧段）、
        // TMDB key 状态：事后开补充匹配/填 key 不被旧空结果锁 6 小时
        val tmdbKeyReady = try {
            KV.get(KVKeys.TMDB_ENABLE, false) &&
                KV.get(KVKeys.TMDB_API_KEY, "").isNotBlank()
        } catch (e: Exception) {
            false
        }
        val cacheKey = CACHE_PREFIX + listOf(
            normalize(name), query.year.toString(),
            (season ?: 0).toString(), (episode ?: (query.playIndex + 1)).toString(),
            if (query.recognizeOpening) "o" else "-",
            if (query.recognizeEnding) "e" else "-",
            if (query.tvmazeMatch) "m" else "-",
            if (tmdbKeyReady) "k" else "-",
            (if (query.durationMs > 0L) query.durationMs / 600_000L else -1L).toString(),
        ).joinToString("_")
        readCache(cacheKey)?.let { return it }

        // 1) TMDB 命中拿 tmdb id（复用评分/海报的片名+年份匹配与缓存）。
        val hit = TmdbPoster.resolveHit(name, query.year, query.enName)
        val isTv = when {
            hit != null -> hit.mediaType == TmdbApi.MEDIA_TV
            else -> looksLikeSeries
        }
        if (isTv) {
            if (season == null) season = 1
            if (episode == null && query.seriesCount > 1) episode = query.playIndex + 1
        }

        // 2) 缺 id / 缺季集时 TVmaze 补充匹配（只发剧名，不发播放链接）。
        var tvdbId: Int? = null
        var imdbId: String? = null
        val needTvMaze = query.tvmazeMatch && isTv &&
            (hit == null || parsed.first == null || parsed.second == null)
        if (needTvMaze) {
            val match = tvMazeMatch(query, name, season, episode)
            if (match != null) {
                tvdbId = match.tvdbId
                imdbId = match.imdbId
                if (parsed.first == null && match.season != null) season = match.season
                if (parsed.second == null && match.episode != null) episode = match.episode
            }
        }
        // 无 id / 缺季集不落盘：填 key、开 TVmaze 后下一集立刻能重试，
        // 不被 6 小时负缓存毒化（TMDB 命中与 TVmaze 搜索各自有缓存，成本有界）
        if (hit == null && tvdbId == null && imdbId.isNullOrEmpty()) {
            return emptyList()
        }
        if (isTv && (season == null || episode == null)) {
            return emptyList()
        }

        // 3) TheIntroDB 查段：TMDB id 无段/失败时依次回退 tvdb、imdb id 再试。
        var segments = fetchIntroDb(
            tmdbId = hit?.id,
            tvdbId = tvdbId,
            imdbId = imdbId,
            season = if (isTv) season else null,
            episode = if (isTv) episode else null,
            durationMs = query.durationMs,
            recognizeOpening = query.recognizeOpening,
            recognizeEnding = query.recognizeEnding,
        )
        // TMDB 命中但无段、且还没查过 TVmaze：补查一次拿 tvdb/imdb 回退试
        if (segments.isNullOrEmpty() && hit != null && tvdbId == null &&
            imdbId.isNullOrEmpty() && query.tvmazeMatch && isTv
        ) {
            val match = tvMazeMatch(query, name, season, episode)
            if (match != null && (match.tvdbId != null || !match.imdbId.isNullOrEmpty())) {
                val fallback = fetchIntroDb(
                    tmdbId = null,
                    tvdbId = match.tvdbId,
                    imdbId = match.imdbId,
                    season = season,
                    episode = episode,
                    durationMs = query.durationMs,
                    recognizeOpening = query.recognizeOpening,
                    recognizeEnding = query.recognizeEnding,
                )
                if (!fallback.isNullOrEmpty()) segments = fallback
                else if (segments == null) segments = fallback
            }
        }
        // 全部请求失败（null）不落盘，下次重试；确认查无段（空列表）才负缓存 6 小时
        val result = segments ?: return emptyList()
        AppLog.i(
            "echo-skip-lookup name=$name tv=$isTv s=$season e=$episode " +
                "segments=" + result.joinToString { "${it.type}[${it.startMs}-${it.endMs}]" }
        )
        storeCache(cacheKey, result)
        return result
    }

    /**
     * 按 tmdb → tvdb → imdb 依次试（前一个无段才试下一个）。
     * 返回 null = 所有尝试都请求失败（不落盘）；空列表 = 确认查无段（可负缓存）。
     */
    private suspend fun fetchIntroDb(
        tmdbId: Int?,
        tvdbId: Int?,
        imdbId: String?,
        season: Int?,
        episode: Int?,
        durationMs: Long,
        recognizeOpening: Boolean,
        recognizeEnding: Boolean,
    ): List<PlaySkipSegment>? {
        val idParams = buildList {
            if (tmdbId != null && tmdbId > 0) add("tmdb_id" to tmdbId.toString())
            if (tvdbId != null && tvdbId > 0) add("tvdb_id" to tvdbId.toString())
            if (!imdbId.isNullOrEmpty()) add("imdb_id" to imdbId)
        }
        if (idParams.isEmpty()) return null
        var anySuccess = false
        for ((idName, idValue) in idParams) {
            val segments = try {
                fetchIntroDbOnce(
                    idName, idValue, season, episode, durationMs,
                    recognizeOpening, recognizeEnding,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.i("echo-skip-lookup introdb $idName failed msg=${e.message}")
                null
            }
            if (segments != null) {
                anySuccess = true
                if (segments.isNotEmpty()) return segments
            }
        }
        return if (anySuccess) emptyList() else null
    }

    private suspend fun fetchIntroDbOnce(
        idName: String,
        idValue: String,
        season: Int?,
        episode: Int?,
        durationMs: Long,
        recognizeOpening: Boolean,
        recognizeEnding: Boolean,
    ): List<PlaySkipSegment>? {
        val response = RatingHttp.getRaw(INTRO_DB_URL) {
            params(idName, idValue)
            if (season != null) params("season", season.toString())
            if (episode != null) params("episode", episode.toString())
            if (durationMs > 0L) params("duration_ms", durationMs.toString())
        }
        if (response.code !in 200..299) {
            AppLog.i("echo-skip-lookup introdb http code=${response.code}")
            // 404 是「该 id 无数据」算确认无段；其余（限流/服务器错）算失败不落盘
            return if (response.code == 404) emptyList() else null
        }
        val root = JSONObject(String(response.body, Charsets.UTF_8))
        val result = mutableListOf<PlaySkipSegment>()
        if (recognizeOpening) {
            // 片头 + 前情提要（recap）都算开头段：TheIntroDB 有 recap 时一并跳，
            // 两段重叠/相邻时合并成一段，避免胶囊弹两次
            val opening = listOf("intro", "recap").mapNotNull { key ->
                pickSegment(root.optJSONArray(key), durationMs) { _, end ->
                    end in 1..OPENING_MAX_END_MS
                }
            }
            if (opening.isNotEmpty()) {
                result.add(
                    PlaySkipSegment(
                        PlaySkipSegment.TYPE_OPENING,
                        opening.minOf { it.first },
                        opening.maxOf { it.second },
                    )
                )
            }
        }
        if (recognizeEnding) {
            pickSegment(root.optJSONArray("credits"), durationMs) { start, end ->
                (durationMs <= 0L || start >= durationMs / 2) &&
                    end - start in 1..ENDING_MAX_LEN_MS
            }?.let { (start, end) ->
                result.add(PlaySkipSegment(PlaySkipSegment.TYPE_ENDING, start, end))
            }
        }
        return result.sortedBy { it.startMs }
    }

    /**
     * 候选段逐条过滤，取第一条通过合理性检查的（此前只看第一条，
     * 被过滤掉就不看第二条）。start_ms null=0，end_ms null=片长
     * （未知时用极大值，seek 前夹到片长）。
     */
    private fun pickSegment(
        array: JSONArray?,
        durationMs: Long,
        accept: (start: Long, end: Long) -> Boolean,
    ): Pair<Long, Long>? {
        if (array == null) return null
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val start = if (obj.isNull("start_ms")) 0L else obj.optLong("start_ms", -1L)
            val end = if (obj.isNull("end_ms")) {
                if (durationMs > 0L) durationMs else Long.MAX_VALUE / 4
            } else {
                obj.optLong("end_ms", -1L)
            }
            if (start >= 0L && end > start && accept(start, end)) return start to end
        }
        return null
    }

    // ---------- TVmaze 剧名补充匹配 ----------

    // 按剧名缓存搜索命中的 show 与全集列表（内存 6 小时、LRU 上限）：
    // 连看十集此前每集重发搜索+可能拉全集列表，现在同剧只查一次。
    private const val TVMAZE_CACHE_TTL_MS = 6L * 60 * 60 * 1000
    private const val TVMAZE_CACHE_MAX = 32
    private val tvMazeShowCache =
        object : LinkedHashMap<String, Pair<String?, Long>>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, Pair<String?, Long>>?,
            ): Boolean = size > TVMAZE_CACHE_MAX
        }
    private val tvMazeEpisodesCache =
        object : LinkedHashMap<Int, Pair<String, Long>>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<Int, Pair<String, Long>>?,
            ): Boolean = size > TVMAZE_CACHE_MAX
        }

    private suspend fun tvMazeMatch(
        query: Query,
        name: String,
        knownSeason: Int?,
        knownEpisode: Int?,
    ): TvMazeMatch? {
        val queries = listOfNotNull(
            query.enName?.trim()?.takeIf { it.isNotEmpty() },
            name,
        ).distinct()
        val showCacheKey = queries.joinToString("|") { normalize(it) } + "_" + query.year
        synchronized(tvMazeShowCache) {
            tvMazeShowCache[showCacheKey]
                ?.takeIf { System.currentTimeMillis() - it.second < TVMAZE_CACHE_TTL_MS }
        }?.let { cached ->
            val cachedShow = cached.first?.let { runCatching { JSONObject(it) }.getOrNull() }
            return tvMazeMatchFromShow(query, cachedShow, knownSeason, knownEpisode)
        }
        var bestShow: JSONObject? = null
        var bestScore = Double.NEGATIVE_INFINITY
        var anySearchSuccess = false
        for (q in queries) {
            val response = RatingHttp.getRaw(TVMAZE_SEARCH_URL) { params("q", q) }
            if (response.code !in 200..299) continue
            anySearchSuccess = true
            val array = JSONArray(String(response.body, Charsets.UTF_8))
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val show = item.optJSONObject("show") ?: continue
                val showName = show.optString("name")
                var score = item.optDouble("score", 0.0)
                if (normalize(showName) == normalize(q)) score += 10.0
                else if (normalize(showName).contains(normalize(q)) ||
                    normalize(q).contains(normalize(showName))
                ) score += 3.0
                else continue // 名字对不上宁可不用，避免串剧
                val premieredYear = show.optString("premiered").take(4).toIntOrNull()
                if (query.year > 0 && premieredYear != null) {
                    if (kotlin.math.abs(premieredYear - query.year) <= 1) score += 2.0 else score -= 2.0
                }
                if (score > bestScore) {
                    bestScore = score
                    bestShow = show
                }
            }
            if (bestShow != null) break
        }
        // 搜索成功才缓存（含查无此剧的负结果）；全失败不缓存，下集重试
        if (anySearchSuccess) {
            synchronized(tvMazeShowCache) {
                tvMazeShowCache[showCacheKey] =
                    bestShow?.toString() to System.currentTimeMillis()
            }
        }
        return tvMazeMatchFromShow(query, bestShow, knownSeason, knownEpisode)
    }

    private suspend fun tvMazeMatchFromShow(
        query: Query,
        bestShow: JSONObject?,
        knownSeason: Int?,
        knownEpisode: Int?,
    ): TvMazeMatch? {
        val show = bestShow ?: return null
        val externals = show.optJSONObject("externals")
        val tvdbId = externals?.optInt("thetvdb", 0)?.takeIf { it > 0 }
        val imdbId = externals?.optString("imdb")?.takeIf { it.startsWith("tt") }
        var season = knownSeason
        var episode = knownEpisode
        val episodeName = query.episodeName?.trim().orEmpty()
        val needEpisodes = (season == null || episode == null) &&
            (episodeName.isNotEmpty() || episode != null)
        val showId = show.optInt("id", 0)
        if (needEpisodes && showId > 0) {
            val cachedEpisodes = synchronized(tvMazeEpisodesCache) {
                tvMazeEpisodesCache[showId]
                    ?.takeIf { System.currentTimeMillis() - it.second < TVMAZE_CACHE_TTL_MS }
                    ?.first
            }
            val episodesRaw = cachedEpisodes ?: run {
                val response = RatingHttp.getRaw("https://api.tvmaze.com/shows/$showId/episodes")
                if (response.code in 200..299) {
                    String(response.body, Charsets.UTF_8).also { raw ->
                        synchronized(tvMazeEpisodesCache) {
                            tvMazeEpisodesCache[showId] = raw to System.currentTimeMillis()
                        }
                    }
                } else {
                    null
                }
            }
            if (episodesRaw != null) {
                val episodes = JSONArray(episodesRaw)
                // 集名对上直接拿季集；只有集号时看该集号是否只出现在同一季。
                var seasonsForEpisode = mutableSetOf<Int>()
                for (i in 0 until episodes.length()) {
                    val ep = episodes.optJSONObject(i) ?: continue
                    val epSeason = ep.optInt("season", 0).takeIf { it > 0 } ?: continue
                    val epNumber = ep.optInt("number", 0).takeIf { it > 0 } ?: continue
                    if (episodeName.isNotEmpty() &&
                        normalize(ep.optString("name")) == normalize(episodeName)
                    ) {
                        season = epSeason
                        episode = epNumber
                        seasonsForEpisode.clear()
                        break
                    }
                    if (episode != null && epNumber == episode) seasonsForEpisode.add(epSeason)
                }
                if (season == null && seasonsForEpisode.size == 1) {
                    season = seasonsForEpisode.first()
                }
            }
        }
        AppLog.i("echo-skip-lookup tvmaze show=${show.optString("name")} tvdb=$tvdbId s=$season e=$episode")
        return TvMazeMatch(tvdbId, imdbId, season, episode)
    }

    // ---------- 季集解析 ----------

    /** 从集名解析 (季, 集)：S01E02 / 第3集 / 第十二话 / EP5 / 纯数字。 */
    internal fun parseSeasonEpisode(episodeName: String?): Pair<Int?, Int?> {
        val text = episodeName?.trim().orEmpty()
        if (text.isEmpty()) return null to null
        Regex("""(?i)S(\d{1,2})\s*E(\d{1,4})""").find(text)?.let {
            return it.groupValues[1].toIntOrNull() to it.groupValues[2].toIntOrNull()
        }
        var episode: Int? = null
        Regex("""第\s*([0-9]+|[一二三四五六七八九十百]+)\s*[集话回]""").find(text)?.let {
            episode = numberToken(it.groupValues[1])
        }
        if (episode == null) {
            Regex("""(?i)(?:EP|E)\s*\.?\s*(\d{1,4})""").find(text)?.let {
                episode = it.groupValues[1].toIntOrNull()
            }
        }
        if (episode == null && text.all { it.isDigit() }) {
            episode = text.toIntOrNull()
        }
        return TmdbApi.parseSeasonHint(text) to episode
    }

    private fun numberToken(token: String): Int? =
        token.toIntOrNull() ?: TmdbApi.cnNumberToInt(token)

    private fun normalize(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() }

    // ---------- 缓存 ----------

    private fun readCache(key: String): List<PlaySkipSegment>? {
        val raw = KV.get<String>(key) ?: return null
        return try {
            val obj = JSONObject(raw)
            val at = obj.optLong("at", 0L)
            val array = obj.optJSONArray("segments") ?: JSONArray()
            val segments = mutableListOf<PlaySkipSegment>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val type = item.optString("type")
                val start = item.optLong("start", -1L)
                val end = item.optLong("end", -1L)
                if ((type == PlaySkipSegment.TYPE_OPENING ||
                        type == PlaySkipSegment.TYPE_ENDING) && start >= 0L && end > start
                ) {
                    segments.add(PlaySkipSegment(type, start, end))
                }
            }
            val ttl = if (segments.isEmpty()) CACHE_MISS_MS else CACHE_HIT_MS
            if (System.currentTimeMillis() - at > ttl) null else segments
        } catch (e: Exception) {
            null
        }
    }

    private fun storeCache(key: String, segments: List<PlaySkipSegment>) {
        try {
            val array = JSONArray()
            for (segment in segments) {
                array.put(
                    JSONObject()
                        .put("type", segment.type)
                        .put("start", segment.startMs)
                        .put("end", segment.endMs)
                )
            }
            KV.put(
                key,
                JSONObject()
                    .put("at", System.currentTimeMillis())
                    .put("segments", array)
                    .toString()
            )
        } catch (e: Exception) {
            AppLog.i("echo-skip-lookup cache store failed msg=${e.message}")
        }
    }
}
