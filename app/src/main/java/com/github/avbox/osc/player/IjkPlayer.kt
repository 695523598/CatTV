package com.github.avbox.osc.player

import android.content.Context
import android.net.Uri
import android.view.Surface
import android.view.SurfaceHolder
import com.github.avbox.osc.player.core.KernelPlayer
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.core.PlaybackStateMachine
import com.github.avbox.osc.player.core.TrackInfo
import com.github.avbox.osc.player.core.TrackInfoBean
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.flow.StateFlow
import tv.danmaku.ijk.media.player.IjkMediaPlayer
import tv.danmaku.ijk.media.player.misc.ITrackInfo

/**
 * IJK 内核：Bilibili ijkplayer 0.8.8（tv.danmaku.ijk.media，阿里云仓库镜像拉取）。
 * 接入现有 KernelPlayer 抽象。注意：ijkplayer 已多年未更新，native 库较老，
 * 16KB page size 设备/新系统上可能加载失败，失败时上层自动回退 Media3。
 */
class IjkPlayer(context: Context) : KernelPlayer() {

    private val appContext: Context = context.applicationContext
    private val stateMachine = PlaybackStateMachine()

    private var player: IjkMediaPlayer? = null
    private var surface: Surface? = null
    private var dataSource: String? = null
    private var headers: Map<String, String>? = null
    private var prepared = false
    private var pendingSpeed = 1f
    private var bufferedPercent = 0

    override val playState: PlayState
        get() = stateMachine.currentState

    override val stateFlow: StateFlow<PlayState>
        get() = stateMachine.state

    override fun initPlayer() {
        try {
            IjkMediaPlayer.loadLibrariesOnce(null)
            val ijk = IjkMediaPlayer()
            player = ijk
            // 硬解优先，失败自动软解；低延迟直播参数适度开启
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-auto-rotate", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-handle-resolution-change", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "opensles", 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "overlay-format", IjkMediaPlayer.SDL_FCC_RV32.toLong())
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "framedrop", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "start-on-prepared", 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "http-detect-range-support", 0L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect", 1L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "timeout", 15000000L)
            ijk.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48L)

