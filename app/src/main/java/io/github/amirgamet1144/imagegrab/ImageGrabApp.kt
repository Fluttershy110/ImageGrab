package io.github.amirgamet1144.imagegrab

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.CachePolicy
import io.github.amirgamet1144.imagegrab.data.local.AppDatabase
import io.github.amirgamet1144.imagegrab.data.local.HistoryRepository
import io.github.amirgamet1144.imagegrab.data.local.PreferencesRepository
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ImageGrabApp : Application(), ImageLoaderFactory {

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        installCrashRecorder()
        preferencesRepository = PreferencesRepository(this)
        val db = AppDatabase.getInstance(this)
        historyRepository = HistoryRepository(db.galleryHistoryDao())
        DiagnosticLogger.init(this)
        io.github.amirgamet1144.imagegrab.data.local.SiteRecipeRepository.init(this)
        HttpClientProvider.registerNetworkMonitor(this)
    }

    private fun installCrashRecorder() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(java.util.Date())
                // Scrub URLs, credentials, cookies, tokens, and sensitive params from crash reports
                val rawMsg = io.github.amirgamet1144.imagegrab.util.LogExportHelper.scrubSensitiveData(
                    throwable.message.orEmpty().replace(Regex("""https?://\S+"""), "[redacted-url]")
                )
                val sw = java.io.StringWriter()
                throwable.printStackTrace(java.io.PrintWriter(sw))
                val scrubbedTrace = io.github.amirgamet1144.imagegrab.util.LogExportHelper.scrubSensitiveData(
                    sw.toString().replace(Regex("""https?://\S+"""), "[redacted-url]")
                ).take(12_000)
                val report = buildString {
                    appendLine("Time: $stamp")
                    appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine("Exception: ${throwable.javaClass.name}")
                    if (rawMsg.isNotBlank()) appendLine("Message: $rawMsg")
                    appendLine()
                    appendLine(scrubbedTrace)
                }
                val crashFile = java.io.File(filesDir, CRASH_LOG_FILENAME)
                crashFile.writeText(report, Charsets.UTF_8)
                DiagnosticLogger.error(LogCategory.APP, "Uncaught crash recorded: ${throwable.javaClass.name} on ${thread.name}")
                DiagnosticLogger.flushNow()
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val coilDispatcher = Dispatcher().apply {
            maxRequests = COIL_MAX_REQUESTS
            maxRequestsPerHost = COIL_MAX_REQUESTS_PER_HOST
        }
        val coilConnectionPool = ConnectionPool(
            COIL_MAX_IDLE_CONNECTIONS,
            COIL_KEEP_ALIVE_SECONDS,
            TimeUnit.SECONDS
        )
        HttpClientProvider.registerConnectionPool(coilConnectionPool)
        val coilClient: OkHttpClient = HttpClientProvider.client.newBuilder()
            .dispatcher(coilDispatcher)
            .connectionPool(coilConnectionPool)
            .addInterceptor { chain ->
                val original = chain.request()
                val prefs = HttpClientProvider.currentPrefs
                val urlStr = original.url.toString()
                HttpClientProvider.syncWebViewCookiesForUrl(urlStr)

                val forceNoReferer = original.header(HEADER_NO_REFERER) == "1"
                val forceHttp1 = original.header(HEADER_FORCE_HTTP1) == "1" || HttpClientProvider.forceHttp1SafeMode
                val builder = original.newBuilder()
                    .removeHeader(HEADER_NO_REFERER)
                    .removeHeader(HEADER_FORCE_HTTP1)

                if (original.header("User-Agent").isNullOrBlank()) {
                    builder.header("User-Agent", HttpClientProvider.resolveUserAgentForUrl(urlStr))
                }
                if (original.header("Accept").isNullOrBlank()) {
                    builder.header("Accept", DEFAULT_IMAGE_ACCEPT)
                }
                if (original.header("Accept-Language").isNullOrBlank()) {
                    builder.header("Accept-Language", DEFAULT_ACCEPT_LANGUAGE)
                }
                if (!prefs.sendRefererHeader || forceNoReferer) {
                    builder.removeHeader("Referer")
                }
                val finalRequest = builder.build()
                val host = DiagnosticLogger.safeHost(urlStr)
                val proxiedClient = HttpClientProvider.clientForUrl(urlStr)
                    .newBuilder()
                    .connectionPool(coilConnectionPool)
                    .build()
                val proxiedFallback = HttpClientProvider.http1FallbackClientForUrl(urlStr)
                if (forceHttp1) {
                    DiagnosticLogger.debug(
                        LogCategory.COIL,
                        "Safe Mode HTTP/1.1 forced for thumbnail host=$host"
                    )
                    return@addInterceptor try {
                        val res = proxiedFallback
                            .newCall(HttpClientProvider.withConnectionClose(finalRequest))
                            .execute()
                        if (!res.isSuccessful) {
                            DiagnosticLogger.warn(
                                LogCategory.COIL,
                                "Thumbnail HTTP ${res.code} [HTTP/1.1 safe] host=$host"
                            )
                        }
                        res
                    } catch (io: java.io.IOException) {
                        DiagnosticLogger.warn(
                            LogCategory.COIL,
                            "Thumbnail failed [HTTP/1.1 safe] host=$host: ${io.javaClass.simpleName}: ${io.message.orEmpty()}"
                        )
                        throw io
                    }
                }
                try {
                    val res = proxiedClient.newCall(finalRequest).execute()
                    if (!res.isSuccessful) {
                        DiagnosticLogger.warn(
                            LogCategory.COIL,
                            "Thumbnail HTTP ${res.code} [${res.protocol.toString().uppercase()}] host=$host"
                        )
                    }
                    res
                } catch (io: java.io.IOException) {
                    if (!chain.call().isCanceled() && isCoilRetryableSocketError(io)) {
                        val jitterMs = (COIL_RETRY_MIN_DELAY_MS..COIL_RETRY_MAX_DELAY_MS).random()
                        DiagnosticLogger.warn(
                            LogCategory.COIL,
                            "Thumbnail ${io.javaClass.simpleName} host=$host; retrying once on HTTP/1.1 in ${jitterMs}ms"
                        )
                        try {
                            Thread.sleep(jitterMs)
                        } catch (_: InterruptedException) {
                            Thread.currentThread().interrupt()
                            throw io
                        }
                        if (chain.call().isCanceled()) throw io
                        try {
                            val retryRes = proxiedFallback
                                .newCall(HttpClientProvider.withConnectionClose(finalRequest))
                                .execute()
                            if (retryRes.isSuccessful) {
                                DiagnosticLogger.info(
                                    LogCategory.COIL,
                                    "Thumbnail HTTP/1.1 retry succeeded host=$host (HTTP ${retryRes.code})"
                                )
                            } else {
                                DiagnosticLogger.warn(
                                    LogCategory.COIL,
                                    "Thumbnail HTTP/1.1 retry returned HTTP ${retryRes.code} host=$host"
                                )
                            }
                            retryRes
                        } catch (retryIo: java.io.IOException) {
                            DiagnosticLogger.error(
                                LogCategory.COIL,
                                "Thumbnail HTTP/1.1 retry failed host=$host: ${retryIo.javaClass.simpleName}: ${retryIo.message.orEmpty()}"
                            )
                            throw retryIo
                        }
                    } else {
                        if (!chain.call().isCanceled()) {
                            DiagnosticLogger.warn(
                                LogCategory.COIL,
                                "Thumbnail failed host=$host: ${io.javaClass.simpleName}: ${io.message.orEmpty()}"
                            )
                        }
                        throw io
                    }
                }
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(coilClient)
            .components {
                add(Interceptor { chain ->
                    val req = chain.request
                    val isPrivate = HttpClientProvider.currentPrefs.privateScanEnabled
                    val updated = if (isPrivate && req.diskCachePolicy != CachePolicy.DISABLED) {
                        req.newBuilder()
                            .diskCachePolicy(CachePolicy.DISABLED)
                            .build()
                    } else {
                        req
                    }
                    chain.proceed(updated)
                })
                add(SvgDecoder.Factory())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(COIL_DISK_CACHE_BYTES)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(COIL_CROSSFADE_MS)
            .build()
    }

    companion object {
        const val HEADER_NO_REFERER = "X-ImageGrab-No-Referer"
        const val HEADER_FORCE_HTTP1 = "X-ImageGrab-Force-Http1"
        const val DEFAULT_IMAGE_ACCEPT = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
        const val DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.9"
        const val CRASH_LOG_FILENAME = "last_crash.txt"

        private const val COIL_MAX_REQUESTS = 8
        private const val COIL_MAX_REQUESTS_PER_HOST = 2
        private const val COIL_MAX_IDLE_CONNECTIONS = 4
        private const val COIL_KEEP_ALIVE_SECONDS = 30L
        private const val COIL_RETRY_MIN_DELAY_MS = 400L
        private const val COIL_RETRY_MAX_DELAY_MS = 800L
        private const val COIL_DISK_CACHE_BYTES = 150L * 1024L * 1024L
        private const val COIL_CROSSFADE_MS = 140

        internal fun isCoilRetryableSocketError(throwable: Throwable?): Boolean {
            var cur: Throwable? = throwable
            while (cur != null) {
                if (cur is java.net.SocketTimeoutException) {
                    return false
                }
                if (cur is java.net.ConnectException ||
                    cur is java.net.SocketException ||
                    cur is okhttp3.internal.http2.StreamResetException
                ) {
                    return true
                }
                val msg = cur.message?.lowercase().orEmpty()
                if (msg.contains("connection reset") ||
                    msg.contains("broken pipe") ||
                    msg.contains("stream was reset") ||
                    msg.contains("connection abort") ||
                    msg.contains("recvfrom failed") ||
                    msg.contains("failed to connect")
                ) {
                    return true
                }
                cur = cur.cause
            }
            return false
        }

        fun readLastCrashLog(context: android.content.Context): String = runCatching {
            val file = java.io.File(context.applicationContext.filesDir, CRASH_LOG_FILENAME)
            if (file.exists()) file.readText(Charsets.UTF_8).trim() else ""
        }.getOrDefault("")

        fun clearLastCrashLog(context: android.content.Context) {
            runCatching {
                val file = java.io.File(context.applicationContext.filesDir, CRASH_LOG_FILENAME)
                if (file.exists()) file.delete()
            }
        }
    }
}
