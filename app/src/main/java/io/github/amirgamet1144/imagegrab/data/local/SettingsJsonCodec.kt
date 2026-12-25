package io.github.amirgamet1144.imagegrab.data.local

import io.github.amirgamet1144.imagegrab.domain.model.AppLanguage
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.ColorPaletteSeed
import io.github.amirgamet1144.imagegrab.domain.model.CustomThemeConfig
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanMode
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanResultMode
import io.github.amirgamet1144.imagegrab.domain.model.FileNamingTemplate
import io.github.amirgamet1144.imagegrab.domain.model.MaxWidthOption
import io.github.amirgamet1144.imagegrab.domain.model.OutputFormat
import io.github.amirgamet1144.imagegrab.domain.model.ProjectNameMode
import io.github.amirgamet1144.imagegrab.domain.model.ProxyConfig
import io.github.amirgamet1144.imagegrab.domain.model.ProxyMode
import io.github.amirgamet1144.imagegrab.domain.model.ProxyType
import io.github.amirgamet1144.imagegrab.domain.model.QualityPreset
import io.github.amirgamet1144.imagegrab.domain.model.ThemeBorderStyle
import io.github.amirgamet1144.imagegrab.domain.model.ThemeDensity
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMode
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMotionStyle
import io.github.amirgamet1144.imagegrab.domain.model.UserAgentPreset
import io.github.amirgamet1144.imagegrab.domain.model.VisualStyle
import io.github.amirgamet1144.imagegrab.domain.model.ZeroPadWidth
import org.json.JSONObject

object SettingsJsonCodec {
    private const val SCHEMA_VERSION = 1

