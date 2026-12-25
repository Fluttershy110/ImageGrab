package io.github.amirgamet1144.imagegrab.data.extraction

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

data class DHashDedupResult(
    val keptIds: Set<String>,
    val hiddenCount: Int,
    val duplicateGroups: Int
)

/**
 * Lightweight pure-Kotlin 64-bit perceptual difference hash (dHash) helper.
 * Compares adjacent horizontal pixel gradients on a 9×8 grayscale grid.
 */
object ImageHashHelper {

    const val HASH_WIDTH = 9
    const val HASH_HEIGHT = 8
    const val DEFAULT_MAX_HAMMING_DISTANCE = 5

    /**
     * Pure-Kotlin 64-bit dHash from a 9×8 array of luminance values (row-major, length >= 72).
     */
    fun computeDHashFromLuminance(luminance9x8: IntArray): Long {
        if (luminance9x8.size < HASH_WIDTH * HASH_HEIGHT) return 0L
        var hash = 0L
        var bit = 0
        for (y in 0 until HASH_HEIGHT) {
            val rowStart = y * HASH_WIDTH
            for (x in 0 until (HASH_WIDTH - 1)) {
                if (luminance9x8[rowStart + x] > luminance9x8[rowStart + x + 1]) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        return hash
    }

    /**
     * Computes a 64-bit dHash from any Android Bitmap by downsampling to 9×8 grayscale.
     */
    fun computeDHash(bitmap: Bitmap): Long {
        var scaled: Bitmap? = null
        return try {
            val target = if (bitmap.width == HASH_WIDTH && bitmap.height == HASH_HEIGHT) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, HASH_WIDTH, HASH_HEIGHT, true).also { scaled = it }
            }
            val lum = IntArray(HASH_WIDTH * HASH_HEIGHT)
            for (y in 0 until HASH_HEIGHT) {
                for (x in 0 until HASH_WIDTH) {
                    val px = target.getPixel(x, y)
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    // Fast integer Rec.601 luminance
                    lum[y * HASH_WIDTH + x] = (r * 299 + g * 587 + b * 114) / 1000
                }
            }
            computeDHashFromLuminance(lum)
        } finally {
            if (scaled != null && scaled !== bitmap && scaled?.isRecycled == false) {
                scaled?.recycle()
            }
        }
    }

    /**
     * Computes Hamming distance between two 64-bit dHashes.
     */
    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /**
     * Fetches a tiny thumbnail on Dispatchers.IO and computes its 64-bit dHash.
     * Prefers previewUrl / fallbackThumbnailUrl to keep bandwidth and RAM tiny.
     */
    suspend fun computeDHashForImage(
        context: Context,
        image: ExtractedImage
    ): Long? = withContext(Dispatchers.IO) {
        if (image.cropRect != null) return@withContext null
        val targetUrl = image.previewUrl.ifBlank { image.url }
        if (targetUrl.isBlank()) return@withContext null

        val timeoutSec = HttpClientProvider.currentPrefs.deepScanTimeoutSec.coerceIn(5, 15)
        val client = HttpClientProvider.clientForUrl(targetUrl, timeoutSec)
        val req = HttpClientProvider.buildRequest(
            url = targetUrl,
            referer = image.referer,
            accept = "image/webp,image/png,image/jpeg,image/*;q=0.8"
        )
        runCatching {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val contentType = res.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("svg") || contentType.contains("html")) return@use null
                val bodyBytes = res.body?.byteStream()?.use { stream ->
                    readBoundedBytes(stream, maxBytes = 2 * 1024 * 1024)
                } ?: return@use null
                if (bodyBytes.isEmpty()) return@use null
                decodeTinyAndHash(bodyBytes)
            }
        }.getOrNull()
    }

    private fun decodeTinyAndHash(bytes: ByteArray): Long? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        var sample = 1
        while (w / (sample * 2) >= 32 && h / (sample * 2) >= 32) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        return try {
            computeDHash(bmp)
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /**
     * Groups near-duplicate images whose 64-bit dHashes fall within [maxDistance]
     * and keeps only the highest-resolution copy in each group.
     * Images without a computed hash are always kept safely.
     */
    fun deduplicateByDHash(
        images: List<ExtractedImage>,
        hashes: Map<String, Long>,
        maxDistance: Int = DEFAULT_MAX_HAMMING_DISTANCE
    ): DHashDedupResult {
        if (images.size <= 1 || hashes.isEmpty()) {
            return DHashDedupResult(
                keptIds = images.map { it.id }.toSet(),
                hiddenCount = 0,
                duplicateGroups = 0
            )
        }
        val ranked = images.sortedWith(
            compareByDescending<ExtractedImage> { it.pixelArea }
                .thenByDescending { it.fileSizeBytes ?: 0L }
                .thenByDescending { if (it.isResolvedOriginal) 1 else 0 }
                .thenBy { it.orderIndex }
        )

        val keptIds = LinkedHashSet<String>()
        val keptHashes = mutableListOf<Long>()
        val groupMatchedHashes = HashSet<Long>()
        var hidden = 0

        for (img in ranked) {
            val h = hashes[img.id]
            if (h == null) {
                keptIds.add(img.id)
                continue
            }
            val matchedLeader = keptHashes.firstOrNull { leaderHash ->
                hammingDistance(leaderHash, h) <= maxDistance
            }
            if (matchedLeader != null) {
                hidden++
                groupMatchedHashes.add(matchedLeader)
            } else {
                keptIds.add(img.id)
                keptHashes.add(h)
            }
        }
        return DHashDedupResult(
            keptIds = keptIds,
            hiddenCount = hidden,
            duplicateGroups = groupMatchedHashes.size
        )
    }
}
