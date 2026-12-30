package com.github.avbox.osc.player

import org.json.JSONArray
import org.json.JSONObject

/**
 * playerContent 返回的片头/片尾跳过段：
 * {"skips":[{"type":"opening","start":0,"end":90000},
 *           {"type":"ending","start":1200000,"end":1260000}]}
 * start/end 单位毫秒。解析全程容错：字段缺失、类型不对、负数、
 * end<=start、未知 type 的条目直接忽略，不影响正常播放。
 */
data class PlaySkipSegment(
    val type: String,
    val startMs: Long,
    val endMs: Long,
) {
    val isOpening: Boolean get() = type == TYPE_OPENING

    companion object {
        const val TYPE_OPENING = "opening"
        const val TYPE_ENDING = "ending"
    }
}

object PlaySkips {

    private const val MAX_SEGMENTS = 20

    fun parse(info: JSONObject?): List<PlaySkipSegment> {
        val array = info?.optJSONArray("skips") ?: return emptyList()
        return parseArray(array)
    }

    private fun parseArray(array: JSONArray): List<PlaySkipSegment> {
        val result = mutableListOf<PlaySkipSegment>()
        for (i in 0 until array.length()) {
            if (result.size >= MAX_SEGMENTS) break
            val obj = array.optJSONObject(i) ?: continue
            val type = obj.optString("type", "").trim().lowercase()
            if (type != PlaySkipSegment.TYPE_OPENING && type != PlaySkipSegment.TYPE_ENDING) continue
            val start = optMillis(obj, "start") ?: continue
            val end = optMillis(obj, "end") ?: continue
            if (start < 0L || end <= start) continue
            val segment = PlaySkipSegment(type, start, end)
            if (segment !in result) result.add(segment)
        }
        return result.sortedBy { it.startMs }
    }

    /** 接受数字或数字字符串，其余类型一律视为无效。 */
    private fun optMillis(obj: JSONObject, key: String): Long? {
        return when (val value = obj.opt(key)) {
            is Number -> value.toLong()
            is String -> value.trim().toLongOrNull()
                ?: value.trim().toDoubleOrNull()?.toLong()
            else -> null
        }
    }
}

/**
 * 当前一集的跳过段状态。每段每集只处理一次：
 * 倒计时胶囊弹出后，无论最终跳过、用户点取消、还是拖出区间，
 * 都记入 done，用户手动拖回片头/片尾区间不会再弹胶囊、不会被跳走。
 * 切集、换源、重新 playerContent 时由 setSegments 整体重置。
 */
class PlaySkipState {

    private var segments: List<PlaySkipSegment> = emptyList()
    private val done = mutableSetOf<Int>()

    fun setSegments(next: List<PlaySkipSegment>) {
        segments = next
        done.clear()
    }

    fun clear() = setSegments(emptyList())

    fun isEmpty(): Boolean = segments.isEmpty()

    /**
     * 进度进入某段区间 [start, end) 且该段本集还没处理过时返回该段
     * （只看不标记，倒计时结束/取消/拖出时再 markDone）；否则返回 null。
     */
    fun peekAt(positionMs: Long): PlaySkipSegment? {
        if (positionMs < 0L) return null
        for ((index, segment) in segments.withIndex()) {
            if (index in done) continue
            if (positionMs >= segment.startMs && positionMs < segment.endMs) {
                return segment
            }
        }
        return null
    }

    /** 该段本集已处理（跳过/取消/拖出），不再弹胶囊。 */
    fun markDone(segment: PlaySkipSegment) {
        val index = segments.indexOf(segment)
        if (index >= 0) done.add(index)
    }
}
