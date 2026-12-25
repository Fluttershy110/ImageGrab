package io.github.amirgamet1144.imagegrab.data.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import coil.imageLoader
import coil.memory.MemoryCache
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import javax.net.ssl.SSLException

/**
 * Outcome of the manual 4-strategy sequential image retry pipeline.
 */
sealed interface ImageRetryResult {
    data class Success(
        val cacheKey: String,
        val usedUrl: String,
        val usedFallbackPreview: Boolean,
        val strategyNumber: Int,
        val protocol: String,
        val elapsedMs: Long
    ) : ImageRetryResult

    data class Failure(
        val shortReason: String,
        val abortedByRateLimit: Boolean,
        val strategiesAttempted: Int,
        val elapsedMs: Long
    ) : ImageRetryResult
}

/**
 * Executes a real, fresh multi-strategy image fetch on [Dispatchers.IO] when the user
 * taps "Tap to retry" on a failed gallery thumbnail/image card:
 *
 * 1. Fresh Standard (`Cache-Control: no-cache`, synced cookies, verified UA, Referer, image Accept header)
 * 2. HTTP/1.1 Safe Mode (`Protocol.HTTP_1_1` + `Connection: close`)
 * 3. No-Referer Fallback (only on HTTP 403 hotlink protection)
 * 4. Preview / Fallback URL (if a distinct `fallbackThumbnailUrl` or `previewUrl` exists)
 *
 * Stops immediately on first success or on HTTP 429 / Cloudflare Error 1015.
 * Never performs automatic proxy rotation or IP switching.
 */
object ImageRetryPipeline {

    private const val ACCEPT_IMAGE = "image/*"
    private const val MAX_DECODE_DIM = 640

    private data class AttemptOutcome(
        val bitmap: Bitmap? = null,
        val statusCode: Int? = null,
        val isRateLimited: Boolean = false,
        val isCloudflare1015: Boolean = false,
        val isSocketOrResetError: Boolean = false,
        val protocol: String = "",
        val shortReason: String = "Error",
        val elapsedMs: Long = 0L
    )

