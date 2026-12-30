package com.github.avbox.osc.sourcedata

import android.text.TextUtils
import com.github.catvod.crawler.SpiderReaper
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.util.AppLog
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.UnsupportedEncodingException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * 聚合搜索单源失败登记：SearchLoader 内部把异常/空返回吞成空结果前，
 * 先在这里按「搜索轮次 token + 站点 key」记一笔原因码，SearchViewModel
 * 收到空结果时消费它，从而区分「源失败」与「真没结果」。
 * 只走搜索链路，不改 SourceResultParser/AbsXml 等与 CMS 共用的文件。
 */
object SearchFailureRegistry {

    const val REASON_NO_SOURCE = "no-source"
    const val REASON_UNKNOWN_TYPE = "unknown-type"
    const val REASON_SPIDER_EMPTY = "spider-empty"
    const val REASON_SPIDER_ERROR = "spider-error"
    const val REASON_API_ERROR = "api-error"

    private val failures = ConcurrentHashMap<String, String>()

    private fun registryKey(searchToken: String?, sourceKey: String?): String? {
        if (searchToken.isNullOrEmpty() || sourceKey.isNullOrEmpty()) return null
        return searchToken + "|" + sourceKey
    }

    fun record(searchToken: String?, sourceKey: String?, reason: String) {
        val key = registryKey(searchToken, sourceKey) ?: return
        failures[key] = reason
    }

    fun consume(searchToken: String?, sourceKey: String?): String? {
        val key = registryKey(searchToken, sourceKey) ?: return null
        return failures.remove(key)
    }

    /** 新一轮搜索开始时清掉上一轮残留（超时源的结果可能永远不来）。 */
    fun clearToken(searchToken: String?) {
        if (searchToken.isNullOrEmpty()) return
        val prefix = searchToken + "|"
        failures.keys.removeIf { it.startsWith(prefix) }
    }
}

class SearchLoader(
    private val gson: Gson,
    private val extendCache: ConcurrentHashMap<String, String>,
    private val searchResult: SourceChannel<AbsXml?>,
    private val resultParser: SourceResultParser,
) {

    suspend fun getSearch(sourceKey: String?, wd: String?) {
        getSearch(sourceKey, wd, "")
    }

    suspend fun getSearch(sourceKey: String?, wd: String?, searchToken: String?) {
        getSearch(sourceKey, wd, searchToken, searchResult)
    }

    private suspend fun getSearch(sourceKey: String?, wd: String?, searchToken: String?, result: SourceChannel<AbsXml?>) {
        val sourceBean = ApiConfig.get().getSource(sourceKey)
        if (sourceBean == null) {
            SearchFailureRegistry.record(searchToken, sourceKey, SearchFailureRegistry.REASON_NO_SOURCE)
            resultParser.postEmptySearchResult(result, sourceKey, searchToken)
            return
        }
        val type = sourceBean.type
        if (type == 3) {
            searchFromSpider(sourceBean, wd, result, searchToken)
        } else if (type == 0 || type == 1) {
            searchFromApi(sourceBean, wd, result, searchToken)
        } else if (type == 4) {
            searchFromExtendedApi(sourceBean, wd, result, searchToken)
        } else {
            SearchFailureRegistry.record(searchToken, sourceBean.key, SearchFailureRegistry.REASON_UNKNOWN_TYPE)
            resultParser.postEmptySearchResult(result, sourceBean.key, searchToken)
        }
    }

    private suspend fun searchFromSpider(sourceBean: SourceBean, wd: String?, result: SourceChannel<AbsXml?>, searchToken: String?) {
        try {
            val search = withContext(Dispatchers.IO) {
                val spider = ApiConfig.get().getCSP(sourceBean)
                SpiderReaper.track(spider) { spider.searchContent(wd, false) }
            }
            withContext(Dispatchers.IO) {
                if (!TextUtils.isEmpty(search)) {
                    resultParser.json(result, search, sourceBean.key, searchToken)
                } else {
                    // 源什么都没返回（加载失败/已失效常见），与「返回空列表=没结果」区分。
                    SearchFailureRegistry.record(searchToken, sourceBean.key, SearchFailureRegistry.REASON_SPIDER_EMPTY)
                    resultParser.json(result, "", sourceBean.key, searchToken)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (th: Throwable) {
            AppLog.e("SourceViewModel", th)
            SearchFailureRegistry.record(searchToken, sourceBean.key, SearchFailureRegistry.REASON_SPIDER_ERROR)
            withContext(Dispatchers.IO) { resultParser.json(result, "", sourceBean.key, searchToken) }
        }
    }

    private suspend fun searchFromApi(sourceBean: SourceBean, wd: String?, result: SourceChannel<AbsXml?>, searchToken: String?) {
        val type = sourceBean.type

        try {
            val body = SourceHelper.siteGet(sourceBean) {
                params("wd", wd)
                if (type == 1) {
                    params("ac", "detail")
                }
            }
            withContext(Dispatchers.IO) {
                if (type == 0) {
                    resultParser.xml(result, body, sourceBean.key, searchToken)
                } else {
                    resultParser.json(result, body, sourceBean.key, searchToken)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SearchFailureRegistry.record(searchToken, sourceBean.key, SearchFailureRegistry.REASON_API_ERROR)
            resultParser.postEmptySearchResult(result, sourceBean.key, searchToken)
        }
    }

    private suspend fun searchFromExtendedApi(sourceBean: SourceBean, wd: String?, result: SourceChannel<AbsXml?>, searchToken: String?) {

        val (extend, queryWd) = withContext(Dispatchers.IO) {
            var queryWd = wd
            try {
                queryWd = URLEncoder.encode(queryWd, "UTF-8")
            } catch (e: UnsupportedEncodingException) {
                AppLog.e("SourceViewModel", e)
            }
            SourceHelper.fixUrlDirect(extendCache, gson, sourceBean.ext) to queryWd
        }

        try {
            val body = SourceHelper.siteGet(sourceBean) {
                params("wd", queryWd)
                params("ac", "detail")
                params("quick", "false")
                if (extend != null && extend.isNotEmpty()) {
                    params("extend", extend)
                }
            }
            withContext(Dispatchers.IO) { resultParser.json(result, body, sourceBean.key, searchToken) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.i("echo-t4 search-onError")
            SearchFailureRegistry.record(searchToken, sourceBean.key, SearchFailureRegistry.REASON_API_ERROR)
            resultParser.postEmptySearchResult(result, sourceBean.key, searchToken)
        }
    }
}
