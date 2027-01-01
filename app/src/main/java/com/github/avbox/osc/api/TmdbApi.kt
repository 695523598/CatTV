package com.github.avbox.osc.api

import com.github.avbox.osc.bean.TmdbCastMember
import com.github.avbox.osc.bean.TmdbDetail
import com.github.avbox.osc.bean.TmdbEpisode
import com.github.avbox.osc.bean.TmdbEpisodeRef
import com.github.avbox.osc.bean.TmdbPerson
import com.github.avbox.osc.bean.TmdbSearchHit
import com.github.avbox.osc.bean.TmdbSeason
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.util.net.RatingHttp
import com.github.avbox.osc.util.net.HttpException
import com.github.avbox.osc.util.net.HttpRequest
import com.google.gson.JsonObject
import com.google.gson.JsonParser

import java.net.SocketTimeoutException
import java.util.Locale

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object TmdbApi {


    const val HTTP_TOO_MANY_REQUESTS = 429

    private const val API_PATH = "3"
    private const val CONFIGURATION_PATH = "configuration"
    private const val SEARCH_PATH = "search/multi"
    private const val IMAGES_PATH = "images"
    const val MEDIA_TV = "tv"

    private const val MEDIA_MOVIE = "movie"
    private const val TEST_POSTER_PATH = "/1E5baAaEse26fej7uHcjOgEE2t2.jpg"
    private const val TEST_POSTER_SIZE = "w92"
    private const val IMAGE_CONTENT_TYPE_PREFIX = "image/"
    private const val BEARER_PREFIX = "Bearer "
    private const val BEARER_KEY_PREFIX = "eyJ"
    private const val IMAGES_FIELD = "\"images\""
    private const val RESULTS_KEY = "results"
    private const val POSTERS_KEY = "posters"
    private const val BACKDROPS_KEY = "backdrops"
    private const val LOGOS_KEY = "logos"
    private const val CREDITS_KEY = "credits"
    private const val SEASONS_KEY = "seasons"
    private const val EPISODES_KEY = "episodes"
    private const val SEASON_NUMBER_FIELD = "season_number"
    private const val EPISODE_COUNT_FIELD = "episode_count"
    private const val ALTERNATIVE_TITLES_PATH = "alternative_titles"
    private const val ALT_TITLES_KEY_MOVIE = "titles"
    private const val ALT_TITLES_KEY_TV = "results"
    private const val ALT_TITLE_FIELD = "title"
    private const val CAST_KEY = "cast"
    private const val GENRES_KEY = "genres"
    private const val MAX_CAST_MEMBERS = 12
    private const val HTTP_SUCCESS_MIN = 200
    private const val HTTP_SUCCESS_MAX = 299
    private const val MAX_HERO_POSTERS = 10
    private const val MAX_MOVIE_STILLS = 10
    private const val MAX_LOGOS = 3
    private const val MIN_SEGMENTS_PER_EPISODE = 2
    private const val MAX_SEGMENTS_PER_EPISODE = 4
    private const val LANGUAGE_EN = "en-US"
    private const val LANGUAGE_ZH_SIMPLIFIED = "zh-CN"
    private const val LANGUAGE_ZH_TRADITIONAL = "zh-TW"
    private const val CHINESE_LANGUAGE = "zh"

    private const val FULL_WIDTH_SPACE = 0x3000
    private const val FULL_WIDTH_START = 0xFF01
    private const val FULL_WIDTH_END = 0xFF5E
    private const val FULL_WIDTH_OFFSET = 0xFEE0

    private val TRADITIONAL_REGIONS = setOf("TW", "HK", "MO")

    private val MATCH_PUNCTUATION = Regex("""[\s！？!?，,。、；;：:·～~…—－“”‘’"'（）()\[\]【】《》〈〉]+""") // i18n: keep(片名匹配词表)

    private val TITLE_INVISIBLE = Regex("[\u200B-\u200F\u2060\uFEFF\u00AD]") // i18n: keep(片名清洗词表)

    private val TITLE_TRAILING_LABEL = Regex(
        """\s*(?:更新至\d+集|连载至\d+集|第\d+集|全\d+集|电视剧版|剧版|电影版|抢先版|抢先|HDTC|HDTS|TC版|TS版|CAM版|枪版|杜比视界|杜比全景声|全景声|中英双字|国语版|粤语版|台版|港版|日版|美版|英版|韩版|泰版|未删减|无删减|删减版|修复版|加长版|导演剪辑版|完结版|全集|完结|国语|粤语|英语|中字|中英字幕|双字|双语|原声|高清|超清|蓝光|真彩|臻彩|帧享|巨幕|高帧|高码|无水印|HDR|2160P|1080I|1080P|720P|4K|8K|HD|H\.265|H265|HEVC|X265|X264|60帧|120帧|60FPS|120FPS|杜比)$""", // i18n: keep(片名清洗词表)
        RegexOption.IGNORE_CASE,
    )

    private val TITLE_BRACKETS = Regex("""[\[【][^\]】]*[\]】]""")

    private val TITLE_LABEL_PARENS = Regex(
        """[（(]\s*(?:\d{4}|电视剧版|剧版|电影版|更新至\d+集|连载至\d+集|全\d+集|国语版|粤语版|台版|港版|日版|美版|韩版|未删减|无删减|删减版|修复版|导演剪辑版|加长版|杜比视界|杜比|全景声|真彩|臻彩|帧享|巨幕|高帧|高码|无水印|国语|粤语|英语|中字|双语|高清|蓝光|全集|完结|抢先版|抢先|中英双字|双字|HDR|4K|8K|HD|BD|TS|TC|DVD|WEB-?DL|BluRay|REMUX|H\.?265|X265|X264|HEVC)\s*[)）]""", // i18n: keep(片名清洗词表)
        RegexOption.IGNORE_CASE,
    )

    private val TITLE_TRAILING_PAREN_GROUP = Regex("""\s*[（(]([^（()）]{1,16})[）)]$""") // i18n: keep(片名清洗词表)

    private val TITLE_TRAILING_WORD = Regex("""\s+(\S{1,8})$""")

    private val TITLE_QUALITY_WORD = Regex(
        """臻彩|真彩|帧享|巨幕|高码|高帧|画质|杜比|HDR|4K|8K|蓝光|超清|高清|无水印|全景声|原画|修复|60帧|120帧""", // i18n: keep(片名清洗词表)
        RegexOption.IGNORE_CASE,
    )

    private val TITLE_SEASON = Regex("""第[一二三四五六七八九十百零两0-9]+[季部]""") // i18n: keep(片名清洗词表)

    private val TITLE_RECAP_SECTION = Regex(
        """(?:\s|：|:)\s*(?:深度解读|精彩解说|剧情揭秘|剧情解析|影视解说|深度解析|全集解说|速看|盘点|杂谈|解说|解读|揭秘).*$""",
    ) // i18n: keep(片名清洗词表)

    private val TITLE_RECAP_TAIL = Regex(
        """(?:之)?(?:精彩|深度|剧情|全集)?(?:解说|解读|杂谈|揭秘|盘点|速看)$""",
    ) // i18n: keep(片名清洗词表)

    private val SEASON_HINT_ARABIC = Regex("""第\s*([0-9]+)\s*季""") // i18n: keep(季号解析词表)

    private val SEASON_HINT_EN = Regex("""season\s*([0-9]+)""", RegexOption.IGNORE_CASE)

    private val SEASON_HINT_SHORT = Regex("""\bS([0-9]{1,2})\b""", RegexOption.IGNORE_CASE)

    private val SEASON_HINT_CN = Regex("""第\s*([一二三四五六七八九十]+)\s*季""") // i18n: keep(季号解析词表)

    private val CN_DIGIT_VALUES = mapOf(
        '一' to 1,
        '二' to 2,
        '三' to 3,
        '四' to 4,
        '五' to 5,
        '六' to 6,
        '七' to 7,
        '八' to 8,
        '九' to 9,
    )


    // 常用繁简对照（只覆盖片名高频字）：源站繁体片名与 TMDB 简体标题对齐用，
    // 两侧都过一遍，简体标题不受影响。没有现成 OpenCC 表，小表够用。
    private val TRAD_TO_SIMP = mapOf(
        '愛' to '爱', '國' to '国', '語' to '语', '劇' to '剧', '場' to '场', '戰' to '战',
        '爭' to '争', '夢' to '梦', '龍' to '龙', '鳳' to '凤', '俠' to '侠', '劍' to '剑',
        '靈' to '灵', '魂' to '魂', '殺' to '杀', '死' to '死', '惡' to '恶', '魔' to '魔',
        '聖' to '圣', '傳' to '传', '說' to '说', '話' to '话', '記' to '记', '錄' to '录',
        '實' to '实', '現' to '现', '時' to '时', '間' to '间', '長' to '长', '門' to '门',
        '開' to '开', '關' to '关', '風' to '风', '雲' to '云', '電' to '电', '視' to '视',
        '影' to '影', '動' to '动', '畫' to '画', '書' to '书', '寫' to '写', '讀' to '读',
        '聽' to '听', '見' to '见', '覺' to '觉', '戀' to '恋', '歡' to '欢', '樂' to '乐',
        '憂' to '忧', '傷' to '伤', '淚' to '泪', '笑' to '笑', '哭' to '哭', '紅' to '红',
        '綠' to '绿', '藍' to '蓝', '黃' to '黄', '黑' to '黑', '白' to '白', '金' to '金',
        '銀' to '银', '鐵' to '铁', '鋼' to '钢', '錢' to '钱', '買' to '买', '賣' to '卖',
        '東' to '东', '西' to '西', '南' to '南', '北' to '北', '來' to '来', '去' to '去',
        '還' to '还', '這' to '这', '裡' to '里', '後' to '后', '前' to '前', '上' to '上',
        '下' to '下', '大' to '大', '小' to '小', '天' to '天', '地' to '地', '人' to '人',
        '們' to '们', '個' to '个', '為' to '为', '與' to '与', '對' to '对', '從' to '从',
        '到' to '到', '在' to '在', '有' to '有', '無' to '无', '不' to '不', '是' to '是',
        '萬' to '万', '億' to '亿', '歲' to '岁', '年' to '年', '月' to '月', '日' to '日',
        '偵' to '侦', '探' to '探', '警' to '警', '匪' to '匪', '諜' to '谍', '特' to '特',
        '工' to '工', '軍' to '军', '隊' to '队', '員' to '员', '長' to '长', '官' to '官',
        '醫' to '医', '生' to '生', '學' to '学', '校' to '校', '師' to '师', '徒' to '徒',
        '父' to '父', '母' to '母', '兒' to '儿', '女' to '女', '子' to '子', '孫' to '孙',
        '爺' to '爷', '奶' to '奶', '媽' to '妈', '爸' to '爸', '哥' to '哥', '弟' to '弟',
        '姊' to '姐', '妹' to '妹', '婦' to '妇', '妻' to '妻', '夫' to '夫', '戀' to '恋',
        '情' to '情', '緣' to '缘', '結' to '结', '婚' to '婚', '離' to '离', '異' to '异',
        '復' to '复', '仇' to '仇', '報' to '报', '恩' to '恩', '義' to '义', '氣' to '气',
        '俠' to '侠', '客' to '客', '武' to '武', '林' to '林', '功' to '功',
        '絕' to '绝', '招' to '招', '秘' to '秘', '密' to '密', '寶' to '宝', '藏' to '藏',
        '探' to '探', '險' to '险', '奇' to '奇', '幻' to '幻', '科' to '科', '技' to '技',
        '機' to '机', '器' to '器', '人' to '人', '智' to '智', '慧' to '慧', '腦' to '脑',
        '網' to '网', '絡' to '络', '遊' to '游', '戲' to '戏', '玩' to '玩', '家' to '家',
        '賽' to '赛', '車' to '车', '飛' to '飞', '機' to '机', '船' to '船', '艦' to '舰',
        '島' to '岛', '嶼' to '屿', '海' to '海', '洋' to '洋', '河' to '河', '湖' to '湖',
        '山' to '山', '峰' to '峰', '谷' to '谷', '森' to '森', '林' to '林', '樹' to '树',
        '花' to '花', '草' to '草', '葉' to '叶', '根' to '根', '果' to '果', '實' to '实',
        '貓' to '猫', '狗' to '狗', '鳥' to '鸟', '魚' to '鱼', '蟲' to '虫', '獸' to '兽',
        '妖' to '妖', '怪' to '怪', '鬼' to '鬼', '神' to '神', '仙' to '仙', '佛' to '佛',
        '廟' to '庙', '寺' to '寺', '觀' to '观', '宮' to '宫', '殿' to '殿', '城' to '城',
        '鎮' to '镇', '鄉' to '乡', '村' to '村', '街' to '街', '路' to '路', '橋' to '桥',
        '樓' to '楼', '房' to '房', '屋' to '屋', '室' to '室', '廳' to '厅', '堂' to '堂',
        '廚' to '厨', '餐' to '餐', '廳' to '厅', '飯' to '饭', '菜' to '菜', '湯' to '汤',
        '酒' to '酒', '茶' to '茶', '糖' to '糖', '鹽' to '盐', '油' to '油',
        '歷' to '历', '史' to '史', '朝' to '朝', '代' to '代', '帝' to '帝', '王' to '王',
        '皇' to '皇', '后' to '后', '太' to '太', '子' to '子', '公' to '公', '主' to '主',
        '將' to '将', '軍' to '军', '兵' to '兵', '士' to '士', '戰' to '战', '爭' to '争',
        '勝' to '胜', '敗' to '败', '輸' to '输', '贏' to '赢', '強' to '强', '弱' to '弱',
        '真' to '真', '假' to '假', '虛' to '虚', '實' to '实', '幻' to '幻', '想' to '想',
        '願' to '愿', '望' to '望', '希' to '希', '盼' to '盼', '等' to '等', '待' to '待',
        '尋' to '寻', '找' to '找', '失' to '失', '蹤' to '踪', '謎' to '谜', '團' to '团',
        '線' to '线', '索' to '索', '證' to '证', '據' to '据', '審' to '审', '判' to '判',
        '獄' to '狱', '囚' to '囚', '犯' to '犯', '罪' to '罪', '罰' to '罚', '律' to '律',
        '醫' to '医', '院' to '院', '病' to '病', '毒' to '毒', '藥' to '药', '療' to '疗',
        '愈' to '愈', '康' to '康', '復' to '复', '健' to '健', '體' to '体', '育' to '育',
        '運' to '运', '動' to '动', '員' to '员', '冠' to '冠', '軍' to '军', '亞' to '亚',
        '季' to '季', '節' to '节', '目' to '目', '綜' to '综', '藝' to '艺', '娛' to '娱',
        '樂' to '乐', '歌' to '歌', '舞' to '舞', '唱' to '唱', '跳' to '跳', '演' to '演',
        '員' to '员', '導' to '导', '演' to '演', '編' to '编', '劇' to '剧', '製' to '制',
        '片' to '片', '攝' to '摄', '影' to '影', '師' to '师', '鏡' to '镜', '頭' to '头',
        '畫' to '画', '面' to '面', '聲' to '声', '音' to '音', '樂' to '乐', '曲' to '曲',
        '詞' to '词', '詩' to '诗', '歌' to '歌', '賦' to '赋', '文' to '文', '章' to '章',
        '小' to '小', '說' to '说', '漫' to '漫', '畫' to '画', '動' to '动', '畫' to '画',
        '總' to '总', '裁' to '裁', '老' to '老', '闆' to '板', '經' to '经', '理' to '理',
        '員' to '员', '工' to '工', '職' to '职', '場' to '场', '商' to '商', '業' to '业',
        '貿' to '贸', '易' to '易', '金' to '金', '融' to '融', '股' to '股', '票' to '票',
        '債' to '债', '務' to '务', '貸' to '贷', '款' to '款', '銀' to '银', '行' to '行',
        '保' to '保', '險' to '险', '投' to '投', '資' to '资', '財' to '财', '富' to '富',
        '貧' to '贫', '窮' to '穷', '貴' to '贵', '賤' to '贱', '富' to '富', '豪' to '豪',
        '門' to '门', '戶' to '户', '家' to '家', '族' to '族', '親' to '亲', '戚' to '戚',
        '鄰' to '邻', '居' to '居', '朋' to '朋', '友' to '友', '夥' to '伙', '伴' to '伴',
        '敵' to '敌', '人' to '人', '對' to '对', '手' to '手', '競' to '竞', '爭' to '争',
        '聯' to '联', '盟' to '盟', '團' to '团', '隊' to '队', '組' to '组', '織' to '织',
        '機' to '机', '構' to '构', '單' to '单', '位' to '位', '部' to '部', '門' to '门',
        '處' to '处', '科' to '科', '室' to '室', '廳' to '厅', '局' to '局', '委' to '委',
        '會' to '会', '議' to '议', '決' to '决', '定' to '定', '策' to '策', '劃' to '划',
        '計' to '计', '畫' to '画', '方' to '方', '案' to '案', '目' to '目', '標' to '标',
        '任' to '任', '務' to '务', '責' to '责', '任' to '任', '義' to '义', '務' to '务',
        '權' to '权', '利' to '利', '義' to '义', '務' to '务', '責' to '责', '任' to '任',
    )

    private fun toSimplified(text: String): String {
        if (text.none { it in TRAD_TO_SIMP }) return text
        val builder = StringBuilder(text.length)
        for (char in text) builder.append(TRAD_TO_SIMP[char] ?: char)
        return builder.toString()
    }

    data class TmdbCompany(
        val id: Int,
        val name: String,
        val originCountry: String,
        val logoPath: String = "",
        val isNetwork: Boolean = false,
    )

    /** 厂牌聚合用：一部作品的出品公司/播出平台信用（详情接口 production_companies/networks）。 */
    data class TmdbCompanyCredit(
        val company: TmdbCompany,
        val title: String,
        val backdropPath: String,
        val popularity: Double,
        val genreIds: List<Int>,
    )

    /** 播出平台（watch provider），ID 由 TMDB 官方列表现查，不内置编造。 */
    data class TmdbProvider(val id: Int, val name: String, val logoPath: String)

    interface TmdbClient {
        /** 本周热门（movie/tv/all），首页热门榜单与厂牌页小榜共用。 */
        suspend fun trending(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            page: Int = 1,
        ): List<TmdbSearchHit> = emptyList()

        /** 首页播出平台：某地区可用的 watch provider 官方列表。 */
        suspend fun watchProviders(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            region: String,
        ): List<TmdbProvider> = emptyList()

        /** 首页播出平台：按 watch provider discover，热门排序分页。 */
        suspend fun discoverByProvider(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            providerId: Int,
            region: String,
            page: Int,
        ): List<TmdbSearchHit> = emptyList()

        /** 厂牌页：按公司名现查 TMDB 公司（不内置编造的公司 ID）。 */
        suspend fun searchCompany(
            apiKey: String,
            apiBaseUrl: String,
            query: String,
        ): List<TmdbCompany> = emptyList()

        /** 厂牌页聚合：作品详情的出品公司/平台（带 logo/国家），聚合出动态厂牌清单。 */
        suspend fun companyCredits(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            id: Int,
        ): List<TmdbCompanyCredit> = emptyList()

        /**
         * 厂牌页：按出品公司 discover 分页。year>0 时按年份过滤
         * （movie 用 primary_release_year、tv 用 first_air_date_year），
         * sortBy 透传 discover 的 sort_by；评分排序自动加 vote_count.gte
         * 防冷门满分霸榜。旧调用不传新参即热门排序不限年份，行为不变。
         */
        suspend fun discoverByCompany(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            companyId: Int,
            page: Int,
            year: Int = 0,
            sortBy: String = "popularity.desc",
        ): List<TmdbSearchHit> = emptyList()

        /**
         * 热门榜单多榜通用列表：endpoint 如 trending/all/day、movie/popular、
         * movie/top_rated、discover/tv，extraParams 透传查询参数（discover 筛选等）。
         * 结果无 media_type 时用 defaultMediaType 补（movie/popular 等单类型榜）。
         * 参数名用 extraParams 而非 params：实现类 lambda 内要调 HttpRequest.params()，
         * 同名会遮蔽；接口与实现、调用点命名参数必须一致（调用点是具体类类型）。
         */
        suspend fun chartList(
            apiKey: String,
            apiBaseUrl: String,
            endpoint: String,
            extraParams: Map<String, String> = emptyMap(),
            page: Int = 1,
            defaultMediaType: String = "",
        ): List<TmdbSearchHit> = emptyList()

        suspend fun testApi(apiKey: String, apiBaseUrl: String): Boolean
        suspend fun testImage(imageBaseUrl: String): Boolean
        suspend fun search(apiKey: String, apiBaseUrl: String, query: String): List<TmdbSearchHit>
        suspend fun images(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): List<String>
        suspend fun stills(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): List<String>
        suspend fun logos(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): List<String>
        suspend fun detail(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): TmdbDetail?
        suspend fun person(apiKey: String, apiBaseUrl: String, id: Int): TmdbPerson?
        suspend fun alternativeTitles(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): List<String>
        suspend fun season(apiKey: String, apiBaseUrl: String, tvId: Int, seasonNumber: Int): List<TmdbEpisode>
        suspend fun imdbId(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): String? = null
    }

    private data class PosterEntry(val path: String, val vote: Double)

    private data class LogoEntry(val path: String, val rank: Int, val vote: Double)

    fun normalizeBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    fun isValidBaseUrl(value: String): Boolean {
        if (!value.startsWith("http://") && !value.startsWith("https://")) return false
        return value.toHttpUrlOrNull() != null
    }

    fun apiBaseUrl(configured: String): String =
        normalizeBaseUrl(configured).ifEmpty { KVKeys.TMDB_API_BASE_DEFAULT }

    /**
     * 域名兜底：默认域名 api.tmdb.org 与 api.themoviedb.org 互为备用，
     * 主域名连不上（DNS 污染/被拦）时自动换另一个再试。
     * 用户填了自定义 base 时尊重用户设置，不切换，返回 null。
     */
    fun fallbackApiBaseUrl(configured: String): String? {
        val base = apiBaseUrl(configured)
        return when (base) {
            "https://api.tmdb.org" -> "https://api.themoviedb.org"
            "https://api.themoviedb.org" -> "https://api.tmdb.org"
            else -> null
        }
    }

    /** 图片域名兜底：images.tmdb.org 与 image.tmdb.org 互换，自定义 base 不切换。 */
    fun fallbackImageBaseUrl(configured: String): String? {
        val base = TmdbImages.imageBaseUrl(configured)
        return when (base) {
            "https://images.tmdb.org/t/p" -> "https://image.tmdb.org/t/p"
            "https://image.tmdb.org/t/p" -> "https://images.tmdb.org/t/p"
            else -> null
        }
    }

    fun isBearerKey(apiKey: String): Boolean = apiKey.startsWith(BEARER_KEY_PREFIX)

    fun cleanTitle(raw: String?): String {
        var text = raw?.trim().orEmpty()
        if (text.isEmpty()) return text
        text = text.substringBefore('/').trim()
        text = TITLE_INVISIBLE.replace(text, "")
        text = TITLE_BRACKETS.replace(text, "")
        text = TITLE_LABEL_PARENS.replace(text, "")
        text = TITLE_SEASON.replace(text, "")
        text = TITLE_RECAP_SECTION.replace(text, "")
        while (true) {
            val stripped = TITLE_TRAILING_LABEL.replace(text, "")
            if (stripped == text || stripped.isEmpty()) break
            text = stripped
        }
        text = TITLE_RECAP_TAIL.replace(text, "")
        return text.trim()
    }

    fun normalizeForMatch(raw: String?): String {
        val cleaned = cleanTitle(toHalfWidth(raw?.trim().orEmpty()))
        if (cleaned.isEmpty()) return ""
        // 站点“仙逆剧场弑仙之战” vs TMDB“仙逆剧场版：弑仙之战”：折叠“剧场版→剧场”对齐两侧
        val folded = toSimplified(cleaned).replace("剧场版", "剧场").replace("电影版", "电影")
        return MATCH_PUNCTUATION.replace(folded.lowercase(Locale.ROOT), "")
    }

    internal fun toHalfWidth(text: String): String {
        if (text.isEmpty()) return text
        val builder = StringBuilder(text.length)
        for (char in text) {
            val code = char.code
            when {
                code == FULL_WIDTH_SPACE -> builder.append(' ')
                code in FULL_WIDTH_START..FULL_WIDTH_END -> builder.append((code - FULL_WIDTH_OFFSET).toChar())
                else -> builder.append(char)
            }
        }
        return builder.toString()
    }

    fun searchQuery(raw: String?): String {
        val cleaned = cleanTitle(raw)
        return cleaned.ifEmpty { raw?.trim().orEmpty() }
    }

    fun qualityTagVariant(raw: String?): String {
        val cleaned = cleanTitle(raw)
        if (cleaned.isEmpty()) return ""
        val variant = stripTrailingQualityWord(stripTrailingQualityGroup(cleaned))
        return if (variant == cleaned) "" else variant
    }

    private fun stripTrailingQualityGroup(text: String): String {
        val group = TITLE_TRAILING_PAREN_GROUP.find(text) ?: return text
        if (!TITLE_QUALITY_WORD.containsMatchIn(group.groupValues[1])) return text
        return text.removeRange(group.range).toString().trim()
    }

    private fun stripTrailingQualityWord(text: String): String {
        val tail = TITLE_TRAILING_WORD.find(text) ?: return text
        if (!TITLE_QUALITY_WORD.containsMatchIn(tail.groupValues[1])) return text
        return text.removeRange(tail.range).toString().trim()
    }

    fun pickBest(
        hits: List<TmdbSearchHit>,
        name: String?,
        year: Int,
        tvOnly: Boolean = parseSeasonHint(name) != null,
    ): TmdbSearchHit? {
        val target = normalizeForMatch(name)
        if (target.isEmpty() || hits.isEmpty()) return null
        // 打分匹配（放宽版）：完全相等最高，包含/前缀/相似度次之；
        // 年份差只扣分不淘汰（±1 年基本不扣，无年份不扣），
        // 季号提示只加分不锁死类型（猜错类型时电影/剧集两边都试），
        // 无海报不再淘汰（评分查询不需要海报），热度/投票数做决胜。
        // 低于阈值才放弃，防串片。
        fun titleScore(candidate: String): Double {
            val t = normalizeForMatch(candidate)
            if (t.isEmpty()) return 0.0
            if (t == target) return 100.0
            val shorter = minOf(t.length, target.length)
            val longer = maxOf(t.length, target.length)
            if (shorter >= 2 && (t.contains(target) || target.contains(t))) {
                return 70.0 + 25.0 * shorter / longer
            }
            // 二元组 Dice 相似度
            fun bigrams(text: String): Set<String> =
                if (text.length < 2) setOf(text)
                else (0 until text.length - 1).map { text.substring(it, it + 2) }.toSet()
            val a = bigrams(target)
            val b = bigrams(t)
            if (a.isEmpty() || b.isEmpty()) return 0.0
            val dice = 2.0 * a.intersect(b).size / (a.size + b.size)
            return dice * 85.0
        }
        fun score(hit: TmdbSearchHit): Double {
            var value = maxOf(titleScore(hit.title), titleScore(hit.originalTitle))
            if (value <= 0.0) return value
            // 续集数字防护（与豆瓣同一套）：长片名只差尾数时 Dice 相似度很高
            // （复仇者联盟3 vs 4 约 68 分可过线），续集号不一致或单边有续集号重扣 40，
            // 宁缺毋串。标题/原名任一带对的续集号就算对上，完全一致不会误扣。
            val targetSequel = sequelNumberOfRaw(name)
            val hitSequels = listOf(hit.title, hit.originalTitle)
                .mapNotNull { sequelNumberOfRaw(it) }.toSet()
            val exactTitle = normalizeForMatch(hit.title) == target ||
                normalizeForMatch(hit.originalTitle) == target
            val sequelMismatch = when {
                targetSequel == null && hitSequels.isEmpty() -> false
                targetSequel == null || hitSequels.isEmpty() -> true
                else -> targetSequel !in hitSequels
            }
            if (sequelMismatch && !exactTitle) value -= 40.0
            if (year > 0 && hit.year > 0) {
                val diff = kotlin.math.abs(hit.year - year)
                value -= when {
                    diff == 0 -> 0.0
                    diff == 1 -> 2.0
                    diff == 2 -> 5.0
                    diff == 3 -> 10.0
                    else -> minOf(25.0, diff * 4.0)
                }
            }
            if (tvOnly) value += if (hit.mediaType == MEDIA_TV) 5.0 else -5.0
            if (hit.posterPath.isNotEmpty()) value += 3.0
            if (hit.originalLanguage == "zh") value += 2.0
            // 热度/投票决胜：封顶小分，不压过片名分
            value += minOf(4.0, kotlin.math.log10(hit.voteCount + 1.0))
            value += minOf(2.0, hit.popularity / 50.0)
            return value
        }
        val ranked = hits.map { it to score(it) }
            .filter { it.second >= 62.0 }
            .sortedByDescending { it.second }
        if (ranked.isEmpty()) return null
        // 年份缺失（源没给年份或命中条目没年份）时没有年份帮忙分辨同名片：
        // 前二名分数差 <3 且第一名不是标题完全一致、总分又不到 90，就宁可不匹配，
        // 防翻拍/同名片靠热度串片。有年份或完全一致或明显胜出时照旧取第一名，
        // 不大面积误杀正常匹配。
        val top = ranked.first()
        val second = ranked.getOrNull(1)
        val yearMissing = year <= 0 || top.first.year <= 0
        val topExact = normalizeForMatch(top.first.title) == target ||
            normalizeForMatch(top.first.originalTitle) == target
        if (yearMissing && second != null && !topExact &&
            top.second < 88.0 && top.second - second.second < 2.0
        ) {
            return null
        }
        return top.first
    }

    /**
     * 续集号提取（输入须为 normalizeForMatch 后的标题）：尾部阿拉伯数字、
     * 副标题前的数字（如「复仇者联盟3无限战争」的 3）、尾部罗马数字。
     * 年份形态（4 位数、银翼杀手2049）、片名本身是数字（1917）不算续集号。
     * 罗马数字收紧边界：ii/iii/iv/vii/viii 这类词尾罕见的可认；
     * vi/ix 与单词结尾太像（matrix、phoenix），只在中文/数字后才认；
     * 单字母 v/x 只在中文/数字后或短前缀（sawx）时认。
     */
    /**
     * 原始标题续集号：normalizeForMatch 会清洗掉「第X部」，续集信息先从原文提取
     * （沙丘第二部/Dune Part Two/第2部），再走常规提取。豆瓣/TMDB 共用，
     * 防「沙丘2」与「沙丘：第二部」被误判续集不一致重扣导致匹配不到。
     */
    internal fun sequelNumberOfRaw(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val cn = Regex("""第\s*([一二三四五六七八九十两0-9]+)\s*部""").find(text)
        if (cn != null) {
            val token = cn.groupValues[1]
            val value = token.toIntOrNull() ?: chineseNumber(token)
            if (value != null && value in 2..20) return value
        }
        val lower = text.lowercase(Locale.ROOT)
        val enWords = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
            "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
        )
        val en = Regex("""\b(?:part|chapter)\s*[- ]?\s*(one|two|three|four|five|six|seven|eight|nine|ten|[0-9]{1,2})\b""")
            .find(lower)
        if (en != null) {
            val token = en.groupValues[1]
            val value = token.toIntOrNull() ?: enWords[token]
            if (value != null && value in 2..20) return value
        }
        return sequelNumber(normalizeForMatch(text))
    }

    private fun chineseNumber(token: String): Int? {
        val digits = mapOf(
            '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5,
            '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        return when {
            token == "十" -> 10
            token.length == 1 -> digits[token[0]]
            token.startsWith("十") -> 10 + (digits[token[1]] ?: return null)
            token.endsWith("十") && token.length == 2 ->
                (digits[token[0]] ?: return null) * 10
            else -> null
        }
    }

    internal fun sequelNumber(normalized: String): Int? {
        if (normalized.isEmpty()) return null
        // 阿拉伯数字段：取第一个像续集号的（2-20、非开头、非 4 位年份）
        var i = 0
        while (i < normalized.length) {
            if (!normalized[i].isDigit()) {
                i++
                continue
            }
            var j = i
            while (j < normalized.length && normalized[j].isDigit()) j++
            val digits = normalized.substring(i, j)
            val value = digits.toIntOrNull()
            if (i > 0 && digits.length <= 2 && value != null && value in 2..20) {
                // 数字后是结尾或中文（副标题）才算续集号，
                // 后跟英文/数字多半是型号年份之类，不认
                if (j == normalized.length || normalized[j].code > 0x2E7F) return value
            }
            i = j
        }
        val roman = listOf(
            "viii" to 8, "iii" to 3, "vii" to 7, "ii" to 2, "iv" to 4,
            "vi" to 6, "ix" to 9, "v" to 5, "x" to 10,
        )
        for ((suffix, value) in roman) {
            if (normalized.length <= suffix.length || !normalized.endsWith(suffix)) continue
            val prefix = normalized.dropLast(suffix.length)
            if (prefix.length < 2) continue
            val before = prefix.last()
            val afterCjkOrDigit = before.code > 0x2E7F || before.isDigit()
            val accepted = when (suffix) {
                "ii", "iii", "iv", "vii", "viii" -> prefix.length >= 3 || afterCjkOrDigit
                "vi", "ix" -> afterCjkOrDigit
                else -> afterCjkOrDigit || prefix.length <= 4 // v / x
            }
            if (accepted) return value
        }
        return null
    }

    fun parseSearchHits(json: String, defaultMediaType: String = ""): List<TmdbSearchHit> {
        val root = parseJsonObject(json) ?: return emptyList()
        val results = root.arrayOrNull(RESULTS_KEY) ?: return emptyList()
        return results.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val mediaType = item.stringOrNull("media_type").orEmpty()
                .ifEmpty { defaultMediaType }
            if (mediaType != MEDIA_MOVIE && mediaType != MEDIA_TV) return@mapNotNull null
            val id = item.intOrNull("id") ?: return@mapNotNull null
            val isTv = mediaType == MEDIA_TV
            TmdbSearchHit(
                id = id,
                mediaType = mediaType,
                title = item.stringOrNull(if (isTv) "name" else "title").orEmpty(),
                originalTitle = item.stringOrNull(if (isTv) "original_name" else "original_title").orEmpty(),
                year = item.stringOrNull(if (isTv) "first_air_date" else "release_date")
                    .orEmpty()
                    .take(4)
                    .toIntOrNull() ?: 0,
                posterPath = item.stringOrNull("poster_path").orEmpty(),
                originalLanguage = item.stringOrNull("original_language"),
                popularity = item.doubleOrNull("popularity") ?: 0.0,
                voteAverage = item.doubleOrNull("vote_average") ?: 0.0,
                voteCount = item.intOrNull("vote_count") ?: 0,
                backdropPath = item.stringOrNull("backdrop_path").orEmpty(),
                genreIds = item.arrayOrNull("genre_ids")?.mapNotNull { element ->
                    element.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt
                },
            )
        }
    }

    fun parseDetail(json: String): TmdbDetail? {
        val root = parseJsonObject(json) ?: return null
        return TmdbDetail(
            overview = root.stringOrNull("overview").orEmpty(),
            rating = root.doubleOrNull("vote_average") ?: 0.0,
            genres = root.arrayOrNull(GENRES_KEY)?.mapNotNull { element ->
                if (!element.isJsonObject) null else element.asJsonObject.stringOrNull("name")
            }.orEmpty(),
            cast = parseCast(root),
            seasons = root.arrayOrNull(SEASONS_KEY)?.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val item = element.asJsonObject
                val number = item.intOrNull(SEASON_NUMBER_FIELD) ?: return@mapNotNull null
                TmdbSeason(number, item.intOrNull(EPISODE_COUNT_FIELD) ?: 0)
            }.orEmpty(),
            // 电影 runtime（分钟）；剧集 episode_run_time 数组取第一个
            runtimeMinutes = root.intOrNull("runtime")?.takeIf { it > 0 }
                ?: root.arrayOrNull("episode_run_time")?.firstOrNull()
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                    ?.asInt?.takeIf { it > 0 }
                ?: 0,
            releaseDate = root.stringOrNull("release_date")
                ?: root.stringOrNull("first_air_date")
                ?: "",
            certification = parseCertification(root),
            title = root.stringOrNull("title") ?: root.stringOrNull("name"),
            originalTitle = root.stringOrNull("original_title")
                ?: root.stringOrNull("original_name"),
            companies = listOf("production_companies", "networks").flatMap { key ->
                root.arrayOrNull(key)?.mapNotNull { element ->
                    if (!element.isJsonObject) null
                    else element.asJsonObject.stringOrNull("name")
                }.orEmpty()
            }.distinct().take(8),
        )
    }

    /**
     * TMDB 分级兜底：剧集 content_ratings.results[].rating、
     * 电影 release_dates.results[].release_dates[].certification。
     * 优先台/港/韩/日/美（与模板 12+ 辅12级口径接近），都没有取第一个非空。
     */
    private fun parseCertification(root: com.google.gson.JsonObject): String? {
        val found = mutableListOf<Pair<String, String>>()
        root.getAsJsonObject("content_ratings")?.arrayOrNull(RESULTS_KEY)?.forEach { element ->
            if (!element.isJsonObject) return@forEach
            val item = element.asJsonObject
            val rating = item.stringOrNull("rating")?.trim().orEmpty()
            if (rating.isNotEmpty()) {
                found += (item.stringOrNull("iso_3166_1").orEmpty() to rating)
            }
        }
        root.getAsJsonObject("release_dates")?.arrayOrNull(RESULTS_KEY)?.forEach { element ->
            if (!element.isJsonObject) return@forEach
            val item = element.asJsonObject
            val country = item.stringOrNull("iso_3166_1").orEmpty()
            item.arrayOrNull("release_dates")?.forEach { dateElement ->
                if (!dateElement.isJsonObject) return@forEach
                val cert = dateElement.asJsonObject
                    .stringOrNull("certification")?.trim().orEmpty()
                if (cert.isNotEmpty()) found += (country to cert)
            }
        }
        // 顶层字段兜底（部分条目分级直接挂根上）
        for (key in listOf("certification", "content_rating", "age_rating")) {
            root.stringOrNull(key)?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { found += ("" to it) }
        }
        if (root.get("adult")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) {
            found += ("" to "18+")
        }
        // 未分级/认不出的写法不算分级，跳过继续找其他国家，
        // 别拿 NR 或怪串占位挡住真分级（人家一直有、我们没有多半栽这里）
        val known = setOf(
            "G", "PG", "R", "U", "UC", "TP", "ALL", "I", "IIA", "IIB", "III",
            "M", "MA", "X", "UA", "L", "T", "A", "AO",
            "普遍級", "普遍级", "保護級", "保护级", "限制級", "限制级",
            "전체관람가", "청소년관람불가",
        )
        val usable = found.filter {
            val v = it.second.trim().uppercase()
            v !in setOf("NR", "N/R", "UNRATED", "NOT RATED", "N/A", "NA", "NONE", "UNKNOWN", "0", "0+") &&
                (v.any { c -> c.isDigit() } || v in known || v.contains("級") || v.contains("级"))
        }
        if (usable.isEmpty()) return null
        // 优先台/港/澳/中/韩/日（与台式口径接近），其次美/英/澳/加/德/法等；
        // 显示层 canonicalAgeBand 会把各国写法统一映射，所选样式不会混搭
        for (country in listOf(
            "TW", "HK", "MO", "CN", "KR", "JP", "SG", "TH",
            "US", "GB", "AU", "CA", "DE", "FR", "ES", "IT", "NL", "BR", "IN",
        )) {
            usable.firstOrNull { it.first.equals(country, ignoreCase = true) }
                ?.let { return it.second }
        }
        return usable.first().second
    }

    fun parseSeasonEpisodes(json: String): List<TmdbEpisode> {
        val root = parseJsonObject(json) ?: return emptyList()
        val entries = root.arrayOrNull(EPISODES_KEY) ?: return emptyList()
        return entries.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val number = item.intOrNull("episode_number") ?: return@mapNotNull null
            Pair(
                TmdbEpisode(
                    name = item.stringOrNull("name").orEmpty(),
                    stillPath = item.stringOrNull("still_path").orEmpty(),
                    overview = item.stringOrNull("overview").orEmpty(),
                ),
                number,
            )
        }.sortedBy { it.second }.map { it.first }
    }

    fun foldSegmentsPerEpisode(seasons: List<TmdbSeason>, episodeCount: Int, seasonHint: Int?): Int {
        if (seasonHint != null) return 0
        val ordered = seasons.filter { it.seasonNumber > 0 && it.episodeCount > 0 }
        if (ordered.size != 1) return 0
        val seasonCount = ordered[0].episodeCount
        if (episodeCount <= 0 || episodeCount % seasonCount != 0) return 0
        val ratio = episodeCount / seasonCount
        return if (ratio in MIN_SEGMENTS_PER_EPISODE..MAX_SEGMENTS_PER_EPISODE) ratio else 0
    }

    internal fun mapEpisodesByNumber(
        seasons: List<TmdbSeason>,
        episodeCount: Int,
        seasonHint: Int?,
        episodeNumbers: List<Int>,
    ): List<TmdbEpisodeRef>? {
        if (seasonHint != null || episodeCount <= 0 || episodeNumbers.size != episodeCount) return null
        if (episodeNumbers.any { it <= 0 }) return null
        if (episodeNumbers.toSet().size != episodeCount) return null
        val ordered = seasons.filter { it.seasonNumber > 0 && it.episodeCount > 0 }
        if (ordered.size != 1) return null
        val season = ordered[0]
        val maxNumber = episodeNumbers.maxOrNull() ?: return null
        if (maxNumber > season.episodeCount) return null
        return episodeNumbers.map { TmdbEpisodeRef(season.seasonNumber, it) }
    }

    fun mapEpisodes(seasons: List<TmdbSeason>, episodeCount: Int, seasonHint: Int?): List<TmdbEpisodeRef>? {
        if (episodeCount <= 0) return null
        val ordered = seasons.filter { it.seasonNumber > 0 && it.episodeCount > 0 }.sortedBy { it.seasonNumber }
        if (ordered.isEmpty()) return null
        if (seasonHint != null) {
            val hinted = ordered.firstOrNull { it.seasonNumber == seasonHint && it.episodeCount == episodeCount }
            if (hinted != null) return singleSeasonRefs(hinted, episodeCount)
        }
        val exact = ordered.filter { it.episodeCount == episodeCount }
        if (exact.size == 1) return singleSeasonRefs(exact[0], episodeCount)
        // 单季且站点集数少于该季（更新中/缺集）：按序取前 N 集；带季号提示时不放宽（防错位）
        if (seasonHint == null && ordered.size == 1 && episodeCount < ordered[0].episodeCount) {
            return singleSeasonRefs(ordered[0], episodeCount)
        }
        if (ordered.sumOf { it.episodeCount } == episodeCount) {
            val refs = ArrayList<TmdbEpisodeRef>(episodeCount)
            for (season in ordered) {
                for (episode in 1..season.episodeCount) refs.add(TmdbEpisodeRef(season.seasonNumber, episode))
            }
            return refs
        }
        // 站点集数 ≤ 正片+特别篇(season 0)总和：把特别篇按 TMDB 顺序（在前）并入，缺集时按序取前 N 集
        if (seasonHint == null) {
            val specials = seasons.filter { it.seasonNumber == 0 && it.episodeCount > 0 }
            val specialsTotal = specials.sumOf { it.episodeCount }
            if (specialsTotal > 0 && episodeCount <= specialsTotal + ordered.sumOf { it.episodeCount }) {
                val refs = ArrayList<TmdbEpisodeRef>(episodeCount)
                var filled = 0
                for (season in specials + ordered) {
                    for (episode in 1..season.episodeCount) {
                        if (filled >= episodeCount) return refs
                        refs.add(TmdbEpisodeRef(season.seasonNumber, episode))
                        filled++
                    }
                }
                return refs
            }
        }
        val segments = foldSegmentsPerEpisode(ordered, episodeCount, seasonHint)
        if (segments > 0) {
            val refs = ArrayList<TmdbEpisodeRef>(episodeCount)
            for (index in 1..episodeCount) {
                refs.add(TmdbEpisodeRef(ordered[0].seasonNumber, (index + segments - 1) / segments))
            }
            return refs
        }
        return null
    }

    fun parseSeasonHint(raw: String?): Int? {
        val text = toHalfWidth(raw?.trim().orEmpty())
        if (text.isEmpty()) return null
        SEASON_HINT_ARABIC.find(text)?.let { return it.groupValues[1].toIntOrNull() }
        SEASON_HINT_EN.find(text)?.let { return it.groupValues[1].toIntOrNull() }
        SEASON_HINT_SHORT.find(text)?.let { return it.groupValues[1].toIntOrNull() }
        SEASON_HINT_CN.find(text)?.let { return cnNumberToInt(it.groupValues[1]) }
        return null
    }

    internal fun cnNumberToInt(text: String): Int? {
        if (text.isEmpty()) return null
        if (text == "十") return 10
        val tenIndex = text.indexOf('十')
        if (tenIndex >= 0) {
            val tens = if (tenIndex == 0) 1 else CN_DIGIT_VALUES[text[0]] ?: return null
            val ones = if (tenIndex == text.length - 1) 0 else CN_DIGIT_VALUES[text[tenIndex + 1]] ?: return null
            return tens * 10 + ones
        }
        return CN_DIGIT_VALUES[text[0]]
    }

    private fun singleSeasonRefs(season: TmdbSeason, episodeCount: Int): List<TmdbEpisodeRef> =
        (1..episodeCount).map { TmdbEpisodeRef(season.seasonNumber, it) }

    private fun parseCast(root: JsonObject): List<TmdbCastMember> {
        val entries = root.get(CREDITS_KEY)
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?.arrayOrNull(CAST_KEY)
            ?: return emptyList()
        return entries.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val profile = item.stringOrNull("profile_path") ?: return@mapNotNull null
            Pair(
                TmdbCastMember(
                    id = item.intOrNull("id") ?: 0,
                    name = item.stringOrNull("name").orEmpty(),
                    character = item.stringOrNull("character").orEmpty(),
                    profilePath = profile,
                ),
                item.intOrNull("order") ?: Int.MAX_VALUE,
            )
        }.sortedBy { it.second }.map { it.first }.take(MAX_CAST_MEMBERS)
    }

    fun parseAlternativeTitles(json: String): List<String> {
        val root = parseJsonObject(json) ?: return emptyList()
        val entries = root.arrayOrNull(ALT_TITLES_KEY_MOVIE)
            ?: root.arrayOrNull(ALT_TITLES_KEY_TV)
            ?: return emptyList()
        return entries.mapNotNull { element ->
            if (!element.isJsonObject) null else element.asJsonObject.stringOrNull(ALT_TITLE_FIELD)
        }
    }

    fun parsePerson(json: String): TmdbPerson? {
        val root = parseJsonObject(json) ?: return null
        return TmdbPerson(
            name = root.stringOrNull("name").orEmpty(),
            biography = root.stringOrNull("biography").orEmpty(),
            birthday = root.stringOrNull("birthday").orEmpty(),
            placeOfBirth = root.stringOrNull("place_of_birth").orEmpty(),
            profilePath = root.stringOrNull("profile_path").orEmpty(),
        )
    }

    fun parseImagePaths(json: String): List<String> {
        val root = parseJsonObject(json) ?: return emptyList()
        val posters = root.arrayOrNull(POSTERS_KEY) ?: return emptyList()
        return posters.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val path = item.stringOrNull("file_path") ?: return@mapNotNull null
            PosterEntry(path, item.doubleOrNull("vote_average") ?: 0.0)
        }.sortedByDescending { it.vote }
            .map { it.path }
            .take(MAX_HERO_POSTERS)
    }

    fun parseBackdropPaths(json: String): List<String> {
        val root = parseJsonObject(json) ?: return emptyList()
        val backdrops = root.arrayOrNull(BACKDROPS_KEY) ?: return emptyList()
        val textless = ArrayList<PosterEntry>()
        val labeled = ArrayList<PosterEntry>()
        for (element in backdrops) {
            if (!element.isJsonObject) continue
            val item = element.asJsonObject
            val path = item.stringOrNull("file_path") ?: continue
            val entry = PosterEntry(path, item.doubleOrNull("vote_average") ?: 0.0)
            if (item.stringOrNull("iso_639_1") == null) textless.add(entry) else labeled.add(entry)
        }
        return (textless.sortedByDescending { it.vote } + labeled.sortedByDescending { it.vote })
            .map { it.path }
            .take(MAX_MOVIE_STILLS)
    }

    fun parseLogoPaths(json: String): List<String> {
        val root = parseJsonObject(json) ?: return emptyList()
        val logos = root.arrayOrNull(LOGOS_KEY) ?: return emptyList()
        return logos.mapNotNull { element ->
            if (!element.isJsonObject) return@mapNotNull null
            val item = element.asJsonObject
            val path = item.stringOrNull("file_path") ?: return@mapNotNull null
            LogoEntry(
                path = path,
                rank = logoLanguageRank(item.stringOrNull("iso_639_1")),
                vote = item.doubleOrNull("vote_average") ?: 0.0,
            )
        }.sortedWith(compareBy({ it.rank }, { -it.vote }))
            .map { it.path }
            .take(MAX_LOGOS)
    }

    private fun logoLanguageRank(iso: String?): Int = when {
        iso == null -> 1
        iso.startsWith(CHINESE_LANGUAGE, ignoreCase = true) -> 0
        iso.startsWith("en", ignoreCase = true) -> 1
        else -> 2
    }

    private fun parseJsonObject(json: String): JsonObject? {
        return try {
            val parsed = JsonParser.parseString(json)
            if (parsed.isJsonObject) parsed.asJsonObject else null
        } catch (e: Exception) {
            AppLog.e("TmdbApi", e)
            null
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotEmpty() && it != "null" }

    private fun JsonObject.intOrNull(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt

    private fun JsonObject.doubleOrNull(key: String): Double? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble

    private fun JsonObject.arrayOrNull(key: String) =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun authInit(apiKey: String, extra: HttpRequest.() -> Unit = {}): HttpRequest.() -> Unit = {
        if (isBearerKey(apiKey)) {
            headers("Authorization", BEARER_PREFIX + apiKey)
        } else {
            params("api_key", apiKey)
        }
        extra()
    }

    private fun searchLanguage(): String {
        val locale = LanguageManager.resolve()
        if (!locale.language.equals(CHINESE_LANGUAGE, ignoreCase = true)) return LANGUAGE_EN
        return if (locale.country.uppercase(Locale.ROOT) in TRADITIONAL_REGIONS) {
            LANGUAGE_ZH_TRADITIONAL
        } else {
            LANGUAGE_ZH_SIMPLIFIED
        }
    }

    class DefaultTmdbClient : TmdbClient {

        /** 把请求 URL 的域名换成兜底域名；自定义 base 时返回 null 不切换。 */
        private fun fallbackUrl(url: String, configuredBase: String): String? {
            val fallbackBase = fallbackApiBaseUrl(configuredBase) ?: return null
            val base = apiBaseUrl(configuredBase)
            return if (url.startsWith(base)) fallbackBase + url.removePrefix(base) else null
        }

        private fun fallbackImageUrl(url: String, configuredBase: String): String? {
            val fallbackBase = fallbackImageBaseUrl(configuredBase) ?: return null
            val base = TmdbImages.imageBaseUrl(configuredBase)
            return if (url.startsWith(base)) fallbackBase + url.removePrefix(base) else null
        }

        override suspend fun testApi(apiKey: String, apiBaseUrl: String): Boolean {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + CONFIGURATION_PATH
            return try {
                RatingHttp.get(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey)).contains(IMAGES_FIELD)
            } catch (e: SocketTimeoutException) {
                AppLog.e("TmdbApi", e)
                false
            } catch (e: HttpException) {
                AppLog.e("TmdbApi", e)
                false
            } catch (e: Exception) {
                AppLog.e("TmdbApi", e)
                false
            }
        }

        override suspend fun testImage(imageBaseUrl: String): Boolean {
            val url = TmdbImages.imageBaseUrl(imageBaseUrl) + "/" + TEST_POSTER_SIZE + TEST_POSTER_PATH
            return try {
                val response = RatingHttp.getRaw(url, fallbackImageUrl(url, imageBaseUrl))
                response.headers["Content-Type"]?.startsWith(IMAGE_CONTENT_TYPE_PREFIX) == true
            } catch (e: SocketTimeoutException) {
                AppLog.e("TmdbApi", e)
                false
            } catch (e: HttpException) {
                AppLog.e("TmdbApi", e)
                false
            } catch (e: Exception) {
                AppLog.e("TmdbApi", e)
                false
            }
        }

        override suspend fun search(apiKey: String, apiBaseUrl: String, query: String): List<TmdbSearchHit> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + SEARCH_PATH
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("query", query)
                params("language", searchLanguage())
                params("include_adult", "false")
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=search code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            val hits = parseSearchHits(text)
            if (hits.isEmpty()) AppLog.i("echo-tmdb empty path=search q=$query body=${text.take(180)}")
            return hits
        }

        override suspend fun trending(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            page: Int,
        ): List<TmdbSearchHit> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/trending/" + mediaType + "/week"
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("language", searchLanguage())
                params("page", page.coerceAtLeast(1).toString())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=trending code=${response.code}")
                throw HttpException(response.code)
            }
            return parseSearchHits(text, mediaType)
        }

        override suspend fun searchCompany(
            apiKey: String,
            apiBaseUrl: String,
            query: String,
        ): List<TmdbCompany> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/search/company"
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("query", query)
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=search-company code=${response.code}")
                throw HttpException(response.code)
            }
            val root = parseJsonObject(text) ?: return emptyList()
            val results = root.arrayOrNull(RESULTS_KEY) ?: return emptyList()
            return results.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val item = element.asJsonObject
                val id = item.intOrNull("id") ?: return@mapNotNull null
                TmdbCompany(
                    id = id,
                    name = item.stringOrNull("name").orEmpty(),
                    originCountry = item.stringOrNull("origin_country").orEmpty(),
                    logoPath = item.stringOrNull("logo_path").orEmpty(),
                )
            }
        }

        override suspend fun companyCredits(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            id: Int,
        ): List<TmdbCompanyCredit> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + mediaType + "/" + id
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("language", searchLanguage())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=company-credits code=${response.code}")
                throw HttpException(response.code)
            }
            val root = parseJsonObject(text) ?: return emptyList()
            val title = root.stringOrNull("title") ?: root.stringOrNull("name") ?: return emptyList()
            val backdrop = root.stringOrNull("backdrop_path").orEmpty()
            val popularity = root.doubleOrNull("popularity") ?: 0.0
            val genreIds = root.arrayOrNull("genres")?.mapNotNull { element ->
                if (element.isJsonObject) element.asJsonObject.intOrNull("id") else null
            } ?: emptyList()
            fun credits(key: String, isNetwork: Boolean): List<TmdbCompanyCredit> =
                root.arrayOrNull(key)?.mapNotNull { element ->
                    if (!element.isJsonObject) return@mapNotNull null
                    val item = element.asJsonObject
                    val companyId = item.intOrNull("id") ?: return@mapNotNull null
                    val name = item.stringOrNull("name")?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    TmdbCompanyCredit(
                        company = TmdbCompany(
                            id = companyId,
                            name = name,
                            originCountry = item.stringOrNull("origin_country").orEmpty(),
                            logoPath = item.stringOrNull("logo_path").orEmpty(),
                            isNetwork = isNetwork,
                        ),
                        title = title,
                        backdropPath = backdrop,
                        popularity = popularity,
                        genreIds = genreIds,
                    )
                } ?: emptyList()
            // 电影只有 production_companies；剧集另有 networks（播出平台，归流媒体）
            return (credits("production_companies", false) + credits("networks", true))
                .distinctBy { it.company.id to it.company.isNetwork }
        }

        override suspend fun discoverByCompany(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            companyId: Int,
            page: Int,
            year: Int,
            sortBy: String,
        ): List<TmdbSearchHit> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/discover/" + mediaType
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("with_companies", companyId.toString())
                params("sort_by", sortBy)
                if (year > 0) {
                    params(
                        if (mediaType == MEDIA_TV) "first_air_date_year"
                        else "primary_release_year",
                        year.toString(),
                    )
                }
                // 评分排序防冷门满分霸榜：至少 50 人评才进榜
                if (sortBy.startsWith("vote_average")) {
                    params("vote_count.gte", "50")
                }
                params("include_adult", "false")
                params("language", searchLanguage())
                params("page", page.coerceAtLeast(1).toString())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=discover-company code=${response.code}")
                throw HttpException(response.code)
            }
            return parseSearchHits(text, mediaType)
        }

        override suspend fun chartList(
            apiKey: String,
            apiBaseUrl: String,
            endpoint: String,
            // 参数名避开 HttpRequest.params()，否则 lambda 内同名遮蔽调不到
            extraParams: Map<String, String>,
            page: Int,
            defaultMediaType: String,
        ): List<TmdbSearchHit> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" +
                endpoint.trim().trim('/')
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                extraParams.forEach { (key, value) -> params(key, value) }
                params("language", searchLanguage())
                params("page", page.coerceAtLeast(1).toString())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=chart endpoint=$endpoint code=${response.code}")
                throw HttpException(response.code)
            }
            return parseSearchHits(text, defaultMediaType)
        }

        override suspend fun watchProviders(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            region: String,
        ): List<TmdbProvider> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/watch/providers/" + mediaType
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("watch_region", region)
                params("language", searchLanguage())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=watch-providers code=${response.code}")
                throw HttpException(response.code)
            }
            val root = parseJsonObject(text) ?: return emptyList()
            val results = root.arrayOrNull(RESULTS_KEY) ?: return emptyList()
            return results.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val item = element.asJsonObject
                val id = item.intOrNull("provider_id") ?: return@mapNotNull null
                TmdbProvider(
                    id = id,
                    name = item.stringOrNull("provider_name").orEmpty(),
                    logoPath = item.stringOrNull("logo_path").orEmpty(),
                )
            }
        }

        override suspend fun discoverByProvider(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            providerId: Int,
            region: String,
            page: Int,
        ): List<TmdbSearchHit> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/discover/" + mediaType
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("with_watch_providers", providerId.toString())
                params("watch_region", region)
                params("sort_by", "popularity.desc")
                params("include_adult", "false")
                params("language", searchLanguage())
                params("page", page.coerceAtLeast(1).toString())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=discover-provider code=${response.code}")
                throw HttpException(response.code)
            }
            return parseSearchHits(text, mediaType)
        }

        override suspend fun images(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): List<String> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + mediaType + "/" + id + "/" + IMAGES_PATH
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey))
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=images code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            val paths = parseImagePaths(text)
            if (paths.isEmpty()) AppLog.i("echo-tmdb empty path=images media=$mediaType id=$id")
            return paths
        }

        override suspend fun stills(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): List<String> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + mediaType + "/" + id + "/" + IMAGES_PATH
            // 必须带 include_image_language，否则 TMDB 只回默认语言剧照，
            // 详情页轮播常常只剩一张（parseBackdropPaths 已按无字优先+评分排序）
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("include_image_language", "zh,en,null")
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=stills code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            val paths = parseBackdropPaths(text)
            if (paths.isEmpty()) AppLog.i("echo-tmdb empty path=stills media=$mediaType id=$id")
            return paths
        }

        override suspend fun logos(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): List<String> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + mediaType + "/" + id + "/" + IMAGES_PATH
            // 必须带 include_image_language，否则 TMDB 只回默认语言图片，
            // 中文 logo 没有时英文/无语言艺术字也拿不到（parseLogoPaths 已按 zh>en>null 排序）
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("include_image_language", "zh,en,null")
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=logos code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            val paths = parseLogoPaths(text)
            if (paths.isEmpty()) AppLog.i("echo-tmdb empty path=logos media=$mediaType id=$id")
            return paths
        }

        override suspend fun detail(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): TmdbDetail? {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + mediaType + "/" + id
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("language", searchLanguage())
                params("append_to_response", CREDITS_KEY + ",content_ratings,release_dates")
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=detail code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            val detail = parseDetail(text)
            // 中文简介为空时用英文简介兜底，海报/详情页至少有简介可显示
            if (detail != null && detail.overview.isBlank() &&
                !searchLanguage().startsWith("en")
            ) {
                try {
                    val enResponse = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                        params("language", LANGUAGE_EN)
                    })
                    val enText = String(enResponse.body, Charsets.UTF_8)
                    if (enResponse.code in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                        val enOverview = parseDetail(enText)?.overview.orEmpty()
                        if (enOverview.isNotBlank()) {
                            return detail.copy(overview = enOverview)
                        }
                    }
                } catch (e: Exception) {
                    AppLog.i("echo-tmdb detail en-overview fail id=$id msg=" + e.message)
                }
            }
            return detail
        }

        override suspend fun person(apiKey: String, apiBaseUrl: String, id: Int): TmdbPerson? {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/person/" + id
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("language", searchLanguage())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=person code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            return parsePerson(text)
        }

        override suspend fun alternativeTitles(
            apiKey: String,
            apiBaseUrl: String,
            mediaType: String,
            id: Int,
        ): List<String> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + mediaType + "/" + id + "/" + ALTERNATIVE_TITLES_PATH
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey))
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=alts code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            return parseAlternativeTitles(text)
        }

        override suspend fun season(apiKey: String, apiBaseUrl: String, tvId: Int, seasonNumber: Int): List<TmdbEpisode> {
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + MEDIA_TV + "/" + tvId + "/season/" + seasonNumber
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("language", searchLanguage())
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=season code=${response.code} body=${text.take(180)}")
                throw HttpException(response.code)
            }
            return parseSeasonEpisodes(text)
        }
        override suspend fun imdbId(apiKey: String, apiBaseUrl: String, mediaType: String, id: Int): String? {
            // 电影详情顶层 imdb_id；剧集走 external_ids。append 一次拿全
            val url = apiBaseUrl(apiBaseUrl) + "/" + API_PATH + "/" + mediaType + "/" + id
            val response = RatingHttp.getRaw(url, fallbackUrl(url, apiBaseUrl), init = authInit(apiKey) {
                params("append_to_response", "external_ids")
            })
            val text = String(response.body, Charsets.UTF_8)
            if (response.code !in HTTP_SUCCESS_MIN..HTTP_SUCCESS_MAX) {
                AppLog.i("echo-tmdb http path=external_ids code=${response.code}")
                throw HttpException(response.code)
            }
            val root = parseJsonObject(text) ?: return null
            val direct = root.stringOrNull("imdb_id")
            if (!direct.isNullOrBlank()) return direct
            val external = root.get("external_ids")?.takeIf { it.isJsonObject }?.asJsonObject
            return external?.stringOrNull("imdb_id")?.takeIf { it.isNotBlank() }
        }

    }
}