    suspend fun retryImage(
        context: Context,
        image: ExtractedImage,
        retryNonce: Int
    ): ImageRetryResult = withContext(Dispatchers.IO) {
        val pipelineStart = System.currentTimeMillis()
        val appContext = context.applicationContext
        val primaryUrl = image.previewUrl.ifBlank { image.url }
        val primaryHost = DiagnosticLogger.safeHost(primaryUrl)
        val distinctFallbackUrl = resolveFallbackUrl(image, primaryUrl)

        // Evict stale sockets & clear local domain cooldown so manual retries work immediately after network/VPN changes
        HttpClientProvider.evictStaleConnections(reason = "image_tap_retry_nonce_$retryNonce")
        val clearedPrimary = RateLimitGate.clearForHost(primaryUrl, reason = "image_tap_retry")
        val clearedFallback = distinctFallbackUrl?.let {
            RateLimitGate.clearForHost(it, reason = "image_tap_retry")
        } ?: false
        if (clearedPrimary || clearedFallback) {
            DiagnosticLogger.info(
                LogCategory.NETWORK,
                "Cleared local cooldown for host=$primaryHost (reason=manual_image_retry)"
            )
        }

        DiagnosticLogger.info(
            LogCategory.COIL,
            "Manual retry pipeline started host=$primaryHost nonce=$retryNonce hasFallback=${distinctFallbackUrl != null}"
        )

        var strategiesAttempted = 0
        var lastShortReason = "Error"
        var sawHttp403 = false
        var sawSocketOrReset = false
        val prefs = HttpClientProvider.currentPrefs
        val hasInitialReferer = prefs.sendRefererHeader && !image.referer.isNullOrBlank()

        // Strategy 1: Fresh Standard
        strategiesAttempted++
        val s1 = executeSingleAttempt(
            strategyNumber = 1,
            strategyName = "FreshStandard",
            url = primaryUrl,
            referer = image.referer,
            includeReferer = hasInitialReferer,
            forceHttp1Close = false,
            cropRect = image.cropRect
        )
        if (s1.bitmap != null) {
            val cacheKey = putInCoilMemoryCache(appContext, image.id, retryNonce, primaryUrl, s1.bitmap)
            val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
            DiagnosticLogger.info(
                LogCategory.COIL,
                "Manual retry SUCCEEDED via S1 (FreshStandard) host=$primaryHost [${s1.protocol}] (${totalMs}ms)"
            )
            return@withContext ImageRetryResult.Success(
                cacheKey = cacheKey,
                usedUrl = primaryUrl,
                usedFallbackPreview = false,
                strategyNumber = 1,
                protocol = s1.protocol,
                elapsedMs = totalMs
            )
        }
        lastShortReason = s1.shortReason
        if (s1.isRateLimited || s1.isCloudflare1015) {
            val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
            DiagnosticLogger.warn(
                LogCategory.COIL,
                "Manual retry ABORTED on S1 due to rate limit ($lastShortReason) host=$primaryHost (${totalMs}ms)"
            )
            return@withContext ImageRetryResult.Failure(
                shortReason = lastShortReason,
                abortedByRateLimit = true,
                strategiesAttempted = strategiesAttempted,
                elapsedMs = totalMs
            )
        }
        if (s1.statusCode == 403) sawHttp403 = true
        if (s1.isSocketOrResetError) sawSocketOrReset = true

        // Strategy 2: HTTP/1.1 Safe Mode (Protocol.HTTP_1_1 + Connection: close)
        strategiesAttempted++
        val s2 = executeSingleAttempt(
            strategyNumber = 2,
            strategyName = "Http1SafeMode",
            url = primaryUrl,
            referer = image.referer,
            includeReferer = hasInitialReferer,
            forceHttp1Close = true,
            cropRect = image.cropRect
        )
        if (s2.bitmap != null) {
            val cacheKey = putInCoilMemoryCache(appContext, image.id, retryNonce, primaryUrl, s2.bitmap)
            val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
            DiagnosticLogger.info(
                LogCategory.COIL,
                "Manual retry SUCCEEDED via S2 (Http1SafeMode) host=$primaryHost [${s2.protocol}] (${totalMs}ms)"
            )
            return@withContext ImageRetryResult.Success(
                cacheKey = cacheKey,
                usedUrl = primaryUrl,
                usedFallbackPreview = false,
                strategyNumber = 2,
                protocol = s2.protocol,
                elapsedMs = totalMs
            )
        }
        lastShortReason = s2.shortReason
        if (s2.isRateLimited || s2.isCloudflare1015) {
            val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
            DiagnosticLogger.warn(
                LogCategory.COIL,
                "Manual retry ABORTED on S2 due to rate limit ($lastShortReason) host=$primaryHost (${totalMs}ms)"
            )
            return@withContext ImageRetryResult.Failure(
                shortReason = lastShortReason,
                abortedByRateLimit = true,
                strategiesAttempted = strategiesAttempted,
                elapsedMs = totalMs
            )
        }
        if (s2.statusCode == 403) sawHttp403 = true
        if (s2.isSocketOrResetError) sawSocketOrReset = true

        // Strategy 3: No-Referer Fallback (only when HTTP 403 hotlink protection was seen and a Referer was sent)
        if (sawHttp403 && hasInitialReferer) {
            strategiesAttempted++
            val s3 = executeSingleAttempt(
                strategyNumber = 3,
                strategyName = "NoReferer",
                url = primaryUrl,
                referer = null,
                includeReferer = false,
                forceHttp1Close = sawSocketOrReset || HttpClientProvider.forceHttp1SafeMode,
                cropRect = image.cropRect
            )
            if (s3.bitmap != null) {
                val cacheKey = putInCoilMemoryCache(appContext, image.id, retryNonce, primaryUrl, s3.bitmap)
                val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
                DiagnosticLogger.info(
                    LogCategory.COIL,
                    "Manual retry SUCCEEDED via S3 (NoReferer) host=$primaryHost [${s3.protocol}] (${totalMs}ms)"
                )
                return@withContext ImageRetryResult.Success(
                    cacheKey = cacheKey,
                    usedUrl = primaryUrl,
                    usedFallbackPreview = false,
                    strategyNumber = 3,
                    protocol = s3.protocol,
                    elapsedMs = totalMs
                )
            }
            lastShortReason = s3.shortReason
            if (s3.isRateLimited || s3.isCloudflare1015) {
                val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
                DiagnosticLogger.warn(
                    LogCategory.COIL,
                    "Manual retry ABORTED on S3 due to rate limit ($lastShortReason) host=$primaryHost (${totalMs}ms)"
                )
                return@withContext ImageRetryResult.Failure(
                    shortReason = lastShortReason,
                    abortedByRateLimit = true,
                    strategiesAttempted = strategiesAttempted,
                    elapsedMs = totalMs
                )
            }
            if (s3.statusCode == 403) sawHttp403 = true
            if (s3.isSocketOrResetError) sawSocketOrReset = true
        } else {
            DiagnosticLogger.debug(
                LogCategory.COIL,
                "Manual retry S3 (NoReferer) skipped host=$primaryHost (saw403=$sawHttp403, sentReferer=$hasInitialReferer)"
            )
        }

        // Strategy 4: Preview / Fallback URL (if distinct from primary)
        if (distinctFallbackUrl != null) {
            strategiesAttempted++
            val fallbackHost = DiagnosticLogger.safeHost(distinctFallbackUrl)
            val s4 = executeSingleAttempt(
                strategyNumber = 4,
                strategyName = "FallbackPreview",
                url = distinctFallbackUrl,
                referer = image.referer,
                includeReferer = !sawHttp403 && hasInitialReferer,
                forceHttp1Close = sawSocketOrReset || HttpClientProvider.forceHttp1SafeMode,
                cropRect = null // fallback thumbnails are standalone previews, never sprite tiles
            )
            if (s4.bitmap != null) {
                val cacheKey = putInCoilMemoryCache(appContext, image.id, retryNonce, distinctFallbackUrl, s4.bitmap)
                val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
                DiagnosticLogger.info(
                    LogCategory.COIL,
                    "Manual retry SUCCEEDED via S4 (FallbackPreview) host=$fallbackHost [${s4.protocol}] (${totalMs}ms)"
                )
                return@withContext ImageRetryResult.Success(
                    cacheKey = cacheKey,
                    usedUrl = distinctFallbackUrl,
                    usedFallbackPreview = true,
                    strategyNumber = 4,
                    protocol = s4.protocol,
                    elapsedMs = totalMs
                )
            }
            lastShortReason = s4.shortReason
            if (s4.isRateLimited || s4.isCloudflare1015) {
                val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
                DiagnosticLogger.warn(
                    LogCategory.COIL,
                    "Manual retry ABORTED on S4 due to rate limit ($lastShortReason) host=$fallbackHost (${totalMs}ms)"
                )
                return@withContext ImageRetryResult.Failure(
                    shortReason = lastShortReason,
                    abortedByRateLimit = true,
                    strategiesAttempted = strategiesAttempted,
                    elapsedMs = totalMs
                )
            }
        } else {
            DiagnosticLogger.debug(
                LogCategory.COIL,
                "Manual retry S4 (FallbackPreview) skipped host=$primaryHost (no distinct fallback URL)"
            )
        }

        val totalMs = (System.currentTimeMillis() - pipelineStart).coerceAtLeast(0L)
        DiagnosticLogger.error(
            LogCategory.COIL,
            "Manual retry FAILED after $strategiesAttempted strategy(s) host=$primaryHost reason=$lastShortReason (${totalMs}ms)"
        )
        ImageRetryResult.Failure(
            shortReason = lastShortReason,
            abortedByRateLimit = false,
            strategiesAttempted = strategiesAttempted,
            elapsedMs = totalMs
        )
    }

