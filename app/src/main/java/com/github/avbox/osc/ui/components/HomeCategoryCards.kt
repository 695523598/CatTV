package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.util.HomeSettings
import kotlin.math.abs

/**
 * 首页「全部分类」卡片样式（设置面板里可选，点选即应用到所有接口）。
 * 卡面海报来自该分类分区列表的前几条；分区还没加载到/没有海报时
 * 用按分类名取色的渐变占位。分类名在卡下（大海报横卡在卡内底部）。
 */

data class CategoryStyleOption(
    val style: HomeSettings.CategoryStyle,
    val name: String,
    val description: String,
)

val CategoryStyleOptions = listOf(
    CategoryStyleOption(
        HomeSettings.CategoryStyle.Auto,
        "自动",
        "保持现在的文字胶囊按钮",
    ),
    CategoryStyleOption(
        HomeSettings.CategoryStyle.SlantGallery,
        "斜影画廊",
        "多张海报斜切拼贴成一张横卡",
    ),
    CategoryStyleOption(
        HomeSettings.CategoryStyle.MidnightLibrary,
        "午夜片库",
        "海报拼贴加底部倒影渐隐",
    ),
    CategoryStyleOption(
        HomeSettings.CategoryStyle.SlantDuo,
        "斜切双封",
        "两张海报斜切分屏",
    ),
    CategoryStyleOption(
        HomeSettings.CategoryStyle.StepAlbum,
        "阶梯画册",
        "海报阶梯错落排列",
    ),
    CategoryStyleOption(
        HomeSettings.CategoryStyle.GlassCapsule,
        "玻璃胶囊",
        "液态玻璃胶囊带小海报，和评分徽章同风",
    ),
    CategoryStyleOption(
        HomeSettings.CategoryStyle.BigPoster,
        "大海报横卡",
        "一张大海报铺满，分类名压在底部",
    ),
    CategoryStyleOption(
        HomeSettings.CategoryStyle.RoundGrid,
        "圆角方格",
        "四张海报圆角四宫格",
    ),
)

private val CategoryCardWidth = 168.dp
private val CategoryCardImageHeight = 96.dp
private val CategoryCardShape = RoundedCornerShape(16.dp)

/** 一张分类卡（卡面 + 分类名）。Auto/GlassCapsule 不是卡片样式，这里按大海报兜底渲染预览。 */
@Composable
fun HomeCategoryCard(
    style: HomeSettings.CategoryStyle,
    name: String,
    videos: List<Movie.Video>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.width(CategoryCardWidth)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(CategoryCardImageHeight)
                .shadow(6.dp, CategoryCardShape, clip = false)
                .clip(CategoryCardShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onClick),
        ) {
            when (style) {
                HomeSettings.CategoryStyle.SlantGallery -> SlantGalleryArt(name, videos)
                HomeSettings.CategoryStyle.MidnightLibrary -> MidnightLibraryArt(name, videos)
                HomeSettings.CategoryStyle.SlantDuo -> SlantDuoArt(name, videos)
                HomeSettings.CategoryStyle.StepAlbum -> StepAlbumArt(name, videos)
                HomeSettings.CategoryStyle.RoundGrid -> RoundGridArt(name, videos)
                else -> BigPosterArt(name, videos)
            }
        }
        if (style != HomeSettings.CategoryStyle.BigPoster) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
            )
        }
    }
}

/** 玻璃胶囊样式：一排液态玻璃胶囊，带圆形小海报 + 分类名。 */
@Composable
fun HomeCategoryGlassCapsule(
    name: String,
    videos: List<Movie.Video>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.30f),
                spotColor = Color.Black.copy(alpha = 0.30f),
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.08f),
                        Color.Black.copy(alpha = 0.16f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.70f),
                        Color.White.copy(alpha = 0.15f),
                    ),
                ),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape),
        ) {
            CategoryPoster(name = name, video = videos.firstOrNull(), index = 0)
        }
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** 斜影画廊：四张海报平行四边形斜切，横向拼贴。 */
@Composable
private fun SlantGalleryArt(name: String, videos: List<Movie.Video>) {
    Box(modifier = Modifier.fillMaxSize()) {
        repeat(4) { index ->
            Box(
                modifier = Modifier
                    .offset(x = (index * 40).dp)
                    .width(58.dp)
                    .fillMaxHeight()
                    .clip(SlantShape),
            ) {
                CategoryPoster(name = name, video = videos.getOrNull(index), index = index)
            }
        }
    }
}

