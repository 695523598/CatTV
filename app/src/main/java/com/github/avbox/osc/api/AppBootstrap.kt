package com.github.avbox.osc.api

import com.github.catvod.Proxy
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.api.ConfigRepository
import com.github.avbox.osc.base.App
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.data.PlaybackPorts
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.server.ControlManager
import com.github.avbox.osc.server.ServerQueryPort
import com.github.avbox.osc.server.ServerQueryPorts
import com.github.avbox.osc.boot.BootGuard
import com.github.avbox.osc.util.KVKeys

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.Probe
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object AppBootstrap {

    sealed interface Boot {
        data object Loading : Boot
        data class Ready(val epoch: Long) : Boot
        data class Error(val msg: String) : Boot
    }

    private val _state = MutableStateFlow<Boot>(Boot.Loading)
    val state: StateFlow<Boot> = _state

    private val subscriptionCidFlow: MutableStateFlow<String> by lazy {
        MutableStateFlow(CurrentSubscription.cid())
    }

    val subscriptionCid: StateFlow<String> get() = subscriptionCidFlow

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bootGeneration = BootGeneration()
    private val initMutex = Mutex()
    private var started = false
    // 后台补拉配置单飞：连点/重复触发不排队积压
    private val configFetchInFlight = AtomicBoolean(false)

    private fun installServerPorts() {
        ServerQueryPorts.ports = object : ServerQueryPort {
            override fun dashData(): String? = App.dashData

            override fun proxyLocal(params: MutableMap<String, String>): Array<Any?>? =
                ApiConfig.get().proxyLocal(params)
        }
        ControlManager.onProxyPortReady = { Proxy.set(it) }
        val startedPort = ControlManager.get().startedPort()
        if (startedPort > 0) Proxy.set(startedPort)
    }

    fun start() {
        if (started) return
        started = true
        installServerPorts()
        val generation = bootGeneration.next()
        scope.launch {
            Probe.trace("boot:bootstrapRepair") { FileUtils.repairBogusNativeLibs() }
            Probe.trace("boot:bootstrapBootGuard") { BootGuard.disableBootLoopingSource() }
            Probe.trace("boot:bootstrapServer") { ControlManager.get().startServer() }
            startInit(forceFresh = false, offline = false, generation = generation)
        }
    }

    /** 旧弹窗「重试」入口保留兼容：改走后台补拉，不弹窗、不堵页面。 */
    fun retry() {
        reloadConfigInBackground()
    }

    /** 旧弹窗「取消」入口保留兼容：页面本来就已先行，无需再做什么。 */
    fun continueOffline() {
        reloadConfigInBackground()
    }

    /**
     * 后台补拉配置（单飞）：先读缓存应用，再联网拉取；
     * 成功后发 Ready 让首页补齐，失败只记日志、不弹窗。
     * 供同地址订阅源列表为空时手动点选、旧 retry 入口共用。
     */
    fun reloadConfigInBackground() {
        // 先占单飞再推进代次：已有补拉在跑时直接返回，
        // 不能把在跑那次的结果作废又不启动新的
        if (!configFetchInFlight.compareAndSet(false, true)) return
        launchConfigFetch(bootGeneration.next(), useCache = false, readCacheFirst = true, flagHeld = true)
    }

    private fun launchConfigFetch(
        generation: Long,
        useCache: Boolean,
        readCacheFirst: Boolean,
        flagHeld: Boolean = false,
    ) {
        if (!flagHeld && !configFetchInFlight.compareAndSet(false, true)) return
        scope.launch {
            try {
                if (readCacheFirst) {
                    try {
                        ApiConfig.get().loadConfigCacheOnly()
                    } catch (th: Throwable) {
                        AppLog.e("AppBootstrap", th)
                    }
                }
                val err = withTimeoutOrNull(30_000) {
                    listOf(ApiConfig.get().loadConfig(useCache))
                }?.first() ?: "配置加载超时"
                if (err == null || err == "-1") {
                    if (bootGeneration.isLatest(generation)) {
                        ApiConfig.get().warmSearchSpiders()
                        SearchSourcesState.refresh()
                        val readyGeneration = bootGeneration.next()
                        _state.value = Boot.Ready(readyGeneration)
                        launchJarInBackground(readyGeneration)
                    }
                } else if (err != "stale") {
                    // 失败不弹窗：页面保持缓存/空状态，用户可从现有入口再试。
                    // 源列表还空着时再发一次 Ready，让首页重新判定成空状态
                    // 停转圈，不能停在加源前的 Loading 状态等退出重进。
                    AppLog.debugI("echo-boot: background config fetch failed: $err")
                    if (bootGeneration.isLatest(generation) &&
                        ApiConfig.get().getSourceBeanList().isEmpty()
                    ) {
                        _state.value = Boot.Ready(bootGeneration.next())
                    }
                }
            } finally {
                configFetchInFlight.set(false)
            }
        }
    }

    /** jar 后台加载，不堵 Ready/首页；失败只提示一次。 */
    private fun launchJarInBackground(generation: Long) {
        if (ApiConfig.get().getSpider().isNullOrEmpty()) return
        scope.launch {
            // jar 下载两路尝试（原 DNS IPv4 优先→系统 DNS 只要 IPv4），
            // 单路 callTimeout 15 秒，等待期限要盖住两路，别先误报超时
            val err = withTimeoutOrNull(35_000) {
                listOf(awaitLoadJar())
            }?.first() ?: "spider jar load timeout"
            if (err.isNullOrEmpty()) {
                ApiConfig.get().warmSearchSpiders()
                // 首页源是蜘蛛源时，配置应用那次 loadHome 往往赶在 jar
                // 下好之前跑、分类先失败；jar 到位后必须再发 Ready 触发
                // loadHome 自动补齐，否则只能退出重进才出内容。
                if (bootGeneration.isLatest(generation) &&
                    ApiConfig.get().homeSourceBean().type == 3
                ) {
                    _state.value = Boot.Ready(bootGeneration.next())
                }
            } else {
                // jar 没下好不弹窗、不飘提示，后台静默；下好自动补齐首页
                AppLog.debugI("echo-boot: jar pending: $err")
            }
        }
    }

    fun onApiUrlChanged() {
        val generation = bootGeneration.next()
        configFetchInFlight.set(false)
        ApiConfig.get().cancelPendingLoads()
        _state.value = Boot.Loading
        AppLog.debugI("echo-switch: request")
        scope.launch {
            val startedAt = System.currentTimeMillis()
            ApiConfig.get().invalidateVodConfig()
            AppLog.debugI("echo-switch: invalidate dt=" + (System.currentTimeMillis() - startedAt) + "ms")
            SearchSourcesState.refresh()
            subscriptionCidFlow.value = CurrentSubscription.cid()
            startInit(forceFresh = true, offline = false, generation = generation)
        }
    }

    fun switchVodSubscription(url: String): Boolean {
        val followLive = ApiConfig.isLiveFollowVod()
        if (ConfigRepository.switchVodSource(url)) {
            ApiConfig.get().invalidateLiveConfig()
            // 同地址但源列表为空（上次没拉到）：手动点选必须能触发重拉，
            // 不能因为地址没变就点不动
            if (ApiConfig.get().getSourceBeanList().isEmpty()) {
                reloadConfigInBackground()
            }
            return followLive
        }
        onApiUrlChanged()
        return followLive
    }

    private fun startInit(forceFresh: Boolean, offline: Boolean, generation: Long = bootGeneration.next()) {
        scope.launch {
            var cacheApplied = false
            initMutex.withLock {
                if (!offline && !bootGeneration.isLatest(generation)) {
                    return@withLock
                }
                // 先用上次成功缓存的配置（不发网络、不排配置队列）；
                // 没缓存也直接 Ready 进现有空状态页。配置拉取失败
                // 永不发 Boot.Error 弹窗堵人，后台补拉成功自动补齐。
                try {
                    cacheApplied = ApiConfig.get().loadConfigCacheOnly() == null
                    AppLog.debugI(
                        "echo-boot: cache config " + if (cacheApplied) "applied" else "unavailable"
                    )
                } catch (th: Throwable) {
                    AppLog.e("AppBootstrap", th)
                }
                if (bootGeneration.isLatest(generation)) {
                    ApiConfig.get().warmSearchSpiders()
                    SearchSourcesState.refresh()
                    _state.value = Boot.Ready(generation)
                }
            }
            if (!bootGeneration.isLatest(generation)) return@launch
            // jar 后台加载，不堵首页；CMS/PY/JS 源先出内容
            launchJarInBackground(generation)
            if (offline || (cacheApplied && !forceFresh)) {
                // 有缓存：后台刷新新配置，有变化自动应用
                scheduleConfigRefresh(generation)
                scheduleLiveConfigRefresh(generation)
            } else {
                // 没缓存或强制刷新：立刻后台拉取（合集子线路有缓存读缓存）
                launchConfigFetch(generation, useCache = !cacheApplied, readCacheFirst = false)
                scheduleLiveConfigRefresh(generation)
            }
        }
    }

    private const val CONFIG_REFRESH_DELAY_MS = 4_000L

    private fun scheduleConfigRefresh(generation: Long) {
        scope.launch {
            delay(CONFIG_REFRESH_DELAY_MS)
            if (!bootGeneration.isLatest(generation)) return@launch
            ApiConfig.get().refreshConfigIfChanged { newBody, oldBody ->
                applyRefreshedConfig(newBody, oldBody, generation)
            }
        }
    }

    private fun scheduleLiveConfigRefresh(generation: Long) {
        scope.launch {
            delay(CONFIG_REFRESH_DELAY_MS)
            if (!bootGeneration.isLatest(generation)) return@launch
            ApiConfig.get().refreshLiveConfigIfChanged()
        }
    }

    private fun applyRefreshedConfig(newBody: String, oldBody: String, generation: Long) {
        scope.launch {
            initMutex.withLock {
                if (!bootGeneration.isLatest(generation)) return@withLock
                // 页面已挂载时延期仅当已有源可用；源为空（首份配置）
                // 必须立刻应用，否则后台拉到的配置永远进不了首页
                if (PlaybackPorts.ports?.hasAttachedPage() == true &&
                    ApiConfig.get().getSourceBeanList().isNotEmpty()
                ) {
                    AppLog.debugI("echo-config-refresh: deferred")
                    return@withLock
                }
                val apiUrl = KV.get(KVKeys.API_URL, "")
                try {
                    ApiConfig.get().applyRefreshedConfig(apiUrl, newBody)
                } catch (th: Throwable) {
                    AppLog.e("AppBootstrap", th)
                    rollbackConfig(apiUrl, oldBody)
                    return@withLock
                }
                if (!ApiConfig.get().getSpider().isNullOrEmpty()) {
                    val jarErr = try {
                        withTimeoutOrNull(20_000) {
                            listOf(awaitLoadJar())
                        }?.first() ?: "jar load timeout"
                    } catch (th: Throwable) {
                        AppLog.e("AppBootstrap", th)
                        "jar load failed"
                    }
                    if (jarErr != null) {
                        // jar 没到位不回滚配置、不堵首页、不弹窗，
                        // 源到位后自动可用
                        AppLog.debugI("echo-config-refresh: jar pending: $jarErr")
                    }
                }
                ApiConfig.get().warmSearchSpiders()
                SearchSourcesState.refresh()
                AppLog.debugI("echo-config-refresh: applied")
                _state.value = Boot.Ready(bootGeneration.next())
            }
        }
    }

    private fun rollbackConfig(apiUrl: String, oldBody: String) {
        if (oldBody.isEmpty()) return
        try {
            ApiConfig.get().restoreConfigCache(apiUrl, oldBody)
            ApiConfig.get().applyRefreshedConfig(apiUrl, oldBody)
            AppLog.debugI("echo-config-refresh: rollback")
        } catch (th: Throwable) {
            AppLog.e("AppBootstrap", th)
        }
    }

    private suspend fun awaitLoadJar(): String? {
        return ApiConfig.get().loadJar(false, ApiConfig.get().getSpider())
    }

}