    private fun resolveFallbackUrl(image: ExtractedImage, primaryUrl: String): String? {
        val candidate = image.fallbackThumbnailUrl?.takeIf { it.isNotBlank() && it != primaryUrl }
        if (candidate != null) return candidate
        return image.previewUrl.takeIf { it.isNotBlank() && it != primaryUrl }
    }

    private fun executeSingleAttempt(
        strategyNumber: Int,
        strategyName: String,
        url: String,
        referer: String?,
        includeReferer: Boolean,
        forceHttp1Close: Boolean,
        cropRect: SpriteCropRect?
    ): AttemptOutcome {
        val host = DiagnosticLogger.safeHost(url)
        val startMs = System.currentTimeMillis()
        HttpClientProvider.syncWebViewCookiesForUrl(url)

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .header("User-Agent", HttpClientProvider.resolveUserAgentForUrl(url))
            .header("Accept", ACCEPT_IMAGE)
            .header("Accept-Language", "en-US,en;q=0.9")

        if (includeReferer && !referer.isNullOrBlank()) {
            reqBuilder.header("Referer", referer)
        }
        val baseRequest = reqBuilder.build()
        val finalRequest = if (forceHttp1Close) {
            HttpClientProvider.withConnectionClose(baseRequest)
        } else {
            baseRequest
        }
        val activeClient = if (forceHttp1Close) {
            HttpClientProvider.http1FallbackClientForUrl(url, timeoutSec = 20)
        } else {
            HttpClientProvider.clientForUrl(url, timeoutSec = 20)
        }

        val proxyLabel = HttpClientProvider.resolveProxyForUrl(url)?.let {
            "Proxy ${it.type.name} ${it.host.trim()}:${it.port}"
        } ?: "Direct"

        DiagnosticLogger.debug(
            LogCategory.COIL,
            "S$strategyNumber ($strategyName) -> host=$host http1Close=$forceHttp1Close referer=$includeReferer proxy=$proxyLabel"
        )

        return try {
            activeClient.newCall(finalRequest).execute().use { response ->
                val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                val proto = response.protocol.toString().uppercase()
                val rateInfo = NetworkDiagnosticsHelper.inspect(response)
                if (rateInfo != null) {
                    RateLimitGate.onLimited(url, rateInfo)
                    val reason = formatShortFailureReason(
                        code = response.code,
                        is1015 = rateInfo.isCloudflare1015,
                        throwable = null
                    )
                    DiagnosticLogger.warn(
                        LogCategory.COIL,
                        "S$strategyNumber ($strategyName) rate limited: $reason [$proto] host=$host (${elapsedMs}ms)"
                    )
                    return AttemptOutcome(
                        statusCode = response.code,
                        isRateLimited = true,
                        isCloudflare1015 = rateInfo.isCloudflare1015,
                        protocol = proto,
                        shortReason = reason,
                        elapsedMs = elapsedMs
                    )
                }

                if (!response.isSuccessful) {
                    val reason = formatShortFailureReason(
                        code = response.code,
                        is1015 = false,
                        throwable = null
                    )
                    val retryAfterNote = response.header("Retry-After")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { ", Retry-After=$it" }
                        .orEmpty()
                    DiagnosticLogger.warn(
                        LogCategory.COIL,
                        "S$strategyNumber ($strategyName) returned $reason [$proto] host=$host (${elapsedMs}ms$retryAfterNote)"
                    )
                    return AttemptOutcome(
                        statusCode = response.code,
                        protocol = proto,
                        shortReason = reason,
                        elapsedMs = elapsedMs
                    )
                }

                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    DiagnosticLogger.warn(
                        LogCategory.COIL,
                        "S$strategyNumber ($strategyName) empty body [$proto] host=$host (${elapsedMs}ms)"
                    )
                    return AttemptOutcome(
                        statusCode = response.code,
                        protocol = proto,
                        shortReason = "Empty body",
                        elapsedMs = elapsedMs
                    )
                }

                val contentType = response.header("Content-Type")
                val payloadIssue = classifyNonBitmapPayload(contentType, bytes)
                if (payloadIssue != null) {
                    DiagnosticLogger.warn(
                        LogCategory.COIL,
                        "S$strategyNumber ($strategyName) non-bitmap payload: $payloadIssue (ct=${contentType.orEmpty()}, ${bytes.size} bytes) [$proto] host=$host (${elapsedMs}ms)"
                    )
                    return AttemptOutcome(
                        statusCode = response.code,
                        protocol = proto,
                        shortReason = payloadIssue,
                        elapsedMs = elapsedMs
                    )
                }

                val decoded = decodeBitmapSafely(bytes, cropRect)
                if (decoded == null) {
                    DiagnosticLogger.warn(
                        LogCategory.COIL,
                        "S$strategyNumber ($strategyName) unsupported/unreadable image (${bytes.size} bytes, ct=${contentType.orEmpty()}) [$proto] host=$host (${elapsedMs}ms)"
                    )
                    return AttemptOutcome(
                        statusCode = response.code,
                        protocol = proto,
                        shortReason = "Unsupported",
                        elapsedMs = elapsedMs
                    )
                }

                RateLimitGate.onSuccess(url)
                DiagnosticLogger.debug(
                    LogCategory.COIL,
                    "S$strategyNumber ($strategyName) OK HTTP ${response.code} (${bytes.size} bytes, ${decoded.width}x${decoded.height}) [$proto] host=$host (${elapsedMs}ms)"
                )
                AttemptOutcome(
                    bitmap = decoded,
                    statusCode = response.code,
                    protocol = proto,
                    elapsedMs = elapsedMs
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (io: IOException) {
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            val isReset = HttpClientProvider.isConnectionResetError(io) || io is ConnectException
            val reason = formatShortFailureReason(code = null, is1015 = false, throwable = io)
            DiagnosticLogger.warn(
                LogCategory.COIL,
                "S$strategyNumber ($strategyName) IO error host=$host (${elapsedMs}ms): ${io.javaClass.simpleName}: ${io.message.orEmpty()}"
            )
            AttemptOutcome(
                isSocketOrResetError = isReset,
                shortReason = reason,
                elapsedMs = elapsedMs
            )
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            val reason = formatShortFailureReason(code = null, is1015 = false, throwable = t)
            DiagnosticLogger.warn(
                LogCategory.COIL,
                "S$strategyNumber ($strategyName) error host=$host (${elapsedMs}ms): ${t.javaClass.simpleName}: ${t.message.orEmpty()}"
            )
            AttemptOutcome(
                shortReason = reason,
                elapsedMs = elapsedMs
            )
        }
    }

    private fun decodeBitmapSafely(bytes: ByteArray, cropRect: SpriteCropRect?): Bitmap? {
        // Use BitmapFactory first with bounds/downsampling for thumbnails and sprites; fall back to ImageDecoder on API 28+ (AVIF/HEIF)
        val factoryBitmap = try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val maxDim = if (cropRect != null) 4096 else MAX_DECODE_DIM
                val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim, maxDim)
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (raw != null && cropRect != null) {
                    val scaledCrop = if (!cropRect.isNormalized && sample > 1) {
                        cropRect.copy(
                            x = cropRect.x / sample,
                            y = cropRect.y / sample,
                            width = cropRect.width / sample,
                            height = cropRect.height / sample
                        )
                    } else cropRect
                    val cropped = SpriteCropHelper.cropBitmap(raw, scaledCrop)
                    if (cropped !== raw && !raw.isRecycled) raw.recycle()
                    cropped
                } else {
                    raw
                }
            } else {
                null
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
        if (factoryBitmap != null) return factoryBitmap

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return try {
                val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                val bmp = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = if (cropRect != null) 4096 else MAX_DECODE_DIM
                    val w = info.size.width
                    val h = info.size.height
                    if (w > maxDim || h > maxDim) {
                        val scale = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
                if (cropRect != null) {
                    val cropped = SpriteCropHelper.cropBitmap(bmp, cropRect)
                    if (cropped !== bmp && !bmp.isRecycled) bmp.recycle()
                    cropped
                } else {
                    bmp
                }
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqH && halfWidth / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun putInCoilMemoryCache(
        context: Context,
        imageId: String,
        retryNonce: Int,
        usedUrl: String,
        bitmap: Bitmap
    ): String {
        val key = "manual_retry_${imageId}_${retryNonce}_${usedUrl.hashCode()}"
        runCatching {
            context.imageLoader.memoryCache?.set(MemoryCache.Key(key), MemoryCache.Value(bitmap))
        }
        return key
    }

    internal fun classifyNonBitmapPayload(contentType: String?, bytes: ByteArray): String? {
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        val headLen = minOf(bytes.size, 256)
        val headText = if (headLen > 0) {
            String(bytes, 0, headLen, Charsets.ISO_8859_1)
                .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
                .lowercase()
        } else {
            ""
        }

        // Fast-detect SVG before bitmap decoding (BitmapFactory/ImageDecoder cannot decode SVG vectors)
        if (ct == "image/svg+xml" ||
            ct.contains("svg") ||
            headText.startsWith("<svg") ||
            (headText.startsWith("<?xml") && headText.contains("<svg"))
        ) {
            return "SVG"
        }

        // Detect HTML error/challenge pages served with HTTP 200
        if (ct == "text/html" ||
            ct == "application/xhtml+xml" ||
            headText.startsWith("<!doctype html") ||
            headText.startsWith("<html") ||
            headText.startsWith("<head") ||
            headText.startsWith("<body") ||
            headText.startsWith("<script")
        ) {
            return "HTML page"
        }

        if (ct == "application/json" || ct.endsWith("+json")) return "Not an image"
        if (ct.startsWith("video/")) return "Video"
        if (ct.startsWith("audio/")) return "Audio"
        if (ct.startsWith("text/")) return "Not an image"
        if (ct == "application/javascript" || ct == "text/javascript" || ct == "application/pdf") {
            return "Not an image"
        }

        if (isMp4VideoFtyp(bytes)) return "Video"
        if (isKnownRasterMagic(bytes)) return null

        if (ct.startsWith("image/")) {
            return "Unsupported"
        }
        if (headText.startsWith("{") || headText.startsWith("[")) {
            return "Not an image"
        }
        return if (ct.isNotBlank() && ct != "application/octet-stream" && ct != "binary/octet-stream") {
            "Not an image"
        } else {
            "Unsupported"
        }
    }

    private fun isKnownRasterMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // JPEG
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true
        // PNG
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true
        // GIF
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) return true
        // BMP
        if (b0 == 0x42 && b1 == 0x4D) return true
        // TIFF (II or MM)
        if ((b0 == 0x49 && b1 == 0x49 && b2 == 0x2A && b3 == 0x00) ||
            (b0 == 0x4D && b1 == 0x4D && b2 == 0x00 && b3 == 0x2A)
        ) return true
        // ICO / CUR
        if (b0 == 0x00 && b1 == 0x00 && (b2 == 0x01 || b2 == 0x02) && b3 == 0x00) return true
        // WebP: RIFF....WEBP
        if (bytes.size >= 12 &&
            b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
            bytes[8].toInt() and 0xFF == 0x57 &&
            bytes[9].toInt() and 0xFF == 0x45 &&
            bytes[10].toInt() and 0xFF == 0x42 &&
            bytes[11].toInt() and 0xFF == 0x50
        ) return true
        // AVIF / HEIF / HEIC: ....ftyp + image brand
        if (bytes.size >= 12 &&
            bytes[4].toInt() and 0xFF == 0x66 &&
            bytes[5].toInt() and 0xFF == 0x74 &&
            bytes[6].toInt() and 0xFF == 0x79 &&
            bytes[7].toInt() and 0xFF == 0x70
        ) {
            val brand = String(bytes, 8, 4, Charsets.ISO_8859_1).lowercase()
            if (brand in IMAGE_FTYP_BRANDS) return true
        }
        // JPEG XL
        if (b0 == 0xFF && b1 == 0x0A) return true
        if (bytes.size >= 12 &&
            b0 == 0x00 && b1 == 0x00 && b2 == 0x00 && b3 == 0x0C &&
            bytes[4].toInt() and 0xFF == 0x4A &&
            bytes[5].toInt() and 0xFF == 0x58 &&
            bytes[6].toInt() and 0xFF == 0x4C &&
            bytes[7].toInt() and 0xFF == 0x20
        ) return true
        return false
    }

    private fun isMp4VideoFtyp(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isFtyp = bytes[4].toInt() and 0xFF == 0x66 &&
            bytes[5].toInt() and 0xFF == 0x74 &&
            bytes[6].toInt() and 0xFF == 0x79 &&
            bytes[7].toInt() and 0xFF == 0x70
        if (!isFtyp) return false
        val brand = String(bytes, 8, 4, Charsets.ISO_8859_1).lowercase()
        return brand !in IMAGE_FTYP_BRANDS
    }

    private val IMAGE_FTYP_BRANDS = setOf(
        "avif", "avis", "heic", "heix", "hevc", "hevx", "heif", "mif1", "msf1"
    )

    internal fun formatShortFailureReason(
        code: Int?,
        is1015: Boolean,
        throwable: Throwable?
    ): String = when {
        is1015 && code == 429 -> "HTTP 429 (1015)"
        is1015 -> "Error 1015"
        code != null -> "HTTP $code"
        throwable is SocketTimeoutException || throwable?.message?.contains("timeout", true) == true -> "Timeout"
        HttpClientProvider.isConnectionResetError(throwable) -> "Connection reset"
        throwable is ConnectException -> "Connect failed"
        throwable is UnknownHostException -> "DNS error"
        throwable is SSLException -> "SSL error"
        else -> SpriteCropHelper.formatImageLoadError(throwable)
    }
}
