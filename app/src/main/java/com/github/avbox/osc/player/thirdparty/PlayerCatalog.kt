package com.github.avbox.osc.player.thirdparty

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle

import com.github.avbox.osc.R
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager

/**
 * 播放内核目录。
 * 2=Media3（内置） 3=MPV（内置） 4=IJK（内置） 6=自动（Media3→MPV→IJK 依次重试）
 * 10=系统播放器（外部 Intent） 13=附近TVBox（外部）
 * 外部类 >= 10，播放链路据此走 ExternalPlayerLauncher。
 */
object PlayerCatalog {

    const val TYPE_MEDIA3 = 2
    const val TYPE_MPV = 3
    const val TYPE_IJK = 4
    const val TYPE_AUTO = 6
    const val TYPE_SYSTEM = 10
    const val TYPE_REMOTE_TVBOX = 13

    /** 自动模式的重试顺序 */
    val AUTO_ORDER = intArrayOf(TYPE_MEDIA3, TYPE_MPV, TYPE_IJK)

    private var playersExistInfo: HashMap<Int, Boolean>? = null

    @JvmStatic
    fun name(playType: Int): String {
        return when (playType) {
            TYPE_AUTO -> str(R.string.player_auto)
            TYPE_MPV -> str(R.string.player_mpv)
            TYPE_IJK -> str(R.string.player_ijk)
            TYPE_SYSTEM -> str(R.string.player_system)
            TYPE_REMOTE_TVBOX -> str(R.string.player_nearby_tvbox)
            else -> str(R.string.player_exo)
        }
    }

    @JvmStatic
    fun invalidateCache() {
        playersExistInfo = null
    }

    private fun existsMap(): HashMap<Int, Boolean> {
        val cached = playersExistInfo
        if (cached != null) return cached
        val playersExist = HashMap<Int, Boolean>()
        playersExist[TYPE_AUTO] = true
        playersExist[TYPE_MEDIA3] = true
        playersExist[TYPE_MPV] = true
        playersExist[TYPE_IJK] = true
        playersExist[TYPE_SYSTEM] = true
        playersExist[TYPE_REMOTE_TVBOX] = RemoteTVBox.avalible != null
        playersExistInfo = playersExist
        return playersExist
    }

    @JvmStatic
    fun exists(playType: Int): Boolean {
        val playersExistInfo = existsMap()
        if (playersExistInfo.containsKey(playType)) {
            return playersExistInfo.getValue(playType)
        } else {
            return false
        }
    }

    @JvmStatic
    fun all(): ArrayList<Int> {
        // 固定展示顺序：自动 / Media3 / MPV / IJK / 系统播放器 / 附近TVBox
        val order = intArrayOf(
            TYPE_AUTO, TYPE_MEDIA3, TYPE_MPV, TYPE_IJK, TYPE_SYSTEM, TYPE_REMOTE_TVBOX,
        )
        val existPlayers = ArrayList<Int>()
        for (playerType in order) {
            if (exists(playerType)) {
                existPlayers.add(playerType)
            }
        }
        return existPlayers
    }

    private fun str(resId: Int): String {
        val app: Context? = AppContextHolder.context()
        return if (app == null) "" else LanguageManager.localized(app).getString(resId)
    }
}

object ExternalPlayerLauncher {

    @JvmStatic
    fun launch(
        playerType: Int,
        activity: Activity,
        url: String,
        title: String,
        subtitle: String,
        headers: HashMap<String, String>?,
        progress: Long = 0L,
    ): Boolean {
        var callResult = false
        when (playerType) {
            PlayerCatalog.TYPE_REMOTE_TVBOX -> {
                callResult = RemoteTVBox.run(activity, url, title, subtitle, headers)
            }
            PlayerCatalog.TYPE_SYSTEM -> {
                callResult = launchSystemPlayer(activity, url, title, headers, progress)
            }
        }
        return callResult
    }

    /**
     * 系统播放器：ACTION_VIEW + video MIME 类型跳外部播放器（MX Player/VLC/系统自带等）。
     * 标题、进度、headers 尽量带上（headers 用 MX Player 兼容的 extras 格式，
     * 不支持的播放器会忽略）。
     */
    private fun launchSystemPlayer(
        activity: Activity,
        url: String,
        title: String,
        headers: HashMap<String, String>?,
        progress: Long,
    ): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(Uri.parse(url), "video/*")
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (title.isNotEmpty()) {
                intent.putExtra("title", title)
            }
            if (progress > 0) {
                intent.putExtra("position", progress.toInt())
            }
            if (!headers.isNullOrEmpty()) {
                val headerBundle = Bundle()
                for ((key, value) in headers) {
                    headerBundle.putString(key, value)
                }
                intent.putExtra("headers", headerBundle)
                // 部分播放器认字符串数组格式
                val flat = ArrayList<String>()
                for ((key, value) in headers) {
                    flat.add(key)
                    flat.add(value)
                }
                intent.putExtra("http-headers", flat.toTypedArray())
            }
            activity.startActivity(intent)
            true
        } catch (t: Throwable) {
            AppLog.e("echo-system-player launch failed: " + t.message)
            false
        }
    }
}
