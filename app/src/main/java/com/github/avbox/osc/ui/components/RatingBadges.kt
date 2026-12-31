package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.avbox.osc.api.MdbListApi
import com.github.avbox.osc.util.HomeSettings

/**
 * 评分徽章行（首页沉浸海报与详情页共用）：渐变小徽章，居中自动换行。
 *
 * 仿模板图的排布：分级徽章（年龄段色块 + 白底分级名拼在一起）单独一行居中在徽章行正上方，
 * 接着 IMDb 黄底黑字、TMDB 青绿底黑字、豆绿底白字、Trakt 紫色圆对勾、
 * 烂番茄/爆米花用 emoji、MC 绿底白字，徽章后跟加粗数字，尺寸不大不小。
 * 有哪个显示哪个，全部没有时不占位。
 *
 * 大小由设置「评分图标」滑杆控制（60%–160%，默认 100%=原大小），
 * 显示/隐藏与顺序也按该设置（点按隐藏、长按拖动排序），
 * 标签字号、数字字号、徽章高度、内边距、间距整体等比缩放，
 * 整排统一高度垂直居中，放大缩小都保持对齐不弯。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatingBadgesRow(
    badges: List<MdbListApi.Rating>,
    ageRating: String? = null,
    // 媒体类型 movie/show，美国分级样式按电影/剧集映射用
    mediaType: String? = null,
    modifier: Modifier = Modifier,
    // 评分缺失原因小字（详情页用）：没填 key/额度用完等，显示在徽章行下方
    hint: String? = null,
) {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val order by HomeSettings.ratingBadgeOrderFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
    val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    val metrics = BadgeMetrics(scalePercent / 100f)
    val byLabel = badges.associateBy { it.label }
    val knownLabels = HomeSettings.RatingBadgeKind.entries.map { it.label }.toSet()
    val hasVisible = order.any { kind ->
        kind !in hidden && when (kind) {
            HomeSettings.RatingBadgeKind.Age -> isRecognizedAgeRating(ageRating) &&
                ageStyle != HomeSettings.AgeRatingStyle.Hidden
            else -> byLabel.containsKey(kind.label)
        }
    } || badges.any { it.label !in knownLabels }
    if (!hasVisible && hint.isNullOrBlank()) return
    // 分级标单独一行居中，放在评分徽章行正上方中间（仿模板图），
    // 徽章多换行时分级仍居中不被挤到边上；隐藏设置照常生效
    val showAge = isRecognizedAgeRating(ageRating) &&
        HomeSettings.RatingBadgeKind.Age !in hidden &&
        ageStyle != HomeSettings.AgeRatingStyle.Hidden
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(metrics.rowSpacing),
    ) {
        if (showAge) {
            AgeRatingBadge(ageRating = ageRating!!, mediaType = mediaType, metrics = metrics)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(metrics.itemSpacing, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(metrics.rowSpacing),
            modifier = Modifier.fillMaxWidth(),
        ) {
            order.forEach { kind ->
                if (kind in hidden || kind == HomeSettings.RatingBadgeKind.Age) return@forEach
                byLabel[kind.label]?.let { badge ->
                    SolidRatingBadge(badge = badge, metrics = metrics)
                }
            }
            // 未知来源（以后新增的评分）不丢，排在最后照常显示
            badges.filter { it.label !in knownLabels }.forEach { badge ->
                SolidRatingBadge(badge = badge, metrics = metrics)
            }
        }
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                fontSize = 11.sp,
                color = Color(0xFF8A8A8A),
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

/**
 * 排行榜行内紧凑评分徽章：左对齐小标（不带分级、不居中），
 * 顺序/隐藏仍按评分图标设置；无可显示徽章时不占位。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RatingBadgesInline(
    badges: List<MdbListApi.Rating>,
    modifier: Modifier = Modifier,
) {
    val order by HomeSettings.ratingBadgeOrderFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
    val metrics = BadgeMetrics(0.85f)
    val byLabel = badges.associateBy { it.label }
    val knownLabels = HomeSettings.RatingBadgeKind.entries.map { it.label }.toSet()
    val visible = order.filter {
        it !in hidden && it != HomeSettings.RatingBadgeKind.Age && byLabel.containsKey(it.label)
    }.mapNotNull { byLabel[it.label] } + badges.filter { it.label !in knownLabels }
    if (visible.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(metrics.itemSpacing),
        verticalArrangement = Arrangement.spacedBy(metrics.rowSpacing),
        modifier = modifier,
    ) {
        visible.forEach { badge -> SolidRatingBadge(badge = badge, metrics = metrics) }
    }
}

/**
 * 徽章全部尺寸按同一倍数缩放：标准档（1f）即原尺寸
 * （高 18dp、标签 10sp、emoji 13sp、数字 12sp、行高 18sp）。
 */
