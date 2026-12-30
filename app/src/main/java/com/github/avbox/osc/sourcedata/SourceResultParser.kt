package com.github.avbox.osc.sourcedata

import android.text.TextUtils

import com.github.avbox.osc.bean.AbsJson
import com.github.avbox.osc.bean.AbsSortJson
import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.api.ConfigParser
import com.github.avbox.osc.util.AppLog
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.thoughtworks.xstream.XStream
import com.thoughtworks.xstream.io.xml.DomDriver
import kotlinx.coroutines.CancellationException


import java.util.ArrayList
import java.util.LinkedHashMap

class SourceResultParser(
    private val gson: Gson,
    private val searchResult: SourceChannel<AbsXml?>,
    private val detailResult: SourceChannel<AbsXml?>,
    private val pushDetailResolver: PushDetailResolver,
) {

    // ---- CMS type1 宽容解析:字段异型逐字段强转,单条坏不拖垮整页 ----

    private fun elString(el: JsonElement?): String {
        if (el == null || el.isJsonNull) return ""
        return when {
            el.isJsonPrimitive -> {
                val prim = el.asJsonPrimitive
                when {
                    prim.isNumber -> {
                        val d = prim.asDouble
                        if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString()
                        else prim.asString
                    }
                    else -> prim.asString
                }
            }
            el.isJsonArray -> el.asJsonArray
                .map { elString(it) }
                .filter { it.isNotEmpty() }
                .joinToString(",")
            el.isJsonObject -> {
                val obj = el.asJsonObject
                for (key in listOf("url", "pic", "src", "name", "value", "n", "v")) {
                    val v = elString(obj.get(key))
                    if (v.isNotEmpty()) return v
                }
                ""
            }
            else -> ""
        }
    }

    private fun firstElString(el: JsonElement?): String {
        if (el != null && el.isJsonArray && el.asJsonArray.size() > 0) {
            return elString(el.asJsonArray.get(0))
        }
        return elString(el)
    }

    private fun field(obj: JsonObject, vararg keys: String): String {
        for (key in keys) {
            val v = elString(obj.get(key))
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    private fun picField(obj: JsonObject, vararg keys: String): String {
        for (key in keys) {
            val v = firstElString(obj.get(key))
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    private fun intField(obj: JsonObject, vararg keys: String): Int {
        for (key in keys) {
            val el = obj.get(key) ?: continue
            if (el.isJsonNull || !el.isJsonPrimitive) continue
            val prim = el.asJsonPrimitive
            val value = when {
                prim.isNumber -> prim.asDouble.toInt()
                prim.isBoolean -> if (prim.asBoolean) 1 else 0
                else -> prim.asString.trim().toDoubleOrNull()?.toInt()
            }
            if (value != null) return value
        }
        return 0
    }

    private fun unwrapData(obj: JsonObject): JsonObject {
        val data = obj.get("data")
        if (data == null || !data.isJsonObject) return obj
        val merged = JsonObject()
        for ((k, v) in data.asJsonObject.entrySet()) merged.add(k, v)
        for ((k, v) in obj.entrySet()) {
            if (k != "data") merged.add(k, v)
        }
        return merged
    }

    private fun parseVod(obj: JsonObject): AbsJson.AbsJsonVod {
        val vod = AbsJson().AbsJsonVod()
        vod.vod_id = field(obj, "vod_id", "id", "vodId")
        vod.vod_name = field(obj, "vod_name", "name", "title", "vodName")
        vod.vod_pic = picField(obj, "vod_pic", "pic", "img", "image", "cover", "poster", "vodPic")
        vod.vod_pic_thumb = picField(obj, "vod_pic_thumb", "pic_thumb", "thumb")
        vod.vod_pic_slide = picField(obj, "vod_pic_slide", "pic_slide", "slide")
        vod.vod_remarks = field(obj, "vod_remarks", "remarks", "remark", "note", "vod_note")
        vod.vod_year = field(obj, "vod_year", "year")
        vod.vod_area = field(obj, "vod_area", "area", "region")
        vod.vod_lang = field(obj, "vod_lang", "lang", "language")
        vod.vod_actor = field(obj, "vod_actor", "actor", "actors", "cast")
        vod.vod_director = field(obj, "vod_director", "director", "directors")
        vod.vod_content = field(obj, "vod_content", "content", "des", "desc", "description", "intro")
        vod.vod_blurb = field(obj, "vod_blurb", "blurb", "summary")
        vod.vod_class = field(obj, "vod_class", "class", "cate", "category")
        vod.vod_score = field(obj, "vod_score", "score", "rating")
        vod.vod_douban_score = field(obj, "vod_douban_score", "douban_score")
        vod.vod_duration = field(obj, "vod_duration", "duration", "vod_time_length")
        vod.vod_play_from = field(obj, "vod_play_from", "play_from", "from", "flag", "vod_from")
        vod.vod_play_url = field(obj, "vod_play_url", "play_url", "vod_url", "playUrl")
        vod.type_id = field(obj, "type_id", "tid", "cate_id", "typeId")
        vod.type_name = field(obj, "type_name", "cate_name", "typeName")
        vod.vod_en = field(obj, "vod_en", "en", "vod_subname")
        vod.vod_state = field(obj, "vod_state", "state", "vod_serial")
        vod.vod_tag = field(obj, "vod_tag", "tag")
        vod.vod_time = field(obj, "vod_time", "time", "vod_time_add", "last")
        vod.action = field(obj, "action")
        val cate = obj.get("cate")
        if (cate != null && !cate.isJsonNull) vod.cate = cate
        return vod
    }

    private fun parseVodList(el: JsonElement?): ArrayList<AbsJson.AbsJsonVod> {
        val list = ArrayList<AbsJson.AbsJsonVod>()
        if (el == null || el.isJsonNull) return list
        val items: List<JsonElement> = when {
            el.isJsonArray -> el.asJsonArray.toList()
            el.isJsonObject -> {
                val obj = el.asJsonObject
                // list 写成对象:要么是单条 vod,要么是 id->vod 的映射
                if (obj.has("vod_id") || obj.has("id") || obj.has("vod_name") || obj.has("name")) {
                    listOf(el)
                } else {
                    obj.entrySet().map { it.value }
                }
            }
            el.isJsonPrimitive && el.asJsonPrimitive.isString -> try {
                val parsed = JsonParser.parseString(el.asString)
                if (parsed.isJsonArray) parsed.asJsonArray.toList() else emptyList()
            } catch (th: Throwable) {
                emptyList()
            }
            else -> emptyList()
        }
        for (item in items) {
            try {
                if (item != null && item.isJsonObject) list.add(parseVod(item.asJsonObject))
            } catch (th: Throwable) {
                AppLog.d("SourceResultParser", "skip bad vod entry: " + th.message)
            }
        }
        return list
    }

    private fun parseAbsJson(root: JsonElement): AbsJson {
        val absJson = AbsJson()
        if (root.isJsonArray) {
            absJson.list = parseVodList(root)
            absJson.code = 1
            return absJson
        }
        val obj = unwrapData(root.asJsonObject)
        absJson.code = intField(obj, "code", "status")
        absJson.msg = field(obj, "msg", "message", "error").takeIf { it.isNotEmpty() }
        absJson.page = intField(obj, "page", "currentPage", "pg")
        absJson.pagecount = intField(obj, "pagecount", "pageCount", "totalPage", "pages")
        absJson.total = intField(obj, "total", "recordcount", "count")
        val limit = intField(obj, "limit", "pagesize", "pageSize", "size")
        absJson.limit = if (limit > 0) limit.toString() else null
        val listEl = obj.get("list") ?: obj.get("data") ?: obj.get("vod_list") ?: obj.get("items")
        absJson.list = parseVodList(listEl)
        return absJson
    }

    private fun parseAbsSortJson(root: JsonElement): AbsSortJson {
        val sortJson = AbsSortJson()
        if (root.isJsonArray) {
            sortJson.list = parseVodList(root)
            sortJson.classes = ArrayList()
            return sortJson
        }
        val obj = unwrapData(root.asJsonObject)
        val classesEl = obj.get("class") ?: obj.get("categories") ?: obj.get("types")
            ?: obj.get("category") ?: obj.get("sort")
        val classes = ArrayList<AbsSortJson.AbsJsonClass?>()
        if (classesEl != null && classesEl.isJsonArray) {
            for (item in classesEl.asJsonArray) {
                try {
                    if (item == null || !item.isJsonObject) continue
                    val clsObj = item.asJsonObject
                    val cls = AbsSortJson().AbsJsonClass()
                    cls.type_id = field(clsObj, "type_id", "id", "tid", "cate_id")
                        .takeIf { it.isNotEmpty() }
                    cls.type_name = field(clsObj, "type_name", "name", "title", "cate_name")
                        .takeIf { it.isNotEmpty() }
                    cls.type_flag = field(clsObj, "type_flag", "flag")
                        .takeIf { it.isNotEmpty() }
                    if (cls.type_id != null && cls.type_name != null) classes.add(cls)
                } catch (th: Throwable) {
                    AppLog.d("SourceResultParser", "skip bad class entry: " + th.message)
                }
            }
        }
        sortJson.classes = classes
        sortJson.list = parseVodList(obj.get("list") ?: obj.get("vod_list") ?: obj.get("items"))
        return sortJson
    }

    private fun filterValues(el: JsonElement?): LinkedHashMap<String, String> {
        val values = LinkedHashMap<String, String>()
        if (el == null || el.isJsonNull) return values
        when {
            el.isJsonArray -> for (item in el.asJsonArray) {
                try {
                    when {
                        item != null && item.isJsonObject -> {
                            val o = item.asJsonObject
                            val v = field(o, "v", "value", "id")
                            val n = field(o, "n", "name", "label", "title")
                                .ifEmpty { v }
                            values[v] = n
                        }
                        item != null && item.isJsonPrimitive -> {
                            val s = elString(item)
                            values[s] = s
                        }
                    }
                } catch (th: Throwable) {
                    AppLog.d("SourceResultParser", "skip bad filter value: " + th.message)
                }
            }
            // value 写成对象映射 {显示名: 值}
            el.isJsonObject -> for ((name, value) in el.asJsonObject.entrySet()) {
                values[elString(value)] = name
            }
            el.isJsonPrimitive -> values[elString(el)] = elString(el)
        }
        return values
    }

    private fun getSortFilter(obj: JsonObject): MovieSort.SortFilter? {
        val key = field(obj, "key", "id", "field")
        if (key.isEmpty()) return null
        val name = field(obj, "name", "title", "label").ifEmpty { key }
        val filter = MovieSort.SortFilter()
        filter.key = key
        filter.name = name
        filter.values = filterValues(obj.get("value") ?: obj.get("values") ?: obj.get("options"))
        return filter
    }

    fun sortJson(result: SourceChannel<AbsSortXml?>?, json: String?): AbsSortXml? {
        try {
            if (TextUtils.isEmpty(json)) {
                return AbsSortJson().toAbsSortXml()
            }
            val root = JsonParser.parseString(ConfigParser.normalizeJsonText(json))
            val sortJson = parseAbsSortJson(root)
            val data = sortJson.toAbsSortXml()
            try {
                val obj = if (root.isJsonObject) unwrapData(root.asJsonObject) else null
                val filtersEl = obj?.get("filters")
                if (filtersEl != null && filtersEl.isJsonObject) {
                    val sortFilters = LinkedHashMap<String, ArrayList<MovieSort.SortFilter>>()
                    for ((catKey, one) in filtersEl.asJsonObject.entrySet()) {
                        // 逐分类隔离:一个分类的 filters 坏不丢全部
                        try {
                            val sortFilter = ArrayList<MovieSort.SortFilter>()
                            when {
                                one.isJsonArray -> for (ele in one.asJsonArray) {
                                    try {
                                        if (ele != null && ele.isJsonObject) {
                                            getSortFilter(ele.asJsonObject)?.let { sortFilter.add(it) }
                                        }
                                    } catch (th: Throwable) {
                                        AppLog.d("SourceResultParser", "skip bad filter: " + th.message)
                                    }
                                }
                                one.isJsonObject -> {
                                    val oneObj = one.asJsonObject
                                    val single = getSortFilter(oneObj)
                                    if (single != null) {
                                        sortFilter.add(single)
                                    } else {
                                        // {筛选键: [值...]} 映射形态
                                        for ((filterKey, filterValue) in oneObj.entrySet()) {
                                            val filter = MovieSort.SortFilter()
                                            filter.key = filterKey
                                            filter.name = filterKey
                                            filter.values = filterValues(filterValue)
                                            sortFilter.add(filter)
                                        }
                                    }
                                }
                            }
                            if (sortFilter.isNotEmpty()) sortFilters[catKey] = sortFilter
                        } catch (th: Throwable) {
                            AppLog.d("SourceResultParser", "skip bad filters for " + catKey)
                        }
                    }
                    val sortList = data.classes?.sortList
                    if (sortList != null) {
                        for (sort in sortList) {
                            // filters 以分类 id 或名称为 key 都认
                            val matched = sortFilters[sort.id] ?: sortFilters[sort.name]
                            if (matched != null) sort.filters = matched
                        }
                    }
                }
            } catch (th: Throwable) {
                AppLog.d("SourceViewModel", "sort filters parse failed, continue without filters")
            }
            return data
        } catch (e: Exception) {
            val head = if (json == null) "null" else json.substring(0, Math.min(200, json.length))
            AppLog.i("echo--parse-fail-sortJson: ex=$e head=$head")
            return null
        }
    }

    fun sortXml(result: SourceChannel<AbsSortXml?>?, xml: String?): AbsSortXml? {
        try {
            val xstream = requireNotNull(sortXStream.get()) { "sort xstream missing" }
            val data = xstream.fromXML(xml) as AbsSortXml
            for (sort in data.classes?.sortList.orEmpty()) {
                if (sort.filters == null) {
                    sort.filters = ArrayList()
                }
            }
            return data
        } catch (e: Exception) {
            val head = if (xml == null) "null" else xml.substring(0, Math.min(200, xml.length))
            AppLog.i("echo--parse-fail-sortXml: ex=$e head=$head")
            return null
        }
    }

    suspend fun xml(result: SourceChannel<AbsXml?>?, xml: String?, sourceKey: String?): AbsXml? {
        return xml(result, xml, sourceKey, "")
    }

    suspend fun xml(result: SourceChannel<AbsXml?>?, xml: String?, sourceKey: String?, searchToken: String?): AbsXml? {
        return xml(result, xml, sourceKey, searchToken, null)
    }

    suspend fun xml(result: SourceChannel<AbsXml?>?, xml: String?, sourceKey: String?, searchToken: String?, detailToken: Int?): AbsXml? {
        var text: String? = xml
        try {
            val xstream = requireNotNull(listXStream.get()) { "list xstream missing" }
            val original = requireNotNull(text) { "list xml missing" }
            if (original.contains("<year></year>")) {
                text = original.replace("<year></year>", "<year>0</year>")
            }
            val withYear = text
            if (withYear.contains("<state></state>")) {
                text = withYear.replace("<state></state>", "<state>0</state>")
            }
            var data = xstream.fromXML(text) as AbsXml
            SourceHelper.absXml(data, sourceKey, searchToken)
            data.detailToken = detailToken
            if (searchResult === result) {
                searchResult.postValue(data)
            } else if (result != null) {
                if (result === detailResult) {
                    data = pushDetailResolver.checkPush(data)
                    pushDetailResolver.checkThunder(data, 0)
                } else {
                    postSearchResult(result, data)
                }
            }
            return data
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (result != null) {
                val head = if (text == null) "null" else text.substring(0, Math.min(200, text.length))
                AppLog.i("echo--parse-fail-xml:$sourceKey ex=$e head=$head")
            }
            if (searchResult === result) {
                postEmptySearchResult(result, sourceKey, searchToken)
            } else if (result != null) {
                if (result === detailResult) {
                    result.postValue(createEmptyDetail(sourceKey, detailToken))
                } else {
                    result.postValue(null)
                }
            }
            return null
        }
    }

    suspend fun json(result: SourceChannel<AbsXml?>?, json: String?, sourceKey: String?): AbsXml? {
        return json(result, json, sourceKey, "")
    }

    suspend fun json(result: SourceChannel<AbsXml?>?, json: String?, sourceKey: String?, searchToken: String?): AbsXml? {
        return json(result, json, sourceKey, searchToken, null)
    }

    suspend fun json(result: SourceChannel<AbsXml?>?, json: String?, sourceKey: String?, searchToken: String?, detailToken: Int?): AbsXml? {
        try {
            if (json == null || json.trim { it <= ' ' }.isEmpty()) {
                if (result != null) {
                    AppLog.i("echo--parse-empty-body:$sourceKey (站点返回空响应;JSON 型源(ac=detail)拿不到内容时常见,或该源实为 XML 类型)")
                }
                if (searchResult === result) {
                    postEmptySearchResult(result, sourceKey, searchToken)
                } else if (result === detailResult) {
                    result.postValue(createEmptyDetail(sourceKey, detailToken))
                } else if (result != null) {
                    result.postValue(null)
                }
                return null
            }
            val root = JsonParser.parseString(ConfigParser.normalizeJsonText(json))
            val absJson = parseAbsJson(root)
            var data = absJson.toAbsXml()
            SourceHelper.absXml(data, sourceKey, searchToken)
            data.detailToken = detailToken
            if (searchResult === result) {
                searchResult.postValue(data)
            } else if (result != null) {
                if (result === detailResult) {
                    data = pushDetailResolver.checkPush(data)
                    pushDetailResolver.checkThunder(data, 0)
                } else {
                    postSearchResult(result, data)
                }
            }
            return data
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (result != null) {
                val head = if (json == null) "null" else json.substring(0, Math.min(200, json.length))
                AppLog.i("echo--parse-fail-json:$sourceKey ex=$e head=$head")
            }
            if (searchResult === result) {
                postEmptySearchResult(result, sourceKey, searchToken)
            } else if (result != null) {
                if (result === detailResult) {
                    result.postValue(createEmptyDetail(sourceKey, detailToken))
                } else {
                    result.postValue(null)
                }
            }
            return null
        }
    }

    fun postEmptySearchResult(result: SourceChannel<AbsXml?>?, sourceKey: String?, searchToken: String?) {
        val data = AbsXml()
        data.sourceKey = sourceKey
        data.searchToken = searchToken
        if (searchResult === result) {
            searchResult.postValue(data)
        } else if (result != null) {
            postSearchResult(result, data)
        }
    }

    private fun createEmptyDetail(sourceKey: String?, detailToken: Int?): AbsXml {
        val data = AbsXml()
        data.sourceKey = sourceKey
        data.detailToken = detailToken
        return data
    }

    private fun postSearchResult(result: SourceChannel<AbsXml?>, data: AbsXml) {
        result.postValue(data)
    }

    companion object {

        private val sortXStream: ThreadLocal<XStream> = object : ThreadLocal<XStream>() {
            override fun initialValue(): XStream {
                val xstream = XStream(DomDriver())
                xstream.autodetectAnnotations(true)
                xstream.processAnnotations(AbsSortXml::class.java)
                xstream.ignoreUnknownElements()
                return xstream
            }
        }

        private val listXStream: ThreadLocal<XStream> = object : ThreadLocal<XStream>() {
            override fun initialValue(): XStream {
                val xstream = XStream(DomDriver())
                xstream.autodetectAnnotations(true)
                xstream.processAnnotations(AbsXml::class.java)
                xstream.ignoreUnknownElements()
                return xstream
            }
        }
    }
}
