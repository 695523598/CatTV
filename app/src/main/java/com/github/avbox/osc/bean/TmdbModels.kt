package com.github.avbox.osc.bean

const val TMDB_SOURCE_KEY = "tmdb"

data class TmdbSearchHit(
    val id: Int,
    val mediaType: String,
    val title: String,
    val originalTitle: String,
    val year: Int,
    val posterPath: String,
    val originalLanguage: String? = null,
    // 匹配打分用：热度/评分/投票数，旧缓存 JSON 缺字段时 Gson 给 0，兼容
    val popularity: Double = 0.0,
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    // 首页厂牌/平台大卡背景图用；旧缓存 JSON 缺字段时 Gson 给 null，读取处需判空
    val backdropPath: String? = "",
    // 排行榜行类型文案用（TMDB genre_ids）；旧缓存 JSON 缺字段 Gson 给 null，读取处判空
    val genreIds: List<Int>? = null,
)

data class TmdbCastMember(
    val id: Int,
    val name: String,
    val character: String,
    val profilePath: String,
)

data class TmdbDetail(
    val overview: String,
    val rating: Double,
    val genres: List<String>,
    val cast: List<TmdbCastMember>,
    val seasons: List<TmdbSeason>,
    // 详情页元信息用：时长（分钟，剧集取单集时长）与完整上映/首播日期（yyyy-MM-dd），没有为 0/空
    val runtimeMinutes: Int = 0,
    val releaseDate: String = "",
    // TMDB 分级（content_ratings/release_dates 的 certification，如 "12+"/"TV-14"）；
    // MDBList parental 缺失时兜底大海报/详情分级标。可空兼容旧缓存 JSON 缺字段
    val certification: String? = null,
    // TMDB 标准片名/原名：源标题变体查不到豆瓣时，用标准名重试豆瓣匹配
    val title: String? = null,
    val originalTitle: String? = null,
    // 出品公司/播出平台名（production_companies+networks）：播放页公司徽章匹配用
    val companies: List<String>? = null,
)

data class TmdbSeason(
    val seasonNumber: Int,
    val episodeCount: Int,
)

data class TmdbEpisode(
    val name: String,
    val stillPath: String,
    // TMDB 集简介（选集面板两行说明）；可空兼容旧缓存 JSON 缺字段
    val overview: String? = null,
)

data class TmdbEpisodeRef(
    val seasonNumber: Int,
    val episodeNumber: Int,
)

data class TmdbPerson(
    val name: String,
    val biography: String,
    val birthday: String,
    val placeOfBirth: String,
    val profilePath: String,
)
