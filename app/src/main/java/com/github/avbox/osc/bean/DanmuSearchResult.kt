package com.github.avbox.osc.bean

class DanmuSearchResult(
    name: String?,
    url: String?,
    isBuiltIn: Boolean,
    /** 内置弹幕 API 的番剧 id，手动选过后记住，下次自动用同一部 */
    val animeId: String = "",
    val animeTitle: String = "",
    val episodeId: String = "",
) {
    private val rawName: String? = name
    private val rawUrl: String? = url
    private val builtIn: Boolean = isBuiltIn

    val name: String
        get() = if (rawName.isNullOrEmpty()) url else rawName

    val url: String
        get() = rawUrl ?: ""

    val isBuiltIn: Boolean
        get() = builtIn
}
