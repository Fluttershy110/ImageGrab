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
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed interface SingleDownloadResult {
    data class Saved(val displayPath: String) : SingleDownloadResult
    data object SkippedDuplicate : SingleDownloadResult
    data class QueuedDownloadManager(val displayPath: String) : SingleDownloadResult
    data class Failed(val reason: String) : SingleDownloadResult
}

class ImageDownloadEngine(
    private val context: Context,
    private val client: OkHttpClient = HttpClientProvider.client
) {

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
                    val effectiveMime = if (!serverMime.isNullOrBlank() && serverMime.startsWith("image/", true)) {
                        serverMime.substringBefore(';').trim()
                    } else targetInfo.mimeType

                    if (!needsTransform) {
                        val finalBytes = body.bytes()
                        if (finalBytes.isEmpty()) return@use HttpResult.HttpError(0, "Empty file")
                        val savedPath = writeBytesToDestination(
                            bytes = finalBytes,
                            fileName = targetInfo.fileName,
                            mimeType = effectiveMime,
                            projectFolder = safeProject,
                            customBaseUri = config.customBaseFolderUri
                        )
                        if (savedPath != null) HttpResult.Success(savedPath)
                        else HttpResult.HttpError(0, "Storage write failed")
                    } else {
                        // Layer 2: Sprite crop + Bitmap resize/re-encode + EXIF orientation
                        val rawBytes = body.bytes()
                        val processed = processBitmap(rawBytes, config, image.cropRect)
                            ?: return@use HttpResult.HttpError(0, "Bitmap decode failed")
                        val savedPath = writeBytesToDestination(
                            bytes = processed.bytes,
                            fileName = targetInfo.fileName,
                            mimeType = processed.mimeType,
                            projectFolder = safeProject,
                            customBaseUri = config.customBaseFolderUri
                        )
                        if (savedPath != null) HttpResult.Success(savedPath)
                        else HttpResult.HttpError(0, "Storage write failed")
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
            // برای 429 مکث را RateLimitGate انجام می‌دهد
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

        // Layer 3: Auto-fallback once without Referer (and fresh WebView cookies) on 403/503 (never blind-retry 429)
        if (httpAttempt is HttpResult.HttpError && httpAttempt.code in listOf(403, 503)) {
            kotlinx.coroutines.delay(if (config.retryMode) 1200L else 450L)
            val (fallbackRes, _) = executeAttempt(includeReferer = false)
            if (fallbackRes is HttpResult.Success) {
                httpAttempt = fallbackRes
            }
        }

        when (httpAttempt) {
            is HttpResult.Success -> SingleDownloadResult.Saved(httpAttempt.path)
            is HttpResult.HttpError -> {
                // Layer 4: Automatic DownloadManager fallback for stubborn CDNs (403, 503, 429, network edge cases)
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

        val copyBuffer = ByteArray(16 * 1024)
        try {
            outputInfo.stream.use { rawOut ->
                BufferedOutputStream(rawOut, 32 * 1024).use { buffered ->
                    ZipOutputStream(buffered).use { zos ->
                        images.forEachIndexed { idx, img ->
                            val target = resolveFilenameAndMime(img, config, idx, images.size)
                            var entryName = target.fileName
                            var suffix = 1
                            while (!usedNames.add(entryName.lowercase())) {
                                val dotIdx = target.fileName.lastIndexOf('.')
                                entryName = if (dotIdx > 0) {
                                    "${target.fileName.substring(0, dotIdx)}_$suffix${target.fileName.substring(dotIdx)}"
                                } else {
                                    "${target.fileName}_$suffix"
                                }
                                suffix++
                            }
                        onProgress(idx, images.size, entryName)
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
                        // Streams directly into ZipOutputStream without keeping full galleries in RAM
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
                                    if (!needsTransform) {
                                        var wroteAny = false
                                        var entryOpened = false
                                        body.byteStream().use { input: InputStream ->
                                            try {
                                                zos.putNextEntry(ZipEntry(entryName))
                                                entryOpened = true
                                                entryWritten = true
                                                while (true) {
                                                    val read = input.read(copyBuffer)
                                                    if (read <= 0) break
                                                    zos.write(copyBuffer, 0, read)
                                                    wroteAny = true
                                                }
                                            } finally {
                                                if (entryOpened) {
                                                    runCatching { zos.closeEntry() }
                                                }
                                            }
                                        }
                                        if (!wroteAny) throw IllegalStateException("Empty body")
                                    } else {
                                        val tmpFile = File.createTempFile("ig_zip_", ".tmp", context.cacheDir)
                                        try {
                                            body.byteStream().use { input ->
                                                FileOutputStream(tmpFile).use { fos ->
                                                    while (true) {
                                                        val read = input.read(copyBuffer)
                                                        if (read <= 0) break
                                                        fos.write(copyBuffer, 0, read)
                                                    }
                                                }
                                            }
                                            val rawBytes = tmpFile.readBytes()
                                            val finalBytes = processBitmap(rawBytes, config, img.cropRect)?.bytes ?: rawBytes
                                            var entryOpened = false
                                            try {
                                                zos.putNextEntry(ZipEntry(entryName))
                                                entryOpened = true
                                                entryWritten = true
                                                zos.write(finalBytes)
                                            } finally {
                                                if (entryOpened) {
                                                    runCatching { zos.closeEntry() }
                                                }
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
                        if (entryResult.isFailure) {
                            val msg = entryResult.exceptionOrNull()?.message.orEmpty()
                            if (msg.contains("403") || msg.contains("503")) {
                                kotlinx.coroutines.delay(HttpClientProvider.exponentialBackoffMs(0, retryMode = config.retryMode))
                                entryResult = streamZipEntry(includeReferer = false)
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

    data class ZipExportResult(
        val displayPath: String?,
        val savedCount: Int,
        val failed: List<Pair<ExtractedImage, String>>
    )

    private data class TargetFileInfo(val fileName: String, val mimeType: String)
    private data class ProcessedBytes(val bytes: ByteArray, val mimeType: String)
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
        val origExt = rawName.substringAfterLast('.', "jpg").lowercase()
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

    private fun processBitmap(
        rawBytes: ByteArray,
        config: DownloadConfig,
        cropRect: SpriteCropRect? = null
    ): ProcessedBytes? {
        var decoded: Bitmap? = null
        var oriented: Bitmap? = null
        var cropped: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            val maxDimensionCap = if (cropRect != null) 8192 else (config.maxWidth.maxWidthPx ?: 4096)
            var sampleSize = 1
            if (srcW > maxDimensionCap || srcH > maxDimensionCap) {
                val halfW = srcW / 2
                val halfH = srcH / 2
                while ((halfW / sampleSize) >= maxDimensionCap || (halfH / sampleSize) >= maxDimensionCap) {
                    sampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null
            oriented = applyExifOrientation(decoded, rawBytes)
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
            val mime = when (format) {
                Bitmap.CompressFormat.PNG -> "image/png"
                Bitmap.CompressFormat.JPEG -> "image/jpeg"
                else -> "image/webp"
            }
            val quality = if (format == Bitmap.CompressFormat.PNG) 100 else config.qualityPreset.quality
            val out = ByteArrayOutputStream()
            scaled.compress(format, quality, out)
            ProcessedBytes(out.toByteArray(), mime)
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

    private fun applyExifOrientation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        val orientation = runCatching {
            val exif = ExifInterface(ByteArrayInputStream(rawBytes))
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

    private fun writeBytesToDestination(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        projectFolder: String,
        customBaseUri: String?
    ): String? {
        // Custom SAF folder selected by user
        if (!customBaseUri.isNullOrBlank()) {
            val rootDoc = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(customBaseUri)) }.getOrNull()
            if (rootDoc != null) {
                val projectDir = rootDoc.findFile(projectFolder) ?: rootDoc.createDirectory(projectFolder)
                val fileDoc = projectDir?.createFile(mimeType, fileName)
                if (fileDoc != null) {
                    context.contentResolver.openOutputStream(fileDoc.uri)?.use { it.write(bytes) }
                    return "${rootDoc.name}/$projectFolder/$fileName"
                }
            }
        }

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
            val wrote = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                true
            }.getOrDefault(false)
            if (wrote) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                "$relativePath/$fileName"
            } else {
                context.contentResolver.delete(uri, null, null)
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
            FileOutputStream(outFile).use { it.write(bytes) }
            "Pictures/ImageGrab/$projectFolder/$fileName"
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
                        context.contentResolver.delete(uri, null, null)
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
