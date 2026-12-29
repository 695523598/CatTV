package com.github.avbox.osc.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.github.avbox.osc.util.WallpaperState
import java.io.File

/**
 * 当前界面底下有没有壁纸层。MainScreen / 主题设置页提供 true，
 * AppTopBarScaffold 据此把容器色改半透明，让壁纸透出来；
 * 详情页、播放页等独立界面不提供，背景保持原样不打架。
 */
val LocalWallpaperActive = compositionLocalOf { false }

/**
 * 应用壁纸层：垫在页面最底层。
 * 层级：壁纸图（可模糊）→ 主题底色遮罩（暗化，保证文字可读）→ 页面内容，
 * 首页氛围色再以半透明罩在上面（见 AppTopBarScaffold 的容器色处理）。
 * 没设置壁纸时什么都不画。
 */
@Composable
fun AppWallpaper(modifier: Modifier = Modifier) {
    val config by WallpaperState.config.collectAsStateWithLifecycle()
    val path = config.path ?: return
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        AsyncImage(
            model = File(path.substringBefore("?")),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                // 模糊时放大一点，免得边缘透出透明边；低版本系统不支持 blur 就原图显示
                .graphicsLayer {
                    if (config.blurDp > 0) {
                        scaleX = 1.12f
                        scaleY = 1.12f
                    }
                }
                .then(
                    if (config.blurDp > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur(config.blurDp.dp)
                    } else {
                        Modifier
                    },
                ),
        )
        // 暗化遮罩：用主题底色盖，浅色主题盖浅、深色主题盖深，文字对比度都保得住
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    MaterialTheme.colorScheme.surfaceContainer
                        .copy(alpha = config.dimPct / 100f),
                ),
        )
    }
}
