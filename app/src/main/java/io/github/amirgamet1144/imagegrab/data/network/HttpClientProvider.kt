package io.github.amirgamet1144.imagegrab.data.network

import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import kotlinx.coroutines.delay
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.internal.http2.StreamResetException
import java.io.EOFException
import java.io.IOException
import java.net.ProtocolException
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object HttpClientProvider {
    @Volatile
    var currentPrefs: AppPreferences = AppPreferences()

    @Volatile
    var forceHttp1SafeMode: Boolean = false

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
            .connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    val http1FallbackClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(2, 5, TimeUnit.SECONDS))
            .retryOnConnectionFailure(true)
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

    fun http1FallbackClientForTimeout(timeoutSec: Int = currentPrefs.deepScanTimeoutSec): OkHttpClient {
        val clamped = timeoutSec.coerceIn(5, 60).toLong()
        return http1FallbackClient.newBuilder()
            .connectTimeout(clamped, TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(clamped, TimeUnit.SECONDS)
            .build()
    }

    fun withConnectionClose(request: Request): Request =
        request.newBuilder()
            .header("Connection", "close")
            .build()

    fun isConnectionResetError(throwable: Throwable?): Boolean {
        var cur: Throwable? = throwable
        while (cur != null) {
            if (cur is SocketException ||
                cur is EOFException ||
                cur is ProtocolException ||
                cur is StreamResetException
            ) {
                return true
            }
            val msg = cur.message?.lowercase().orEmpty()
            if (msg.contains("connection reset") ||
                msg.contains("broken pipe") ||
                msg.contains("unexpected end of stream") ||
                msg.contains("stream was reset") ||
                msg.contains("connection abort") ||
                msg.contains("recvfrom failed")
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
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
        val fallbackClient = http1FallbackClientForTimeout(timeoutSec)
        val totalAttempts = maxRetries.coerceIn(0, 5) + 1
        var useHttp1Close = forceHttp1SafeMode
        var lastError: Throwable? = null
        for (attempt in 0 until totalAttempts) {
            var retryAfterHeader: String? = null
            val activeClient = if (useHttp1Close) fallbackClient else okClient
            val activeRequest = if (useHttp1Close) withConnectionClose(request) else request
            try {
                activeClient.newCall(activeRequest).execute().use { res ->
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
                if (!useHttp1Close && isConnectionResetError(e)) {
                    useHttp1Close = true
                    runCatching {
                        fallbackClient.newCall(withConnectionClose(request)).execute().use { res ->
                            if (res.isSuccessful || res.code == 206) {
                                return block(res)
                            }
                            retryAfterHeader = res.header("Retry-After")
                        }
                    }.onFailure { lastError = it }
                }
            }
            if (attempt < totalAttempts - 1) {
                delay(exponentialBackoffMs(attempt, retryAfterHeader))
            }
        }
        return lastError?.let { null }
    }

    fun clearCookies() {
        cookieStore.clear()
        runCatching {
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
        }
    }

    fun getCookiesByDomain(): Map<String, String> {
        val result = linkedMapOf<String, String>()
        cookieStore.forEach { (host, list) ->
            val pairs = synchronized(list) {
                list.map { "${it.name}=${it.value}" }
            }
            if (pairs.isNotEmpty()) {
                result[host] = pairs.joinToString("; ")
            }
        }
        return result
    }

    fun importCookieHeaderForDomain(domain: String, rawCookieHeader: String): Boolean {
        val cleanHost = domain.trim().removePrefix("https://").removePrefix("http://")
            .substringBefore('/').lowercase().removePrefix("www.")
        if (cleanHost.isBlank() || rawCookieHeader.isBlank()) return false
        val urlStr = "https://$cleanHost/"
        val httpUrl = urlStr.toHttpUrlOrNull() ?: return false
        val parsed = rawCookieHeader.split(";")
            .mapNotNull { part ->
                val trimmed = part.trim()
                if (trimmed.isBlank()) null else Cookie.parse(httpUrl, trimmed)
            }
        if (parsed.isEmpty()) return false
        cookieJar.saveFromResponse(httpUrl, parsed)
        runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            parsed.forEach { cookie ->
                cm.setCookie(urlStr, "${cookie.name}=${cookie.value}; path=${cookie.path}")
            }
            cm.flush()
        }
        return true
    }

    fun clearCookiesForDomain(domain: String) {
        val cleanHost = domain.trim().lowercase().removePrefix("www.")
        val keysToRemove = cookieStore.keys.filter { it == cleanHost || it.endsWith(".$cleanHost") }
        keysToRemove.forEach { cookieStore.remove(it) }
        runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            val urlStr = "https://$cleanHost/"
            val existing = cm.getCookie(urlStr).orEmpty()
            existing.split(";").forEach { item ->
                val name = item.substringBefore("=").trim()
                if (name.isNotBlank()) {
                    cm.setCookie(urlStr, "$name=; Max-Age=0; path=/")
                }
            }
            cm.flush()
        }
    }

    private val errorLogBuffer = java.util.Collections.synchronizedList(mutableListOf<String>())

    fun recordDiagnosticLog(message: String) {
        val stamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        synchronized(errorLogBuffer) {
            errorLogBuffer.add("[$stamp] $message")
            while (errorLogBuffer.size > 60) {
                errorLogBuffer.removeAt(0)
            }
        }
    }

    fun getDiagnosticLogText(): String = synchronized(errorLogBuffer) {
        errorLogBuffer.joinToString("\n")
    }

    fun clearDiagnosticLog() {
        synchronized(errorLogBuffer) { errorLogBuffer.clear() }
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
