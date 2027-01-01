package com.github.avbox.osc.api

import android.text.TextUtils

import androidx.collection.ArrayMap

import com.github.catvod.crawler.js.Trans
import com.github.catvod.net.OkHttp
import com.github.avbox.osc.R
import com.github.avbox.osc.base.App
import com.github.avbox.osc.bean.DanmuSearchResult
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.util.DanmuSettingsState
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.util.RegexUtils

import org.json.JSONArray
import org.json.JSONObject

import java.io.IOException
import java.net.URLEncoder
import java.util.ArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response

enum class DanmuMatchState { IDLE, SEARCHING, MATCHED, NOT_FOUND, OFF }

data class DanmuMatchStatus(
    val state: DanmuMatchState = DanmuMatchState.IDLE,
    val showTitle: String = "",
    val animeTitle: String = "",
    val episodeTitle: String = "",
)

class DanmakuApi {

    class DanmakuException(message: String) : Exception(message)

    private class EpisodeList(@JvmField val episodes: JSONArray?, @JvmField val isMovie: Boolean)

    private class EpisodeMatch(@JvmField val id: String, @JvmField val title: String, @JvmField val number: Int)

    private class MatchResult(val xml: String, val animeTitle: String, val episodeTitle: String)

    private class AnimeCandidate(
        val animeId: String,
        val animeTitle: String,
        val episodes: JSONArray?,
        val isMovie: Boolean,
        val score: Int,
    )

