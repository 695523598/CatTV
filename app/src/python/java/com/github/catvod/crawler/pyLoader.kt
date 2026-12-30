package com.github.catvod.crawler

import android.os.Build
import android.util.Log

import com.github.catvod.crawler.python.IPyLoader
import com.github.avbox.osc.base.App
import com.github.avbox.osc.util.AppLog
import com.undcover.freedom.pyramid.PythonLoader
import com.undcover.freedom.pyramid.PythonSpider

import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock

class pyLoader : IPyLoader {
    private var pythonLoader: PythonLoader? = null
    // 缓存 key = 站点 key + hash(api + ext),同 key 换 api/ext 不串源(与 PythonLoader 同口径)
    private val spiders: ConcurrentHashMap<String, Spider> = ConcurrentHashMap()
    // 站点 key -> 当前 cacheKey,供 proxyInvoke 按站点 key 找实例
    private val cacheKeyBySite: ConcurrentHashMap<String, String> = ConcurrentHashMap()
    private var lastConfig: String? = null // 记录上次的配置
    private val clearGeneration: AtomicLong = AtomicLong(0)
    // 按 cacheKey 分锁:慢源 init 不堵其他 PY 源;lockInterruptibly 让超时取消能退出排队
    private val creationLocks: ConcurrentHashMap<String, ReentrantLock> = ConcurrentHashMap()

    private fun cacheKey(key: String, cls: String?, ext: String?): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(((cls ?: "") + "\n" + (ext ?: "")).toByteArray(Charsets.UTF_8))
        val hash = digest.joinToString("") { "%02x".format(it) }.take(16)
        return key + "#" + hash
    }

    override fun clear() {
        clearGeneration.incrementAndGet()
        spiders.clear()
        cacheKeyBySite.clear()
        lastConfig = null
        recentPyKey = null
        pythonLoader?.invalidate()
    }

    override fun setConfig(jsonStr: String?) {
        if (!isPythonSupported()) {
            Log.w("PyLoader", "python32 is disabled on Android 16+ 32-bit process.")
            return
        }
        if (jsonStr != null && jsonStr != lastConfig) {
            Log.i("PyLoader", "echo-setConfig 初始化json ")
            getPythonLoader().setConfig(jsonStr)
            lastConfig = jsonStr
        }
    }

    private var recentPyKey: String? = null

    override fun setRecentPyKey(key: String?) {
        recentPyKey = key
    }

    override fun getSpider(key: String, cls: String?, ext: String?): Spider {
        if (!isPythonSupported()) {
            Log.w("PyLoader", "python32 is disabled on Android 16+ 32-bit process.")
            return SpiderNull()
        }
        val cacheKey = cacheKey(key, cls, ext)
        val cached = spiders[cacheKey]
        if (cached != null) {
            Log.i("PyLoader", "echo-getSpider spider缓存: $key")
            cacheKeyBySite[key] = cacheKey
            return cached
        }
        val generation = clearGeneration.get()
        val lock = creationLocks.computeIfAbsent(cacheKey) { ReentrantLock() }
        try {
            lock.lockInterruptibly()
        } catch (e: InterruptedException) {
            // 调用方超时取消,创建可能在其他线程继续并入缓存;本次先返回空
            return SpiderNull()
        }
        val sp: Spider
        try {
            Log.i("PyLoader", "echo-getSpider url: $cls")
            sp = spiders[cacheKey] ?: getPythonLoader().getSpider(key, cls, ext)
        } catch (th: Throwable) {
            AppLog.e("pyLoader", th)
            return SpiderNull()
        } finally {
            lock.unlock()
        }
        if (sp is SpiderNull) return sp
        if (generation != clearGeneration.get()) return SpiderNull()
        Log.i("PyLoader", "echo-getSpider 加载spider: $key")
        val result = spiders.putIfAbsent(cacheKey, sp) ?: sp
        cacheKeyBySite[key] = cacheKey
        return result
    }

    override fun proxyInvoke(params: Map<String, String>?): Array<Any?>? {
        return proxyInvoke(params, recentPyKey)
    }

    override fun proxyInvoke(params: Map<String, String>?, key: String?): Array<Any?>? {
        if (!isPythonSupported()) return null
        if (key == null || key.isEmpty()) return null
        AppLog.i("echo-recentPyKey$key")
        try {
            val cacheKey = cacheKeyBySite[key]
                ?: spiders.keys.firstOrNull { it.startsWith(key + "#") }
            val spider = cacheKey?.let { spiders[it] }
            if (spider !is PythonSpider) return null
            return SpiderReaper.track(spider) { spider.proxyLocal(params) }
        } catch (th: Throwable) {
            AppLog.i("echo-proxyInvoke_Throwable:---" + th.message)
            AppLog.e("pyLoader", th)
        }
        return null
    }

    private fun getPythonLoader(): PythonLoader {
        val cached = pythonLoader
        if (cached != null) return cached
        val app = requireNotNull(App.getInstance()) { "app instance not ready" }
        val created = PythonLoader.getInstance().setApplication(app)
        pythonLoader = created
        return created
    }

    private fun isPythonSupported(): Boolean {
        if (Build.VERSION.SDK_INT < 36) return true
        if (Build.VERSION.SDK_INT < 23) return true
        return android.os.Process.is64Bit()
    }
}
