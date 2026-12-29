package com.github.avbox.osc.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import com.github.avbox.osc.player.core.KernelPlayer
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.core.PlaybackStateMachine
import com.github.avbox.osc.player.core.TrackInfo
import com.github.avbox.osc.player.core.TrackInfoBean
import com.github.avbox.osc.util.AppLog
import dev.jdtech.mpv.MPVLib
import java.io.File
import kotlinx.coroutines.flow.StateFlow

/**
 * MPV 内核：libmpv（io.github.midasvo:libmpv，Kotlin 包名仍为 dev.jdtech.mpv）。
 *
 * 初始化顺序照上游 mpv-android BaseMPVView / libmpv README：
 * create -> init 前选项（config-dir/缓存目录/gpu-context/hwdec）-> init
 * -> attachSurface -> force-window=yes -> vo=gpu -> loadfile。
 * 旧实现把 vo=gpu 放在 init 前、没有 force-window、surfaceCreated/surfaceChanged
 * 每次都重复 attachSurface，是真机闪退的主要嫌疑；这里对同一 Surface 去重，
 * 换 Surface 先按上游顺序 vo=null/force-window=no/detach 再 attach。
 * 所有 native 调用都兜底：初始化或加载失败走 onError，上层自动回退 Media3，绝不闪退。
 */
class MpvPlayer(context: Context) : KernelPlayer(), MPVLib.EventObserver {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateMachine = PlaybackStateMachine()

    private var mpv: MPVLib? = null
    private var initialized = false
    private var pendingSurface: Surface? = null
    private var attachedSurface: Surface? = null
    private var dataSource: String? = null
    private var headers: Map<String, String>? = null
    private var prepared = false
    private var pendingSpeed = 1f
    private var looping = false
    @Volatile private var released = false
    private var errorReported = false

    override val playState: PlayState
        get() = stateMachine.currentState

    override val stateFlow: StateFlow<PlayState>
        get() = stateMachine.state

