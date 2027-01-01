package com.github.avbox.osc.io

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.json.JSONArray
import org.json.JSONObject

/**
 * 自定义 PY 合集（重写版，替代旧的套装/成员/展开登记三套存储）。
 *
 * 数据模型只有一份：一个合集 = 一份线路清单（名字、地址、开关、顺序），
 * 可多套（影视一套、音乐一套），整份清单存一个 JSON。
 * 订阅列表里只放每个合集的一个入口（combined.json 地址），
 * 单条 PY 线路绝不进订阅列表，所以点播页、首页顶部、资源切换
 * 永远只看到一个合集入口，不会散成一个个 PY。
 * 线路只在自定义站源编辑页里列出来。
 */
data class PyLine(val name: String, val url: String, val enabled: Boolean = true)

data class PySet(
    val id: String,
    val name: String,
    val lines: List<PyLine> = emptyList(),
    val combinedName: String = "",
    val combinedUrl: String = "",
    val linesDigest: String = "",
)

object CustomPyStore {

    private const val DEFAULT_SET_ID = "default"
    private const val SPLIT = "\t"

    /** 是不是单条 PY/JS 线路（合集入口本身不算）。 */
    fun isSpiderLine(name: String, url: String): Boolean {
        if ("combined_" in url) return false
        val n = name.lowercase()
        val u = url.lowercase().substringBefore('?').substringBefore(';')
        return u.endsWith(".py") || n.endsWith(".py") || "/py/" in u ||
            n.startsWith("py_") || "/spider_" in u ||
            u.endsWith(".js") || n.endsWith("js") || "/js/" in u ||
            n.startsWith("js_")
    }

    fun isCombinedEntry(url: String): Boolean = "combined_" in url

    // ---- 读写 ----

    /** 读全部合集和当前编辑套装；首次打开自动把旧数据收进新模型。 */
    fun load(): Pair<List<PySet>, String> {
        val raw = KV.get(KVKeys.CUSTOM_PY_SETS, "")
        if (raw.isNotBlank()) {
            parse(raw)?.let { return it }
        }
        val migrated = migrateOld()
        save(migrated.first, migrated.second)
        return migrated
    }

    fun save(sets: List<PySet>, activeId: String) {
        val root = JSONObject()
        root.put("active", activeId)
        val arr = JSONArray()
        sets.forEach { set ->
            val obj = JSONObject()
            obj.put("id", set.id)
            obj.put("name", set.name)
            obj.put("combinedName", set.combinedName)
            obj.put("combinedUrl", set.combinedUrl)
            obj.put("linesDigest", set.linesDigest)
            val lines = JSONArray()
            set.lines.forEach { line ->
                val lo = JSONObject()
                lo.put("name", line.name)
                lo.put("url", line.url)
                lo.put("enabled", line.enabled)
                lines.put(lo)
            }
            obj.put("lines", lines)
            arr.put(obj)
        }
        root.put("sets", arr)
        KV.put(KVKeys.CUSTOM_PY_SETS, root.toString())
    }

