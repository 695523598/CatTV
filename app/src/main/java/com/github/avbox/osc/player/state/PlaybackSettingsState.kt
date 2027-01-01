package com.github.avbox.osc.player.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.player.effect.anime4k.Anime4kTier
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.KV

data class PlaybackSettingsConfig(
    val playType: Int,
    val playRender: Int,
    val playScale: Int,
    val exoDecode: String,
    val anime4kTier: String,
    val kernelPrewarm: Boolean,
    val playTunnel: Boolean,
    val preferAac: Boolean,
    val autoSwitchLine: Boolean,
    val m3u8Purify: Boolean,
    val bufferTimes: Int,
    val playCache: Boolean,
    val exoCacheSizeMb: Int,
    val preloadNextEpisode: Boolean,
    val autoSkipSegments: Boolean,
    val skipRecognizeOpening: Boolean,
    val skipRecognizeEnding: Boolean,
    val skipAutoOpening: Boolean,
    val skipAutoEnding: Boolean,
    val skipShowPrompt: Boolean,
    val skipTvmazeMatch: Boolean,
    val preloadDuration: Int,
    val anime4kEnabled: Boolean,
    val anime4kDeblur: Boolean,
    val subtitleTextStyle: Int,
)

object PlaybackSettingsState {

    private var current by mutableStateOf(load())

    val config: PlaybackSettingsConfig get() = current

    // 默认自动（Media3 优先，失败换 MPV）；旧版手动选的 Media3 一次性迁到自动，
    // 迁移后用户再手动选 Media3/MPV 不再覆盖。
    private fun loadPlayType(): Int {
        val stored = PlayerCatalog.normalize(KV.get(KVKeys.PLAY_TYPE, PlayerCatalog.TYPE_AUTO))
        if (!KV.get(KVKeys.PLAY_TYPE_AUTO_MIGRATED, false)) {
            KV.put(KVKeys.PLAY_TYPE_AUTO_MIGRATED, true)
            if (stored == PlayerCatalog.TYPE_MEDIA3) {
                KV.put(KVKeys.PLAY_TYPE, PlayerCatalog.TYPE_AUTO)
                return PlayerCatalog.TYPE_AUTO
            }
        }
        return stored
    }

    private fun load(): PlaybackSettingsConfig = PlaybackSettingsConfig(
        playType = loadPlayType(),
        playRender = KV.get(KVKeys.PLAY_RENDER, 1),
        playScale = KV.get(KVKeys.PLAY_SCALE, 0),
        exoDecode = KV.get(KVKeys.EXO_DECODE, "硬解码"), // i18n: keep
        anime4kTier = Anime4kTier.byName(KV.get(KVKeys.ANIME4K_TIER, Anime4kTier.default.name)).name,
        kernelPrewarm = KV.get(KVKeys.KERNEL_PREWARM, KVKeys.KERNEL_PREWARM_DEFAULT),
        playTunnel = KV.get(KVKeys.PLAY_TUNNEL, false),
        // AAC 优先新键 audio_aac_preferred；未写过时回退旧键 play_prefer_aac，
        // 避免老用户已开的开关被新键默认值冲掉。写入时双写（见 setter）。
        preferAac = KV.get(
            KVKeys.AUDIO_AAC_PREFERRED,
            KV.get(KVKeys.PLAY_PREFER_AAC, false),
        ),
        autoSwitchLine = KV.get(KVKeys.AUTO_SWITCH_LINE, KVKeys.AUTO_SWITCH_LINE_DEFAULT),
        m3u8Purify = KV.get(KVKeys.M3U8_PURIFY, false),
        bufferTimes = KV.get(KVKeys.BUFFER_TIMES, KVKeys.BUFFER_TIMES_DEFAULT),
        playCache = KV.get(KVKeys.PLAY_CACHE, false),
        exoCacheSizeMb = KV.get(KVKeys.EXO_CACHE_SIZE_MB, KVKeys.EXO_CACHE_SIZE_MB_DEFAULT),
        preloadNextEpisode = KV.get(KVKeys.PRELOAD_NEXT_EPISODE, true), // 默认开下一集预载，关过的不覆盖
        autoSkipSegments = KV.get(KVKeys.AUTO_SKIP_SEGMENTS, KVKeys.AUTO_SKIP_SEGMENTS_DEFAULT),
        skipRecognizeOpening = KV.get(KVKeys.SKIP_RECOGNIZE_OPENING, true),
        skipRecognizeEnding = KV.get(KVKeys.SKIP_RECOGNIZE_ENDING, true),
        skipAutoOpening = KV.get(KVKeys.SKIP_AUTO_OPENING, false),
        skipAutoEnding = KV.get(KVKeys.SKIP_AUTO_ENDING, false),
        skipShowPrompt = KV.get(KVKeys.SKIP_SHOW_PROMPT, true),
        skipTvmazeMatch = KV.get(KVKeys.SKIP_TVMAZE_MATCH, true),
        preloadDuration = KV.get(KVKeys.PRELOAD_DURATION, KVKeys.PRELOAD_DURATION_DEFAULT),
        anime4kEnabled = KV.get(KVKeys.ANIME4K_ENABLED, false),
        anime4kDeblur = KV.get(KVKeys.ANIME4K_DEBLUR, false),
        subtitleTextStyle = KV.get(KVKeys.SUBTITLE_TEXT_STYLE, 0),
    )

    var playType: Int
        get() = current.playType
        set(value) {
            val normalized = PlayerCatalog.normalize(value)
            KV.put(KVKeys.PLAY_TYPE, normalized)
            current = current.copy(playType = normalized)
        }

