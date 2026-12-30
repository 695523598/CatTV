package com.github.avbox.osc.util

import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/** 弹幕颜色模式：0 默认（源颜色）/ 1 白色 / 2 随机 / 3 渐变 */
object DanmuColorMode {
    const val DEFAULT = 0
    const val WHITE = 1
    const val RANDOM = 2
    const val GRADIENT = 3
}

data class DanmuSettingsConfig(
    val open: Boolean,
    val maxLine: Int,
    val speed: Float,
    val alpha: Float,
    val sizeScale: Float,
    val randomColor: Boolean,
    val api: String,
    val colorMode: Int = DanmuColorMode.DEFAULT,
    val bold: Boolean = false,
    val mergeDuplicate: Boolean = false,
    val showScroll: Boolean = true,
    val showTop: Boolean = true,
    val showBottom: Boolean = true,
    /** 本集弹幕延迟（毫秒，正数推迟、负数提前） */
    val delayMs: Long = 0L,
    /** 描边粗细（px，传给 DanmakuContext.setDanmakuStyle） */
    val strokeWidth: Float = 4f,
    /** 垂直间距（dp，弹幕行距边距） */
    val marginV: Int = 12,
    /** 水平间距（dp，每条弹幕左右内边距） */
    val marginH: Int = 0,
    /** 底部字幕预留（百分比，弹幕区域高度按此收缩） */
    val bottomReserve: Int = 0,
    /** 特效模式：off / mix / cat:<分类序号> / fx:<特效名>，见 DanmuEffects */
    val effectMode: String = DanmuEffects.MODE_OFF,
    /** 特效出现概率（百分比） */
    val effectProbability: Int = 20,
    /** 特效强度（百分比） */
    val effectStrength: Int = 60,
    /** 开播自动匹配弹幕（默认开；总开关关时不发请求） */
    val autoMatch: Boolean = true,
)

object DanmuSettingsState {

    private val PALETTE = arrayOf(
            "#ffffff", "#70f3ff", "#44cef6", "#3eede7", "#00e079", "#2edfa3",
            "#bce672", "#fff143", "#ffa631", "#ff7500", "#ff4e20", "#ff2d51",
            "#ef7a82", "#ff0097", "#b0a4e3", "#4b5cc4"
    )

    /** 渐变模式配色：文字色与描边色成对，营造渐变发光感（渲染层单色填充+描边） */
    private val GRADIENT_PAIRS = arrayOf(
        "#7DF9FF" to "#FF2E9E",
        "#A7F3D0" to "#7C3AED",
        "#FDE68A" to "#F97316",
        "#FBCFE8" to "#DB2777",
        "#BFDBFE" to "#2563EB",
        "#FED7AA" to "#DC2626",
        "#CCFBF1" to "#0D9488",
        "#DDD6FE" to "#7C3AED",
    )

    private var current by mutableStateOf(load())

    val config: DanmuSettingsConfig get() = current

    private fun load(): DanmuSettingsConfig {
        val legacyRandom = KV.get(KVKeys.DANMU_RANDOM_COLOR, false)
        val colorMode = clamp(
            KV.get(KVKeys.DANMU_COLOR_MODE, if (legacyRandom) DanmuColorMode.RANDOM else DanmuColorMode.DEFAULT),
            DanmuColorMode.DEFAULT, DanmuColorMode.GRADIENT,
        )
        return DanmuSettingsConfig(
            open = KV.get(KVKeys.DANMU_OPEN, true),
            maxLine = clamp(KV.get(KVKeys.DANMU_MAX_LINE, 3), 1, 15),
            speed = KV.get(KVKeys.DANMU_SPEED, 1.5f),
            alpha = snapFloat(KV.get(KVKeys.DANMU_ALPHA, 1.0f), 0.1f, 1.0f, 0.05f),
            sizeScale = snapFloat(KV.get(KVKeys.DANMU_SIZE_SCALE, 0.8f), 0.6f, 2.0f, 0.05f),
            randomColor = colorMode == DanmuColorMode.RANDOM,
            api = KV.get(KVKeys.DANMU_API, ""),
            colorMode = colorMode,
            bold = KV.get(KVKeys.DANMU_BOLD, false),
            mergeDuplicate = KV.get(KVKeys.DANMU_MERGE_DUPLICATE, false),
            showScroll = KV.get(KVKeys.DANMU_SHOW_SCROLL, true),
            showTop = KV.get(KVKeys.DANMU_SHOW_TOP, true),
            showBottom = KV.get(KVKeys.DANMU_SHOW_BOTTOM, true),
            delayMs = clamp(KV.get(KVKeys.DANMU_DELAY_MS, 0L), -30_000L, 30_000L),
            strokeWidth = snapFloat(KV.get(KVKeys.DANMU_STROKE_WIDTH, 4f), 0f, 10f, 1f),
            marginV = snapInt(KV.get(KVKeys.DANMU_MARGIN_V, 12), 0, 40, 2),
            marginH = snapInt(KV.get(KVKeys.DANMU_MARGIN_H, 0), 0, 40, 2),
            bottomReserve = snapInt(KV.get(KVKeys.DANMU_BOTTOM_RESERVE, 0), 0, 50, 5),
            effectMode = KV.get(KVKeys.DANMU_EFFECT_MODE, DanmuEffects.MODE_OFF),
            effectProbability = snapInt(KV.get(KVKeys.DANMU_EFFECT_PROBABILITY, 20), 0, 100, 5),
            effectStrength = snapInt(KV.get(KVKeys.DANMU_EFFECT_STRENGTH, 60), 0, 100, 5),
            autoMatch = KV.get(KVKeys.DANMU_AUTO_MATCH, true),
        )
    }

