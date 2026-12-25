package io.github.amirgamet1144.imagegrab.domain.model

import java.util.Locale

enum class VisualStyle {
    IOS_GLASS,
    ULTRA_MINIMALIST,
    CLASSIC;

    companion object {
        fun fromStoredName(raw: String?): VisualStyle = when (raw?.trim()?.uppercase(Locale.ROOT)) {
            "IOS_GLASS", "EXPRESSIVE", "OLED_BLACK" -> IOS_GLASS
            "ULTRA_MINIMALIST", "MINIMALIST" -> ULTRA_MINIMALIST
            "CLASSIC" -> CLASSIC
            else -> IOS_GLASS
        }
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class ColorPaletteSeed {
    TEAL,
    OCEAN,
    INDIGO,
    FOREST,
    ROSE,
    CRIMSON,
    CORAL,
    AMBER,
    GOLD,
    EMERALD,
    SAGE,
    MINT,
    CYAN,
    VIOLET,
    LAVENDER,
    SLATE
}

enum class ThemeBorderStyle {
    NONE,
    HAIRLINE,
    CRISP
}

enum class ThemeDensity {
    COMPACT,
    COMFORTABLE,
    SPACIOUS
}

enum class ThemeMotionStyle {
    EXPRESSIVE_SPRING,
    SMOOTH,
    MINIMAL
}

data class CustomThemeConfig(
    val enabled: Boolean = false,
    val useCustomColors: Boolean = false,
    val primaryHex: String = "#006B6B",
    val secondaryHex: String = "#1A7A68",
    val backgroundHex: String = "",
    val surfaceHex: String = "",
    val cornerRadiusOverrideDp: Int? = null,
    val borderStyle: ThemeBorderStyle? = null,
    val glassTranslucency: Float? = null,
    val density: ThemeDensity = ThemeDensity.COMFORTABLE,
    val motionStyle: ThemeMotionStyle = ThemeMotionStyle.EXPRESSIVE_SPRING
) {
    val hasAnyCustomization: Boolean
        get() = enabled ||
            useCustomColors ||
            backgroundHex.isNotBlank() ||
            surfaceHex.isNotBlank() ||
            cornerRadiusOverrideDp != null ||
            borderStyle != null ||
            glassTranslucency != null ||
            density != ThemeDensity.COMFORTABLE ||
            motionStyle != ThemeMotionStyle.EXPRESSIVE_SPRING
}

enum class FileNamingTemplate {
    ORIGINAL,
    SEQUENTIAL,
    PROJECT_SEQUENTIAL,
    INDEX_ORIGINAL,
    CUSTOM
}

enum class ZeroPadWidth(val fixedDigits: Int?) {
    AUTO(null),
    TWO(2),
    THREE(3),
    FOUR(4);

    fun resolveDigits(totalCount: Int): Int = fixedDigits ?: when {
        totalCount >= 1000 -> 4
        totalCount >= 100 -> 3
        else -> 2
    }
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

enum class ProxyType {
    HTTP,
    SOCKS5
}

enum class ProxyMode {
    GLOBAL,
    PER_DOMAIN
}

data class ProxyConfig(
    val enabled: Boolean = false,
    val mode: ProxyMode = ProxyMode.GLOBAL,
    val type: ProxyType = ProxyType.SOCKS5,
    val host: String = "",
    val port: Int = 10808,
    val username: String = "",
    val password: String = ""
) {
    val isUsable: Boolean
        get() = enabled && host.trim().isNotBlank() && port in 1..65535

    val cacheKey: String
        get() = if (!isUsable) "direct" else "${type.name}|${host.trim().lowercase()}|$port|${username.trim()}|${password.hashCode()}"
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

    val isTransparentCandidate: Boolean
        get() = format == ImageFormat.PNG || format == ImageFormat.WEBP

    val isAnimatedCandidate: Boolean
        get() {
            if (format == ImageFormat.GIF) return true
            if (format == ImageFormat.WEBP) {
                val lower = (url + " " + filename).lowercase(Locale.ROOT)
                return lower.contains("anim") || lower.contains("animated") ||
                    lower.contains("gif") || lower.contains("loop")
            }
            return false
        }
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
        val indexPageTotal: Int = 0,
        val streamedImages: List<ExtractedImage> = emptyList()
    ) : ScanState

    data class Success(
        val sourceUrl: String,
        val pageTitle: String,
        val images: List<ExtractedImage>,
        val detectedGalleryLinks: Int = 0,
        val usedJsFallback: Boolean = false,
        val usedDeepScan: Boolean = false,
        val remainingGalleryLinks: Int = 0,
        val stoppedAtMaxPages: Boolean = false,
        val scannedGalleryPages: Int = 0,
        val maxGalleryPagesLimit: Int = 0,
        val skippedGalleryLinks: Int = 0,
        val rateLimited: Boolean = false,
        val isPausedCheckpoint: Boolean = false,
        val pausedScannedCount: Int = 0
    ) : ScanState

    data class Error(
        val message: String,
        val targetUrl: String,
        val retryAfterSec: Int? = null
    ) : ScanState
}

object ScanErrorCodes {
    const val SECURITY_VERIFICATION_REQUIRED = "SECURITY_VERIFICATION_REQUIRED"
    const val RATE_LIMITED = "RATE_LIMITED"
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
    val visualStyle: VisualStyle = VisualStyle.IOS_GLASS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val oledTrueBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    val colorPalette: ColorPaletteSeed = ColorPaletteSeed.TEAL,
    val customTheme: CustomThemeConfig = CustomThemeConfig(),
    val language: AppLanguage = AppLanguage.fromSystemLocale(),
    val privateScanEnabled: Boolean = false,

    // Deep Gallery Scan
    val deepScanMode: DeepScanMode = DeepScanMode.AUTO_DETECT,
    val deepScanAllPages: Boolean = true,
    val deepScanMaxPages: Int = 10,
    val deepScanUnlimited: Boolean = true,
    val deepScanLimit: Int = 200,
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
    val proxyConfig: ProxyConfig = ProxyConfig(),

    // Download & Storage Defaults
    val baseFolderDisplay: String = "Pictures/ImageGrab",
    val customBaseFolderUri: String? = null,
    val projectSubfolderPattern: ProjectNameMode = ProjectNameMode.PAGE_TITLE,
    val concurrentDownloads: Int = 3,
    val downloadDelayMs: Int = 250,
    val defaultQualityPreset: QualityPreset = QualityPreset.ORIGINAL,
    val defaultMaxWidth: MaxWidthOption = MaxWidthOption.ORIGINAL,
    val defaultOutputFormat: OutputFormat = OutputFormat.ORIGINAL,
    val skipDuplicates: Boolean = true,
    val exportZipByDefault: Boolean = false,
    val useForegroundService: Boolean = true,
    val fileNamingTemplate: FileNamingTemplate = FileNamingTemplate.ORIGINAL,
    val customFileNamePattern: String = FilenameTemplateFormatter.DEFAULT_CUSTOM_PATTERN,
    val zeroPadWidth: ZeroPadWidth = ZeroPadWidth.AUTO,

    // Updates & Diagnostics
    val githubRepoSlug: String = "amirgamet1144-arch/ImageGrab",
    val verboseDebugLogging: Boolean = true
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
    val concurrentDownloads: Int = 3,
    val downloadDelayMs: Int = 250,
    val useForegroundService: Boolean = true,
    val retryMode: Boolean = false,
    val fileNamingTemplate: FileNamingTemplate = FileNamingTemplate.ORIGINAL,
    val customFileNamePattern: String = FilenameTemplateFormatter.DEFAULT_CUSTOM_PATTERN,
    val zeroPadWidth: ZeroPadWidth = ZeroPadWidth.AUTO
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

object DiagnosticSettingKeys {
    const val DEEP_SCAN_LIMIT = "deep_scan_limit"
    const val DEEP_SCAN_MAX_PAGES = "deep_scan_max_pages"
    const val DEEP_SCAN_WORKERS = "deep_scan_workers"
    const val DEEP_SCAN_DELAY = "deep_scan_delay"
    const val JS_FALLBACK = "js_fallback"
    const val NET_REFERER = "net_referer"
    const val NET_PROXY = "net_proxy"
    const val DL_DELAY = "dl_delay"
}

enum class DiagnosticIssueType(val priority: Int) {
    HIGH_ERROR_RATE(1),
    REFERER_BLOCKED(2),
    DEEP_SCAN_LIMIT_HIT(3),
    MAX_GALLERY_PAGES_HIT(4),
    JS_FALLBACK_OFF(5),
    SLOW_THROTTLED_BATCH(6)
}

data class DiagnosticIssue(
    val id: String,
    val type: DiagnosticIssueType,
    val targetSettingKey: String,
    val primaryCount: Int = 0,
    val secondaryCount: Int = 0
)

data class GalleryOverrides(
    val profileName: String? = null,
    val scanUnlimited: Boolean? = null,
    val scanLimit: Int? = null,
    val maxGalleryPages: Int? = null,
    val concurrentWorkers: Int? = null,
    val requestDelayMs: Int? = null,
    val http1SafeMode: Boolean? = null,
    val sendReferer: Boolean? = null,
    val useProxy: Boolean? = null
) {
    val hasAnyOverride: Boolean
        get() = scanUnlimited != null ||
            scanLimit != null ||
            maxGalleryPages != null ||
            concurrentWorkers != null ||
            requestDelayMs != null ||
            http1SafeMode != null ||
            sendReferer != null ||
            useProxy != null

    fun applyTo(base: AppPreferences): AppPreferences = base.copy(
        deepScanUnlimited = scanUnlimited ?: base.deepScanUnlimited,
        deepScanLimit = (scanLimit ?: base.deepScanLimit).coerceIn(5, 500),
        deepScanMaxPages = (maxGalleryPages ?: base.deepScanMaxPages).coerceIn(1, 50),
        deepScanWorkers = (concurrentWorkers ?: base.concurrentWorkersSafe()).coerceIn(1, 10),
        deepScanDelayMs = (requestDelayMs ?: base.deepScanDelayMs).coerceIn(0, 2000),
        downloadDelayMs = (requestDelayMs ?: base.downloadDelayMs).coerceIn(0, 2000),
        concurrentDownloads = base.concurrentDownloads.coerceIn(1, 6),
        sendRefererHeader = sendReferer ?: base.sendRefererHeader
    )

    private fun AppPreferences.concurrentWorkersSafe(): Int = deepScanWorkers

    fun toJson(): org.json.JSONObject = org.json.JSONObject().apply {
        profileName?.takeIf { it.isNotBlank() }?.let { put("profileName", it) }
        scanUnlimited?.let { put("scanUnlimited", it) }
        scanLimit?.let { put("scanLimit", it) }
        maxGalleryPages?.let { put("maxGalleryPages", it) }
        concurrentWorkers?.let { put("concurrentWorkers", it) }
        requestDelayMs?.let { put("requestDelayMs", it) }
        http1SafeMode?.let { put("http1SafeMode", it) }
        sendReferer?.let { put("sendReferer", it) }
        useProxy?.let { put("useProxy", it) }
    }

    companion object {
        fun fromJson(obj: org.json.JSONObject): GalleryOverrides = GalleryOverrides(
            profileName = obj.optString("profileName").takeIf { it.isNotBlank() },
            scanUnlimited = if (obj.has("scanUnlimited")) obj.optBoolean("scanUnlimited") else null,
            scanLimit = if (obj.has("scanLimit")) obj.optInt("scanLimit").coerceIn(5, 500) else null,
            maxGalleryPages = if (obj.has("maxGalleryPages")) obj.optInt("maxGalleryPages").coerceIn(1, 50) else null,
            concurrentWorkers = if (obj.has("concurrentWorkers")) obj.optInt("concurrentWorkers").coerceIn(1, 10) else null,
            requestDelayMs = if (obj.has("requestDelayMs")) obj.optInt("requestDelayMs").coerceIn(0, 2000) else null,
            http1SafeMode = if (obj.has("http1SafeMode")) obj.optBoolean("http1SafeMode") else null,
            sendReferer = if (obj.has("sendReferer")) obj.optBoolean("sendReferer") else null,
            useProxy = if (obj.has("useProxy")) obj.optBoolean("useProxy") else null
        )
    }
}

data class SiteProfilePreset(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = false,
    val overrides: GalleryOverrides,
    val boundDomains: List<String> = emptyList()
) {
    fun toJson(): org.json.JSONObject = org.json.JSONObject().apply {
        put("id", id)
        put("name", name)
        put("isBuiltIn", isBuiltIn)
        put("overrides", overrides.toJson())
        put("boundDomains", org.json.JSONArray(boundDomains))
    }

    companion object {
        fun fromJson(obj: org.json.JSONObject): SiteProfilePreset? {
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
            val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
            val ovObj = obj.optJSONObject("overrides") ?: return null
            val domainsArr = obj.optJSONArray("boundDomains")
            val domains = buildList {
                if (domainsArr != null) {
                    for (i in 0 until domainsArr.length()) {
                        domainsArr.optString(i)?.trim()?.lowercase()?.removePrefix("www.")
                            ?.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            return SiteProfilePreset(
                id = id,
                name = name,
                isBuiltIn = obj.optBoolean("isBuiltIn", false),
                overrides = GalleryOverrides.fromJson(ovObj).copy(profileName = name),
                boundDomains = domains
            )
        }
    }
}

object BuiltInSiteProfiles {
    const val ID_FAST = "builtin_fast"
    const val ID_BALANCED = "builtin_balanced"
    const val ID_CAUTIOUS = "builtin_cautious"
    const val ID_PERSISTENT = "builtin_persistent"

    val all: List<SiteProfilePreset> = listOf(
        SiteProfilePreset(
            id = ID_FAST,
            name = "Fast",
            isBuiltIn = true,
            overrides = GalleryOverrides(
                profileName = "Fast",
                concurrentWorkers = 5,
                requestDelayMs = 0,
                http1SafeMode = false,
                sendReferer = true
            )
        ),
        SiteProfilePreset(
            id = ID_BALANCED,
            name = "Balanced",
            isBuiltIn = true,
            overrides = GalleryOverrides(
                profileName = "Balanced",
                concurrentWorkers = 3,
                requestDelayMs = 200,
                http1SafeMode = false,
                sendReferer = true
            )
        ),
        SiteProfilePreset(
            id = ID_CAUTIOUS,
            name = "Cautious",
            isBuiltIn = true,
            overrides = GalleryOverrides(
                profileName = "Cautious",
                concurrentWorkers = 2,
                requestDelayMs = 550,
                http1SafeMode = true,
                sendReferer = true
            )
        ),
        SiteProfilePreset(
            id = ID_PERSISTENT,
            name = "Persistent",
            isBuiltIn = true,
            overrides = GalleryOverrides(
                profileName = "Persistent",
                concurrentWorkers = 1,
                requestDelayMs = 950,
                http1SafeMode = true,
                sendReferer = true
            )
        )
    )
}

enum class BatchRecipeTarget {
    ALL_ORIGINALS,
    FOLLOW_SUBPAGES,
    IMAGES_ON_PAGE
}

enum class BatchFolderRule {
    SEPARATE_PER_URL,
    COMBINED_FOLDER
}

enum class BatchQueueItemStatus {
    PENDING,
    SCANNING,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class BatchQueueRecipe(
    val target: BatchRecipeTarget = BatchRecipeTarget.ALL_ORIGINALS,
    val folderRule: BatchFolderRule = BatchFolderRule.SEPARATE_PER_URL,
    val combinedFolderName: String = "BatchGallery",
    val persistentRetry: Boolean = true,
    val namingTemplate: FileNamingTemplate = FileNamingTemplate.ORIGINAL,
    val zeroPadWidth: ZeroPadWidth = ZeroPadWidth.AUTO
)

data class BatchQueueItem(
    val id: String,
    val url: String,
    val title: String = "",
    val status: BatchQueueItemStatus = BatchQueueItemStatus.PENDING,
    val totalImages: Int = 0,
    val downloadedImages: Int = 0,
    val failedImages: Int = 0,
    val round: Int = 1,
    val lastError: String? = null
)

data class BatchQueueState(
    val items: List<BatchQueueItem> = emptyList(),
    val recipe: BatchQueueRecipe = BatchQueueRecipe(),
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val activeItemId: String? = null,
    val statusText: String = ""
) {
    val pendingCount: Int get() = items.count { it.status == BatchQueueItemStatus.PENDING }
    val completedCount: Int get() = items.count { it.status == BatchQueueItemStatus.COMPLETED }
    val failedCount: Int get() = items.count { it.status == BatchQueueItemStatus.FAILED }
}

