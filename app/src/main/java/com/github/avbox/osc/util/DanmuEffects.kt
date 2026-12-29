package com.github.avbox.osc.util

import android.graphics.Color

/**
 * 弹幕特效目录：照参考视频的分类与名称。
 * 渲染方式（DanmakuFlameMaster 能力范围内真渲染）：
 * 前缀小图标 + 特效文字色 + 同色系描边/阴影色（发光感），强度影响描边色浓淡与字号微放大。
 */
data class DanmuEffect(
    val name: String,
    val prefix: String,
    val textColor: Int,
    val glowColor: Int,
)

data class DanmuEffectCategory(
    val name: String,
    val effects: List<DanmuEffect>,
)

object DanmuEffects {

    const val MODE_OFF = "off"
    const val MODE_MIX = "mix"
    private const val PREFIX_CATEGORY = "cat:"
    private const val PREFIX_EFFECT = "fx:"

    fun categoryMode(index: Int): String = PREFIX_CATEGORY + index
    fun effectMode(name: String): String = PREFIX_EFFECT + name

    val categories: List<DanmuEffectCategory> = listOf(
        DanmuEffectCategory(
            "光影",
            listOf(
                DanmuEffect("霓虹流光", "✨", Color.parseColor("#7DF9FF"), Color.parseColor("#FF2E9E")),
                DanmuEffect("极光幻彩", "🌌", Color.parseColor("#A7F3D0"), Color.parseColor("#7C3AED")),
                DanmuEffect("赛博光栅", "▦", Color.parseColor("#F0ABFC"), Color.parseColor("#06B6D4")),
                DanmuEffect("星环轨道", "🪐", Color.parseColor("#FDE68A"), Color.parseColor("#F59E0B")),
            ),
        ),
        DanmuEffectCategory(
            "能量",
            listOf(
                DanmuEffect("流星拖尾", "☄️", Color.parseColor("#FEF3C7"), Color.parseColor("#F97316")),
                DanmuEffect("烈焰燃烧", "🔥", Color.parseColor("#FED7AA"), Color.parseColor("#DC2626")),
                DanmuEffect("闪电跃动", "⚡", Color.parseColor("#FEF08A"), Color.parseColor("#EAB308")),
                DanmuEffect("火箭喷射", "🚀", Color.parseColor("#E0F2FE"), Color.parseColor("#0284C7")),
            ),
        ),
        DanmuEffectCategory(
            "自然",
            listOf(
                DanmuEffect("水滴入场", "💧", Color.parseColor("#BAE6FD"), Color.parseColor("#0284C7")),
                DanmuEffect("樱花旋舞", "🌸", Color.parseColor("#FCE7F3"), Color.parseColor("#EC4899")),
                DanmuEffect("冰晶飘雪", "❄️", Color.parseColor("#E0F2FE"), Color.parseColor("#38BDF8")),
                DanmuEffect("薄荷泡泡", "🫧", Color.parseColor("#CCFBF1"), Color.parseColor("#14B8A6")),
            ),
        ),
        DanmuEffectCategory(
            "趣味",
            listOf(
                DanmuEffect("猫爪摇摇", "🐾", Color.parseColor("#FFE4E6"), Color.parseColor("#F43F5E")),
                DanmuEffect("心跳告白", "❤️", Color.parseColor("#FECDD3"), Color.parseColor("#E11D48")),
                DanmuEffect("星芒闪耀", "⭐", Color.parseColor("#FEF9C3"), Color.parseColor("#F59E0B")),
                DanmuEffect("节拍律动", "🎵", Color.parseColor("#DDD6FE"), Color.parseColor("#8B5CF6")),
                DanmuEffect("星光喵喵", "🐱", Color.parseColor("#FFEDD5"), Color.parseColor("#FB923C")),
            ),
        ),
        DanmuEffectCategory(
            "创意",
            listOf(
                DanmuEffect("胶片放映", "🎞️", Color.parseColor("#E7E5E4"), Color.parseColor("#78716C")),
                DanmuEffect("像素飞船", "👾", Color.parseColor("#BBF7D0"), Color.parseColor("#16A34A")),
                DanmuEffect("金墨画卷", "🖌️", Color.parseColor("#FEF3C7"), Color.parseColor("#B45309")),
                DanmuEffect("蝶舞花径", "🦋", Color.parseColor("#F5D0FE"), Color.parseColor("#A21CAF")),
                DanmuEffect("锦鲤逐浪", "🐟", Color.parseColor("#FFEDD5"), Color.parseColor("#EA580C")),
                DanmuEffect("烟花绽放", "🎆", Color.parseColor("#FDE68A"), Color.parseColor("#DB2777")),
            ),
        ),
    )

    private val allEffects: List<DanmuEffect> = categories.flatMap { it.effects }

    /** 当前模式下可抽取的特效池；关闭时为空。 */
    fun poolFor(mode: String): List<DanmuEffect> = when {
        mode == MODE_OFF -> emptyList()
        mode == MODE_MIX -> allEffects
        mode.startsWith(PREFIX_CATEGORY) -> {
            val index = mode.removePrefix(PREFIX_CATEGORY).toIntOrNull() ?: -1
            categories.getOrNull(index)?.effects ?: emptyList()
        }
        mode.startsWith(PREFIX_EFFECT) -> {
            val name = mode.removePrefix(PREFIX_EFFECT)
            allEffects.filter { it.name == name }
        }
        else -> emptyList()
    }

    /**
     * 按概率为一条弹幕抽特效。seed 用弹幕序号+时间做确定性伪随机，
     * 同一份弹幕重新解析结果一致，不会每次进出都换样子。
     */
    fun pick(mode: String, probabilityPercent: Int, seed: Long): DanmuEffect? {
        if (probabilityPercent <= 0) return null
        val pool = poolFor(mode)
        if (pool.isEmpty()) return null
        val hash = mix(seed)
        if ((hash % 100).toInt() >= probabilityPercent.coerceIn(0, 100)) return null
        return pool[((hash / 100) % pool.size).toInt()]
    }

    private fun mix(seed: Long): Long {
        var x = seed * -7046029254386353131L + 0x2545F4914F6CDD1DL
        x = x xor (x ushr 33)
        x *= -49064778989728563L
        x = x xor (x ushr 29)
        return if (x == Long.MIN_VALUE) 0 else kotlin.math.abs(x)
    }

    /** 强度 0~100 映射到描边色不透明度：弱时淡、强时浓。 */
    fun glowColorWithStrength(glowColor: Int, strengthPercent: Int): Int {
        val alpha = (90 + strengthPercent.coerceIn(0, 100) * 165 / 100).coerceIn(0, 255)
        return Color.argb(alpha, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor))
    }
}
