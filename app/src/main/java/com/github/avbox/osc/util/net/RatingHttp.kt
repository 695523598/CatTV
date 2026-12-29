package com.github.avbox.osc.util.net

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.dnsoverhttps.DnsOverHttps
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 评分专用网络层（TMDB / MDBList / 豆瓣）。
 *
 * 朋友不开 VPN 评分标不显示，多半是本地 DNS 把 api.tmdb.org /
 * api.mdblist.com 解析到错误地址（污染）或直接解析失败，连接一直超时。
 * 这里对评分域名用国内 DoH（阿里 dns.alidns.com、腾讯 doh.pub）优先解析，
 * 再把系统 DNS 结果合并在后面：DoH 拿到的是真实地址排前面，系统结果兜底，
 * 任一路通就能连。DoH 本身不可用时自动回退系统 DNS，不比原来差。
 *
 * 只换解析方式，不关证书校验：TLS 仍按域名校验（SNI/证书都走原域名），
 * 不硬编码目标 IP。超时放宽到 15 秒，失败自动重试 1 次，并支持域名兜底
 * （如 api.tmdb.org 失败再试 api.themoviedb.org）。全程异步，不阻塞界面。
 */
object RatingHttp {

    private const val TIMEOUT_MS = 15_000L
    private const val RETRY_DELAY_MS = 600L

    /** 需要 DoH 优先解析的评分相关域名（其余域名走系统 DNS）。 */
    private val RATING_HOSTS = setOf(
        "api.tmdb.org",
        "api.themoviedb.org",
        "images.tmdb.org",
        "image.tmdb.org",
        "api.mdblist.com",
        "movie.douban.com",
    )

    fun isRatingHost(hostname: String): Boolean = hostname.lowercase() in RATING_HOSTS

    @Volatile
    private var client: OkHttpClient? = null

    /**
     * 评分专用 OkHttp：派生自默认客户端（保留代理选择器等设置），
     * 换上容错 DNS、15 秒超时，并恢复系统默认证书校验
     * （默认客户端是信任所有证书，评分请求不沿用那个）。
     */
    fun client(): OkHttpClient {
        client?.let { return it }
        synchronized(this) {
            client?.let { return it }
            val base = HttpClients.defaultClient
            val builder = if (base != null) base.newBuilder() else OkHttpClient.Builder()
            builder.dns(RatingDns)
            builder.connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            builder.readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            builder.writeTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
            builder.retryOnConnectionFailure(true)
            try {
                val trustManager = defaultTrustManager()
                val sslContext = SSLContext.getInstance("TLS")
                sslContext.init(null, arrayOf(trustManager), null)
                builder.sslSocketFactory(sslContext.socketFactory, trustManager)
                builder.hostnameVerifier(HttpsURLConnection.getDefaultHostnameVerifier())
            } catch (e: Exception) {
                AppLog.e("RatingHttp", e)
            }
            val built = builder.build()
            client = built
            return built
        }
    }

