package com.github.avbox.osc.util.kv

import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.kvcodec.KVDecoder
import com.google.gson.JsonArray
import com.google.gson.reflect.TypeToken

import java.lang.reflect.Type

class KVKeySpec : KVDecoder.TypeRegistry {

    override fun typeOf(key: String): Type? {
        val type = TYPES[key]
        return type ?: typeOfDynamic(key)
    }

    companion object {
        @JvmField
        val JS_RUNTIME_PREFIX = "jsRuntime_"
        @JvmField
        val CACHE_PREFIX = "cache_"

        private val TYPES: MutableMap<String, Type> = HashMap()

        @JvmStatic
        fun typeOfDynamic(key: String): Type? {
            if (key.startsWith(KVKeys.LIVE_GROUP_INDEX)) return TYPES[KVKeys.LIVE_GROUP_INDEX]
            if (key.startsWith(KVKeys.HOME_LAYOUT_SECTIONS_PREFIX)) return TYPES[KVKeys.API_URL]
            if (key.startsWith(KVKeys.HOME_LAYOUT_DISPERSED_PREFIX)) return TYPES[KVKeys.API_URL]
            if (key.startsWith(JS_RUNTIME_PREFIX) || key.startsWith(CACHE_PREFIX)) return TYPES[KVKeys.API_URL]
            return null
        }

        @JvmStatic
        fun registeredCount(): Int {
            return TYPES.size
        }

        private fun register(key: String, sample: Any) {
            TYPES[key] = TypeToken.get(sample.javaClass).type
        }

        private fun register(key: String, type: TypeToken<*>) {
            TYPES[key] = type.type
        }

        init {
            register(KVKeys.API_URL, "")
            register(KVKeys.EPG_URL, "")
            register(KVKeys.API_LINE_SOURCE, "")
            register(KVKeys.HOME_API, "")
            register(KVKeys.DEFAULT_PARSE, "")
            register(KVKeys.EXO_DECODE, "")
            register(KVKeys.LIVE_CHANNEL, "")
            register(KVKeys.DOH_JSON, "")
            register(KVKeys.LIVE_API_URL, "")
            register(KVKeys.REMOTE_TVBOX, "")
            register(KVKeys.DANMU_API, "")
            register(KVKeys.THEME_PALETTE_STYLE, "")
            register(KVKeys.PICTURE_PRESET, "")
            register(KVKeys.ANIME4K_TIER, "")
            register(KVKeys.ANIME4K_SHARPEN, 1.0f)
            register(KVKeys.ANIME4K_DEBLUR, false)
            register(KVKeys.HOME_HOT, "")
            register(KVKeys.HOME_HOT_DAY, "")
            register(KVKeys.THUNDER_IMEI, "")
            register(KVKeys.THUNDER_MAC, "")
            register(KVKeys.TMDB_API_KEY, "")
            register(KVKeys.TMDB_API_BASE, "")
            register(KVKeys.TMDB_IMAGE_BASE, "")

            register(KVKeys.PLAY_TYPE, 0)
            register(KVKeys.PLAY_TYPE_AUTO_MIGRATED, false)
            register(KVKeys.PLAY_RENDER, 0)
            register(KVKeys.PLAY_SCALE, 0)
            register(KVKeys.LIVE_PLAY_SCALE, 0)
            register(KVKeys.DOH_URL, 0)
            register(KVKeys.HISTORY_NUM, 0)
            register(KVKeys.LIVE_CONNECT_TIMEOUT, 0)
            register(KVKeys.SUBTITLE_TEXT_SIZE, 0)
            register(KVKeys.SUBTITLE_TIME_DELAY, 0)
            register(KVKeys.SUBTITLE_EXO_SCALE, 0)
            register(KVKeys.SUBTITLE_TEXT_STYLE, 0)
            register(KVKeys.LIVE_GROUP_INDEX, 0)
            register(KVKeys.SEARCH_THREADS, 0)
            register(KVKeys.LONG_PRESS_SPEED, 0)
            register(KVKeys.TMDB_POSTER_STYLE, 0)
            register(KVKeys.BUFFER_TIMES, 0)
            register(KVKeys.PRELOAD_DURATION, 0)
            register(KVKeys.EXO_CACHE_SIZE_MB, 0)
            register(KVKeys.DANMU_MAX_LINE, 0)
            register(KVKeys.DANMU_SOURCE_PRIORITY, 0)
            register(KVKeys.THEME_SOURCE, 0)
            register(KVKeys.THEME_MODE, 0)
            register(KVKeys.THEME_SEED, 0)
            register(KVKeys.NAV_BAR_COLOR, 0)
            // LIQUID_GLASS_BLUR/DISTORTION 是 Float，见下方 Float 组（此处曾重复注册 Int 死注册）
            register(KVKeys.COLLECT_COLUMNS, 0)

            register(KVKeys.PLAYER_IS_LIVE, false)
            register(KVKeys.LIVE_CHANNEL_REVERSE, false)
            register(KVKeys.LIVE_CROSS_GROUP, false)
            register(KVKeys.LIVE_SHOW_NET_SPEED, false)
            register(KVKeys.LIVE_SHOW_TIME, false)
            register(KVKeys.M3U8_PURIFY, false)
            register(KVKeys.AUTO_SWITCH_LINE, false)
            register(KVKeys.DEFAULT_LOAD_LIVE, false)
            register(KVKeys.INCOGNITO, false)
            register(KVKeys.HIDE_STATUS_BAR, false)
            register(KVKeys.GESTURE_CONTROL_DISABLED, false)
            register(KVKeys.NAV_ANIMATION_DISABLED, false)
            register(KVKeys.NAV_LIVE_HIDDEN, false)
            register(KVKeys.NAV_STUDIO_MIGRATED, false)
            register(KVKeys.MUSIC_AUTO_OPEN_PAGE, true)
            register(KVKeys.PLAY_TUNNEL, false)
            register(KVKeys.PLAY_PREFER_AAC, false)
            register(KVKeys.ANIME4K_ENABLED, false)
            register(KVKeys.KERNEL_PREWARM, false)
            register(KVKeys.EXO_VIDEO_DYNAMIC_SCHEDULING, false)
            register(KVKeys.PRELOAD_NEXT_EPISODE, true)
            register(KVKeys.AUTO_SKIP_SEGMENTS, false)
            register(KVKeys.SKIP_RECOGNIZE_OPENING, false)
            register(KVKeys.SKIP_RECOGNIZE_ENDING, false)
            register(KVKeys.SKIP_AUTO_OPENING, false)
            register(KVKeys.SKIP_AUTO_ENDING, false)
            register(KVKeys.SKIP_SHOW_PROMPT, false)
            register(KVKeys.SKIP_TVMAZE_MATCH, false)
            register(KVKeys.AGE_RATING_STYLE, "")
            register(KVKeys.AGE_RATING_CORNER_BADGE, false)
            register(KVKeys.AGE_RATING_CORNER_DURATION, "")
            register(KVKeys.HOME_EXTRA_SECTION_ORDER, "")
            register(KVKeys.HOME_EXTRA_SECTION_HIDDEN, "")
            register(KVKeys.HOME_HERO_SOURCE, "")
            register(KVKeys.HOME_HERO_COUNT, 0)
            register(KVKeys.HOME_HERO_INTERVAL, 0)
            register(KVKeys.HOME_POSTER_ENTRANCE_EFFECT, "")
            register(KVKeys.HOME_POSTER_ENTRANCE_DURATION_MS, 0)
            register(KVKeys.HOME_CATS_CARD_SIZE, "")
            register(KVKeys.HOME_PLATFORM_CARD_SIZE, "")
            register(KVKeys.HOME_HOT_CARD_SIZE, "")
            register(KVKeys.HOME_PLATFORM_HOT_CARD_SIZE, "")
            register(KVKeys.HOME_STUDIO_CARD_SIZE, "")
            register(KVKeys.HOME_SHOW_WATCH_HISTORY, false)
            register(KVKeys.HOME_SHOW_FILTER_BUTTON, false)
            register(KVKeys.ISO_LPCM, true)
            register(KVKeys.ISO_TRUEHD_CORE, true)
            register(KVKeys.ISO_PGS, true)
            register(KVKeys.PLAY_CACHE, false)
            register(KVKeys.DANMU_OPEN, false)
            register(KVKeys.DANMU_RANDOM_COLOR, false)
            register(KVKeys.DANMU_API_USE_DEFAULT, false)
            register(KVKeys.LIQUID_GLASS_NAVBAR, false)
            register(KVKeys.LIQUID_GLASS_CONTROLS, false)
            register(KVKeys.LIQUID_GLASS_DISPERSION, false)
            register(KVKeys.THEME_PURE_BLACK, false)
            register(KVKeys.TMDB_ENABLE, false)

            register(KVKeys.LIQUID_GLASS_BLUR, 0f)
            register(KVKeys.LIQUID_GLASS_DISTORTION, 0f)
            register(KVKeys.LIQUID_GLASS_TRANSLUCENCY, 0f)
            register(KVKeys.DANMU_SPEED, 0f)
            register(KVKeys.DANMU_ALPHA, 0f)
            register(KVKeys.DANMU_SIZE_SCALE, 0f)
            register(KVKeys.SUBTITLE_EXO_POSITION, 0f)
            register(KVKeys.PICTURE_SATURATION, 0f)
            register(KVKeys.PICTURE_CONTRAST, 0f)
            register(KVKeys.PICTURE_BRIGHTNESS, 0f)
            register(KVKeys.PICTURE_GAMMA, 0f)
            register(KVKeys.PICTURE_HUE, 0f)
            register(KVKeys.PICTURE_TEMPERATURE, 0f)
            register(KVKeys.PICTURE_SHARPNESS, 0f)
            register(KVKeys.PICTURE_SHADOW_LIFT, 0f)

            register(KVKeys.SEARCH_HISTORY, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.API_HISTORY, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.LIVE_API_HISTORY, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.API_LINE_LIST, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.LIVE_API_LINE_LIST, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.BOOT_LOADING_JAR, "")
            register(KVKeys.BOOT_LOADING_SCOPE, "")
            register(KVKeys.BOOT_SAFE_DISABLED, "")
            register(KVKeys.BOOT_DISABLED_SOURCES, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.BOOT_DISABLED_JARS, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.BOOT_VOD_SOURCE, "")
            register(KVKeys.BOOT_LIVE_SOURCE, "")
            register(KVKeys.BOOT_LOADING_COUNT, 0L)
            register(KVKeys.BOOT_LAST_ATTEMPT_AT, 0L)
            register(KVKeys.BOOT_LOAD_START_ELAPSED, 0L)
            register(KVKeys.SUBSCRIBE_LIST, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.LIVE_SUBSCRIBE_LIST, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.SOURCE_SETS, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.SOURCE_SET_ACTIVE, "")
            register(KVKeys.SOURCE_SET_MEMBERS, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.SOURCE_SET_DISABLED, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.CUSTOM_PY_SETS, "")
            register(KVKeys.LOCAL_SOURCE_TREES, object : TypeToken<ArrayList<String>>() {
            })
            register(KVKeys.LIVE_GROUP_LIST, TypeToken.get(JsonArray::class.java))

            // 补注册此前漏注册的真键（类型对照各使用处默认值）：
            // 未注册时带默认值读靠 KVDecoder 兜底、无默认值读（如 APP_ICON_ALIAS）必回 null。
            register(KVKeys.LIVE_API_LINE_SOURCE, "")
            register(KVKeys.MDBLIST_API_KEY, "")
            register(KVKeys.MDBLIST_API_BASE, "")
            register(KVKeys.PLAYER_BUTTON_LAYOUT, "")
            register(KVKeys.OPEN_EFFECT, "")
            register(KVKeys.APP_ICON_ALIAS, "")
            register(KVKeys.DANMU_EFFECT_MODE, "")
            register(KVKeys.DANMU_MATCH_MEMORY, "")
            register(KVKeys.NAV_CUSTOM_ENTRIES, "")
            register(KVKeys.OPEN_EFFECT_DURATION_MS, 0)
            register(KVKeys.PLAY_ALWAYS_SHOW_TIME, false)
            register(KVKeys.PLAY_LOGO_RESIDENT, false)
            register(KVKeys.PLAY_DIRECT_FULLSCREEN, false)
            register(KVKeys.PLAY_FOLLOW_ORIENTATION, false)
            register(KVKeys.PLAY_SWIPE_DOWN_FULLSCREEN, false)
            register(KVKeys.PLAY_ROTATE_AUTO_FULLSCREEN, false)
            register(KVKeys.PLAY_SHORT_DRAMA_MODE, false)
            register(KVKeys.PLAY_BACKGROUND_PLAY, false)
            register(KVKeys.DANMU_COLOR_MODE, 0)
            register(KVKeys.DANMU_MARGIN_V, 0)
            register(KVKeys.DANMU_MARGIN_H, 0)
            register(KVKeys.DANMU_BOTTOM_RESERVE, 0)
            register(KVKeys.DANMU_EFFECT_PROBABILITY, 0)
            register(KVKeys.DANMU_EFFECT_STRENGTH, 0)
            register(KVKeys.NAV_LABEL_FONT_SP, 0)
            register(KVKeys.NAV_LABEL_COLOR, 0)
            register(KVKeys.NAV_HEIGHT_PCT, 0)
            register(KVKeys.NAV_ICON_PCT, 0)
            register(KVKeys.NAV_ICON_SPACING_DP, 0)
            register(KVKeys.TOP_BUTTON_PCT, 0)
            register(KVKeys.SEARCH_BUTTON_PCT, 0)
            register(KVKeys.SEARCH_ICON_PCT, 0)
            register(KVKeys.DANMU_DELAY_MS, 0L)
            register(KVKeys.DANMU_STROKE_WIDTH, 0f)
            register(KVKeys.APP_ICON_CUSTOM, false)
            register(KVKeys.DANMU_BOLD, false)
            register(KVKeys.DANMU_MERGE_DUPLICATE, false)
            register(KVKeys.DANMU_SHOW_SCROLL, false)
            register(KVKeys.DANMU_SHOW_TOP, false)
            register(KVKeys.DANMU_SHOW_BOTTOM, false)
            register(KVKeys.DANMU_AUTO_MATCH, false)
            register(KVKeys.NAV_LABEL_BOLD, false)

            register(KVKeys.LIVE_WEB_HEADER, object : TypeToken<HashMap<String, String>>() {
            })
            register(KVKeys.SOURCES_FOR_SEARCH, object : TypeToken<HashMap<String, HashMap<String, String>>>() {
            })
            register(KVKeys.SOURCE_NAME_CACHE, object : TypeToken<HashMap<String, String>>() {
            })

            // 字幕与音轨（第五组）
            register(KVKeys.SUBTITLE_OFFSET_X_PERCENT, 0)
            register(KVKeys.SUBTITLE_OFFSET_Y_PERCENT, 0)
            register(KVKeys.AUDIO_AAC_PREFERRED, false)
            register(KVKeys.SUBTITLE_FONT_SCALE_PERCENT, 0)
            register(KVKeys.SUBTITLE_TEXT_COLOR, 0)
            register(KVKeys.SUBTITLE_EDGE_ENABLED, false)
            register(KVKeys.SUBTITLE_EDGE_WIDTH, 0)
            register(KVKeys.SUBTITLE_BG_ALPHA_PERCENT, 0)
            register(KVKeys.SUBTITLE_DELAY_MS, 0)
            register(KVKeys.SUBTITLE_STYLE_CUSTOMIZED, false)
            // 影视徽章（照模板构造）
            register(KVKeys.MEDIA_BADGES_ENABLED, true)
            register(KVKeys.MEDIA_BADGES_PACKS, "")
            register(KVKeys.MEDIA_BADGES_PLAYER_SHOW, true)
            register(KVKeys.MEDIA_BADGES_FOLLOW_CONTROLS, true)
            register(KVKeys.MEDIA_BADGES_MULTI_PACK, false)
            register(KVKeys.MEDIA_BADGES_SHOW_ADULT_RELEASE, true)
            register(KVKeys.MEDIA_BADGES_SIZE_DP, 28)
            register(KVKeys.MEDIA_BADGES_STUDIO_PERCENT, 80)
            register(KVKeys.MEDIA_BADGES_DOUBLE_ROW, true)
            register(KVKeys.MEDIA_BADGES_PER_ROW_MAX, 6)
            register(KVKeys.MEDIA_BADGES_AUTO_CAROUSEL, true)
            register(KVKeys.MEDIA_BADGES_CAROUSEL_SEC, 2)
            register(KVKeys.MEDIA_BADGES_PER_PAGE_MAX, 12)
            register(KVKeys.MEDIA_BADGES_DOUBLE_ROW_V2, false)
            register(KVKeys.MEDIA_BADGES_ON_DEMAND, true)
            register(KVKeys.MEDIA_BADGES_AUTO_UPDATE, true)
            register(KVKeys.MEDIA_BADGES_CURRENT_PACK, "")
            register(KVKeys.MEDIA_BADGES_UNIFORM_SIZE, true)
            register(KVKeys.MEDIA_BADGES_CORNER_RADIUS_DP, 6)
            register(KVKeys.MEDIA_BADGES_OPACITY_PERCENT, 100)
            register(KVKeys.MEDIA_BADGES_FONT_PERCENT, 100)
            register(KVKeys.MEDIA_BADGES_ORDER_MODE, 0)
            register(KVKeys.MEDIA_BADGES_BUILTIN_STATE, "")
            register(KVKeys.MEDIA_BADGES_OWN_REMOVED, "")
            register(KVKeys.MEDIA_BADGES_DISABLED_GROUPS, "")
            register(KVKeys.MEDIA_BADGES_DISABLED_RULES, "")
            register(KVKeys.MEDIA_BADGES_PINNED_GROUPS, "")
            register(KVKeys.MEDIA_BADGES_CUSTOM_SHOP, "")
            register(KVKeys.MEDIA_BADGES_LAST_UPDATE, 0L)
        }
    }
}
