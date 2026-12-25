package io.github.amirgamet1144.imagegrab.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.GalleryOverrides
import io.github.amirgamet1144.imagegrab.domain.model.ProxyConfig
import io.github.amirgamet1144.imagegrab.domain.model.ProxyMode
import io.github.amirgamet1144.imagegrab.domain.model.ProxyType
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.internal.http2.StreamResetException
import java.io.EOFException
import java.io.IOException
import java.net.Authenticator
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.ProtocolException
import java.net.Proxy
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class ProxyTestResult(
    val ok: Boolean,
    val latencyMs: Long = 0L,
    val statusCode: Int? = null,
    val error: String? = null
)

object HttpClientProvider {
    @Volatile
    var currentPrefs: AppPreferences = AppPreferences()

    @Volatile
    var domainOverrides: Map<String, GalleryOverrides> = emptyMap()

    @Volatile
    var forceHttp1SafeMode: Boolean = false

    val BROWSER_USER_AGENT: String
        get() = currentPrefs.resolvedUserAgent()

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()
    private val verifiedDomainUserAgents = ConcurrentHashMap<String, String>()
    private val proxyClientCache = ConcurrentHashMap<String, OkHttpClient>()
    private val proxyHttp1ClientCache = ConcurrentHashMap<String, OkHttpClient>()
    private val extraConnectionPools = CopyOnWriteArraySet<ConnectionPool>()
    private val socksAuthLock = Any()
    private val networkMonitorLock = Any()

    @Volatile
    private var networkMonitorRegistered = false
    private var lastNetworkId: String? = null
    private var lastHasVpn: Boolean? = null
    private var lastNetworkResetAtMs: Long = 0L
    private val networkGenerationCounter = AtomicLong(0L)

    val networkGeneration: Long
        get() = networkGenerationCounter.get()

    private const val NETWORK_CHANGE_DEBOUNCE_MS = 1_000L

    fun registerConnectionPool(pool: ConnectionPool) {
        extraConnectionPools.add(pool)
    }

