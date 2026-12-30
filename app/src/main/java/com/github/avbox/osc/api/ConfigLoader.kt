package com.github.avbox.osc.api

import android.net.Uri
import android.os.Environment
import android.text.TextUtils

import com.github.avbox.osc.R
import com.github.avbox.osc.base.App
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.io.LocalSourceTree
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.ApiLineSignal
import com.github.avbox.osc.boot.BootGuard
import com.github.avbox.osc.data.PlaybackPorts
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.MD5
import com.github.avbox.osc.util.PermissionHelper
import com.github.avbox.osc.util.PySourcePack

import java.io.File
import java.net.InetAddress
import java.util.ArrayList
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.function.Supplier

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class ConfigLoader(private val owner: ApiConfig) {
    private val configLoadExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val activeFetches = ConcurrentHashMap<String, okhttp3.Call>()

    // 加载代次令牌：新一次加载作废排队中的旧任务，旧 Runnable 执行前
    // 查令牌过期直接丢弃，避免连点重试在单线程队列里越排越堵。
    private val vodLoadToken = java.util.concurrent.atomic.AtomicLong(0)
    private val liveLoadToken = java.util.concurrent.atomic.AtomicLong(0)

    suspend fun loadConfig(useCache: Boolean): String? =
        suspendCancellableCoroutine { cont ->
            val token = vodLoadToken.incrementAndGet()
            // 上层超时/取消时把正在跑的网络 Call 一并取消，释放单线程队列
            cont.invokeOnCancellation { cancelFetch(KIND_VOD) }
            configLoadExecutor.execute(Runnable {
                if (token != vodLoadToken.get()) {
                    if (cont.isActive) cont.resume("stale")
                    return@Runnable
                }
                runLoadConfig(useCache, object : ApiConfig.LoadConfigCallback {
                    override fun success() {
                        // 超时取消后迟到回调不重复 resume（旧版会抛 IllegalState）；
                        // 但配置已经应用进源列表，必须补发 Ready 让首页
                        // 重新判定，否则首页停在空状态只能退出重进
                        if (cont.isActive) cont.resume(null)
                        else AppBootstrap.onConfigAppliedLate()
                    }

                    override fun error(msg: String?) {
                        if (cont.isActive) cont.resume(msg)
                        // 迟到报错但源已应用（如应用后存缓存失败）同样补发
                        else if (owner.getSourceBeanList().isNotEmpty()) {
                            AppBootstrap.onConfigAppliedLate()
                        }
                    }
                }, loadToken = token)
            })
        }

    /**
     * 只用上次成功缓存的配置进首页（离线兜底），不发网络请求。
     * 直接在调用线程执行，不排 configLoadExecutor 的队——
     * 前一次拉取挂住时队列被占，排队等它等于继续卡死。
     * 返回 null 表示缓存配置已应用；"-1" 表示没有可用缓存。
     */
    fun loadConfigCacheOnly(): String? {
        var result: String? = "-1"
        runLoadConfig(true, object : ApiConfig.LoadConfigCallback {
            override fun success() {
                result = null
            }

            override fun error(msg: String?) {
                result = msg ?: "-1"
            }
        }, cacheOnly = true)
        return result
    }

    fun cancelVodFetches() {
        cancelFetch(KIND_VOD)
        cancelFetch(KIND_REFRESH)
    }

    private fun cancelFetch(kind: String) {
        val call = activeFetches.remove(kind) ?: return
        AppLog.debugI("echo-switch: cancel " + kind + " fetch")
        call.cancel()
    }

    private fun isStaleFetch(apiUrl: String): Boolean = apiUrl != KV.get(KVKeys.API_URL, "")

    private inline fun <T> guarded(callback: ApiConfig.LoadConfigCallback, messageRes: Int, block: () -> T): T? {
        return try {
            block()
        } catch (th: Throwable) {
            AppLog.e("ApiConfig", th)
            callback.error(ApiConfig.str(messageRes).ifEmpty { th.toString() })
            null
        }
    }

    private fun runLoadConfig(
        useCache: Boolean,
        callback: ApiConfig.LoadConfigCallback,
        cacheOnly: Boolean = false,
        loadToken: Long = -1L,
    ) {
        val apiUrl = guarded(callback, R.string.toast_config_parse_failed) { KV.get(KVKeys.API_URL, "") } ?: return
        if (apiUrl.isEmpty()) {
            callback.error("-1")
            return
        }
        val cache = guarded(callback, R.string.toast_config_parse_failed) {
            File(requireNotNull(App.getInstance()) { "app instance not ready" }.getFilesDir().getAbsolutePath() + "/" + MD5.encode(apiUrl))
        } ?: return
        if (useCache && cache.exists() && isRemoteSource(apiUrl)) {
            try {
                val json = readConfigFile(cache)
                if (switchApiCollectionIfNeeded(apiUrl, json)) {
                    runLoadConfig(true, callback, cacheOnly, loadToken)
                    return
                }
                clearApiLinesIfUnmatched(apiUrl)
                owner.parseJson(apiUrl, json)
                callback.success()
                return
            } catch (th: Throwable) {
                // 坏缓存清掉按无缓存降级：离线模式直接报无缓存，
                // 联网模式落到下面拉新配置，不拿坏缓存反复堵人
                AppLog.e("ApiConfig", th)
                cache.delete()
            }
        }
        val resolved = guarded(callback, R.string.toast_config_parse_failed) {
            ConfigParser.configUrl(apiUrl, Supplier { ApiConfig.localFileBase() })
        } ?: return
        val configUrl = resolved.url
        val configKey = resolved.key
        if (cacheOnly) {
            // 离线兜底模式没有可用缓存（或缓存是合集且子线路无缓存）：
            // 不发网络请求，明确告诉上层无缓存，避免弹窗后继续卡死
            callback.error("-1")
            return
        }

        fetchConfigAsync(apiUrl, configUrl, configKey, KIND_VOD, loadToken, object : ConfigFetchCallback {
            override fun success(body: String) {
                if (isStaleFetch(apiUrl)) {
                    AppLog.debugI("echo-switch: drop stale config fetch")
                    callback.error("stale")
                    return
                }
                try {
                    if (switchApiCollectionIfNeeded(apiUrl, body)) {
                        FileUtils.saveCache(cache, body)
                        runLoadConfig(true, callback, cacheOnly, loadToken)
                        return
                    }
                    clearApiLinesIfUnmatched(apiUrl)
                    owner.parseJson(apiUrl, body)
                    FileUtils.saveCache(cache, body)
                    callback.success()
                } catch (th: Throwable) {
                    AppLog.e("ApiConfig", th)
                    callback.error(ApiConfig.str(R.string.toast_config_parse_failed))
                }
            }

            override fun error(error: String?) {
                if (isStaleFetch(apiUrl)) {
                    AppLog.debugI("echo-switch: drop stale config fetch")
                    callback.error("stale")
                    return
                }
                if (isLocalSourceUnreadable(apiUrl)) {
                    callback.error(localSourceUnreadableMsg())
                    return
                }
                if (isLocalSourceMissing(apiUrl)) {
                    callback.error(localSourceMissingMsg())
                    return
                }
                if (cache.exists()) {
                    try {
                        val json = readConfigFile(cache)
                        if (switchApiCollectionIfNeeded(apiUrl, json)) {
                            runLoadConfig(true, callback, cacheOnly, loadToken)
                            return
                        }
                        clearApiLinesIfUnmatched(apiUrl)
                        owner.parseJson(apiUrl, json)
                        callback.success()
                        return
                    } catch (th: Throwable) {
                        AppLog.e("ApiConfig", th)
                        cache.delete()
                    }
                }
                callback.error(ApiConfig.str(R.string.toast_config_fetch_failed, error))
            }
        })
    }

    fun refreshIfChanged(onChanged: (String, String) -> Unit) {
        configLoadExecutor.execute(Runnable {
            try {
                val apiUrl = KV.get(KVKeys.API_URL, "")
                if (!isRemoteSource(apiUrl)) {
                    AppLog.debugI("echo-config-refresh: skip local")
                    return@Runnable
                }
                val app = App.getInstance() ?: return@Runnable
                val cache = File(app.getFilesDir().getAbsolutePath() + "/" + MD5.encode(apiUrl))
                val previous = if (cache.exists()) readConfigFile(cache) else ""
                val resolved = ConfigParser.configUrl(apiUrl, Supplier { ApiConfig.localFileBase() })
                fetchConfigAsync(apiUrl, resolved.url, resolved.key, KIND_REFRESH, -1L, object : ConfigFetchCallback {
                    override fun success(body: String) {
                        if (isStaleFetch(apiUrl)) {
                            AppLog.debugI("echo-config-refresh: drop stale")
                            return
                        }
                        if (ConfigContentDiff.isSame(body, previous)) {
                            AppLog.debugI("echo-config-refresh: unchanged")
                            return
                        }
                        AppLog.debugI("echo-config-refresh: changed " + previous.length + "->" + body.length)
                        FileUtils.saveCache(cache, body)
                        onChanged(body, previous)
                    }

                    override fun error(error: String?) {
                        AppLog.debugI("echo-config-refresh: failed " + error)
                    }
                })
            } catch (th: Throwable) {
                AppLog.debugI("echo-config-refresh: error " + th.message)
            }
        })
    }

    fun refreshLiveIfChanged() {
        configLoadExecutor.execute(Runnable {
            try {
                val liveApiUrl = ApiConfig.effectiveLiveUrl()
                if (ApiConfig.isLiveFollowVod() || !isRemoteSource(liveApiUrl)) {
                    AppLog.debugI("echo-live-refresh: skip follow-vod-or-local")
                    return@Runnable
                }
                val app = App.getInstance() ?: return@Runnable
                val cache = File(app.getFilesDir().getAbsolutePath() + "/" + MD5.encode(liveApiUrl))
                val previous = if (cache.exists()) readConfigFile(cache) else ""
                val resolved = ConfigParser.configUrl(liveApiUrl, Supplier { ApiConfig.localFileBase() })
                fetchConfigAsync(liveApiUrl, resolved.url, resolved.key, KIND_LIVE_REFRESH, -1L, object : ConfigFetchCallback {
                    override fun success(body: String) {
                        try {
                            if (liveApiUrl != KV.get(KVKeys.LIVE_API_URL, "")) {
                                AppLog.debugI("echo-live-refresh: drop stale")
                                return
                            }
                            if (switchLiveApiCollectionIfNeeded(liveApiUrl, body)) {
                                FileUtils.saveCache(cache, body)
                                return
                            }
                            if (ConfigContentDiff.isSame(body, previous)) {
                                AppLog.debugI("echo-live-refresh: unchanged")
                                return
                            }
                            FileUtils.saveCache(cache, body)
                            if (PlaybackPorts.ports?.hasAttachedPage() == true) {
                                AppLog.debugI("echo-live-refresh: deferred, page attached")
                                return
                            }
                            try {
                                owner.parseLiveConfigContent(liveApiUrl, body)
                            } catch (th: Throwable) {
                                AppLog.e("ApiConfig", th)
                                AppLog.debugI("echo-live-refresh: parse failed, restore old cache")
                                if (previous.isNotEmpty()) FileUtils.saveCache(cache, previous)
                                return
                            }
                            if (!owner.hasLiveConfigResult()) {
                                AppLog.debugI("echo-live-refresh: parse empty, restore old cache")
                                if (previous.isNotEmpty()) FileUtils.saveCache(cache, previous)
                                return
                            }
                            AppLog.debugI("echo-live-refresh: changed " + previous.length + "->" + body.length)
                            owner.loadedLiveConfigUrl = liveApiUrl
                        } catch (th: Throwable) {
                            AppLog.e("ApiConfig", th)
                        }
                    }

                    override fun error(error: String?) {
                        AppLog.debugI("echo-live-refresh: failed " + error)
                    }
                })
            } catch (th: Throwable) {
                AppLog.debugI("echo-live-refresh: error " + th.message)
            }
        })
    }

    fun applyRefreshed(apiUrl: String, body: String) {
        clearApiLinesIfUnmatched(apiUrl)
        owner.parseJson(apiUrl, body)
    }

    fun restoreCache(apiUrl: String, body: String) {
        if (body.isEmpty()) return
        val app = App.getInstance() ?: return
        FileUtils.saveCache(File(app.getFilesDir().getAbsolutePath() + "/" + MD5.encode(apiUrl)), body)
    }

    suspend fun loadLiveConfig(useCache: Boolean): String? = suspendCancellableCoroutine { cont ->
        val token = liveLoadToken.incrementAndGet()
        cont.invokeOnCancellation { cancelFetch(KIND_LIVE) }
        configLoadExecutor.execute(Runnable {
            if (token != liveLoadToken.get()) {
                if (cont.isActive) cont.resume("stale")
                return@Runnable
            }
            runLoadLiveConfig(useCache, object : ApiConfig.LoadConfigCallback {
                override fun success() {
                    if (cont.isActive) cont.resume(null)
                }

                override fun error(msg: String?) {
                    if (cont.isActive) cont.resume(msg)
                }
            })
        })
    }

    private fun runLoadLiveConfig(useCache: Boolean, callback: ApiConfig.LoadConfigCallback) {
        val apiUrl = guarded(callback, R.string.toast_live_config_parse_failed) { ApiConfig.effectiveLiveUrl() } ?: return
        if (apiUrl.isEmpty()) {
            AppLog.e("echo-live-config-fail url=empty")
            callback.error("-1")
            return
        }
        val liveApiUrl = apiUrl
        val resolvedLive = guarded(callback, R.string.toast_live_config_parse_failed) {
            ConfigParser.configUrl(liveApiUrl, Supplier { ApiConfig.localFileBase() })
        } ?: return
        val liveApiConfigUrl = resolvedLive.url
        val liveConfigKey = resolvedLive.key
        val live_cache = guarded(callback, R.string.toast_live_config_parse_failed) {
            File(requireNotNull(App.getInstance()) { "app instance not ready" }.getFilesDir().getAbsolutePath() + "/" + MD5.encode(liveApiUrl))
        } ?: return
        AppLog.i("echo-load live config " + liveApiUrl)
        if (useCache && live_cache.exists() && isRemoteSource(liveApiUrl)) {
            try {
                val json = readConfigFile(live_cache)
                if (switchLiveApiCollectionIfNeeded(liveApiUrl, json)) {
                    runLoadLiveConfig(true, callback)
                    return
                }
                clearLiveApiLinesIfUnmatched(liveApiUrl)
                owner.parseLiveConfigContent(liveApiUrl, json)
                if (owner.hasLiveConfigResult()) {
                    owner.loadedLiveConfigUrl = liveApiUrl
                    callback.success()
                    return
                }
            } catch (th: Throwable) {
                AppLog.e("ApiConfig", th)
                live_cache.delete()
            }
        }
        fetchConfigAsync(liveApiUrl, liveApiConfigUrl, liveConfigKey, KIND_LIVE, -1L, object : ConfigFetchCallback {
            override fun success(body: String) {
                try {
                    if (switchLiveApiCollectionIfNeeded(liveApiUrl, body)) {
                        FileUtils.saveCache(live_cache, body)
                        runLoadLiveConfig(true, callback)
                        return
                    }
                    clearLiveApiLinesIfUnmatched(liveApiUrl)
                    owner.parseLiveConfigContent(liveApiUrl, body)
                    if (!owner.hasLiveConfigResult()) {
                        AppLog.e("echo-live-config-empty url=$liveApiUrl")
                        callback.error(ApiConfig.str(R.string.toast_live_config_parse_failed))
                        return
                    }
                    owner.loadedLiveConfigUrl = liveApiUrl
                    FileUtils.saveCache(live_cache, body)
                    callback.success()
                } catch (th: Throwable) {
                    AppLog.e("ApiConfig", th)
                    callback.error(ApiConfig.str(R.string.toast_live_config_parse_failed))
                }
            }

            override fun error(error: String?) {
                if (isLocalSourceUnreadable(liveApiUrl)) {
                    callback.error(localSourceUnreadableMsg())
                    return
                }
                if (isLocalSourceMissing(liveApiUrl)) {
                    callback.error(localSourceMissingMsg())
                    return
                }
                if (live_cache.exists()) {
                    try {
                        val json = readConfigFile(live_cache)
                        if (switchLiveApiCollectionIfNeeded(liveApiUrl, json)) {
                            runLoadLiveConfig(true, callback)
                            return
                        }
                        clearLiveApiLinesIfUnmatched(liveApiUrl)
                        owner.parseLiveConfigContent(liveApiUrl, json)
                        if (owner.hasLiveConfigResult()) {
                            owner.loadedLiveConfigUrl = liveApiUrl
                            callback.success()
                            return
                        }
                    } catch (th: Throwable) {
                        AppLog.e("ApiConfig", th)
                        live_cache.delete()
                    }
                }
                AppLog.e("echo-live-config-fail url=$liveApiUrl err=$error")
                callback.error(ApiConfig.str(R.string.toast_live_config_fetch_failed))
            }
        })
    }

    private fun localSourceUnreadableMsg(): String {
        return ApiConfig.str(R.string.toast_local_source_unreadable)
    }

    private fun localSourceMissingMsg(): String {
        return ApiConfig.str(R.string.toast_local_source_missing)
    }

    private fun isLocalSourceUnreadable(apiUrl: String): Boolean {
        val path = localSourcePath(apiUrl)
        if (path == null) return false
        val app = requireNotNull(App.getInstance()) { "app instance not ready" }
        if (LocalSourceTree.serves(app, path)) return false
        return !PermissionHelper.isStorageGranted(app) && !File(path).canRead()
    }

    private fun isLocalSourceMissing(apiUrl: String): Boolean {
        val path = localSourcePath(apiUrl)
        if (path == null) return false
        val app = requireNotNull(App.getInstance()) { "app instance not ready" }
        if (LocalSourceTree.serves(app, path)) return false
        return !File(path).exists()
    }

    private fun isRemoteSource(apiUrl: String?): Boolean {
        return apiUrl != null && (apiUrl.startsWith("http://") || apiUrl.startsWith("https://"))
    }

    private fun localSourcePath(apiUrl: String?): String? {
        if (apiUrl == null) return null
        var url = apiUrl
        val pk = url.indexOf(";pk;")
        if (pk >= 0) url = url.substring(0, pk)
        val query = url.indexOf('?')
        if (query >= 0) url = url.substring(0, query)
        if (url.startsWith("clan://localhost/")) {
            return Environment.getExternalStorageDirectory().getAbsolutePath() +
                    "/" + Uri.decode(url.substring("clan://localhost/".length))
        }
        if (url.startsWith("file://")) {
            return Uri.decode(url.substring("file://".length))
        }
        return null
    }

    private fun firstUsableApiLine(apiLines: ArrayList<String>): String {
        for (line in apiLines) {
            val url = HistoryHelper.apiLineUrl(line)
            if (!TextUtils.isEmpty(url) && !BootGuard.isDisabledSource(url)) {
                return url
            }
        }
        return ""
    }

    private fun switchApiCollectionIfNeeded(apiUrl: String, jsonStr: String): Boolean {
        val apiLines = ConfigParser.parseApiCollection(jsonStr)
        if (apiLines.isEmpty()) {
            return false
        }
        val firstApi = firstUsableApiLine(apiLines)
        if (TextUtils.isEmpty(firstApi) || firstApi == apiUrl) {
            return false
        }
        KV.put(KVKeys.API_LINE_LIST, apiLines)
        KV.put(KVKeys.API_LINE_SOURCE, apiUrl)
        KV.put(KVKeys.API_URL, firstApi)
        HistoryHelper.setApiHistory(apiUrl)
        owner.invalidateVodConfig()
        val liveApiUrl = KV.get(KVKeys.LIVE_API_URL, "")
        if (TextUtils.isEmpty(liveApiUrl) || liveApiUrl == apiUrl) {
            KV.put(KVKeys.LIVE_API_URL, firstApi)
            HistoryHelper.setLiveApiHistory(firstApi)
            HistoryHelper.clearLiveApiLineList()
        }
        ApiLineSignal.notifyChanged()
        return true
    }

    private fun switchLiveApiCollectionIfNeeded(apiUrl: String, jsonStr: String): Boolean {
        val apiLines = ConfigParser.parseApiCollection(jsonStr)
        if (apiLines.isEmpty()) {
            return false
        }
        val firstApi = firstUsableApiLine(apiLines)
        if (TextUtils.isEmpty(firstApi) || firstApi == apiUrl) {
            return false
        }
        KV.put(KVKeys.LIVE_API_LINE_LIST, apiLines)
        KV.put(KVKeys.LIVE_API_LINE_SOURCE, apiUrl)
        val followLive = ApiConfig.isLiveFollowVod()
        KV.put(KVKeys.LIVE_API_URL, firstApi)
        if (followLive) {
            KV.put(KVKeys.API_URL, firstApi)
            HistoryHelper.setApiHistory(firstApi)
        }
        HistoryHelper.setLiveApiHistory(apiUrl)
        owner.loadedLiveConfigUrl = ""
        owner.clearLiveConfigResult()
        owner.clearLiveHosts()
        ApiLineSignal.notifyChanged()
        return true
    }

    private fun clearLiveApiLinesIfUnmatched(apiUrl: String) {
        if (TextUtils.isEmpty(apiUrl)) return
        if (!HistoryHelper.isLiveApiLineUrl(apiUrl) && !HistoryHelper.isLiveApiLineSource(apiUrl)) {
            HistoryHelper.clearLiveApiLineList()
        }
    }

    private fun clearApiLinesIfUnmatched(apiUrl: String) {
        val apiLines: ArrayList<String> = KV.get(KVKeys.API_LINE_LIST, ArrayList<String>())
        if (apiLines.isEmpty()) {
            return
        }
        for (apiLine in apiLines) {
            if (apiUrl == HistoryHelper.apiLineUrl(apiLine)) {
                return
            }
        }
        HistoryHelper.clearApiLineList()
    }

    private interface ConfigFetchCallback {
        fun success(body: String)

        fun error(error: String?)
    }

    /**
     * DNS 包装：IPv4 排前面（或只要 IPv4）。
     * 根因：自定义 DNS（DoH/hosts 映射）可能只给 IPv6 或把 v6 排最前，
     * 直连网络 v6 路由不通时 OkHttp 逐个 v6 路由各等满
     * connectTimeout，轮不到 v4 就被 callTimeout/上层期限截断，
     * 表现为「failed to connect to /2606:4700:... after 10000ms」。
     * 没有 v4 结果时原样返回，避免把能通的纯 v6 站点弄成解析失败。
     */
    private fun ipv4Dns(base: okhttp3.Dns, ipv4Only: Boolean): okhttp3.Dns = object : okhttp3.Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val all = base.lookup(hostname)
            // 排序逻辑与全 App 共用 OkDns 助手，避免两份拷贝漂移
            return if (ipv4Only) com.github.catvod.net.OkDns.ipv4Only(all)
                   else com.github.catvod.net.OkDns.ipv4First(all)
        }
    }

    private fun fetchConfigAsync(
        apiUrl: String,
        requestUrl: String,
        configKey: String?,
        kind: String,
        loadToken: Long,
        callback: ConfigFetchCallback,
    ) {
        configLoadExecutor.execute(Runnable {
            // 排队期间已被更新一次加载作废：直接丢弃，不再白跑一趟网络
            // 占单线程队列（连点重试越排越堵的根源之一）
            if (loadToken >= 0 && loadToken != vodLoadToken.get()) {
                callback.error("stale")
                return@Runnable
            }
            var result = ""
            var error: String? = ""
            // 两次尝试：1) 原 DNS 但 IPv4 优先；2) 连接类失败时换系统 DNS 只要 IPv4
            // （绕开 DoH 只给 v6 / hosts 把域名钉死在 v6 的情况）。
            // HTTP 状态错误说明已经连上服务器，不重试；被取消不重试。
            for (attempt in 1..2) {
                var response: okhttp3.Response? = null
                var call: okhttp3.Call? = null
                var httpError = false
                try {
                    val request = okhttp3.Request.Builder()
                            .url(requestUrl)
                            .build()
                    var client: okhttp3.OkHttpClient? = HttpClients.defaultClient
                    if (client == null) client = com.github.catvod.net.OkHttp.client()
                    val dns = if (attempt == 1) ipv4Dns(client.dns, ipv4Only = false)
                              else ipv4Dns(okhttp3.Dns.SYSTEM, ipv4Only = true)
                    // 配置拉取单次期限 10 秒、连接 5 秒：v6 路由不通时快速失败换路，
                    // 慢滴响应不占死单线程配置队列
                    val configCall = client.newBuilder()
                        .dns(dns)
                        .connectTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                        .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                        .retryOnConnectionFailure(true)
                        .build()
                        .newCall(request)
                    call = configCall
                    activeFetches[kind] = configCall
                    response = configCall.execute()
                    if (!response.isSuccessful) {
                        error = "HTTP " + response.code
                        httpError = true
                    } else if (response.body == null) {
                        error = "empty body"
                        httpError = true
                    } else {
                        val bodyBytes = response.body.bytes()
                        val declaredCharset = response.body.contentType()?.charset()?.name()
                        val bodyText = ConfigParser.decodeConfigBytes(bodyBytes, declaredCharset)
                        result = requireNotNull(ApiConfig.FindResult(bodyText, configKey)) { "find result failed" }
                        val packedPy = PySourcePack.packUrl(apiUrl, result)
                        if (packedPy != null) result = packedPy
                        if (apiUrl.startsWith("clan")) {
                            result = ConfigParser.clanContentFix(ConfigParser.clanToAddress(apiUrl, Supplier { ApiConfig.localFileBase() }), result)
                        }
                        result = ConfigParser.fixContentPath(apiUrl, result, Supplier { ApiConfig.localFileBase() })
                        error = ""
                    }
                } catch (th: Throwable) {
                    error = th.message
                    if (TextUtils.isEmpty(error)) error = th.toString()
                } finally {
                    if (call != null && activeFetches[kind] === call) activeFetches.remove(kind)
                    if (response != null) SpiderLoader.closeQuietly(response.body)
                }
                if (TextUtils.isEmpty(error) || httpError) break
                if (call?.isCanceled() == true) break
                if (attempt == 1) {
                    AppLog.debugI("echo-config-fetch: attempt1 failed (" + error + "), retry system-dns ipv4-only")
                    error = ""
                }
            }
            val finalResult = result
            val finalError = error
            if (TextUtils.isEmpty(finalError)) {
                callback.success(finalResult)
            } else {
                callback.error(finalError)
            }
        })
    }

    private fun readConfigFile(f: File): String {
        // 缓存回读同样走 UTF-8/GBK 探测,不再硬编码 UTF-8 把 GBK config 读成乱码
        return ConfigParser.decodeConfigBytes(f.readBytes(), null)
    }

    private companion object {
        private const val KIND_VOD = "vod"
        private const val KIND_REFRESH = "refresh"
        private const val KIND_LIVE = "live"
        private const val KIND_LIVE_REFRESH = "live_refresh"
    }
}
