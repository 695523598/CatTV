package com.github.avbox.osc.player.danmu

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * 本地弹幕导入：支持 Bilibili 风格 XML（<d p="时间,类型,字号,颜色">文本</d>）
 * 与弹弹play 风格 JSON（{"comments":[{"p":"时间,模式,颜色,uid","m":"文本"}]} 或数组）。
 * 统一转换成 XML 文本，交给现有 DanmuLoadController.check 解析渲染。
 */
object DanmuLocalImport {

    const val MAX_BYTES = 8 * 1024 * 1024

    class ImportException(message: String) : Exception(message)

    /** 读取并转换，返回可直接播放的弹幕 XML；失败抛 ImportException（message 为可展示文案）。 */
    fun readAsXml(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(MAX_BYTES + 1)
            var total = 0
            while (true) {
                val read = input.read(buffer, total, buffer.size - total)
                if (read < 0) break
                total += read
                if (total > MAX_BYTES) throw ImportException("文件超过 8MB")
            }
            buffer.copyOf(total)
        } ?: throw ImportException("打不开这个文件")
        if (bytes.isEmpty()) throw ImportException("文件是空的")
        val text = String(bytes, Charsets.UTF_8).trim().trimStart('﻿')
        return when {
            text.startsWith("<") -> {
                if (!text.contains("<d")) throw ImportException("XML 里没有弹幕")
                text
            }
            text.startsWith("{") || text.startsWith("[") -> jsonToXml(text)
            else -> throw ImportException("只支持 XML 或 JSON 弹幕文件")
        }
    }

    private fun jsonToXml(text: String): String {
        val comments: JSONArray = try {
            if (text.startsWith("[")) {
                JSONArray(text)
            } else {
                val obj = JSONObject(text)
                obj.optJSONArray("comments") ?: obj.optJSONArray("data")
                    ?: throw ImportException("JSON 里没有 comments 弹幕")
            }
        } catch (e: ImportException) {
            throw e
        } catch (e: Throwable) {
            throw ImportException("JSON 解析失败")
        }
        val builder = StringBuilder()
        builder.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?><i>")
        var count = 0
        for (i in 0 until comments.length()) {
            val item = comments.optJSONObject(i) ?: continue
            val content = item.optString("m").ifEmpty { item.optString("text") }
            if (content.isEmpty()) continue
            val p = item.optString("p")
            val param = normalizeParam(p, item)
            builder.append("<d p=\"").append(param).append("\">")
                .append(escapeXml(content)).append("</d>")
            count++
        }
        builder.append("</i>")
        if (count == 0) throw ImportException("JSON 里没有弹幕")
        return builder.toString()
    }

    /**
     * 统一成解析器要的 p 格式：时间(秒),类型,字号,颜色(十进制)。
     * 弹弹play 的 p 是 时间,模式(1滚动/4底部/5顶部),颜色,uid，字号缺省 25。
     * 已是四段且第三段像字号（<=50）时按 Bilibili 格式原样保留。
     */
    private fun normalizeParam(p: String, item: JSONObject): String {
        val parts = p.split(",").map { it.trim() }
        val time = parts.getOrNull(0)?.toFloatOrNull()
            ?: item.optDouble("time", 0.0).toFloat()
        if (parts.size >= 4) {
            val third = parts[2].toFloatOrNull()
            val fourth = parts[3].toLongOrNull()
            if (third != null && third in 1f..60f && fourth != null) {
                return "${time},${parts[1]},${parts[2]},${parts[3]}"
            }
            // 弹弹play：时间,模式,颜色,uid
            val mode = parts[1].toIntOrNull() ?: 1
            val color = parts[2].toLongOrNull() ?: 16777215L
            return "${time},${mode},25,${color}"
        }
        val mode = item.optInt("mode", 1)
        val color = item.optLong("color", 16777215L)
        return "${time},${mode},25,${color}"
    }

    private fun escapeXml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
