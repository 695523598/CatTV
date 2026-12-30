package com.github.avbox.osc.util

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 播放偏好新增项：按钮布局（上排/下排顺序）+ 开播特效。
 * 与 PlaybackSettingsState 分开存，避免动内核设置结构；KV 持久化，
 * mutableStateOf 驱动播放页图标排与偏好页即时刷新。
 */

/** 可排布的播放页功能按钮。id 落盘，勿改名。 */
enum class PlayerButton(val id: String, val label: String) {
    CAST("cast", "投屏"),
    DANMU("danmu", "弹幕"),
    SUBTITLE("subtitle", "字幕"),
    AUDIO("audio", "音轨"),
    VIDEO("video", "视频轨"),
    EPISODES("episodes", "选集"),
    SPEED("speed", "调整倍速"),
    PARAMS("params", "设置"),
    ;

    companion object {
        fun byId(id: String): PlayerButton? = entries.firstOrNull { it.id == id }
    }
}

data class PlayerButtonLayout(
    val top: List<PlayerButton>,
    val bottom: List<PlayerButton>,
) {
    companion object {
        val DEFAULT = PlayerButtonLayout(
            top = listOf(
                PlayerButton.CAST, PlayerButton.DANMU, PlayerButton.SUBTITLE,
                PlayerButton.AUDIO, PlayerButton.VIDEO, PlayerButton.EPISODES,
            ),
            bottom = listOf(PlayerButton.SPEED, PlayerButton.PARAMS),
        )

        /** 落盘格式 "cast,danmu|speed,params"；解析容错，缺的按钮按默认行补回末尾。 */
        fun parse(raw: String): PlayerButtonLayout {
            if (raw.isBlank()) return DEFAULT
            val parts = raw.split('|')
            fun row(index: Int): List<PlayerButton> =
                parts.getOrNull(index).orEmpty().split(',')
                    .mapNotNull { PlayerButton.byId(it.trim()) }
                    .distinct()
            var top = row(0)
            var bottom = row(1).filter { it !in top }
            val missing = PlayerButton.entries.filter { it !in top && it !in bottom }
            missing.forEach { button ->
                if (button in DEFAULT.bottom) bottom = bottom + button else top = top + button
            }
            return PlayerButtonLayout(top, bottom)
        }
    }

    fun serialize(): String =
        top.joinToString(",") { it.id } + "|" + bottom.joinToString(",") { it.id }
}

/** 开播特效。id 落盘，勿改名；category/label 照参考视频。 */
enum class OpenEffect(val id: String, val label: String, val category: String) {
    NONE("none", "原样", "经典"),
    POSTER_VINYL("poster_vinyl", "海报唱片", "海报动效"),
    FLIP_CARD("flip_card", "立体翻卡", "海报动效"),
    FILMSTRIP("filmstrip", "胶片连拍", "海报动效"),
    CAT_SHADOW("cat_shadow", "猫影开场", "CatTV精选"),
    AURORA("aurora", "极光流幕", "CatTV精选"),
    STARFIELD("starfield", "星海穿梭", "CatTV精选"),
    INK("ink", "水墨挥毫", "CatTV精选"),
    APERTURE("aperture", "镜头光圈", "CatTV精选"),
    CINEMA("cinema", "银幕开场", "电影感"),
    SOFT_FOCUS("soft_focus", "柔焦叠化", "电影感"),
    FILM_LEAK("film_leak", "胶片漏光", "电影感"),
    DIAGONAL("diagonal", "斜幕", "经典"),
    STAR_GRID("star_grid", "星格", "经典"),
    CIRCLE("circle", "圆幕扩散", "经典"),
    BLINDS("blinds", "百叶开合", "经典"),
    // 动态组（2026-12-31 新增，动作感强；老 id 不变向后兼容）
    INK_WAVE("ink_wave", "墨浪翻涌", "动态"),
    PARTICLE_GATHER("particle_gather", "粒子汇聚", "动态"),
    LIGHT_BEAM("light_beam", "光束揭幕", "动态"),
    DEPTH_PUSH("depth_push", "景深推镜", "动态"),
    SHARD_ASSEMBLE("shard_assemble", "碎片拼合", "动态"),
    RIPPLE("ripple", "涟漪扩散", "动态"),
    FLAME_EDGE("flame_edge", "火焰燃开", "动态"),
    STAR_VORTEX("star_vortex", "星尘旋涡", "动态"),
    ;

    companion object {
        val CATEGORIES = listOf("海报动效", "CatTV精选", "动态", "电影感", "经典")
        fun byId(id: String): OpenEffect = entries.firstOrNull { it.id == id } ?: INK
    }
}

