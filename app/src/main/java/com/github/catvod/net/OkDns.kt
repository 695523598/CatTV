package com.github.catvod.net

import com.github.avbox.osc.util.RegexUtils

import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

import okhttp3.Dns

class OkDns : Dns {

    private val hosts = ConcurrentHashMap<String, String>()

    fun addAll(hosts: List<String>?) {
        if (hosts == null) return
        for (host in hosts) {
            if (host == null) continue
            val splits = RegexUtils.getPattern("=").split(host, 2)
            if (splits.size == 2) this.hosts[splits[0].trim { it <= ' ' }] = splits[1].trim { it <= ' ' }
        }
    }

    fun clear() {
        hosts.clear()
    }

    private fun get(hostname: String): String {
        val target = hosts[hostname]
        if (target != null) return target
        for ((k, v) in hosts) {
            if (hostname.contains(k)) return v
        }
        return hostname
    }

    @Throws(UnknownHostException::class)
    override fun lookup(hostname: String): List<InetAddress> {
        val dns = dnsOverHttpsProvider?.invoke() ?: Dns.SYSTEM
        // IPv4 排前面：DoH/系统解析可能把 v6 排最前，用户网络/VPN 的
        // v6 路由不通时 OkHttp 逐个 v6 路由各等满 connectTimeout，
        // 源站分区/蜘蛛源请求会在轮到 v4 前被上层期限截断判失败。
        return ipv4First(dns.lookup(get(hostname)))
    }

    companion object {

        @JvmStatic
        @Volatile
        var dnsOverHttpsProvider: (() -> Dns?)? = null

        /**
         * IPv4 优先排序（全 App 共用：配置拉取/源站/海报/蜘蛛源）。
         * 没有 v4 结果时原样返回，不把能通的纯 v6 站点弄成解析失败；
         * v6 保留在后面作兜底，v4 全挂时 OkHttp 仍会试 v6。
         */
        @JvmStatic
        fun ipv4First(addresses: List<InetAddress>): List<InetAddress> {
            val v4 = addresses.filterIsInstance<Inet4Address>()
            if (v4.isEmpty() || v4.size == addresses.size) return addresses
            return v4 + addresses.filter { it !is Inet4Address }
        }

        /** 只要 IPv4（无 v4 时原样返回，纯 v6 站点不弄坏）。 */
        @JvmStatic
        fun ipv4Only(addresses: List<InetAddress>): List<InetAddress> {
            val v4 = addresses.filterIsInstance<Inet4Address>()
            return if (v4.isEmpty()) addresses else v4
        }
    }
}
