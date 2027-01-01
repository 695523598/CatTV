package com.github.avbox.osc.util.parser
import android.util.Base64
import com.github.avbox.osc.util.HeaderGuard
import com.github.avbox.osc.util.AppLog
import org.json.JSONObject
import java.nio.charset.Charset
import java.util.ArrayList
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.concurrent.Callable
import java.util.concurrent.CompletionService
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.FormBody
import okhttp3.Request

object JsonParallel {

    // 记住上次成功的解析,下次优先提交(老牌壳子成功记忆),失败不记
    @Volatile
    private var lastSuccessName: String? = null

    @Volatile
    private var currentTask: Task? = null

    private class Task {
        val client: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
        val executorService: ExecutorService = Executors.newFixedThreadPool(5)
        val futures: MutableList<Future<JSONObject?>> = ArrayList()

        fun cancel() {
            try {
                client.dispatcher.cancelAll()
            } catch (ignored: Throwable) {
                AppLog.d("JsonParallel", "cancel dispatcher calls failed")
            }
            for (future in futures) {
                try {
                    future.cancel(true)
                } catch (ignored: Throwable) {
                    AppLog.d("JsonParallel", "cancel in-flight future failed")
                }
            }
            futures.clear()
            executorService.shutdownNow()
        }
    }

    @JvmStatic
    fun parse(jx: LinkedHashMap<String, String>?, url: String): JSONObject {
        val task = Task()
        cancelTasks()
        currentTask = task
        try {
            if (jx != null && jx.size > 0) {
                val completionService: CompletionService<JSONObject?> = ExecutorCompletionService(task.executorService)

                val orderedNames = jx.keys.sortedByDescending { it == lastSuccessName }
                for (jxName in orderedNames) {
                    val parseUrl = jx[jxName] ?: continue
                    task.futures.add(completionService.submit(Callable<JSONObject?> {
                        try {
                            val reqHeaders = JsonParallel.reqHeader(parseUrl)
                            val realUrl = reqHeaders["url"]
                            reqHeaders.remove("url")
                            val headers = Headers.Builder().apply { reqHeaders.forEach { (name, value) -> add(name, value) } }.build()
                            // 与单选 type1 统一编码口径:接口以 = 结尾时目标地址做 URL 编码,
                            // 否则地址含 & 会被截断;路径式接口保持原样拼接
                            val target = if (realUrl != null &&
                                (realUrl.endsWith("=") || realUrl.endsWith("url="))
                            ) {
                                java.net.URLEncoder.encode(url, "UTF-8")
                            } else url
                            fun fetch(req: Request): Pair<String, String> {
                                return task.client.newCall(req).execute().use { response ->
                                    if (!response.isSuccessful) return@use "" to ""
                                    val bytes = response.body.bytes()
                                    var text = String(bytes, Charsets.UTF_8)
                                    if (text.contains('\uFFFD')) {
                                        // 无 charset 的 GBK 返回兜底
                                        try {
                                            text = String(bytes, Charset.forName("GBK"))
                                        } catch (ignored: Throwable) {}
                                    }
                                    val cookie = response.headers("Set-Cookie")
                                        .joinToString("; ") { it.substringBefore(';') }
                                    text to cookie
                                }
                            }
                            var (json, cookie) = fetch(
                                Request.Builder().url(realUrl + target)
                                    .headers(headers).tag("ParseTag").build()
                            )
                            var taskResult = if (json.isEmpty()) null
                                else JsonParseUtil.parse(url, json, realUrl)
                            if (taskResult == null && realUrl != null) {
                                // GET 解析不了时 POST 表单再试一次(部分解析接口只认 POST)
                                try {
                                    val postBase = realUrl
                                        .removeSuffix("url=").removeSuffix("=")
                                        .trimEnd('?', '&')
                                    val post = fetch(
                                        Request.Builder().url(postBase).headers(headers)
                                            .post(FormBody.Builder().add("url", url).build())
                                            .tag("ParseTag").build()
                                    )
                                    json = post.first; cookie = post.second
                                    if (json.isNotEmpty()) {
                                        taskResult = JsonParseUtil.parse(url, json, realUrl)
                                    }
                                } catch (ignored: Throwable) {}
                            }
                            if (taskResult != null && cookie.isNotEmpty()) {
                                val h = taskResult.optJSONObject("header") ?: JSONObject()
                                if (!h.has("Cookie")) h.put("Cookie", " " + cookie)
                                taskResult.put("header", h)
                            }
                            taskResult?.put("jxFrom", jxName)
                            taskResult
                        } catch (th: Throwable) {
                            null
                        }
                    }))
                }

                var pTaskResult: JSONObject? = null
                var webFallback: JSONObject? = null
                val deadline = System.currentTimeMillis() + 15000
                for (i in 0 until task.futures.size) {
                    // 已有需嗅探的结果时只再等 4 秒找直链,不干等满
                    val limit = if (webFallback != null) {
                        minOf(deadline, System.currentTimeMillis() + 4000)
                    } else deadline
                    val remaining = limit - System.currentTimeMillis()
                    if (remaining <= 0) break
                    val completed = completionService.poll(remaining, TimeUnit.MILLISECONDS) ?: break
                    try {
                        val got = completed.get()
                        // 直链优先:parse=1 还要嗅探,先留作兜底继续等直链
                        if (got != null && got.optInt("parse", 0) == 1 && webFallback == null) {
                            webFallback = got
                            continue
                        }
                        pTaskResult = got
                        if (pTaskResult != null) {
                            for (future in task.futures) {
                                try {
                                    future.cancel(true)
                                } catch (t: Throwable) {
                                    AppLog.d("JsonParallel", "" + t.message)
                                }
                            }
                            task.futures.clear()
                            break
                        }
                    } catch (th: Throwable) {
                        AppLog.d("JsonParallel", "" + th.message)
                    }
                }
                if (pTaskResult == null) pTaskResult = webFallback
                if (pTaskResult != null) {
                    lastSuccessName = pTaskResult.optString("jxFrom").takeIf { it.isNotEmpty() }
                    return pTaskResult
                }
            }
        } catch (th: Throwable) {
            AppLog.d("JsonParallel", "" + th.message)
        } finally {
            task.cancel()
            if (currentTask === task) currentTask = null
        }
        return JSONObject()
    }