    var open: Boolean
        get() = current.open
        set(value) {
            KV.put(KVKeys.DANMU_OPEN, value)
            current = current.copy(open = value)
        }

    var maxLine: Int
        get() = current.maxLine
        set(value) {
            val clamped = clamp(value, 1, 15)
            KV.put(KVKeys.DANMU_MAX_LINE, clamped)
            current = current.copy(maxLine = clamped)
        }

    var speed: Float
        get() = current.speed
        set(value) {
            KV.put(KVKeys.DANMU_SPEED, value)
            current = current.copy(speed = value)
        }

    var alpha: Float
        get() = current.alpha
        set(value) {
            val clamped = snapFloat(value, 0.1f, 1.0f, 0.05f)
            KV.put(KVKeys.DANMU_ALPHA, clamped)
            current = current.copy(alpha = clamped)
        }

    var sizeScale: Float
        get() = current.sizeScale
        set(value) {
            val clamped = snapFloat(value, 0.6f, 2.0f, 0.05f)
            KV.put(KVKeys.DANMU_SIZE_SCALE, clamped)
            current = current.copy(sizeScale = clamped)
        }

    var randomColor: Boolean
        get() = current.randomColor
        set(value) {
            colorMode = if (value) DanmuColorMode.RANDOM else DanmuColorMode.DEFAULT
        }

    var colorMode: Int
        get() = current.colorMode
        set(value) {
            val clamped = clamp(value, DanmuColorMode.DEFAULT, DanmuColorMode.GRADIENT)
            KV.put(KVKeys.DANMU_COLOR_MODE, clamped)
            KV.put(KVKeys.DANMU_RANDOM_COLOR, clamped == DanmuColorMode.RANDOM)
            current = current.copy(colorMode = clamped, randomColor = clamped == DanmuColorMode.RANDOM)
        }

    var bold: Boolean
        get() = current.bold
        set(value) {
            KV.put(KVKeys.DANMU_BOLD, value)
            current = current.copy(bold = value)
        }

    var mergeDuplicate: Boolean
        get() = current.mergeDuplicate
        set(value) {
            KV.put(KVKeys.DANMU_MERGE_DUPLICATE, value)
            current = current.copy(mergeDuplicate = value)
        }

    var showScroll: Boolean
        get() = current.showScroll
        set(value) {
            KV.put(KVKeys.DANMU_SHOW_SCROLL, value)
            current = current.copy(showScroll = value)
        }

    var showTop: Boolean
        get() = current.showTop
        set(value) {
            KV.put(KVKeys.DANMU_SHOW_TOP, value)
            current = current.copy(showTop = value)
        }

    var showBottom: Boolean
        get() = current.showBottom
        set(value) {
            KV.put(KVKeys.DANMU_SHOW_BOTTOM, value)
            current = current.copy(showBottom = value)
        }

    var delayMs: Long
        get() = current.delayMs
        set(value) {
            val clamped = clamp(value, -30_000L, 30_000L)
            KV.put(KVKeys.DANMU_DELAY_MS, clamped)
            current = current.copy(delayMs = clamped)
        }

    var strokeWidth: Float
        get() = current.strokeWidth
        set(value) {
            val clamped = snapFloat(value, 0f, 10f, 1f)
            KV.put(KVKeys.DANMU_STROKE_WIDTH, clamped)
            current = current.copy(strokeWidth = clamped)
        }

    var marginV: Int
        get() = current.marginV
        set(value) {
            val clamped = snapInt(value, 0, 40, 2)
            KV.put(KVKeys.DANMU_MARGIN_V, clamped)
            current = current.copy(marginV = clamped)
        }

