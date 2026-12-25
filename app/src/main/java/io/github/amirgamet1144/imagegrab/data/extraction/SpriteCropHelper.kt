package io.github.amirgamet1144.imagegrab.data.extraction

import android.content.Context
import android.graphics.Bitmap
import coil.request.ImageRequest
import coil.size.Size
import coil.transform.Transformation
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect
import kotlin.math.roundToInt

/**
 * Reusable cropping utilities for CSS sprite sheets and manually split stitched strips.
 * Supports both pixel coordinates (from CSS background-position + width/height)
 * and normalized [0..1] coordinates (from the interactive Strip Splitter sheet).
 */
object SpriteCropHelper {

    fun cropBitmap(source: Bitmap, rect: SpriteCropRect): Bitmap {
        val bw = source.width
        val bh = source.height
        if (bw <= 1 || bh <= 1) return source

        val rawX: Int
        val rawY: Int
        val rawW: Int
        val rawH: Int

        if (rect.isNormalized) {
            rawX = (rect.x * bw).roundToInt()
            rawY = (rect.y * bh).roundToInt()
            rawW = (rect.width * bw).roundToInt()
            rawH = (rect.height * bh).roundToInt()
        } else {
            rawX = rect.x.roundToInt()
            rawY = rect.y.roundToInt()
            rawW = rect.width.roundToInt()
            rawH = rect.height.roundToInt()
        }

        val safeX = rawX.coerceIn(0, bw - 1)
        val safeY = rawY.coerceIn(0, bh - 1)
        val safeW = rawW.coerceIn(1, bw - safeX)
        val safeH = rawH.coerceIn(1, bh - safeY)

        if (safeX == 0 && safeY == 0 && safeW == bw && safeH == bh) return source

        return runCatching {
            Bitmap.createBitmap(source, safeX, safeY, safeW, safeH)
        }.getOrDefault(source)
    }