private class BadgeMetrics(val scale: Float) {
    // 整排徽章统一高度：标签块/圆标/emoji/分级/数字全部同高垂直居中，避免高低不齐「弯了」
    val height: Dp = (18f * scale).dp
    val corner: Dp = (4f * scale).dp
    val labelPadding: Dp = (4f * scale).dp
    val valueStartPadding: Dp = (3f * scale).dp
    val itemSpacing: Dp = (8f * scale).dp
    val rowSpacing: Dp = (4f * scale).dp
    val shadowElevation: Dp = (1.5f * scale).dp
    val highlightWidth: Dp = (0.7f * scale).dp

    // 徽章字号偏小紧凑（仿截图不大不小的比例），不跟随主题大字号；行高与徽章同高
    private val lineHeight: TextUnit = (18f * scale).sp
    val labelStyle = TextStyle(
        fontSize = (10f * scale).sp,
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val emojiStyle = TextStyle(
        fontSize = (13f * scale).sp,
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val valueStyle = TextStyle(
        fontSize = (12f * scale).sp,
        lineHeight = lineHeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        shadow = Shadow(
            color = Color.Black.copy(alpha = 0.55f),
            offset = Offset(0f, 1f),
            blurRadius = 3f,
        ),
    )
}

/**
 * 分级徽章：年龄段实色块 + 白底分级名左右拼合；分级名拿不到就只显示年龄段。
 * 详情页元信息行单独调用时同样跟随「评分图标」设置（大小与隐藏）。
 */
@Composable
internal fun AgeRatingBadge(ageRating: String, mediaType: String? = null) {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val hidden by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
    val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    // 「不显示」是总开关，优先于评分图标里单独隐藏分级
    if (ageStyle == HomeSettings.AgeRatingStyle.Hidden) return
    if (HomeSettings.RatingBadgeKind.Age in hidden) return
    AgeRatingBadge(
        ageRating = ageRating,
        mediaType = mediaType,
        metrics = BadgeMetrics(scalePercent / 100f),
    )
}

/**
 * 点播画面右下角分级角标：样式跟随分级标识设置，缺分级显示「未分级」。
 * 选「不显示」时不渲染；开关与显示时长由播放页控制。
 */
@Composable
fun AgeRatingCornerBadge(ageRating: String?, mediaType: String? = null) {
    val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    if (ageStyle == HomeSettings.AgeRatingStyle.Hidden) return
    // 角标比徽章行略大一点保证播放画面可读，固定倍数不随评分图标滑杆
    val metrics = BadgeMetrics(1.25f)
    if (!isRecognizedAgeRating(ageRating)) {
        // 缺分级或认不出的写法都显示「未分级」，不把英文原串甩到播放画面上
        UsAgeRatingBadge(text = "未分级", metrics = metrics)
    } else {
        AgeRatingBadge(ageRating = ageRating.orEmpty(), mediaType = mediaType, metrics = metrics)
    }
}

/**
 * 设置「评分图标」格子里的单个图标（只有色块/emoji，没有数字），
 * 样子与徽章行一致，大小跟随滑杆百分比（格子里再放大一点方便看清）。
 */
@Composable
internal fun RatingBadgeIcon(kind: HomeSettings.RatingBadgeKind) {
    val scalePercent by HomeSettings.ratingBadgeScalePercentFlow.collectAsStateWithLifecycle()
    val metrics = BadgeMetrics(scalePercent / 100f * 1.4f)
    if (kind == HomeSettings.RatingBadgeKind.Age) {
        AgeRatingBadge(ageRating = "12+", metrics = metrics, ignoreHidden = true)
        return
    }
    val style = ratingBadgeStyle(kind.label)
    when {
        style.emoji -> Box(
            modifier = Modifier.height(metrics.height),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = style.label, style = metrics.emojiStyle, maxLines = 1)
        }
        style.circle -> Box(
            modifier = Modifier
                .size(metrics.height)
                .gradientBadge(style.badgeColor, metrics, circle = true, end = style.endColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = style.label,
                style = metrics.labelStyle,
                fontWeight = FontWeight.Bold,
                color = style.labelColor,
                maxLines = 1,
            )
        }
        else -> Box(
            modifier = Modifier
                .height(metrics.height)
                .gradientBadge(style.badgeColor, metrics, end = style.endColor)
                .padding(horizontal = metrics.labelPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = style.label,
                style = metrics.labelStyle,
                fontWeight = FontWeight.Bold,
                color = style.labelColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * 渐变质感：同色系上亮下深 + 顶部细高光边，仿参考截图标签块的细腻渐变。
 * 只换底色画法，尺寸/对齐/缩放逻辑不变。
 */
private fun gradientBrush(base: Color, end: Color = base): Brush = Brush.linearGradient(
    colorStops = arrayOf(
        0f to lerp(base, Color.White, 0.5f),
        0.3f to lerp(base, Color.White, 0.16f),
        0.52f to base.copy(alpha = 0.94f),
        1f to lerp(end, Color.Black, 0.16f),
    ),
    start = Offset(0f, 0f),
    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
)

/** 标签块修饰：轻阴影 + 圆角裁切 + 渐变底 + 顶部高光细边。 */
private fun Modifier.gradientBadge(
    base: Color,
    metrics: BadgeMetrics,
    circle: Boolean = false,
    end: Color = base,
): Modifier {
    val shape = if (circle) CircleShape else RoundedCornerShape(metrics.corner)
    return this
        .shadow(elevation = metrics.shadowElevation, shape = shape, clip = false)
        .clip(shape)
        .background(gradientBrush(base, end))
        // 玻璃高光：上半截一道斜向白色反光带，压在渐变底上
        .background(
            Brush.linearGradient(
                colorStops = arrayOf(
                    0f to Color.White.copy(alpha = 0.34f),
                    0.42f to Color.White.copy(alpha = 0.1f),
                    0.55f to Color.Transparent,
                    1f to Color.Transparent,
                ),
                start = Offset(0f, 0f),
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            ),
        )
        .border(
            width = metrics.highlightWidth,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.7f),
                    Color.White.copy(alpha = 0.14f),
                    Color.Black.copy(alpha = 0.14f),
                ),
            ),
            shape = shape,
        )
}

/**
 * 分级统一映射（2026-12-30 攻坚）：MDBList parental 与 TMDB certification
 * 各国写法五花八门（台/港/日/韩/美/英/德/法/澳…），旧版只认美式+纯数字，
 * 认不出的在台湾样式下原样显示，看起来像变成了美国样式。
 * 现在全部先归一到台式年龄段 0/6/12/15/18 再按所选样式渲染：
 * 台湾样式显示「12+ 辅12级」，美国样式由年龄段映射 PG-13/TV-14 等，
 * 原始美式写法保留精确值（PG-13 不降成 PG）。实在认不出返回 null，
 * 界面不显示（角标显示「未分级」），绝不原样甩英文串混搭。
 * 近似映射说明：港 IIA≈6、IIB≈15；澳 M≈15；加 14A≈12、18A≈15；
 * 数字年龄按台式区间吸附（13→12、16/17→15、19/21→18）。
 */
private val US_AGE_RATINGS = setOf(
    "G", "PG", "PG-13", "R", "NC-17",
    "TV-Y", "TV-Y7", "TV-G", "TV-PG", "TV-14", "TV-MA",
)

/** 美式写法变体（无连字符/空格/下划线）归一到标准美式串。 */
private val US_AGE_VARIANTS = mapOf(
    "PG13" to "PG-13", "NC17" to "NC-17",
    "TVY" to "TV-Y", "TVY7" to "TV-Y7", "TVG" to "TV-G",
    "TVPG" to "TV-PG", "TV14" to "TV-14", "TVMA" to "TV-MA",
)

/** 各国分级写法 → 台式年龄段。键为去空格大写后的原始串。 */
private val AGE_BAND_BY_LABEL = mapOf(
    // 台湾/大陆中文写法（繁简都收）
    "普遍級" to 0, "普遍级" to 0, "普遍" to 0,
    "保護級" to 6, "保护级" to 6, "保護" to 6, "保护" to 6,
    "輔12級" to 12, "辅12级" to 12, "輔導12級" to 12, "辅导12级" to 12,
    "輔15級" to 15, "辅15级" to 15, "輔導15級" to 15, "辅导15级" to 15,
    "限制級" to 18, "限制级" to 18, "限制" to 18,
    // 香港：I 全年龄、IIA 儿童不宜、IIB 青少年及儿童不宜、III 成人
    "I" to 0, "IIA" to 6, "IIB" to 15, "III" to 18,
    // 日本映伦：G/PG12/R15+/R18+（PG12 等带数字的走数字提取，这里补无数字形态）
    "PG-12" to 12,
    // 韩国：ALL/전체관람가 全年龄，청소년관람불가 青少年禁看
    "ALL" to 0, "전체관람가" to 0, "청소년관람불가" to 18,
    // 英国 BBFC：U/PG/12A/12/15/18/R18
    "U" to 0, "UC" to 0, "12A" to 12, "R18" to 18,
    // 法国：TP 全年龄，-10/-12/-16/-18 走数字提取
    "TP" to 0, "TOUTPUBLIC" to 0,
    // 澳大利亚：G/PG/M/MA15+/R18+/X18+（M 为 15 岁以上推荐）
    "M" to 15, "MA15+" to 15, "MA" to 15, "R18+" to 18, "X18+" to 18,
    // 加拿大：14A/18A 走数字提取会吸附，这里补字母形态
    "14A" to 12, "18A" to 15, "A" to 18,
    // 印度：U 全年龄、UA 家长指导、A 成人、S 特殊
    "UA" to 6, "U/A" to 6,
    // 巴西/西班牙/荷兰/意大利全年龄写法
    "L" to 0, "LIVRE" to 0, "AL" to 0, "T" to 0, "APTA" to 0,
    // 新加坡：NC16/M18/R21 带数字走提取，补 PG13 变体在美式表
    "NC16" to 15, "M18" to 18, "R21" to 18,
    // 成人向字母标
    "X" to 18, "XXX" to 18, "AO" to 18, "ADULT" to 18, "ADULTS" to 18,
    "18R" to 18, "VM18" to 18, "VM14" to 12,
    // 美式（台式下换年龄段，不出现 PG-13 拼辅12级混搭）
    "G" to 0, "TV-Y" to 0, "TV-G" to 0,
    "PG" to 6, "TV-Y7" to 6, "TV-PG" to 6,
    "PG-13" to 12, "TV-14" to 12,
    "R" to 15,
    "NC-17" to 18, "TV-MA" to 18,
)

/** 未分级词表：归一为无分级，不显示色块。 */
private val UNRATED_LABELS = setOf(
    "NR", "N/R", "UNRATED", "NOTRATED", "N/A", "NA", "NONE",
    "UNKNOWN", "CTC", "TBC",
)

/** 原始分级串规范化：全角转半角、去空格下划线、大写。 */
private fun normalizeAgeLabel(ageRating: String): String =
    ageRating.trim()
        .replace('＋', '+').replace('－', '-').replace('—', '-')
        .replace(" ", "").replace("_", "").replace("　", "")
        .uppercase()

/** 数字年龄吸附到台式区间：≤5→0、6-11→6、12-14→12、15-17→15、≥18→18。 */
private fun snapAgeBand(age: Int): Int = when {
    age <= 5 -> 0
    age <= 11 -> 6
    age <= 14 -> 12
    age <= 17 -> 15
    else -> 18
}

/**
 * 原始分级 → 台式年龄段（0/6/12/15/18），认不出返回 null。
 * 顺序：未分级词表 → 美式变体 → 各国写法表 → 带数字形态提取
 * （12+、PG12、R15+、FSK16、-16、MA15+、12세、輔12級等）→ 纯数字。
 */
internal fun canonicalAgeBand(ageRating: String?): Int? {
    val raw = normalizeAgeLabel(ageRating.orEmpty())
    if (raw.isEmpty() || raw in UNRATED_LABELS) return null
    US_AGE_VARIANTS[raw]?.let { return AGE_BAND_BY_LABEL[it] }
    AGE_BAND_BY_LABEL[raw]?.let { return it }
    // 中文辅/限形态带数字：輔12級已在表内，这里兜「12級」「15级」类
    // 通用数字提取：串里第一个 1-2 位数（FSK0 的 0 也算全年龄）
    val digits = Regex("""\d{1,2}""").find(raw)?.value?.toIntOrNull()
    if (digits != null) {
        // 形如 2024 的年份串不是分级（4 位数整串不认）
        if (raw.matches(Regex("""\d{4}\+?"""))) return null
        return snapAgeBand(digits)
    }
    return null
}

/** 分级串是否能映射显示（详情分隔符/首页槽位判断用，认不出不占位）。 */
internal fun isRecognizedAgeRating(ageRating: String?): Boolean =
    canonicalAgeBand(ageRating) != null

/**
 * 任意原始分级 → 美式分级。原始美式（含变体）保留精确值；
 * 其他国家写法先归一台式年龄段再映射：电影 0→G、6→PG、12→PG-13、
 * 15→R、18→NC-17；剧集 0→TV-G、6→TV-PG、12→TV-14、15/18→TV-MA。
 * 认不出返回 null，界面不显示，不原样混搭。
 */
private fun usAgeRatingText(ageRating: String, mediaType: String?): String? {
    val raw = normalizeAgeLabel(ageRating)
    if (raw in US_AGE_RATINGS) return raw
    US_AGE_VARIANTS[raw]?.let { return it }
    val band = canonicalAgeBand(ageRating) ?: return null
    val isShow = mediaType == "show" || mediaType == "tv"
    return if (isShow) {
        when (band) {
            0 -> "TV-G"
            6 -> "TV-PG"
            12 -> "TV-14"
            else -> "TV-MA"
        }
    } else {
        when (band) {
            0 -> "G"
            6 -> "PG"
            12 -> "PG-13"
            15 -> "R"
            else -> "NC-17"
        }
    }
}

/** 原始分级 → 台式年龄段（兼容旧调用名）。 */
private fun taiwanAgeNumberOf(ageRating: String): Int? = canonicalAgeBand(ageRating)

@Composable
private fun AgeRatingBadge(
    ageRating: String,
    mediaType: String? = null,
    metrics: BadgeMetrics,
    // 设置格子预览用：样式选「不显示」时预览仍要能看到样子（按台式画）
    ignoreHidden: Boolean = false,
) {
    val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
    when (ageStyle) {
        HomeSettings.AgeRatingStyle.Hidden ->
            if (ignoreHidden) TaiwanAgeRatingBadge(ageRating = ageRating, metrics = metrics)
            else return
        HomeSettings.AgeRatingStyle.Us ->
            // 认不出的写法不渲染，绝不原样甩英文串与美式标混搭
            usAgeRatingText(ageRating, mediaType)?.let {
                UsAgeRatingBadge(text = it, metrics = metrics)
            }
        HomeSettings.AgeRatingStyle.Taiwan ->
            TaiwanAgeRatingBadge(ageRating = ageRating, metrics = metrics)
    }
}

/** 美国样式：单块小标，深底白字描边，仿美式分级标。 */
@Composable
private fun UsAgeRatingBadge(text: String, metrics: BadgeMetrics) {
    Box(
        modifier = Modifier
            .height(metrics.height)
            .shadow(
                elevation = metrics.shadowElevation,
                shape = RoundedCornerShape(metrics.corner),
                clip = false,
            )
            .clip(RoundedCornerShape(metrics.corner))
            .background(Color(0xE61A1A1A))
            .border(
                width = (1f * metrics.scale).dp,
                color = Color.White.copy(alpha = 0.85f),
                shape = RoundedCornerShape(metrics.corner),
            )
            .padding(horizontal = (6f * metrics.scale).dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = metrics.labelStyle,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
        )
    }
}

/** 台湾样式：年龄段实色块 + 白底分级名左右拼合（原有连体拼色）。 */
@Composable
private fun TaiwanAgeRatingBadge(ageRating: String, metrics: BadgeMetrics) {
    // 各国写法统一归一台式年龄段（0/6/12/15/18）再渲染：
    // 台湾样式下只出现「12+ 辅12级」这类台式标，不再原样显示 PG-13/IIB/FSK16 等
    val ageNumber = taiwanAgeNumberOf(ageRating) ?: return
    val ageText = "$ageNumber+"
    val ageColor = when (ageNumber) {
        0 -> Color(0xFF00B51D)
        6 -> Color(0xFFF29900)
        12 -> Color(0xFFF5C518)
        15 -> Color(0xFFF29900)
        else -> Color(0xFFE5484D)
    }
    val ageTextColor = if (ageNumber == 12) Color.Black else Color.White
    val ageName = when (ageNumber) {
        0 -> "普遍级"
        6 -> "保护级"
        12 -> "辅12级"
        15 -> "辅15级"
        else -> "限制级"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(metrics.height)
            .shadow(
                elevation = metrics.shadowElevation,
                shape = RoundedCornerShape(metrics.corner),
                clip = false,
            )
            .clip(RoundedCornerShape(metrics.corner))
            .border(
                width = metrics.highlightWidth,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.08f),
                        Color.Black.copy(alpha = 0.12f),
                    ),
                ),
                shape = RoundedCornerShape(metrics.corner),
            ),
    ) {
        Box(
            modifier = Modifier
                .height(metrics.height)
                .background(gradientBrush(ageColor))
                .padding(horizontal = metrics.labelPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = ageText,
                style = metrics.labelStyle,
                fontWeight = FontWeight.Bold,
                color = ageTextColor,
                maxLines = 1,
            )
        }
        run {
            Box(
                modifier = Modifier
                    .height(metrics.height)
                    .background(gradientBrush(Color(0xFFF2F2F2)))
                    .padding(horizontal = metrics.labelPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ageName,
                    style = metrics.labelStyle,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF222222),
                    maxLines = 1,
                )
            }
        }
    }
}