    private fun parse(raw: String): Pair<List<PySet>, String>? = try {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("sets") ?: JSONArray()
        val sets = ArrayList<PySet>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val linesArr = obj.optJSONArray("lines") ?: JSONArray()
            val lines = ArrayList<PyLine>()
            for (j in 0 until linesArr.length()) {
                val lo = linesArr.optJSONObject(j) ?: continue
                val url = lo.optString("url").trim()
                if (url.isEmpty()) continue
                lines.add(
                    PyLine(
                        name = lo.optString("name").trim().ifEmpty { url },
                        url = url,
                        enabled = lo.optBoolean("enabled", true),
                    ),
                )
            }
            sets.add(
                PySet(
                    id = obj.optString("id").ifEmpty { DEFAULT_SET_ID },
                    name = obj.optString("name").ifEmpty { "默认套装" },
                    lines = lines.distinctBy { it.url },
                    combinedName = obj.optString("combinedName"),
                    combinedUrl = obj.optString("combinedUrl"),
                    linesDigest = obj.optString("linesDigest"),
                ),
            )
        }
        if (sets.isEmpty()) null
        else sets to root.optString("active").ifEmpty { sets.first().id }
    } catch (th: Throwable) {
        null
    }

    // ---- 旧数据收进来（只跑一次，收完旧分散条目不再出现）----

    private fun migrateOld(): Pair<List<PySet>, String> {
        val subscribes = KV.get(KVKeys.SUBSCRIBE_LIST, ArrayList<String>())
            .map { parseEntry(it) }
        val byUrl = subscribes.associateBy { it.second }
        val oldSets = KV.get(KVKeys.SOURCE_SETS, ArrayList<String>()).mapNotNull { entry ->
            val idx = entry.indexOf(SPLIT)
            if (idx <= 0) null else entry.substring(0, idx) to entry.substring(idx + 1)
        }
        val members = KV.get(KVKeys.SOURCE_SET_MEMBERS, ArrayList<String>())
        val disabled = KV.get(KVKeys.SOURCE_SET_DISABLED, ArrayList<String>()).toSet()

        fun memberUrls(setId: String): List<String> = members
            .filter { it.startsWith(setId + SPLIT) }
            .map { it.substring(setId.length + SPLIT.length) }

        val sets = ArrayList<PySet>()
        val claimed = HashSet<String>()
        val baseSets = oldSets.ifEmpty { listOf(DEFAULT_SET_ID to "默认套装") }
        baseSets.forEach { (setId, setName) ->
            val lines = ArrayList<PyLine>()
            fun addLine(name: String, url: String) {
                if (url.isEmpty() || lines.any { it.url == url }) return
                lines.add(
                    PyLine(name.ifEmpty { url }, url, (setId + SPLIT + url) !in disabled),
                )
                claimed.add(url)
            }
            memberUrls(setId).forEach { url ->
                val entry = byUrl[url]
                when {
                    isCombinedEntry(url) ->
                        readCombinedLines(url).forEach { (n, u) -> addLine(n, u) }
                    entry != null && isSpiderLine(entry.first, entry.second) ->
                        addLine(entry.first, entry.second)
                }
            }
            sets.add(PySet(setId, setName, lines))
        }
        // 没归到任何套装的旧 PY 线路和合集线路，收进默认套装，一条不丢。
        val fallback = sets.firstOrNull { it.id == DEFAULT_SET_ID } ?: sets.first()
        val extra = ArrayList<PyLine>()
        subscribes.forEach { (name, url) ->
            when {
                isCombinedEntry(url) -> readCombinedLines(url).forEach { (n, u) ->
                    if (u !in claimed && extra.none { it.url == u }) {
                        extra.add(PyLine(n.ifEmpty { u }, u, true))
                    }
                }
                isSpiderLine(name, url) && url !in claimed &&
                    extra.none { it.url == url } ->
                    extra.add(PyLine(name.ifEmpty { url }, url, true))
            }
        }
        if (extra.isNotEmpty()) {
            val idx = sets.indexOf(fallback)
            sets[idx] = fallback.copy(
                lines = (fallback.lines + extra).distinctBy { it.url },
            )
        }
        val oldActive = KV.get(KVKeys.SOURCE_SET_ACTIVE, "")
        val active = when {
            sets.any { it.id == oldActive && it.lines.isNotEmpty() } -> oldActive
            else -> sets.firstOrNull { it.lines.isNotEmpty() }?.id ?: sets.first().id
        }
        return sets to active
    }

    private fun parseEntry(value: String): Pair<String, String> {
        val idx = value.indexOf(SPLIT)
        return if (idx < 0) value.trim() to value.trim()
        else value.substring(0, idx).trim() to value.substring(idx + SPLIT.length).trim()
    }

    // ---- 合成与同步 ----

    private fun digestOf(set: PySet): String =
        set.name + "\n" + set.lines.filter { it.enabled }
            .joinToString("\n") { it.name + SPLIT + it.url }

    /**
     * 确保每个合集的 combined.json 是最新的，并把订阅列表同步成
     * 「普通订阅 + 每套一个合集入口」。单条线路从订阅列表清掉，
     * 这是合集不散的关键。返回最新合集清单。
     */
    fun ensureSynced(): Pair<List<PySet>, String> {
        val (loaded, activeId) = load()
        var changed = false
        val sets = loaded.map { set ->
            val enabled = set.lines.filter { it.enabled }
            val digest = digestOf(set)
            when {
                enabled.isEmpty() -> {
                    if (set.combinedUrl.isNotEmpty()) changed = true
                    set.copy(combinedName = "", combinedUrl = "", linesDigest = digest)
                }
                digest == set.linesDigest && set.combinedUrl.isNotEmpty() -> set
                else -> {
                    val built = buildCombinedCustomConfig(
                        enabled.map { it.name to it.url }, set.name,
                    )
                    changed = true
                    if (built == null) {
                        set.copy(combinedName = "", combinedUrl = "", linesDigest = digest)
                    } else {
                        set.copy(
                            combinedName = built.first,
                            combinedUrl = built.second,
                            linesDigest = digest,
                        )
                    }
                }
            }
        }
        if (changed) save(sets, activeId)
        syncSubscribeList(sets)
        // 当前正在用的如果是单条 PY 线路或旧合集地址，收回它所属合集的入口，
        // 顶部只显示合集一个源，不显示单个线路名。
        val apiUrl = KV.get(KVKeys.API_URL, "")
        if (apiUrl.isNotEmpty() && sets.none { it.combinedUrl == apiUrl }) {
            val owner = sets.firstOrNull { set ->
                set.combinedUrl.isNotEmpty() && set.lines.any { it.url == apiUrl }
            } ?: if (isCombinedEntry(apiUrl)) {
                sets.firstOrNull { it.id == activeId && it.combinedUrl.isNotEmpty() }
            } else {
                null
            }
            if (owner != null) KV.put(KVKeys.API_URL, owner.combinedUrl)
        }
        return sets to activeId
    }

    private fun syncSubscribeList(sets: List<PySet>) {
        val old = KV.get(KVKeys.SUBSCRIBE_LIST, ArrayList<String>())
        val ordinary = old.filter { value ->
            val (name, url) = parseEntry(value)
            !isCombinedEntry(url) && !isSpiderLine(name, url)
        }
        val combinedEntries = sets
            .filter { it.combinedUrl.isNotEmpty() }
            .map { it.combinedName + SPLIT + it.combinedUrl }
        val next = ArrayList(ordinary + combinedEntries)
        if (next != old) KV.put(KVKeys.SUBSCRIBE_LIST, next)
    }

    // ---- 编辑操作（都走同一份清单）----

    fun updateLines(setId: String, lines: List<PyLine>): Pair<List<PySet>, String> {
        val (sets, activeId) = load()
        val next = sets.map {
            if (it.id == setId) it.copy(lines = lines.distinctBy { l -> l.url }) else it
        }
        save(next, activeId)
        return ensureSynced()
    }

    fun addLines(setId: String, newLines: List<PyLine>): Int {
        val (sets, _) = load()
        val set = sets.firstOrNull { it.id == setId } ?: return 0
        val merged = (set.lines + newLines).distinctBy { it.url }
        val added = merged.size - set.lines.size
        updateLines(setId, merged)
        return added
    }

    fun createSet(name: String): Pair<List<PySet>, String> {
        val (sets, _) = load()
        val id = "set_" + System.currentTimeMillis()
        val next = sets + PySet(id, name)
        save(next, id)
        return ensureSynced()
    }

    fun renameSet(setId: String, name: String): Pair<List<PySet>, String> {
        val (sets, activeId) = load()
        // 套装名进了合集名，改名后 linesDigest 变化会自动重合成。
        save(sets.map { if (it.id == setId) it.copy(name = name) else it }, activeId)
        return ensureSynced()
    }

    fun deleteSet(setId: String): Pair<List<PySet>, String> {
        val (sets, activeId) = load()
        if (sets.size <= 1) return sets to activeId
        val next = sets.filterNot { it.id == setId }
        val nextActive = if (activeId == setId) next.first().id else activeId
        save(next, nextActive)
        return ensureSynced()
    }

    fun switchActive(setId: String): Pair<List<PySet>, String> {
        val (sets, _) = load()
        if (sets.none { it.id == setId }) return ensureSynced()
        save(sets, setId)
        return ensureSynced()
    }
}