    companion object {

        private fun str(resId: Int, vararg args: Any?): String {
            val app = App.getInstance()
            return if (app == null) "" else LanguageManager.localized(app).getString(resId, *args)
        }

        private val TAG = DanmakuApi::class.java.simpleName
        // 内置默认弹幕 API（LogVar，弹弹play 兼容）：base 含 /steven，后面拼 /api/v2/...
        private const val BUILTIN_API = "https://logvardm.278612356.xyz/steven"
        // 内置备用弹幕源（自家 Worker，弹弹play 兼容，实测可搜）；自定义源在设置里填，优先用自定义
        private const val BUILTIN_API_BACKUP = "https://danmu-api.695523598.workers.dev"
        private val BUILTIN_TIMEOUT = TimeUnit.SECONDS.toMillis(20)
        private const val BUILTIN_MAX_RETRY = 2
        private val searchSeq = AtomicInteger()
        private val bangumiCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()

        private val _matchStatus = MutableStateFlow(DanmuMatchStatus())

        /** 自动匹配状态，弹幕面板来源页显示用 */
        val matchStatus: StateFlow<DanmuMatchStatus> = _matchStatus.asStateFlow()

        private fun setStatus(state: DanmuMatchState, show: String = "", anime: String = "", episode: String = "") {
            _matchStatus.value = DanmuMatchStatus(state, show, anime, episode)
        }

        @JvmStatic
        fun markLocalMatched() {
            setStatus(DanmuMatchState.MATCHED, anime = str(R.string.danmu_match_status_local))
        }

        @JvmStatic
        fun canSearch(sourceBean: SourceBean?): Boolean {
            if (sourceBean != null && !sourceBean.isDanmakuEnabled()) return false
            val config = DanmuSettingsState.config
            return config.open && config.autoMatch && !TextUtils.isEmpty(getApiUrl())
        }

        @JvmStatic
        fun isUseDefault(): Boolean {
            return KV.get(KVKeys.DANMU_API_USE_DEFAULT, false)
        }

        /** 两个内置弹幕源的优先顺序：0=源一(LogVar)优先，1=源二(备用)优先，用户在设置里选。 */
        @JvmStatic
        fun sourcePriority(): Int = KV.get(KVKeys.DANMU_SOURCE_PRIORITY, 0)

        @JvmStatic
        fun setSourcePriority(priority: Int) {
            KV.put(KVKeys.DANMU_SOURCE_PRIORITY, if (priority == 1) 1 else 0)
        }

        private fun builtinOrder(): List<String> =
            if (sourcePriority() == 1) listOf(BUILTIN_API_BACKUP, BUILTIN_API)
            else listOf(BUILTIN_API, BUILTIN_API_BACKUP)

        /**
         * 开播自动匹配：片名清理后多关键词重试、按集号选集、匹配打分选最像的，
         * 手动选过的番剧 id 记住下次直接用。force=true 为手动重新匹配（忽略自动开关与记忆）。
         * 总开关关时不发任何请求；失败静默返回 null，只更新来源页状态。
         */
        @JvmStatic
        suspend fun search(
            name: String?,
            episode: String?,
            altName: String = "",
            force: Boolean = false,
        ): String? {
            val config = DanmuSettingsState.config
            if (!config.open) {
                setStatus(DanmuMatchState.OFF, show = name ?: "")
                return null
            }
            if (!force && !config.autoMatch) return null
            val apiUrl = getApiUrl()
            if (TextUtils.isEmpty(apiUrl)) return null
            val seq = nextSearch()
            setStatus(DanmuMatchState.SEARCHING, show = name ?: "")
            // 依次试：自定义源（填了才有）→ 两个内置源（按用户选的优先顺序）。
            // 一个源失败不提示、静默换下一个；全部失败或成功都只由调用方提示一次。
            val candidates = (listOf(apiUrl) + builtinOrder()).distinct()
            var result: MatchResult? = null
            for (candidate in candidates) {
                if (result != null && result.xml.isNotEmpty()) break
                result = try {
                    withContext(Dispatchers.IO) {
                        if (!hasPlaceholder(candidate) && !isDanmakuSearchApi(candidate)) {
                            searchBuiltin(candidate, name, episode, altName, seq, force)
                        } else {
                            searchRemote(candidate, name, episode, seq)?.let {
                                MatchResult(it, cleanTitle(name ?: ""), episode ?: "")
                            }
                        }
                    } ?: result
                } catch (e: CancellationException) {
                    throw e
                } catch (th: Throwable) {
                    ensureCurrent(seq)
                    AppLog.e("echo-danmaku source failed, try next: " + th.message)
                    result
                }
            }
            val result2 = result
            if (result2 != null && result2.xml.isNotEmpty()) {
                setStatus(DanmuMatchState.MATCHED, name ?: "", result2.animeTitle, result2.episodeTitle)
                return result2.xml
            }
            setStatus(DanmuMatchState.NOT_FOUND, show = name ?: "")
            return null
        }

        /** 手动在搜弹幕列表里选过后记住番剧 id，下次同剧自动用、换集自动切对应集。 */
        @JvmStatic
        fun rememberManualChoice(showTitle: String?, result: DanmuSearchResult?) {
            if (result == null) return
            if (result.animeId.isNotEmpty()) {
                rememberChoice(showTitle ?: "", result.animeId, result.animeTitle)
            }
            setStatus(
                DanmuMatchState.MATCHED,
                showTitle ?: "",
                result.animeTitle.ifEmpty { result.name },
                "",
            )
        }

        @JvmStatic
        suspend fun searchList(name: String?, episode: String?): List<DanmuSearchResult> {
            val seq = nextSearch()
            return withContext(Dispatchers.IO) {
                val apiUrl = getApiUrl()
                if (TextUtils.isEmpty(apiUrl)) throw DanmakuException(str(R.string.danmu_search_api_empty))
                // 一个源失败不提示、静默换下一个（自定义→两个内置按优先顺序），全失败才抛给界面提示一次
                var lastError: Throwable? = null
                for (candidate in (listOf(apiUrl) + builtinOrder()).distinct()) {
                    try {
                        val list = if (!hasPlaceholder(candidate) && !isDanmakuSearchApi(candidate)) {
                            searchBuiltinList(candidate, name, seq)
                        } else {
                            parseSearchList(requestText(newCall(candidate, name, episode), seq, true))
                        }
                        if (list.isNotEmpty()) return@withContext list
                    } catch (e: CancellationException) {
                        throw e
                    } catch (th: Throwable) {
                        ensureCurrent(seq)
                        lastError = th
                        AppLog.e("echo-danmaku search list source failed, try next: " + th.message)
                    }
                }
                if (lastError != null) throw DanmakuException(errorMessage(lastError))
                emptyList()
            }
        }

        @JvmStatic
        suspend fun loadSearchResult(result: DanmuSearchResult?): String {
            val seq = nextSearch()
            if (result == null || TextUtils.isEmpty(result.url)) throw DanmakuException(str(R.string.danmu_url_empty))
            if (!result.isBuiltIn) return result.url
            return withContext(Dispatchers.IO) {
                val body = try {
                    requestText(OkHttp.newCall(OkHttp.client(BUILTIN_TIMEOUT), result.url, TAG), seq, true)
                } catch (e: CancellationException) {
                    throw e
                } catch (th: Throwable) {
                    ensureCurrent(seq)
                    throw DanmakuException(errorMessage(th))
                }
                val danmu = try {
                    commentJsonToXml(body)
                } catch (th: Throwable) {
                    ensureCurrent(seq)
                    throw DanmakuException(errorMessage(th))
                }
                if (TextUtils.isEmpty(danmu)) throw DanmakuException(str(R.string.danmu_content_empty))
                danmu
            }
        }

        private suspend fun searchRemote(apiUrl: String, name: String?, episode: String?, seq: Int): String? {
            val call = newCall(apiUrl, name, episode)
            val body = try {
                requestText(call, seq)
            } catch (e: IOException) {
                ensureCurrent(seq)
                AppLog.e("echo-danmaku search error: " + e.message)
                return null
            }
            return try {
                parseUrl(body).ifEmpty { null }
            } catch (th: Throwable) {
                ensureCurrent(seq)
                AppLog.e("echo-danmaku search parse error: " + th.message)
                null
            }
        }

        @JvmStatic
        fun cancel() {
            searchSeq.incrementAndGet()
            OkHttp.cancel(TAG)
        }

        private suspend fun searchBuiltinList(apiUrl: String, name: String?, seq: Int): List<DanmuSearchResult> {
            val baseUrl = normalizeBaseUrl(apiUrl)
            val season = parseSeason(name ?: "")
            for (keyword in titleVariants(name ?: "", "")) {
                val searchUrl = baseUrl + "/api/v2/search/episodes?anime=" + encode(keyword)
                val list = parseBuiltinSearchList(builtinSearchText(searchUrl, seq), baseUrl)
                    .sortedByDescending { scoreTitle(keyword, it.animeTitle, season) }
                if (list.isNotEmpty()) return list
            }
            // 换另一个内置源由 searchList 按优先顺序循环处理，这里不递归避免重复试
            return emptyList()
        }

        private suspend fun searchBuiltin(
            apiUrl: String,
            name: String?,
            episode: String?,
            altName: String,
            seq: Int,
            force: Boolean,
        ): MatchResult? {
            val baseUrl = normalizeBaseUrl(apiUrl)
            val rawName = Trans.t2s(name ?: "") ?: ""
            val simpleEpisode = Trans.t2s(episode ?: "") ?: ""
            val season = parseSeason(rawName).takeIf { it > 0 } ?: parseSeason(simpleEpisode)
            val episodeNumber = parseEpisodeNumber(simpleEpisode)

            // 记住的选择优先：直接按番剧 id 拉集列表选对应集，换集自动切
            if (!force) {
                val remembered = loadRemembered(rawName, season)
                if (remembered != null) {
                    val hit = loadBuiltinBangumi(baseUrl, remembered.first, remembered.second, simpleEpisode, seq)
                    if (hit != null) return hit
                    AppLog.i("echo-danmaku remembered anime missed, fall back to search")
                }
            }

            // 多关键词重试：清理名 → 去季号 → 主名 → 英文别名
            for (keyword in titleVariants(rawName, altName)) {
                val hit = searchBuiltinByKeyword(baseUrl, keyword, simpleEpisode, episodeNumber, season, seq)
                if (hit != null) {
                    if (hit.animeId.isNotEmpty() && hit.score >= 70) rememberChoice(rawName, hit.animeId, hit.animeTitle)
                    return hit.result
                }
            }
            // 兜底：search/anime 按打分选番剧再拉集列表
            for (keyword in titleVariants(rawName, altName)) {
                val hit = searchBuiltinAnime(baseUrl, keyword, simpleEpisode, season, seq)
                if (hit != null) {
                    if (hit.animeId.isNotEmpty() && hit.score >= 70) rememberChoice(rawName, hit.animeId, hit.animeTitle)
                    return hit.result
                }
            }
            AppLog.i("echo-danmaku builtin not matched, title: " + safeLog(rawName) + ", episode: " + safeLog(simpleEpisode))
            return null
        }

        private class KeywordHit(val result: MatchResult, val animeId: String, val animeTitle: String, val score: Int = 100)

        private suspend fun searchBuiltinByKeyword(
            baseUrl: String,
            keyword: String,
            episode: String,
            episodeNumber: Int,
            season: Int,
            seq: Int,
        ): KeywordHit? {
            val searchUrl = baseUrl + "/api/v2/search/episodes?anime=" + encode(keyword) +
                    (if (episodeNumber > 0) "&episode=" + episodeNumber else "")
            val body = try {
                builtinSearchText(searchUrl, seq)
            } catch (e: IOException) {
                AppLog.e("echo-danmaku builtin search error: " + e.message)
                return null
            }
            val candidates = try {
                parseAnimeCandidates(body, keyword, season)
            } catch (th: Throwable) {
                AppLog.e("echo-danmaku builtin episode parse error: " + th.message)
                return null
            }
            // 按匹配分从高到低试前 3 部，集号对不上就换下一部，不再只认第一个结果
            for (candidate in candidates.take(5)) {
                val episodes = candidate.episodes ?: continue
                val match = findEpisodeInList(episodes, candidate.isMovie, episode, episodeNumber)
                    ?: continue
                val xml = loadBuiltinComment(baseUrl, candidate.animeTitle, episode, match, seq)
                    ?: continue
                return KeywordHit(MatchResult(xml, candidate.animeTitle, match.title), candidate.animeId, candidate.animeTitle, candidate.score)
            }
            return null
        }

        private suspend fun builtinSearchText(url: String, seq: Int): String {
            var attempt = 0
            while (true) {
                try {
                    return requestText(OkHttp.newCall(OkHttp.client(BUILTIN_TIMEOUT), url, TAG), seq)
                } catch (e: IOException) {
                    ensureCurrent(seq)
                    if (attempt >= BUILTIN_MAX_RETRY) throw e
                    AppLog.e("echo-danmaku builtin search error: " + e.message + ", retry later")
                    delay(1500L * (attempt + 1))
                    attempt += 1
                }
            }
        }

        private suspend fun searchBuiltinAnime(
            baseUrl: String,
            keyword: String,
            episode: String,
            season: Int,
            seq: Int,
        ): KeywordHit? {
            val searchUrl = baseUrl + "/api/v2/search/anime?keyword=" + encode(keyword)
            val body = try {
                builtinSearchText(searchUrl, seq)
            } catch (e: IOException) {
                AppLog.e("echo-danmaku builtin anime error: " + e.message)
                return null
            }
            val candidates = try {
                parseAnimeCandidates(body, keyword, season)
            } catch (th: Throwable) {
                AppLog.e("echo-danmaku builtin anime parse error: " + th.message)
                return null
            }
            for (candidate in candidates.take(5)) {
                if (candidate.animeId.isEmpty()) continue
                val hit = loadBuiltinBangumi(baseUrl, candidate.animeId, candidate.animeTitle, episode, seq)
                    ?: continue
                return KeywordHit(hit, candidate.animeId, candidate.animeTitle, candidate.score)
            }
            return null
        }

        private suspend fun loadBuiltinBangumi(
            baseUrl: String,
            animeId: String,
            animeTitle: String,
            episode: String,
            seq: Int,
        ): MatchResult? {
            val bangumiUrl = baseUrl + "/api/v2/bangumi/" + animeId
            val cached = bangumiCache[bangumiUrl]
            val body = if (cached != null && System.currentTimeMillis() - cached.first < 600_000L) cached.second
            else try {
                builtinSearchText(bangumiUrl, seq).also {
                    if (bangumiCache.size > 50) bangumiCache.clear()
                    bangumiCache[bangumiUrl] = System.currentTimeMillis() to it
                }
            } catch (e: IOException) {
                AppLog.e("echo-danmaku builtin bangumi error: " + e.message)
                cached?.second ?: return null
            }
            val episodeMatch = try {
                findEpisode(body, episode)
            } catch (th: Throwable) {
                AppLog.e("echo-danmaku builtin bangumi parse error: " + th.message)
                return null
            }
            if (episodeMatch == null || TextUtils.isEmpty(episodeMatch.id)) return null
            val title = animeTitle.ifEmpty { bangumiTitle(body) }
            val xml = loadBuiltinComment(baseUrl, title, episode, episodeMatch, seq) ?: return null
            return MatchResult(xml, title, episodeMatch.title)
        }

        private fun bangumiTitle(body: String): String {
            return try {
                val obj = JSONObject(body)
                val bangumi = obj.optJSONObject("bangumi") ?: obj
                firstString(bangumi, "animeTitle", "title", "name")
            } catch (th: Throwable) {
                ""
            }
        }

        private suspend fun loadBuiltinComment(baseUrl: String, title: String, episode: String, episodeMatch: EpisodeMatch, seq: Int): String? {
            val commentUrl = baseUrl + "/api/v2/comment/" + episodeMatch.id + "?format=json"
            AppLog.i("echo-danmaku builtin load title: " + safeLog(title) +
                    ", request episode: " + safeLog(episode) +
                    ", matched episode: " + safeLog(episodeMatch.title) +
                    ", matched number: " + episodeMatch.number +
                    ", episodeId: " + episodeMatch.id)
            val body = try {
                builtinSearchText(commentUrl, seq)
            } catch (e: IOException) {
                AppLog.e("echo-danmaku builtin comment error: " + e.message)
                return null
            }
            val xml = try {
                commentJsonToXml(body)
            } catch (th: Throwable) {
                AppLog.e("echo-danmaku builtin comment parse error: " + th.message)
                return null
            }
            return xml.ifEmpty { null }
        }

        // ---- 片名清理 / 季号集号解析 / 匹配打分 ----

        private val TITLE_SUFFIX = Regex(
            "(国语版?|粤语版?|中字|双字|无字|高清|超清|蓝光|抢先版?|HDTC|TC版|TS版|枪版|完整版|未删减版?|导演剪辑版|修复版|重制版|加长版|IMAX版?|国语中字|中英双字|4K|2160P|1080P|720P|HDR|杜比视界?|全集|完结版?|更新至.*|第[0-9一二三四五六七八九十百]+[集话話期回].*)$",
            RegexOption.IGNORE_CASE,
        )

        /** 清理源站片名后缀：国语/4K/蓝光/全集/更新至X集等，括号里的画质语言标签、年份。 */
        fun cleanTitle(raw: String): String {
            var title = (Trans.t2s(raw) ?: raw).trim()
            title = title.replace(Regex("""[\[【(（][^\]】)）]*[\]】)）]""")) { m ->
                val inner = m.value
                if (Regex("""国语|粤语|中字|双字|高清|蓝光|4K|1080|720|HDR|19\d\d|20\d\d""", RegexOption.IGNORE_CASE)
                        .containsMatchIn(inner)
                ) "" else inner
            }
            var previous: String
            do {
                previous = title
                title = title.trim().trim('-', '—', '·', ':', '：', ' ', '　')
                title = TITLE_SUFFIX.replace(title, "")
            } while (title != previous)
            return title.trim().trim('-', '—', '·', ':', '：', ' ', '　')
        }

        private fun stripSeason(title: String): String {
            return title
                .replace(Regex("第[0-9一二三四五六七八九十]+季"), "")
                .replace(Regex("第[0-9一二三四五六七八九十]+部分"), "")
                .replace(Regex("""(?i)season\s*\d+"""), "")
                .replace(Regex("""(?i)\bS\d{1,2}\b"""), "")
                .trim().trim('-', '—', '·', ':', '：', ' ', '　')
        }

        /** 搜索关键词变体：清理名 → 去季号 → 冒号/横线前主名 → 英文别名，去重保序。 */
        private fun titleVariants(rawName: String, altName: String): List<String> {
            val cleaned = cleanTitle(rawName)
            val variants = LinkedHashSet<String>()
            if (cleaned.isNotEmpty()) variants.add(cleaned)
            val noSeason = stripSeason(cleaned)
            if (noSeason.isNotEmpty()) variants.add(noSeason)
            val main = noSeason.split(Regex("""[:：\-—·]""")).firstOrNull()?.trim().orEmpty()
            if (main.length >= 2) variants.add(main)
            val alt = cleanTitle(altName)
            if (alt.isNotEmpty()) variants.add(alt)
            if (variants.isEmpty() && rawName.isNotBlank()) variants.add(rawName.trim())
            return variants.toList()
        }

        private fun chineseNumber(text: String): Int {
            val digits = mapOf(
                '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5,
                '六' to 6, '七' to 7, '八' to 8, '九' to 9,
            )
            var result = 0
            var current = 0
            for (ch in text) {
                when {
                    digits.containsKey(ch) -> current = digits[ch]!!
                    ch == '十' -> {
                        result += (if (current == 0) 1 else current) * 10
                        current = 0
                    }
                    ch == '百' -> {
                        result += (if (current == 0) 1 else current) * 100
                        current = 0
                    }
                    else -> return -1
                }
            }
            return result + current
        }

        private fun numberToken(token: String): Int {
            return token.toIntOrNull() ?: chineseNumber(token)
        }

        fun parseSeason(text: String?): Int {
            if (text.isNullOrEmpty()) return 0
            Regex("第([0-9一二三四五六七八九十]+)季").find(text)?.let {
                return numberToken(it.groupValues[1]).coerceAtLeast(0)
            }
            Regex("""(?i)season\s*(\d+)""").find(text)?.let { return it.groupValues[1].toInt() }
            Regex("""(?i)\bS(\d{1,2})E\d+""").find(text)?.let { return it.groupValues[1].toInt() }
            return 0
        }

        /**
         * 集号解析：只认 第X集/话/期、EPx、SxEx、纯数字、X集。
         * 旧版把所有数字拼一起（2024第3集→20243），是匹配不到的主因之一。
         */
        fun parseEpisodeNumber(text: String?): Int {
            if (text.isNullOrBlank()) return -1
            val value = text.trim()
            Regex("""(?i)\bS\d{1,2}E(\d{1,4})""").find(value)?.let { return it.groupValues[1].toInt() }
            Regex("第([0-9一二三四五六七八九十百]+)[集话話期回]").find(value)?.let {
                return numberToken(it.groupValues[1])
            }
            Regex("""(?i)\bEP?\s*(\d{1,4})\b""").find(value)?.let { return it.groupValues[1].toInt() }
            Regex("""^(\d{1,4})$""").find(value)?.let { return it.groupValues[1].toInt() }
            Regex("""(\d{1,4})\s*[集话話期]""").find(value)?.let { return it.groupValues[1].toInt() }
            return -1
        }

        private fun normalizeForMatch(text: String): String {
            return stripSeason(cleanTitle(text)).lowercase()
                .replace(Regex("""[\s\p{Punct}·：:—\-_]"""), "")
        }

        /** 标题匹配分：完全相等 100、包含 70~95、二元组相似度，季号对上加分、对不上扣分。 */
        private fun scoreTitle(query: String, animeTitle: String, season: Int): Int {
            if (animeTitle.isEmpty()) return 0
            val q = normalizeForMatch(query)
            val a = normalizeForMatch(animeTitle)
            if (q.isEmpty() || a.isEmpty()) return 0
            var score = when {
                q == a -> 100
                a.contains(q) || q.contains(a) ->
                    70 + (25 * minOf(q.length, a.length) / maxOf(q.length, a.length))
                else -> (bigramSimilarity(q, a) * 70).toInt()
            }
            for (bad in listOf("特典", "花絮", "预告", "番外", "剧场版", "电影版")) {
                if (animeTitle.contains(bad) && !query.contains(bad)) score -= 35
            }
            val animeSeason = parseSeason(animeTitle)
            if (season > 0 && animeSeason > 0) {
                score += if (season == animeSeason) 15 else -25
            }
            return score
        }

        private fun bigramSimilarity(a: String, b: String): Double {
            if (a.length < 2 || b.length < 2) return if (a == b) 1.0 else 0.0
            val aGrams = (0 until a.length - 1).map { a.substring(it, it + 2) }.toSet()
            val bGrams = (0 until b.length - 1).map { b.substring(it, it + 2) }.toSet()
            val common = aGrams.intersect(bGrams).size
            return 2.0 * common / (aGrams.size + bGrams.size)
        }

        /** 解析搜索结果里的全部番剧候选并按匹配分排序（阈值 40 防串片）。 */
        private fun parseAnimeCandidates(body: String, keyword: String, season: Int): List<AnimeCandidate> {
            val obj = JSONObject(body)
            val candidates = ArrayList<AnimeCandidate>()
            fun addCandidate(item: JSONObject) {
                val title = firstString(item, "animeTitle", "title", "name")
                val id = firstString(item, "animeId", "id")
                val score = scoreTitle(keyword, title, season)
                if (score < 40) return // 阈值严格执行：分太低宁可没弹幕，不串片
                candidates.add(
                    AnimeCandidate(id, title, item.optJSONArray("episodes"), isMovieType(item), score),
                )
            }
            var animes = obj.optJSONArray("animes")
            if (animes == null) animes = obj.optJSONArray("anime")
            if (animes == null) animes = obj.optJSONArray("data")
            if (animes != null) {
                for (i in 0 until animes.length()) {
                    animes.optJSONObject(i)?.let { addCandidate(it) }
                }
            }
            val bangumi = obj.optJSONObject("bangumi")
            if (bangumi != null) addCandidate(bangumi)
            if (candidates.isEmpty() && obj.optJSONArray("episodes") != null) {
                candidates.add(
                    AnimeCandidate(
                        firstString(obj, "animeId", "id"),
                        firstString(obj, "animeTitle", "title", "name"),
                        obj.optJSONArray("episodes"),
                        isMovieType(obj),
                        50,
                    ),
                )
            }
            return candidates.sortedByDescending { it.score }
        }

        // ---- 记住选择（番剧 id） ----

        private fun memoryKey(rawName: String, season: Int): String {
            return normalizeForMatch(rawName) + "|s" + season
        }

        private fun loadMemory(): JSONObject {
            return try {
                JSONObject(KV.get(KVKeys.DANMU_MATCH_MEMORY, "{}"))
            } catch (th: Throwable) {
                JSONObject()
            }
        }

        private fun loadRemembered(rawName: String, season: Int): Pair<String, String>? {
            val entry = loadMemory().optJSONObject(memoryKey(rawName, season)) ?: return null
            val animeId = entry.optString("animeId", "")
            if (animeId.isEmpty()) return null
            return animeId to entry.optString("animeTitle", "")
        }

        private fun rememberChoice(rawName: String, animeId: String, animeTitle: String) {
            if (rawName.isBlank() || animeId.isEmpty()) return
            try {
                val memory = loadMemory()
                val season = parseSeason(rawName)
                memory.put(
                    memoryKey(rawName, season),
                    JSONObject()
                        .put("animeId", animeId)
                        .put("animeTitle", animeTitle)
                        .put("ts", System.currentTimeMillis()),
                )
                // 上限 200 部，超了删最旧的
                while (memory.length() > 200) {
                    var oldestKey: String? = null
                    var oldestTs = Long.MAX_VALUE
                    val keys = memory.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val ts = memory.optJSONObject(key)?.optLong("ts", 0L) ?: 0L
                        if (ts < oldestTs) {
                            oldestTs = ts
                            oldestKey = key
                        }
                    }
                    if (oldestKey == null) break
                    memory.remove(oldestKey)
                }
                KV.put(KVKeys.DANMU_MATCH_MEMORY, memory.toString())
            } catch (th: Throwable) {
                AppLog.e("echo-danmaku remember choice failed: " + th.message)
            }
        }

