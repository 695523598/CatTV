package com.github.avbox.osc.util

import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.github.avbox.osc.util.net.RatingDns
import com.github.avbox.osc.util.net.RatingHttp
import com.google.gson.Gson
import java.io.IOException
import java.net.InetAddress
import com.google.gson.JsonObject
import java.io.File
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import okhttp3.Cache
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient

object VodImages {

    @Volatile
    @JvmStatic
    var dnsProvider: (() -> Dns?)? = null

    private const val PIC_HTTP_CACHE_MB = 250L
    private const val DOUBAN_SMALL_POSTER = "/s_ratio_poster/"
    private const val DOUBAN_LARGE_POSTER = "/l_ratio_poster/"
    @Volatile
    private var picCacheDir: File? = null

    fun init() {
        SingletonImageLoader.setSafe { appContext ->
            ImageLoader.Builder(appContext)
                .components {
                    add(com.github.avbox.osc.util.CoilBridge.okhttpFetcher { picClient() })
                }
                .crossfade(true)
                .build()
        }
    }

    private fun picCache(): File? {
        picCacheDir?.let { return it }
        val dir = File(requireNotNull(AppContextHolder.context()) { "app context not initialized" }.cacheDir, "pic_http_cache")
        picCacheDir = dir
        return dir
    }

    private fun picClient(): OkHttpClient = OkHttpClient.Builder()
        // TMDB 图片域名走容错 DNS（DoH 优先），其余图片保持原解析方式
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                if (RatingHttp.isRatingHost(hostname)) RatingDns.lookup(hostname)
                else (dnsProvider?.invoke() ?: Dns.SYSTEM).lookup(hostname)
        })
        .addInterceptor(tmdbImageFallbackInterceptor)
        .cache(picCache()?.let { Cache(it, PIC_HTTP_CACHE_MB * 1024L * 1024L) })
        .addInterceptor(picHeaderInterceptor)
        .addNetworkInterceptor(picForceCacheInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    // TMDB 图片域名兜底：images.tmdb.org 连不上自动换 image.tmdb.org（反之亦然）
    private val tmdbImageFallbackInterceptor = Interceptor { chain ->
        val request = chain.request()
        try {
            chain.proceed(request)
        } catch (e: IOException) {
            val swapped = when (request.url.host) {
                "images.tmdb.org" -> "image.tmdb.org"
                "image.tmdb.org" -> "images.tmdb.org"
                else -> throw e
            }
            val retry = request.newBuilder()
                .url(request.url.newBuilder().host(swapped).build())
                .build()
            chain.proceed(retry)
        }
    }

    private val picForceCacheInterceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        val cc = response.header("Cache-Control")
        if (cc != null && (cc.contains("no-store") || cc.contains("no-cache") || cc.contains("max-age=0"))) {
            response.newBuilder()
                .removeHeader("Cache-Control")
                .removeHeader("Pragma")
                .header("Cache-Control", "public, max-age=604800")
                .build()
        } else {
            response
        }
    }

    private val picHeaderInterceptor = Interceptor { chain ->
        val request = chain.request()
        val parsed = parseVodPicUrl(request.url.toString())
        if (parsed == null) {
            chain.proceed(request)
        } else {
            val (url, headers) = parsed
            val newRequest = request.newBuilder().url(url).apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            chain.proceed(newRequest)
        }
    }

    private fun parseVodPicUrl(raw: String): Pair<String, Map<String, String>>? {
        if (raw.startsWith("data:") || !raw.contains('@')) return null

        fun grab(key: String): String? =
            if (raw.contains("$key=")) raw.split("$key=")[1].split("@")[0] else null

        val url = raw.split("@")[0]
        if (url.isEmpty()) return null

        val headers = LinkedHashMap<String, String>()
        fun put(k: String, v: String?) {
            if (!v.isNullOrEmpty()) headers[k] = v
        }
        grab("@Headers")?.let { json ->
            try {
                val decoded = URLDecoder.decode(json, "UTF-8")
                val obj = Gson().fromJson(decoded, JsonObject::class.java)
                for (key in obj.keySet()) put(key, obj.get(key).asString)
            } catch (ignored: Throwable) {
                AppLog.d("VodImages", "pic url @Headers decode failed, skip extra headers")
            }
        }
        put("Cookie", grab("@Cookie"))
        put("User-Agent", grab("@User-Agent"))
        put("Referer", grab("@Referer"))
        return url to headers
    }

    fun largePosterUrl(raw: String?): String? {
        if (raw.isNullOrEmpty() || raw.startsWith("data:")) return raw
        val url = raw.split("@")[0]
        if (!url.contains(DOUBAN_SMALL_POSTER)) return raw
        return url.replace(DOUBAN_SMALL_POSTER, DOUBAN_LARGE_POSTER) + raw.substring(url.length)
    }
}
