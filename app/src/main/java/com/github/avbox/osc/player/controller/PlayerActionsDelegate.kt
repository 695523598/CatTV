package com.github.avbox.osc.player.controller

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.media3.common.C
import com.github.avbox.osc.R
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.player.ExoPlayer
import com.github.avbox.osc.player.state.LockVisibility
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.SelectDialogState
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.util.AppLog
import org.json.JSONException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SEEK_MAX = 1000

internal class PlayerActionsDelegate(private val host: VideoPlayerController) : PlayerActions {

    private val idleHideMillis = 10000L

    private var keySeekProgress = 0

    private val keySeekCommitRunnable by lazy { Runnable { commitKeySeek() } }

    fun cancelKeySeekCommit() {
        host.uiHandler.removeCallbacks(keySeekCommitRunnable)
    }

    override fun toggleControls() {
        if (!host.state.controlsVisible) showBottom() else hideBottom()
    }

    private fun showBottom() {
        applyShowBottom()
    }

    fun applyShowBottom() {
        host.updateDanmuSearchBtnState()
        host.state.updateControlsVisible(true)
        host.state.updateTopLeftVisible(true)
        host.state.updateTopRightVisible(true)
        host.state.updateNetSpeedTopRightVisible(true)
        host.state.updateSysTimeVisible(true)
        host.state.updateBackVisible(!host.state.isPortrait)
        host.showLockView()
        keepControlsAlive()
    }

    fun hideBottom() {
        host.uiHandler.removeCallbacks(host.idleHideRunnable)
        if (host.state.dragging) onSeekCancelled()
        host.state.updateControlsVisible(false)
        host.state.updateTopLeftVisible(false)
        host.state.updateTopRightVisible(false)
        host.state.updateNetSpeedTopRightVisible(false)
        host.state.updateSysTimeVisible(false)
        host.state.updateBackVisible(false)
        host.uiHandler.removeCallbacks(host.lockHideRunnable)
        if (host.state.lockState != LockVisibility.GONE) {
            host.state.updateLockState(LockVisibility.HIDDEN)
        }
    }

    override fun keepControlsAlive() {
        if (host.state.controlsVisible) {
            host.uiHandler.removeCallbacks(host.idleHideRunnable)
            host.uiHandler.postDelayed(host.idleHideRunnable, idleHideMillis)
        }
    }

    override fun onNextClicked() {
        host.listener?.playNext(false)
        keepControlsAlive()
    }

    override fun onPreClicked() {
        host.listener?.playPre()
        keepControlsAlive()
    }

    override fun onPlayPauseClicked() {
        if (host.state.tipVisible && !host.isInPlaybackState()) return
        host.videoView?.togglePlay()
        keepControlsAlive()
    }

    override fun onScaleClicked() {
        keepControlsAlive()
        host.config.showScaleDialog()
    }

    override fun onScaleLongClicked() {
        keepControlsAlive()
        host.config.applyScale(0)
    }

    override fun onSpeedClicked() {
        keepControlsAlive()
        host.config.showSpeedDialog()
    }

    override fun onSpeedLongClicked() {
        keepControlsAlive()
        host.config.applySpeed(1.0f)
    }

    override fun onPlayerClicked() {
        keepControlsAlive()
        val cfg = host.playerConfig ?: return
        val existPlayerTypes = PlayerCatalog.all()
        if (existPlayerTypes.isEmpty()) return
        val current = cfg.optInt("pl", 2)
        var nextIdx = 0
        for (i in existPlayerTypes.indices) {
            if (current == existPlayerTypes[i]) {
                nextIdx = if (i == existPlayerTypes.size - 1) 0 else i + 1
            }
        }
        host.config.applyPlayer(existPlayerTypes[nextIdx])
        hideBottom()
    }

    override fun onPlayerLongClicked() {
        keepControlsAlive()
        try {
            val cfg = host.playerConfig ?: return
            val playerType = cfg.getInt("pl")
            var defaultPos = 0
            val players = PlayerCatalog.all()
            val names = ArrayList<String>()
            for (p in players.indices) {
                names.add(PlayerCatalog.name(players[p]))
                if (players[p] == playerType) {
                    defaultPos = p
                }
            }
            host.state.openSelectDialog(SelectDialogState(
                tip = host.context.getString(R.string.player_select_player),
                items = names,
                defaultIndex = defaultPos,
                onSelected = { pos ->
                    if (players[pos] != playerType) {
                        host.config.applyPlayer(players[pos])
                        hideBottom()
                    }
                },
            ))
        } catch (e: JSONException) {
            AppLog.e("VideoPlayerController", e)
        }
    }

