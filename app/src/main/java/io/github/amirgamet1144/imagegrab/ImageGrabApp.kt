package io.github.amirgamet1144.imagegrab

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.amirgamet1144.imagegrab.data.local.AppDatabase
import io.github.amirgamet1144.imagegrab.data.local.HistoryRepository
import io.github.amirgamet1144.imagegrab.data.local.PreferencesRepository
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import okhttp3.OkHttpClient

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
    }

    private fun installCrashRecorder() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
                    .format(java.util.Date())
                // Scrub any URLs from exception messages so no browsing data/tokens are stored
                val rawMsg = throwable.message.orEmpty()
                    .replace(Regex("""https?://\S+"""), "[redacted-url]")
                val sw = java.io.StringWriter()
                throwable.printStackTrace(java.io.PrintWriter(sw))
                val scrubbedTrace = sw.toString()
                    .replace(Regex("""https?://\S+"""), "[redacted-url]")
                    .take(12_000)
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
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    override fun newImageLoader(): ImageLoader {
        val coilClient: OkHttpClient = HttpClientProvider.client.newBuilder()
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
                val proxiedClient = HttpClientProvider.clientForUrl(urlStr)
                val proxiedFallback = HttpClientProvider.http1FallbackClientForUrl(urlStr)
                if (forceHttp1) {
                    return@addInterceptor proxiedFallback
                        .newCall(HttpClientProvider.withConnectionClose(finalRequest))
                        .execute()
                }
                try {
                    proxiedClient.newCall(finalRequest).execute()
                } catch (io: java.io.IOException) {
                    if (HttpClientProvider.isConnectionResetError(io)) {
                        proxiedFallback
                            .newCall(HttpClientProvider.withConnectionClose(finalRequest))
                            .execute()
                    } else {
                        throw io
                    }
                }
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient(coilClient)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    companion object {
        const val HEADER_NO_REFERER = "X-ImageGrab-No-Referer"
        const val HEADER_FORCE_HTTP1 = "X-ImageGrab-Force-Http1"
        const val DEFAULT_IMAGE_ACCEPT = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
        const val DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.9"
        const val CRASH_LOG_FILENAME = "last_crash.txt"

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