object PlaybackPrefs {

    val OPEN_EFFECT_DURATIONS = listOf(400, 680, 900, 1200)

    private var layoutState by mutableStateOf(
        PlayerButtonLayout.parse(KV.get(KVKeys.PLAYER_BUTTON_LAYOUT, ""))
    )
    val buttonLayout: PlayerButtonLayout get() = layoutState

    fun setButtonLayout(layout: PlayerButtonLayout) {
        KV.put(KVKeys.PLAYER_BUTTON_LAYOUT, layout.serialize())
        layoutState = layout
    }

    private var effectState by mutableStateOf(
        OpenEffect.byId(KV.get(KVKeys.OPEN_EFFECT, OpenEffect.INK.id))
    )
    val openEffect: OpenEffect get() = effectState

    fun setOpenEffect(effect: OpenEffect) {
        KV.put(KVKeys.OPEN_EFFECT, effect.id)
        effectState = effect
    }

    private var durationState by mutableStateOf(
        KV.get(KVKeys.OPEN_EFFECT_DURATION_MS, 900)
            .let { if (it in OPEN_EFFECT_DURATIONS) it else 900 }
    )
    val openEffectDurationMs: Int get() = durationState

    fun setOpenEffectDurationMs(ms: Int) {
        val value = if (ms in OPEN_EFFECT_DURATIONS) ms else 900
        KV.put(KVKeys.OPEN_EFFECT_DURATION_MS, value)
        durationState = value
    }

    // ---- 播放行为（照模板补齐，2026-12-31）----
    // 播放时常显时间 / TMDB 艺术字常驻 / 点击播放直接全屏（默认开）/
    // 全屏跟随手机方向 / 下滑全屏播放 / 旋转自动全屏 / 短剧模式 / 后台播放。
    // mutableStateOf 驱动设置页与播放页即时刷新，KV 落盘。

    private var alwaysShowTimeState by mutableStateOf(KV.get(KVKeys.PLAY_ALWAYS_SHOW_TIME, false))
    val alwaysShowTime: Boolean get() = alwaysShowTimeState
    fun setAlwaysShowTime(value: Boolean) {
        KV.put(KVKeys.PLAY_ALWAYS_SHOW_TIME, value); alwaysShowTimeState = value
    }

    private var logoResidentState by mutableStateOf(KV.get(KVKeys.PLAY_LOGO_RESIDENT, false))
    val logoResident: Boolean get() = logoResidentState
    fun setLogoResident(value: Boolean) {
        KV.put(KVKeys.PLAY_LOGO_RESIDENT, value); logoResidentState = value
    }

    private var directFullscreenState by mutableStateOf(KV.get(KVKeys.PLAY_DIRECT_FULLSCREEN, true))
    val directFullscreen: Boolean get() = directFullscreenState
    fun setDirectFullscreen(value: Boolean) {
        KV.put(KVKeys.PLAY_DIRECT_FULLSCREEN, value); directFullscreenState = value
    }

    private var followOrientationState by mutableStateOf(KV.get(KVKeys.PLAY_FOLLOW_ORIENTATION, false))
    val followOrientation: Boolean get() = followOrientationState
    fun setFollowOrientation(value: Boolean) {
        KV.put(KVKeys.PLAY_FOLLOW_ORIENTATION, value); followOrientationState = value
    }

    private var swipeDownFullscreenState by mutableStateOf(KV.get(KVKeys.PLAY_SWIPE_DOWN_FULLSCREEN, false))
    val swipeDownFullscreen: Boolean get() = swipeDownFullscreenState
    fun setSwipeDownFullscreen(value: Boolean) {
        KV.put(KVKeys.PLAY_SWIPE_DOWN_FULLSCREEN, value); swipeDownFullscreenState = value
    }

    private var rotateAutoFullscreenState by mutableStateOf(KV.get(KVKeys.PLAY_ROTATE_AUTO_FULLSCREEN, false))
    val rotateAutoFullscreen: Boolean get() = rotateAutoFullscreenState
    fun setRotateAutoFullscreen(value: Boolean) {
        KV.put(KVKeys.PLAY_ROTATE_AUTO_FULLSCREEN, value); rotateAutoFullscreenState = value
    }

    private var shortDramaModeState by mutableStateOf(KV.get(KVKeys.PLAY_SHORT_DRAMA_MODE, false))
    val shortDramaMode: Boolean get() = shortDramaModeState
    fun setShortDramaMode(value: Boolean) {
        KV.put(KVKeys.PLAY_SHORT_DRAMA_MODE, value); shortDramaModeState = value
    }