    override fun onTimeStartClicked() {
        keepControlsAlive()
        host.config.markTimeStart()
    }

    override fun onTimeStartLongClicked() {
        host.config.setTimeMark("st", 0)
    }

    override fun onTimeEndClicked() {
        keepControlsAlive()
        host.config.markTimeEnd()
    }

    override fun onTimeEndLongClicked() {
        host.config.setTimeMark("et", 0)
    }

    override fun onTimeResetClicked() {
        keepControlsAlive()
        host.listener?.updatePlayerCfg {
            it.put("st", 0)
            it.put("et", 0)
        }
    }

    override fun onEpisodeClicked() {
        host.listener?.showEpisodes()
        keepControlsAlive()
    }

    override fun onCastClicked() {
        host.listener?.clickCast()
    }

    override fun onSubtitleClicked() {
        host.listener?.selectSubtitle()
        keepControlsAlive()
    }

    override fun onSubtitleLongClicked() {
        host.listener?.closeSubtitles()
        hideBottom()
        Toast.makeText(host.context, host.context.getString(R.string.player_subtitle_closed), Toast.LENGTH_SHORT).show()
    }

    override fun onAudioTrackClicked() {
        host.listener?.selectAudioTrack()
        keepControlsAlive()
    }

    override fun onVideoTrackClicked() {
        host.listener?.selectVideoTrack()
        keepControlsAlive()
    }

    override fun onDanmuSettingClicked() {
        host.listener?.showDanmuSetting()
    }

    override fun onDanmuSettingLongClicked() {
        val opened = host.listener?.toggleDanmu() ?: false
        hideBottom()
        Toast.makeText(host.context, host.context.getString(if (opened) R.string.player_danmu_opened else R.string.player_danmu_temp_closed), Toast.LENGTH_SHORT).show()
    }

    override fun onDanmuSearchClicked() {
        host.listener?.searchDanmuUi(false)
        hideBottom()
    }

    override fun onDanmuSearchLongClicked() {
        host.listener?.searchDanmuUi(true)
        hideBottom()
    }

    override fun onRotateClicked() {
        if (host.state.locked) return
        val toPortrait =
            host.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT
        host.playerActivity()?.requestedOrientation =
            if (toPortrait) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        hideBottom()
    }

    override fun onParamsClicked() {
        keepControlsAlive()
        host.state.openParamsSheet(host.config.buildParamsSheet())
    }

    override fun onInfoOsdClicked() {
        host.state.updateInfoOsdVisible(!host.state.infoOsdVisible)
        val exo = host.videoView?.mediaPlayer as? ExoPlayer
        if (host.state.infoOsdVisible) {
            exo?.setFrameRateTracking(true)
            InfoOsdText.refreshInfoOsd(
                host.context, host.state, host.videoView, host.playerActivity(),
                runCatching { host.videoView?.tcpSpeed ?: 0L }.getOrDefault(0L),
            )
        } else {
            exo?.setFrameRateTracking(false)
        }
        if (host.state.overlayPanelOpen) keepControlsAlive() else hideBottom()
    }

    override fun onBackClicked() {
        host.state.updateIsClickBackBtn(host.state.controlsVisible && !host.state.previewMode)
        (host.playerActivity() as? ComponentActivity)?.onBackPressedDispatcher?.onBackPressed()
    }

    override fun onLockClicked() {
        val newLocked = !host.state.locked
        host.state.updateLocked(newLocked)
        if (newLocked) hideBottom()
        host.showLockView()
    }

    override fun onParseSelected(position: Int) {
        val parseBeanList = ApiConfig.get().parseBeanList
        if (position < 0 || position >= parseBeanList.size) return
        val parseBean: ParseBean = parseBeanList[position]
        ApiConfig.get().setDefaultParse(parseBean)
        host.state.updateParseListVersion(host.state.parseListVersion + 1)
        host.listener?.changeParse(parseBean)
        hideBottom()
    }

    override fun onSeekStarted() {
        if (!host.state.controlsVisible) applyShowBottom()
        if (host.state.dragging) return
        host.state.updateDragging(true)
        host.stopProgress()
        host.uiHandler.removeCallbacks(host.idleHideRunnable)
        keepControlsAlive()
    }

