package com.example

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryRepository
import com.example.data.local.PreferencesRepository
import com.example.data.network.HttpClientProvider
import okhttp3.OkHttpClient

class ImageGrabApp : Application(), ImageLoaderFactory {

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var historyRepository: HistoryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(this)
        val db = AppDatabase.getInstance(this)
        historyRepository = HistoryRepository(db.galleryHistoryDao())
    }

    override fun newImageLoader(): ImageLoader {
        val coilClient: OkHttpClient = HttpClientProvider.client.newBuilder()
            .addInterceptor { chain ->
                val original = chain.request()
                val prefs = HttpClientProvider.currentPrefs
                val urlStr = original.url.toString()
                HttpClientProvider.syncWebViewCookiesForUrl(urlStr)

                val forceNoReferer = original.header(HEADER_NO_REFERER) == "1"
                val builder = original.newBuilder()
                    .removeHeader(HEADER_NO_REFERER)

                if (original.header("User-Agent").isNullOrBlank()) {
                    builder.header("User-Agent", prefs.resolvedUserAgent())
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
                chain.proceed(builder.build())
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
        const val DEFAULT_IMAGE_ACCEPT = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
        const val DEFAULT_ACCEPT_LANGUAGE = "en-US,en;q=0.9"
    }
}
