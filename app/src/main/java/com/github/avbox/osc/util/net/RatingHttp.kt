package com.github.avbox.osc.util.net

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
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
import javax.net.ssl.SSLHandshakeException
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
 * 不硬编码目标 IP。超时放宽到 15 秒；连接类失败（DNS/连接超时/被重置/TLS 握手）
 * 先清该域名 DNS 缓存、换另一路 DNS 再试 1 次：直连评分域名 DoH 优先→纯系统 DNS
 * （系统路吃 VPN 的 fake-ip 路由，与浏览器一致）；走用户代理（如 workers.dev）则
 * 纯系统 DNS 优先→DoH 优先（代理域名不在评分域名表里，旧版两路都退化成系统 DNS，
 * 等于没换路；且 DoH 拿到的真实 IP 可能绕过 VPN 直连被重置，所以代理先走系统路）。
 * 读超时不重试（请求可能已到服务端，避免重复烧 MDBList 额度）。并支持域名兜底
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

    /** DNS 策略：DOH_FIRST=国内 DoH 解析排前合并系统结果；SYSTEM_ONLY=纯系统 DNS
     *  （与浏览器一致、吃 VPN 路由，不混入 DoH 真实 IP 免得绕过 VPN）。 */
    enum class DnsStrategy { DOH_FIRST, SYSTEM_ONLY }

    /** 连接失败分类，界面大白话提示用（DNS 解析失败/超时/被重置/TLS/其他）。 */
    enum class FailureKind { DNS, TIMEOUT, RESET, TLS, OTHER }

    fun classify(error: Throwable): FailureKind {
        var e: Throwable? = error
        while (e != null) {
            when (e) {
                is UnknownHostException -> return FailureKind.DNS
                is SocketTimeoutException -> return FailureKind.TIMEOUT
                is ConnectException -> return FailureKind.RESET
                is SSLHandshakeException -> return FailureKind.TLS
                is EOFException -> return FailureKind.RESET
                is SocketException -> {
                    val msg = e.message.orEmpty().lowercase()
                    if ("reset" in msg || "broken pipe" in msg || "closed" in msg) {
                        return FailureKind.RESET
                    }
                }
            }
            e = e.cause
        }
        return FailureKind.OTHER
    }

    private val clients = ConcurrentHashMap<DnsStrategy, OkHttpClient>()
    private val dnsByStrategy = ConcurrentHashMap<DnsStrategy, RatingDns>()

    /**
     * 评分专用 OkHttp：派生自默认客户端（保留代理选择器等设置），
     * 换上容错 DNS、15 秒超时，并恢复系统默认证书校验
     * （默认客户端是信任所有证书，评分请求不沿用那个）。
     */
    fun client(strategy: DnsStrategy = DnsStrategy.DOH_FIRST): OkHttpClient {
        clients[strategy]?.let { return it }
        synchronized(this) {
            clients[strategy]?.let { return it }
            val base = HttpClients.defaultClient
            val builder = if (base != null) base.newBuilder() else OkHttpClient.Builder()
            builder.dns(dnsByStrategy.computeIfAbsent(strategy) { RatingDns(it, dohForAllHosts = true) })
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
            clients[strategy] = built
            return built
        }
    }

    /** 清掉某域名两种策略的 DNS 缓存，连接失败换路重试前调用。 */
    fun invalidateDns(hostname: String) {
        dnsByStrategy.values.forEach { it.invalidate(hostname) }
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
        preferSystemDns: Boolean = false,
        init: HttpRequest.() -> Unit = {},
    ): HttpRawResponse {
        val urls = listOfNotNull(url, fallbackUrl?.takeIf { it != url })
        var lastError: Exception? = null
        for ((index, candidate) in urls.withIndex()) {
            try {
                return executeWithRetry(HttpRequest(candidate).apply(init).build(), preferSystemDns)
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
    ): String = String(getRaw(url, fallbackUrl, init = init).body, Charsets.UTF_8)

    private suspend fun executeWithRetry(request: Request, preferSystemDns: Boolean): HttpRawResponse {
        // 直连评分域名：DoH 优先（绕本地污染），失败换纯系统 DNS（吃 VPN 路由）。
        // 走用户代理：纯系统 DNS 优先（与浏览器一致），失败换 DoH 拿另一组地址再试。
        val first = if (preferSystemDns) DnsStrategy.SYSTEM_ONLY else DnsStrategy.DOH_FIRST
        val second = if (preferSystemDns) DnsStrategy.DOH_FIRST else DnsStrategy.SYSTEM_ONLY
        try {
            return execute(request, first)
        } catch (e: IOException) {
            if (!isAlternateRetryable(e)) throw e
            // 首试连接类失败：多半是这一路 DNS 给的地址不通（污染/被墙/缓存了坏地址）。
            // 清缓存换另一路 DNS 再试一次；请求还没连上服务端，不重复烧额度。
            AppLog.i(
                "echo-rating alternate dns host=${request.url.host} kind=${classify(e)} " +
                    "from=$first to=$second msg=${e.message}",
            )
            invalidateDns(request.url.host)
            delay(RETRY_DELAY_MS)
            return execute(request, second)
        }
    }

    /**
     * 值得换 DNS 顺序重试的失败：DNS 解析失败、连接超时、连接被重置/拒绝、TLS 握手失败。
     * 读超时不重试——请求可能已被服务端处理（如 MDBList 已扣额度），重试会重复烧。
     */
    private fun isAlternateRetryable(e: IOException): Boolean = when (classify(e)) {
        FailureKind.DNS, FailureKind.RESET, FailureKind.TLS -> true
        FailureKind.TIMEOUT ->
            e.message.orEmpty().lowercase().contains("connect")
        FailureKind.OTHER -> false
    }

    private suspend fun execute(request: Request, strategy: DnsStrategy): HttpRawResponse =
        withContext(Dispatchers.IO) {
            val call = client(strategy).newCall(request)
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
class RatingDns(
    private val strategy: RatingHttp.DnsStrategy,
    /** true 时非评分域名（用户代理的 workers.dev 等）也走 DoH 合并解析，
     *  换路重试才能拿到与系统 DNS 不同的一组地址；图片容错旧入口保持只管评分域名。 */
    private val dohForAllHosts: Boolean = false,
) : Dns {

    fun invalidate(hostname: String) {
        cache.remove(hostname.lowercase())
    }

    private data class Entry(val addresses: List<InetAddress>, val at: Long)

    private val cache = ConcurrentHashMap<String, Entry>()


    @Throws(UnknownHostException::class)
    override fun lookup(hostname: String): List<InetAddress> {
        // 纯系统路：与浏览器一致，VPN 的 fake-ip 路由靠系统 DNS，不能混 DoH 真实 IP
        if (strategy == RatingHttp.DnsStrategy.SYSTEM_ONLY) return Dns.SYSTEM.lookup(hostname)
        if (!dohForAllHosts && !RatingHttp.isRatingHost(hostname)) {
            return Dns.SYSTEM.lookup(hostname)
        }
        val host = hostname.lowercase()
        cache[host]?.takeIf { System.currentTimeMillis() - it.at < CACHE_TTL_MS }
            ?.let { return it.addresses }
        val merged = LinkedHashSet<InetAddress>()
        fun addDoh() {
            // DoH：绕开本地 DNS 污染拿到的错误地址（阿里、腾讯任一成功即可）
            for (resolver in resolvers()) {
                try {
                    merged.addAll(resolver.lookup(hostname))
                    if (merged.isNotEmpty()) break
                } catch (e: Exception) {
                    AppLog.i("echo-rating doh fail host=$hostname msg=${e.message}")
                }
            }
        }
        fun addSystem() {
            try {
                merged.addAll(Dns.SYSTEM.lookup(hostname))
            } catch (e: Exception) {
                if (merged.isEmpty()) throw UnknownHostException(hostname)
            }
        }
        // DoH 结果排前、系统结果合并兜底：OkHttp 逐个地址试连
        addDoh(); addSystem()
        if (merged.isEmpty()) throw UnknownHostException(hostname)
        val result = merged.toList()
        cache[host] = Entry(result, System.currentTimeMillis())
        return result
    }

    private fun resolvers(): List<DnsOverHttps> {
        sharedResolvers?.let { return it }
        synchronized(RatingDns::class.java) {
            sharedResolvers?.let { return it }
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
            sharedResolvers = built
            return built
        }
    }

    private fun doh(client: OkHttpClient, url: String, vararg bootstrapIps: String): DnsOverHttps =
        DnsOverHttps.Builder()
            .client(client)
            .url(url.toHttpUrl())
            .bootstrapDnsHosts(bootstrapIps.map { InetAddress.getByName(it) })
            .build()

    companion object : Dns {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L

        @Volatile
        private var sharedResolvers: List<DnsOverHttps>? = null

        // 兼容旧调用 RatingDns.lookup(...)（VodImages 图片容错 DNS）：走 DoH 优先实例
        private val defaultInstance by lazy { RatingDns(RatingHttp.DnsStrategy.DOH_FIRST) }

        @Throws(UnknownHostException::class)
        override fun lookup(hostname: String): List<InetAddress> =
            defaultInstance.lookup(hostname)
    }
}
