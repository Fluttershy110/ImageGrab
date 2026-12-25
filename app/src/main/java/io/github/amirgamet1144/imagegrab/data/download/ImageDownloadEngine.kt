package io.github.amirgamet1144.imagegrab.data.download

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.data.network.NetworkDiagnosticsHelper
import io.github.amirgamet1144.imagegrab.data.network.RateLimitGate
import io.github.amirgamet1144.imagegrab.domain.model.DownloadConfig
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.FileNamingTemplate
import io.github.amirgamet1144.imagegrab.domain.model.MaxWidthOption
import io.github.amirgamet1144.imagegrab.domain.model.OutputFormat
import io.github.amirgamet1144.imagegrab.domain.model.QualityPreset
import io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed interface SingleDownloadResult {
    data class Saved(val displayPath: String) : SingleDownloadResult
    data object SkippedDuplicate : SingleDownloadResult
    data class QueuedDownloadManager(val displayPath: String) : SingleDownloadResult
    data class Failed(val reason: String) : SingleDownloadResult
}

internal data class DetectedImageFormat(val extension: String, val mimeType: String)

/**
 * Pure-Kotlin magic-byte inspector for validating downloaded image payloads
 * and auto-correcting mismatched file extensions (e.g. WebP/AVIF served at .jpg URLs).
 */
internal object ImageMagicBytes {

    const val HEADER_PEEK_BYTES = 256
    private val KNOWN_IMAGE_EXTS = setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "heic", "heif", "bmp", "ico", "svg", "tif", "tiff")

    fun detect(header: ByteArray, length: Int = header.size): DetectedImageFormat? {
        val len = length.coerceIn(0, header.size)
        if (len < 2) return null

        // JPEG: FF D8 FF
        if (len >= 3 && uByte(header[0]) == 0xFF && uByte(header[1]) == 0xD8 && uByte(header[2]) == 0xFF) {
            return DetectedImageFormat("jpg", "image/jpeg")
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (len >= 8 &&
            uByte(header[0]) == 0x89 && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) {
            return DetectedImageFormat("png", "image/png")
        }
        // GIF: GIF87a / GIF89a
        if (len >= 6 &&
            header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) {
            return DetectedImageFormat("gif", "image/gif")
        }
        // WebP: RIFF....WEBP
        if (len >= 12 &&
            asciiMatch(header, 0, "RIFF") &&
            asciiMatch(header, 8, "WEBP")
        ) {
            return DetectedImageFormat("webp", "image/webp")
        }
        // ISO BMFF (AVIF / HEIC / HEIF): ....ftyp<brand>
        if (len >= 12 && asciiMatch(header, 4, "ftyp")) {
            val brand = String(header, 8, 4, Charsets.ISO_8859_1).lowercase(Locale.ROOT)
            when (brand) {
                "avif", "avis", "avio" -> return DetectedImageFormat("avif", "image/avif")
                "heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1" ->
                    return DetectedImageFormat("heic", "image/heic")
            }
        }
        // BMP: BM
        if (header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
            return DetectedImageFormat("bmp", "image/bmp")
        }
        // TIFF: II*\0 or MM\0*
        if (len >= 4 && (
                (header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte() && uByte(header[2]) == 0x2A && uByte(header[3]) == 0x00) ||
                    (header[0] == 'M'.code.toByte() && header[1] == 'M'.code.toByte() && uByte(header[2]) == 0x00 && uByte(header[3]) == 0x2A)
                )
        ) {
            return DetectedImageFormat("tiff", "image/tiff")
        }
        // ICO: 00 00 01 00
        if (len >= 4 && uByte(header[0]) == 0x00 && uByte(header[1]) == 0x00 && uByte(header[2]) == 0x01 && uByte(header[3]) == 0x00) {
            return DetectedImageFormat("ico", "image/x-icon")
        }
        // SVG text XML
        val headText = headAscii(header, len)
        if (headText.startsWith("<svg") || (headText.startsWith("<?xml") && headText.contains("<svg"))) {
            return DetectedImageFormat("svg", "image/svg+xml")
        }
        return null
    }

    /**
     * Validates that the payload is genuinely an image rather than an HTML/JSON/text error page.
     * Returns the detected [DetectedImageFormat] when valid, or null when clearly not an image.
     */
    fun validatePayload(
        contentType: String?,
        header: ByteArray,
        length: Int = header.size
    ): DetectedImageFormat? {
        val len = length.coerceIn(0, header.size)
        if (len == 0) return null

        // Strong match: real magic bytes always win over server headers
        detect(header, len)?.let { return it }

        val ct = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val headText = headAscii(header, len)
        val looksLikeErrorMarkup =
            headText.startsWith("<!doctype") ||
                headText.startsWith("<html") ||
                headText.startsWith("<head") ||
                headText.startsWith("<body") ||
                headText.startsWith("<script") ||
                headText.startsWith("<title") ||
                headText.startsWith("<?php") ||
                headText.startsWith("{") ||
                headText.startsWith("[") ||
                headText.startsWith("error") ||
                headText.startsWith("access denied") ||
                headText.startsWith("403 forbidden") ||
                headText.startsWith("404 not found")

        if (looksLikeErrorMarkup) return null
        if (ct == "text/html" || ct == "application/xhtml+xml" || ct == "application/json" || ct.startsWith("text/")) {
            return null
        }

        // Accept rare valid image/* formats only when the Content-Type explicitly promises an image
        if (ct.startsWith("image/")) {
            val subtype = ct.removePrefix("image/").substringBefore('+').trim()
            val mappedExt = when (subtype) {
                "jpeg" -> "jpg"
                "x-icon", "vnd.microsoft.icon" -> "ico"
                "svg" -> "svg"
                "x-ms-bmp" -> "bmp"
                else -> subtype.replace(Regex("[^a-z0-9]"), "").ifBlank { "jpg" }
            }
            return DetectedImageFormat(mappedExt, ct)
        }
        return null
    }

    fun replaceExtension(fileName: String, newExt: String): String {
        val cleanExt = newExt.trim().trimStart('.').lowercase(Locale.ROOT)
        if (cleanExt.isBlank()) return fileName
        val dotIdx = fileName.lastIndexOf('.')
        if (dotIdx <= 0) return "$fileName.$cleanExt"
        val currentExt = fileName.substring(dotIdx + 1).lowercase(Locale.ROOT)
        if (currentExt == cleanExt || (currentExt == "jpeg" && cleanExt == "jpg")) {
            return fileName
        }
        return if (currentExt in KNOWN_IMAGE_EXTS) {
            "${fileName.substring(0, dotIdx)}.$cleanExt"
        } else {
            "$fileName.$cleanExt"
        }
    }

    fun computeSafeSampleSize(srcW: Int, srcH: Int, maxDimensionCap: Int, maxPixels: Long = 16_000_000L): Int {
        if (srcW <= 0 || srcH <= 0) return 1
        var sample = 1
        while (
            (srcW / sample) > maxDimensionCap ||
            (srcH / sample) > maxDimensionCap ||
            ((srcW / sample).toLong() * (srcH / sample).toLong()) > maxPixels
        ) {
            sample *= 2
            if (sample >= 64) break
        }
        return sample.coerceAtLeast(1)
    }

    private fun uByte(b: Byte): Int = b.toInt() and 0xFF

    private fun asciiMatch(buf: ByteArray, offset: Int, token: String): Boolean {
        if (offset + token.length > buf.size) return false
        for (i in token.indices) {
            if (buf[offset + i] != token[i].code.toByte()) return false
        }
        return true
    }

    private fun headAscii(header: ByteArray, length: Int): String {
        val headLen = minOf(length, HEADER_PEEK_BYTES)
        return String(header, 0, headLen, Charsets.ISO_8859_1)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            .lowercase(Locale.ROOT)
    }
}

