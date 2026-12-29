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
import kotlinx.coroutines.flow.StateFlow

/**
 * MPV 内核：基于 libmpv-android（dev.jdtech.mpv:libmpv）。
 * 接入现有 KernelPlayer 抽象，控制层（播放/暂停/seek/倍速/音轨/字幕轨）走同一套接口。
 * MPV 自带解码与字幕渲染，Anime4K/隧道等 Media3 专属功能在此内核下不生效（降级不崩）。
 */
class MpvPlayer(context: Context) : KernelPlayer(), MPVLib.EventObserver {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateMachine = PlaybackStateMachine()

    private var mpv: MPVLib? = null
    private var surface: Surface? = null
    private var dataSource: String? = null
    private var headers: Map<String, String>? = null
    private var prepared = false
    private var pendingSpeed = 1f
    private var looping = false
    private var released = false

    override val playState: PlayState
        get() = stateMachine.currentState

    override val stateFlow: StateFlow<PlayState>
        get() = stateMachine.state

    override fun initPlayer() {
        released = false
        try {
            val lib = MPVLib.create(appContext)
            if (lib == null) {
                AppLog.e("echo-mpv create failed")
                stateMachine.onError()
                playerEventListener?.onError()
                return
            }
            mpv = lib
            // 渲染与硬解：gpu + android 上下文，mediacodec-copy 兼容性最好
            lib.setOptionString("vo", "gpu")
            lib.setOptionString("gpu-context", "android")
            lib.setOptionString("hwdec", "mediacodec-copy")
            lib.setOptionString("ao", "audiotrack")
            lib.setOptionString("keep-open", "yes")
            lib.setOptionString("input-default-bindings", "no")
            lib.requestLogMessages("warn")
            lib.addObserver(this)
            lib.init()
            surface?.let { if (it.isValid) lib.attachSurface(it) }
            lib.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            lib.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            AppLog.i("echo-mpv init ok")
        } catch (t: Throwable) {
            // native 库加载失败（架构/16KB 页等）时走错误回调，上层回退 Media3
            AppLog.e("echo-mpv init exception: " + t.message)
            stateMachine.onError()
            playerEventListener?.onError()
        }
    }

    override fun setDataSource(path: String, headers: Map<String, String>?) {
        dataSource = path
        this.headers = headers
        prepared = false
        stateMachine.onContentReplaced()
    }

    override fun prepareAsync() {
        val lib = mpv ?: run {
            stateMachine.onError()
            playerEventListener?.onError()
            return
        }
        val url = dataSource ?: return
        stateMachine.onPrepareRequested()
        // 请求头：mpv 用 http-header-fields 选项，逗号分隔的 "K: V" 列表
        val headerFields = headers?.entries
            ?.filter { it.key.isNotBlank() }
            ?.joinToString(",") { "${it.key}: ${it.value}" }
            .orEmpty()
        runCatching { lib.setPropertyString("http-header-fields", headerFields) }
        runCatching { lib.setPropertyString("user-agent", headers?.get("User-Agent") ?: "Mozilla/5.0") }
        if (startPosition > 0) {
            runCatching { lib.setPropertyDouble("start", startPosition / 1000.0) }
            markStartPositionApplied()
        }
        runCatching { lib.setPropertyBoolean("pause", false) }
        runCatching { lib.command(arrayOf("loadfile", url)) }
            .onFailure {
                stateMachine.onError()
                playerEventListener?.onError()
            }
    }

    override fun start(): Boolean {
        val lib = mpv ?: return false
        if (!stateMachine.currentState.isInPlaybackState) return false
        runCatching { lib.setPropertyBoolean("pause", false) }
        stateMachine.onPlayRequested()
        playerEventListener?.onKernelPlayStateChanged()
        return true
    }

    override fun pause(): Boolean {
        val lib = mpv ?: return false
        if (!stateMachine.currentState.isInPlaybackState) return false
        runCatching { lib.setPropertyBoolean("pause", true) }
        stateMachine.onPauseRequested()
        playerEventListener?.onKernelPlayStateChanged()
        return true
    }

    override fun stop(): Boolean {
        val lib = mpv ?: return false
        runCatching { lib.command(arrayOf("stop")) }
        stateMachine.onStopRequested()
        return true
    }

    override fun abortStart() {
        stateMachine.onStartAborted()
    }

    override fun reset() {
        prepared = false
        runCatching { mpv?.command(arrayOf("stop")) }
        stateMachine.onReset()
    }