    /**
     * Builds a Coil [ImageRequest] with dynamic User-Agent/Referer headers.
     * Uses [Size.ORIGINAL] and software bitmaps ONLY when applying a sprite crop so pixel
     * offsets stay accurate while normal thumbnails downsample safely to save memory.
     */
    fun buildImageRequest(
        context: Context,
        imageUrl: String,
        cropRect: SpriteCropRect?,
        referer: String? = null,
        isThumbnail: Boolean = true,
        retryNonce: Int = 0,
        bypassCache: Boolean = retryNonce > 0,
        includeReferer: Boolean = true,
        forceHttp1Close: Boolean = retryNonce > 0 || io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider.forceHttp1SafeMode
    ): ImageRequest {
        val prefs = io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider.currentPrefs
        val isPrivate = prefs.privateScanEnabled
        val readCachePolicy = if (bypassCache || isPrivate) {
            coil.request.CachePolicy.DISABLED
        } else {
            coil.request.CachePolicy.ENABLED
        }
        val diskPolicy = if (bypassCache || isPrivate) {
            coil.request.CachePolicy.DISABLED
        } else {
            coil.request.CachePolicy.ENABLED
        }

        val builder = ImageRequest.Builder(context)
            .data(imageUrl)
            .crossfade(140)
            .addHeader("User-Agent", io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider.resolveUserAgentForUrl(imageUrl))
            .addHeader("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            .addHeader("Accept-Language", "en-US,en;q=0.9")
            .memoryCachePolicy(if (bypassCache) coil.request.CachePolicy.DISABLED else coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(diskPolicy)

        if (retryNonce > 0) {
            builder.setParameter("retry_nonce", retryNonce, memoryCacheKey = "retry_$retryNonce")
        }

        if (forceHttp1Close) {
            builder.addHeader("X-ImageGrab-Force-Http1", "1")
        }

        if (includeReferer && prefs.sendRefererHeader && !referer.isNullOrBlank()) {
            builder.addHeader("Referer", referer)
        } else if (!includeReferer) {
            builder.addHeader("X-ImageGrab-No-Referer", "1")
        }

        if (readCachePolicy == coil.request.CachePolicy.DISABLED) {
            builder.networkCachePolicy(coil.request.CachePolicy.ENABLED)
        }

        if (cropRect != null) {
            // Decode full sprite image dimensions so CSS pixel offsets and normalized cuts remain accurate
            builder.size(Size.ORIGINAL)
            builder.allowHardware(false)
            builder.transformations(SpriteCropTransformation(cropRect))
        } else if (isThumbnail) {
            // Downsample non-cropped gallery thumbnails to 360x360 for silky 60/120fps scrolling on 200+ item grids
            builder.size(THUMBNAIL_MAX_PX, THUMBNAIL_MAX_PX)
            builder.precision(coil.size.Precision.INEXACT)
            builder.allowRgb565(true)
        }
        return builder.build()
    }

    const val THUMBNAIL_MAX_PX = 360

    /**
     * Converts a Coil/OkHttp throwable into a concise diagnostic label (e.g. HTTP 403, Timeout, SSL, Decode).
     */
    fun formatImageLoadError(throwable: Throwable?): String {
        if (throwable == null) return "Error"
        if (throwable is coil.network.HttpException) {
            return "HTTP ${throwable.response.code}"
        }
        val msg = throwable.message.orEmpty()
        return when {
            msg.contains("HTTP ", ignoreCase = true) -> {
                Regex("""HTTP\s+\d{3}""", RegexOption.IGNORE_CASE).find(msg)?.value?.uppercase() ?: "HTTP Error"
            }
            throwable is java.net.SocketTimeoutException || msg.contains("timeout", true) -> "Timeout"
            throwable is javax.net.ssl.SSLException || msg.contains("SSL", true) || msg.contains("cert", true) -> "SSL"
            throwable is java.net.UnknownHostException -> "DNS"
            throwable is java.net.ConnectException -> "Connect"
            msg.contains("svg", true) -> "SVG"
            msg.contains("html", true) -> "HTML page"
            msg.contains("not an image", true) -> "Not an image"
            msg.contains("unsupported", true) -> "Unsupported"
            msg.contains("decode", true) || msg.contains("bitmap", true) -> "Unsupported"
            msg.contains("403") -> "HTTP 403"
            msg.contains("404") -> "HTTP 404"
            msg.contains("429") -> "HTTP 429"
            msg.isNotBlank() -> msg.take(28)
            else -> throwable.javaClass.simpleName.take(24)
        }
    }

    /**
     * Suggests a default (columns, rows) grid for a stitched image based on its aspect ratio.
     */
    fun suggestGrid(width: Int, height: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val ratio = width.toFloat() / height.toFloat()
        return when {
            ratio >= 3.2f -> {
                // Horizontal strip of roughly portrait/square tiles (e.g., 2000x142 -> ~14-20 tiles)
                val estCols = (ratio * 1.15f).roundToInt().coerceIn(2, 25)
                estCols to 1
            }
            ratio <= 0.32f -> {
                // Vertical strip of stacked images
                val estRows = ((1f / ratio) * 1.0f).roundToInt().coerceIn(2, 20)
                1 to estRows
            }
            else -> 2 to 1
        }
    }

    /**
     * Splits a single [ExtractedImage] into `columns * rows` non-destructive cropped tiles.
     */
    fun sliceIntoTiles(
        source: ExtractedImage,
        columns: Int,
        rows: Int,
        horizontalInsetPct: Int = 0,
        verticalInsetPct: Int = 0
    ): List<ExtractedImage> {
        val cols = columns.coerceIn(1, 30)
        val rws = rows.coerceIn(1, 20)
        val total = cols * rws
        if (total <= 1) return listOf(source)

        val hInset = (horizontalInsetPct.coerceIn(0, 20) / 100f)
        val vInset = (verticalInsetPct.coerceIn(0, 20) / 100f)
        val usableW = (1f - hInset * 2f).coerceAtLeast(0.2f)
        val usableH = (1f - vInset * 2f).coerceAtLeast(0.2f)

        val cellW = usableW / cols
        val cellH = usableH / rws

        val baseName = source.filename.substringBeforeLast('.')
        val ext = source.filename.substringAfterLast('.', "jpg")
        val estTileW = source.width?.let { (it * cellW).roundToInt().coerceAtLeast(1) }
        val estTileH = source.height?.let { (it * cellH).roundToInt().coerceAtLeast(1) }

        val tiles = ArrayList<ExtractedImage>(total)
        var counter = 0
        for (r in 0 until rws) {
            for (c in 0 until cols) {
                val crop = SpriteCropRect(
                    x = hInset + c * cellW,
                    y = vInset + r * cellH,
                    width = cellW,
                    height = cellH,
                    isNormalized = true
                )
                val tileNum = counter + 1
                tiles.add(
                    source.copy(
                        id = "${source.id}_tile_${r}_${c}_${cols}x${rws}",
                        filename = "${baseName}_tile_${tileNum.toString().padStart(2, '0')}.$ext",
                        width = estTileW,
                        height = estTileH,
                        isSelected = false,
                        cropRect = crop,
                        orderIndex = source.orderIndex + counter
                    )
                )
                counter++
            }
        }
        return tiles
    }
}

class SpriteCropTransformation(
    private val cropRect: SpriteCropRect
) : Transformation {
    override val cacheKey: String = "sprite_crop_${cropRect.cacheKey}"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        return SpriteCropHelper.cropBitmap(input, cropRect)
    }
}