    fun encode(prefs: AppPreferences): String {
        val root = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("visualStyle", prefs.visualStyle.name)
            put("themeMode", prefs.themeMode.name)
            put("oledTrueBlack", prefs.oledTrueBlack)
            put("dynamicColor", prefs.dynamicColor)
            put("colorPalette", prefs.colorPalette.name)
            put("customTheme", encodeCustomTheme(prefs.customTheme))
            put("language", prefs.language.tag)
            put("privateScanEnabled", prefs.privateScanEnabled)
            put("githubRepoSlug", prefs.githubRepoSlug)

            put("deepScan", JSONObject().apply {
                put("mode", prefs.deepScanMode.name)
                put("scanAllPages", prefs.deepScanAllPages)
                put("maxGalleryPages", prefs.deepScanMaxPages)
                put("unlimited", prefs.deepScanUnlimited)
                put("limit", prefs.deepScanLimit)
                put("workers", prefs.deepScanWorkers)
                put("timeoutSec", prefs.deepScanTimeoutSec)
                put("delayMs", prefs.deepScanDelayMs)
                put("sameDomainOnly", prefs.deepScanSameDomainOnly)
                put("onlyImgWrappedLinks", prefs.deepScanOnlyImgWrappedLinks)
                put("includeKeywords", prefs.deepScanIncludeKeywords)
                put("excludeKeywords", prefs.deepScanExcludeKeywords)
                put("resultMode", prefs.deepScanResultMode.name)
            })

            put("extraction", JSONObject().apply {
                put("standardHtmlEnabled", prefs.standardHtmlEnabled)
                put("resolveOriginals", prefs.resolveOriginals)
                put("autoJsFallback", prefs.autoJsFallback)
                put("jsWaitTimeMs", prefs.jsWaitTimeMs)
                put("minImageWidthPx", prefs.minImageWidthPx)
                put("minImageHeightPx", prefs.minImageHeightPx)
                put("hideTrackingPixels", prefs.hideTrackingPixels)
            })

            put("network", JSONObject().apply {
                put("userAgentPreset", prefs.userAgentPreset.name)
                put("customUserAgent", prefs.customUserAgent)
                put("sendRefererHeader", prefs.sendRefererHeader)
                put("maxRetries", prefs.maxRetries)
                put("cookiesEnabled", prefs.cookiesEnabled)
                // Intentionally exclude proxy username/password from exported JSON backups
                put("proxy", JSONObject().apply {
                    put("enabled", prefs.proxyConfig.enabled)
                    put("mode", prefs.proxyConfig.mode.name)
                    put("type", prefs.proxyConfig.type.name)
                    put("host", prefs.proxyConfig.host)
                    put("port", prefs.proxyConfig.port)
                })
            })

            put("download", JSONObject().apply {
                put("baseFolderDisplay", prefs.baseFolderDisplay)
                put("projectSubfolderPattern", prefs.projectSubfolderPattern.name)
                put("concurrentDownloads", prefs.concurrentDownloads)
                put("downloadDelayMs", prefs.downloadDelayMs)
                put("qualityPreset", prefs.defaultQualityPreset.name)
                put("maxWidth", prefs.defaultMaxWidth.name)
                put("outputFormat", prefs.defaultOutputFormat.name)
                put("skipDuplicates", prefs.skipDuplicates)
                put("exportZipByDefault", prefs.exportZipByDefault)
                put("useForegroundService", prefs.useForegroundService)
                put("fileNamingTemplate", prefs.fileNamingTemplate.name)
                put("customFileNamePattern", prefs.customFileNamePattern)
                put("zeroPadWidth", prefs.zeroPadWidth.name)
            })
        }
        return root.toString(2)
    }

    fun decode(jsonString: String, current: AppPreferences = AppPreferences()): Result<AppPreferences> =
        runCatching {
            val root = JSONObject(jsonString)
            val ds = root.optJSONObject("deepScan")
            val ex = root.optJSONObject("extraction")
            val net = root.optJSONObject("network")
            val dl = root.optJSONObject("download")

            val rawStyle = root.optString("visualStyle", "")
            val wasLegacyOled = rawStyle.equals("OLED_BLACK", ignoreCase = true)
            current.copy(
                visualStyle = if (rawStyle.isNotBlank()) VisualStyle.fromStoredName(rawStyle) else current.visualStyle,
                themeMode = root.optEnum("themeMode", if (wasLegacyOled) ThemeMode.DARK else current.themeMode),
                oledTrueBlack = root.optBoolean("oledTrueBlack", if (wasLegacyOled) true else current.oledTrueBlack),
                dynamicColor = root.optBoolean("dynamicColor", current.dynamicColor),
                colorPalette = root.optEnum("colorPalette", current.colorPalette),
                customTheme = root.optJSONObject("customTheme")?.let { decodeCustomTheme(it, current.customTheme) }
                    ?: current.customTheme,
                language = root.optString("language", current.language.tag).let { AppLanguage.fromTag(it) },
                privateScanEnabled = root.optBoolean("privateScanEnabled", current.privateScanEnabled),
                githubRepoSlug = root.optString("githubRepoSlug", current.githubRepoSlug).ifBlank { current.githubRepoSlug },

                deepScanMode = ds?.optEnum("mode", current.deepScanMode) ?: current.deepScanMode,
                deepScanAllPages = ds?.optBoolean("scanAllPages", current.deepScanAllPages) ?: current.deepScanAllPages,
                deepScanMaxPages = (ds?.optInt("maxGalleryPages", current.deepScanMaxPages) ?: current.deepScanMaxPages).coerceIn(1, 50),
                deepScanUnlimited = ds?.optBoolean("unlimited", current.deepScanUnlimited) ?: current.deepScanUnlimited,
                deepScanLimit = (ds?.optInt("limit", current.deepScanLimit) ?: current.deepScanLimit).coerceIn(5, 500),
                deepScanWorkers = (ds?.optInt("workers", current.deepScanWorkers) ?: current.deepScanWorkers).coerceIn(1, 10),
                deepScanTimeoutSec = (ds?.optInt("timeoutSec", current.deepScanTimeoutSec) ?: current.deepScanTimeoutSec).coerceIn(5, 60),
                deepScanDelayMs = (ds?.optInt("delayMs", current.deepScanDelayMs) ?: current.deepScanDelayMs).coerceIn(0, 2000),
                deepScanSameDomainOnly = ds?.optBoolean("sameDomainOnly", current.deepScanSameDomainOnly) ?: current.deepScanSameDomainOnly,
                deepScanOnlyImgWrappedLinks = ds?.optBoolean("onlyImgWrappedLinks", current.deepScanOnlyImgWrappedLinks) ?: current.deepScanOnlyImgWrappedLinks,
                deepScanIncludeKeywords = ds?.optString("includeKeywords", current.deepScanIncludeKeywords) ?: current.deepScanIncludeKeywords,
                deepScanExcludeKeywords = ds?.optString("excludeKeywords", current.deepScanExcludeKeywords) ?: current.deepScanExcludeKeywords,
                deepScanResultMode = ds?.optEnum("resultMode", current.deepScanResultMode) ?: current.deepScanResultMode,

                standardHtmlEnabled = ex?.optBoolean("standardHtmlEnabled", current.standardHtmlEnabled) ?: current.standardHtmlEnabled,
                resolveOriginals = ex?.optBoolean("resolveOriginals", current.resolveOriginals) ?: current.resolveOriginals,
                autoJsFallback = ex?.optBoolean("autoJsFallback", current.autoJsFallback) ?: current.autoJsFallback,
                jsWaitTimeMs = (ex?.optInt("jsWaitTimeMs", current.jsWaitTimeMs) ?: current.jsWaitTimeMs).coerceIn(500, 8000),
                minImageWidthPx = (ex?.optInt("minImageWidthPx", current.minImageWidthPx) ?: current.minImageWidthPx).coerceIn(0, 1000),
                minImageHeightPx = (ex?.optInt("minImageHeightPx", current.minImageHeightPx) ?: current.minImageHeightPx).coerceIn(0, 1000),
                hideTrackingPixels = ex?.optBoolean("hideTrackingPixels", current.hideTrackingPixels) ?: current.hideTrackingPixels,

                userAgentPreset = net?.optEnum("userAgentPreset", current.userAgentPreset) ?: current.userAgentPreset,
                customUserAgent = net?.optString("customUserAgent", current.customUserAgent) ?: current.customUserAgent,
                sendRefererHeader = net?.optBoolean("sendRefererHeader", current.sendRefererHeader) ?: current.sendRefererHeader,
                maxRetries = (net?.optInt("maxRetries", current.maxRetries) ?: current.maxRetries).coerceIn(0, 5),
                cookiesEnabled = net?.optBoolean("cookiesEnabled", current.cookiesEnabled) ?: current.cookiesEnabled,
                proxyConfig = net?.optJSONObject("proxy")?.let { p ->
                    ProxyConfig(
                        enabled = p.optBoolean("enabled", current.proxyConfig.enabled),
                        mode = p.optEnum("mode", current.proxyConfig.mode),
                        type = p.optEnum("type", current.proxyConfig.type),
                        host = p.optString("host", current.proxyConfig.host),
                        port = p.optInt("port", current.proxyConfig.port).coerceIn(1, 65535),
                        username = current.proxyConfig.username,
                        password = current.proxyConfig.password
                    )
                } ?: current.proxyConfig,

                baseFolderDisplay = dl?.optString("baseFolderDisplay", current.baseFolderDisplay) ?: current.baseFolderDisplay,
                projectSubfolderPattern = dl?.optEnum("projectSubfolderPattern", current.projectSubfolderPattern) ?: current.projectSubfolderPattern,
                concurrentDownloads = (dl?.optInt("concurrentDownloads", current.concurrentDownloads) ?: current.concurrentDownloads).coerceIn(1, 6),
                downloadDelayMs = (dl?.optInt("downloadDelayMs", current.downloadDelayMs) ?: current.downloadDelayMs).coerceIn(0, 2000),
                defaultQualityPreset = dl?.optEnum("qualityPreset", current.defaultQualityPreset) ?: current.defaultQualityPreset,
                defaultMaxWidth = dl?.optEnum("maxWidth", current.defaultMaxWidth) ?: current.defaultMaxWidth,
                defaultOutputFormat = dl?.optEnum("outputFormat", current.defaultOutputFormat) ?: current.defaultOutputFormat,
                skipDuplicates = dl?.optBoolean("skipDuplicates", current.skipDuplicates) ?: current.skipDuplicates,
                exportZipByDefault = dl?.optBoolean("exportZipByDefault", current.exportZipByDefault) ?: current.exportZipByDefault,
                useForegroundService = dl?.optBoolean("useForegroundService", current.useForegroundService) ?: current.useForegroundService,
                fileNamingTemplate = dl?.optEnum("fileNamingTemplate", current.fileNamingTemplate) ?: current.fileNamingTemplate,
                customFileNamePattern = dl?.optString("customFileNamePattern", current.customFileNamePattern)
                    ?.takeIf { it.isNotBlank() } ?: current.customFileNamePattern,
                zeroPadWidth = dl?.optEnum("zeroPadWidth", current.zeroPadWidth) ?: current.zeroPadWidth
            )
        }

    fun encodeCustomTheme(cfg: CustomThemeConfig): JSONObject = JSONObject().apply {
        put("enabled", cfg.enabled)
        put("useCustomColors", cfg.useCustomColors)
        put("primaryHex", cfg.primaryHex)
        put("secondaryHex", cfg.secondaryHex)
        put("backgroundHex", cfg.backgroundHex)
        put("surfaceHex", cfg.surfaceHex)
        if (cfg.cornerRadiusOverrideDp != null) put("cornerRadiusOverrideDp", cfg.cornerRadiusOverrideDp)
        if (cfg.borderStyle != null) put("borderStyle", cfg.borderStyle.name)
        if (cfg.glassTranslucency != null) put("glassTranslucency", cfg.glassTranslucency.toDouble())
        put("density", cfg.density.name)
        put("motionStyle", cfg.motionStyle.name)
    }

    fun decodeCustomTheme(obj: JSONObject, fallback: CustomThemeConfig = CustomThemeConfig()): CustomThemeConfig {
        val rawCorner = if (obj.has("cornerRadiusOverrideDp") && !obj.isNull("cornerRadiusOverrideDp")) {
            obj.optInt("cornerRadiusOverrideDp", 16).coerceIn(6, 28)
        } else null
        val rawBorder = obj.optString("borderStyle", "").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { enumValueOf<ThemeBorderStyle>(raw) }.getOrNull()
        }
        val rawGlass = if (obj.has("glassTranslucency") && !obj.isNull("glassTranslucency")) {
            obj.optDouble("glassTranslucency", 0.88).toFloat().coerceIn(0.45f, 1.0f)
        } else null
        return CustomThemeConfig(
            enabled = obj.optBoolean("enabled", fallback.enabled),
            useCustomColors = obj.optBoolean("useCustomColors", fallback.useCustomColors),
            primaryHex = obj.optString("primaryHex", fallback.primaryHex).ifBlank { fallback.primaryHex },
            secondaryHex = obj.optString("secondaryHex", fallback.secondaryHex).ifBlank { fallback.secondaryHex },
            backgroundHex = obj.optString("backgroundHex", fallback.backgroundHex),
            surfaceHex = obj.optString("surfaceHex", fallback.surfaceHex),
            cornerRadiusOverrideDp = rawCorner,
            borderStyle = rawBorder,
            glassTranslucency = rawGlass,
            density = obj.optEnum("density", fallback.density),
            motionStyle = obj.optEnum("motionStyle", fallback.motionStyle)
        )
    }

    private inline fun <reified T : Enum<T>> JSONObject.optEnum(key: String, fallback: T): T {
        val raw = optString(key, "")
        if (raw.isBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
