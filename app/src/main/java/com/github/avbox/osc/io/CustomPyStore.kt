package com.github.avbox.osc.io

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.json.JSONArray
import org.json.JSONObject

/**
 * 自定义站源（照模板的样子：一个源，里面多条 PY/JS 线路）。
 *
 * 数据模型只有一份线路清单（名字、地址、开关、顺序），存一个 JSON，
 * 没有套装概念。订阅列表里只放一个「自定义站源」入口
 * （combined.json 地址），单条 PY 线路绝不进订阅列表，所以点播页
 * 接口列表里只有一个自定义站源，资源切换里一条条是源里面的站点。
 * 旧版本多套的数据首次打开自动合并进这一份清单，一条不丢。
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
    const val CUSTOM_SOURCE_NAME = "自定义站源"
    private const val SPLIT = "\t"

    /** 是不是单条 PY/JS 线路（合集入口本身不算）。 */
    fun isSpiderLine(name: String, url: String): Boolean {
        if (isCombinedEntry(url)) return false
        val n = name.lowercase()
        val u = url.lowercase().substringBefore('?').substringBefore(';')
        return u.endsWith(".py") || n.endsWith(".py") || "/py/" in u ||
            n.startsWith("py_") || "/spider_" in u ||
            u.endsWith(".js") || n.endsWith("js") || "/js/" in u ||
            n.startsWith("js_")
    }

    /**
     * 是不是合集入口本身（combined.json 配置地址）。
     * 本地导入的线路文件就放在 combined_xxx 目录里，地址里也带
     * combined_，不能拿它当判据，否则线路会被误认成合集入口、
     * 在自定义站源页被过滤掉显示 0 条。只认 combined.json 结尾。
     */
    fun isCombinedEntry(url: String): Boolean =
        url.substringBefore(';').substringBefore('?').trim()
            .lowercase().endsWith("/combined.json")

    // ---- 读写 ----

    /**
     * 读自定义站源的线路清单；首次打开自动把旧数据收进来，
     * 旧版本分了多套的也合并成一份清单，对外只有一个源。
     */
    fun load(): Pair<List<PySet>, String> {
        val raw = KV.get(KVKeys.CUSTOM_PY_SETS, "")
        if (raw.isNotBlank()) {
            parse(raw)?.let { (sets, _) ->
                val single = mergeToSingle(sets)
                if (sets.size != 1 || sets.first().id != DEFAULT_SET_ID ||
                    sets.first().name != CUSTOM_SOURCE_NAME
                ) {
                    save(single, DEFAULT_SET_ID)
                }
                return single to DEFAULT_SET_ID
            }
        }
        val migrated = migrateOld()
        val single = mergeToSingle(migrated.first)
        save(single, DEFAULT_SET_ID)
        return single to DEFAULT_SET_ID
    }

    /** 多套合并成一份清单：线路按地址去重，顺序和开关保留。 */
    private fun mergeToSingle(sets: List<PySet>): List<PySet> {
        val lines = sets.flatMap { it.lines }.distinctBy { it.url }
        val first = sets.firstOrNull()
        return listOf(
            PySet(
                id = DEFAULT_SET_ID,
                name = CUSTOM_SOURCE_NAME,
                lines = lines,
                combinedName = first?.combinedName.orEmpty(),
                combinedUrl = first?.combinedUrl.orEmpty(),
                linesDigest = first?.linesDigest.orEmpty(),
            ),
        )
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
                    name = obj.optString("name").ifEmpty { CUSTOM_SOURCE_NAME },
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
        val baseSets = oldSets.ifEmpty { listOf(DEFAULT_SET_ID to CUSTOM_SOURCE_NAME) }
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

}
