package com.example.data.network

import com.example.domain.model.AppPreferences
import kotlinx.coroutines.delay
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object HttpClientProvider {
    @Volatile
    var currentPrefs: AppPreferences = AppPreferences()

    val BROWSER_USER_AGENT: String
        get() = currentPrefs.resolvedUserAgent()

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    val cookieJar: CookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (!currentPrefs.cookiesEnabled || cookies.isEmpty()) return
            val existing = cookieStore.getOrPut(url.host) { mutableListOf() }
            synchronized(existing) {
                cookies.forEach { fresh ->
                    existing.removeAll { it.name == fresh.name && it.path == fresh.path }
                    existing.add(fresh)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            if (!currentPrefs.cookiesEnabled) return emptyList()
            val now = System.currentTimeMillis()
            val matches = mutableListOf<Cookie>()
            cookieStore.forEach { (host, list) ->
                if (url.host == host || url.host.endsWith(".$host")) {
                    synchronized(list) {
                        list.removeAll { it.expiresAt < now }
                        matches.addAll(list.filter { it.matches(url) })
                    }
                }
            }
            return matches
        }
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun clientForTimeout(timeoutSec: Int = currentPrefs.deepScanTimeoutSec): OkHttpClient {
        val clamped = timeoutSec.coerceIn(5, 60).toLong()
        return client.newBuilder()
            .connectTimeout(clamped, TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(clamped, TimeUnit.SECONDS)
            .build()
    }

    fun buildRequest(
        url: String,
        referer: String? = null,
        accept: String = "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
        extraHeaders: Map<String, String> = emptyMap(),
        headOnly: Boolean = false,
        includeReferer: Boolean = true
    ): Request {
        val prefs = currentPrefs
        syncWebViewCookiesForUrl(url)
        return Request.Builder()
            .url(url)
            .apply { if (headOnly) head() }
            .header("User-Agent", prefs.resolvedUserAgent())
            .header("Accept", accept)
            .header("Accept-Language", "en-US,en;q=0.9")
            .apply {
                if (includeReferer && prefs.sendRefererHeader && !referer.isNullOrBlank()) {
                    header("Referer", referer)
                }
                extraHeaders.forEach { (k, v) -> header(k, v) }
            }
            .build()
    }

    fun parseRetryAfterMs(headerValue: String?): Long? {
        val raw = headerValue?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val seconds = raw.toLongOrNull()
        if (seconds != null && seconds >= 0L) {
            return (seconds * 1000L).coerceAtMost(20_000L)
        }
        return runCatching {
            val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
            val targetMs = fmt.parse(raw)?.time ?: return@runCatching null
            (targetMs - System.currentTimeMillis()).coerceIn(500L, 20_000L)
        }.getOrNull()
    }

    fun exponentialBackoffMs(
        attempt: Int,
        retryAfterHeader: String? = null,
        retryMode: Boolean = false
    ): Long {
        val fromHeader = parseRetryAfterMs(retryAfterHeader)
        val baseSequence = if (retryMode) {
            listOf(2_000L, 4_000L, 8_000L, 12_000L)
        } else {
            listOf(1_000L, 2_000L, 4_000L, 8_000L)
        }
        val base = baseSequence[attempt.coerceIn(0, baseSequence.lastIndex)]
        val jitter = (0L..380L).random()
        return maxOf(fromHeader ?: 0L, base) + jitter
    }

    suspend fun <T> executeWithRetry(
        request: Request,
        timeoutSec: Int = currentPrefs.deepScanTimeoutSec,
        maxRetries: Int = currentPrefs.maxRetries,
        block: (Response) -> T?
    ): T? {
        val okClient = clientForTimeout(timeoutSec)
        val totalAttempts = maxRetries.coerceIn(0, 5) + 1
        var lastError: Throwable? = null
        for (attempt in 0 until totalAttempts) {
            var retryAfterHeader: String? = null
            try {
                okClient.newCall(request).execute().use { res ->
                    if (res.isSuccessful || res.code == 206) {
                        return block(res)
                    }
                    // Retry transient status codes
                    if (res.code !in listOf(429, 500, 502, 503, 504)) {
                        return null
                    }
                    retryAfterHeader = res.header("Retry-After")
                }
            } catch (e: IOException) {
                lastError = e
            }
            if (attempt < totalAttempts - 1) {
                delay(exponentialBackoffMs(attempt, retryAfterHeader))
            }
        }
        return lastError?.let { null }
    }

    fun clearCookies() {
        cookieStore.clear()
    }

    fun syncWebViewCookiesForUrl(url: String) {
        if (!currentPrefs.cookiesEnabled) return
        val httpUrl = url.toHttpUrlOrNull() ?: return
        runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            val candidates = linkedSetOf(
                url,
                "${httpUrl.scheme}://${httpUrl.host}/"
            )
            val topDomain = httpUrl.topPrivateDomain()
            if (!topDomain.isNullOrBlank() && topDomain != httpUrl.host) {
                candidates.add("${httpUrl.scheme}://$topDomain/")
            }
            for (candidate in candidates) {
                val raw = cm.getCookie(candidate)
                if (!raw.isNullOrBlank()) {
                    mergeWebViewCookies(candidate, raw)
                }
            }
        }
    }

    fun mergeWebViewCookies(url: String, rawCookieHeader: String?) {
        if (!currentPrefs.cookiesEnabled || rawCookieHeader.isNullOrBlank()) return
        val httpUrl = url.toHttpUrlOrNull() ?: return
        val parsed = rawCookieHeader.split(";")
            .mapNotNull { part -> Cookie.parse(httpUrl, part.trim()) }
        if (parsed.isNotEmpty()) {
            cookieJar.saveFromResponse(httpUrl, parsed)
        }
    }
}
