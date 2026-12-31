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
                    // 不在这里先发 Ready：等下面拉取+jar 都结束只发
                    // 一次（1.3.35 顺序），避免首页 getSort 赶在
                    // jar 就绪前失败又被单飞合并吞掉补发。
                }
                // 合集配置是两段拉取（合集本身+子线路），每段两路尝试
                // 最长约 20 秒，还要排单线程配置队列；30 秒期限会先超时
                // 取消协程，配置随后在执行器线程迟到应用却没人发 Ready，
                // 首页停在空状态只能退出重进。期限放宽盖住两段拉取。
                val err = withTimeoutOrNull(90_000) {
                    listOf(ApiConfig.get().loadConfig(useCache))
                }?.first() ?: "配置加载超时"
                if (ApiConfig.get().getSourceBeanList().isNotEmpty()) {
                    // 源已经进来就必须发 Ready 让首页重新判定，不管这次
                    // 拉取是成功、超时后迟到应用、还是应用后存缓存报错；
                    // 也不看代次：代次被后续触发推进时吞掉 Ready，
                    // 首页会一直停在加源前的空状态（点卡片也救不回来）
                    if (err != null && err != "-1") {
                        AppLog.debugI("echo-boot: config applied despite fetch err: $err")
                    }
                    ApiConfig.get().warmSearchSpiders()
                    SearchSourcesState.refresh()
                    // 恢复 1.3.35 顺序：jar 装载完才发 Ready，首页
                    // getSort 只发一次且赶在 jar 就绪之后。旧路先发
                    // Ready、jar 后台到位再补发，1.3.43 单飞合并把
                    // jar 那次 Ready 合并掉，第一次赶在 jar 前失败的
                    // 分类再没人重拉，首页一直转圈。
                    awaitJarBounded()
                    _state.value = Boot.Ready(bootGeneration.next())
                } else if (bootGeneration.isLatest(generation)) {
                    // 失败不弹窗：源列表还空着时再发一次 Ready，让首页
                    // 重新判定成空状态停转圈，不能停在加源前的 Loading
                    // 状态等退出重进。err=="-1" 是没配置地址，同样处理。
                    if (err != null && err != "-1") {
                        AppLog.debugI("echo-boot: background config fetch failed: $err")
                    }
                    _state.value = Boot.Ready(bootGeneration.next())
                }
            } finally {
                configFetchInFlight.set(false)
            }
        }
    }

    /**
     * 等 jar 装载（有硬期限）：1.3.35 是配置→jar→Ready 顺序执行，
     * 首页只在全部就绪后加载一次，所以稳。期限盖住两路下载尝试，
     * 超时/失败静默放行发 Ready（不弹窗、不堵死），jar 源后续
     * 冷启动或手动点接口时再补。
     */
    private suspend fun awaitJarBounded() {
        if (ApiConfig.get().getSpider().isNullOrEmpty()) return
        val err = withTimeoutOrNull(25_000) {
            listOf(awaitLoadJar())
        }?.first() ?: "spider jar load timeout"
        if (!err.isNullOrEmpty()) {
            AppLog.debugI("echo-boot: jar pending: $err")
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

    /**
     * 配置在上层协程超时/取消后才迟到应用时（ConfigLoader 回调发现
     * 续体已取消），补发 Ready 让首页重新判定；不补发的话源明明
     * 已经进来，首页却停在空状态，只能退出重进。
     */
    fun onConfigAppliedLate() {
        if (ApiConfig.get().getSourceBeanList().isEmpty()) return
        ApiConfig.get().warmSearchSpiders()
        SearchSourcesState.refresh()
        scope.launch {
            awaitJarBounded()
            _state.value = Boot.Ready(bootGeneration.next())
        }
    }

    /**
     * 手动点选当前接口时让首页按现有源列表重新判定：源已进来就
     * 直接发 Ready 补齐（此前同地址+源非空直接 return，首页状态
     * 过期时点卡片完全没用）；源还空着才后台重拉。
     */
    fun refreshHomeFromCurrentConfig() {
        if (ApiConfig.get().getSourceBeanList().isNotEmpty()) {
            onConfigAppliedLate()
        } else {
            reloadConfigInBackground()
        }
    }

    fun switchVodSubscription(url: String): Boolean {
        val followLive = ApiConfig.isLiveFollowVod()
        if (ConfigRepository.switchVodSource(url)) {
            ApiConfig.get().invalidateLiveConfig()
            // 同地址手动点选必须能让首页重新判定/重拉，
            // 不能因为地址没变就点不动
            refreshHomeFromCurrentConfig()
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
                // 先用上次成功缓存的配置（不发网络、不排配置队列）
                try {
                    cacheApplied = ApiConfig.get().loadConfigCacheOnly() == null
                    AppLog.debugI(
                        "echo-boot: cache config " + if (cacheApplied) "applied" else "unavailable"
                    )
                } catch (th: Throwable) {
                    AppLog.e("AppBootstrap", th)
                }
            }
            if (!bootGeneration.isLatest(generation)) return@launch
            // 恢复 1.3.35 加载顺序：配置（无缓存/强制刷新时联网拉，
            // 有硬期限）→ jar 装载（有硬期限）→ 只发一次 Ready。
            // 1.3.37 起改成缓存先行立刻 Ready + 配置/jar 后台补发，
            // 首页 getSort 赶在 jar/新配置就绪前先失败，后续 Ready
            // 又被单飞合并/代次吞掉，内容永远出不来、一直转圈。
            // 失败仍不发 Boot.Error 弹窗：期限到就发 Ready 进
            // 空状态/缓存首页，后台刷新继续补。
            if (!offline && (!cacheApplied || forceFresh)) {
                if (configFetchInFlight.compareAndSet(false, true)) {
                    try {
                        val err = withTimeoutOrNull(60_000) {
                            listOf(ApiConfig.get().loadConfig(!cacheApplied))
                        }?.first() ?: "配置加载超时"
                        if (err != null && err != "-1") {
                            AppLog.debugI("echo-boot: config fetch err: $err")
                        }
                    } finally {
                        configFetchInFlight.set(false)
                    }
                }
            }
            if (!bootGeneration.isLatest(generation)) return@launch
            awaitJarBounded()
            if (!bootGeneration.isLatest(generation)) return@launch
            ApiConfig.get().warmSearchSpiders()
            SearchSourcesState.refresh()
            _state.value = Boot.Ready(generation)
            if (offline || (cacheApplied && !forceFresh)) {
                scheduleConfigRefresh(generation)
            }
            scheduleLiveConfigRefresh(generation)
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
