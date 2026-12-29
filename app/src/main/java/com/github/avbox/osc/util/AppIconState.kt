package com.github.avbox.osc.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.github.avbox.osc.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream

/**
 * 应用图标：六个预置图标走 activity-alias 切换桌面图标；
 * 自定义图片存 filesDir，应用内显示用它，桌面走快捷方式（安卓不允许任意换桌面图标）。
 */
object AppIconState {

    data class Option(
        val key: String,
        val aliasClass: String,
        @DrawableRes val iconRes: Int,
        /** 应用内预览图：必须是位图资源。iconRes 在 API 26+ 解析为 adaptive-icon，
         *  Compose painterResource 不支持 AdaptiveIconDrawable，会直接抛异常闪退。 */
        @DrawableRes val previewRes: Int,
        @StringRes val labelRes: Int,
    )

    val options: List<Option> = listOf(
        Option("anime", "com.github.avbox.osc.ui.MainActivityAnime", R.mipmap.ic_launcher_anime, R.mipmap.ic_launcher_anime_foreground, R.string.app_icon_anime),
        Option("bunny", "com.github.avbox.osc.ui.MainActivityBunny", R.mipmap.ic_launcher_bunny, R.mipmap.ic_launcher_bunny_foreground, R.string.app_icon_bunny),
        Option("hamster", "com.github.avbox.osc.ui.MainActivityHamster", R.mipmap.ic_launcher_hamster, R.mipmap.ic_launcher_hamster_foreground, R.string.app_icon_hamster),
        Option("panda", "com.github.avbox.osc.ui.MainActivityPanda", R.mipmap.ic_launcher_panda, R.mipmap.ic_launcher_panda_foreground, R.string.app_icon_panda),
        Option("fox", "com.github.avbox.osc.ui.MainActivityFox", R.mipmap.ic_launcher_fox, R.mipmap.ic_launcher_fox_foreground, R.string.app_icon_fox),
        Option("penguin", "com.github.avbox.osc.ui.MainActivityPenguin", R.mipmap.ic_launcher_penguin, R.mipmap.ic_launcher_penguin_foreground, R.string.app_icon_penguin),
    )

    private const val CUSTOM_FILE = "app_icon_custom.png"
    private const val SHORTCUT_ID = "cattv_custom_icon"

    /** 当前预置图标 key，应用内多处显示订阅它即时刷新。 */
    private val _currentKey = MutableStateFlow<String?>(null)
    val currentKey: StateFlow<String?> = _currentKey

    /** 自定义图片文件路径（null = 没设置），变化时应用内图标即时刷新。 */
    private val _customPath = MutableStateFlow<String?>(null)
    val customPath: StateFlow<String?> = _customPath

    fun option(key: String?): Option = options.firstOrNull { it.key == key } ?: options.first()

    /** 读当前启用的 alias（以系统状态为准，KV 只作兜底记忆）。 */
    fun refresh(context: Context) {
        val pm = context.packageManager
        val enabled = options.firstOrNull { opt ->
            val state = pm.getComponentEnabledSetting(ComponentName(context.packageName, opt.aliasClass))
            state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && opt.key == options.first().key)
        }
        val key = enabled?.key
            ?: runCatching { KV.get<String>(KVKeys.APP_ICON_ALIAS) }.getOrNull()
            ?: options.first().key
        _currentKey.value = key
        val custom = customFile(context)
        _customPath.value = if (custom.exists() && custom.length() > 0) custom.absolutePath else null
    }

    /**
     * 切换桌面图标：先启用目标 alias 再禁用其余，避免桌面一瞬间找不到入口。
     * DONT_KILL_APP 不杀进程；桌面刷新有延迟，界面上已提示用户。
     */
    fun switchTo(context: Context, key: String) {
        val pm = context.packageManager
        val target = option(key)
        pm.setComponentEnabledSetting(
            ComponentName(context.packageName, target.aliasClass),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        options.filter { it.key != target.key }.forEach { opt ->
            pm.setComponentEnabledSetting(
                ComponentName(context.packageName, opt.aliasClass),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
        runCatching { KV.put(KVKeys.APP_ICON_ALIAS, target.key) }
        _currentKey.value = target.key
    }

    fun customFile(context: Context): File = File(context.filesDir, CUSTOM_FILE)

    /** 选图后居中裁方形、缩到 512 存 PNG，设为应用内图标。成功返回 true。 */
    fun saveCustomImage(context: Context, uri: Uri): Boolean {
        return runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return false
            val side = minOf(bitmap.width, bitmap.height)
            val cropped = Bitmap.createBitmap(
                bitmap,
                (bitmap.width - side) / 2,
                (bitmap.height - side) / 2,
                side,
                side,
            )
            val scaled = if (side > 512) Bitmap.createScaledBitmap(cropped, 512, 512, true) else cropped
            val file = customFile(context)
            FileOutputStream(file).use { out -> scaled.compress(Bitmap.CompressFormat.PNG, 100, out) }
            runCatching { KV.put(KVKeys.APP_ICON_CUSTOM, true) }
            // 路径不变但内容变了，带时间戳让订阅方重读
            _customPath.value = file.absolutePath + "?t=" + System.currentTimeMillis()
            true
        }.getOrDefault(false)
    }

    fun clearCustomImage(context: Context) {
        runCatching { customFile(context).delete() }
        runCatching { KV.put(KVKeys.APP_ICON_CUSTOM, false) }
        _customPath.value = null
    }

    /**
     * 把自定义图片做成桌面快捷方式（点开进 MainActivity）。
     * 返回 false = 桌面不支持/系统太旧，界面提示用户。
     */
    fun requestPinShortcut(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!manager.isRequestPinShortcutSupported) return false
        val file = customFile(context)
        if (!file.exists()) return false
        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return false
        val intent = Intent(context, Class.forName("com.github.avbox.osc.ui.MainActivity")).apply {
            action = Intent.ACTION_MAIN
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val shortcut = ShortcutInfo.Builder(context, SHORTCUT_ID)
            .setShortLabel("CatTV")
            .setLongLabel("CatTV")
            .setIcon(Icon.createWithBitmap(bitmap))
            .setIntent(intent)
            .build()
        return runCatching { manager.requestPinShortcut(shortcut, null) }.getOrDefault(false)
    }
}