    private var backgroundPlayState by mutableStateOf(KV.get(KVKeys.PLAY_BACKGROUND_PLAY, false))
    val backgroundPlay: Boolean get() = backgroundPlayState
    fun setBackgroundPlay(value: Boolean) {
        KV.put(KVKeys.PLAY_BACKGROUND_PLAY, value); backgroundPlayState = value
    }

    /**
     * 小窗手势请求进全屏的回调：DetailActivity 在前台时注册、销毁时清除。
     * 播放 overlay 不直接持有详情页引用，经此回调走 vm 的全屏入口（带就绪校验）。
     */
    @Volatile
    var onRequestFullscreen: (() -> Unit)? = null

    // ---- 字幕与音轨（第五组）同源状态 ----
    // 设置独立页「字幕与音轨」读写 KV；改动经监听（播放页不放调节面板）
    // 实时下发到播放容器（PlayContainer 注册监听应用偏移/样式/MPV 参数），
    // 播放中调节立即生效。偏移为屏宽/屏高百分比 -50..50、5 一档，0 默认；
    // 垂直正值向下、水平正值向右。styleCustomized=false 时不覆盖既有字幕
    // 样式，首次改字号/颜色/描边/背景后置 true，恢复全部默认时清掉。

    private var subtitleAdjustState by mutableStateOf(loadSubtitleAdjust())
    val subtitleAdjust: SubtitleAdjust get() = subtitleAdjustState

    private val subtitleAdjustListeners = mutableListOf<() -> Unit>()

    fun addSubtitleAdjustListener(listener: () -> Unit) {
        if (listener !in subtitleAdjustListeners) subtitleAdjustListeners += listener
    }

    fun removeSubtitleAdjustListener(listener: () -> Unit) {
        subtitleAdjustListeners -= listener
    }

    private fun loadSubtitleAdjust(): SubtitleAdjust = SubtitleAdjust(
        offsetXPercent = snapSubtitlePercent5(KV.get(KVKeys.SUBTITLE_OFFSET_X_PERCENT, 0), -50, 50),
        offsetYPercent = snapSubtitlePercent5(KV.get(KVKeys.SUBTITLE_OFFSET_Y_PERCENT, 0), -50, 50),
        fontScalePercent = snapSubtitlePercent5(KV.get(KVKeys.SUBTITLE_FONT_SCALE_PERCENT, 100), 50, 200),
        textColorArgb = KV.get(KVKeys.SUBTITLE_TEXT_COLOR, SUBTITLE_COLOR_WHITE),
        edgeEnabled = KV.get(KVKeys.SUBTITLE_EDGE_ENABLED, true),
        edgeWidth = KV.get(KVKeys.SUBTITLE_EDGE_WIDTH, 2).coerceIn(0, 10),
        bgAlphaPercent = snapSubtitlePercent5(KV.get(KVKeys.SUBTITLE_BG_ALPHA_PERCENT, 0), 0, 100),
        delayMs = (KV.get(KVKeys.SUBTITLE_DELAY_MS, 0).coerceIn(-5000, 5000) / 500) * 500,
        styleCustomized = KV.get(KVKeys.SUBTITLE_STYLE_CUSTOMIZED, false),
    )

    private fun updateSubtitleAdjust(next: SubtitleAdjust) {
        if (next == subtitleAdjustState) return
        subtitleAdjustState = next
        subtitleAdjustListeners.toList().forEach { runCatching { it() } }
    }

    fun setSubtitleOffsetX(percent: Int) {
        val value = snapSubtitlePercent5(percent, -50, 50)
        KV.put(KVKeys.SUBTITLE_OFFSET_X_PERCENT, value)
        updateSubtitleAdjust(subtitleAdjustState.copy(offsetXPercent = value))
    }

    fun setSubtitleOffsetY(percent: Int) {
        val value = snapSubtitlePercent5(percent, -50, 50)
        KV.put(KVKeys.SUBTITLE_OFFSET_Y_PERCENT, value)
        updateSubtitleAdjust(subtitleAdjustState.copy(offsetYPercent = value))
    }

    fun resetSubtitleOffset() {
        KV.put(KVKeys.SUBTITLE_OFFSET_X_PERCENT, 0)
        KV.put(KVKeys.SUBTITLE_OFFSET_Y_PERCENT, 0)
        updateSubtitleAdjust(subtitleAdjustState.copy(offsetXPercent = 0, offsetYPercent = 0))
    }

    private fun markSubtitleStyleCustomized(next: SubtitleAdjust): SubtitleAdjust {
        if (!next.styleCustomized) KV.put(KVKeys.SUBTITLE_STYLE_CUSTOMIZED, true)
        return next.copy(styleCustomized = true)
    }

