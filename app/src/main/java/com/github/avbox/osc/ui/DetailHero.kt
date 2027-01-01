package com.github.avbox.osc.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.Image
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.github.avbox.osc.R
import com.github.avbox.osc.api.MdbListApi
import com.github.avbox.osc.ui.player.PLAYER_PRESS_SCALE
import com.github.avbox.osc.ui.player.playerPressEffect
import com.github.avbox.osc.ui.components.HeroImageSizes
import com.github.avbox.osc.ui.components.ImagePalette
import com.github.avbox.osc.ui.components.PosterVividFilter
import com.github.avbox.osc.ui.components.LocalTopBarGlassBackdrop
import com.github.avbox.osc.ui.components.PressMorphButtonShapes
import com.github.avbox.osc.ui.components.AgeRatingBadge
import com.github.avbox.osc.ui.components.isRecognizedAgeRating
import com.github.avbox.osc.ui.components.RatingBadgesRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.components.isRatingNote
import com.github.avbox.osc.ui.components.pressScale
import com.github.avbox.osc.ui.components.rememberHeroImageSizes
import com.github.avbox.osc.ui.components.tmdbUrlOf
import com.github.avbox.osc.ui.page.TmdbPosterStyle
import com.github.avbox.osc.util.HomeSettings
import com.github.avbox.osc.util.TmdbImages
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DetailTopScrimAlpha = 0.32f

private const val HeroCircleAlpha = 0.6f

private const val HERO_IMAGE_HEIGHT_RATIO = 0.50f

private const val HERO_ROLL_INTERVAL_MS = 4000L

// 手指滑过后暂停自动轮播一会，避免刚停稳就被自动翻走
private const val HERO_ROLL_RESUME_DELAY_MS = 8000L

// 详情页轮播最多取 8 张剧照
private const val HERO_MAX_CAROUSEL_IMAGES = 8

private val DetailHeroFadeStops = arrayOf(
    0.68f to 0.04f,
    0.80f to 0.32f,
    0.89f to 0.62f,
    0.96f to 0.88f,
    1f to 1f,
)

private const val HERO_TMDB_LOADING_TIMEOUT_MS = 1200L

private const val HERO_TMDB_LOGO_TIMEOUT_MS = 1200L

private const val HeroLogoWidthFraction = 0.72f

private const val HeroFlatLogoWidthFraction = 0.42f

private const val HeroFlatDescriptionWidthFraction = 0.55f

private val HeroFlatBottomPadding = 28.dp

private val DetailTopScrimExtra = 24.dp

private val HeroImageMinHeight = 280.dp

private val HeroImageMaxHeight = 460.dp

private val HeroContentHorizontalPadding = 16.dp

private val HeroContentTopPadding = 6.dp

private val HeroContentBottomPadding = 4.dp

private val HeroLogoBottomPadding = 8.dp

private val HeroPlayCapsuleHeight = 48.dp

private val HeroPlayCapsuleHorizontalPadding = 32.dp


private val HeroCircleButtonSpacing = 12.dp

private val HeroActionSpacing = 12.dp

private val HeroButtonRowSpacing = 8.dp

private val HeroLogoHeight = 58.dp

private val HeroRatingIconSize = 14.dp

private val HeroRatingStarColor = Color(0xFFFFC107)

private val HeroDescriptionSpacing = 10.dp

private const val HeroDescriptionAlpha = 0.88f

private const val HeroDescriptionCollapsedLines = 3

private val MetaSeparator = " | "

private val TypeSeparators = Regex("[,，、/|;；]+")

// 画质标识别：note 里带 4K/1080P/HDR 等字样时拆出来单独居中显示
private val QualityPattern = Regex("(?i)8K|4K|1080P|720P|HDR10\\+?|HDR|杜比视界|蓝光|HD|SD")

@Composable
internal fun DetailTopScrim(modifier: Modifier = Modifier, alpha: Float = 1f) {
    val statusTop = with(LocalDensity.current) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusTop + DetailTopScrimExtra)
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = DetailTopScrimAlpha * alpha.coerceIn(0f, 1f)),
                    1f to Color.Transparent,
                ),
            ),
    )
}