private class RatingBadgeStyle(
    val label: String,
    val badgeColor: Color,
    val labelColor: Color,
    val circle: Boolean = false,
    val emoji: Boolean = false,
    // 渐变尾色（双色渐变用，如 TMDB 青→绿、Trakt 紫→粉），默认同色
    val endColor: Color = badgeColor,
)

/** 品牌色块：同色系上下渐变底 + 对比色字，和参考截图一致。 */
private fun ratingBadgeStyle(label: String): RatingBadgeStyle = when (label) {
    "IMDb" -> RatingBadgeStyle("IMDb", Color(0xFFF5C518), Color.Black)
    "TMDB" -> RatingBadgeStyle(
        "TMDB", Color(0xFF01B4E4), Color.Black, endColor = Color(0xFF90CEA1),
    )
    "豆瓣" -> RatingBadgeStyle("豆", Color(0xFF00B51D), Color.White)
    "Trakt" -> RatingBadgeStyle(
        "✓", Color(0xFF7B2FF7), Color.White, circle = true, endColor = Color(0xFFF107A3),
    )
    "烂番茄" -> RatingBadgeStyle("🍅", Color.Transparent, Color.White, emoji = true)
    "爆米花" -> RatingBadgeStyle("🍿", Color.Transparent, Color.White, emoji = true)
    "MC" -> RatingBadgeStyle("MC", Color(0xFF66CC33), Color.White)
    else -> RatingBadgeStyle(label, Color(0xFF555555), Color.White)
}

