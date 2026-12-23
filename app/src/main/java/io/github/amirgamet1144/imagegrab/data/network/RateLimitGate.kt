package io.github.amirgamet1144.imagegrab.data.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

sealed interface RateLimitState {
    data object Normal : RateLimitState
    data class Cooling(val host: String, val untilMs: Long, val strike: Int) : RateLimitState
    data class GaveUp(val host: String, val untilMs: Long) : RateLimitState
}

/** مکث مشترک برای همه‌ی workerهایی که به یک دامنه درخواست می‌دهند. */
object RateLimitGate {
    const val GIVE_UP_MESSAGE = "HTTP 429: سایت دانلود را محدود کرده؛ بعداً دوباره امتحان کنید"

    private const val MAX_STRIKES = 4
    private const val MAX_WAIT_MS = 10 * 60_000L

    private class HostState(var until: Long = 0L, var strikes: Int = 0)

    private val hosts = HashMap<String, HostState>()
    private val _state = MutableStateFlow<RateLimitState>(RateLimitState.Normal)
    val state = _state.asStateFlow()

    private fun hostOf(url: String) = url.toHttpUrlOrNull()?.host ?: url

    private fun exhausted(s: HostState) = s.strikes >= MAX_STRIKES || s.until - System.currentTimeMillis() > MAX_WAIT_MS

    @Synchronized
    fun isExhausted(url: String): Boolean {
        val s = hosts[hostOf(url)] ?: return false
        return exhausted(s) && System.currentTimeMillis() < s.until
    }

    /** تا پایان مکث صبر می‌کند. false یعنی فعلاً درخواست نده. */
    suspend fun awaitTurn(url: String): Boolean {
        val host = hostOf(url)
        while (true) {
            if (isExhausted(url)) return false
            val wait = synchronized(this) { (hosts[host]?.until ?: 0L) - System.currentTimeMillis() }
            if (wait <= 0L) return true
            delay(wait.coerceAtMost(1_000L))
        }
    }

    @Synchronized
    fun onLimited(url: String, info: RateLimitInfo) {
        val host = hostOf(url)
        val s = hosts.getOrPut(host) { HostState() }
        val now = System.currentTimeMillis()
        // چند 429 همزمان فقط یک strike حساب می‌شود
        if (now >= s.until) s.strikes++
        val backoff = if (info.isCloudflare1015) 60_000L else 2_000L shl (s.strikes - 1).coerceIn(0, 4)
        val wait = maxOf(info.retryAfterMs ?: backoff, 2_000L)
        s.until = maxOf(s.until, now + wait)
        _state.value = if (exhausted(s)) RateLimitState.GaveUp(host, s.until)
        else RateLimitState.Cooling(host, s.until, s.strikes)
    }

    @Synchronized
    fun onSuccess(url: String) {
        val host = hostOf(url)
        val s = hosts[host] ?: return
        if (System.currentTimeMillis() < s.until) return
        hosts.remove(host)
        recomputeStateLocked()
    }

    @Synchronized
    fun clearAll(reason: String = "network_changed"): Int {
        val count = hosts.size
        hosts.clear()
        _state.value = RateLimitState.Normal
        return count
    }

    @Synchronized
    fun clearForHost(urlOrHost: String, reason: String = "manual_retry"): Boolean {
        val normalizedTarget = hostOf(urlOrHost).trim().lowercase().removePrefix("www.")
        if (normalizedTarget.isBlank()) return false
        val toRemove = hosts.keys.filter { rawKey ->
            val key = rawKey.trim().lowercase().removePrefix("www.")
            key == normalizedTarget ||
                key.endsWith(".$normalizedTarget") ||
                normalizedTarget.endsWith(".$key")
        }
        if (toRemove.isEmpty()) return false
        toRemove.forEach { hosts.remove(it) }
        recomputeStateLocked()
        return true
    }

    private fun recomputeStateLocked() {
        val now = System.currentTimeMillis()
        hosts.entries.removeAll { it.value.until <= now }
        if (hosts.isEmpty()) {
            _state.value = RateLimitState.Normal
            return
        }
        val gaveUpEntry = hosts.entries
            .filter { exhausted(it.value) }
            .maxByOrNull { it.value.until }
        if (gaveUpEntry != null) {
            _state.value = RateLimitState.GaveUp(gaveUpEntry.key, gaveUpEntry.value.until)
            return
        }
        val coolingEntry = hosts.entries.maxByOrNull { it.value.until }
        _state.value = if (coolingEntry != null) {
            RateLimitState.Cooling(coolingEntry.key, coolingEntry.value.until, coolingEntry.value.strikes)
        } else {
            RateLimitState.Normal
        }
    }
}