    private fun defaultTrustManager(): X509TrustManager {
        val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        factory.init(null as KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    /**
     * GET 请求，返回原始响应。网络异常时先重试 1 次，
     * 还失败且给了 fallbackUrl（域名兜底）就换域名再试。
     * HTTP 错误码不重试、原样返回给调用方处理。
     */
    suspend fun getRaw(
        url: String,
        fallbackUrl: String? = null,
        init: HttpRequest.() -> Unit = {},
    ): HttpRawResponse {
        val urls = listOfNotNull(url, fallbackUrl?.takeIf { it != url })
        var lastError: Exception? = null
        for ((index, candidate) in urls.withIndex()) {
            try {
                return executeWithRetry(HttpRequest(candidate).apply(init).build())
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                lastError = e
                if (index < urls.lastIndex) {
                    AppLog.i("echo-rating http fallback from=$candidate msg=${e.message}")
                }
            }
        }
        throw lastError ?: IOException("rating http failed")
    }

    suspend fun get(
        url: String,
        fallbackUrl: String? = null,
        init: HttpRequest.() -> Unit = {},
    ): String = String(getRaw(url, fallbackUrl, init).body, Charsets.UTF_8)

    private suspend fun executeWithRetry(request: Request): HttpRawResponse {
        var lastError: IOException? = null
        repeat(2) { attempt ->
            try {
                return execute(request)
            } catch (e: IOException) {
                lastError = e
                if (attempt == 0) delay(RETRY_DELAY_MS)
            }
        }
        throw lastError ?: IOException("rating http failed")
    }

    private suspend fun execute(request: Request): HttpRawResponse = withContext(Dispatchers.IO) {
        val call = client().newCall(request)
        val response = suspendCancellableCoroutine<Response> { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    cont.resume(response)
                }
            })
        }
        response.use { HttpRawResponse(it.body.bytes(), it.headers, it.code) }
    }
}

/**
 * 容错 DNS：评分域名先用国内 DoH 解析（阿里、腾讯各一份，任一成功即可），
 * 结果排前面，再合并系统 DNS 结果去重；DoH 全失败就只用系统 DNS。
 * 非评分域名直接走系统 DNS，不影响源站/播放等其他请求。
 * 解析结果缓存 10 分钟，避免每次请求都查 DoH。
 */
object RatingDns : Dns {

    private const val CACHE_TTL_MS = 10 * 60 * 1000L

    private data class Entry(val addresses: List<InetAddress>, val at: Long)

    private val cache = ConcurrentHashMap<String, Entry>()

    @Volatile
    private var dohResolvers: List<DnsOverHttps>? = null

    @Throws(UnknownHostException::class)
    override fun lookup(hostname: String): List<InetAddress> {
        if (!RatingHttp.isRatingHost(hostname)) return Dns.SYSTEM.lookup(hostname)
        cache[hostname]?.takeIf { System.currentTimeMillis() - it.at < CACHE_TTL_MS }
            ?.let { return it.addresses }
        val merged = LinkedHashSet<InetAddress>()
        // DoH 优先：绕开本地 DNS 污染拿到的错误地址
        for (resolver in resolvers()) {
            try {
                merged.addAll(resolver.lookup(hostname))
                if (merged.isNotEmpty()) break
            } catch (e: Exception) {
                AppLog.i("echo-rating doh fail host=$hostname msg=${e.message}")
            }
        }
        // 系统 DNS 合并兜底（DoH 不可用时至少和原来一样）
        try {
            merged.addAll(Dns.SYSTEM.lookup(hostname))
        } catch (e: Exception) {
            if (merged.isEmpty()) throw UnknownHostException(hostname)
        }
        if (merged.isEmpty()) throw UnknownHostException(hostname)
        val result = merged.toList()
        cache[hostname] = Entry(result, System.currentTimeMillis())
        return result
    }

    private fun resolvers(): List<DnsOverHttps> {
        dohResolvers?.let { return it }
        synchronized(this) {
            dohResolvers?.let { return it }
            // DoH 客户端自己用系统 DNS + bootstrap IP 连 DoH 服务器，
            // 这样本地 DNS 连 dns.alidns.com 都解析不了时也能连上
            val dohClient = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
            val built = listOf(
                doh(dohClient, "https://dns.alidns.com/dns-query", "223.5.5.5", "223.6.6.6"),
                doh(dohClient, "https://doh.pub/dns-query", "1.12.12.12", "120.53.53.53"),
            )
            dohResolvers = built
            return built
        }
    }

    private fun doh(client: OkHttpClient, url: String, vararg bootstrapIps: String): DnsOverHttps =
        DnsOverHttps.Builder()
            .client(client)
            .url(url.toHttpUrl())
            .bootstrapDnsHosts(bootstrapIps.map { InetAddress.getByName(it) })
            .build()
}