        private fun nextSearch(): Int {
            val seq = searchSeq.incrementAndGet()
            OkHttp.cancel(TAG)
            return seq
        }

        private fun ensureCurrent(seq: Int) {
            if (seq != searchSeq.get()) throw CancellationException("danmaku search superseded")
        }

        private suspend fun requestText(call: Call, seq: Int, checkStatus: Boolean = false): String {
            val response = awaitResponse(call, seq)
            response.use {
                ensureCurrent(seq)
                if (checkStatus && !it.isSuccessful) throw IOException("HTTP " + it.code)
                return it.body.string()
            }
        }

        private suspend fun awaitResponse(call: Call, seq: Int): Response {
            ensureCurrent(seq)
            return suspendCancellableCoroutine { cont ->
                cont.invokeOnCancellation { call.cancel() }
                call.enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (!cont.isActive) {
                            response.close()
                            return
                        }
                        cont.resume(response)
                    }
                })
            }
        }

        private fun newCall(apiUrl: String, name: String?, episode: String?): Call {
            var name = cleanTitle(name ?: "").ifEmpty { Trans.t2s(name ?: "") ?: "" }
            val episodeNumber = parseEpisodeNumber(episode)
            var episode = if (episodeNumber > 0) episodeNumber.toString()
                else Trans.t2s(episode ?: "") ?: ""
            if (hasPlaceholder(apiUrl)) {
                return OkHttp.newCall(fillPlaceholders(apiUrl, name, episode), TAG)
            }
            val params = ArrayMap<String, String>()
            params["name"] = name
            params["episode"] = episode
            return OkHttp.newCall(apiUrl, OkHttp.toBody(params), TAG)
        }

        @JvmStatic
        fun fillPlaceholders(apiUrl: String, name: String, episode: String): String {
            return apiUrl.replace("{name}", encodePlaceholder(name)).replace("{episode}", encodePlaceholder(episode))
        }

        private fun encodePlaceholder(text: String): String {
            return encode(text).replace("+", "%20")
        }

        private fun getApiUrl(): String {
            if (isUseDefault()) return builtinOrder().first()
            val custom = KV.get(KVKeys.DANMU_API, "")
            if (!TextUtils.isEmpty(custom)) return custom.trim { it <= ' ' }
            val config = ApiConfig.get().getDanmaku().trim { it <= ' ' }
            if (!TextUtils.isEmpty(config)) return config
            return builtinOrder().first()
        }

        private fun hasPlaceholder(apiUrl: String?): Boolean {
            val text = apiUrl ?: return false
            return text.contains("{name}") || text.contains("{episode}")
        }

        private fun isDanmakuSearchApi(apiUrl: String?): Boolean {
            var url = apiUrl?.trim { it <= ' ' } ?: ""
            while (url.endsWith("/")) url = url.substring(0, url.length - 1)
            return url.endsWith("/danmaku")
        }

        private fun normalizeBaseUrl(apiUrl: String?): String {
            var url = apiUrl?.trim { it <= ' ' } ?: ""
            if (url.endsWith("/")) url = url.substring(0, url.length - 1)
            // 旧内置地址的尾巴，老用户手动填过旧地址时剥掉再拼 /api/v2
            if (url.endsWith("/87654321")) url = url.substring(0, url.length - "/87654321".length)
            return url
        }

        private fun encode(text: String?): String {
            try {
                return URLEncoder.encode(text ?: "", "UTF-8")
            } catch (th: Throwable) {
                return text ?: ""
            }
        }

        private fun findEpisode(body: String, episode: String?): EpisodeMatch? {
            val obj = JSONObject(body)
            val episodeList = findEpisodeList(obj) ?: return null
            val episodes = episodeList.episodes ?: return null
            return findEpisodeInList(episodes, episodeList.isMovie, episode, parseEpisodeNumber(episode))
        }

        /** 在集列表里按集号选集；电影/无集号时取首集（优先国语，粤语片名优先粤语）。 */
        private fun findEpisodeInList(
            episodes: JSONArray,
            isMovie: Boolean,
            episode: String?,
            targetNumber: Int,
        ): EpisodeMatch? {
            if (episodes.length() <= 0) return null
            var first: EpisodeMatch? = null
            var firstPreferred: EpisodeMatch? = null
            var numberMatch: EpisodeMatch? = null
            val wantPart = when {
                episode?.contains("下") == true -> "下"
                episode?.contains("上") == true -> "上"
                episode?.contains("中") == true -> "中"
                else -> ""
            }
            val wantDate = episode?.let { Regex("(20\\d\\d)[-/.年]?(\\d{1,2})[-/.月]?(\\d{1,2})").find(it) }
                ?.let { it.groupValues[1] + it.groupValues[2].padStart(2, '0') + it.groupValues[3].padStart(2, '0') } ?: ""
            val preferCantonese = prefersCantonese(episode)
            for (i in 0 until episodes.length()) {
                val item = episodes.optJSONObject(i) ?: continue
                val id = firstString(item, "episodeId", "id")
                if (TextUtils.isEmpty(id)) continue
                val title = firstString(item, "episodeTitle", "title", "name")
                val number = parseEpisodeNumberField(firstString(item, "episodeNumber", "number", "sort"))
                val match = EpisodeMatch(id, title, number)
                if (first == null) first = match
                if (firstPreferred == null && isPreferredLanguageTitle(title, preferCantonese)) {
                    firstPreferred = match
                }
                if (wantDate.isNotEmpty() && title.replace(Regex("\\D"), "").contains(wantDate)) return match
                if (targetNumber > 0) {
                    if (number == targetNumber || parseEpisodeNumber(title) == targetNumber) {
                        if (wantPart.isEmpty() || title.contains(wantPart)) return match
                        if (numberMatch == null) numberMatch = match
                    }
                } else if (!episode.isNullOrEmpty() && title.isNotEmpty() && title.contains(episode)) {
                    return match
                }
            }
            if (targetNumber > 0) return numberMatch
            return firstPreferred ?: first
        }

        private fun findEpisodeList(obj: JSONObject): EpisodeList? {
            var array = obj.optJSONArray("episodes")
            if (array != null) return EpisodeList(array, isMovieType(obj))
            val bangumi = obj.optJSONObject("bangumi")
            if (bangumi != null) {
                array = bangumi.optJSONArray("episodes")
                if (array != null) return EpisodeList(array, isMovieType(bangumi))
            }
            var animes = obj.optJSONArray("animes")
            if (animes == null) animes = obj.optJSONArray("anime")
            if (animes == null) animes = obj.optJSONArray("data")
            if (animes != null) {
                for (i in 0 until animes.length()) {
                    val item = animes.optJSONObject(i) ?: continue
                    array = item.optJSONArray("episodes")
                    if (array != null && array.length() > 0) return EpisodeList(array, isMovieType(item))
                }
            }
            return null
        }

        private fun isMovieType(obj: JSONObject?): Boolean {
            if (obj == null) return false
            if (isMovieTypeText(obj.optString("type", ""))) return true
            if (isMovieTypeText(obj.optString("typeDescription", ""))) return true
            val bangumi = obj.optJSONObject("bangumi")
            if (bangumi != null && isMovieTypeText(bangumi.optString("type", ""))) return true
            var animes = obj.optJSONArray("animes")
            if (animes == null) animes = obj.optJSONArray("anime")
            if (animes == null) animes = obj.optJSONArray("data")
            if (animes == null) return false
            for (i in 0 until animes.length()) {
                val item = animes.optJSONObject(i)
                if (item != null && isMovieTypeText(item.optString("type", ""))) return true
            }
            return false
        }

        private fun isMovieTypeText(type: String?): Boolean {
            return "\u7535\u5f71" == type
        }

        private fun isMandarinTitle(title: String?): Boolean {
            return !title.isNullOrEmpty() && (title.contains("\u56fd\u8bed") || title.contains("\u666e\u901a\u8bdd"))
        }

        private fun isCantoneseTitle(title: String?): Boolean {
            return !title.isNullOrEmpty() && title.contains("\u7ca4\u8bed")
        }

        private fun prefersCantonese(episode: String?): Boolean {
            return isCantoneseTitle(episode)
        }

        private fun isPreferredLanguageTitle(title: String?, preferCantonese: Boolean): Boolean {
            return if (preferCantonese) isCantoneseTitle(title) else isMandarinTitle(title)
        }

        private fun parseEpisodeNumberField(value: String?): Int {
            try {
                if (value.isNullOrEmpty()) return -1
                return value.toFloat().toInt()
            } catch (th: Throwable) {
                return parseEpisodeNumber(value)
            }
        }

        private fun commentJsonToXml(body: String): String {
            val obj = JSONObject(body)
            var comments = obj.optJSONArray("comments")
            if (comments == null) comments = obj.optJSONArray("data")
            if (comments == null || comments.length() <= 0) return ""
            val builder = StringBuilder()
            builder.append("<i>")
            for (i in 0 until comments.length()) {
                val item = comments.optJSONObject(i) ?: continue
                val param = item.optString("p", "")
                var text = item.optString("m", "")
                if (TextUtils.isEmpty(text)) text = item.optString("text", "")
                if (TextUtils.isEmpty(param) || TextUtils.isEmpty(text)) continue
                builder.append("<d p=\"").append(escapeXml(normalizeDanmakuParam(param))).append("\">")
                        .append(escapeXml(text)).append("</d>")
            }
            builder.append("</i>")
            val xml = builder.toString()
            AppLog.i("echo-danmaku builtin xml length: " + xml.length)
            return xml
        }

        private fun normalizeDanmakuParam(param: String): String {
            val values = RegexUtils.getPattern(",").split(param)
            if (values.size < 4) return param
            val time = values[0]
            val type = values[1]
            var size = values[2]
            var color = values[3]
            if (isColorValue(size)) {
                color = size
                size = "25"
            } else if (!isColorValue(color)) {
                color = "16777215"
            }
            return time + "," + type + "," + size + "," + normalizeColor(color)
        }

        private fun isColorValue(value: String?): Boolean {
            try {
                if (value.isNullOrEmpty()) return false
                val text = value.trim { it <= ' ' }
                if (text.startsWith("#")) return true
                if (text.startsWith("0x") || text.startsWith("0X")) return true
                val color = text.toLong()
                return color >= 0 && color <= 0x00ffffffL
            } catch (th: Throwable) {
                return false
            }
        }

        private fun normalizeColor(color: String?): String {
            if (color.isNullOrEmpty()) return "16777215"
            val text = color.trim { it <= ' ' }
            try {
                if (text.startsWith("#")) return text.substring(1).toLong(16).toString()
                if (text.startsWith("0x") || text.startsWith("0X")) return text.substring(2).toLong(16).toString()
            } catch (ignored: Throwable) {
                AppLog.d("DanmakuApi", "color '" + text + "' parse failed, keep raw")
            }
            return text
        }

        private fun firstString(obj: JSONObject, vararg keys: String): String {
            for (key in keys) {
                val value = obj.optString(key, "")
                if (!TextUtils.isEmpty(value)) return value
            }
            return ""
        }

        private fun safeLog(text: String?): String? {
            return if (TextUtils.isEmpty(text)) "" else text
        }

        private fun parseSearchList(body: String?): List<DanmuSearchResult> {
            val results: MutableList<DanmuSearchResult> = ArrayList()
            if (body.isNullOrEmpty()) return results
            val text = body.trim { it <= ' ' }
            if (text.startsWith("[")) {
                appendSearchResults(results, JSONArray(text))
                return results
            }
            if (!text.startsWith("{")) return results
            val obj = JSONObject(text)
            var items = obj.optJSONArray("data")
            if (items == null) items = obj.optJSONArray("list")
            if (items == null) items = obj.optJSONArray("results")
            if (items != null) {
                appendSearchResults(results, items)
                return results
            }
            val url = obj.optString("url", "").trim { it <= ' ' }
            if (!TextUtils.isEmpty(url)) {
                results.add(DanmuSearchResult(firstString(obj, "name", "title"), url, false))
            }
            return results
        }

        private fun appendSearchResults(results: MutableList<DanmuSearchResult>, items: JSONArray) {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val url = item.optString("url", "").trim { it <= ' ' }
                if (TextUtils.isEmpty(url)) continue
                val name = firstString(item, "name", "title", "episode", "vod_name")
                results.add(DanmuSearchResult(name, url, false))
            }
        }

        private fun parseBuiltinSearchList(body: String, baseUrl: String): List<DanmuSearchResult> {
            val results: MutableList<DanmuSearchResult> = ArrayList()
            val obj = JSONObject(body)
            appendBuiltinResults(results, baseUrl, obj, "", "")
            val bangumi = obj.optJSONObject("bangumi")
            if (bangumi != null) appendBuiltinResults(results, baseUrl, bangumi, firstString(bangumi, "animeTitle", "title", "name"), firstString(bangumi, "animeId", "id"))
            appendBuiltinAnimeResults(results, baseUrl, obj.optJSONArray("animes"))
            appendBuiltinAnimeResults(results, baseUrl, obj.optJSONArray("anime"))
            appendBuiltinAnimeResults(results, baseUrl, obj.optJSONArray("data"))
            return results
        }

        private fun appendBuiltinAnimeResults(results: MutableList<DanmuSearchResult>, baseUrl: String, animes: JSONArray?) {
            if (animes == null) return
            for (i in 0 until animes.length()) {
                val anime = animes.optJSONObject(i) ?: continue
                val animeTitle = firstString(anime, "animeTitle", "title", "name")
                val animeId = firstString(anime, "animeId", "id")
                appendBuiltinResults(results, baseUrl, anime, animeTitle, animeId)
                val bangumi = anime.optJSONObject("bangumi")
                if (bangumi != null) {
                    appendBuiltinResults(results, baseUrl, bangumi, animeTitle, animeId)
                }
            }
        }

        private fun appendBuiltinResults(results: MutableList<DanmuSearchResult>, baseUrl: String, obj: JSONObject, animeName: String, animeId: String) {
            val episodes = obj.optJSONArray("episodes") ?: return
            for (i in 0 until episodes.length()) {
                val episode = episodes.optJSONObject(i) ?: continue
                val id = firstString(episode, "episodeId", "id")
                if (TextUtils.isEmpty(id)) continue
                val episodeName = firstString(episode, "episodeTitle", "title", "name")
                var name = if (TextUtils.isEmpty(animeName)) episodeName else animeName + " " + episodeName
                if (TextUtils.isEmpty(name)) name = id
                val url = baseUrl + "/api/v2/comment/" + id + "?format=json"
                results.add(DanmuSearchResult(name, url, true, animeId, animeName, id))
            }
        }

        private fun errorMessage(th: Throwable?): String {
            val message = if (th == null) "" else th.message
            return if (TextUtils.isEmpty(message)) str(R.string.danmu_search_failed) else message ?: ""
        }

        private fun escapeXml(text: String?): String {
            if (text.isNullOrEmpty()) return ""
            return text.replace("&", "&amp;")
                    .replace("\"", "&quot;")
                    .replace("'", "&apos;")
                    .replace(">", "&gt;")
                    .replace("<", "&lt;")
        }

        private fun parseUrl(body: String?): String {
            if (body.isNullOrEmpty()) return ""
            val text = body.trim { it <= ' ' }
            if (text.startsWith("[")) {
                val array = JSONArray(text)
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val url = obj.optString("url", "").trim { it <= ' ' }
                    if (!TextUtils.isEmpty(url)) return url
                }
            } else if (text.startsWith("{")) {
                return JSONObject(text).optString("url", "").trim { it <= ' ' }
            } else if (text.startsWith("http") || text.startsWith("file")) {
                return text
            }
            return ""
        }
    }
}