    override fun initPlayer() {
        if (mpv != null && initialized) return
        released = false
        errorReported = false
        try {
            val lib = MPVLib.create(appContext)
            if (lib == null) {
                reportError("create returned null")
                return
            }
            mpv = lib
            val configDir = File(appContext.filesDir, "mpv").apply { mkdirs() }
            lib.setOptionString("config", "no")
            lib.setOptionString("config-dir", configDir.absolutePath)
            lib.setOptionString("gpu-shader-cache-dir", appContext.cacheDir.absolutePath)
            lib.setOptionString("icc-cache-dir", appContext.cacheDir.absolutePath)
            lib.setOptionString("gpu-context", "android")
            lib.setOptionString("hwdec", "mediacodec")
            lib.setOptionString("ao", "audiotrack")
            lib.setOptionString("keep-open", "yes")
            lib.setOptionString("input-default-bindings", "no")
            // mpv 0.42 起 https 默认走 libcurl 且 tls-verify=yes、库内无 CA 包，
            // 不关掉会让 https 源全部加载失败；回退 FFmpeg 网络与旧行为一致
            runCatching { lib.setOptionString("curl-enabled", "no") }
            runCatching { lib.setOptionString("tls-verify", "no") }
            runCatching { lib.requestLogMessages("warn") }
            lib.addObserver(this)
            lib.init()
            initialized = true
            runCatching { lib.setOptionString("force-window", "no") }
            runCatching { lib.setOptionString("idle", "once") }
            runCatching { lib.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG) }
            runCatching { lib.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG) }
            pendingSurface?.let { attachSurfaceInternal(it) }
            AppLog.i("echo-mpv init ok")
        } catch (t: Throwable) {
            reportError("init exception: ${t.message}")
            destroyQuietly()
        }
    }

    private fun reportError(reason: String) {
        AppLog.e("echo-mpv error: $reason")
        if (errorReported || released) return
        errorReported = true
        stateMachine.onError()
        playerEventListener?.onError()
    }

    override fun setDataSource(path: String, headers: Map<String, String>?) {
        dataSource = path
        this.headers = headers
        prepared = false
        errorReported = false
        stateMachine.onContentReplaced()
    }

    override fun prepareAsync() {
        val lib = mpv
        if (lib == null || !initialized) {
            reportError("prepare before init")
            return
        }
        val url = dataSource ?: return
        stateMachine.onPrepareRequested()
        try {
            val headerFields = headers?.entries
                ?.filter { it.key.isNotBlank() && !it.key.equals("User-Agent", ignoreCase = true) }
                ?.joinToString(",") { "${it.key}: ${it.value.replace("\\", "\\\\").replace(",", "\\,")}" }
                .orEmpty()
            runCatching { lib.setPropertyString("http-header-fields", headerFields) }
            runCatching {
                lib.setPropertyString(
                    "user-agent",
                    headers?.entries?.firstOrNull { it.key.equals("User-Agent", true) }?.value
                        ?: "Mozilla/5.0",
                )
            }
            if (startPosition > 0) {
                runCatching { lib.setPropertyDouble("start", startPosition / 1000.0) }
                markStartPositionApplied()
            } else {
                runCatching { lib.setPropertyString("start", "none") }
            }
            runCatching { lib.setPropertyDouble("speed", pendingSpeed.toDouble()) }
            runCatching { lib.setPropertyBoolean("pause", false) }
            lib.command(arrayOf("loadfile", url))
        } catch (t: Throwable) {
            reportError("loadfile exception: ${t.message}")
        }
    }

    override fun start(): Boolean {
        val lib = mpv ?: return false
        if (!initialized || !stateMachine.currentState.isInPlaybackState) return false
        runCatching { lib.setPropertyBoolean("pause", false) }
        stateMachine.onPlayRequested()
        playerEventListener?.onKernelPlayStateChanged()
        return true
    }

    override fun pause(): Boolean {
        val lib = mpv ?: return false
        if (!initialized || !stateMachine.currentState.isInPlaybackState) return false
        runCatching { lib.setPropertyBoolean("pause", true) }
        stateMachine.onPauseRequested()
        playerEventListener?.onKernelPlayStateChanged()
        return true
    }

    override fun stop(): Boolean {
        val lib = mpv ?: return false
        if (initialized) runCatching { lib.command(arrayOf("stop")) }
        stateMachine.onStopRequested()
        return true
    }

    override fun abortStart() {
        stateMachine.onStartAborted()
    }

    override fun reset() {
        prepared = false
        if (initialized) runCatching { mpv?.command(arrayOf("stop")) }
        stateMachine.onReset()
    }

    override fun release() {
        released = true
        destroyQuietly()
        prepared = false
        pendingSurface = null
        stateMachine.onReset()
    }

    private fun destroyQuietly() {
        val lib = mpv
        mpv = null
        val wasInitialized = initialized
        initialized = false
        attachedSurface = null
        if (lib != null) {
            runCatching { lib.removeObserver(this) }
            if (wasInitialized) {
                runCatching { lib.setPropertyString("vo", "null") }
                runCatching { lib.setOptionString("force-window", "no") }
                runCatching { lib.detachSurface() }
            }
            runCatching { lib.destroy() }
        }
    }

    override val isPlaying: Boolean
        get() {
            val lib = mpv ?: return false
            if (!initialized || !prepared) return false
            val paused = runCatching { lib.getPropertyBoolean("pause") }.getOrNull() ?: true
            return !paused
        }

    override fun seekTo(time: Long) {
        if (!initialized) return
        if (stateMachine.currentState == PlayState.PAUSED) {
            stateMachine.onSeekWhilePaused()
        }
        runCatching {
            mpv?.command(arrayOf("seek", (time / 1000.0).toString(), "absolute"))
        }
    }

    override val currentPosition: Long
        get() {
            if (!initialized) return 0L
            val pos = runCatching { mpv?.getPropertyDouble("time-pos") }.getOrNull() ?: return 0L
            return (pos * 1000).toLong().coerceAtLeast(0L)
        }

    override val duration: Long
        get() {
            if (!initialized) return 0L
            val dur = runCatching { mpv?.getPropertyDouble("duration") }.getOrNull() ?: return 0L
            return (dur * 1000).toLong().coerceAtLeast(0L)
        }

    override val bufferedPercentage: Int
        get() {
            if (!initialized) return 0
            val value = runCatching { mpv?.getPropertyDouble("cache-buffering-state") }.getOrNull()
            return value?.toInt()?.coerceIn(0, 100) ?: 0
        }

    override fun setSurface(surface: Surface?) {
        if (surface == null || !surface.isValid) {
            pendingSurface = null
            detachSurfaceInternal()
            return
        }
        pendingSurface = surface
        if (initialized) attachSurfaceInternal(surface)
    }

    override fun setDisplay(holder: SurfaceHolder?) {
        // surfaceCreated/surfaceChanged 都会走到这里；同一 Surface 在内部去重
        setSurface(holder?.surface)
    }

    override fun clearDisplay() {
        pendingSurface = null
        detachSurfaceInternal()
    }

    override fun detachVideoSurface() {
        pendingSurface = null
        detachSurfaceInternal()
    }

    private fun attachSurfaceInternal(surface: Surface) {
        val lib = mpv ?: return
        if (!initialized || !surface.isValid) return
        if (attachedSurface === surface) return
        try {
            if (attachedSurface != null) {
                runCatching { lib.setPropertyString("vo", "null") }
                runCatching { lib.setOptionString("force-window", "no") }
                runCatching { lib.detachSurface() }
                attachedSurface = null
            }
            lib.attachSurface(surface)
            attachedSurface = surface
            runCatching { lib.setOptionString("force-window", "yes") }
            runCatching { lib.setPropertyString("vo", "gpu") }
        } catch (t: Throwable) {
            attachedSurface = null
            reportError("attachSurface exception: ${t.message}")
        }
    }

    private fun detachSurfaceInternal() {
        val lib = mpv ?: return
        if (!initialized || attachedSurface == null) return
        attachedSurface = null
        runCatching { lib.setPropertyString("vo", "null") }
        runCatching { lib.setOptionString("force-window", "no") }
        runCatching { lib.detachSurface() }
    }

    override fun setVolume(leftVolume: Float, rightVolume: Float) {
        if (!initialized) return
        val volume = ((leftVolume + rightVolume) / 2f * 100f).coerceIn(0f, 100f)
        runCatching { mpv?.setPropertyDouble("volume", volume.toDouble()) }
    }

    override fun setLooping(isLooping: Boolean) {
        looping = isLooping
        if (!initialized) return
        runCatching { mpv?.setPropertyString("loop-file", if (isLooping) "inf" else "no") }
    }

    override fun setOptions() {
        if (!initialized) return
        runCatching { mpv?.setPropertyDouble("speed", pendingSpeed.toDouble()) }
        setLooping(looping)
    }

    override fun setSpeed(speed: Float) {
        pendingSpeed = speed
        if (!initialized) return
        runCatching { mpv?.setPropertyDouble("speed", speed.toDouble()) }
    }

    override val speed: Float
        get() = pendingSpeed

    override val tcpSpeed: Long
        get() = 0L

    override fun getTrackInfo(): TrackInfo {
        val info = TrackInfo()
        val lib = mpv ?: return info
        if (!initialized) return info
        val count = runCatching { lib.getPropertyInt("track-list/count") }.getOrNull() ?: return info
        for (i in 0 until count) {
            val type = runCatching { lib.getPropertyString("track-list/$i/type") }.getOrNull() ?: continue
            val id = runCatching { lib.getPropertyInt("track-list/$i/id") }.getOrNull() ?: continue
            val title = runCatching { lib.getPropertyString("track-list/$i/title") }.getOrNull()
            val lang = runCatching { lib.getPropertyString("track-list/$i/lang") }.getOrNull()
            val selected = runCatching { lib.getPropertyBoolean("track-list/$i/selected") }.getOrNull() ?: false
            val bean = TrackInfoBean()
            bean.trackId = id
            bean.index = i
            bean.language = lang
            bean.selected = selected
            bean.name = listOfNotNull(title, lang).joinToString(" ").ifEmpty { "$type $id" }
            when (type) {
                "audio" -> {
                    bean.type = 1
                    info.addAudio(bean)
                }
                "video" -> {
                    bean.type = 2
                    info.addVideo(bean)
                }
                "sub" -> {
                    bean.type = 3
                    info.addSubtitle(bean)
                }
            }
        }
        return info
    }

    override fun setTrack(track: TrackInfoBean?) {
        val lib = mpv ?: return
        if (!initialized || track == null) return
        val property = when (track.type) {
            1 -> "aid"
            2 -> "vid"
            3 -> "sid"
            else -> return
        }
        runCatching { lib.setPropertyInt(property, track.trackId) }
    }

    override fun event(eventId: Int) {
        mainHandler.post {
            if (released) return@post
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    prepared = true
                    stateMachine.onPrepared()
                    stateMachine.onRenderingStart()
                    reportVideoSize()
                    playerEventListener?.onPrepared()
                    playerEventListener?.onInfo(MEDIA_INFO_RENDERING_START, 0)
                }
                MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> reportVideoSize()
                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    if (prepared) {
                        stateMachine.onBufferingEnd(isPlaying)
                        playerEventListener?.onInfo(MEDIA_INFO_BUFFERING_END, bufferedPercentage)
                    }
                }
            }
        }
    }

    override fun eventEndFile(reason: Int, error: Int) {
        mainHandler.post {
            if (released) return@post
            when (reason) {
                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF -> {
                    if (!looping) {
                        stateMachine.onCompletion()
                        playerEventListener?.onCompletion()
                    }
                }
                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR -> {
                    reportError("end-file error=$error")
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        mainHandler.post {
            if (released || !prepared) return@post
            when (property) {
                "pause" -> {
                    if (value) {
                        stateMachine.onPauseRequested()
                    } else {
                        stateMachine.onPlayRequested()
                    }
                    playerEventListener?.onKernelPlayStateChanged()
                }
                "paused-for-cache" -> {
                    if (value) {
                        stateMachine.onBufferingStart()
                        playerEventListener?.onInfo(MEDIA_INFO_BUFFERING_START, bufferedPercentage)
                    } else {
                        stateMachine.onBufferingEnd(isPlaying)
                        playerEventListener?.onInfo(MEDIA_INFO_BUFFERING_END, bufferedPercentage)
                    }
                }
            }
        }
    }

    private fun reportVideoSize() {
        val lib = mpv ?: return
        if (!initialized) return
        val width = runCatching { lib.getPropertyInt("video-params/w") }.getOrNull() ?: 0
        val height = runCatching { lib.getPropertyInt("video-params/h") }.getOrNull() ?: 0
        if (width > 0 && height > 0) {
            playerEventListener?.onVideoSizeChanged(width, height)
        }
    }
}
