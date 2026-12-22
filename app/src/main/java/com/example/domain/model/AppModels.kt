package com.example.domain.model

import java.util.Locale

enum class VisualStyle {
    EXPRESSIVE,
    MINIMALIST,
    OLED_BLACK
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppLanguage(val tag: String, val isRtl: Boolean) {
    PERSIAN("fa", true),
    ENGLISH("en", false);

    companion object {
        fun fromSystemLocale(): AppLanguage {
            val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
            return if (lang == "fa") PERSIAN else ENGLISH
        }

        fun fromTag(tag: String): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: fromSystemLocale()
    }
}

enum class ImageFormat(val label: String) {
    JPG("JPG"),
    PNG("PNG"),
    WEBP("WebP"),
    GIF("GIF"),
    UNKNOWN("IMG");

    companion object {
        fun fromUrlOrMime(url: String, mime: String? = null): ImageFormat {
            val m = mime?.lowercase().orEmpty()
            if (m.contains("jpeg") || m.contains("jpg")) return JPG
            if (m.contains("png")) return PNG
            if (m.contains("webp")) return WEBP
            if (m.contains("gif")) return GIF

            val clean = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                clean.endsWith(".jpg") || clean.endsWith(".jpeg") || clean.endsWith(".jfif") -> JPG
                clean.endsWith(".png") -> PNG
                clean.endsWith(".webp") -> WEBP
                clean.endsWith(".gif") -> GIF
                else -> UNKNOWN
            }
        }
    }
}

enum class SortOption {
    ORIGINAL,
    LARGEST,
    SMALLEST
}

enum class InputMode {
    URL,
    PASTE_HTML
}

enum class ImageSourceType {
    STATIC_IMG,
    SRCSET,
    PICTURE,
    META_OG,
    JSON_LD,
    CSS_BG,
    RESOLVED_ORIGINAL,
    DEEP_SCAN,
    JS_WEBVIEW,
    MINI_BROWSER,
    PASTED_HTML
}

enum class QualityPreset(val quality: Int) {
    ORIGINAL(100),
    HIGH(90),
    MEDIUM(70),
    LOW(45)
}

enum class MaxWidthOption(val maxWidthPx: Int?) {
    ORIGINAL(null),
    W1920(1920),
    W1280(1280),
    W800(800),
    W400(400)
}

enum class OutputFormat(val extension: String?, val mimeType: String?) {
    ORIGINAL(null, null),
    JPG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp")
}

enum class ProjectNameMode {
    PAGE_TITLE,
    DOMAIN,
    DATE_TITLE,
    ASK_EVERY_TIME,
    CUSTOM
}

enum class DeepScanMode {
    OFF,
    AUTO_DETECT,
    ALWAYS_ON
}

enum class DeepScanResultMode {
    REPLACE_THUMBNAIL,
    KEEP_BOTH
}

enum class UserAgentPreset {
    MOBILE_CHROME,
    DESKTOP_CHROME,
    CUSTOM
}

data class SpriteCropRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val isNormalized: Boolean = false
) {
    val cacheKey: String
        get() = if (isNormalized) {
            "n_${(x * 10000).toInt()}_${(y * 10000).toInt()}_${(width * 10000).toInt()}_${(height * 10000).toInt()}"
        } else {
            "p_${x.toInt()}_${y.toInt()}_${width.toInt()}_${height.toInt()}"
        }

    fun formatLabel(): String = if (isNormalized) {
        "${(width * 100).toInt()}%×${(height * 100).toInt()}%"
    } else {
        "${width.toInt()}×${height.toInt()} @ ${x.toInt()},${y.toInt()}"
    }
}

data class ExtractedImage(
    val id: String,
    val url: String,
    val previewUrl: String = url,
    val pageUrl: String? = null,
    val filename: String,
    val altText: String = "",
    val format: ImageFormat = ImageFormat.UNKNOWN,
    val width: Int? = null,
    val height: Int? = null,
    val fileSizeBytes: Long? = null,
    val sourceType: ImageSourceType = ImageSourceType.STATIC_IMG,
    val isTrackingPixel: Boolean = false,
    val isResolvedOriginal: Boolean = false,
    val isDeepScanned: Boolean = false,
    val isSelected: Boolean = false,
    val referer: String? = null,
    val orderIndex: Int = 0,
    val cropRect: SpriteCropRect? = null,
    val fallbackThumbnailUrl: String? = null
) {
    val isSpriteTile: Boolean
        get() = cropRect != null

    val pixelArea: Long
        get() = if (width != null && height != null) width.toLong() * height.toLong() else 0L

    val dimensionText: String?
        get() = if (width != null && height != null && width > 0 && height > 0) "${width}×${height}" else null
}

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(
        val phase: ScanPhase,
        val currentPage: Int = 0,
        val totalPages: Int = 0,
        val foundSoFar: Int = 0,
        val activeUrl: String = "",
        val indexPageCurrent: Int = 0,
        val indexPageTotal: Int = 0
    ) : ScanState

    data class Success(
        val sourceUrl: String,
        val pageTitle: String,
        val images: List<ExtractedImage>,
        val detectedGalleryLinks: Int = 0,
        val usedJsFallback: Boolean = false,
        val usedDeepScan: Boolean = false
    ) : ScanState

    data class Error(val message: String, val targetUrl: String) : ScanState
}

