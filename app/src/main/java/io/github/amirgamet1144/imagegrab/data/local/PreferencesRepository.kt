package io.github.amirgamet1144.imagegrab.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.amirgamet1144.imagegrab.domain.model.AppLanguage
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.ColorPaletteSeed
import io.github.amirgamet1144.imagegrab.domain.model.CustomThemeConfig
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanMode
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanResultMode
import io.github.amirgamet1144.imagegrab.domain.model.FileNamingTemplate
import io.github.amirgamet1144.imagegrab.domain.model.FilenameTemplateFormatter
import io.github.amirgamet1144.imagegrab.domain.model.GalleryOverrides
import io.github.amirgamet1144.imagegrab.domain.model.MaxWidthOption
import io.github.amirgamet1144.imagegrab.domain.model.OutputFormat
import io.github.amirgamet1144.imagegrab.domain.model.ProjectNameMode
import io.github.amirgamet1144.imagegrab.domain.model.ProxyConfig
import io.github.amirgamet1144.imagegrab.domain.model.ProxyMode
import io.github.amirgamet1144.imagegrab.domain.model.ProxyType
import io.github.amirgamet1144.imagegrab.domain.model.QualityPreset
import io.github.amirgamet1144.imagegrab.domain.model.SiteProfilePreset
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMode
import io.github.amirgamet1144.imagegrab.domain.model.UserAgentPreset
import io.github.amirgamet1144.imagegrab.domain.model.VisualStyle
import io.github.amirgamet1144.imagegrab.domain.model.ZeroPadWidth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "imagegrab_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        // Visual & Language
        val VISUAL_STYLE = stringPreferencesKey("visual_style")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val OLED_TRUE_BLACK = booleanPreferencesKey("oled_true_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val COLOR_PALETTE = stringPreferencesKey("color_palette")
        val CUSTOM_THEME_JSON = stringPreferencesKey("custom_theme_json")
        val LANGUAGE = stringPreferencesKey("language")
        val PRIVATE_SCAN_ENABLED = booleanPreferencesKey("private_scan_enabled")

        // Deep Gallery Scan
        val DEEP_SCAN_MODE = stringPreferencesKey("deep_scan_mode")
        val DEEP_SCAN_ALL_PAGES = booleanPreferencesKey("deep_scan_all_pages")
        val DEEP_SCAN_MAX_PAGES = intPreferencesKey("deep_scan_max_pages")
        val DEEP_SCAN_UNLIMITED = booleanPreferencesKey("deep_scan_unlimited")
        val DEEP_SCAN_LIMIT = intPreferencesKey("deep_scan_limit")
        val DEEP_SCAN_WORKERS = intPreferencesKey("deep_scan_workers")
        val DEEP_SCAN_TIMEOUT_SEC = intPreferencesKey("deep_scan_timeout_sec")
        val DEEP_SCAN_DELAY_MS = intPreferencesKey("deep_scan_delay_ms")
        val DEEP_SCAN_SAME_DOMAIN = booleanPreferencesKey("deep_scan_same_domain")
        val DEEP_SCAN_ONLY_IMG_LINKS = booleanPreferencesKey("deep_scan_only_img_links")
        val DEEP_SCAN_INCLUDE_KW = stringPreferencesKey("deep_scan_include_kw")
        val DEEP_SCAN_EXCLUDE_KW = stringPreferencesKey("deep_scan_exclude_kw")
        val DEEP_SCAN_RESULT_MODE = stringPreferencesKey("deep_scan_result_mode")

        // Modular Extraction Engine
        val STANDARD_HTML_ENABLED = booleanPreferencesKey("standard_html_enabled")
        val RESOLVE_ORIGINALS = booleanPreferencesKey("resolve_originals")
        val AUTO_JS_FALLBACK = booleanPreferencesKey("auto_js_fallback")
        val JS_WAIT_TIME_MS = intPreferencesKey("js_wait_time_ms")
        val MIN_IMAGE_WIDTH_PX = intPreferencesKey("min_image_width_px")
        val MIN_IMAGE_HEIGHT_PX = intPreferencesKey("min_image_height_px")
        val HIDE_TRACKING_PIXELS = booleanPreferencesKey("hide_tracking_pixels")

        // Network & Request Settings
        val USER_AGENT_PRESET = stringPreferencesKey("user_agent_preset")
        val CUSTOM_USER_AGENT = stringPreferencesKey("custom_user_agent")
        val SEND_REFERER_HEADER = booleanPreferencesKey("send_referer_header")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val COOKIES_ENABLED = booleanPreferencesKey("cookies_enabled")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_MODE = stringPreferencesKey("proxy_mode")
        val PROXY_TYPE = stringPreferencesKey("proxy_type")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val PROXY_USERNAME = stringPreferencesKey("proxy_username")
        val PROXY_PASSWORD = stringPreferencesKey("proxy_password")

        // Download & Storage Defaults
        val BASE_FOLDER_DISPLAY = stringPreferencesKey("base_folder_display")
        val CUSTOM_BASE_FOLDER_URI = stringPreferencesKey("custom_base_folder_uri")
        val PROJECT_SUBFOLDER_PATTERN = stringPreferencesKey("project_subfolder_pattern")
        val CONCURRENT_DOWNLOADS = intPreferencesKey("concurrent_downloads")
        val DOWNLOAD_DELAY_MS = intPreferencesKey("download_delay_ms")
        val QUALITY_PRESET = stringPreferencesKey("quality_preset")
        val MAX_WIDTH = stringPreferencesKey("max_width")
        val OUTPUT_FORMAT = stringPreferencesKey("output_format")
        val SKIP_DUPLICATES = booleanPreferencesKey("skip_duplicates")
        val EXPORT_ZIP_DEFAULT = booleanPreferencesKey("export_zip_default")
        val USE_FOREGROUND_SERVICE = booleanPreferencesKey("use_foreground_service")
        val FILE_NAMING_TEMPLATE = stringPreferencesKey("file_naming_template")
        val CUSTOM_FILE_NAME_PATTERN = stringPreferencesKey("custom_file_name_pattern")
        val ZERO_PAD_WIDTH = stringPreferencesKey("zero_pad_width")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
        val VERBOSE_DEBUG_LOGGING = booleanPreferencesKey("verbose_debug_logging")
        val DOMAIN_PROFILES_JSON = stringPreferencesKey("domain_profiles_json")
        val CUSTOM_SITE_PROFILES_JSON = stringPreferencesKey("custom_site_profiles_json")
    }

    private val defaults = AppPreferences()

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val storedStyle = prefs[Keys.VISUAL_STYLE]
        val wasLegacyOled = storedStyle.equals("OLED_BLACK", ignoreCase = true)
        val resolvedStyle = if (storedStyle != null) VisualStyle.fromStoredName(storedStyle) else defaults.visualStyle
        val resolvedOled = prefs[Keys.OLED_TRUE_BLACK] ?: wasLegacyOled
        val resolvedTheme = prefs[Keys.THEME_MODE]?.let { enumOrNull<ThemeMode>(it) }
            ?: if (wasLegacyOled) ThemeMode.DARK else defaults.themeMode
        AppPreferences(
            visualStyle = resolvedStyle,
            themeMode = resolvedTheme,
            oledTrueBlack = resolvedOled,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: defaults.dynamicColor,
            colorPalette = prefs[Keys.COLOR_PALETTE]?.let { enumOrNull<ColorPaletteSeed>(it) } ?: defaults.colorPalette,
            customTheme = prefs[Keys.CUSTOM_THEME_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { SettingsJsonCodec.decodeCustomTheme(JSONObject(raw), defaults.customTheme) }
                    .getOrDefault(defaults.customTheme)
            } ?: defaults.customTheme,
            language = prefs[Keys.LANGUAGE]?.let { AppLanguage.fromTag(it) } ?: AppLanguage.fromSystemLocale(),
            privateScanEnabled = prefs[Keys.PRIVATE_SCAN_ENABLED] ?: defaults.privateScanEnabled,

            deepScanMode = prefs[Keys.DEEP_SCAN_MODE]?.let { enumOrNull<DeepScanMode>(it) } ?: defaults.deepScanMode,
            deepScanAllPages = prefs[Keys.DEEP_SCAN_ALL_PAGES] ?: defaults.deepScanAllPages,
            deepScanMaxPages = (prefs[Keys.DEEP_SCAN_MAX_PAGES] ?: defaults.deepScanMaxPages).coerceIn(1, 50),
            deepScanUnlimited = prefs[Keys.DEEP_SCAN_UNLIMITED] ?: defaults.deepScanUnlimited,
            deepScanLimit = (prefs[Keys.DEEP_SCAN_LIMIT] ?: defaults.deepScanLimit).coerceIn(5, 500),
            deepScanWorkers = prefs[Keys.DEEP_SCAN_WORKERS] ?: defaults.deepScanWorkers,
            deepScanTimeoutSec = prefs[Keys.DEEP_SCAN_TIMEOUT_SEC] ?: defaults.deepScanTimeoutSec,
            deepScanDelayMs = prefs[Keys.DEEP_SCAN_DELAY_MS] ?: defaults.deepScanDelayMs,
            deepScanSameDomainOnly = prefs[Keys.DEEP_SCAN_SAME_DOMAIN] ?: defaults.deepScanSameDomainOnly,
            deepScanOnlyImgWrappedLinks = prefs[Keys.DEEP_SCAN_ONLY_IMG_LINKS] ?: defaults.deepScanOnlyImgWrappedLinks,
            deepScanIncludeKeywords = prefs[Keys.DEEP_SCAN_INCLUDE_KW] ?: defaults.deepScanIncludeKeywords,
            deepScanExcludeKeywords = prefs[Keys.DEEP_SCAN_EXCLUDE_KW] ?: defaults.deepScanExcludeKeywords,
            deepScanResultMode = prefs[Keys.DEEP_SCAN_RESULT_MODE]?.let { enumOrNull<DeepScanResultMode>(it) }
                ?: defaults.deepScanResultMode,

            standardHtmlEnabled = prefs[Keys.STANDARD_HTML_ENABLED] ?: defaults.standardHtmlEnabled,
            resolveOriginals = prefs[Keys.RESOLVE_ORIGINALS] ?: defaults.resolveOriginals,
            autoJsFallback = prefs[Keys.AUTO_JS_FALLBACK] ?: defaults.autoJsFallback,
            jsWaitTimeMs = prefs[Keys.JS_WAIT_TIME_MS] ?: defaults.jsWaitTimeMs,
            minImageWidthPx = prefs[Keys.MIN_IMAGE_WIDTH_PX] ?: defaults.minImageWidthPx,
            minImageHeightPx = prefs[Keys.MIN_IMAGE_HEIGHT_PX] ?: defaults.minImageHeightPx,
            hideTrackingPixels = prefs[Keys.HIDE_TRACKING_PIXELS] ?: defaults.hideTrackingPixels,

            userAgentPreset = prefs[Keys.USER_AGENT_PRESET]?.let { enumOrNull<UserAgentPreset>(it) }
                ?: defaults.userAgentPreset,
            customUserAgent = prefs[Keys.CUSTOM_USER_AGENT] ?: defaults.customUserAgent,
            sendRefererHeader = prefs[Keys.SEND_REFERER_HEADER] ?: defaults.sendRefererHeader,
            maxRetries = prefs[Keys.MAX_RETRIES] ?: defaults.maxRetries,
            cookiesEnabled = prefs[Keys.COOKIES_ENABLED] ?: defaults.cookiesEnabled,
            proxyConfig = ProxyConfig(
                enabled = prefs[Keys.PROXY_ENABLED] ?: defaults.proxyConfig.enabled,
                mode = prefs[Keys.PROXY_MODE]?.let { enumOrNull<ProxyMode>(it) } ?: defaults.proxyConfig.mode,
                type = prefs[Keys.PROXY_TYPE]?.let { enumOrNull<ProxyType>(it) } ?: defaults.proxyConfig.type,
                host = prefs[Keys.PROXY_HOST] ?: defaults.proxyConfig.host,
                port = (prefs[Keys.PROXY_PORT] ?: defaults.proxyConfig.port).coerceIn(1, 65535),
                username = prefs[Keys.PROXY_USERNAME] ?: defaults.proxyConfig.username,
                password = prefs[Keys.PROXY_PASSWORD] ?: defaults.proxyConfig.password
            ),

            baseFolderDisplay = prefs[Keys.BASE_FOLDER_DISPLAY] ?: defaults.baseFolderDisplay,
            customBaseFolderUri = prefs[Keys.CUSTOM_BASE_FOLDER_URI]?.takeIf { it.isNotBlank() },
            projectSubfolderPattern = prefs[Keys.PROJECT_SUBFOLDER_PATTERN]?.let { enumOrNull<ProjectNameMode>(it) }
                ?: defaults.projectSubfolderPattern,
            concurrentDownloads = (prefs[Keys.CONCURRENT_DOWNLOADS] ?: defaults.concurrentDownloads).coerceIn(1, 6),
            downloadDelayMs = (prefs[Keys.DOWNLOAD_DELAY_MS] ?: defaults.downloadDelayMs).coerceIn(0, 2000),
            defaultQualityPreset = prefs[Keys.QUALITY_PRESET]?.let { enumOrNull<QualityPreset>(it) }
                ?: defaults.defaultQualityPreset,
            defaultMaxWidth = prefs[Keys.MAX_WIDTH]?.let { enumOrNull<MaxWidthOption>(it) }
                ?: defaults.defaultMaxWidth,
            defaultOutputFormat = prefs[Keys.OUTPUT_FORMAT]?.let { enumOrNull<OutputFormat>(it) }
                ?: defaults.defaultOutputFormat,
            skipDuplicates = prefs[Keys.SKIP_DUPLICATES] ?: defaults.skipDuplicates,
            exportZipByDefault = prefs[Keys.EXPORT_ZIP_DEFAULT] ?: defaults.exportZipByDefault,
            useForegroundService = prefs[Keys.USE_FOREGROUND_SERVICE] ?: defaults.useForegroundService,
            fileNamingTemplate = prefs[Keys.FILE_NAMING_TEMPLATE]?.let { enumOrNull<FileNamingTemplate>(it) }
                ?: defaults.fileNamingTemplate,
            customFileNamePattern = prefs[Keys.CUSTOM_FILE_NAME_PATTERN]?.takeIf { it.isNotBlank() }
                ?: defaults.customFileNamePattern,
            zeroPadWidth = prefs[Keys.ZERO_PAD_WIDTH]?.let { enumOrNull<ZeroPadWidth>(it) }
                ?: defaults.zeroPadWidth,
            githubRepoSlug = prefs[Keys.GITHUB_REPO_SLUG]?.takeIf { it.isNotBlank() } ?: defaults.githubRepoSlug,
            verboseDebugLogging = prefs[Keys.VERBOSE_DEBUG_LOGGING] ?: defaults.verboseDebugLogging
        )
    }

    // Visual & Language
    suspend fun setVisualStyle(style: VisualStyle) {
        context.dataStore.edit { it[Keys.VISUAL_STYLE] = style.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setOledTrueBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.OLED_TRUE_BLACK] = enabled }
    }

    suspend fun setPrivateScanEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PRIVATE_SCAN_ENABLED] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setColorPalette(palette: ColorPaletteSeed) {
        context.dataStore.edit { it[Keys.COLOR_PALETTE] = palette.name }
    }

    suspend fun setCustomTheme(config: CustomThemeConfig) {
        context.dataStore.edit {
            it[Keys.CUSTOM_THEME_JSON] = SettingsJsonCodec.encodeCustomTheme(config).toString()
        }
    }

    suspend fun resetCustomTheme() {
        context.dataStore.edit {
            it.remove(Keys.CUSTOM_THEME_JSON)
            it[Keys.COLOR_PALETTE] = defaults.colorPalette.name
            it[Keys.DYNAMIC_COLOR] = defaults.dynamicColor
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.tag }
    }

    suspend fun setFileNamingTemplate(template: FileNamingTemplate) {
        context.dataStore.edit { it[Keys.FILE_NAMING_TEMPLATE] = template.name }
    }

    suspend fun setCustomFileNamePattern(pattern: String) {
        val clean = pattern.trim().take(120)
            .ifBlank { FilenameTemplateFormatter.DEFAULT_CUSTOM_PATTERN }
        context.dataStore.edit { it[Keys.CUSTOM_FILE_NAME_PATTERN] = clean }
    }

    suspend fun setZeroPadWidth(width: ZeroPadWidth) {
        context.dataStore.edit { it[Keys.ZERO_PAD_WIDTH] = width.name }
    }

    suspend fun setGithubRepoSlug(slug: String) {
        val clean = slug.trim().removePrefix("https://github.com/").removePrefix("http://github.com/").trim('/')
        context.dataStore.edit { it[Keys.GITHUB_REPO_SLUG] = clean.ifBlank { defaults.githubRepoSlug } }
    }

    suspend fun setVerboseDebugLogging(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VERBOSE_DEBUG_LOGGING] = enabled }
    }

    // Deep Gallery Scan setters
    suspend fun setDeepScanMode(mode: DeepScanMode) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_MODE] = mode.name }
    }

    suspend fun setDeepScanAllPages(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_ALL_PAGES] = enabled }
    }

    suspend fun setDeepScanMaxPages(pages: Int) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_MAX_PAGES] = pages.coerceIn(1, 50) }
    }

    suspend fun setDeepScanUnlimited(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_UNLIMITED] = enabled }
    }

    suspend fun setDeepScanLimit(limit: Int) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_LIMIT] = limit.coerceIn(5, 500) }
    }

    suspend fun setDeepScanWorkers(workers: Int) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_WORKERS] = workers.coerceIn(1, 10) }
    }

    suspend fun setDeepScanTimeoutSec(seconds: Int) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_TIMEOUT_SEC] = seconds.coerceIn(5, 60) }
    }

    suspend fun setDeepScanDelayMs(delayMs: Int) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_DELAY_MS] = delayMs.coerceIn(0, 2000) }
    }

    suspend fun setDeepScanSameDomainOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_SAME_DOMAIN] = enabled }
    }

    suspend fun setDeepScanOnlyImgWrappedLinks(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_ONLY_IMG_LINKS] = enabled }
    }

    suspend fun setDeepScanIncludeKeywords(keywords: String) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_INCLUDE_KW] = keywords }
    }

    suspend fun setDeepScanExcludeKeywords(keywords: String) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_EXCLUDE_KW] = keywords }
    }

    suspend fun setDeepScanResultMode(mode: DeepScanResultMode) {
        context.dataStore.edit { it[Keys.DEEP_SCAN_RESULT_MODE] = mode.name }
    }

    // Extraction Engine setters
    suspend fun setStandardHtmlEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STANDARD_HTML_ENABLED] = enabled }
    }

    suspend fun setResolveOriginals(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RESOLVE_ORIGINALS] = enabled }
    }

    suspend fun setAutoJsFallback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_JS_FALLBACK] = enabled }
    }

    suspend fun setJsWaitTimeMs(waitMs: Int) {
        context.dataStore.edit { it[Keys.JS_WAIT_TIME_MS] = waitMs.coerceIn(500, 8000) }
    }

    suspend fun setMinImageWidthPx(px: Int) {
        context.dataStore.edit { it[Keys.MIN_IMAGE_WIDTH_PX] = px.coerceIn(0, 1000) }
    }

    suspend fun setMinImageHeightPx(px: Int) {
        context.dataStore.edit { it[Keys.MIN_IMAGE_HEIGHT_PX] = px.coerceIn(0, 1000) }
    }

    suspend fun setHideTrackingPixels(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_TRACKING_PIXELS] = enabled }
    }

    // Network setters
    suspend fun setUserAgentPreset(preset: UserAgentPreset) {
        context.dataStore.edit { it[Keys.USER_AGENT_PRESET] = preset.name }
    }

    suspend fun setCustomUserAgent(ua: String) {
        context.dataStore.edit { it[Keys.CUSTOM_USER_AGENT] = ua }
    }

    suspend fun setSendRefererHeader(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SEND_REFERER_HEADER] = enabled }
    }

    suspend fun setMaxRetries(retries: Int) {
        context.dataStore.edit { it[Keys.MAX_RETRIES] = retries.coerceIn(0, 5) }
    }

    suspend fun setCookiesEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.COOKIES_ENABLED] = enabled }
    }

    suspend fun setProxyConfig(config: ProxyConfig) {
        context.dataStore.edit {
            it[Keys.PROXY_ENABLED] = config.enabled
            it[Keys.PROXY_MODE] = config.mode.name
            it[Keys.PROXY_TYPE] = config.type.name
            it[Keys.PROXY_HOST] = config.host.trim()
            it[Keys.PROXY_PORT] = config.port.coerceIn(1, 65535)
            it[Keys.PROXY_USERNAME] = config.username.trim()
            it[Keys.PROXY_PASSWORD] = config.password
        }
    }

    // Download & Storage setters
    suspend fun setBaseFolder(display: String, uri: String?) {
        context.dataStore.edit {
            it[Keys.BASE_FOLDER_DISPLAY] = display
            it[Keys.CUSTOM_BASE_FOLDER_URI] = uri.orEmpty()
        }
    }

    suspend fun setProjectSubfolderPattern(pattern: ProjectNameMode) {
        context.dataStore.edit { it[Keys.PROJECT_SUBFOLDER_PATTERN] = pattern.name }
    }

    suspend fun setConcurrentDownloads(count: Int) {
        context.dataStore.edit { it[Keys.CONCURRENT_DOWNLOADS] = count.coerceIn(1, 6) }
    }

    suspend fun setDownloadDelayMs(delayMs: Int) {
        context.dataStore.edit { it[Keys.DOWNLOAD_DELAY_MS] = delayMs.coerceIn(0, 2000) }
    }

    suspend fun setDefaultQualityPreset(quality: QualityPreset) {
        context.dataStore.edit { it[Keys.QUALITY_PRESET] = quality.name }
    }

    suspend fun setDefaultMaxWidth(maxWidth: MaxWidthOption) {
        context.dataStore.edit { it[Keys.MAX_WIDTH] = maxWidth.name }
    }

    suspend fun setDefaultOutputFormat(format: OutputFormat) {
        context.dataStore.edit { it[Keys.OUTPUT_FORMAT] = format.name }
    }

    suspend fun setSkipDuplicates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SKIP_DUPLICATES] = enabled }
    }

    suspend fun setExportZipByDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.EXPORT_ZIP_DEFAULT] = enabled }
    }

    suspend fun setUseForegroundService(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_FOREGROUND_SERVICE] = enabled }
    }

    suspend fun setDownloadDefaults(
        quality: QualityPreset,
        maxWidth: MaxWidthOption,
        format: OutputFormat,
        skipDuplicates: Boolean,
        exportZip: Boolean
    ) {
        context.dataStore.edit {
            it[Keys.QUALITY_PRESET] = quality.name
            it[Keys.MAX_WIDTH] = maxWidth.name
            it[Keys.OUTPUT_FORMAT] = format.name
            it[Keys.SKIP_DUPLICATES] = skipDuplicates
            it[Keys.EXPORT_ZIP_DEFAULT] = exportZip
        }
    }

    // Atomic per-section resets
    suspend fun resetDeepScanDefaults() {
        context.dataStore.edit {
            it[Keys.DEEP_SCAN_MODE] = defaults.deepScanMode.name
            it[Keys.DEEP_SCAN_ALL_PAGES] = defaults.deepScanAllPages
            it[Keys.DEEP_SCAN_MAX_PAGES] = defaults.deepScanMaxPages
            it[Keys.DEEP_SCAN_UNLIMITED] = defaults.deepScanUnlimited
            it[Keys.DEEP_SCAN_LIMIT] = defaults.deepScanLimit
            it[Keys.DEEP_SCAN_WORKERS] = defaults.deepScanWorkers
            it[Keys.DEEP_SCAN_TIMEOUT_SEC] = defaults.deepScanTimeoutSec
            it[Keys.DEEP_SCAN_DELAY_MS] = defaults.deepScanDelayMs
            it[Keys.DEEP_SCAN_SAME_DOMAIN] = defaults.deepScanSameDomainOnly
            it[Keys.DEEP_SCAN_ONLY_IMG_LINKS] = defaults.deepScanOnlyImgWrappedLinks
            it[Keys.DEEP_SCAN_INCLUDE_KW] = defaults.deepScanIncludeKeywords
            it[Keys.DEEP_SCAN_EXCLUDE_KW] = defaults.deepScanExcludeKeywords
            it[Keys.DEEP_SCAN_RESULT_MODE] = defaults.deepScanResultMode.name
        }
    }

    suspend fun resetExtractionDefaults() {
        context.dataStore.edit {
            it[Keys.STANDARD_HTML_ENABLED] = defaults.standardHtmlEnabled
            it[Keys.RESOLVE_ORIGINALS] = defaults.resolveOriginals
            it[Keys.DEEP_SCAN_MODE] = defaults.deepScanMode.name
            it[Keys.AUTO_JS_FALLBACK] = defaults.autoJsFallback
            it[Keys.JS_WAIT_TIME_MS] = defaults.jsWaitTimeMs
            it[Keys.MIN_IMAGE_WIDTH_PX] = defaults.minImageWidthPx
            it[Keys.MIN_IMAGE_HEIGHT_PX] = defaults.minImageHeightPx
            it[Keys.HIDE_TRACKING_PIXELS] = defaults.hideTrackingPixels
        }
    }

    suspend fun resetNetworkDefaults() {
        context.dataStore.edit {
            it[Keys.USER_AGENT_PRESET] = defaults.userAgentPreset.name
            it[Keys.CUSTOM_USER_AGENT] = defaults.customUserAgent
            it[Keys.SEND_REFERER_HEADER] = defaults.sendRefererHeader
            it[Keys.MAX_RETRIES] = defaults.maxRetries
            it[Keys.COOKIES_ENABLED] = defaults.cookiesEnabled
            it[Keys.PROXY_ENABLED] = defaults.proxyConfig.enabled
            it[Keys.PROXY_MODE] = defaults.proxyConfig.mode.name
            it[Keys.PROXY_TYPE] = defaults.proxyConfig.type.name
            it[Keys.PROXY_HOST] = defaults.proxyConfig.host
            it[Keys.PROXY_PORT] = defaults.proxyConfig.port
            it[Keys.PROXY_USERNAME] = ""
            it[Keys.PROXY_PASSWORD] = ""
        }
    }

    suspend fun resetDownloadDefaults() {
        context.dataStore.edit {
            it[Keys.BASE_FOLDER_DISPLAY] = defaults.baseFolderDisplay
            it[Keys.CUSTOM_BASE_FOLDER_URI] = ""
            it[Keys.PROJECT_SUBFOLDER_PATTERN] = defaults.projectSubfolderPattern.name
            it[Keys.CONCURRENT_DOWNLOADS] = defaults.concurrentDownloads
            it[Keys.DOWNLOAD_DELAY_MS] = defaults.downloadDelayMs
            it[Keys.QUALITY_PRESET] = defaults.defaultQualityPreset.name
            it[Keys.MAX_WIDTH] = defaults.defaultMaxWidth.name
            it[Keys.OUTPUT_FORMAT] = defaults.defaultOutputFormat.name
            it[Keys.SKIP_DUPLICATES] = defaults.skipDuplicates
            it[Keys.EXPORT_ZIP_DEFAULT] = defaults.exportZipByDefault
            it[Keys.USE_FOREGROUND_SERVICE] = defaults.useForegroundService
        }
    }

    suspend fun resetAllDefaults() {
        context.dataStore.edit { it.clear() }
    }

    suspend fun applyAll(prefs: AppPreferences) {
        context.dataStore.edit {
            it[Keys.VISUAL_STYLE] = prefs.visualStyle.name
            it[Keys.THEME_MODE] = prefs.themeMode.name
            it[Keys.DYNAMIC_COLOR] = prefs.dynamicColor
            it[Keys.LANGUAGE] = prefs.language.tag

            it[Keys.DEEP_SCAN_MODE] = prefs.deepScanMode.name
            it[Keys.DEEP_SCAN_ALL_PAGES] = prefs.deepScanAllPages
            it[Keys.DEEP_SCAN_MAX_PAGES] = prefs.deepScanMaxPages.coerceIn(1, 50)
            it[Keys.DEEP_SCAN_UNLIMITED] = prefs.deepScanUnlimited
            it[Keys.DEEP_SCAN_LIMIT] = prefs.deepScanLimit.coerceIn(5, 500)
            it[Keys.DEEP_SCAN_WORKERS] = prefs.deepScanWorkers.coerceIn(1, 10)
            it[Keys.DEEP_SCAN_TIMEOUT_SEC] = prefs.deepScanTimeoutSec.coerceIn(5, 60)
            it[Keys.DEEP_SCAN_DELAY_MS] = prefs.deepScanDelayMs.coerceIn(0, 2000)
            it[Keys.DEEP_SCAN_SAME_DOMAIN] = prefs.deepScanSameDomainOnly
            it[Keys.DEEP_SCAN_ONLY_IMG_LINKS] = prefs.deepScanOnlyImgWrappedLinks
            it[Keys.DEEP_SCAN_INCLUDE_KW] = prefs.deepScanIncludeKeywords
            it[Keys.DEEP_SCAN_EXCLUDE_KW] = prefs.deepScanExcludeKeywords
            it[Keys.DEEP_SCAN_RESULT_MODE] = prefs.deepScanResultMode.name

            it[Keys.STANDARD_HTML_ENABLED] = prefs.standardHtmlEnabled
            it[Keys.RESOLVE_ORIGINALS] = prefs.resolveOriginals
            it[Keys.AUTO_JS_FALLBACK] = prefs.autoJsFallback
            it[Keys.JS_WAIT_TIME_MS] = prefs.jsWaitTimeMs.coerceIn(500, 8000)
            it[Keys.MIN_IMAGE_WIDTH_PX] = prefs.minImageWidthPx.coerceIn(0, 1000)
            it[Keys.MIN_IMAGE_HEIGHT_PX] = prefs.minImageHeightPx.coerceIn(0, 1000)
            it[Keys.HIDE_TRACKING_PIXELS] = prefs.hideTrackingPixels

            it[Keys.USER_AGENT_PRESET] = prefs.userAgentPreset.name
            it[Keys.CUSTOM_USER_AGENT] = prefs.customUserAgent
            it[Keys.SEND_REFERER_HEADER] = prefs.sendRefererHeader
            it[Keys.MAX_RETRIES] = prefs.maxRetries.coerceIn(0, 5)
            it[Keys.COOKIES_ENABLED] = prefs.cookiesEnabled
            it[Keys.PROXY_ENABLED] = prefs.proxyConfig.enabled
            it[Keys.PROXY_MODE] = prefs.proxyConfig.mode.name
            it[Keys.PROXY_TYPE] = prefs.proxyConfig.type.name
            it[Keys.PROXY_HOST] = prefs.proxyConfig.host.trim()
            it[Keys.PROXY_PORT] = prefs.proxyConfig.port.coerceIn(1, 65535)
            it[Keys.PROXY_USERNAME] = prefs.proxyConfig.username.trim()
            it[Keys.PROXY_PASSWORD] = prefs.proxyConfig.password

            it[Keys.BASE_FOLDER_DISPLAY] = prefs.baseFolderDisplay
            it[Keys.CUSTOM_BASE_FOLDER_URI] = prefs.customBaseFolderUri.orEmpty()
            it[Keys.PROJECT_SUBFOLDER_PATTERN] = prefs.projectSubfolderPattern.name
            it[Keys.CONCURRENT_DOWNLOADS] = prefs.concurrentDownloads.coerceIn(1, 6)
            it[Keys.DOWNLOAD_DELAY_MS] = prefs.downloadDelayMs.coerceIn(0, 2000)
            it[Keys.QUALITY_PRESET] = prefs.defaultQualityPreset.name
            it[Keys.MAX_WIDTH] = prefs.defaultMaxWidth.name
            it[Keys.OUTPUT_FORMAT] = prefs.defaultOutputFormat.name
            it[Keys.SKIP_DUPLICATES] = prefs.skipDuplicates
            it[Keys.EXPORT_ZIP_DEFAULT] = prefs.exportZipByDefault
            it[Keys.USE_FOREGROUND_SERVICE] = prefs.useForegroundService
            it[Keys.COLOR_PALETTE] = prefs.colorPalette.name
            it[Keys.CUSTOM_THEME_JSON] = SettingsJsonCodec.encodeCustomTheme(prefs.customTheme).toString()
            it[Keys.FILE_NAMING_TEMPLATE] = prefs.fileNamingTemplate.name
            it[Keys.CUSTOM_FILE_NAME_PATTERN] = prefs.customFileNamePattern
            it[Keys.ZERO_PAD_WIDTH] = prefs.zeroPadWidth.name
            it[Keys.GITHUB_REPO_SLUG] = prefs.githubRepoSlug
        }
    }

    val domainProfilesFlow: Flow<Map<String, GalleryOverrides>> = context.dataStore.data.map { prefs ->
        decodeDomainProfiles(prefs[Keys.DOMAIN_PROFILES_JSON].orEmpty())
    }

    suspend fun saveDomainProfile(domain: String, overrides: GalleryOverrides) {
        val cleanDomain = domain.trim().lowercase().removePrefix("www.")
        if (cleanDomain.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = decodeDomainProfiles(prefs[Keys.DOMAIN_PROFILES_JSON].orEmpty()).toMutableMap()
            if (overrides.hasAnyOverride) {
                current[cleanDomain] = overrides
            } else {
                current.remove(cleanDomain)
            }
            prefs[Keys.DOMAIN_PROFILES_JSON] = encodeDomainProfiles(current)
        }
    }

    suspend fun removeDomainProfile(domain: String) {
        val cleanDomain = domain.trim().lowercase().removePrefix("www.")
        context.dataStore.edit { prefs ->
            val current = decodeDomainProfiles(prefs[Keys.DOMAIN_PROFILES_JSON].orEmpty()).toMutableMap()
            current.remove(cleanDomain)
            prefs[Keys.DOMAIN_PROFILES_JSON] = encodeDomainProfiles(current)
        }
    }

    private fun decodeDomainProfiles(raw: String): Map<String, GalleryOverrides> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, GalleryOverrides>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                val ov = GalleryOverrides.fromJson(obj)
                if (ov.hasAnyOverride) result[k] = ov
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeDomainProfiles(map: Map<String, GalleryOverrides>): String {
        val root = JSONObject()
        map.forEach { (k, ov) ->
            if (ov.hasAnyOverride) root.put(k, ov.toJson())
        }
        return root.toString()
    }

    val customSiteProfilesFlow: Flow<List<SiteProfilePreset>> = context.dataStore.data.map { prefs ->
        decodeSiteProfiles(prefs[Keys.CUSTOM_SITE_PROFILES_JSON].orEmpty())
    }

    suspend fun saveCustomSiteProfile(profile: SiteProfilePreset) {
        context.dataStore.edit { prefs ->
            val list = decodeSiteProfiles(prefs[Keys.CUSTOM_SITE_PROFILES_JSON].orEmpty()).toMutableList()
            val idx = list.indexOfFirst { it.id == profile.id }
            if (idx >= 0) list[idx] = profile else list.add(profile)
            prefs[Keys.CUSTOM_SITE_PROFILES_JSON] = encodeSiteProfiles(list)
        }
    }

    suspend fun removeCustomSiteProfile(id: String) {
        context.dataStore.edit { prefs ->
            val list = decodeSiteProfiles(prefs[Keys.CUSTOM_SITE_PROFILES_JSON].orEmpty()).filterNot { it.id == id }
            prefs[Keys.CUSTOM_SITE_PROFILES_JSON] = encodeSiteProfiles(list)
        }
    }

    private fun decodeSiteProfiles(raw: String): List<SiteProfilePreset> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    SiteProfilePreset.fromJson(obj)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSiteProfiles(list: List<SiteProfilePreset>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? =
        runCatching { enumValueOf<T>(name) }.getOrNull()
}