    var playRender: Int
        get() = current.playRender
        set(value) {
            KV.put(KVKeys.PLAY_RENDER, value)
            current = current.copy(playRender = value)
        }

    var playScale: Int
        get() = current.playScale
        set(value) {
            KV.put(KVKeys.PLAY_SCALE, value)
            current = current.copy(playScale = value)
        }

    var exoDecode: String
        get() = current.exoDecode
        set(value) {
            KV.put(KVKeys.EXO_DECODE, value)
            current = current.copy(exoDecode = value)
        }

    var anime4kTier: String
        get() = current.anime4kTier
        set(value) {
            KV.put(KVKeys.ANIME4K_TIER, value)
            current = current.copy(anime4kTier = value)
        }

    var kernelPrewarm: Boolean
        get() = current.kernelPrewarm
        set(value) {
            KV.put(KVKeys.KERNEL_PREWARM, value)
            current = current.copy(kernelPrewarm = value)
        }

    var playTunnel: Boolean
        get() = current.playTunnel
        set(value) {
            KV.put(KVKeys.PLAY_TUNNEL, value)
            current = current.copy(playTunnel = value)
        }

    var preferAac: Boolean
        get() = current.preferAac
        set(value) {
            // 双写：新键 audio_aac_preferred 为准，旧键 play_prefer_aac 同步给
            // 内核侧既有消费方；关掉时两键同为 false，恢复原自动选轨逻辑。
            KV.put(KVKeys.AUDIO_AAC_PREFERRED, value)
            KV.put(KVKeys.PLAY_PREFER_AAC, value)
            current = current.copy(preferAac = value)
        }

    var autoSwitchLine: Boolean
        get() = current.autoSwitchLine
        set(value) {
            KV.put(KVKeys.AUTO_SWITCH_LINE, value)
            current = current.copy(autoSwitchLine = value)
        }

    var m3u8Purify: Boolean
        get() = current.m3u8Purify
        set(value) {
            KV.put(KVKeys.M3U8_PURIFY, value)
            current = current.copy(m3u8Purify = value)
        }

    var bufferTimes: Int
        get() = current.bufferTimes
        set(value) {
            KV.put(KVKeys.BUFFER_TIMES, value)
            current = current.copy(bufferTimes = value)
        }

    var playCache: Boolean
        get() = current.playCache
        set(value) {
            KV.put(KVKeys.PLAY_CACHE, value)
            current = current.copy(playCache = value)
        }

    var exoCacheSizeMb: Int
        get() = current.exoCacheSizeMb
        set(value) {
            KV.put(KVKeys.EXO_CACHE_SIZE_MB, value)
            current = current.copy(exoCacheSizeMb = value)
        }

    var preloadNextEpisode: Boolean
        get() = current.preloadNextEpisode
        set(value) {
            KV.put(KVKeys.PRELOAD_NEXT_EPISODE, value)
            current = current.copy(preloadNextEpisode = value)
        }

    var autoSkipSegments: Boolean
        get() = current.autoSkipSegments
        set(value) {
            KV.put(KVKeys.AUTO_SKIP_SEGMENTS, value)
            current = current.copy(autoSkipSegments = value)
        }

    var skipRecognizeOpening: Boolean
        get() = current.skipRecognizeOpening
        set(value) {
            KV.put(KVKeys.SKIP_RECOGNIZE_OPENING, value)
            current = current.copy(skipRecognizeOpening = value)
        }

    var skipRecognizeEnding: Boolean
        get() = current.skipRecognizeEnding
        set(value) {
            KV.put(KVKeys.SKIP_RECOGNIZE_ENDING, value)
            current = current.copy(skipRecognizeEnding = value)
        }

    var skipAutoOpening: Boolean
        get() = current.skipAutoOpening
        set(value) {
            KV.put(KVKeys.SKIP_AUTO_OPENING, value)
            current = current.copy(skipAutoOpening = value)
        }

    var skipAutoEnding: Boolean
        get() = current.skipAutoEnding
        set(value) {
            KV.put(KVKeys.SKIP_AUTO_ENDING, value)
            current = current.copy(skipAutoEnding = value)
        }

    var skipShowPrompt: Boolean
        get() = current.skipShowPrompt
        set(value) {
            KV.put(KVKeys.SKIP_SHOW_PROMPT, value)
            current = current.copy(skipShowPrompt = value)
        }

    var skipTvmazeMatch: Boolean
        get() = current.skipTvmazeMatch
        set(value) {
            KV.put(KVKeys.SKIP_TVMAZE_MATCH, value)
            current = current.copy(skipTvmazeMatch = value)
        }

    var preloadDuration: Int
        get() = current.preloadDuration
        set(value) {
            KV.put(KVKeys.PRELOAD_DURATION, value)
            current = current.copy(preloadDuration = value)
        }

    var anime4kEnabled: Boolean
        get() = current.anime4kEnabled
        set(value) {
            KV.put(KVKeys.ANIME4K_ENABLED, value)
            current = current.copy(anime4kEnabled = value)
        }

    var anime4kDeblur: Boolean
        get() = current.anime4kDeblur
        set(value) {
            KV.put(KVKeys.ANIME4K_DEBLUR, value)
            current = current.copy(anime4kDeblur = value)
        }

    var subtitleTextStyle: Int
        get() = current.subtitleTextStyle
        set(value) {
            KV.put(KVKeys.SUBTITLE_TEXT_STYLE, value)
            current = current.copy(subtitleTextStyle = value)
        }

    fun reloadSubtitleTextStyle() {
        current = current.copy(subtitleTextStyle = KV.get(KVKeys.SUBTITLE_TEXT_STYLE, 0))
    }
}
