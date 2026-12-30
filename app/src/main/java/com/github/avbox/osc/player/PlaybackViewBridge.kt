package com.github.avbox.osc.player

import android.content.Context
import android.webkit.WebView
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.player.core.KernelPlayer
import com.github.avbox.osc.player.core.VideoCodecInfo
import com.github.avbox.osc.player.core.PlayState
import org.json.JSONObject
import java.util.HashMap

interface PlaybackViewBridge {

    fun isPageAlive(): Boolean

    fun runOnUi(action: Runnable)

    fun context(): Context

    fun playbackHost(): PlaybackHostApi

    fun toast(text: CharSequence)

    fun showTip(msg: String, loading: Boolean, error: Boolean)

    fun hideTipOnUiThread()

    fun showErrorWithRetry(err: String, finish: Boolean)

    fun requestNotificationPermission()

    fun playState(): PlayState

    fun currentPosition(): Long

    /** 跳到指定进度（毫秒），走 PlayerKernelView，Media3/MPV 两内核通用。 */
    fun seekTo(positionMs: Long) {}

    /** 显示片头/片尾跳过倒计时胶囊，点胶囊回调 onCancel（取消本次跳过）。 */
    fun showSkipCountdownCapsule(text: String, onCancel: () -> Unit) {}

    /** 隐藏跳过倒计时胶囊。 */
    fun hideSkipCountdownCapsule() {}

    /** 点播分级角标：rating 为原始分级（数字年龄或 PG-13/TV-MA 等），resolved=false 表示还没查完。 */
    fun setAgeRating(rating: String?, mediaType: String?, resolved: Boolean) {}

    fun duration(): Long

    fun isPlaying(): Boolean

    fun mediaPlayer(): KernelPlayer?

    fun isKernelErrored(): Boolean

    /** 已下发给播放器的地址；与 webPlayUrl 不一致说明内容还在切换途中。 */
    fun currentUrl(): String?

    fun onSessionVodUpdated(vod: VodInfo)

    fun releasePlayer()

    fun setTitle(title: String)

    fun stopOtherPlayers()

    fun resetDanmu()

    fun startDanmuIfReady()

    fun clearLyric()

    fun clearArtwork()

    fun clearVideoFrame()

    fun setSubtitleViewVisible(visible: Boolean)

    fun onNewPlayStarted(sameContent: Boolean)

    fun applyPlayerConfigToView()

    fun useTextureRenderForAudio()

    fun switchRenderToTexture()

    fun ensureRenderViewMatchesConfig()

    fun playExternalPlayer(
        playerType: Int,
        url: String,
        title: String,
        subtitle: String?,
        headers: HashMap<String, String>?,
        progress: Long,
    ): Boolean

    fun playM3u8(url: String, headers: HashMap<String, String>)

    fun playM3u8(url: String, headers: HashMap<String, String>?, gen: Int)

    fun startVideoPlayback(url: String, headers: HashMap<String, String>?, forceExoPlayer: Boolean)

    fun switchPlayerKernel(): Boolean

    fun applyPlayerConfig(cfg: JSONObject)

    fun videoCodecInfo(): VideoCodecInfo

    fun firstUrlByArray(url: String): String

    fun setArtwork(url: String)

    fun showParse(show: Boolean)

    fun checkDanmu(danmaku: String, onFailed: Runnable?)

    fun encodeUrl(url: String): String

    fun evaluateScript(url: String, webView: WebView?)

    fun newSniffWebView(): WebView?

    fun attachSniffWebView(webView: WebView)

    fun buildPreloadSnapshot(): PreloadCoordinator.Snapshot?

    fun showPreloadReadyTip()

    fun hidePreloadReadyTip()

    fun onLinesExhausted(): Boolean
}
