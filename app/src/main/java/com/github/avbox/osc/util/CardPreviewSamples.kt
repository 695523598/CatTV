package com.github.avbox.osc.util

import com.github.avbox.osc.bean.Movie
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 卡片样式预览用的真实海报样本池。
 *
 * 首页加载出分区数据后把影片（片名/年份/封面/评分角标）发布到这里，
 * 「首页与展示 → 卡片预览 → 选择视图」直接拿来渲染各样式的横滑预览排，
 * 这样预览就是用户当前源的真实海报，而不是渐变占位。
 * 只存展示需要的字段副本，不持有源站的完整对象；进程重启后为空，
 * 设置页会再走 TMDB 热门片兜底。
 */
object CardPreviewSamples {

    private const val MAX_SAMPLES = 12

    private val mutableFlow = MutableStateFlow<List<Movie.Video>>(emptyList())
    val flow: StateFlow<List<Movie.Video>> = mutableFlow.asStateFlow()

    /** 首页数据更新时调用；没封面或没片名的不要，重复片名去重。 */
    fun publish(videos: List<Movie.Video>) {
        val samples = videos
            .filter { !it.name.isNullOrBlank() && !it.pic.isNullOrBlank() }
            .distinctBy { it.name?.trim().orEmpty() }
            .take(MAX_SAMPLES)
            .map { video ->
                Movie.Video().apply {
                    name = video.name
                    pic = video.pic
                    year = video.year
                    note = video.note
                    area = video.area
                    type = video.type
                    en = video.en
                }
            }
        if (samples.isNotEmpty() && samples.map { it.name } != mutableFlow.value.map { it.name }) {
            mutableFlow.value = samples
        }
    }
}