@Composable
internal fun DetailHero(
    title: String,
    altTitle: String?,
    picture: String?,
    year: Int,
    area: String?,
    type: String?,
    note: String?,
    description: String?,
    collected: Boolean,
    followed: Boolean,
    onPosterPic: (String) -> Unit,
    onSeed: (Int?) -> Unit,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onMusic: () -> Unit,
    onCast: () -> Unit,
    onCollect: () -> Unit,
    onFollow: () -> Unit,
    vm: DetailViewModel,
    rollPaused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val glassBackdrop = rememberLayerBackdrop(onDraw = { drawContent() })
    val circleColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = HeroCircleAlpha)
    val detail = rememberTmdbDetail(vm, title, altTitle, year)
    val ratingText = detail?.rating
        ?.takeIf { it > 0.0 }
        ?.let { String.format(Locale.US, "%.1f", it) }
    LaunchedEffect(vm, title, altTitle, year) {
        vm.ensureMdbRatings(title, altTitle, year)
        vm.ensureDoubanRating(title, altTitle, year)
    }
    val mdbRatings by vm.mdbRatings.collectAsState()
    val doubanRating by vm.doubanRating.collectAsState()
    val ageRating by vm.ageRating.collectAsState()
    val ageMediaType by vm.ageMediaType.collectAsState()
    val ratingHint by vm.ratingHint.collectAsState()
    // 徽章顺序：IMDb、TMDB、豆瓣、Trakt、烂番茄、爆米花、MC，有哪个显示哪个
    val ratingBadges = buildList {
        addAll(mdbRatings.filter { it.label == "IMDb" || it.label == "TMDB" })
        doubanRating?.let { add(MdbListApi.Rating("豆瓣", it)) }
        addAll(mdbRatings.filter { it.label != "IMDb" && it.label != "TMDB" })
    }
    val types = type.orEmpty()
        .split(TypeSeparators)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(MetaSeparator)
    val noteText = note?.trim().orEmpty().takeIf { it.isNotEmpty() && !isRatingNote(it) }
    val qualityText = noteText?.let { QualityPattern.find(it)?.value?.uppercase() }
    val noteMeta = noteText
        ?.replace(QualityPattern, "")
        ?.trim(' ', '·', '|', '/', '，', ',')
        ?.takeIf { it.isNotEmpty() }
    // 日期尽量完整年月日（TMDB release_date/first_air_date），没有就退回年份
    val dateText = detail?.releaseDate
        ?.takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
        ?.replace('-', '/')
        ?: year.takeIf { it > 0 }?.toString()
    val metaTail = listOfNotNull(
        dateText,
        area?.takeIf { it.isNotBlank() },
        types.takeIf { it.isNotEmpty() },
        noteMeta,
    ).joinToString(MetaSeparator)
    // 时长行（仿参考图：元信息下一行居中），有数据才显示
    val runtimeText = detail?.runtimeMinutes?.takeIf { it > 0 }?.let { minutes ->
        val hours = minutes / 60
        val mins = minutes % 60
        when {
            hours > 0 && mins > 0 -> "${hours}小时${mins}分钟"
            hours > 0 -> "${hours}小时"
            else -> "${mins}分钟"
        }
    }
    val descriptionText = detail?.overview?.takeIf { it.isNotBlank() }
        ?: description?.takeIf { it.isNotBlank() }
    var descriptionExpanded by rememberSaveable(title) { mutableStateOf(false) }
    val configuration = LocalConfiguration.current
    val imageHeight = (configuration.screenHeightDp * HERO_IMAGE_HEIGHT_RATIO)
        .dp
        .coerceIn(HeroImageMinHeight, HeroImageMaxHeight)
    val flat = flatHeroLayout(
        configuration.smallestScreenWidthDp,
        configuration.screenWidthDp,
        configuration.screenHeightDp,
    )
    val captionColor = if (flat) Color.White else heroCaptionColor()
    if (flat) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = configuration.screenHeightDp.dp)
                .clipToBounds(),
        ) {
            DetailHeroTopActions(
                collected = collected,
                onBack = onBack,
                onCollect = onCollect,
                fallbackColor = circleColor,
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                    .padding(
                        start = HeroContentHorizontalPadding,
                        end = HeroContentHorizontalPadding,
                        bottom = HeroFlatBottomPadding,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DetailHeroTitle(
                    vm = vm,
                    title = title,
                    altTitle = altTitle,
                    year = year,
                    widthFraction = HeroFlatLogoWidthFraction,
                    color = captionColor,
                )
                DetailHeroInfoBlock(
                    ratingText = ratingText,
                    ratingBadges = ratingBadges,
                    ageRating = ageRating,
                    ageMediaType = ageMediaType,
                    ratingHint = ratingHint,
                    metaTail = metaTail,
                    qualityText = qualityText,
                    runtimeText = runtimeText,
                    collected = collected,
                    onCollect = onCollect,
                    descriptionText = descriptionText,
                    descriptionExpanded = descriptionExpanded,
                    onToggleDescription = { descriptionExpanded = !descriptionExpanded },
                    onPlay = onPlay,
                    followed = followed,
                    onMusic = onMusic,
                    onCast = onCast,
                    onFollow = onFollow,
                    captionColor = captionColor,
                    flat = true,
                    modifier = Modifier.padding(top = HeroContentTopPadding),
                )
            }
        }
        return
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(imageHeight)
                .clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                *DetailHeroFadeStops
                                    .map { (position, alpha) -> position to Color.White.copy(alpha = 1f - alpha) }
                                    .toTypedArray(),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                Box(modifier = Modifier.fillMaxSize().layerBackdrop(glassBackdrop)) {
                    DetailHeroPoster(
                        vm = vm,
                        title = title,
                        altTitle = altTitle,
                        picture = picture,
                        year = year,
                        onImage = { image ->
                            scope.launch {
                                val seed = withContext(Dispatchers.Default) { ImagePalette.seedOf(image) }
                                onSeed(seed)
                            }
                        },
                        onBackdropPic = onPosterPic,
                        paused = rollPaused,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            CompositionLocalProvider(LocalTopBarGlassBackdrop provides glassBackdrop) {
                DetailHeroTopActions(
                    collected = collected,
                    onBack = onBack,
                    onCollect = onCollect,
                    fallbackColor = circleColor,
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = HeroContentHorizontalPadding,
                        end = HeroContentHorizontalPadding,
                        bottom = HeroLogoBottomPadding,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DetailHeroTitle(
                    vm = vm,
                    title = title,
                    altTitle = altTitle,
                    year = year,
                    widthFraction = HeroLogoWidthFraction,
                    color = captionColor,
                )
            }
        }
        DetailHeroInfoBlock(
            ratingText = ratingText,
            ratingBadges = ratingBadges,
            ageRating = ageRating,
            ageMediaType = ageMediaType,
            ratingHint = ratingHint,
            metaTail = metaTail,
            qualityText = qualityText,
            runtimeText = runtimeText,
            collected = collected,
            onCollect = onCollect,
            descriptionText = descriptionText,
            descriptionExpanded = descriptionExpanded,
            onToggleDescription = { descriptionExpanded = !descriptionExpanded },
            onPlay = onPlay,
            followed = followed,
            onMusic = onMusic,
            onCast = onCast,
            onFollow = onFollow,
            captionColor = captionColor,
            modifier = Modifier.padding(
                start = HeroContentHorizontalPadding,
                end = HeroContentHorizontalPadding,
                top = HeroContentTopPadding,
                bottom = HeroContentBottomPadding,
            ),
        )
    }
}

@Composable
private fun DetailHeroTopActions(
    collected: Boolean,
    onBack: () -> Unit,
    onCollect: () -> Unit,
    fallbackColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopBarActionBox(
            iconRes = R.drawable.ic_arrow_left,
            contentDescription = stringResource(R.string.common_back),
            onClick = onBack,
            fallbackColor = fallbackColor,
        )
        Spacer(Modifier.weight(1f))
        TopBarActionBox(
            iconRes = if (collected) R.drawable.ic_tab_collect_filled else R.drawable.ic_tab_collect,
            contentDescription = stringResource(
                if (collected) R.string.detail_uncollect else R.string.detail_collect,
            ),
            onClick = onCollect,
            fallbackColor = fallbackColor,
            tint = if (collected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DetailHeroInfoBlock(
    ratingText: String?,
    ratingBadges: List<MdbListApi.Rating>,
    ageRating: String?,
    ageMediaType: String? = null,
    ratingHint: String? = null,
    metaTail: String,
    qualityText: String?,
    runtimeText: String?,
    collected: Boolean,
    onCollect: () -> Unit,
    descriptionText: String?,
    descriptionExpanded: Boolean,
    onToggleDescription: () -> Unit,
    onPlay: () -> Unit,
    followed: Boolean,
    onMusic: () -> Unit,
    onCast: () -> Unit,
    onFollow: () -> Unit,
    captionColor: Color,
    flat: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .clipToBounds(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 元信息小字一行居中：⭐评分 | 日期 | 地区 | 类型 | 分级标
        // （仿模板图，分级连体小徽章跟在元信息最后面）
        if (ratingText != null || metaTail.isNotEmpty() || !ageRating.isNullOrEmpty()) {
            DetailHeroRatingLine(
                rating = ratingText,
                tail = metaTail,
                ageRating = ageRating,
                ageMediaType = ageMediaType,
                color = captionColor,
            )
        }
        // 时长 + 画质合并一行居中（如「2小时38分钟 · 4K」），没有就不占位
        val runtimeQuality = listOfNotNull(
            runtimeText?.takeIf { it.isNotEmpty() },
            qualityText?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
        if (runtimeQuality.isNotEmpty()) {
            Text(
                text = runtimeQuality,
                style = MaterialTheme.typography.bodySmall,
                color = captionColor.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        // 评分徽章行居中放在元信息下方、播放按钮上方，一进详情页先看到评分；
        // 分级标已挪到元信息行末尾，这里不再重复显示；失败/缺评分提示字不显示，免得影响美观。
        // 没有评分时整块不占位（不预留空洞），查回来靠外层 animateContentSize
        // 平滑撑开，播放按钮顺势下移不跳版。
        if (ratingBadges.isNotEmpty()) {
            RatingBadgesRow(
                badges = ratingBadges,
                ageRating = null,
                modifier = Modifier.padding(top = 8.dp),
                hint = null,
            )
        }
        // 播放胶囊：宽度收一点，主题 primary→tertiary 渐变 + 轻阴影，
        // 跟海报氛围色协调，不再是一大块纯白；高 48dp 点击区不缩
        val playInteraction = remember { MutableInteractionSource() }
        val playContentColor = MaterialTheme.colorScheme.onPrimary
        Button(
            onClick = onPlay,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = playContentColor,
            ),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            modifier = Modifier
                .padding(top = HeroActionSpacing)
                .fillMaxWidth(if (flat) 0.38f else 0.62f)
                .height(HeroPlayCapsuleHeight)
                .shadow(8.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary,
                        ),
                    ),
                )
                .pressScale(playInteraction, PLAYER_PRESS_SCALE),
            shapes = PressMorphButtonShapes,
            contentPadding = PaddingValues(horizontal = HeroPlayCapsuleHorizontalPadding),
            interactionSource = playInteraction,
        ) {
            Image(
                painter = painterResource(R.drawable.player_ic_play),
                contentDescription = null,
                colorFilter = ColorFilter.tint(playContentColor),
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.common_play),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = playContentColor,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        // 功能图标一排：音乐/投屏/收藏/追更，沿用现有功能
        DetailActionRow(
            followed = followed,
            collected = collected,
            onMusic = onMusic,
            onCast = onCast,
            onCollect = onCollect,
            onFollow = onFollow,
            modifier = Modifier.padding(top = HeroButtonRowSpacing),
        )
        // 简介在功能图标下方，3 行折叠点开；下方直接接线路区，不留空洞
        if (!descriptionText.isNullOrEmpty()) {
            DetailHeroDescription(
                text = descriptionText,
                expanded = descriptionExpanded,
                onToggle = onToggleDescription,
                color = captionColor,
                flat = flat,
            )
        }
    }
}

@Composable
internal fun DetailActionRow(
    followed: Boolean,
    onMusic: () -> Unit,
    onCast: () -> Unit,
    onFollow: () -> Unit,
    modifier: Modifier = Modifier,
    collected: Boolean = false,
    onCollect: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(HeroCircleButtonSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeroCircleButton(
            iconRes = R.drawable.ic_detail_music_player,
            label = stringResource(R.string.detail_music_short),
            contentDescription = stringResource(R.string.detail_music_player),
            selected = false,
            onClick = onMusic,
        )
        HeroCircleButton(
            iconRes = R.drawable.ic_detail_cast,
            label = stringResource(R.string.common_cast),
            contentDescription = stringResource(R.string.common_cast),
            selected = false,
            onClick = onCast,
        )
        if (onCollect != null) {
            HeroCircleButton(
                iconRes = if (collected) R.drawable.ic_tab_collect_filled else R.drawable.ic_tab_collect,
                label = stringResource(R.string.detail_collect_short),
                contentDescription = stringResource(
                    if (collected) R.string.detail_uncollect else R.string.detail_collect,
                ),
                selected = collected,
                onClick = onCollect,
            )
        }
        HeroCircleButton(
            iconRes = R.drawable.ic_tab_following,
            label = stringResource(R.string.tab_following),
            contentDescription = stringResource(R.string.tab_following),
            selected = followed,
            onClick = onFollow,
        )
    }
}

@Composable
private fun HeroCircleButton(
    iconRes: Int,
    label: String,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // 图标 + 11sp 小字标签，整块 56dp 宽、56dp 高可点，不光秃秃也不难点
    val tint = if (selected) MaterialTheme.colorScheme.primary else captionIconColor()
    Column(
        modifier = Modifier
            .width(56.dp)
            .height(56.dp)
            .playerPressEffect(onTap = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = tint.copy(alpha = 0.85f),
            maxLines = 1,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun DetailHeroTitle(vm: DetailViewModel, title: String, altTitle: String?, year: Int,
                            widthFraction: Float, color: Color) {
    val epoch by TmdbImages.configEpoch.collectAsState()
    val artTitle by HomeSettings.artTitleFlow.collectAsStateWithLifecycle()
    LaunchedEffect(vm, title, altTitle, year, epoch, artTitle) {
        // 艺术字开关关时不查 logo，直接普通文字标题
        if (artTitle) vm.ensureTmdbLogo(title, altTitle, year)
    }
    val logoPath by vm.tmdbLogoPath.collectAsState()
    var waitExpired by remember(title, altTitle, year, epoch) { mutableStateOf(false) }
    LaunchedEffect(title, altTitle, year, epoch, logoPath) {
        waitExpired = false
        if (logoPath == null) {
            delay(HERO_TMDB_LOGO_TIMEOUT_MS)
            waitExpired = true
        }
    }
    val logo = if (artTitle) logoPath else ""
    if (logo == null) {
        if (waitExpired) DetailHeroTitleText(title, color)
    } else if (logo.isEmpty()) {
        DetailHeroTitleText(title, color)
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth(widthFraction)
                .height(HeroLogoHeight),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = TmdbImages.logoUrl(logo),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun DetailHeroTitleText(title: String, color: Color) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight(800),
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 元信息小字：⭐评分 | 年份 | 地区 | 类型 | 分级徽章，居中可两行，字不大。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DetailHeroRatingLine(
    rating: String?,
    tail: String,
    ageRating: String?,
    ageMediaType: String? = null,
    color: Color,
) {
    val segments = tail.split(MetaSeparator).map { it.trim() }.filter { it.isNotEmpty() }
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (rating != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_tab_collect_filled),
                    contentDescription = null,
                    tint = HeroRatingStarColor,
                    modifier = Modifier.size(HeroRatingIconSize),
                )
                Text(
                    text = rating,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = color,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 3.dp),
                )
            }
        }
        segments.forEachIndexed { index, segment ->
            Text(
                text = if (rating != null || index > 0) MetaSeparator + segment else segment,
                style = MaterialTheme.typography.bodyMedium,
                color = color.copy(alpha = 0.9f),
                maxLines = 1,
            )
        }
        // 分级标跟在元信息最后（仿模板图）；分隔符与徽章绑成一组，
        // 元信息太长时整组一起换行，不留孤零零的「|」；评分图标设置里
        // 隐藏了分级时整组不显示，也不留尾巴分隔符
        val hiddenBadges by HomeSettings.ratingBadgeHiddenFlow.collectAsStateWithLifecycle()
        val ageStyle by HomeSettings.ageRatingStyleFlow.collectAsStateWithLifecycle()
        if (isRecognizedAgeRating(ageRating) &&
            HomeSettings.RatingBadgeKind.Age !in hiddenBadges &&
            ageStyle != HomeSettings.AgeRatingStyle.Hidden
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (rating != null || segments.isNotEmpty()) {
                    Text(
                        text = MetaSeparator,
                        style = MaterialTheme.typography.bodyMedium,
                        color = color.copy(alpha = 0.9f),
                        maxLines = 1,
                    )
                }
                AgeRatingBadge(ageRating = ageRating.orEmpty(), mediaType = ageMediaType)
            }
        }
    }
}

@Composable
private fun DetailHeroDescription(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    color: Color,
    flat: Boolean,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(
            lineHeight = MaterialTheme.typography.bodyMedium.fontSize * 1.5f,
        ),
        color = color.copy(alpha = HeroDescriptionAlpha),
        textAlign = TextAlign.Start,
        maxLines = if (expanded) Int.MAX_VALUE else HeroDescriptionCollapsedLines,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth(if (flat) HeroFlatDescriptionWidthFraction else 1f)
            .padding(top = HeroDescriptionSpacing)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle),
    )
}

@Composable
private fun heroCaptionColor(): Color = MaterialTheme.colorScheme.onSurface

/** 功能图标颜色跟随详情页文字色（海报氛围底上保持可读）。 */
@Composable
private fun captionIconColor(): Color = heroCaptionColor()

@Composable
internal fun DetailHeroPoster(
    vm: DetailViewModel,
    title: String,
    altTitle: String?,
    picture: String?,
    year: Int,
    onImage: (Image) -> Unit,
    onBackdropPic: (String) -> Unit,
    paused: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val epoch by TmdbImages.configEpoch.collectAsState()
    val posterStyleCode by vm.tmdbPosterStyleCode.collectAsState()
    val style = remember(posterStyleCode) { TmdbPosterStyle.of(posterStyleCode) }
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp > configuration.screenHeightDp
    val sizes = rememberHeroImageSizes()
    val tmdbActive = TmdbImages.isActive()
    val source = heroImageSource(style, wide, tmdbActive)
    val heroKey = remember(title, altTitle, year, epoch) { listOf<Any?>(title, altTitle, year, epoch) }
    LaunchedEffect(vm, source, title, altTitle, year, epoch) {
        vm.ensureTmdbPosterPath(title, altTitle, year)
        when (source) {
            HeroImageSource.POSTER -> vm.ensureTmdbHeroImages(title, altTitle, year)
            HeroImageSource.BACKDROP -> vm.ensureTmdbHeroBackdrops(title, altTitle, year)
            HeroImageSource.NONE -> Unit
        }
    }
    val posterState by vm.tmdbHeroImages.collectAsState()
    val backdropState by vm.tmdbHeroBackdrops.collectAsState()
    val posterPathState by vm.tmdbPosterPath.collectAsState()
    val images = when (source) {
        HeroImageSource.POSTER -> posterState?.takeIf { it.key == heroKey }?.paths
        HeroImageSource.BACKDROP -> backdropState?.takeIf { it.key == heroKey }?.paths
        HeroImageSource.NONE -> null
    }
    val urls = remember(images, source, sizes) { heroUrls(images, source, sizes) }
    if (urls.isEmpty()) {
        val fixedPath = if (tmdbActive) posterPathState?.takeIf { it.key == heroKey }?.path else ""
        val resolving = (source != HeroImageSource.NONE && images == null) || fixedPath == null
        var waitExpired by remember(title, year, epoch) { mutableStateOf(false) }
        LaunchedEffect(title, year, epoch, resolving) {
            waitExpired = false
            if (resolving) {
                delay(HERO_TMDB_LOADING_TIMEOUT_MS)
                waitExpired = true
            }
        }
        val fixedUrl = fixedPath?.takeIf { it.isNotEmpty() }?.let { tmdbUrlOf(it, sizes.poster) }
        LaunchedEffect(fixedUrl, picture) {
            val url = fixedUrl ?: picture
            if (!url.isNullOrEmpty()) onBackdropPic(url)
        }
        if (resolving && !waitExpired) {
            DetailHeroPosterLoading(modifier)
            return
        }
        // 兜底图：TMDB 海报优先、源图其次；都加载失败只留深色渐变，不出现蓝底大字占位
        DetailHeroFallbackImage(
            urls = listOfNotNull(fixedUrl, picture?.takeIf { it.isNotEmpty() }),
            title = title,
            onImage = onImage,
            modifier = modifier,
        )
        return
    }
    // 轮播图集：TMDB backdrops 最多 8 张；只有一张时把源图补进来凑轮播，
    // 仍只有一张就退化为单图、无指示点（与原来一致）
    val carouselUrls = remember(urls, picture) {
        val base = urls.distinct().take(HERO_MAX_CAROUSEL_IMAGES)
        if (base.size > 1) {
            base
        } else {
            (base + listOfNotNull(picture?.takeIf { it.isNotEmpty() })).distinct()
        }
    }
    val seedIndex = remember(title, carouselUrls) {
        if (style == TmdbPosterStyle.Random && carouselUrls.isNotEmpty()) {
            Random.nextInt(carouselUrls.size)
        } else {
            0
        }
    }
    if (carouselUrls.size <= 1) {
        val onlyUrl = carouselUrls.firstOrNull()
        LaunchedEffect(onlyUrl) { onlyUrl?.let(onBackdropPic) }
        DetailHeroFallbackImage(
            urls = listOfNotNull(onlyUrl),
            title = title,
            onImage = onImage,
            modifier = modifier,
        )
        return
    }
    val pagerState = rememberPagerState(initialPage = seedIndex) { carouselUrls.size }
    // 手指滑动后暂停自动轮播，停稳一段时间再继续
    var pauseUntilMs by remember(title) { mutableLongStateOf(0L) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                pauseUntilMs = System.currentTimeMillis() + HERO_ROLL_RESUME_DELAY_MS
            }
        }
    }
    if (!paused) {
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(lifecycleOwner, pagerState, carouselUrls) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(HERO_ROLL_INTERVAL_MS)
                    if (pagerState.isScrollInProgress) continue
                    if (System.currentTimeMillis() < pauseUntilMs) continue
                    val next = (pagerState.settledPage + 1) % carouselUrls.size
                    pagerState.animateScrollToPage(next)
                }
            }
        }
    }
    // 当前图变化：氛围底图与主色种子跟随当前图（信息区在海报外固定槽位，不跳动）
    val context = LocalPlatformContext.current
    LaunchedEffect(pagerState.settledPage, carouselUrls) {
        val current = carouselUrls.getOrNull(pagerState.settledPage) ?: return@LaunchedEffect
        onBackdropPic(current)
        val nextUrl = carouselUrls[(pagerState.settledPage + 1) % carouselUrls.size]
        val request = ImageRequest.Builder(context).data(nextUrl).build()
        SingletonImageLoader.get(context).enqueue(request)
    }
    Box(modifier = modifier) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            DetailHeroFallbackImage(
                urls = listOf(carouselUrls[page]),
                title = title,
                onImage = { image ->
                    if (page == pagerState.settledPage) onImage(image)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // 指示点：右下角小点，当前图拉长高亮；不占信息区位置
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            carouselUrls.forEachIndexed { index, _ ->
                val selected = index == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .height(5.dp)
                        .width(if (selected) 16.dp else 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Color.White.copy(alpha = if (selected) 0.95f else 0.45f),
                        ),
                )
            }
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DetailHeroPosterLoading(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        ContainedLoadingIndicator(Modifier.size(64.dp))
    }
}