    @JvmStatic
    fun cancelTasks() {
        val task = currentTask
        if (task != null) {
            task.cancel()
        }
    }
    @JvmStatic
    fun reqHeader(url: String): HashMap<String, String> {
        val reqHeaders = HashMap<String, String>()
        reqHeaders["url"] = url
        if (url.contains("cat_ext")) {
            try {
                val start = url.indexOf("cat_ext=")
                var end = url.indexOf("&", start)
                if (end == -1) end = url.length
                var ext = url.substring(start + 8, end)
                ext = String(Base64.decode(ext, Base64.DEFAULT or Base64.URL_SAFE or Base64.NO_WRAP), Charset.defaultCharset())
                var newUrl = url.substring(0, start)
                if (end < url.length) newUrl += url.substring(end + 1)
                if (newUrl.endsWith("&") || newUrl.endsWith("?")) {
                    newUrl = newUrl.substring(0, newUrl.length - 1)
                }
                val jsonObject = JSONObject(ext)
                if (jsonObject.has("header")) {
                    val headerJson = jsonObject.optJSONObject("header")
                    if (headerJson != null) {
                        val keys = headerJson.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val value = headerJson.optString(key, "")
                            if (!HeaderGuard.isSendable(key, value)) {
                                AppLog.d("JsonParallel", "drop illegal header: " + key)
                                continue
                            }
                            reqHeaders[key] = value
                        }
                    }
                }
                reqHeaders["url"] = newUrl
            } catch (th: Throwable) {
                AppLog.d("JsonParallel", "cat_ext param decode failed, ignore extended headers")
            }
        }
        return reqHeaders
    }
}