enum class ScanPhase {
    CONNECTING,
    PARSING,
    RESOLVING_ORIGINALS,
    DEEP_SCANNING,
    JS_FALLBACK
}

data class AppPreferences(
    // Visual & Language
    val visualStyle: VisualStyle = VisualStyle.EXPRESSIVE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val language: AppLanguage = AppLanguage.fromSystemLocale(),

    // Deep Gallery Scan
    val deepScanMode: DeepScanMode = DeepScanMode.AUTO_DETECT,
    val deepScanAllPages: Boolean = true,
    val deepScanMaxPages: Int = 10,
    val deepScanLimit: Int = 40,
    val deepScanWorkers: Int = 4,
    val deepScanTimeoutSec: Int = 15,
    val deepScanDelayMs: Int = 0,
    val deepScanSameDomainOnly: Boolean = true,
    val deepScanOnlyImgWrappedLinks: Boolean = true,
    val deepScanIncludeKeywords: String = "",
    val deepScanExcludeKeywords: String = "login, signup, register, cart, checkout, tag, category, author, privacy, terms, contact, about, ads",
    val deepScanResultMode: DeepScanResultMode = DeepScanResultMode.REPLACE_THUMBNAIL,

    // Modular Extraction Engine
    val standardHtmlEnabled: Boolean = true,
    val resolveOriginals: Boolean = true,
    val autoJsFallback: Boolean = true,
    val jsWaitTimeMs: Int = 1800,
    val minImageWidthPx: Int = 0,
    val minImageHeightPx: Int = 0,
    val hideTrackingPixels: Boolean = true,

    // Network & Request Settings
    val userAgentPreset: UserAgentPreset = UserAgentPreset.MOBILE_CHROME,
    val customUserAgent: String = "",
    val sendRefererHeader: Boolean = true,
    val maxRetries: Int = 2,
    val cookiesEnabled: Boolean = true,

    // Download & Storage Defaults
    val baseFolderDisplay: String = "Pictures/ImageGrab",
    val customBaseFolderUri: String? = null,
    val projectSubfolderPattern: ProjectNameMode = ProjectNameMode.PAGE_TITLE,
    val concurrentDownloads: Int = 2,
    val downloadDelayMs: Int = 250,
    val defaultQualityPreset: QualityPreset = QualityPreset.ORIGINAL,
    val defaultMaxWidth: MaxWidthOption = MaxWidthOption.ORIGINAL,
    val defaultOutputFormat: OutputFormat = OutputFormat.ORIGINAL,
    val skipDuplicates: Boolean = true,
    val exportZipByDefault: Boolean = false,
    val useForegroundService: Boolean = true
) {
    val deepScanEnabled: Boolean
        get() = deepScanMode != DeepScanMode.OFF

    fun resolvedUserAgent(): String = when (userAgentPreset) {
        UserAgentPreset.MOBILE_CHROME ->
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
        UserAgentPreset.DESKTOP_CHROME ->
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
        UserAgentPreset.CUSTOM ->
            customUserAgent.trim().ifBlank {
                "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
            }
    }
}

data class DownloadConfig(
    val projectName: String,
    val baseFolderDisplay: String,
    val customBaseFolderUri: String?,
    val qualityPreset: QualityPreset = QualityPreset.ORIGINAL,
    val maxWidth: MaxWidthOption = MaxWidthOption.ORIGINAL,
    val outputFormat: OutputFormat = OutputFormat.ORIGINAL,
    val skipDuplicates: Boolean = true,
    val exportAsZip: Boolean = false,
    val selectedOnly: Boolean = false,
    val concurrentDownloads: Int = 2,
    val downloadDelayMs: Int = 250,
    val useForegroundService: Boolean = true,
    val retryMode: Boolean = false
)

data class FailedDownloadItem(
    val url: String,
    val filename: String,
    val referer: String?,
    val reason: String
)

data class DownloadProgressState(
    val isRunning: Boolean = false,
    val isComplete: Boolean = false,
    val isCancelled: Boolean = false,
    val projectName: String = "",
    val totalCount: Int = 0,
    val completedCount: Int = 0,
    val savedCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0,
    val currentFile: String = "",
    val exportedZipName: String? = null,
    val failedItems: List<FailedDownloadItem> = emptyList()
)
