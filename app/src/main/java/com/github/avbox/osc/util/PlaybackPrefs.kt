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
    ;

    companion object {
        val CATEGORIES = listOf("海报动效", "CatTV精选", "电影感", "经典")
        fun byId(id: String): OpenEffect = entries.firstOrNull { it.id == id } ?: NONE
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
}