    var marginH: Int
        get() = current.marginH
        set(value) {
            val clamped = snapInt(value, 0, 40, 2)
            KV.put(KVKeys.DANMU_MARGIN_H, clamped)
            current = current.copy(marginH = clamped)
        }

    var bottomReserve: Int
        get() = current.bottomReserve
        set(value) {
            val clamped = snapInt(value, 0, 50, 5)
            KV.put(KVKeys.DANMU_BOTTOM_RESERVE, clamped)
            current = current.copy(bottomReserve = clamped)
        }

    var effectMode: String
        get() = current.effectMode
        set(value) {
            KV.put(KVKeys.DANMU_EFFECT_MODE, value)
            current = current.copy(effectMode = value)
        }

    var effectProbability: Int
        get() = current.effectProbability
        set(value) {
            val clamped = snapInt(value, 0, 100, 5)
            KV.put(KVKeys.DANMU_EFFECT_PROBABILITY, clamped)
            current = current.copy(effectProbability = clamped)
        }

    var effectStrength: Int
        get() = current.effectStrength
        set(value) {
            val clamped = snapInt(value, 0, 100, 5)
            KV.put(KVKeys.DANMU_EFFECT_STRENGTH, clamped)
            current = current.copy(effectStrength = clamped)
        }

    var autoMatch: Boolean
        get() = current.autoMatch
        set(value) {
            KV.put(KVKeys.DANMU_AUTO_MATCH, value)
            current = current.copy(autoMatch = value)
        }

    var api: String
        get() = current.api
        set(value) {
            KV.put(KVKeys.DANMU_API, value)
            KV.delete(KVKeys.DANMU_API_USE_DEFAULT)
            current = current.copy(api = value)
        }

    fun reset() {
        KV.delete(KVKeys.DANMU_RANDOM_COLOR)
        KV.delete(KVKeys.DANMU_SPEED)
        KV.delete(KVKeys.DANMU_SIZE_SCALE)
        KV.delete(KVKeys.DANMU_MAX_LINE)
        KV.delete(KVKeys.DANMU_ALPHA)
        KV.delete(KVKeys.DANMU_COLOR_MODE)
        KV.delete(KVKeys.DANMU_BOLD)
        KV.delete(KVKeys.DANMU_MERGE_DUPLICATE)
        KV.delete(KVKeys.DANMU_SHOW_SCROLL)
        KV.delete(KVKeys.DANMU_SHOW_TOP)
        KV.delete(KVKeys.DANMU_SHOW_BOTTOM)
        KV.delete(KVKeys.DANMU_DELAY_MS)
        KV.delete(KVKeys.DANMU_STROKE_WIDTH)
        KV.delete(KVKeys.DANMU_MARGIN_V)
        KV.delete(KVKeys.DANMU_MARGIN_H)
        KV.delete(KVKeys.DANMU_BOTTOM_RESERVE)
        KV.delete(KVKeys.DANMU_EFFECT_MODE)
        KV.delete(KVKeys.DANMU_EFFECT_PROBABILITY)
        KV.delete(KVKeys.DANMU_EFFECT_STRENGTH)
        KV.delete(KVKeys.DANMU_AUTO_MATCH)
        current = load()
    }

    fun randomColor(): Int {
        val index = (Math.random() * PALETTE.size).toInt()
        return Color.parseColor(PALETTE[index])
    }

    /** 渐变模式按 seed 确定性取一对文字色/描边色。 */
    fun gradientPair(seed: Long): Pair<Int, Int> {
        val index = ((seed % GRADIENT_PAIRS.size) + GRADIENT_PAIRS.size).toInt() % GRADIENT_PAIRS.size
        val pair = GRADIENT_PAIRS[index]
        return Color.parseColor(pair.first) to Color.parseColor(pair.second)
    }

    /** 滑杆分段归整：百分比 5 一档、边距 2dp 一档、描边 1px 一档，旧存零碎值读出来自动归整。 */
    private fun snapInt(value: Int, min: Int, max: Int, step: Int): Int =
        (min + ((clamp(value, min, max) - min + step / 2) / step) * step).coerceIn(min, max)

    private fun snapFloat(value: Float, min: Float, max: Float, step: Float): Float =
        (min + ((clamp(value, min, max) - min) / step).roundToInt() * step).coerceIn(min, max)

    private fun clamp(value: Int, min: Int, max: Int): Int {
        return Math.max(min, Math.min(value, max))
    }

    private fun clamp(value: Float, min: Float, max: Float): Float {
        return Math.max(min, Math.min(value, max))
    }

    private fun clamp(value: Long, min: Long, max: Long): Long {
        return Math.max(min, Math.min(value, max))
    }
}