    override fun release() {
        released = true
        val lib = mpv
        mpv = null
        if (lib != null) {
            runCatching { lib.removeObserver(this) }
            runCatching { lib.detachSurface() }
            runCatching { lib.destroy() }
        }
        prepared = false
        stateMachine.onReset()
    }

    override val isPlaying: Boolean
        get() {
            val lib = mpv ?: return false
            if (!prepared) return false
            val paused = runCatching { lib.getPropertyBoolean("pause") }.getOrNull() ?: true
            return !paused
        }

    override fun seekTo(time: Long) {
        if (stateMachine.currentState == PlayState.PAUSED) {
            stateMachine.onSeekWhilePaused()
        }
        runCatching {
            mpv?.command(arrayOf("seek", (time / 1000.0).toString(), "absolute"))
        }
    }

    override val currentPosition: Long
        get() {
            val pos = runCatching { mpv?.getPropertyDouble("time-pos") }.getOrNull() ?: return 0L
            return (pos * 1000).toLong().coerceAtLeast(0L)
        }

    override val duration: Long
        get() {
            val dur = runCatching { mpv?.getPropertyDouble("duration") }.getOrNull() ?: return 0L
            return (dur * 1000).toLong().coerceAtLeast(0L)
        }

    override val bufferedPercentage: Int
        get() {
            val value = runCatching { mpv?.getPropertyDouble("cache-buffering-state") }.getOrNull()
            return value?.toInt()?.coerceIn(0, 100) ?: 0
        }

    override fun setSurface(surface: Surface?) {
        this.surface = surface
        val lib = mpv ?: return
        if (surface != null && surface.isValid) {
            runCatching { lib.attachSurface(surface) }
        } else {
            runCatching { lib.detachSurface() }
        }
    }

    override fun setDisplay(holder: SurfaceHolder?) {
        setSurface(holder?.surface)
    }

    override fun clearDisplay() {
        surface = null
        runCatching { mpv?.detachSurface() }
    }

    override fun detachVideoSurface() {
        runCatching { mpv?.detachSurface() }
    }

    override fun setVolume(leftVolume: Float, rightVolume: Float) {
        val volume = ((leftVolume + rightVolume) / 2f * 100f).coerceIn(0f, 100f)
        runCatching { mpv?.setPropertyDouble("volume", volume.toDouble()) }
    }

    override fun setLooping(isLooping: Boolean) {
        looping = isLooping
        runCatching { mpv?.setPropertyString("loop-file", if (isLooping) "inf" else "no") }
    }

    override fun setOptions() {
        // MPV 选项已在 initPlayer 设置；这里同步倍速/循环的待生效值
        runCatching { mpv?.setPropertyDouble("speed", pendingSpeed.toDouble()) }
        setLooping(looping)
    }

    override fun setSpeed(speed: Float) {
        pendingSpeed = speed
        runCatching { mpv?.setPropertyDouble("speed", speed.toDouble()) }
    }

    override val speed: Float
        get() = runCatching { mpv?.getPropertyDouble("speed") }.getOrNull()?.toFloat() ?: pendingSpeed

    override val tcpSpeed: Long
        get() = 0L

    override fun getTrackInfo(): TrackInfo {
        val info = TrackInfo()
        val lib = mpv ?: return info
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
                    bean.type = 1 // C.TRACK_TYPE_AUDIO
                    info.addAudio(bean)
                }
                "video" -> {
                    bean.type = 2 // C.TRACK_TYPE_VIDEO
                    info.addVideo(bean)
                }
                "sub" -> {
                    bean.type = 3 // C.TRACK_TYPE_TEXT
                    info.addSubtitle(bean)
                }
            }
        }
        return info
    }

    override fun setTrack(track: TrackInfoBean?) {
        val lib = mpv ?: return
        if (track == null) return
        val property = when (track.type) {
            1 -> "aid"
            2 -> "vid"
            3 -> "sid"
            else -> return
        }
        runCatching { lib.setPropertyInt(property, track.trackId) }
    }

    // ---- MPV 事件（native 线程回调，统一切回主线程） ----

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
                    AppLog.e("echo-mpv end-file error=$error")
                    stateMachine.onError()
                    playerEventListener?.onError()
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
        val width = runCatching { lib.getPropertyInt("video-params/w") }.getOrNull() ?: 0
        val height = runCatching { lib.getPropertyInt("video-params/h") }.getOrNull() ?: 0
        if (width > 0 && height > 0) {
            playerEventListener?.onVideoSizeChanged(width, height)
        }
    }
}
