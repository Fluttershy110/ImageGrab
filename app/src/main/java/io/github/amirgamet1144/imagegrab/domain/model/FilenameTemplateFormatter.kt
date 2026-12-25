package io.github.amirgamet1144.imagegrab.domain.model

import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pure-Kotlin smart filename template formatter supporting customizable tokens:
 * {domain}, {title}, {date}, {w}x{h}, {w}, {h}, {index}, {ext}.
 */
object FilenameTemplateFormatter {

    const val DEFAULT_CUSTOM_PATTERN = "{domain}_{title}_{index}.{ext}"
    val SUPPORTED_TOKENS = listOf("{domain}", "{title}", "{date}", "{w}x{h}", "{index}", "{ext}")

    private val INVALID_FS_CHARS = Regex("""[\\/:*?"<>|\r\n\t\u0000-\u001f]+""")
    private val MULTI_UNDERSCORE = Regex("""_{2,}""")
    private val MULTI_DOT = Regex("""\.{2,}""")

    data class FormattedResult(
        val fileName: String,
        val baseName: String,
        val extension: String
    )

    fun format(
        pattern: String,
        domain: String,
        title: String,
        width: Int?,
        height: Int?,
        index: Int,
        totalCount: Int,
        zeroPadWidth: ZeroPadWidth,
        extension: String,
        fallbackBase: String = "image",
        dateOverride: String? = null
    ): FormattedResult {
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "")
            .ifBlank { "jpg" }
        val safeDomain = sanitizeSegment(domain.ifBlank { "site" }, maxLen = 40)
        val safeTitle = sanitizeSegment(title.ifBlank { fallbackBase }, maxLen = 60)
        val digits = zeroPadWidth.resolveDigits(totalCount.coerceAtLeast(1))
        val paddedIndex = (index + 1).toString().padStart(digits, '0')
        val dateStr = dateOverride?.takeIf { it.isNotBlank() }
            ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val wStr = if (width != null && width > 0) width.toString() else ""
        val hStr = if (height != null && height > 0) height.toString() else ""
        val dimStr = if (wStr.isNotEmpty() && hStr.isNotEmpty()) "${wStr}x${hStr}" else "unknown"

        val activePattern = pattern.trim().ifBlank { DEFAULT_CUSTOM_PATTERN }
        val hasExtToken = activePattern.contains("{ext}", ignoreCase = true)

        var rendered = activePattern
            .replace("{domain}", safeDomain, ignoreCase = true)
            .replace("{title}", safeTitle, ignoreCase = true)
            .replace("{date}", dateStr, ignoreCase = true)
            .replace("{w}x{h}", dimStr, ignoreCase = true)
            .replace("{w}", wStr.ifEmpty { "0" }, ignoreCase = true)
            .replace("{h}", hStr.ifEmpty { "0" }, ignoreCase = true)
            .replace("{index}", paddedIndex, ignoreCase = true)
            .replace("{ext}", cleanExt, ignoreCase = true)

        rendered = INVALID_FS_CHARS.replace(rendered, "_")
        rendered = MULTI_DOT.replace(rendered, ".")
        rendered = MULTI_UNDERSCORE.replace(rendered, "_")
        rendered = rendered.trim(' ', '.', '_', '-')

        val baseWithoutExt = when {
            hasExtToken && rendered.endsWith(".$cleanExt", ignoreCase = true) ->
                rendered.dropLast(cleanExt.length + 1)
            hasExtToken && rendered.endsWith("_$cleanExt", ignoreCase = true) ->
                rendered.dropLast(cleanExt.length + 1)
            else -> rendered
        }
        val safeBase = baseWithoutExt.take(110).trimEnd(' ', '.', '_', '-')
            .ifBlank { "${fallbackBase}_$paddedIndex" }
        return FormattedResult(
            fileName = "$safeBase.$cleanExt",
            baseName = safeBase,
            extension = cleanExt
        )
    }

    fun buildPreview(
        pattern: String,
        zeroPadWidth: ZeroPadWidth,
        sampleDomain: String = "example.com",
        sampleTitle: String = "Mountain Gallery",
        sampleWidth: Int = 1920,
        sampleHeight: Int = 1080,
        sampleExt: String = "webp"
    ): String {
        val result = format(
            pattern = pattern,
            domain = UrlUtils.extractDomain("https://$sampleDomain").ifBlank { sampleDomain },
            title = sampleTitle,
            width = sampleWidth,
            height = sampleHeight,
            index = 0,
            totalCount = 120,
            zeroPadWidth = zeroPadWidth,
            extension = sampleExt
        )
        return result.fileName
    }

    private fun sanitizeSegment(raw: String, maxLen: Int): String {
        val cleaned = INVALID_FS_CHARS.replace(raw.trim(), "_")
            .replace(MULTI_DOT, ".")
            .replace(MULTI_UNDERSCORE, "_")
            .replace(Regex("""\s+"""), "_")
            .trim(' ', '.', '_', '-')
        return cleaned.take(maxLen).trimEnd(' ', '.', '_', '-')
    }
}