            ijk.setOnPreparedListener {
                prepared = true
                stateMachine.onPrepared()
                if (startPosition > 0 && !isStartPositionApplied()) {
                    ijk.seekTo(startPosition)
                    markStartPositionApplied()
                }
                ijk.start()
                stateMachine.onRenderingStart()
                playerEventListener?.onPrepared()
                playerEventListener?.onInfo(MEDIA_INFO_RENDERING_START, 0)
            }
            ijk.setOnCompletionListener {
                stateMachine.onCompletion()
                playerEventListener?.onCompletion()
            }
            ijk.setOnErrorListener { _, what, extra ->
                AppLog.e("echo-ijk error what=$what extra=$extra")
                stateMachine.onError()
                playerEventListener?.onError()
                true
            }
            ijk.setOnInfoListener { _, what, extra ->
                when (what) {
                    IjkMediaPlayer.MEDIA_INFO_BUFFERING_START -> {
                        stateMachine.onBufferingStart()
                        playerEventListener?.onInfo(MEDIA_INFO_BUFFERING_START, bufferedPercent)
                    }
                    IjkMediaPlayer.MEDIA_INFO_BUFFERING_END -> {
                        stateMachine.onBufferingEnd(ijk.isPlaying)
                        playerEventListener?.onInfo(MEDIA_INFO_BUFFERING_END, bufferedPercent)
                    }
                    IjkMediaPlayer.MEDIA_INFO_VIDEO_ROTATION_CHANGED ->
                        playerEventListener?.onInfo(MEDIA_INFO_VIDEO_ROTATION_CHANGED, extra)
                }
                true
            }
            ijk.setOnBufferingUpdateListener { _, percent ->
                bufferedPercent = percent.coerceIn(0, 100)
            }
            ijk.setOnVideoSizeChangedListener { _, width, height, _, _ ->
                if (width > 0 && height > 0) {
                    playerEventListener?.onVideoSizeChanged(width, height)
                }
            }
            surface?.let { if (it.isValid) ijk.setSurface(it) }
            AppLog.i("echo-ijk init ok")
        } catch (t: Throwable) {
            // native 库加载失败时走错误回调，上层回退 Media3
            AppLog.e("echo-ijk init exception: " + t.message)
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
        val ijk = player ?: run {
            stateMachine.onError()
            playerEventListener?.onError()
            return
        }
        val url = dataSource ?: return
        stateMachine.onPrepareRequested()
        try {
            val headerMap = HashMap<String, String>()
            headers?.forEach { (key, value) -> headerMap[key] = value }
            if (headerMap.isEmpty()) {
                ijk.setDataSource(url)
            } else {
                ijk.setDataSource(appContext, Uri.parse(url), headerMap)
            }
            ijk.prepareAsync()
        } catch (t: Throwable) {
            AppLog.e("echo-ijk prepare exception: " + t.message)
            stateMachine.onError()
            playerEventListener?.onError()
        }
    }

    override fun start(): Boolean {
        val ijk = player ?: return false
        if (!stateMachine.currentState.isInPlaybackState) return false
        runCatching { ijk.start() }
        stateMachine.onPlayRequested()
        playerEventListener?.onKernelPlayStateChanged()
        return true
    }

    override fun pause(): Boolean {
        val ijk = player ?: return false
        if (!stateMachine.currentState.isInPlaybackState) return false
        if (!ijk.isPlaying) return false
        runCatching { ijk.pause() }
        stateMachine.onPauseRequested()
        playerEventListener?.onKernelPlayStateChanged()
        return true
    }

    override fun stop(): Boolean {
        val ijk = player ?: return false
        runCatching { ijk.stop() }
        stateMachine.onStopRequested()
        return true
    }

    override fun abortStart() {
        stateMachine.onStartAborted()
    }

    override fun reset() {
        prepared = false
        runCatching { player?.reset() }
        stateMachine.onReset()
    }

    override fun release() {
        val ijk = player
        player = null
        if (ijk != null) {
            runCatching { ijk.stop() }
            runCatching { ijk.release() }
        }
        prepared = false
        stateMachine.onReset()
    }

    override val isPlaying: Boolean
        get() = runCatching { player?.isPlaying }.getOrNull() ?: false

    override fun seekTo(time: Long) {
        if (stateMachine.currentState == PlayState.PAUSED) {
            stateMachine.onSeekWhilePaused()
        }
        runCatching { player?.seekTo(time) }
    }

    override val currentPosition: Long
        get() = runCatching { player?.currentPosition }.getOrNull()?.coerceAtLeast(0L) ?: 0L

    override val duration: Long
        get() = runCatching { player?.duration }.getOrNull()?.coerceAtLeast(0L) ?: 0L

    override val bufferedPercentage: Int
        get() = bufferedPercent

    override fun setSurface(surface: Surface?) {
        this.surface = surface
        runCatching { player?.setSurface(surface) }
    }

    override fun setDisplay(holder: SurfaceHolder?) {
        setSurface(holder?.surface)
        runCatching { player?.setDisplay(holder) }
    }

    override fun clearDisplay() {
        surface = null
        runCatching { player?.setSurface(null) }
    }

    override fun detachVideoSurface() {
        runCatching { player?.setSurface(null) }
    }

    override fun setVolume(leftVolume: Float, rightVolume: Float) {
        runCatching { player?.setVolume(leftVolume, rightVolume) }
    }

    override fun setLooping(isLooping: Boolean) {
        runCatching { player?.isLooping = isLooping }
    }

    override fun setOptions() {
        runCatching { player?.setSpeed(pendingSpeed) }
    }

    override fun setSpeed(speed: Float) {
        pendingSpeed = speed
        runCatching { player?.setSpeed(speed) }
    }

    override val speed: Float
        get() = runCatching { player?.getSpeed() }.getOrNull() ?: pendingSpeed

    override val tcpSpeed: Long
        get() = runCatching { player?.tcpSpeed }.getOrNull() ?: 0L

    override fun getTrackInfo(): TrackInfo {
        val info = TrackInfo()
        val ijk = player ?: return info
        val tracks = runCatching { ijk.trackInfo }.getOrNull() ?: return info
        for ((index, track) in tracks.withIndex()) {
            val bean = TrackInfoBean()
            bean.trackId = index
            bean.index = index
            bean.language = track.language
            bean.selected = runCatching { ijk.getSelectedTrack(track.trackType) == index }.getOrNull() ?: false
            bean.name = listOfNotNull(track.language).joinToString(" ")
                .ifEmpty { "track $index" }
            when (track.trackType) {
                ITrackInfo.MEDIA_TRACK_TYPE_AUDIO -> {
                    bean.type = 1 // C.TRACK_TYPE_AUDIO
                    info.addAudio(bean)
                }
                ITrackInfo.MEDIA_TRACK_TYPE_VIDEO -> {
                    bean.type = 2 // C.TRACK_TYPE_VIDEO
                    info.addVideo(bean)
                }
                ITrackInfo.MEDIA_TRACK_TYPE_TIMEDTEXT,
                ITrackInfo.MEDIA_TRACK_TYPE_SUBTITLE,
                -> {
                    bean.type = 3 // C.TRACK_TYPE_TEXT
                    info.addSubtitle(bean)
                }
            }
        }
        return info
    }

    override fun setTrack(track: TrackInfoBean?) {
        val ijk = player ?: return
        if (track == null) return
        runCatching { ijk.selectTrack(track.trackId) }
    }
}
