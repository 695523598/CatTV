package com.github.avbox.osc.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 应用壁纸：用户选自己相册图片，居中裁切成屏幕比例存 filesDir，
 * 首页及主要页面垫在最底层显示；模糊/暗化参数存 KV，StateFlow 即时生效、重启保留。
 * 没设置壁纸时 path=null，各页面保持原来的氛围色/主题底色，完全不变样。
 */
object WallpaperState {

    data class Config(
        /** 壁纸文件路径（带 ?t= 时间戳防缓存），null = 没设置。 */
        val path: String? = null,
        /** 模糊半径 dp，0 = 不模糊。 */
        val blurDp: Int = DEFAULT_BLUR_DP,
        /** 暗化/遮罩强度百分比，越大壁纸越淡、文字越清楚。 */
        val dimPct: Int = DEFAULT_DIM_PCT,
    ) {
        val active: Boolean get() = path != null
    }

    const val DEFAULT_BLUR_DP = 12
    const val MAX_BLUR_DP = 40
    const val DEFAULT_DIM_PCT = 45
    const val MAX_DIM_PCT = 85

    private const val WALLPAPER_FILE = "app_wallpaper.jpg"
    private const val MAX_LONG_SIDE = 1600

    private val _config = MutableStateFlow(Config())
    val config: StateFlow<Config> = _config

    fun wallpaperFile(context: Context): File = File(context.filesDir, WALLPAPER_FILE)

    /** 启动/进设置页时读一次：文件在才算有壁纸，参数从 KV 读。 */
    fun refresh(context: Context) {
        val file = wallpaperFile(context)
        val path = if (file.exists() && file.length() > 0) {
            file.absolutePath + "?t=" + file.lastModified()
        } else {
            null
        }
        _config.value = Config(
            path = path,
            blurDp = runCatching { KV.get(KVKeys.WALLPAPER_BLUR_DP, DEFAULT_BLUR_DP) }
                .getOrDefault(DEFAULT_BLUR_DP).let { snapBlur(it) },
            dimPct = runCatching { KV.get(KVKeys.WALLPAPER_DIM_PCT, DEFAULT_DIM_PCT) }
                .getOrDefault(DEFAULT_DIM_PCT).let { snapDim(it) },
        )
    }

    /**
     * 选图后居中裁切成屏幕宽高比、长边压到 1600 存 JPEG。
     * 先只读尺寸算采样率，避免大图整张解码爆内存。成功返回 true。
     */
    fun saveImage(context: Context, uri: Uri): Boolean {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            } ?: return false
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_LONG_SIDE) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            } ?: return false

            // 居中裁切成屏幕比例（竖屏/横屏都按当前屏幕），显示时不再拉伸变形
            val metrics = context.resources.displayMetrics
            val screenRatio = metrics.widthPixels.toFloat() / metrics.heightPixels.toFloat()
            val bitmapRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
            val cropWidth: Int
            val cropHeight: Int
            if (bitmapRatio > screenRatio) {
                cropHeight = bitmap.height
                cropWidth = (bitmap.height * screenRatio).roundToInt().coerceIn(1, bitmap.width)
            } else {
                cropWidth = bitmap.width
                cropHeight = (bitmap.width / screenRatio).roundToInt().coerceIn(1, bitmap.height)
            }
            val cropped = Bitmap.createBitmap(
                bitmap,
                (bitmap.width - cropWidth) / 2,
                (bitmap.height - cropHeight) / 2,
                cropWidth,
                cropHeight,
            )
            val longSide = max(cropped.width, cropped.height)
            val scaled = if (longSide > MAX_LONG_SIDE) {
                val scale = MAX_LONG_SIDE.toFloat() / longSide
                Bitmap.createScaledBitmap(
                    cropped,
                    (cropped.width * scale).roundToInt().coerceAtLeast(1),
                    (cropped.height * scale).roundToInt().coerceAtLeast(1),
                    true,
                )
            } else {
                cropped
            }
            val file = wallpaperFile(context)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            _config.value = _config.value.copy(
                path = file.absolutePath + "?t=" + System.currentTimeMillis(),
            )
            true
        }.getOrDefault(false)
    }

    /** 恢复默认：删壁纸文件，参数保留，下次再选图还是这个模糊/暗化。 */
    fun clear(context: Context) {
        runCatching { wallpaperFile(context).delete() }
        _config.value = _config.value.copy(path = null)
    }

    /** 模糊归到最近的 2dp、暗化归到最近的 5%，旧存的零碎值读出来自动归整。 */
    fun snapBlur(value: Int): Int = (((value.coerceIn(0, MAX_BLUR_DP) + 1) / 2) * 2).coerceIn(0, MAX_BLUR_DP)

    fun snapDim(value: Int): Int = (((value.coerceIn(0, MAX_DIM_PCT) + 2) / 5) * 5).coerceIn(0, MAX_DIM_PCT)

    fun setBlurDp(value: Int) {
        val clamped = snapBlur(value)
        _config.value = _config.value.copy(blurDp = clamped)
        runCatching { KV.put(KVKeys.WALLPAPER_BLUR_DP, clamped) }
    }

    fun setDimPct(value: Int) {
        val clamped = snapDim(value)
        _config.value = _config.value.copy(dimPct = clamped)
        runCatching { KV.put(KVKeys.WALLPAPER_DIM_PCT, clamped) }
    }
}