/** 午夜片库：深底，三张海报 + 底部翻转倒影渐隐。 */
@Composable
private fun MidnightLibraryArt(name: String, videos: List<Movie.Video>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF14161F), Color(0xFF05060A)),
                ),
            ),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp),
        ) {
            repeat(3) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp)),
                ) {
                    CategoryPoster(name = name, video = videos.getOrNull(index), index = index)
                }
            }
        }
        // 倒影：同一排海报上下翻转，压暗并渐隐到深底
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .clip(RoundedCornerShape(0.dp)),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .padding(start = 8.dp, end = 8.dp)
                    .graphicsLayer {
                        scaleY = -1f
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        alpha = 0.35f
                    },
            ) {
                repeat(3) { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp)),
                    ) {
                        CategoryPoster(name = name, video = videos.getOrNull(index), index = index)
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF05060A).copy(alpha = 0.25f),
                                Color(0xFF05060A),
                            ),
                        ),
                    ),
            )
        }
    }
}

/** 斜切双封：两张海报沿对角斜线分屏，中间留细缝。 */
@Composable
private fun SlantDuoArt(name: String, videos: List<Movie.Video>) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(DiagonalShape(left = true)),
        ) {
            CategoryPoster(name = name, video = videos.getOrNull(0), index = 0)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(DiagonalShape(left = false)),
        ) {
            CategoryPoster(name = name, video = videos.getOrNull(1), index = 1)
        }
    }
}

/** 阶梯画册：四张海报阶梯错落、轻微倾斜叠放。 */
@Composable
private fun StepAlbumArt(name: String, videos: List<Movie.Video>) {
    val rotations = listOf(-5f, -2f, 2f, 5f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ),
            ),
    ) {
        repeat(4) { index ->
            Box(
                modifier = Modifier
                    .offset(x = (10 + index * 38).dp, y = (18 - index * 4).dp)
                    .width(46.dp)
                    .height(66.dp)
                    .graphicsLayer { rotationZ = rotations[index] }
                    .shadow(4.dp, RoundedCornerShape(8.dp), clip = false)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
            ) {
                CategoryPoster(name = name, video = videos.getOrNull(index), index = index)
            }
        }
    }
}

/** 大海报横卡：一张海报铺满，底部渐变压分类名。 */
@Composable
private fun BigPosterArt(name: String, videos: List<Movie.Video>) {
    Box(modifier = Modifier.fillMaxSize()) {
        CategoryPoster(name = name, video = videos.firstOrNull(), index = 0)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.72f),
                    ),
                ),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
        )
    }
}

/** 圆角方格：四张海报 2x2 圆角拼格。 */
@Composable
private fun RoundGridArt(name: String, videos: List<Movie.Video>) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(6.dp),
    ) {
        repeat(2) { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                repeat(2) { col ->
                    val index = row * 2 + col
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp)),
                    ) {
                        CategoryPoster(name = name, video = videos.getOrNull(index), index = index)
                    }
                }
            }
        }
    }
}

/** 单张海报：有视频用现有 VodPoster 加载，没有就渐变占位 + 分类首字。 */
@Composable
private fun CategoryPoster(name: String, video: Movie.Video?, index: Int) {
    if (video != null && !video.pic.isNullOrBlank()) {
        VodPoster(
            name = video.name,
            pic = video.pic,
            year = video.year,
            sourceKey = video.sourceKey,
            altName = video.en,
            tmdbCacheOnly = true,
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    val base = PlaceholderPalette[abs((name.hashCode() + index * 31)) % PlaceholderPalette.size]
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(base, base.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.45f)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.take(1),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.85f),
        )
    }
}

private val PlaceholderPalette = listOf(
    Color(0xFFEF5350),
    Color(0xFFAB47BC),
    Color(0xFF5C6BC0),
    Color(0xFF29B6F6),
    Color(0xFF26A69A),
    Color(0xFFFFA726),
    Color(0xFFEC407A),
)

/** 平行四边形斜切（斜影画廊用），斜边占宽度比例固定。 */
private object SlantShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val slant = size.width * 0.24f
        val path = Path().apply {
            moveTo(slant, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - slant, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

/** 对角斜切半幅（斜切双封用），左右两半中间留细缝。 */
private class DiagonalShape(private val left: Boolean) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val topX = size.width * 0.62f
        val bottomX = size.width * 0.38f
        val gap = size.width * 0.012f
        val path = Path().apply {
            if (left) {
                moveTo(0f, 0f)
                lineTo(topX - gap, 0f)
                lineTo(bottomX - gap, size.height)
                lineTo(0f, size.height)
            } else {
                moveTo(topX + gap, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(bottomX + gap, size.height)
            }
            close()
        }
        return Outline.Generic(path)
    }
}
