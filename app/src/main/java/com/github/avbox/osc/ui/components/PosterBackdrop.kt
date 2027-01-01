package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.Image
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter

private const val BackdropScale = 1.3f

// 氛围底图只留一点海报色气：强模糊 + 降饱和 + 较厚的 surface 蒙层，
// 避免海报的米黄/灰褐整片糊到信息区显得脏；蒙层走主题 surface，
// 深浅色与自定义主题下都干净，文字对比度也够。
private val BackdropBlurRadius = 48.dp

private const val BackdropSaturation = 0.58f

private val BackdropScrimStops = arrayOf(
    0f to 0.24f,
    0.45f to 0.54f,
    0.75f to 0.82f,
    1f to 0.95f,
)

@Composable
internal fun PosterBackdrop(
    pic: String?,
    modifier: Modifier = Modifier,
    onImage: ((Image) -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (!pic.isNullOrEmpty()) {
            AsyncImage(
                model = pic,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = { state ->
                    if (state is AsyncImagePainter.State.Success) onImage?.invoke(state.result.image)
                },
                colorFilter = ColorFilter.colorMatrix(
                    ColorMatrix().apply { setToSaturation(BackdropSaturation) },
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = BackdropScale
                        scaleY = BackdropScale
                    }
                    .blur(BackdropBlurRadius),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        *BackdropScrimStops
                            .map { (position, alpha) ->
                                position to MaterialTheme.colorScheme.surface.copy(alpha = alpha)
                            }
                            .toTypedArray(),
                    ),
                ),
        )
    }
}