private enum class HeroImageSource { NONE, POSTER, BACKDROP }

// 详情页海报优先用 TMDB backdrop 横图铺满上半屏（仿参考图），没有再退回海报/源图
private fun heroImageSource(style: TmdbPosterStyle, wide: Boolean, active: Boolean): HeroImageSource = when {
    !active -> HeroImageSource.NONE
    else -> HeroImageSource.BACKDROP
}

private fun heroUrls(images: List<String>?, source: HeroImageSource, sizes: HeroImageSizes): List<String> =
    images.orEmpty().map {
        tmdbUrlOf(it, if (source == HeroImageSource.BACKDROP) sizes.backdrop else sizes.poster)
    }

/**
 * 详情页海报兜底图：依次试 urls 里的图，全部失败只显示深色渐变，
 * 绝不出现蓝底大字占位；成功时回调图片供氛围色提取。
 */
@Composable
private fun DetailHeroFallbackImage(
    urls: List<String>,
    title: String,
    onImage: (Image) -> Unit,
    modifier: Modifier = Modifier,
) {
    var index by remember(urls) { mutableIntStateOf(0) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF2A2A30), Color(0xFF101014), Color.Black),
                ),
            ),
    ) {
        val url = urls.getOrNull(index)
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                colorFilter = PosterVividFilter,
                onState = { state ->
                    when (state) {
                        is coil3.compose.AsyncImagePainter.State.Success -> onImage(state.result.image)
                        is coil3.compose.AsyncImagePainter.State.Error -> {
                            if (index < urls.lastIndex) index += 1
                        }
                        else -> Unit
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