class ImageDownloadEngine(
    private val context: Context,
    private val client: OkHttpClient = HttpClientProvider.client
) {

    companion object {
        private const val STREAM_BUFFER_BYTES = 32 * 1024
        private const val MAX_SAFE_DECODE_PIXELS = 16_000_000L
        private const val ERROR_NOT_AN_IMAGE = "Not an image"
    }

    suspend fun downloadSingleImage(
        image: ExtractedImage,
        config: DownloadConfig,
        index: Int,
        totalCount: Int = 100
    ): SingleDownloadResult = withContext(Dispatchers.IO) {
        val safeProject = UrlUtils.sanitizeFolderName(config.projectName, "ImageGrab")
        val targetInfo = resolveFilenameAndMime(image, config, index, totalCount)

        if (config.skipDuplicates && existsInProjectFolder(safeProject, targetInfo.fileName, config.customBaseFolderUri)) {
            return@withContext SingleDownloadResult.SkippedDuplicate
        }

        val needsTransform = image.cropRect != null ||
            config.qualityPreset != QualityPreset.ORIGINAL ||
            config.maxWidth != MaxWidthOption.ORIGINAL ||
            config.outputFormat != OutputFormat.ORIGINAL

        // Layer 1: Direct OkHttp Streaming with configured headers, timeout, Retry-After, and exponential backoff
        val prefs = HttpClientProvider.currentPrefs
        val okClient = HttpClientProvider.clientForUrl(image.url, prefs.deepScanTimeoutSec)
        val fallbackClient = HttpClientProvider.http1FallbackClientForUrl(image.url, prefs.deepScanTimeoutSec)
        val effectiveRetries = if (config.retryMode) maxOf(prefs.maxRetries, 3) else prefs.maxRetries
        val totalAttempts = effectiveRetries.coerceIn(0, 5) + 1
        val streamBuffer = ByteArray(STREAM_BUFFER_BYTES)

        suspend fun executeAttempt(
            includeReferer: Boolean,
            forceHttp1Close: Boolean = HttpClientProvider.forceHttp1SafeMode
        ): Pair<HttpResult, String?> {
            HttpClientProvider.syncWebViewCookiesForUrl(image.url)
            val baseRequest = HttpClientProvider.buildRequest(
                url = image.url,
                referer = image.referer,
                accept = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                includeReferer = includeReferer
            )
            val request = if (forceHttp1Close) HttpClientProvider.withConnectionClose(baseRequest) else baseRequest
            val activeClient = if (forceHttp1Close) fallbackClient else okClient
            var retryAfter: String? = null
            if (!RateLimitGate.awaitTurn(image.url)) {
                return HttpResult.HttpError(429, RateLimitGate.GIVE_UP_MESSAGE) to null
            }
            val result = try {
                activeClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        retryAfter = response.header("Retry-After")
                        NetworkDiagnosticsHelper.inspect(response)?.let { limit ->
                            RateLimitGate.onLimited(image.url, limit)
                            return@use HttpResult.HttpError(429, "HTTP 429")
                        }
                        return@use HttpResult.HttpError(response.code, "HTTP ${response.code}")
                    }
                    RateLimitGate.onSuccess(image.url)
                    val body = response.body ?: return@use HttpResult.HttpError(0, "Empty response")
                    val serverMime = response.header("Content-Type")

                    val tmpFile = File.createTempFile("ig_dl_", ".tmp", context.cacheDir)
                    try {
                        var totalWritten = 0L
                        body.byteStream().use { input ->
                            FileOutputStream(tmpFile).use { fos ->
                                while (true) {
                                    val read = input.read(streamBuffer)
                                    if (read <= 0) break
                                    fos.write(streamBuffer, 0, read)
                                    totalWritten += read
                                }
                                fos.flush()
                            }
                        }
                        if (totalWritten <= 0L) {
                            return@use HttpResult.HttpError(0, "Empty file")
                        }

                        // Real magic-byte validation to reject HTML error pages / non-image payloads
                        val (header, headerLen) = readFileHeader(tmpFile, ImageMagicBytes.HEADER_PEEK_BYTES)
                        val detected = ImageMagicBytes.validatePayload(serverMime, header, headerLen)
                            ?: return@use HttpResult.HttpError(0, ERROR_NOT_AN_IMAGE)

                        val correctedName = if (config.outputFormat == OutputFormat.ORIGINAL) {
                            ImageMagicBytes.replaceExtension(targetInfo.fileName, detected.extension)
                        } else {
                            targetInfo.fileName
                        }
                        val correctedMime = if (config.outputFormat == OutputFormat.ORIGINAL) {
                            detected.mimeType
                        } else {
                            targetInfo.mimeType
                        }

                        if (!needsTransform) {
                            val savedPath = writeFileToDestination(
                                sourceFile = tmpFile,
                                fileName = correctedName,
                                mimeType = correctedMime,
                                projectFolder = safeProject,
                                customBaseUri = config.customBaseFolderUri,
                                buffer = streamBuffer
                            )
                            if (savedPath != null) HttpResult.Success(savedPath)
                            else HttpResult.HttpError(0, "Storage write failed")
                        } else {
                            // Layer 2: OOM-safe Sprite crop + Bitmap resize/re-encode + EXIF orientation
                            val processed = processBitmapFromFile(tmpFile, config, image.cropRect)
                            val savedPath = if (processed != null) {
                                val outName = if (config.outputFormat == OutputFormat.ORIGINAL) {
                                    ImageMagicBytes.replaceExtension(targetInfo.fileName, processed.extension)
                                } else {
                                    targetInfo.fileName
                                }
                                writeBytesToDestination(
                                    bytes = processed.bytes,
                                    fileName = outName,
                                    mimeType = processed.mimeType,
                                    projectFolder = safeProject,
                                    customBaseUri = config.customBaseFolderUri
                                )
                            } else {
                                // Graceful OOM / unsupported format fallback: save unmodified original file
                                writeFileToDestination(
                                    sourceFile = tmpFile,
                                    fileName = ImageMagicBytes.replaceExtension(targetInfo.fileName, detected.extension),
                                    mimeType = detected.mimeType,
                                    projectFolder = safeProject,
                                    customBaseUri = config.customBaseFolderUri,
                                    buffer = streamBuffer
                                )
                            }
                            if (savedPath != null) HttpResult.Success(savedPath)
                            else HttpResult.HttpError(0, "Storage write failed")
                        }
                    } finally {
                        if (tmpFile.exists()) tmpFile.delete()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Throwable) {
                if (!forceHttp1Close && HttpClientProvider.isConnectionResetError(ex)) {
                    return executeAttempt(includeReferer = includeReferer, forceHttp1Close = true)
                }
                HttpResult.HttpError(-1, ex.localizedMessage ?: "Network error")
            }
            return result to retryAfter
        }

        var httpAttempt: HttpResult = HttpResult.HttpError(-1, "Network error")
        for (attempt in 0 until totalAttempts) {
            val (result, retryAfter) = executeAttempt(includeReferer = true)
            httpAttempt = result
            if (httpAttempt is HttpResult.Success) break
            val code = (httpAttempt as HttpResult.HttpError).code
            val isTransient = code in listOf(429, 500, 502, 503, 504, -1)
            if (!isTransient) break
            if (code != 429 && attempt < totalAttempts - 1) {
                kotlinx.coroutines.delay(
                    HttpClientProvider.exponentialBackoffMs(
                        attempt = attempt,
                        retryAfterHeader = retryAfter,
                        retryMode = config.retryMode
                    )
                )
            }
        }

        // Layer 3: Smart auto-fallback once with HTTP/1.1 + Connection: close and without Referer on 403/503/reset
        if (httpAttempt is HttpResult.HttpError && httpAttempt.code in listOf(403, 503, -1)) {
            kotlinx.coroutines.delay(if (config.retryMode) 1200L else 450L)
            val (fallbackRes, _) = executeAttempt(includeReferer = false, forceHttp1Close = true)
            if (fallbackRes is HttpResult.Success) {
                httpAttempt = fallbackRes
            }
        }

        when (httpAttempt) {
            is HttpResult.Success -> SingleDownloadResult.Saved(httpAttempt.path)
            is HttpResult.HttpError -> {
                // Layer 4: Automatic DownloadManager fallback for stubborn CDNs (403, 503, network edge cases)
                val dmFallback = if (!needsTransform && (httpAttempt.code in listOf(403, 503, -1))) {
                    enqueueViaDownloadManager(image, safeProject, targetInfo.fileName, targetInfo.mimeType)
                } else false

                if (dmFallback) {
                    SingleDownloadResult.QueuedDownloadManager("Pictures/ImageGrab/$safeProject/${targetInfo.fileName}")
                } else {
                    SingleDownloadResult.Failed(httpAttempt.reason)
                }
            }
        }
    }

    suspend fun exportProjectAsZip(
        images: List<ExtractedImage>,
        config: DownloadConfig,
        onProgress: (completed: Int, total: Int, currentName: String) -> Unit
    ): ZipExportResult = withContext(Dispatchers.IO) {
        val safeProject = UrlUtils.sanitizeFolderName(config.projectName, "ImageGrab")
        val zipFileName = "$safeProject.zip"
        val failed = mutableListOf<Pair<ExtractedImage, String>>()
        var saved = 0
        val usedNames = HashSet<String>()

        val outputInfo = openZipOutputStream(zipFileName, config.customBaseFolderUri)
            ?: return@withContext ZipExportResult(null, 0, images.map { it to "Cannot create ZIP file" })

        val copyBuffer = ByteArray(STREAM_BUFFER_BYTES)

        fun reserveUniqueEntryName(rawName: String): String {
            var candidate = rawName
            var suffix = 1
            while (!usedNames.add(candidate.lowercase(Locale.ROOT))) {
                val dotIdx = rawName.lastIndexOf('.')
                candidate = if (dotIdx > 0) {
                    "${rawName.substring(0, dotIdx)}_$suffix${rawName.substring(dotIdx)}"
                } else {
                    "${rawName}_$suffix"
                }
                suffix++
            }
            return candidate
        }

        try {
            outputInfo.stream.use { rawOut ->
                BufferedOutputStream(rawOut, STREAM_BUFFER_BYTES).use { buffered ->
                    ZipOutputStream(buffered).use { zos ->
                        images.forEachIndexed { idx, img ->
                            val target = resolveFilenameAndMime(img, config, idx, images.size)
                            onProgress(idx, images.size, target.fileName)
                            if (idx > 0 && config.downloadDelayMs > 0) {
                                kotlinx.coroutines.delay(config.downloadDelayMs.coerceIn(0, 2000).toLong())
                            }

                            val okClient = HttpClientProvider.clientForUrl(img.url, HttpClientProvider.currentPrefs.deepScanTimeoutSec)
                            val fallbackClient = HttpClientProvider.http1FallbackClientForUrl(img.url, HttpClientProvider.currentPrefs.deepScanTimeoutSec)
                            val needsTransform = img.cropRect != null ||
                                config.qualityPreset != QualityPreset.ORIGINAL ||
                                config.maxWidth != MaxWidthOption.ORIGINAL ||
                                config.outputFormat != OutputFormat.ORIGINAL

                            var entryWritten = false

                            // Streams directly into ZipOutputStream using 32 KB chunks — zero full-gallery RAM usage
                            suspend fun streamZipEntry(
                                includeReferer: Boolean,
                                forceHttp1Close: Boolean = HttpClientProvider.forceHttp1SafeMode
                            ): Result<Unit> {
                                val baseReq = HttpClientProvider.buildRequest(
                                    url = img.url,
                                    referer = img.referer,
                                    accept = "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
                                    includeReferer = includeReferer
                                )
                                val req = if (forceHttp1Close) HttpClientProvider.withConnectionClose(baseReq) else baseReq
                                val activeClient = if (forceHttp1Close) fallbackClient else okClient
                                if (!RateLimitGate.awaitTurn(img.url)) {
                                    return Result.failure(IllegalStateException(RateLimitGate.GIVE_UP_MESSAGE))
                                }
                                return try {
                                    activeClient.newCall(req).execute().use { res ->
                                        NetworkDiagnosticsHelper.inspect(res)?.let { limit ->
                                            RateLimitGate.onLimited(img.url, limit)
                                            throw IllegalStateException("HTTP 429")
                                        }
                                        if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                                        RateLimitGate.onSuccess(img.url)
                                        val body = res.body ?: throw IllegalStateException("Empty body")
                                        val serverMime = res.header("Content-Type")

                                        if (!needsTransform) {
                                            // Peek header magic bytes before creating the ZipEntry
                                            val headerBuf = ByteArray(ImageMagicBytes.HEADER_PEEK_BYTES)
                                            PushbackInputStream(body.byteStream(), ImageMagicBytes.HEADER_PEEK_BYTES).use { pin ->
                                                val peeked = readUpTo(pin, headerBuf)
                                                if (peeked <= 0) throw IllegalStateException("Empty body")
                                                val detected = ImageMagicBytes.validatePayload(serverMime, headerBuf, peeked)
                                                    ?: throw IllegalStateException(ERROR_NOT_AN_IMAGE)
                                                pin.unread(headerBuf, 0, peeked)

                                                val correctedName = if (config.outputFormat == OutputFormat.ORIGINAL) {
                                                    ImageMagicBytes.replaceExtension(target.fileName, detected.extension)
                                                } else {
                                                    target.fileName
                                                }
                                                val entryName = reserveUniqueEntryName(correctedName)
                                                var entryOpened = false
                                                try {
                                                    zos.putNextEntry(ZipEntry(entryName))
                                                    entryOpened = true
                                                    entryWritten = true
                                                    while (true) {
                                                        val read = pin.read(copyBuffer)
                                                        if (read <= 0) break
                                                        zos.write(copyBuffer, 0, read)
                                                    }
                                                } finally {
                                                    if (entryOpened) {
                                                        runCatching { zos.closeEntry() }
                                                    }
                                                }
                                            }
                                        } else {
                                            val tmpFile = File.createTempFile("ig_zip_", ".tmp", context.cacheDir)
                                            try {
                                                var totalBytes = 0L
                                                body.byteStream().use { input ->
                                                    FileOutputStream(tmpFile).use { fos ->
                                                        while (true) {
                                                            val read = input.read(copyBuffer)
                                                            if (read <= 0) break
                                                            fos.write(copyBuffer, 0, read)
                                                            totalBytes += read
                                                        }
                                                        fos.flush()
                                                    }
                                                }
                                                if (totalBytes <= 0L) throw IllegalStateException("Empty body")

                                                val (header, headerLen) = readFileHeader(tmpFile, ImageMagicBytes.HEADER_PEEK_BYTES)
                                                val detected = ImageMagicBytes.validatePayload(serverMime, header, headerLen)
                                                    ?: throw IllegalStateException(ERROR_NOT_AN_IMAGE)

                                                val processed = processBitmapFromFile(tmpFile, config, img.cropRect)
                                                if (processed != null) {
                                                    val outName = if (config.outputFormat == OutputFormat.ORIGINAL) {
                                                        ImageMagicBytes.replaceExtension(target.fileName, processed.extension)
                                                    } else {
                                                        target.fileName
                                                    }
                                                    val entryName = reserveUniqueEntryName(outName)
                                                    var entryOpened = false
                                                    try {
                                                        zos.putNextEntry(ZipEntry(entryName))
                                                        entryOpened = true
                                                        entryWritten = true
                                                        zos.write(processed.bytes)
                                                    } finally {
                                                        if (entryOpened) {
                                                            runCatching { zos.closeEntry() }
                                                        }
                                                    }
                                                } else {
                                                    // Zero-RAM streaming fallback from temp file directly into ZipOutputStream
                                                    val correctedName = ImageMagicBytes.replaceExtension(target.fileName, detected.extension)
                                                    val entryName = reserveUniqueEntryName(correctedName)
                                                    entryWritten = streamFileIntoZip(tmpFile, zos, entryName, copyBuffer)
                                                }
                                            } finally {
                                                if (tmpFile.exists()) tmpFile.delete()
                                            }
                                        }
                                        Result.success(Unit)
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (ex: Throwable) {
                                    if (!entryWritten && !forceHttp1Close && HttpClientProvider.isConnectionResetError(ex)) {
                                        streamZipEntry(includeReferer = includeReferer, forceHttp1Close = true)
                                    } else {
                                        Result.failure(ex)
                                    }
                                }
                            }

                            var entryResult = streamZipEntry(includeReferer = true)
                            var limitRetries = 0
                            while (entryResult.exceptionOrNull()?.message == "HTTP 429" &&
                                limitRetries++ < 3 && !RateLimitGate.isExhausted(img.url)
                            ) {
                                entryResult = streamZipEntry(includeReferer = true)
                            }
                            if (entryResult.isFailure && !entryWritten) {
                                val msg = entryResult.exceptionOrNull()?.message.orEmpty()
                                if (msg.contains("403") || msg.contains("503")) {
                                    kotlinx.coroutines.delay(HttpClientProvider.exponentialBackoffMs(0, retryMode = config.retryMode))
                                    entryResult = streamZipEntry(includeReferer = false, forceHttp1Close = true)
                                }
                            }

                            entryResult.onSuccess {
                                saved++
                            }.onFailure { err ->
                                failed.add(img to (err.localizedMessage ?: "Download failed"))
                            }
                        }
                        zos.flush()
                    }
                }
            }
            outputInfo.onComplete(true)
            ZipExportResult(outputInfo.displayPath, saved, failed)
        } catch (ce: CancellationException) {
            outputInfo.onComplete(false)
            throw ce
        } catch (t: Throwable) {
            outputInfo.onComplete(false)
            val remaining = images.drop((saved + failed.size).coerceAtMost(images.size))
            ZipExportResult(null, saved, failed + remaining.map { it to (t.localizedMessage ?: "ZIP error") })
        }
    }

    private fun streamFileIntoZip(
        file: File,
        zos: ZipOutputStream,
        entryName: String,
        buffer: ByteArray
    ): Boolean {
        var entryOpened = false
        FileInputStream(file).use { fis ->
            try {
                zos.putNextEntry(ZipEntry(entryName))
                entryOpened = true
                while (true) {
                    val read = fis.read(buffer)
                    if (read <= 0) break
                    zos.write(buffer, 0, read)
                }
            } finally {
                if (entryOpened) {
                    runCatching { zos.closeEntry() }
                }
            }
        }
        return entryOpened
    }

    private fun readUpTo(input: InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val read = input.read(dest, total, dest.size - total)
            if (read <= 0) break
            total += read
        }
        return total
    }

    private fun readFileHeader(file: File, maxBytes: Int): Pair<ByteArray, Int> {
        val buf = ByteArray(maxBytes)
        val count = runCatching {
            FileInputStream(file).use { fis -> readUpTo(fis, buf) }
        }.getOrDefault(0)
        return buf to count
    }

    data class ZipExportResult(
        val displayPath: String?,
        val savedCount: Int,
        val failed: List<Pair<ExtractedImage, String>>
    )

    private data class TargetFileInfo(val fileName: String, val mimeType: String)
    private data class ProcessedBytes(val bytes: ByteArray, val mimeType: String, val extension: String)
    private sealed interface HttpResult {
        data class Success(val path: String) : HttpResult
        data class HttpError(val code: Int, val reason: String) : HttpResult
    }

    private fun resolveFilenameAndMime(
        image: ExtractedImage,
        config: DownloadConfig,
        index: Int,
        totalCount: Int = 100
    ): TargetFileInfo {
        val rawName = UrlUtils.sanitizeFileName(image.filename, "image_${index + 1}.jpg")
        val baseName = rawName.substringBeforeLast('.').ifBlank { "image_${index + 1}" }
        val origExt = rawName.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
        val finalExt = config.outputFormat.extension ?: origExt
        val finalMime = config.outputFormat.mimeType ?: UrlUtils.mimeForExtension(finalExt)
        val safeProject = UrlUtils.sanitizeFolderName(config.projectName, "ImageGrab")
        val digits = config.zeroPadWidth.resolveDigits(totalCount.coerceAtLeast(1))
        val padded = (index + 1).toString().padStart(digits, '0')
        val fileName = when (config.fileNamingTemplate) {
            FileNamingTemplate.ORIGINAL -> "$baseName.$finalExt"
            FileNamingTemplate.SEQUENTIAL -> "$padded.$finalExt"
            FileNamingTemplate.PROJECT_SEQUENTIAL -> "${safeProject}_$padded.$finalExt"
            FileNamingTemplate.INDEX_ORIGINAL -> "${padded}_$baseName.$finalExt"
            FileNamingTemplate.CUSTOM -> {
                val domain = UrlUtils.extractDomain(image.pageUrl ?: image.referer ?: image.url)
                io.github.amirgamet1144.imagegrab.domain.model.FilenameTemplateFormatter.format(
                    pattern = config.customFileNamePattern,
                    domain = domain,
                    title = config.projectName,
                    width = image.width,
                    height = image.height,
                    index = index,
                    totalCount = totalCount,
                    zeroPadWidth = config.zeroPadWidth,
                    extension = finalExt,
                    fallbackBase = baseName
                ).fileName
            }
        }
        return TargetFileInfo(fileName = fileName, mimeType = finalMime)
    }

    /**
     * OOM-safe bitmap processor decoding directly from a file on disk using a
     * pixel-budget power-of-2 inSampleSize. Returns null on OOM or unsupported format
     * so callers cleanly fall back to saving the original unmodified file bytes.
     */
    private fun processBitmapFromFile(
        sourceFile: File,
        config: DownloadConfig,
        cropRect: SpriteCropRect? = null
    ): ProcessedBytes? {
        var decoded: Bitmap? = null
        var oriented: Bitmap? = null
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            val maxDimensionCap = if (cropRect != null) 8192 else (config.maxWidth.maxWidthPx ?: 4096)
            val sampleSize = ImageMagicBytes.computeSafeSampleSize(
                srcW = srcW,
                srcH = srcH,
                maxDimensionCap = maxDimensionCap,
                maxPixels = MAX_SAFE_DECODE_PIXELS
            )
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOpts) ?: return null
            oriented = applyExifOrientation(decoded, sourceFile)
            cropped = if (cropRect != null) {
                val scaledCrop = if (!cropRect.isNormalized && sampleSize > 1) {
                    cropRect.copy(
                        x = cropRect.x / sampleSize,
                        y = cropRect.y / sampleSize,
                        width = cropRect.width / sampleSize,
                        height = cropRect.height / sampleSize
                    )
                } else cropRect
                SpriteCropHelper.cropBitmap(oriented, scaledCrop)
            } else oriented
            scaled = scaleIfNeeded(cropped, config.maxWidth.maxWidthPx)

            val format = when (config.outputFormat) {
                OutputFormat.PNG -> Bitmap.CompressFormat.PNG
                OutputFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                OutputFormat.JPG, OutputFormat.ORIGINAL -> Bitmap.CompressFormat.JPEG
            }
            val (mime, ext) = when (format) {
                Bitmap.CompressFormat.PNG -> "image/png" to "png"
                Bitmap.CompressFormat.JPEG -> "image/jpeg" to "jpg"
                else -> "image/webp" to "webp"
            }
            val quality = if (format == Bitmap.CompressFormat.PNG) 100 else config.qualityPreset.quality
            val out = ByteArrayOutputStream()
            scaled.compress(format, quality, out)
            ProcessedBytes(out.toByteArray(), mime, ext)
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            if (scaled != null && scaled !== cropped && !scaled.isRecycled) scaled.recycle()
            if (cropped != null && cropped !== oriented && !cropped.isRecycled) cropped.recycle()
            if (oriented != null && oriented !== decoded && !oriented.isRecycled) oriented.recycle()
            if (decoded != null && !decoded.isRecycled) decoded.recycle()
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, sourceFile: File): Bitmap {
        val orientation = runCatching {
            val exif = ExifInterface(sourceFile.absolutePath)
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleIfNeeded(bitmap: Bitmap, maxWidthPx: Int?): Bitmap {
        if (maxWidthPx == null || bitmap.width <= maxWidthPx) return bitmap
        val ratio = maxWidthPx.toFloat() / bitmap.width.toFloat()
        val targetHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, maxWidthPx, targetHeight, true)
    }

    private fun existsInProjectFolder(
        projectFolder: String,
        fileName: String,
        customBaseUri: String?
    ): Boolean {
        if (!customBaseUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(customBaseUri)) }.getOrNull()
            val sub = rootDoc?.findFile(projectFolder)
            return sub?.findFile(fileName) != null
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${Environment.DIRECTORY_PICTURES}/ImageGrab/$projectFolder/"
            val projection = arrayOf(MediaStore.Images.Media._ID)
            val selection = "${MediaStore.Images.Media.DISPLAY_NAME} = ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ?"
            val args = arrayOf(fileName, relPath)
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                null
            )?.use { cursor -> cursor.count > 0 } ?: false
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "ImageGrab/$projectFolder"
            )
            File(dir, fileName).exists()
        }
    }

    private fun writeFileToDestination(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        projectFolder: String,
        customBaseUri: String?,
        buffer: ByteArray
    ): String? {
        return writeToDestination(fileName, mimeType, projectFolder, customBaseUri) { out ->
            FileInputStream(sourceFile).use { fis ->
                while (true) {
                    val read = fis.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                }
                out.flush()
            }
        }
    }

    private fun writeBytesToDestination(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        projectFolder: String,
        customBaseUri: String?
    ): String? {
        return writeToDestination(fileName, mimeType, projectFolder, customBaseUri) { out ->
            out.write(bytes)
            out.flush()
        }
    }

    private fun writeToDestination(
        fileName: String,
        mimeType: String,
        projectFolder: String,
        customBaseUri: String?,
        writer: (OutputStream) -> Unit
    ): String? {
        // Custom SAF folder selected by user
        if (!customBaseUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(customBaseUri)) }.getOrNull()
            if (rootDoc != null) {
                val projectDir = rootDoc.findFile(projectFolder) ?: rootDoc.createDirectory(projectFolder)
                val fileDoc = projectDir?.createFile(mimeType, fileName)
                if (fileDoc != null) {
                    val ok = runCatching {
                        context.contentResolver.openOutputStream(fileDoc.uri)?.use { out ->
                            BufferedOutputStream(out, STREAM_BUFFER_BYTES).use(writer)
                        } != null
                    }.getOrDefault(false)
                    if (ok) {
                        return "${rootDoc.name}/$projectFolder/$fileName"
                    } else {
                        runCatching { fileDoc.delete() }
                        return null
                    }
                }
            }
        }

        // Atomic MediaStore write with IS_PENDING = 1 -> 0 (deleted on any error/cancel)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_PICTURES}/ImageGrab/$projectFolder"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val wrote = try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    BufferedOutputStream(out, STREAM_BUFFER_BYTES).use(writer)
                } != null
            } catch (ce: CancellationException) {
                runCatching { context.contentResolver.delete(uri, null, null) }
                throw ce
            } catch (_: Throwable) {
                false
            }
            if (wrote) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                "$relativePath/$fileName"
            } else {
                runCatching { context.contentResolver.delete(uri, null, null) }
                null
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "ImageGrab/$projectFolder"
            )
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            val wrote = try {
                FileOutputStream(outFile).use { fos ->
                    BufferedOutputStream(fos, STREAM_BUFFER_BYTES).use(writer)
                }
                true
            } catch (ce: CancellationException) {
                if (outFile.exists()) outFile.delete()
                throw ce
            } catch (_: Throwable) {
                if (outFile.exists()) outFile.delete()
                false
            }
            if (wrote) "Pictures/ImageGrab/$projectFolder/$fileName" else null
        }
    }

    private fun enqueueViaDownloadManager(
        image: ExtractedImage,
        projectFolder: String,
        fileName: String,
        mimeType: String
    ): Boolean {
        return runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return false
            val request = DownloadManager.Request(Uri.parse(image.url)).apply {
                setTitle(fileName)
                setMimeType(mimeType)
                addRequestHeader("User-Agent", HttpClientProvider.resolveUserAgentForUrl(image.url))
                if (HttpClientProvider.currentPrefs.sendRefererHeader && !image.referer.isNullOrBlank()) {
                    addRequestHeader("Referer", image.referer)
                }
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_PICTURES,
                    "ImageGrab/$projectFolder/$fileName"
                )
            }
            dm.enqueue(request)
            true
        }.getOrDefault(false)
    }

    private data class ZipOutputHandle(
        val stream: OutputStream,
        val displayPath: String,
        val onComplete: (success: Boolean) -> Unit
    )

    private fun openZipOutputStream(zipFileName: String, customBaseUri: String? = null): ZipOutputHandle? {
        if (!customBaseUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(customBaseUri)) }.getOrNull()
            if (rootDoc != null) {
                val zipDoc = rootDoc.createFile("application/zip", zipFileName)
                if (zipDoc != null) {
                    val stream = context.contentResolver.openOutputStream(zipDoc.uri)
                    if (stream != null) {
                        return ZipOutputHandle(
                            stream = stream,
                            displayPath = "${rootDoc.name}/$zipFileName",
                            onComplete = { ok -> if (!ok) runCatching { zipDoc.delete() } }
                        )
                    } else {
                        runCatching { zipDoc.delete() }
                    }
                }
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/ImageGrab"
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, zipFileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return null
            val stream = context.contentResolver.openOutputStream(uri) ?: run {
                context.contentResolver.delete(uri, null, null)
                return null
            }
            ZipOutputHandle(
                stream = stream,
                displayPath = "$relativePath/$zipFileName",
                onComplete = { ok ->
                    if (ok) {
                        val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                        context.contentResolver.update(uri, done, null, null)
                    } else {
                        runCatching { context.contentResolver.delete(uri, null, null) }
                    }
                }
            )
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "ImageGrab"
            )
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, zipFileName)
            ZipOutputHandle(
                stream = FileOutputStream(outFile),
                displayPath = "Downloads/ImageGrab/$zipFileName",
                onComplete = { ok -> if (!ok && outFile.exists()) outFile.delete() }
            )
        }
    }
}
