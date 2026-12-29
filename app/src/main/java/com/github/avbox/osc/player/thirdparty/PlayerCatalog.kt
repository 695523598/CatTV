package com.github.avbox.osc.player.thirdparty

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

import com.github.avbox.osc.R
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager

/**
 * 播放内核目录。
 * 2=Media3（内置） 3=MPV（内置） 6=自动（Media3→MPV 依次重试）
 * 10=系统播放器（外部 Intent） 13=附近TVBox（外部）
 * 外部类 >= 10，播放链路据此走 ExternalPlayerLauncher。
 * 旧值 4=IJK 已移除，normalize() 统一迁移到自动，老配置不会闪退。
 */
object PlayerCatalog {

    const val TYPE_MEDIA3 = 2
    const val TYPE_MPV = 3
    const val TYPE_AUTO = 6
    const val TYPE_SYSTEM = 10
    const val TYPE_REMOTE_TVBOX = 13

    /** 自动模式的重试顺序：Media3 失败换 MPV，MPV 失败回 Media3 提示，不死循环 */
    val AUTO_ORDER = intArrayOf(TYPE_MEDIA3, TYPE_MPV)

    private var playersExistInfo: HashMap<Int, Boolean>? = null

    /** 旧配置/源配置里的无效值（含已移除的 IJK=4）迁移到自动 */
    @JvmStatic
    fun normalize(playType: Int): Int = when (playType) {
        TYPE_MEDIA3, TYPE_MPV, TYPE_AUTO, TYPE_SYSTEM, TYPE_REMOTE_TVBOX -> playType
        else -> TYPE_AUTO
    }

    @JvmStatic
    fun name(playType: Int): String {
        return when (playType) {
            TYPE_AUTO -> str(R.string.player_auto)
            TYPE_MPV -> str(R.string.player_mpv)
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
        // 固定展示顺序：自动 / Media3 / MPV / 系统播放器 / 附近TVBox
        val order = intArrayOf(
            TYPE_AUTO, TYPE_MEDIA3, TYPE_MPV, TYPE_SYSTEM, TYPE_REMOTE_TVBOX,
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
        return try {
            when (playerType) {
                PlayerCatalog.TYPE_REMOTE_TVBOX ->
                    RemoteTVBox.run(activity, url, title, subtitle, headers)
                PlayerCatalog.TYPE_SYSTEM ->
                    launchSystemPlayer(activity, url, title, headers, progress)
                else -> false
            }
        } catch (t: Throwable) {
            AppLog.e("echo-external-player launch failed: " + t.message)
            false
        }
    }

    /**
     * 系统播放器：ACTION_VIEW 跳外部播放器（MX Player/VLC/系统自带等）。
     * 没有可用外部播放器时 Toast 提示并返回 false，绝不闪退。
     */
    private fun launchSystemPlayer(
        activity: Activity,
        url: String,
        title: String,
        headers: HashMap<String, String>?,
        progress: Long,
    ): Boolean {
        if (url.isBlank() || activity.isFinishing || activity.isDestroyed) return false
        return try {
            val uri = Uri.parse(url)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeTypeFor(url))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (title.isNotEmpty()) putExtra("title", title)
                if (progress > 0) putExtra("position", progress.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                if (!headers.isNullOrEmpty()) {
                    val headerBundle = Bundle()
                    for ((key, value) in headers) headerBundle.putString(key, value)
                    putExtra("headers", headerBundle)
                    val flat = ArrayList<String>()
                    for ((key, value) in headers) {
                        flat.add(key)
                        flat.add(value)
                    }
                    putExtra("http-headers", flat.toTypedArray())
                }
            }
            if (intent.resolveActivity(activity.packageManager) == null) {
                Toast.makeText(activity, R.string.player_system_not_found, Toast.LENGTH_LONG).show()
                return false
            }
            activity.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            AppLog.e("echo-system-player not found: " + e.message)
            runCatching {
                Toast.makeText(activity, R.string.player_system_not_found, Toast.LENGTH_LONG).show()
            }
            false
        } catch (t: Throwable) {
            AppLog.e("echo-system-player launch failed: " + t.message)
            false
        }
    }

    private fun mimeTypeFor(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") -> "application/x-mpegURL"
            path.endsWith(".mpd") -> "application/dash+xml"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".avi") -> "video/x-msvideo"
            path.endsWith(".mov") -> "video/quicktime"
            path.endsWith(".flv") -> "video/x-flv"
            path.endsWith(".ts") -> "video/mp2t"
            else -> "video/*"
        }
    }
}
