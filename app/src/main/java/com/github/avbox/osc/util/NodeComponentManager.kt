package com.github.avbox.osc.util

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Node.js 组件自主安装：用户点下载才装，不塞进 APK。
 * 预置包为 nodejs-mobile 社区版 v18.20.4 官方 Release（MIT 许可），
 * 实测 zip 57,287,354 字节，sha256 见 [PRESET_SHA256]，内含
 * bin/arm64-v8a/libnode.so（62,475,584 字节）。
 * 也支持用户粘贴自定义组件包 URL（zip 内含 libnode.so 即可）。
 * 安装位置 filesDir/components/node/libnode.so，可卸载删除。
 * 注意：装好只是组件文件就位；真正跑猫源 JS 还需要 JNI 桥
 * （node::Start 的 native 桥接代码），当前版本尚未接入，不要假装能跑。
 */
object NodeComponentManager {

    const val PRESET_VERSION = "18.20.4"
    const val PRESET_URL =
        "https://github.com/nodejs-mobile/nodejs-mobile/releases/download/" +
            "v18.20.4/nodejs-mobile-v18.20.4-android.zip"
    const val PRESET_SHA256 =
        "bd7321eaa1a7602fbe0bb87302df2d79d87835cf4363fbdd17c350dbb485c2af"
    const val PRESET_ZIP_BYTES = 57_287_354L

    data class InstalledInfo(val version: String, val sizeBytes: Long, val source: String)

    sealed interface Progress {
        data class Downloading(val done: Long, val total: Long) : Progress
        data object Verifying : Progress
        data object Extracting : Progress
        data class Done(val info: InstalledInfo) : Progress
        data class Failed(val message: String) : Progress
    }

    private fun nodeDir(context: Context) = File(context.filesDir, "components/node")
    private fun libFile(context: Context) = File(nodeDir(context), "libnode.so")
    private fun metaFile(context: Context) = File(nodeDir(context), "meta.txt")
    private fun partFile(context: Context) = File(nodeDir(context), "package.zip.part")
    private fun zipFile(context: Context) = File(nodeDir(context), "package.zip")

    fun installedInfo(context: Context): InstalledInfo? {
        val lib = libFile(context)
        if (!lib.isFile || lib.length() <= 0L) return null
        var version = PRESET_VERSION
        var source = PRESET_URL
        runCatching {
            metaFile(context).readLines().forEach { line ->
                when {
                    line.startsWith("version=") -> version = line.removePrefix("version=")
                    line.startsWith("source=") -> source = line.removePrefix("source=")
                }
            }
        }
        return InstalledInfo(version, lib.length(), source)
    }

    fun uninstall(context: Context) {
        nodeDir(context).deleteRecursively()
    }

    /**
     * 下载并安装。customUrl 为空用预置包并校验 sha256；
     * 自定义包不校验 hash（无可信基准），只校验 zip 内确有 libnode.so 且为 ELF。
     * 断点续传：.part 文件存在时带 Range 头续下；服务器不支持 Range 则从头下。
     * 失败保留 .part，再次点安装即重试续传。
     */
    fun install(
        context: Context,
        customUrl: String?,
        onProgress: (Progress) -> Unit,
    ) {
        try {
            val url = customUrl?.trim()?.takeIf { it.isNotEmpty() } ?: PRESET_URL
            val isPreset = url == PRESET_URL
            nodeDir(context).mkdirs()
            download(context, url, onProgress)
            onProgress(Progress.Verifying)
            if (isPreset) {
                val actual = sha256(zipFile(context))
                if (!actual.equals(PRESET_SHA256, ignoreCase = true)) {
                    zipFile(context).delete()
                    throw IllegalStateException("校验失败，文件可能损坏或被篡改，请重新下载")
                }
            }
            onProgress(Progress.Extracting)
            extractLibNode(context)
            val version = if (isPreset) PRESET_VERSION else "自定义包"
            metaFile(context).writeText("version=$version\nsource=$url\n")
            zipFile(context).delete()
            val info = installedInfo(context)
                ?: throw IllegalStateException("安装后未找到 libnode.so")
            onProgress(Progress.Done(info))
        } catch (e: Exception) {
            onProgress(Progress.Failed(e.message ?: "安装失败"))
        }
    }

    private fun download(context: Context, url: String, onProgress: (Progress) -> Unit) {
        val part = partFile(context)
        var existing = if (part.isFile) part.length() else 0L
        var conn = open(url, existing)
        if (existing > 0 && conn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
            // 服务器不支持断点，丢弃已下部分从头来
            conn.disconnect()
            part.delete()
            existing = 0L
            conn = open(url, 0L)
        }
        if (conn.responseCode !in 200..299) {
            val code = conn.responseCode
            conn.disconnect()
            throw IllegalStateException("下载失败（HTTP $code）")
        }
        val total = if (conn.contentLengthLong > 0) existing + conn.contentLengthLong else -1L
        conn.inputStream.use { input ->
            FileOutputStream(part, existing > 0).use { output ->
                val buffer = ByteArray(128 * 1024)
                var done = existing
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    done += read
                    onProgress(Progress.Downloading(done, total))
                }
            }
        }
        conn.disconnect()
        if (total > 0 && part.length() < total) {
            throw IllegalStateException("下载中断，再点一次安装可续传")
        }
        val zip = zipFile(context)
        zip.delete()
        if (!part.renameTo(zip)) {
            part.copyTo(zip, overwrite = true)
            part.delete()
        }
    }

    private fun open(url: String, rangeStart: Long): HttpURLConnection {
        var current = url
        repeat(6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "CatTV-ComponentInstaller")
                if (rangeStart > 0) setRequestProperty("Range", "bytes=$rangeStart-")
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrEmpty()) throw IllegalStateException("下载地址跳转异常")
                current = URL(URL(current), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("下载地址跳转次数过多")
    }

    /** 只解压当前 ABI 的 libnode.so，防 zip 路径穿越，其余文件不落盘。 */
    private fun extractLibNode(context: Context) {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val preferred = "bin/$abi/libnode.so"
        var fallback: ByteArray? = null
        var extracted = false
        ZipInputStream(FileInputStream(zipFile(context))).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                if (!entry.isDirectory && name.endsWith("libnode.so") && !name.contains("..")) {
                    val bytes = zip.readBytes()
                    if (name == preferred || name.endsWith("/$abi/libnode.so")) {
                        writeLib(context, bytes)
                        extracted = true
                        break
                    } else if (fallback == null) {
                        fallback = bytes
                    }
                }
                entry = zip.nextEntry
            }
        }
        if (!extracted) {
            val bytes = fallback
                ?: throw IllegalStateException("组件包里没有 libnode.so，不是 Node 组件包")
            writeLib(context, bytes)
        }
    }

    private fun writeLib(context: Context, bytes: ByteArray) {
        // ELF 魔数校验，避免把任意文件当组件装上
        if (bytes.size < 4 || bytes[0] != 0x7F.toByte() ||
            bytes[1] != 'E'.code.toByte() || bytes[2] != 'L'.code.toByte() ||
            bytes[3] != 'F'.code.toByte()
        ) {
            throw IllegalStateException("libnode.so 校验失败，不是有效的原生库")
        }
        libFile(context).writeBytes(bytes)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