    /**
     * Monitors real OS default-network and VPN transport transitions.
     * Drops dead OkHttp sockets and resets RateLimitGate cooldowns belonging
     * to the previous network without logging raw IP addresses.
     */
    fun registerNetworkMonitor(context: Context) {
        if (networkMonitorRegistered) return
        synchronized(networkMonitorLock) {
            if (networkMonitorRegistered) return
            val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
                ?: return
            runCatching {
                val active = cm.activeNetwork
                if (active != null) {
                    lastNetworkId = active.toString()
                    lastHasVpn = runCatching {
                        cm.getNetworkCapabilities(active)
                            ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
                    }.getOrNull()
                }
                cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val hasVpn = runCatching {
                            cm.getNetworkCapabilities(network)
                                ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
                        }.getOrNull()
                        onNetworkSnapshot(network.toString(), hasVpn)
                    }

                    override fun onCapabilitiesChanged(
                        network: Network,
                        networkCapabilities: NetworkCapabilities
                    ) {
                        val hasVpn = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                        onNetworkSnapshot(network.toString(), hasVpn)
                    }
                })
                networkMonitorRegistered = true
                DiagnosticLogger.debug(
                    LogCategory.NETWORK,
                    "Default network/VPN monitor registered"
                )
            }.onFailure { err ->
                DiagnosticLogger.warn(
                    LogCategory.NETWORK,
                    "Could not register network monitor: ${err.javaClass.simpleName}: ${err.message.orEmpty()}"
                )
            }
        }
    }

    private fun onNetworkSnapshot(networkId: String, hasVpn: Boolean?) {
        var shouldReset = false
        synchronized(networkMonitorLock) {
            val prevId = lastNetworkId
            val prevVpn = lastHasVpn
            if (prevId == null) {
                lastNetworkId = networkId
                lastHasVpn = hasVpn
                return
            }
            val networkChanged = networkId != prevId
            val vpnChanged = hasVpn != null && prevVpn != null && hasVpn != prevVpn
            lastNetworkId = networkId
            if (hasVpn != null) {
                lastHasVpn = hasVpn
            }
            if (networkChanged || vpnChanged) {
                val now = System.currentTimeMillis()
                if (now - lastNetworkResetAtMs >= NETWORK_CHANGE_DEBOUNCE_MS) {
                    lastNetworkResetAtMs = now
                    shouldReset = true
                }
            }
        }
        if (shouldReset) {
            networkGenerationCounter.incrementAndGet()
            evictStaleConnections(reason = "network_vpn_changed", logEvent = false)
            RateLimitGate.clearAll(reason = "network_vpn_changed")
            DiagnosticLogger.info(
                LogCategory.NETWORK,
                "Default network/VPN changed — evicted stale connections and reset local cooldowns"
            )
        }
    }

    /**
     * Evicts all idle sockets across the main, HTTP/1.1 fallback, cached proxy,
     * and registered Coil OkHttp connection pools (critical after VPN/network switches).
     */
    fun evictStaleConnections(reason: String = "manual_retry", logEvent: Boolean = true) {
        val pools = LinkedHashSet<ConnectionPool>()
        pools.add(client.connectionPool)
        pools.add(http1FallbackClient.connectionPool)
        proxyClientCache.values.forEach { pools.add(it.connectionPool) }
        proxyHttp1ClientCache.values.forEach { pools.add(it.connectionPool) }
        pools.addAll(extraConnectionPools)

        var evicted = 0
        pools.forEach { pool ->
            runCatching {
                pool.evictAll()
                evicted++
            }
        }
        if (logEvent) {
            DiagnosticLogger.info(
                LogCategory.NETWORK,
                "Evicted stale connections across $evicted pool(s) (reason=$reason)"
            )
        }
    }

    @Volatile
    private var socksAuthTarget: Triple<String, Int, PasswordAuthentication>? = null

    fun registerVerifiedSessionUserAgent(url: String, userAgent: String?) {
        val cleanUa = userAgent?.trim().orEmpty()
        if (cleanUa.isEmpty()) return
        val httpUrl = url.toHttpUrlOrNull() ?: return
        val normalizedHost = httpUrl.host.lowercase().removePrefix("www.")
        if (normalizedHost.isNotBlank()) {
            verifiedDomainUserAgents[normalizedHost] = cleanUa
        }
        val baseDomain = httpUrl.topPrivateDomain()?.lowercase()?.removePrefix("www.")
        if (!baseDomain.isNullOrBlank()) {
            verifiedDomainUserAgents[baseDomain] = cleanUa
        }
        DiagnosticLogger.debug(
            LogCategory.WEBVIEW,
            "UA synced for host=$normalizedHost (uaSynced=true)"
        )
    }

    fun resolveUserAgentForUrl(url: String?): String {
        val httpUrl = url?.toHttpUrlOrNull()
        if (httpUrl != null && verifiedDomainUserAgents.isNotEmpty()) {
            val host = httpUrl.host.lowercase()
            val normalizedHost = host.removePrefix("www.")
            verifiedDomainUserAgents[normalizedHost]?.let { return it }
            val baseDomain = httpUrl.topPrivateDomain()?.lowercase()?.removePrefix("www.")
            if (!baseDomain.isNullOrBlank()) {
                verifiedDomainUserAgents[baseDomain]?.let { return it }
            }
            val matched = verifiedDomainUserAgents.entries.firstOrNull { (domain, _) ->
                normalizedHost == domain || normalizedHost.endsWith(".$domain")
            }
            if (matched != null) return matched.value
        }
        return currentPrefs.resolvedUserAgent()
    }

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
            .connectionPool(ConnectionPool(8, 60, TimeUnit.SECONDS))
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

    @Volatile
    var activeDomainProxyOverride: Pair<String, Boolean>? = null

    fun resolveProxyForUrl(url: String): ProxyConfig? {
        val cfg = currentPrefs.proxyConfig
        if (!cfg.isUsable) return null
        val host = url.toHttpUrlOrNull()?.host?.lowercase()?.removePrefix("www.").orEmpty()
        val sessionOv = activeDomainProxyOverride
        val matchedSessionUseProxy = if (sessionOv != null && host.isNotBlank() &&
            (host == sessionOv.first || host.endsWith(".${sessionOv.first}"))
        ) {
            sessionOv.second
        } else null
        val matchedUseProxy = matchedSessionUseProxy ?: if (host.isNotBlank()) {
            (domainOverrides[host] ?: domainOverrides.entries.firstOrNull { (k, _) ->
                host.endsWith(".$k")
            }?.value)?.useProxy
        } else null
        return when (cfg.mode) {
            ProxyMode.GLOBAL -> if (matchedUseProxy == false) null else cfg
            ProxyMode.PER_DOMAIN -> if (matchedUseProxy == true) cfg else null
        }
    }

    private fun ensureSocksAuthenticator(cfg: ProxyConfig) {
        val user = cfg.username.trim()
        if (cfg.type != ProxyType.SOCKS5 || user.isEmpty()) return
        val host = cfg.host.trim().lowercase()
        val auth = PasswordAuthentication(user, cfg.password.toCharArray())
        synchronized(socksAuthLock) {
            socksAuthTarget = Triple(host, cfg.port, auth)
            Authenticator.setDefault(object : Authenticator() {
                override fun getPasswordAuthentication(): PasswordAuthentication? {
                    val target = socksAuthTarget ?: return null
                    if (requestorType == RequestorType.PROXY || requestingPort == target.second) {
                        val reqHost = requestingHost?.lowercase().orEmpty()
                        if (reqHost.isBlank() || reqHost == target.first) {
                            return target.third
                        }
                    }
                    return null
                }
            })
        }
    }

    private fun buildProxyClient(cfg: ProxyConfig, http1Only: Boolean): OkHttpClient {
        val proxyType = when (cfg.type) {
            ProxyType.HTTP -> Proxy.Type.HTTP
            ProxyType.SOCKS5 -> Proxy.Type.SOCKS
        }
        val address = InetSocketAddress.createUnresolved(cfg.host.trim(), cfg.port.coerceIn(1, 65535))
        val proxy = Proxy(proxyType, address)
        ensureSocksAuthenticator(cfg)

        val base = if (http1Only) http1FallbackClient else client
        val builder = base.newBuilder().proxy(proxy)
        val user = cfg.username.trim()
        if (cfg.type == ProxyType.HTTP && user.isNotEmpty()) {
            val credential = Credentials.basic(user, cfg.password)
            builder.proxyAuthenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) {
                    null
                } else {
                    response.request.newBuilder()
                        .header("Proxy-Authorization", credential)
                        .build()
                }
            }
        }
        return builder.build()
    }

    fun clientForUrl(url: String, timeoutSec: Int = currentPrefs.deepScanTimeoutSec): OkHttpClient {
        val resolved = resolveProxyForUrl(url)
        val base = if (resolved == null) {
            client
        } else {
            proxyClientCache.getOrPut(resolved.cacheKey) {
                buildProxyClient(resolved, http1Only = false)
            }
        }
        val clamped = timeoutSec.coerceIn(5, 60).toLong()
        return base.newBuilder()
            .connectTimeout(clamped, TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(clamped, TimeUnit.SECONDS)
            .build()
    }

    fun http1FallbackClientForUrl(url: String, timeoutSec: Int = currentPrefs.deepScanTimeoutSec): OkHttpClient {
        val resolved = resolveProxyForUrl(url)
        val base = if (resolved == null) {
            http1FallbackClient
        } else {
            proxyHttp1ClientCache.getOrPut(resolved.cacheKey) {
                buildProxyClient(resolved, http1Only = true)
            }
        }
        val clamped = timeoutSec.coerceIn(5, 60).toLong()
        return base.newBuilder()
            .connectTimeout(clamped, TimeUnit.SECONDS)
            .readTimeout(clamped, TimeUnit.SECONDS)
            .writeTimeout(clamped, TimeUnit.SECONDS)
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

    suspend fun testProxyConnection(config: ProxyConfig): ProxyTestResult = withContext(Dispatchers.IO) {
        if (config.host.trim().isBlank() || config.port !in 1..65535) {
            return@withContext ProxyTestResult(ok = false, error = "Invalid host or port")
        }
        val startMs = System.currentTimeMillis()
        try {
            val testClient = buildProxyClient(config.copy(enabled = true), http1Only = false)
                .newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url("https://www.google.com/generate_204")
                .header("User-Agent", currentPrefs.resolvedUserAgent())
                .build()
            testClient.newCall(req).execute().use { res ->
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val ok = res.isSuccessful || res.code == 204 || res.code in 200..399
                DiagnosticLogger.info(
                    LogCategory.PROXY,
                    "Proxy test ${config.type.name} ${config.host.trim()}:${config.port} -> HTTP ${res.code} (${elapsed}ms, ok=$ok)"
                )
                ProxyTestResult(
                    ok = ok,
                    latencyMs = elapsed,
                    statusCode = res.code,
                    error = if (res.code >= 400) "HTTP ${res.code}" else null
                )
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val safeError = (t.localizedMessage ?: t.javaClass.simpleName)
                .let { msg -> if (config.password.isNotEmpty()) msg.replace(config.password, "***") else msg }
                .let { msg -> if (config.username.length >= 3) msg.replace(config.username, "***") else msg }
            DiagnosticLogger.error(
                LogCategory.PROXY,
                "Proxy test failed ${config.type.name} ${config.host.trim()}:${config.port} -> ${t.javaClass.simpleName}: $safeError"
            )
            ProxyTestResult(ok = false, error = safeError)
        }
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
        includeReferer: Boolean = true,
        isDocumentRequest: Boolean = false
    ): Request {
        val prefs = currentPrefs
        syncWebViewCookiesForUrl(url)
        val hasReferer = includeReferer && prefs.sendRefererHeader && !referer.isNullOrBlank()
        val secFetchSite = if (!hasReferer) {
            "none"
        } else {
            val reqHost = url.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
            val refHost = referer?.toHttpUrlOrNull()?.host?.lowercase().orEmpty()
            if (reqHost.isNotBlank() && reqHost == refHost) "same-origin" else "cross-site"
        }
        return Request.Builder()
            .url(url)
            .apply { if (headOnly) head() }
            .header("User-Agent", resolveUserAgentForUrl(url))
            .header("Accept", accept)
            .header("Accept-Language", "en-US,en;q=0.9")
            .apply {
                if (isDocumentRequest) {
                    header("Sec-Fetch-Dest", "document")
                    header("Sec-Fetch-Mode", "navigate")
                    header("Sec-Fetch-Site", secFetchSite)
                    header("Sec-Fetch-User", "?1")
                    header("Upgrade-Insecure-Requests", "1")
                }
                if (hasReferer && referer != null) {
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

    fun parseRetryAfterSeconds(headerValue: String?): Int? {
        val raw = headerValue?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val seconds = raw.toLongOrNull()
        if (seconds != null && seconds >= 0L) {
            return seconds.coerceIn(1L, 3600L).toInt()
        }
        return runCatching {
            val fmt = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US)
            val targetMs = fmt.parse(raw)?.time ?: return@runCatching null
            ((targetMs - System.currentTimeMillis()) / 1000L).coerceIn(1L, 3600L).toInt()
        }.getOrNull()
    }

    fun isRateLimitBody(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val lower = text.lowercase()
        return lower.contains("error 1015") ||
            lower.contains("you are being rate limited")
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
        preemptiveHttp1Close: Boolean = forceHttp1SafeMode,
        retryOn429: Boolean = true,
        onStatusCode: ((Int) -> Unit)? = null,
        onRetryAfterHeader: ((String?) -> Unit)? = null,
        onErrorBodySample: ((statusCode: Int, sample: String) -> Unit)? = null,
        block: (Response) -> T?
    ): T? {
        val urlStr = request.url.toString()
        val host = DiagnosticLogger.safeHost(urlStr)
        val resolvedProxy = resolveProxyForUrl(urlStr)
        val proxyLabel = if (resolvedProxy == null) "Direct" else "Proxy ${resolvedProxy.type.name} ${resolvedProxy.host.trim()}:${resolvedProxy.port}"
        val okClient = clientForUrl(urlStr, timeoutSec)
        val fallbackClient = http1FallbackClientForUrl(urlStr, timeoutSec)
        val totalAttempts = maxRetries.coerceIn(0, 5) + 1
        var useHttp1Close = preemptiveHttp1Close
        var lastError: Throwable? = null
        for (attempt in 0 until totalAttempts) {
            var retryAfterHeader: String? = null
            val activeClient = if (useHttp1Close) fallbackClient else okClient
            val activeRequest = if (useHttp1Close) withConnectionClose(request) else request
            val attemptStartMs = System.currentTimeMillis()
            try {
                activeClient.newCall(activeRequest).execute().use { res ->
                    val elapsedMs = (System.currentTimeMillis() - attemptStartMs).coerceAtLeast(0L)
                    val proto = res.protocol.toString().uppercase()
                    onStatusCode?.invoke(res.code)
                    NetworkDiagnosticsHelper.inspect(res)?.let { RateLimitGate.onLimited(urlStr, it) }
                    if (res.isSuccessful) RateLimitGate.onSuccess(urlStr)
                    if (res.isSuccessful || res.code == 206) {
                        DiagnosticLogger.debug(
                            LogCategory.NETWORK,
                            "HTTP ${res.code} [$proto] $host (${elapsedMs}ms, proxy=$proxyLabel, attempt=${attempt + 1}/$totalAttempts)"
                        )
                        return block(res)
                    }
                    retryAfterHeader = res.header("Retry-After")
                    onRetryAfterHeader?.invoke(retryAfterHeader)
                    var isBody1015 = false
                    if (onErrorBodySample != null && res.code in listOf(403, 429, 503)) {
                        val sample = runCatching { res.peekBody(8192L).string() }.getOrDefault("")
                        if (sample.isNotBlank()) {
                            isBody1015 = isRateLimitBody(sample)
                            onErrorBodySample(res.code, sample)
                        }
                    }
                    val retryAfterNote = retryAfterHeader?.takeIf { it.isNotBlank() }?.let { ", Retry-After=$it" }.orEmpty()
                    val error1015Note = if (isBody1015) " (Error 1015)" else ""
                    DiagnosticLogger.warn(
                        LogCategory.NETWORK,
                        "HTTP ${res.code}$error1015Note [$proto] $host (${elapsedMs}ms, proxy=$proxyLabel, attempt=${attempt + 1}/$totalAttempts$retryAfterNote)"
                    )
                    if (res.code == 429 && !retryOn429) {
                        return null
                    }
                    if (res.code !in listOf(429, 500, 502, 503, 504)) {
                        return null
                    }
                }
            } catch (e: IOException) {
                lastError = e
                val elapsedMs = (System.currentTimeMillis() - attemptStartMs).coerceAtLeast(0L)
                DiagnosticLogger.warn(
                    LogCategory.NETWORK,
                    "IO ${e.javaClass.simpleName} on $host (${elapsedMs}ms, proxy=$proxyLabel, attempt=${attempt + 1}/$totalAttempts): ${e.message.orEmpty()}"
                )
                if (!useHttp1Close && isConnectionResetError(e)) {
                    useHttp1Close = true
                    DiagnosticLogger.debug(
                        LogCategory.NETWORK,
                        "Switching to HTTP/1.1 Connection: close fallback on $host"
                    )
                    runCatching {
                        fallbackClient.newCall(withConnectionClose(request)).execute().use { res ->
                            val fbProto = res.protocol.toString().uppercase()
                            onStatusCode?.invoke(res.code)
                            NetworkDiagnosticsHelper.inspect(res)?.let { RateLimitGate.onLimited(urlStr, it) }
                            if (res.isSuccessful) RateLimitGate.onSuccess(urlStr)
                            if (res.isSuccessful || res.code == 206) {
                                DiagnosticLogger.info(
                                    LogCategory.NETWORK,
                                    "HTTP/1.1 fallback succeeded: HTTP ${res.code} [$fbProto] $host"
                                )
                                return block(res)
                            }
                            retryAfterHeader = res.header("Retry-After")
                            onRetryAfterHeader?.invoke(retryAfterHeader)
                            var isBody1015 = false
                            if (onErrorBodySample != null && res.code in listOf(403, 429, 503)) {
                                val sample = runCatching { res.peekBody(8192L).string() }.getOrDefault("")
                                if (sample.isNotBlank()) {
                                    isBody1015 = isRateLimitBody(sample)
                                    onErrorBodySample(res.code, sample)
                                }
                            }
                            DiagnosticLogger.warn(
                                LogCategory.NETWORK,
                                "HTTP/1.1 fallback returned HTTP ${res.code}${if (isBody1015) " (Error 1015)" else ""} on $host"
                            )
                            if (res.code == 429 && !retryOn429) {
                                return null
                            }
                        }
                    }.onFailure {
                        lastError = it
                        DiagnosticLogger.warn(
                            LogCategory.NETWORK,
                            "HTTP/1.1 fallback failed on $host: ${it.javaClass.simpleName}: ${it.message.orEmpty()}"
                        )
                    }
                }
            }
            if (attempt < totalAttempts - 1) {
                val backoffMs = exponentialBackoffMs(attempt, retryAfterHeader)
                DiagnosticLogger.debug(
                    LogCategory.NETWORK,
                    "Retry backoff ${backoffMs}ms before attempt ${attempt + 2}/$totalAttempts on $host"
                )
                delay(backoffMs)
            }
        }
        return lastError?.let { null }
    }

    fun clearCookies() {
        cookieStore.clear()
        verifiedDomainUserAgents.clear()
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

    /**
     * Imports cookies from standard Netscape cookies.txt content (including #HttpOnly_ lines).
     * Never logs raw cookie values.
     */
    fun importNetscapeCookies(rawText: String): NetscapeImportResult {
        val parsed = NetscapeCookieHelper.parse(rawText)
        if (parsed.entries.isEmpty()) return parsed
        val byHost = parsed.entries.groupBy { NetscapeCookieHelper.normalizeHost(it.domain) }
        byHost.forEach { (host, list) ->
            if (host.isBlank()) return@forEach
            val urlStr = "https://$host/"
            val httpUrl = urlStr.toHttpUrlOrNull() ?: return@forEach
            val okCookies = list.mapNotNull { entry ->
                runCatching {
                    val builder = Cookie.Builder()
                        .name(entry.name)
                        .value(entry.value)
                        .path(entry.path)
                    if (entry.includeSubdomains) {
                        builder.domain(host)
                    } else {
                        builder.hostOnlyDomain(host)
                    }
                    if (entry.secure) builder.secure()
                    if (entry.httpOnly) builder.httpOnly()
                    if (entry.expiresAtEpochSec > 0L) {
                        builder.expiresAt(entry.expiresAtEpochSec * 1000L)
                    }
                    builder.build()
                }.getOrNull()
            }
            if (okCookies.isNotEmpty()) {
                cookieJar.saveFromResponse(httpUrl, okCookies)
                runCatching {
                    val cm = android.webkit.CookieManager.getInstance()
                    okCookies.forEach { c ->
                        val domainAttr = if (!c.hostOnly) "; domain=.${c.domain.trimStart('.')}" else ""
                        val secureAttr = if (c.secure) "; Secure" else ""
                        val httpOnlyAttr = if (c.httpOnly) "; HttpOnly" else ""
                        cm.setCookie(urlStr, "${c.name}=${c.value}; path=${c.path}$domainAttr$secureAttr$httpOnlyAttr")
                    }
                    cm.flush()
                }
            }
        }
        DiagnosticLogger.info(
            LogCategory.NETWORK,
            "Imported Netscape cookies count=${parsed.entries.size} domains=${parsed.domainsCount} skipped=${parsed.skippedLines}"
        )
        return parsed
    }

    /**
     * Exports all in-memory cookies to standard Netscape cookies.txt format.
     */
    fun exportNetscapeCookies(): String {
        val entries = mutableListOf<NetscapeCookieEntry>()
        val nowSec = System.currentTimeMillis() / 1000L
        cookieStore.forEach { (host, list) ->
            synchronized(list) {
                list.forEach { c ->
                    val expSec = if (c.persistent) (c.expiresAt / 1000L).coerceAtLeast(0L) else 0L
                    if (expSec in 1 until nowSec) return@forEach
                    val cookieDomain = c.domain.ifBlank { host }
                    val includeSub = !c.hostOnly
                    entries.add(
                        NetscapeCookieEntry(
                            domain = if (includeSub && !cookieDomain.startsWith(".")) ".$cookieDomain" else cookieDomain,
                            rootDomain = NetscapeCookieHelper.extractRootDomain(cookieDomain),
                            includeSubdomains = includeSub,
                            path = c.path.ifBlank { "/" },
                            secure = c.secure,
                            httpOnly = c.httpOnly,
                            expiresAtEpochSec = expSec,
                            name = c.name,
                            value = c.value
                        )
                    )
                }
            }
        }
        return NetscapeCookieHelper.export(entries)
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

    fun recordDiagnosticLog(message: String) {
        DiagnosticLogger.recordLegacy(message)
    }

    fun getDiagnosticLogText(): String = DiagnosticLogger.getFormattedText()

    fun getDiagnosticLogEntries(): List<io.github.amirgamet1144.imagegrab.util.StructuredLogEntry> =
        DiagnosticLogger.getEntries()

    fun clearDiagnosticLog() {
        DiagnosticLogger.clear()
    }

    private val cookieManagerLock = Any()

    fun syncWebViewCookiesForUrl(url: String, flushFirst: Boolean = false) {
        if (!currentPrefs.cookiesEnabled) return
        val httpUrl = url.toHttpUrlOrNull() ?: return
        runCatching {
            val candidates = linkedSetOf(
                url,
                "${httpUrl.scheme}://${httpUrl.host}/"
            )
            val bareHost = httpUrl.host.lowercase().removePrefix("www.")
            if (bareHost.isNotBlank() && bareHost != httpUrl.host.lowercase()) {
                candidates.add("${httpUrl.scheme}://$bareHost/")
            }
            val topDomain = httpUrl.topPrivateDomain()
            if (!topDomain.isNullOrBlank() && topDomain != httpUrl.host) {
                candidates.add("${httpUrl.scheme}://$topDomain/")
            }
            var syncedCount = 0
            synchronized(cookieManagerLock) {
                val cm = android.webkit.CookieManager.getInstance()
                if (flushFirst) {
                    cm.flush()
                }
                for (candidate in candidates) {
                    val raw = cm.getCookie(candidate)
                    if (!raw.isNullOrBlank()) {
                        syncedCount += mergeWebViewCookiesCount(candidate, raw)
                    }
                }
            }
            if (syncedCount > 0 && flushFirst) {
                DiagnosticLogger.debug(
                    LogCategory.WEBVIEW,
                    "Cookie sync for host=$bareHost count=$syncedCount"
                )
            }
        }
    }

    private fun mergeWebViewCookiesCount(url: String, rawCookieHeader: String?): Int {
        if (!currentPrefs.cookiesEnabled || rawCookieHeader.isNullOrBlank()) return 0
        val httpUrl = url.toHttpUrlOrNull() ?: return 0
        val parsed = rawCookieHeader.split(";")
            .mapNotNull { part -> Cookie.parse(httpUrl, part.trim()) }
        if (parsed.isNotEmpty()) {
            cookieJar.saveFromResponse(httpUrl, parsed)
        }
        return parsed.size
    }

    fun mergeWebViewCookies(url: String, rawCookieHeader: String?) {
        val count = mergeWebViewCookiesCount(url, rawCookieHeader)
        if (count > 0) {
            DiagnosticLogger.debug(
                LogCategory.WEBVIEW,
                "Merged cookies for host=${DiagnosticLogger.safeHost(url)} count=$count"
            )
        }
    }
}
