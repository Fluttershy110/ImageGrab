package io.github.amirgamet1144.imagegrab.data.extraction

import android.net.Uri
import android.webkit.MimeTypeMap
import io.github.amirgamet1144.imagegrab.domain.model.ImageFormat
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest

object UrlUtils {
    private val URL_REGEX = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val WP_DIM_SUFFIX = Regex("""-\d{2,4}x\d{2,4}(?=\.(?:jpe?g|png|webp|gif)(?:\?|$))""", RegexOption.IGNORE_CASE)
    private val WP_SCALED_SUFFIX = Regex("""-scaled(?=\.(?:jpe?g|png|webp|gif)(?:\?|$))""", RegexOption.IGNORE_CASE)
    private val RESIZE_QUERY_KEYS = setOf(
        "w", "h", "width", "height", "resize", "fit", "crop", "size", "q", "quality", "auto", "dpr", "s", "sz"
    )
    private val DIRECT_IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "jfif", "avif", "bmp")

    fun normalizeInputUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val extracted = URL_REGEX.find(trimmed)?.value ?: trimmed
        val withScheme = when {
            extracted.startsWith("http://", ignoreCase = true) ||
                extracted.startsWith("https://", ignoreCase = true) -> extracted
            extracted.contains('.') && !extracted.contains(' ') -> "https://$extracted"
            else -> return null
        }
        return runCatching {
            val uri = URI(withScheme)
            if (uri.host.isNullOrBlank()) null else withScheme
        }.getOrNull()
    }

    fun extractFirstUrlFromText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return URL_REGEX.find(text)?.value?.trimEnd('.', ',', ')', ']', ';', '"', '\'')
    }

    fun extractDomain(url: String): String {
        return runCatching {
            URI(url).host?.removePrefix("www.").orEmpty()
        }.getOrDefault("").ifBlank { "web" }
    }

    fun sanitizeFolderName(raw: String, fallback: String = "Gallery"): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('.')
        return cleaned.take(48).ifBlank { fallback }
    }

    fun sanitizeFileName(raw: String, fallbackBase: String = "image"): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("""\s+"""), "_")
            .trim('_')
        return cleaned.take(100).ifBlank { fallbackBase }
    }

    fun deriveFilename(url: String, format: ImageFormat, index: Int): String {
        val path = runCatching { URI(url).path }.getOrNull().orEmpty()
        val last = path.substringAfterLast('/').substringBefore('?').substringBefore('#')
        val decoded = runCatching { URLDecoder.decode(last, "UTF-8") }.getOrDefault(last)
        val extFromFormat = when (format) {
            ImageFormat.JPG -> "jpg"
            ImageFormat.PNG -> "png"
            ImageFormat.WEBP -> "webp"
            ImageFormat.GIF -> "gif"
            ImageFormat.UNKNOWN -> decoded.substringAfterLast('.', "").lowercase().takeIf { it in DIRECT_IMAGE_EXT } ?: "jpg"
        }
        return if (decoded.isNotBlank() && decoded.contains('.')) {
            val base = decoded.substringBeforeLast('.')
            "${sanitizeFileName(base, "image_${index + 1}")}.$extFromFormat"
        } else if (decoded.isNotBlank()) {
            "${sanitizeFileName(decoded, "image_${index + 1}")}.$extFromFormat"
        } else {
            "image_${index + 1}.$extFromFormat"
        }
    }

    fun isDirectImageUrl(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        val ext = clean.substringAfterLast('.', "")
        return ext in DIRECT_IMAGE_EXT
    }

    fun parseKeywords(raw: String): List<String> =
        raw.split(',', '،', '\n')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

    fun isLikelySubPageLink(
        href: String,
        sourceUrl: String,
        sameDomainOnly: Boolean = true,
        includeKeywords: List<String> = emptyList(),
        excludeKeywords: List<String> = emptyList()
    ): Boolean {
        if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:") || href.startsWith("mailto:") || href.startsWith("tel:")) {
            return false
        }
        if (isDirectImageUrl(href)) return false
        val lower = href.lowercase()
        if (lower.endsWith(".css") || lower.endsWith(".js") || lower.endsWith(".pdf") ||
            lower.endsWith(".zip") || lower.endsWith(".xml") || lower.endsWith(".json") ||
            lower.endsWith(".mp4") || lower.endsWith(".mp3") || lower.endsWith(".svg")
        ) return false

        if (excludeKeywords.any { kw -> lower.contains(kw) }) return false
        if (includeKeywords.isNotEmpty() && includeKeywords.none { kw -> lower.contains(kw) }) return false

        val srcHost = extractDomain(sourceUrl)
        val targetHost = extractDomain(href)
        if (targetHost.isBlank()) return false
        if (sameDomainOnly) {
            if (srcHost.isBlank()) return false
            if (!targetHost.equals(srcHost, ignoreCase = true) && !targetHost.endsWith(".$srcHost", ignoreCase = true)) {
                return false
            }
        }
        // Avoid linking back to exact same page
        return href.substringBefore('#').trimEnd('/') != sourceUrl.substringBefore('#').trimEnd('/')
    }

    fun buildOriginalUrlCandidates(url: String): List<String> {
        val candidates = LinkedHashSet<String>()
        if (url.startsWith("data:", ignoreCase = true)) return emptyList()

        // 1. Strip WordPress dimensions -300x200
        val noWpDim = WP_DIM_SUFFIX.replace(url, "")
        if (noWpDim != url) candidates.add(noWpDim)

        // 2. Strip WordPress -scaled suffix
        val noScaled = WP_SCALED_SUFFIX.replace(noWpDim, "")
        if (noScaled != url && noScaled != noWpDim) candidates.add(noScaled)

        // 3. Strip common resize query params
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        if (parsed != null && !parsed.query.isNullOrBlank()) {
            val keys = parsed.queryParameterNames
            val hasResizeParam = keys.any { it.lowercase() in RESIZE_QUERY_KEYS }
            if (hasResizeParam) {
                val builder = parsed.buildUpon().clearQuery()
                keys.filterNot { it.lowercase() in RESIZE_QUERY_KEYS }.forEach { key ->
                    parsed.getQueryParameters(key).forEach { value ->
                        builder.appendQueryParameter(key, value)
                    }
                }
                val stripped = builder.build().toString()
                if (stripped != url) candidates.add(stripped)
            }
            // Strip query completely if path itself ends in image ext
            val noQuery = url.substringBefore('?')
            if (noQuery != url && isDirectImageUrl(noQuery)) {
                candidates.add(noQuery)
            }
        }

        // 4. Common thumbnail path replacements
        val thumbSwaps = listOf(
            "/thumbnails/" to "/originals/",
            "/thumbnail/" to "/original/",
            "/thumbs/" to "/images/",
            "/thumb/" to "/full/",
            "/small/" to "/large/",
            "/medium/" to "/large/"
        )
        thumbSwaps.forEach { (from, to) ->
            if (url.contains(from, ignoreCase = true)) {
                candidates.add(url.replace(from, to, ignoreCase = true))
            }
        }

        return candidates.toList()
    }

    fun pickBestSrcsetCandidate(srcset: String, resolve: (String) -> String): String? {
        if (srcset.isBlank()) return null
        var bestUrl: String? = null
        var bestScore = -1f
        srcset.split(Regex(""",\s+""")).forEach { entry ->
            val parts = entry.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (parts.isEmpty()) return@forEach
            val candidateUrl = resolve(parts[0])
            if (candidateUrl.isBlank() || candidateUrl.startsWith("data:")) return@forEach
            val descriptor = parts.getOrNull(1)?.lowercase().orEmpty()
            val score = when {
                descriptor.endsWith("w") -> descriptor.removeSuffix("w").toFloatOrNull() ?: 100f
                descriptor.endsWith("x") -> (descriptor.removeSuffix("x").toFloatOrNull() ?: 1f) * 1000f
                else -> 1f
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = candidateUrl
            }
        }
        return bestUrl
    }

    fun canonicalKey(url: String): String {
        val clean = url.substringBefore('#').trim()
        val digest = MessageDigest.getInstance("SHA-1").digest(clean.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    fun formatBytes(bytes: Long?): String? {
        if (bytes == null || bytes <= 0L) return null
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        }
    }

    fun mimeForExtension(ext: String): String {
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase()) ?: "image/jpeg"
    }
}
