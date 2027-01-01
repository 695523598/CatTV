package com.github.avbox.osc.ui.components

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/**
 * 海报鲜艳滤镜：饱和度 1.27 + 对比度 1.04（上一版 1.22/1.03 已好看，只小提一档）。
 * 只动图片色彩呈现，色彩更通透鲜艳，不过曝、肤色不假、不刺眼；
 * 不改图片本身，氛围色提取仍用原图。
 */
internal val PosterVividFilter: ColorFilter = run {
    val saturation = 1.27f
    val contrast = 1.04f
    val translate = (1f - contrast) / 2f * 255f
    val matrix = ColorMatrix().apply { setToSaturation(saturation) }
    matrix.timesAssign(
        ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    ColorFilter.colorMatrix(matrix)
}