/** 单个评分：小色块（或圆对勾/emoji）+ 加粗数字，数字带轻阴影压海报可读。 */
@Composable
private fun SolidRatingBadge(badge: MdbListApi.Rating, metrics: BadgeMetrics) {
    val style = ratingBadgeStyle(badge.label)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(metrics.height),
    ) {
        when {
            // emoji 装进同高盒子居中，基线与标签块/数字对齐，不再高低不齐
            style.emoji -> Box(
                modifier = Modifier.height(metrics.height),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.label,
                    style = metrics.emojiStyle,
                    maxLines = 1,
                )
            }

            style.circle -> Box(
                modifier = Modifier
                    .size(metrics.height)
                    .gradientBadge(style.badgeColor, metrics, circle = true, end = style.endColor),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.label,
                    style = metrics.labelStyle,
                    fontWeight = FontWeight.Bold,
                    color = style.labelColor,
                    maxLines = 1,
                )
            }

            else -> Box(
                modifier = Modifier
                    .height(metrics.height)
                    .gradientBadge(style.badgeColor, metrics, end = style.endColor)
                    .padding(horizontal = metrics.labelPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = style.label,
                    style = metrics.labelStyle,
                    fontWeight = FontWeight.Bold,
                    color = style.labelColor,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = badge.valueText,
            style = metrics.valueStyle,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            modifier = Modifier.padding(start = metrics.valueStartPadding),
        )
    }
}
