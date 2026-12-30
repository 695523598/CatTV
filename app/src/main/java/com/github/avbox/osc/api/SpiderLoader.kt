package com.github.avbox.osc.api

import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Base64

import com.github.catvod.crawler.JarLoader
import com.github.catvod.crawler.JsLoader
import com.github.catvod.crawler.Spider
import com.github.catvod.crawler.python.IPyLoader
import com.github.avbox.osc.R
import com.github.avbox.osc.base.App
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.boot.BootGuard
import com.github.avbox.osc.util.DefaultConfig
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.util.MD5
import com.github.avbox.osc.util.RegexUtils
import com.google.gson.JsonObject

import org.json.JSONObject

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.HashSet
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class SpiderLoader {

    private fun str(resId: Int, vararg args: Any?): String {
        val app = App.getInstance()
        return if (app == null) "" else LanguageManager.localized(app).getString(resId, *args)
    }

    private val jarLoader = JarLoader()
    private val jsLoader = JsLoader()
    private val pyLoader: IPyLoader = com.github.catvod.crawler.pyLoader()
    private val jarLoadExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val jarLoadEpoch = LoadEpoch()

    @Volatile
    private var activeJarCall: okhttp3.Call? = null

    private val danmuSearchExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val warmedSearchSpiderKeys: MutableSet<String> = HashSet()
    private val userAgent = "okhttp/3.15"

    var spider: String? = null
    var liveSpider: String = ""
    var currentLiveSpider: String? = null
        private set
    var currentPyKey: String? = ""
    var currentLivePyKey: String? = ""
        private set
    var jarCache: String = "true"

    suspend fun loadJar(useCache: Boolean, spider: String): String? = suspendCancellableCoroutine { cont ->
        loadJar(useCache, spider, object : ApiConfig.LoadConfigCallback {
            override fun success() {
                if (cont.isActive) cont.resume(null)
            }

            override fun error(msg: String?) {
                if (cont.isActive) cont.resume(msg)
            }
        }, 0, jarLoadEpoch.current())
    }

    fun invalidateJarLoads() {
        jarLoadEpoch.next()
        val call = activeJarCall
        if (call != null) {
            AppLog.debugI("echo-switch: cancel jar download")
            call.cancel()
        }
    }

    private fun isJarLoadStale(epoch: Long): Boolean = jarLoadEpoch.isStale(epoch)

    private interface JarLoadCallback {
        fun complete(success: Boolean)
    }

    private interface JarDownloadCallback {
        fun complete(file: File?, error: String?)
    }

    private fun loadJarAsync(file: File?, callback: JarLoadCallback, epoch: Long) {
        jarLoadExecutor.execute(Runnable {
            if (isJarLoadStale(epoch)) {
                AppLog.debugI("echo-switch: drop stale jar load")
                mainHandler.post(Runnable {
                    callback.complete(false)
                })
                return@Runnable
            }
            if (file != null) BootGuard.onJarLoadStart(file.absolutePath, BootGuard.SCOPE_VOD)
            var success = false
            try {
                success = file != null && file.exists() && jarLoader.load(file.absolutePath)
            } catch (th: Throwable) {
                AppLog.e("echo---jar Loader threw exception: " + th.message)
            }
            if (success) BootGuard.scheduleStableRunReset()
            val result = success
            mainHandler.post(Runnable {
                callback.complete(result)
            })
        })
    }

    // jar 下载 DNS 包装：与配置拉取一致，IPv4 排前面或只要 IPv4，
    // 无 v4 结果时原样返回，不弄坏纯 v6 地址。
    private fun ipv4Dns(base: okhttp3.Dns, ipv4Only: Boolean): okhttp3.Dns = object : okhttp3.Dns {
        override fun lookup(hostname: String): List<java.net.InetAddress> {
            val all = base.lookup(hostname)
            return if (ipv4Only) com.github.catvod.net.OkDns.ipv4Only(all)
                   else com.github.catvod.net.OkDns.ipv4First(all)
        }
    }

    private fun downloadJarAsync(url: String, isJarInImg: Boolean, cache: File, callback: JarDownloadCallback, epoch: Long) {
        jarLoadExecutor.execute(Runnable {
            if (isJarLoadStale(epoch)) {
                AppLog.debugI("echo-switch: drop stale jar download")
                mainHandler.post(Runnable {
                    callback.complete(null, "stale")
                })
                return@Runnable
            }
            var result: File? = null
            var error: String? = ""
            val temp = File(cache.absolutePath + ".tmp")
            // 两次尝试与配置拉取一致：1) 原 DNS 但 IPv4 优先；
            // 2) 连接类失败换系统 DNS 只要 IPv4。单路 connect 5 秒/
            // read 10 秒/call 15 秒，慢路快速失败换路，不再无期限
            // 挂在单线程 jar 队列里等到上层报 load timeout。
            // HTTP 状态错误说明已连上服务器，不重试；被取消不重试。
            for (attempt in 1..2) {
                var response: okhttp3.Response? = null
                var inputStream: InputStream? = null
                var outputStream: FileOutputStream? = null
                var call: okhttp3.Call? = null
                var httpError = false
                try {
                    val cacheDir = cache.parentFile
                    if (cacheDir != null && !cacheDir.exists()) cacheDir.mkdirs()
                    if (temp.exists()) temp.delete()
                    val request = okhttp3.Request.Builder()
                            .url(url)
                            .header("User-Agent", userAgent)
                            .build()
                    var client: okhttp3.OkHttpClient? = HttpClients.defaultClient
                    if (client == null) client = com.github.catvod.net.OkHttp.client()
                    val dns = if (attempt == 1) ipv4Dns(client.dns, ipv4Only = false)
                              else ipv4Dns(okhttp3.Dns.SYSTEM, ipv4Only = true)
                    val jarCall = client.newBuilder()
                        .dns(dns)
                        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                        .callTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                        .retryOnConnectionFailure(true)
                        .build()
                        .newCall(request)
                    call = jarCall
                    activeJarCall = jarCall
                    response = jarCall.execute()
                    if (!response.isSuccessful) {
                        error = "HTTP " + response.code
                        httpError = true
                    } else if (response.body == null) {
                        error = "empty body"
                        httpError = true
                    } else if (isJarInImg) {
                        val respData = response.body.string()
                        AppLog.i("echo---jar Response: " + respData)
                        val imgJar = getImgJar(respData)
                        if (imgJar == null || imgJar.size == 0) {
                            error = "empty img jar"
                            httpError = true
                        } else {
                            val output = FileOutputStream(temp)
                            outputStream = output
                            output.write(imgJar)
                            output.flush()
                            closeQuietly(output)
                            outputStream = null
                            result = replaceCache(temp, cache)
                            error = ""
                        }
                    } else {
                        val input = response.body.byteStream()
                        inputStream = input
                        val output = FileOutputStream(temp)
                        outputStream = output
                        val buffer = ByteArray(16384)
                        var bytesRead = input.read(buffer)
                        while (bytesRead != -1) {
                            output.write(buffer, 0, bytesRead)
                            bytesRead = input.read(buffer)
                        }
                        output.flush()
                        closeQuietly(output)
                        outputStream = null
                        result = replaceCache(temp, cache)
                        error = ""
                    }
                } catch (th: Throwable) {
                    error = th.message
                    if (error.isNullOrEmpty()) error = th.toString()
                } finally {
                    if (call != null && activeJarCall === call) activeJarCall = null
                    closeQuietly(inputStream)
                    closeQuietly(outputStream)
                    if (response != null) closeQuietly(response.body)
                    if (result == null && temp.exists()) temp.delete()
                }
                if (result != null || httpError) break
                if (call?.isCanceled() == true || isJarLoadStale(epoch)) break
                if (attempt == 1) {
                    AppLog.debugI("echo---jar download attempt1 failed (" + error + "), retry system-dns ipv4-only")
                    error = ""
                }
            }
            if (isJarLoadStale(epoch)) {
                AppLog.debugI("echo-switch: discard stale jar download")
                result = null
                error = "stale"
            }
            val finalResult = result
            val finalError = error
            mainHandler.post(Runnable {
                callback.complete(finalResult, finalError)
            })
        })
    }

    private fun replaceCache(temp: File, cache: File): File {
        if (cache.exists() && !cache.delete()) {
            AppLog.i("echo---delete old jar cache failed:" + cache.absolutePath)
        }
        if (!temp.renameTo(cache)) {
            FileUtils.copyFile(temp, cache)
            temp.delete()
        }
        return cache
    }

    private fun getImgJar(body: String): ByteArray? {
        val pattern = RegexUtils.getPattern("[A-Za-z0-9]{8}\\*\\*")
        val matcher = pattern.matcher(body)
        var body = body
        if (matcher.find()) {
            body = body.substring(body.indexOf(matcher.group()) + 10)
            return Base64.decode(body, Base64.DEFAULT)
        }
        return "".toByteArray(Charset.defaultCharset())
    }

    private fun loadJar(useCache: Boolean, spider: String, callback: ApiConfig.LoadConfigCallback, retryCount: Int, epoch: Long) {
        if (isJarLoadStale(epoch)) {
            AppLog.debugI("echo-switch: abort stale jar load")
            callback.error(str(R.string.toast_jar_load_failed))
            return
        }
        val urls = RegexUtils.getPattern(";md5;").split(spider)
        var jarUrl = urls[0]
        val md5 = if (urls.size > 1) urls[1].trim { it <= ' ' } else ""
        val cache = File(requireNotNull(App.getInstance()) { "app instance not ready" }.getFilesDir().getAbsolutePath() + "/csp/" + MD5.string2MD5(jarUrl) + ".jar")

        if (BootGuard.isJarDisabled(cache.absolutePath)) {
            AppLog.i("echo-boot-guard: skip disabled jar " + cache.absolutePath)
            callback.success()
            return
        }

        if (!md5.isEmpty() || useCache) {
            if (cache.exists() && (useCache || MD5.fileMd5(cache).equals(md5, ignoreCase = true))) {
                if (cache.exists()) {
                    loadJarAsync(cache, object : JarLoadCallback {
                        override fun complete(success: Boolean) {
                            if (success) {
                                callback.success()
                            } else {
                                callback.error(str(R.string.toast_jar_load_failed))
                            }
                        }
                    }, epoch)
                    return
                }
                if (jarLoader.load(cache.absolutePath)) {
                    callback.success()
                } else {
                    callback.error(str(R.string.toast_jar_load_failed))
                }
                return
            }
        } else {
            if (jarCache.toBoolean() && cache.exists() && !FileUtils.isWeekAgo(cache)) {
                AppLog.i("echo-load jar jarCache:" + jarUrl)
                if (cache.exists()) {
                    loadJarAsync(cache, object : JarLoadCallback {
                        override fun complete(success: Boolean) {
                            if (success) {
                                callback.success()
                            } else {
                                loadJar(false, spider, callback, retryCount, epoch)
                            }
                        }
                    }, epoch)
                    return
                }
                if (jarLoader.load(cache.absolutePath)) {
                    callback.success()
                    return
                }
            }
        }

        val isJarInImg = jarUrl.startsWith("img+")
        jarUrl = jarUrl.replace("img+", "")
        AppLog.i("echo-load jar start:" + jarUrl)
        val requestUrl = jarUrl
        if (retryCount == 0 && cache.exists()) {
            // 有缓存 jar 先装载可用，后台再下载更新，不堵首页；
            // md5 不匹配/缓存过期也不等下载，jar 源到位后自动切新版
            loadJarAsync(cache, object : JarLoadCallback {
                override fun complete(success: Boolean) {
                    if (isJarLoadStale(epoch)) {
                        callback.error(str(R.string.toast_jar_load_failed))
                        return
                    }
                    if (success) {
                        callback.success()
                        downloadJarAsync(requestUrl, isJarInImg, cache, object : JarDownloadCallback {
                            override fun complete(file: File?, error: String?) {
                                if (file == cache) {
                                    loadJarAsync(file, object : JarLoadCallback {
                                        override fun complete(success: Boolean) {
                                            AppLog.i("echo---jar background update load=" + success)
                                        }
                                    }, epoch)
                                }
                            }
                        }, epoch)
                    } else {
                        // 缓存 jar 坏了：删掉走正常下载装载
                        if (cache.exists()) cache.delete()
                        downloadAndLoadJar(spider, requestUrl, isJarInImg, cache, callback, retryCount, epoch)
                    }
                }
            }, epoch)
            return
        }
        downloadAndLoadJar(spider, requestUrl, isJarInImg, cache, callback, retryCount, epoch)
    }

    private fun downloadAndLoadJar(
        spider: String,
        requestUrl: String,
        isJarInImg: Boolean,
        cache: File,
        callback: ApiConfig.LoadConfigCallback,
        retryCount: Int,
        epoch: Long,
    ) {
            downloadJarAsync(requestUrl, isJarInImg, cache, object : JarDownloadCallback {
                private fun retryLoad(reason: String): Boolean {
                    if (retryCount >= LOAD_JAR_MAX_RETRY) return false
                    if (isJarLoadStale(epoch)) {
                        AppLog.debugI("echo-switch: abort stale jar retry")
                        return false
                    }
                    if (cache.exists() && !cache.delete()) {
                        AppLog.i("echo---delete bad jar cache failed:" + cache.absolutePath)
                    }
                    AppLog.i("echo---retry load jar reason:" + reason + " url:" + requestUrl + " retry:" + (retryCount + 1))
                    loadJar(false, spider, callback, retryCount + 1, epoch)
                    return true
                }

                override fun complete(file: File?, error: String?) {
                    if (file == cache) {
                        loadJarAsync(file, object : JarLoadCallback {
                            override fun complete(success: Boolean) {
                                if (success) {
                                    AppLog.i("echo---load-jar-success")
                                    callback.success()
                                } else {
                                    AppLog.e("echo---jar Loader returned false")
                                    if (retryLoad("loader_false")) return
                                    callback.error(str(R.string.toast_jar_load_failed))
                                }
                            }
                        }, epoch)
                        return
                    }
                    if (!TextUtils.isEmpty(error)) {
                        AppLog.i("echo---jar Request failed: " + error)
                    }
                    if (cache.exists()) {
                        loadJarAsync(cache, object : JarLoadCallback {
                            override fun complete(success: Boolean) {
                                if (success) {
                                    callback.success()
                                } else {
                                    if (retryLoad("request_error")) return
                                    callback.error(str(R.string.toast_network_error))
                                }
                            }
                        }, epoch)
                        return
                    }
                    // 下载已在 downloadJarAsync 内换路试过两路，
                    // 不再整轮重下载占单线程 jar 队列
                    callback.error(str(R.string.toast_network_error))
                }
            }, epoch)
    }

    fun getCSP(sourceBean: SourceBean): Spider {
        val api = sourceBean.api ?: ""
        if (api.endsWith(".js") || api.contains(".js?")) {
            currentPyKey = ""
            return jsLoader.getSpider(sourceBean.key, sourceBean.api, sourceBean.ext, sourceBean.jar)
        } else if (api.contains(".py")) {
            currentPyKey = sourceBean.key
            pyLoader.setRecentPyKey(currentPyKey)
            return pyLoader.getSpider(requireNotNull(sourceBean.key) { "source key missing" }, sourceBean.api, sourceBean.ext)
        } else {
            currentPyKey = ""
            return jarLoader.getSpider(sourceBean.key, sourceBean.api, sourceBean.ext, sourceBean.jar)
        }
    }

    fun pySpider(key: String?, api: String?, ext: String?): Spider {
        val keyValue = requireNotNull(key) { "py spider key missing" }
        val result = pyLoader.getSpider(keyValue, api, ext)
        pyLoader.setRecentPyKey(keyValue)
        return result
    }

    fun setLiveJar(liveJar: String) {
        if (liveJar.contains(".py")) {
            val key = requireNotNull(MD5.string2MD5(liveJar)) { "md5 of live jar failed" }
            currentLivePyKey = key
            pyLoader.getSpider(key, liveJar, "")
            pyLoader.setRecentPyKey(currentLivePyKey)
        } else if (liveJar.contains(".js")) {
            jsLoader.getSpider(MD5.string2MD5(liveJar), liveJar, "", "")
        } else {
            val jarUrl = if (!liveJar.isEmpty()) liveJar else liveSpider
            jarLoader.setRecentJarKey(MD5.string2MD5(jarUrl))
        }
        currentLiveSpider = liveJar
    }

    fun getPyCSP(url: String): Spider {
        val key = requireNotNull(MD5.string2MD5(url)) { "md5 of live url failed" }
        currentLivePyKey = key
        currentLiveSpider = url
        return pyLoader.getSpider(key, url, "")
    }

    fun getJsCSP(url: String): Spider {
        currentLiveSpider = url
        return jsLoader.getSpider(MD5.string2MD5(url), url, "", "")
    }

    fun getLiveCSP(url: String): Spider {
        return if (url.contains(".js")) getJsCSP(url) else getPyCSP(url)
    }

    fun loadLiveSpider(api: String, jarUrl: String, livesOBJ: JsonObject) {
        AppLog.i("echo-liveApi1" + api)
        if (api.contains(".py")) {
            AppLog.i("echo-pyLoader.getSpider")
            val ext = liveExt(livesOBJ)
            val key = requireNotNull(MD5.string2MD5(api)) { "md5 of live api failed" }
            currentLivePyKey = key
            currentLiveSpider = api
            pyLoader.getSpider(key, api, ext)
        } else if (api.contains(".js")) {
            AppLog.i("echo-jsLoader.getSpider")
            val ext = liveExt(livesOBJ)
            currentLiveSpider = api
            jsLoader.getSpider(MD5.string2MD5(api), api, ext, jarUrl)
        }
        if (!jarUrl.isEmpty() && !isLiveSpiderApi(api)) {
            jarLoader.loadLiveJar(jarUrl)
            if (TextUtils.isEmpty(currentLiveSpider)) {
                currentLiveSpider = jarUrl
            }
        } else if (!liveSpider.isEmpty() && !isLiveSpiderApi(api)) {
            jarLoader.loadLiveJar(liveSpider)
            if (TextUtils.isEmpty(currentLiveSpider)) {
                currentLiveSpider = liveSpider
            }
        }
    }

    private fun liveExt(livesOBJ: JsonObject): String {
        if (livesOBJ.has("ext") && (livesOBJ.get("ext").isJsonObject || livesOBJ.get("ext").isJsonArray)) {
            return livesOBJ.get("ext").toString()
        }
        return DefaultConfig.safeJsonString(livesOBJ, "ext", "")
    }

    fun resetCurrentLiveSpider() {
        currentLiveSpider = ""
        currentLivePyKey = ""
    }

    fun markWarmed(warmKey: String): Boolean {
        synchronized(warmedSearchSpiderKeys) {
            return warmedSearchSpiderKeys.add(warmKey)
        }
    }

    fun proxyInvokeJar(param: Map<String, String>): Array<Any?>? {
        return jarLoader.proxyInvoke(param)
    }

    fun proxyInvokeJs(param: Map<String, String>): Array<Any?>? {
        return jsLoader.proxyInvoke(param)
    }

    fun proxyInvokePy(param: Map<String, String>, pyKey: String?): Array<Any?>? {
        return pyLoader.proxyInvoke(param, pyKey)
    }

    fun jsonExt(key: String, jxs: LinkedHashMap<String, String>, url: String): JSONObject? {
        return jarLoader.jsonExt(key, jxs, url)
    }

    fun jsonExtMix(flag: String, key: String, name: String, jxs: LinkedHashMap<String, HashMap<String, String>>, url: String): JSONObject? {
        return jarLoader.jsonExtMix(flag, key, name, jxs, url)
    }

    fun searchDanmuUi(name: String, episode: String, longClick: Boolean) {
        danmuSearchExecutor.execute(Runnable {
            try {
                jarLoader.searchDanmuUi(name, episode, longClick)
            } catch (th: Throwable) {
                AppLog.e("ApiConfig searchDanmuUi error: " + th.message)
                AppLog.e("SpiderLoader", th)
            }
        })
    }

    fun hasDanmuSearchUi(): Boolean {
        return jarLoader.hasDanmuSearchUi()
    }

    fun clearJarLoader() {
        jarLoader.clear()
    }

    fun clearLoader() {
        invalidateJarLoads()
        val startedAt = System.currentTimeMillis()
        jarLoader.clear()
        val jarDone = System.currentTimeMillis()
        pyLoader.clear()
        val pyDone = System.currentTimeMillis()
        jsLoader.clear()
        val jsDone = System.currentTimeMillis()
        synchronized(warmedSearchSpiderKeys) {
            warmedSearchSpiderKeys.clear()
        }
        AppLog.debugI(
            "echo-switch: clear jar=" + (jarDone - startedAt) + "ms py=" + (pyDone - jarDone) +
                "ms js=" + (jsDone - pyDone) + "ms"
        )
    }

    fun clearSpiderCache() {
        currentPyKey = ""
        currentLivePyKey = ""
        currentLiveSpider = ""
        clearLoader()
    }

    companion object {
        private const val LOAD_JAR_MAX_RETRY = 1

        @JvmStatic
        fun closeQuietly(closeable: Closeable?) {
            try {
                if (closeable != null) closeable.close()
            } catch (ignored: Throwable) {
                AppLog.d("ApiConfig", "close failed")
            }
        }

        @JvmStatic
        fun isLiveSpiderApi(api: String): Boolean {
            return api.contains(".py") || api.contains(".js")
        }
    }
}