    override fun onSeekPreview(progress: Int) {
        val snapshot = host.progressSnapshot() ?: return
        host.state.updateSeekPreviewPositionMs(seekBarToPosition(progress, snapshot.durationMs))
    }

    override fun onSeekFinished(progress: Int) {
        keepControlsAlive()
        val view = host.videoView
        val snapshot = host.progressSnapshot()
        var seekTarget = -1
        if (view != null && snapshot != null) {
            seekTarget = seekBarToPosition(progress, snapshot.durationMs).toInt()
            view.seekTo(seekTarget.toLong())
            view.saveCurrentProgress()
        }
        if (seekTarget >= 0) host.state.updatePosition(seekTarget)
        host.state.updateDragging(false)
        keySeekProgress = 0
        host.startProgress()
        keepControlsAlive()
    }

    override fun onSeekCancelled() {
        host.state.updateDragging(false)
        keySeekProgress = 0
        host.startProgress()
        keepControlsAlive()
    }

    override fun onSeekStep(dir: Int) {
        val snapshot = host.progressSnapshot() ?: return
        val duration = snapshot.durationMs
        if (duration <= 0) return
        if (!host.state.controlsVisible) applyShowBottom()
        if (!host.state.dragging) {
            host.state.updateDragging(true)
            host.stopProgress()
            host.uiHandler.removeCallbacks(host.idleHideRunnable)
        }
        keySeekProgress = (keySeekProgress + keySeekIncrement(duration) * dir).coerceIn(0, SEEK_MAX)
        host.state.updateSeekPreviewPositionMs(seekBarToPosition(keySeekProgress, duration))
        host.updateSeekUiHint(
            snapshot.positionMs,
            host.state.seekPreviewPositionMs.toInt(),
        )
        host.uiHandler.removeCallbacks(keySeekCommitRunnable)
        host.uiHandler.postDelayed(keySeekCommitRunnable, 400)
    }

    override fun onSeekRelative(deltaMs: Long) {
        val view = host.videoView ?: return
        val snapshot = host.progressSnapshot() ?: return
        val duration = snapshot.durationMs
        if (duration <= 0) return
        if (!host.state.controlsVisible) applyShowBottom()
        val current = snapshot.positionMs
        val target = (current + deltaMs).coerceIn(0L, duration.toLong())
        host.state.updateDragging(false)
        keySeekProgress = 0
        view.seekTo(target)
        host.state.updatePosition(target.toInt())
        host.state.updateSeekPreviewPositionMs(target)
        host.updateSeekUiHint(current, target.toInt())
        view.saveCurrentProgress()
        keepControlsAlive()
    }

    private fun commitKeySeek() {
        if (!host.state.dragging) return
        onSeekFinished(keySeekProgress)
    }

    private fun seekBarToPosition(progress: Int, duration: Int): Long {
        if (duration <= 0) return 0L
        return duration.toLong() * progress / SEEK_MAX
    }

    private fun keySeekIncrement(duration: Int): Int {
        val increment: Long = when {
            duration > 3 * 60 * 60 * 1000 -> 5 * 60 * 1000L
            duration > 30 * 60 * 1000 -> 60 * 1000L
            duration > 15 * 60 * 1000 -> 30 * 1000L
            duration > 10 * 60 * 1000 -> 15 * 1000L
            else -> 10 * 1000L
        }
        return maxOf(1, (increment * SEEK_MAX / duration).toInt())
    }

