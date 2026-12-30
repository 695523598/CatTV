package com.undcover.freedom.pyramid

import android.app.Application
import android.content.Context

import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.github.catvod.Proxy
import com.github.catvod.crawler.Spider
import com.github.catvod.crawler.SpiderNull
import com.github.catvod.crawler.SpiderReaper
import com.github.catvod.net.OkHttp
import com.github.avbox.osc.BuildConfig
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog

import org.json.JSONException
import org.json.JSONObject

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.locks.ReentrantLock

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

class PythonLoader {
    // 缓存 key = 站点 key + hash(api + ext):同 key 换 api/ext、同名 .py 不同源不再串源。
    private val spiders = ConcurrentHashMap<String, Spider>()
    // 失败负缓存:cacheKey -> 失效时刻(ms)。坏源在窗口内直接返回 SpiderNull,
    // 不再每次访问都全量下载+init;invalidate/clear/setConfig 时清空,可立即重试。
    private val negativeUntil = ConcurrentHashMap<String, Long>()
    // 按 cacheKey 分锁:一个慢 PY 源的 init 不再堵住其他 PY 源(原全局 creationLock)。
    private val creationLocks = ConcurrentHashMap<String, ReentrantLock>()

    private fun cacheKey(key: String, url: String?, ext: String?): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(((url ?: "") + "\n" + (ext ?: "")).toByteArray(Charsets.UTF_8))
        val hash = digest.joinToString("") { "%02x".format(it) }.take(16)
        return key + "#" + hash
    }

    private fun isNegative(cacheKey: String): Boolean {
        val until = negativeUntil[cacheKey] ?: return false
        if (System.currentTimeMillis() < until) return true
        negativeUntil.remove(cacheKey, until)
        return false
    }

    @Volatile
    private var generation: Long = 0

    fun invalidate() {
        generation++
        val stale = ArrayList(spiders.values)
        spiders.clear()
        negativeUntil.clear()
        for (spider in stale) {
            SpiderReaper.retire(spider)
        }
    }

    @JvmField
    var pyInstance: Python? = null

    @JvmField
    var pyApp: PyObject? = null

    @JvmField
    var androidPlatform: Python.Platform? = null

    private var app: Application? = null
    private val siteMap = HashMap<String, JSONObject>()

    fun clear() {
        val stale = ArrayList(spiders.values)
        spiders.clear()
        negativeUntil.clear()
        siteMap.clear()
        for (spider in stale) {
            SpiderReaper.retire(spider)
        }
    }

    private fun setSdk(context: Context) {
        val logLevel = if (BuildConfig.DEBUG) PyLog.LEVEL_V else PyLog.LEVEL_RELEASE
        val logFilter = if (BuildConfig.DEBUG) PyLog.FILTER_NW or PyLog.FILTER_LC else 0
        PyLog.getInstance().setLogLevel(logLevel).setFilter(logFilter)
        PyLog.TagConstant.TAG_APP = "PythonLoader"

        PyToast.init(context)
    }

    fun setConfig(config: String) {
        try {
            siteMap.clear()
            // 配置变了,坏源负缓存失效,允许按新配置立即重试
            negativeUntil.clear()
            val configJo = JSONObject(config)
            val siteList = configJo.getJSONArray("sites")
            for (i in 0 until siteList.length()) {
                val jo = siteList.getJSONObject(i)
                // 按 api+站点 key 索引:同 api 不同 ext/不同站点不再互相覆盖
                val indexKey = jo.optString("api") + "#" + jo.optString("key")
                siteMap[indexKey] = jo
            }
        } catch (e: JSONException) {
            AppLog.e("PythonLoader", e)
        }
    }

    fun setApplication(app: Application): PythonLoader {
        this.app = app
        setSdk(app)
        if (pyInstance == null) {
            try {
                if (!Python.isStarted()) {
                    val platform = AndroidPlatform(app)
                    androidPlatform = platform
                    Python.start(platform)
                }
                val py = Python.getInstance()
                pyInstance = py
                pyApp = py.getModule("app")
            } catch (th: Throwable) {
                throw RuntimeException(th)
            }
        }
        val pyCache = File(app.cacheDir, "py")
        if (!pyCache.exists()) pyCache.mkdirs()
        setPluginConfig(pyCache.absolutePath)
        return this
    }

    private var cache = ""

    fun setPluginConfig(config: String?): PythonLoader {
        cache = if (config == null || config.isEmpty()) {
            ""
        } else if (config.endsWith(File.separator)) {
            config
        } else {
            config + File.separator
        }
        return this
    }

    fun getCachePath(): String {
        return cache
    }

    fun getUrlByApi(api: String): String {
        // 依赖按 api 名查找:同 api 有多个站点时,优先选尚未加载的那个
        for (jo in siteMap.values) {
            if (jo.optString("api") != api) continue
            val key = jo.optString("key")
            val url = jo.optString("ext")
            if (key.isEmpty() || url.isEmpty()) continue
            val loaded = spiders.keys.any { it == key || it.startsWith(key + "#") }
            if (!loaded) return url
        }
        // 全部已加载(或无此 api)时与旧行为一致:不重复下载依赖
        return ""
    }

    fun getSpider(key: String, url: String?): Spider {
        return getSpider(key, url, "")
    }

    fun getSpider(key: String, url: String?, ext: String?): Spider {
        if (app == null) throw Exception("set application first")
        val cacheKey = cacheKey(key, url, ext)
        spiders[cacheKey]?.let {
            PyLog.d("$key :缓存加载成功！")
            return it
        }
        if (isNegative(cacheKey)) return SpiderNull()

        // 按 cacheKey 分锁 + lockInterruptibly:同源并发只 init 一次,后到者等锁后命中缓存;
        // 不同源互不阻塞;调用方超时取消(cancel(true) 中断)时能退出排队,不占线程。
        // 注:调用方 BoundedCall 默认 15 秒与 init 30 秒同预算的问题在调用方一侧,
        // 本层能做的是:排队可中断、init 迟到完成仍入缓存(见 scheduleLateCache)、
        // 失败负缓存避免反复全量重试。彻底分开计时需改各 Loader 的 BoundedCall 包裹范围。
        val lock = creationLocks.computeIfAbsent(cacheKey) { ReentrantLock() }
        try {
            lock.lockInterruptibly()
        } catch (e: InterruptedException) {
            return SpiderNull()
        }
        try {
            spiders[cacheKey]?.let { return it }
            if (isNegative(cacheKey)) return SpiderNull()
            return createSpider(key, cacheKey, url, ext)
        } finally {
            lock.unlock()
        }
    }

    private fun createSpider(key: String, cacheKey: String, url: String?, ext: String?): Spider {
        val startGeneration = generation
        val executor = Executors.newSingleThreadExecutor()
        var future: Future<*>? = null
        var sp: PythonSpider? = null
        try {
            sp = PythonSpider(key, cache)
            val spider: PythonSpider = sp

            future = executor.submit {
                try {
                    spider.init(app, url, ext)
                } catch (e: Exception) {
                    AppLog.e("PythonLoader", e)
                }
            }

            future.get(30, TimeUnit.SECONDS)

            if (startGeneration != generation) return SpiderNull()
            if (!spider.isLoadSuccess()) {
                // 失败不入正缓存,入负缓存 120 秒
                negativeUntil[cacheKey] = System.currentTimeMillis() + NEGATIVE_CACHE_MS
                return SpiderNull()
            }
            spiders[cacheKey] = spider
            negativeUntil.remove(cacheKey)
            return spider
        } catch (e: TimeoutException) {
            PyLog.e("echo-init方法执行超时")
            // init 还在后台跑:先负缓存 60 秒防并发重复 init,迟到成功仍入正缓存并清负缓存
            negativeUntil[cacheKey] = System.currentTimeMillis() + NEGATIVE_CACHE_TIMEOUT_MS
            scheduleLateCache(executor, future, sp, cacheKey, startGeneration)
            return SpiderNull()
        } catch (e: InterruptedException) {
            // 调用方超时取消(BoundedCall 15 秒 cancel)会中断这里的 future.get,
            // init 本身还在 executor 线程上跑。原实现直接丢弃结果,下次访问从零再 init;
            // 现在同样安排迟到入缓存,第二次访问即可命中。不入负缓存(init 可能成功)。
            PyLog.e("echo-init:InterruptedException,等待迟到入缓存")
            // 负缓存 60 秒防 init 未完成期间重复创建;迟到成功入正缓存并清掉它,
            // 正缓存检查在负缓存之前,不会挡住已成功的实例
            negativeUntil[cacheKey] = System.currentTimeMillis() + NEGATIVE_CACHE_TIMEOUT_MS
            scheduleLateCache(executor, future, sp, cacheKey, startGeneration)
            return SpiderNull()
        } catch (e: ExecutionException) {
            PyLog.e("echo-init:ExecutionException")
            negativeUntil[cacheKey] = System.currentTimeMillis() + NEGATIVE_CACHE_MS
            return SpiderNull()
        } finally {
            executor.shutdown()
        }
    }

    private fun scheduleLateCache(
        executor: java.util.concurrent.ExecutorService,
        future: Future<*>?,
        pending: PythonSpider?,
        cacheKey: String,
        startGeneration: Long
    ) {
        try {
            executor.submit {
                try {
                    requireNotNull(future).get()
                    val done = requireNotNull(pending)
                    if (done.isLoadSuccess() && startGeneration == generation) {
                        spiders.putIfAbsent(cacheKey, done)
                        negativeUntil.remove(cacheKey)
                    } else if (startGeneration == generation) {
                        negativeUntil[cacheKey] =
                            System.currentTimeMillis() + NEGATIVE_CACHE_MS
                    }
                } catch (th: Throwable) {
                    AppLog.e("PyLoader", "python spider init failed", th)
                }
            }
        } catch (th: Throwable) {
            AppLog.e("PyLoader", "schedule late cache failed", th)
        }
    }

    fun localProxyUrl(): String {
        return Proxy.getUrl(true)
    }

    fun str2map(header: String?): Map<String, String> {
        val map = HashMap<String, String>()
        if (header == null || header.isEmpty())
            return map
        try {
            val jo = JSONObject(header)
            val it = jo.keys()
            while (it.hasNext()) {
                val key = it.next()
                val value = jo.optString(key)
                map[key] = value
            }
        } catch (e: JSONException) {
            AppLog.e("PythonLoader", e)
        }
        return map
    }

    fun getFileStream(url: String, param: String, header: String): InputStream? {
        val streamCallback = this.streamCallback
        if (streamCallback != null) {
            return streamCallback.get(url, str2map(param), str2map(header))
        } else {
            try {
                val client = HttpClients.defaultClient ?: OkHttp.client()
                val response = client.newCall(getRequest(url, str2map(param), str2map(header))).execute()
                val body = response.body
                if (body != null) return body.byteStream()
                response.close()
                return ByteArrayInputStream(ByteArray(0))
            } catch (e: Exception) {
                return ByteArrayInputStream(ByteArray(0))
            }
        }
    }

    fun getFileString(url: String, header: String): String {
        val stringCallback = this.stringCallback
        return if (stringCallback != null) {
            stringCallback.get(url, str2map(header))
        } else {
            OkHttp.string(url, str2map(header))
        }
    }

    private fun getRequest(url: String, paramsMap: Map<String, String>?, headerMap: Map<String, String>?): Request {
        var httpUrl = url.toHttpUrlOrNull()
        if (httpUrl != null && paramsMap != null && !paramsMap.isEmpty()) {
            val builder = httpUrl.newBuilder()
            for ((key, value) in paramsMap) {
                builder.addQueryParameter(key, value)
            }
            httpUrl = builder.build()
        }
        val builder = Request.Builder()
        if (httpUrl != null) {
            builder.url(httpUrl)
        } else {
            builder.url(url.toHttpUrl())
        }
        if (headerMap != null) {
            for ((key, value) in headerMap) {
                builder.addHeader(key, value)
            }
        }
        return builder.build()
    }

    private var streamCallback: FileStreamCallback? = null
    private var stringCallback: FileStringCallback? = null

    fun setFileStreamCallback(callback: FileStreamCallback?): PythonLoader {
        streamCallback = callback
        return this
    }

    fun setFileStringCallback(callback: FileStringCallback?): PythonLoader {
        stringCallback = callback
        return this
    }

    interface FileStreamCallback {
        fun get(url: String, paramsMap: Map<String, String>?, headerMap: Map<String, String>?): InputStream?
    }

    interface FileStringCallback {
        fun get(url: String, headerMap: Map<String, String>?): String
    }

    companion object {
        // 坏源负缓存 120 秒;init 超时负缓存 60 秒(迟到成功会提前清掉)
        private const val NEGATIVE_CACHE_MS = 120_000L
        private const val NEGATIVE_CACHE_TIMEOUT_MS = 60_000L

        @Volatile
        private var sInstance: PythonLoader? = null

        @JvmStatic
        fun getInstance(): PythonLoader {
            if (sInstance == null) {
                synchronized(PyToast::class.java) {
                    if (sInstance == null) {
                        sInstance = PythonLoader()
                    }
                }
            }
            return requireNotNull(sInstance)
        }
    }
}