    fun setSubtitleFontScale(percent: Int) {
        val value = snapSubtitlePercent5(percent, 50, 200)
        KV.put(KVKeys.SUBTITLE_FONT_SCALE_PERCENT, value)
        updateSubtitleAdjust(markSubtitleStyleCustomized(subtitleAdjustState.copy(fontScalePercent = value)))
    }

    fun setSubtitleTextColor(argb: Int) {
        KV.put(KVKeys.SUBTITLE_TEXT_COLOR, argb)
        updateSubtitleAdjust(markSubtitleStyleCustomized(subtitleAdjustState.copy(textColorArgb = argb)))
    }

    fun setSubtitleEdgeEnabled(enabled: Boolean) {
        KV.put(KVKeys.SUBTITLE_EDGE_ENABLED, enabled)
        updateSubtitleAdjust(markSubtitleStyleCustomized(subtitleAdjustState.copy(edgeEnabled = enabled)))
    }

    fun setSubtitleEdgeWidth(width: Int) {
        val value = width.coerceIn(0, 10)
        KV.put(KVKeys.SUBTITLE_EDGE_WIDTH, value)
        updateSubtitleAdjust(markSubtitleStyleCustomized(subtitleAdjustState.copy(edgeWidth = value)))
    }

    fun setSubtitleBgAlpha(percent: Int) {
        val value = snapSubtitlePercent5(percent, 0, 100)
        KV.put(KVKeys.SUBTITLE_BG_ALPHA_PERCENT, value)
        updateSubtitleAdjust(markSubtitleStyleCustomized(subtitleAdjustState.copy(bgAlphaPercent = value)))
    }

    fun setSubtitleDelayMs(ms: Int) {
        val value = (ms.coerceIn(-5000, 5000) / 500) * 500
        KV.put(KVKeys.SUBTITLE_DELAY_MS, value)
        updateSubtitleAdjust(subtitleAdjustState.copy(delayMs = value))
    }

    fun resetSubtitleAdjust() {
        val next = SubtitleAdjust()
        KV.put(KVKeys.SUBTITLE_OFFSET_X_PERCENT, next.offsetXPercent)
        KV.put(KVKeys.SUBTITLE_OFFSET_Y_PERCENT, next.offsetYPercent)
        KV.put(KVKeys.SUBTITLE_FONT_SCALE_PERCENT, next.fontScalePercent)
        KV.put(KVKeys.SUBTITLE_TEXT_COLOR, next.textColorArgb)
        KV.put(KVKeys.SUBTITLE_EDGE_ENABLED, next.edgeEnabled)
        KV.put(KVKeys.SUBTITLE_EDGE_WIDTH, next.edgeWidth)
        KV.put(KVKeys.SUBTITLE_BG_ALPHA_PERCENT, next.bgAlphaPercent)
        KV.put(KVKeys.SUBTITLE_DELAY_MS, next.delayMs)
        KV.put(KVKeys.SUBTITLE_STYLE_CUSTOMIZED, false)
        updateSubtitleAdjust(next)
    }
}

/**
 * 字幕画面调节值。字号为缩放百分比 50..200（5 一档）；背景透明度
 * 0..100（5 一档，0 全透明）；延迟毫秒 -5000..5000（500 一档，正值推迟）。
 */
data class SubtitleAdjust(
    val offsetXPercent: Int = 0,
    val offsetYPercent: Int = 0,
    val fontScalePercent: Int = 100,
    val textColorArgb: Int = SUBTITLE_COLOR_WHITE,
    val edgeEnabled: Boolean = true,
    val edgeWidth: Int = 2,
    val bgAlphaPercent: Int = 0,
    val delayMs: Int = 0,
    val styleCustomized: Boolean = false,
)

const val SUBTITLE_COLOR_WHITE: Int = 0xFFFFFFFF.toInt()

/** 字幕颜色预置色板（名称 to ARGB），设置页菜单与播放页色板共用。 */
val SUBTITLE_COLOR_PALETTE: List<Pair<String, Int>> = listOf(
    "白色" to SUBTITLE_COLOR_WHITE,
    "黄色" to 0xFFFFE45C.toInt(),
    "青色" to 0xFF7FE7DC.toInt(),
    "绿色" to 0xFF8FE388.toInt(),
    "粉色" to 0xFFFFB7D5.toInt(),
    "橙色" to 0xFFFFB86B.toInt(),
)

private fun snapSubtitlePercent5(value: Int, min: Int, max: Int): Int =
    ((value.coerceIn(min, max) + if (value >= 0) 2 else -2) / 5) * 5