    override fun refreshSystemInfo() {
        val view = host.videoView ?: return
        host.state.updateSysTime(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
        InfoOsdText.readBattery(host.context, host.state)
        val speed = runCatching { view.tcpSpeed }.getOrDefault(0L)
        host.state.updateNetSpeedTopRight(PlayerTextFormat.displaySpeed(speed, true))
        host.state.updateNetSpeedCenter(PlayerTextFormat.displaySpeed(speed, false))
        val size = runCatching { view.videoSize }.getOrDefault(intArrayOf(0, 0))
        host.state.updateVideoSize(host.videoSizeGate.textFor(size[0], size[1]))
        host.state.updateVideoQuality(host.videoSizeGate.qualityFor(size[0], size[1]))
        // 影视徽章匹配用的真实流规格词：每秒刷新跟随切轨/切清晰度，
        // 只写当前音视频轨 Format 的真实值，拿不到不编造。
        host.state.updateStreamInfoText(
            runCatching { streamInfoText(view.mediaPlayer as? ExoPlayer) }.getOrDefault(""),
        )
        if (host.state.infoOsdVisible) InfoOsdText.refreshInfoOsd(host.context, host.state, host.videoView, host.playerActivity(), speed)
    }

    override fun hideSeekHint() {
        host.state.updateSeekHintVisible(false)
    }

    override fun hideSlideHint() {
        host.state.updateSlideHintVisible(false)
    }

    /**
     * 组装影视徽章匹配用的真实流规格词：只取当前音视频轨 Format 的
     * 真实值（编码/宽高/帧率/HDR/位深/色域/音频编码/声道/音轨语言），
     * 规格词写法对齐徽章包规则（HEVC、HDR10、5.1、24fps 等）。
     * MPV 等非 Exo 内核拿不到 Format 返回空串，徽章退回片名匹配。
     */
    private fun streamInfoText(exo: ExoPlayer?): String {
        if (exo == null) return ""
        val parts = ArrayList<String>()
        exo.selectedVideoFormat?.let { format ->
            val mime = format.sampleMimeType.orEmpty().lowercase(Locale.US)
            val codecs = format.codecs.orEmpty().lowercase(Locale.US)
            when {
                mime.contains("dolby-vision") || codecs.startsWith("dvhe") ||
                    codecs.startsWith("dvh1") -> parts.add("Dolby Vision")
                mime.contains("h265") || mime.contains("hevc") ||
                    codecs.startsWith("hvc1") || codecs.startsWith("hev1") -> {
                    parts.add("HEVC H.265")
                    // hvc1.2 / hev1.2 = Main10 profile，真实 10bit
                    if (codecs.startsWith("hvc1.2") || codecs.startsWith("hev1.2")) {
                        parts.add("10-Bit")
                    }
                }
                mime.contains("h264") || mime.contains("avc") ||
                    codecs.startsWith("avc1") -> parts.add("AVC H.264")
                mime.contains("av1") || codecs.startsWith("av01") -> {
                    parts.add("AV1")
                    // av01.P.LLT.DD：DD 为位深（08/10/12）
                    val depth = codecs.split('.').getOrNull(3)?.take(2)?.toIntOrNull()
                    if (depth != null && depth in intArrayOf(8, 10, 12)) {
                        parts.add("$depth-Bit")
                    }
                }
                mime.contains("vp9") || codecs.startsWith("vp09") -> parts.add("VP9")
                mime.contains("vp8") || codecs.startsWith("vp08") -> parts.add("VP8")
                mime.contains("vvc") || mime.contains("h266") -> parts.add("VVC H.266")
                mime.contains("mp4v") -> parts.add("MPEG-4")
                mime.contains("mpeg2") -> parts.add("MPEG-2")
                mime.contains("vc1") || mime.contains("vc-1") -> parts.add("VC-1")
                mime.contains("prores") -> parts.add("Apple ProRes")
            }
            if (format.width > 0 && format.height > 0) {
                parts.add(format.width.toString() + "x" + format.height)
            }
            val fps = when {
                format.frameRate > 0f -> format.frameRate
                else -> exo.measuredFrameRate()
            }
            if (fps in 10f..240f) {
                parts.add(String.format(Locale.US, "%.3ffps", fps))
                // 23.976/29.97/59.94 等归到标准帧率词，徽章规则认 24/30/60fps
                val standard = intArrayOf(24, 25, 30, 48, 50, 60, 90, 120, 144)
                    .firstOrNull { kotlin.math.abs(fps - it) <= 0.6f }
                if (standard != null) parts.add(standard.toString() + "fps")
            }
            val colorInfo = format.colorInfo
            if (colorInfo != null) {
                when (colorInfo.colorTransfer) {
                    C.COLOR_TRANSFER_ST2084 -> parts.add("HDR10")
                    C.COLOR_TRANSFER_HLG -> parts.add("HLG HDR")
                    else -> if (androidx.media3.common.ColorInfo.isTransferHdr(colorInfo)) {
                        parts.add("HDR")
                    }
                }
                when (colorInfo.colorSpace) {
                    C.COLOR_SPACE_BT2020 -> parts.add("BT.2020")
                    C.COLOR_SPACE_BT709 -> parts.add("BT.709")
                }
                when {
                    colorInfo.lumaBitdepth >= 12 -> parts.add("12-Bit")
                    colorInfo.lumaBitdepth >= 10 -> parts.add("10-Bit")
                    colorInfo.lumaBitdepth == 8 -> parts.add("8-Bit")
                }
            }
            val bitrate = if (format.bitrate > 0) format.bitrate else format.averageBitrate
            if (bitrate > 0) {
                parts.add(String.format(Locale.US, "%.1fMbps", bitrate / 1000000f))
            }
        }
        exo.selectedAudioFormat?.let { format ->
            val mime = format.sampleMimeType.orEmpty().lowercase(Locale.US)
            val codecs = format.codecs.orEmpty().lowercase(Locale.US)
            val label = format.label.orEmpty()
            when {
                mime.contains("eac3") || codecs.contains("ec-3") ->
                    parts.add("Dolby Digital Plus E-AC-3")
                mime.contains("ac3") || codecs.contains("ac-3") ->
                    parts.add("Dolby Digital AC-3")
                mime.contains("ac4") || codecs.contains("ac-4") ->
                    parts.add("Dolby AC-4")
                mime.contains("truehd") || mime.contains("true-hd") ||
                    codecs.contains("mlpa") -> parts.add("Dolby TrueHD")
                mime.contains("dts.hd") || codecs.startsWith("dtsh") ||
                    codecs.startsWith("dtsl") -> parts.add("DTS-HD")
                mime.contains("dts") || codecs.startsWith("dts") -> parts.add("DTS")
                codecs.contains("mp4a.40.5") || codecs.contains("mp4a.40.29") ->
                    parts.add("HE-AAC")
                mime.contains("mp4a") || mime.contains("aac") ||
                    codecs.startsWith("mp4a") -> parts.add("AAC")
                mime.contains("opus") -> parts.add("OPUS")
                mime.contains("flac") -> parts.add("FLAC")
                mime.contains("alac") -> parts.add("ALAC")
                mime.contains("vorbis") -> parts.add("OGG Vorbis")
                mime.contains("mpeg") -> parts.add("MP3")
                mime.contains("raw") -> parts.add("LPCM")
                mime.contains("wav") -> parts.add("WAV")
            }
            // Atmos/DTS:X 只认轨标签里明写的，不从编码猜
            if (label.contains("atmos", ignoreCase = true)) parts.add("Dolby Atmos")
            if (label.contains("dts:x", ignoreCase = true) ||
                label.contains("dtsx", ignoreCase = true)
            ) {
                parts.add("DTS:X")
            }
            when (format.channelCount) {
                1 -> parts.add("1.0 Mono")
                2 -> parts.add("2.0 Stereo")
                6 -> parts.add("5.1")
                7 -> parts.add("6.1")
                8 -> parts.add("7.1")
                in 3..16 -> parts.add(format.channelCount.toString() + "ch")
            }
            // 音轨语言（中文分不清国语/粤语，交给 VodInfo.lang，不在这里猜）
            when (format.language.orEmpty().lowercase(Locale.US).substringBefore('-')) {
                "en", "eng" -> parts.add("English")
                "ja", "jpn" -> parts.add("Japanese")
                "ko", "kor" -> parts.add("Korean")
                "fr", "fra", "fre" -> parts.add("French")
                "de", "deu", "ger" -> parts.add("German")
                "es", "spa" -> parts.add("Spanish")
                "it", "ita" -> parts.add("Italian")
                "ru", "rus" -> parts.add("Russian")
                "pt", "por" -> parts.add("Portuguese")
                "th", "tha" -> parts.add("Thai")
                "hi", "hin" -> parts.add("Hindi")
                "ar", "ara" -> parts.add("Arabic")
                "vi", "vie" -> parts.add("Vietnamese")
            }
        }
        // 全部音轨/字幕轨真实名称与语言也喂匹配：多音轨、多字幕、
        // 字幕格式等徽章尽量多出，拿不到不编造。
        runCatching {
            val tracks = exo.getTrackInfo()
            tracks.audio.forEach { track ->
                track.name?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                track.language?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            }
            if (tracks.subtitle.isNotEmpty()) parts.add("字幕 Subtitles")
            tracks.subtitle.forEach { track ->
                track.name?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                track.language?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                if (track.bitmapSubtitle) parts.add("PGS")
            }
            if (tracks.audio.size > 1) parts.add("多音轨 Multi Audio")
            if (tracks.subtitle.size > 1) parts.add("多字幕 Multi Subtitles")
        }
        return parts.distinct().joinToString(" ")
    }
}
