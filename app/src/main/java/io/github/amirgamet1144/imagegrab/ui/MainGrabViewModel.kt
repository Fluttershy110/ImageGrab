package io.github.amirgamet1144.imagegrab.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.amirgamet1144.imagegrab.ImageGrabApp
import io.github.amirgamet1144.imagegrab.data.download.ImageDownloadEngine
import io.github.amirgamet1144.imagegrab.data.download.SingleDownloadResult
import io.github.amirgamet1144.imagegrab.data.extraction.HeadlessWebViewExtractor
import io.github.amirgamet1144.imagegrab.data.extraction.ImageExtractor
import io.github.amirgamet1144.imagegrab.data.extraction.JsExtractedCandidate
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.data.extraction.WebViewExtractResult
import io.github.amirgamet1144.imagegrab.data.local.GalleryHistoryEntity
import io.github.amirgamet1144.imagegrab.data.local.SettingsJsonCodec
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import io.github.amirgamet1144.imagegrab.domain.model.AppLanguage
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueRecipe
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueState
import io.github.amirgamet1144.imagegrab.domain.model.BuiltInSiteProfiles
import io.github.amirgamet1144.imagegrab.domain.model.ColorPaletteSeed
import io.github.amirgamet1144.imagegrab.domain.model.CustomThemeConfig
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanMode
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanResultMode
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssue
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticIssueType
import io.github.amirgamet1144.imagegrab.domain.model.DiagnosticSettingKeys
import io.github.amirgamet1144.imagegrab.domain.model.DownloadConfig
import io.github.amirgamet1144.imagegrab.domain.model.DownloadProgressState
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.FileNamingTemplate
import io.github.amirgamet1144.imagegrab.domain.model.GalleryOverrides
import io.github.amirgamet1144.imagegrab.domain.model.ImageFormat
import io.github.amirgamet1144.imagegrab.domain.model.ImageSourceType
import io.github.amirgamet1144.imagegrab.domain.model.InputMode
import io.github.amirgamet1144.imagegrab.domain.model.MaxWidthOption
import io.github.amirgamet1144.imagegrab.domain.model.OutputFormat
import io.github.amirgamet1144.imagegrab.domain.model.ProjectNameMode
import io.github.amirgamet1144.imagegrab.domain.model.ProxyConfig
import io.github.amirgamet1144.imagegrab.domain.model.QualityPreset
import io.github.amirgamet1144.imagegrab.domain.model.ScanErrorCodes
import io.github.amirgamet1144.imagegrab.domain.model.ScanPhase
import io.github.amirgamet1144.imagegrab.domain.model.ScanState
import io.github.amirgamet1144.imagegrab.domain.model.SiteProfilePreset
import io.github.amirgamet1144.imagegrab.domain.model.SortOption
import io.github.amirgamet1144.imagegrab.domain.model.ThemeMode
import io.github.amirgamet1144.imagegrab.domain.model.UserAgentPreset
import io.github.amirgamet1144.imagegrab.domain.model.VisualStyle
import io.github.amirgamet1144.imagegrab.domain.model.ZeroPadWidth
import io.github.amirgamet1144.imagegrab.service.BatchQueueManager
import io.github.amirgamet1144.imagegrab.service.DownloadCoordinator
import io.github.amirgamet1144.imagegrab.util.LocaleHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GalleryFilterState(
    val formatFilter: ImageFormat? = null,
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.ORIGINAL,
    val hideTrackingPixels: Boolean = true,
    val transparentOnly: Boolean = false,
    val animatedOnly: Boolean = false,
    val smartDeduplicate: Boolean = false
)

class MainGrabViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ImageGrabApp
    private val prefsRepo = app.preferencesRepository
    private val historyRepo = app.historyRepository
    private val extractor = ImageExtractor()
    private val downloadEngine = ImageDownloadEngine(application)

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val historyItems: StateFlow<List<GalleryHistoryEntity>> = historyRepo.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarkedItems: StateFlow<List<GalleryHistoryEntity>> = historyRepo.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadProgress: StateFlow<DownloadProgressState> = DownloadCoordinator.progressState

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _htmlInput = MutableStateFlow("")
    val htmlInput: StateFlow<String> = _htmlInput.asStateFlow()

    private val _htmlBaseUrl = MutableStateFlow("")
    val htmlBaseUrl: StateFlow<String> = _htmlBaseUrl.asStateFlow()

    private val _inputMode = MutableStateFlow(InputMode.URL)
    val inputMode: StateFlow<InputMode> = _inputMode.asStateFlow()

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _filterState = MutableStateFlow(GalleryFilterState())
    val filterState: StateFlow<GalleryFilterState> = _filterState.asStateFlow()

    private val _dHashes = MutableStateFlow<Map<String, Long>>(emptyMap())
    private val _isComputingDHashes = MutableStateFlow(false)
    val isComputingDHashes: StateFlow<Boolean> = _isComputingDHashes.asStateFlow()
    private val _hiddenDuplicateCount = MutableStateFlow(0)
    val hiddenDuplicateCount: StateFlow<Int> = _hiddenDuplicateCount.asStateFlow()
    private var dHashJob: Job? = null

    private val _clipboardCandidate = MutableStateFlow<String?>(null)
    val clipboardCandidate: StateFlow<String?> = _clipboardCandidate.asStateFlow()

    private val _isCurrentBookmarked = MutableStateFlow(false)
    val isCurrentBookmarked: StateFlow<Boolean> = _isCurrentBookmarked.asStateFlow()

    private var lastDismissedClipboardUrl: String? = null
    private data class DeepScanCheckpoint(
        val sourceUrl: String,
        val pageTitle: String,
        val usedJs: Boolean,
        val usedDeep: Boolean,
        val stoppedAtMaxPages: Boolean,
        val scannedGalleryPages: Int,
        val maxGalleryPagesLimit: Int,
        val baseSkipped: Int,
        val baseRateLimited: Boolean,
        val totalGalleryLinks: Int,
        @Volatile var imagesSnapshot: List<ExtractedImage>,
        @Volatile var foundAnyDeep: Boolean = false
    )

    private var scanJob: Job? = null
    @Volatile
    private var lastGalleryLinks: List<Pair<String, String>> = emptyList()
    private val scannedGalleryKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    @Volatile
    private var activeCheckpoint: DeepScanCheckpoint? = null
    @Volatile
    private var pausedNetworkGeneration: Long = -1L

    private val _protectedDomains = MutableStateFlow<Set<String>>(emptySet())
    val protectedDomains: StateFlow<Set<String>> = _protectedDomains.asStateFlow()

    private val _verifiedSessionDomains = MutableStateFlow<Set<String>>(emptySet())
    val verifiedSessionDomains: StateFlow<Set<String>> = _verifiedSessionDomains.asStateFlow()

    private val _dismissedMiniBrowserTipDomains = MutableStateFlow<Set<String>>(emptySet())
    val dismissedMiniBrowserTipDomains: StateFlow<Set<String>> = _dismissedMiniBrowserTipDomains.asStateFlow()

    private fun markDomainProtected(rawUrl: String) {
        val domain = normalizeDomainKey(rawUrl)
        if (domain.isBlank()) return
        _verifiedSessionDomains.update { it - domain }
        _protectedDomains.update { it + domain }
    }

    fun markDomainSessionVerified(rawUrl: String) {
        val domain = normalizeDomainKey(rawUrl)
        if (domain.isBlank()) return
        _protectedDomains.update { it - domain }
        _verifiedSessionDomains.update { it + domain }
        DiagnosticLogger.info(
            LogCategory.MINIBROWSER,
            "Verified browser session active for domain=$domain (reusing for crawl/deep scan/thumbnails/downloads)"
        )
    }

    fun dismissMiniBrowserTip(rawUrl: String) {
        val domain = normalizeDomainKey(rawUrl)
        if (domain.isBlank()) return
        _dismissedMiniBrowserTipDomains.update { it + domain }
    }

    fun shouldSuggestMiniBrowser(
        rawUrl: String,
        protectedSet: Set<String> = _protectedDomains.value,
        verifiedSet: Set<String> = _verifiedSessionDomains.value,
        dismissedSet: Set<String> = _dismissedMiniBrowserTipDomains.value
    ): Boolean {
        val domain = normalizeDomainKey(rawUrl)
        if (domain.isBlank()) return false
        return domain in protectedSet && domain !in verifiedSet && domain !in dismissedSet
    }

    val domainProfiles: StateFlow<Map<String, GalleryOverrides>> = prefsRepo.domainProfilesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val customSiteProfiles: StateFlow<List<SiteProfilePreset>> = prefsRepo.customSiteProfilesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val batchQueueState: StateFlow<BatchQueueState> = BatchQueueManager.state

    private val _activeMatchedProfile = MutableStateFlow<Pair<String, String>?>(null) // Pair(domain, profileName)
    val activeMatchedProfile: StateFlow<Pair<String, String>?> = _activeMatchedProfile.asStateFlow()

    private val _activeOverrides = MutableStateFlow(GalleryOverrides())
    val activeOverrides: StateFlow<GalleryOverrides> = _activeOverrides.asStateFlow()

    private val _pendingDomainPrompt = MutableStateFlow<Pair<String, GalleryOverrides>?>(null)
    val pendingDomainPrompt: StateFlow<Pair<String, GalleryOverrides>?> = _pendingDomainPrompt.asStateFlow()

    private val _imageReloadEpoch = MutableStateFlow(0)
    val imageReloadEpoch: StateFlow<Int> = _imageReloadEpoch.asStateFlow()

    private val _dismissedDiagnosticIds = MutableStateFlow<Set<String>>(emptySet())
    private val reportedResetImageIds = mutableSetOf<String>()
    private val reported403ImageIds = mutableSetOf<String>()
    private val _coilErrorCounts = MutableStateFlow(0 to 0) // Pair(resetOrThrottleCount, forbidden403Count)

    private val galleryCacheLock = Any()
    private val galleryResultCache = object : LinkedHashMap<String, ScanState.Success>(12, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ScanState.Success>?): Boolean =
            size > 10
    }

    private fun getCachedGallery(url: String): ScanState.Success? {
        val key = normalizedCompareUrl(url)
        return synchronized(galleryCacheLock) { galleryResultCache[key] }
    }

    private fun putCachedGallery(state: ScanState.Success) {
        if (!state.sourceUrl.startsWith("http", ignoreCase = true) || state.images.isEmpty()) return
        val key = normalizedCompareUrl(state.sourceUrl)
        synchronized(galleryCacheLock) {
            galleryResultCache[key] = state
        }
    }

    fun effectivePreferences(): AppPreferences = _activeOverrides.value.applyTo(preferences.value)

    private fun normalizeDomainKey(rawUrl: String): String =
        UrlUtils.extractDomain(rawUrl).trim().lowercase().removePrefix("www.")

    private fun resolveActiveProxyOverrideForUrl(rawUrl: String, ov: GalleryOverrides): Pair<String, Boolean>? {
        val useProxy = ov.useProxy ?: return null
        val host = normalizeDomainKey(rawUrl)
        return if (host.isNotBlank()) host to useProxy else null
    }

    init {
        viewModelScope.launch {
            combine(preferences, domainProfiles, _activeOverrides) { prefs, domains, ov ->
                Triple(prefs, domains, ov)
            }.collect { (prefs, domains, ov) ->
                HttpClientProvider.currentPrefs = ov.applyTo(prefs)
                HttpClientProvider.domainOverrides = domains
                HttpClientProvider.forceHttp1SafeMode = ov.http1SafeMode == true
                DiagnosticLogger.verboseDebugEnabled = prefs.verboseDebugLogging
                val activeUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
                    ?: (_scanState.value as? ScanState.Scanning)?.activeUrl
                    ?: _urlInput.value
                HttpClientProvider.activeDomainProxyOverride = resolveActiveProxyOverrideForUrl(activeUrl, ov)
            }
        }
    }

    private fun syncHttpClient(targetUrl: String = _urlInput.value) {
        val ov = _activeOverrides.value
        HttpClientProvider.currentPrefs = effectivePreferences()
        HttpClientProvider.domainOverrides = domainProfiles.value
        HttpClientProvider.forceHttp1SafeMode = ov.http1SafeMode == true
        HttpClientProvider.activeDomainProxyOverride = resolveActiveProxyOverrideForUrl(targetUrl, ov)
    }

    private fun normalizedCompareUrl(url: String): String =
        url.trim().substringBefore('#').trimEnd('/').lowercase()

    fun isActivelyScanningUrl(rawUrl: String): Boolean {
        val current = _scanState.value as? ScanState.Scanning ?: return false
        val normalized = UrlUtils.normalizeInputUrl(rawUrl) ?: return false
        return scanJob?.isActive == true &&
            current.activeUrl.isNotBlank() &&
            normalizedCompareUrl(current.activeUrl) == normalizedCompareUrl(normalized)
    }

    val visibleImages: StateFlow<List<ExtractedImage>> = combine(
        _scanState,
        _filterState,
        preferences,
        _dHashes
    ) { state, filter, prefs, hashes ->
        if (state !is ScanState.Success) {
            _hiddenDuplicateCount.value = 0
            return@combine emptyList()
        }
        var list = state.images
        if (filter.hideTrackingPixels) {
            list = list.filterNot { it.isTrackingPixel }
        }
        if (prefs.minImageWidthPx > 0) {
            list = list.filter { it.width == null || it.width >= prefs.minImageWidthPx }
        }
        if (prefs.minImageHeightPx > 0) {
            list = list.filter { it.height == null || it.height >= prefs.minImageHeightPx }
        }
        if (filter.formatFilter != null) {
            list = list.filter { it.format == filter.formatFilter }
        }
        if (filter.transparentOnly) {
            list = list.filter { it.isTransparentCandidate }
        }
        if (filter.animatedOnly) {
            list = list.filter { it.isAnimatedCandidate }
        }
        if (filter.smartDeduplicate && hashes.isNotEmpty()) {
            val dedup = io.github.amirgamet1144.imagegrab.data.extraction.ImageHashHelper.deduplicateByDHash(
                images = list,
                hashes = hashes,
                maxDistance = io.github.amirgamet1144.imagegrab.data.extraction.ImageHashHelper.DEFAULT_MAX_HAMMING_DISTANCE
            )
            _hiddenDuplicateCount.value = dedup.hiddenCount
            list = list.filter { it.id in dedup.keptIds }
        } else {
            _hiddenDuplicateCount.value = 0
        }
        val q = filter.searchQuery.trim()
        if (q.isNotBlank()) {
            list = list.filter {
                it.filename.contains(q, ignoreCase = true) ||
                    it.altText.contains(q, ignoreCase = true) ||
                    it.url.contains(q, ignoreCase = true)
            }
        }
        when (filter.sortOption) {
            SortOption.ORIGINAL -> list.sortedBy { it.orderIndex }
            SortOption.LARGEST -> list.sortedByDescending {
                it.pixelArea.takeIf { area -> area > 0L } ?: (it.fileSizeBytes ?: 0L)
            }
            SortOption.SMALLEST -> list.sortedBy {
                it.pixelArea.takeIf { area -> area > 0L } ?: (it.fileSizeBytes ?: Long.MAX_VALUE)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDiagnostics: StateFlow<List<DiagnosticIssue>> = combine(
        combine(_scanState, downloadProgress, _coilErrorCounts) { scan, dl, coilErrs -> Triple(scan, dl, coilErrs) },
        combine(preferences, _activeOverrides, _dismissedDiagnosticIds) { prefs, ov, dismissed -> Triple(prefs, ov, dismissed) }
    ) { (scan, dl, coilErrs), (prefs, ov, dismissed) ->
        val eff = ov.applyTo(prefs)
        val issues = mutableListOf<DiagnosticIssue>()
        val (coilReset, coil403) = coilErrs

        val dlResetOrThrottle = dl.failedItems.count { item ->
            val r = item.reason.lowercase()
            r.contains("reset") || r.contains("429") || r.contains("503") || r.contains("502") ||
                r.contains("eof") || r.contains("pipe") || r.contains("stream") || r.contains("abort")
        }
        val dl403 = dl.failedItems.count { it.reason.contains("403") }

        val totalReset = coilReset + dlResetOrThrottle
        val total403 = coil403 + dl403

        if (totalReset >= 2 && ov.http1SafeMode != true) {
            issues += DiagnosticIssue(
                id = "high_error_rate",
                type = DiagnosticIssueType.HIGH_ERROR_RATE,
                targetSettingKey = DiagnosticSettingKeys.DEEP_SCAN_WORKERS,
                primaryCount = totalReset
            )
        }
        if (total403 >= 2 && eff.sendRefererHeader) {
            issues += DiagnosticIssue(
                id = "referer_blocked",
                type = DiagnosticIssueType.REFERER_BLOCKED,
                targetSettingKey = DiagnosticSettingKeys.NET_REFERER,
                primaryCount = total403
            )
        }
        if (scan is ScanState.Success) {
            if (scan.remainingGalleryLinks > 0 && !scan.isPausedCheckpoint) {
                issues += DiagnosticIssue(
                    id = "deep_scan_limit_hit",
                    type = DiagnosticIssueType.DEEP_SCAN_LIMIT_HIT,
                    targetSettingKey = DiagnosticSettingKeys.DEEP_SCAN_LIMIT,
                    primaryCount = scan.detectedGalleryLinks,
                    secondaryCount = (scan.detectedGalleryLinks - scan.remainingGalleryLinks).coerceAtLeast(0)
                )
            }
            if (scan.stoppedAtMaxPages) {
                issues += DiagnosticIssue(
                    id = "max_gallery_pages_hit",
                    type = DiagnosticIssueType.MAX_GALLERY_PAGES_HIT,
                    targetSettingKey = DiagnosticSettingKeys.DEEP_SCAN_MAX_PAGES,
                    primaryCount = scan.scannedGalleryPages,
                    secondaryCount = scan.maxGalleryPagesLimit
                )
            }
            val nonTrackingCount = scan.images.count { !it.isTrackingPixel }
            if (!scan.usedJsFallback && !eff.autoJsFallback && nonTrackingCount < 3) {
                issues += DiagnosticIssue(
                    id = "js_fallback_off",
                    type = DiagnosticIssueType.JS_FALLBACK_OFF,
                    targetSettingKey = DiagnosticSettingKeys.JS_FALLBACK,
                    primaryCount = nonTrackingCount
                )
            }
        }
        if (eff.downloadDelayMs >= 600 && (dl.isRunning || (scan is ScanState.Success && scan.images.size >= 5))) {
            issues += DiagnosticIssue(
                id = "slow_throttled_batch",
                type = DiagnosticIssueType.SLOW_THROTTLED_BATCH,
                targetSettingKey = DiagnosticSettingKeys.DL_DELAY,
                primaryCount = eff.downloadDelayMs
            )
        }

        issues
            .filterNot { it.id in dismissed }
            .sortedBy { it.type.priority }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                HttpClientProvider.currentPrefs = _activeOverrides.value.applyTo(prefs)
                _filterState.update { it.copy(hideTrackingPixels = prefs.hideTrackingPixels) }
            }
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
        val domainKey = normalizeDomainKey(value)
        val matched = if (domainKey.isNotBlank()) domainProfiles.value[domainKey] else null
        _activeMatchedProfile.value = if (matched != null && matched.hasAnyOverride) {
            domainKey to (matched.profileName ?: "Custom")
        } else {
            null
        }
    }
    fun updateHtmlInput(value: String) { _htmlInput.value = value }
    fun updateHtmlBaseUrl(value: String) { _htmlBaseUrl.value = value }
    fun setInputMode(mode: InputMode) { _inputMode.value = mode }
    fun updateSearchQuery(query: String) { _filterState.update { it.copy(searchQuery = query) } }
    fun setFormatFilter(format: ImageFormat?) { _filterState.update { it.copy(formatFilter = format) } }
    fun setSortOption(sort: SortOption) { _filterState.update { it.copy(sortOption = sort) } }

    fun toggleHideTrackingPixels() {
        var next = false
        _filterState.update { cur ->
            next = !cur.hideTrackingPixels
            cur.copy(hideTrackingPixels = next)
        }
        viewModelScope.launch { prefsRepo.setHideTrackingPixels(next) }
    }

    fun toggleTransparentFilter() {
        _filterState.update { cur ->
            val next = !cur.transparentOnly
            cur.copy(
                transparentOnly = next,
                animatedOnly = if (next) false else cur.animatedOnly
            )
        }
    }

    fun toggleAnimatedFilter() {
        _filterState.update { cur ->
            val next = !cur.animatedOnly
            cur.copy(
                animatedOnly = next,
                transparentOnly = if (next) false else cur.transparentOnly
            )
        }
    }

    fun toggleSmartDeduplicate() {
        var next = false
        _filterState.update { cur ->
            next = !cur.smartDeduplicate
            cur.copy(smartDeduplicate = next)
        }
        if (!next) {
            dHashJob?.cancel()
            _isComputingDHashes.value = false
            _hiddenDuplicateCount.value = 0
            return
        }
        val currentSuccess = _scanState.value as? ScanState.Success ?: return
        val candidates = currentSuccess.images.filter { !it.isTrackingPixel && it.cropRect == null }
        val existing = _dHashes.value
        val missing = candidates.filter { it.id !in existing }
        if (missing.isEmpty()) return
        dHashJob?.cancel()
        dHashJob = viewModelScope.launch {
            _isComputingDHashes.value = true
            try {
                val semaphore = kotlinx.coroutines.sync.Semaphore(4)
                val updated = java.util.concurrent.ConcurrentHashMap<String, Long>(existing)
                kotlinx.coroutines.coroutineScope {
                    missing.map { img ->
                        launch(kotlinx.coroutines.Dispatchers.IO) {
                            semaphore.acquire()
                            try {
                                val h = io.github.amirgamet1144.imagegrab.data.extraction.ImageHashHelper
                                    .computeDHashForImage(app, img)
                                if (h != null) updated[img.id] = h
                            } finally {
                                semaphore.release()
                            }
                        }
                    }.forEach { it.join() }
                }
                _dHashes.value = HashMap(updated)
            } finally {
                _isComputingDHashes.value = false
            }
        }
    }

    fun onClipboardTextChecked(raw: String?) {
        val url = UrlUtils.extractFirstUrlFromText(raw) ?: return
        if (url == lastDismissedClipboardUrl) return
        val activeUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
        if (url == activeUrl || url == _urlInput.value.trim()) return
        _clipboardCandidate.value = url
    }

    fun dismissClipboardCandidate() {
        lastDismissedClipboardUrl = _clipboardCandidate.value
        _clipboardCandidate.value = null
    }

    fun acceptClipboardCandidate() {
        val url = _clipboardCandidate.value ?: return
        lastDismissedClipboardUrl = url
        _clipboardCandidate.value = null
        _urlInput.value = url
        _inputMode.value = InputMode.URL
        startUrlExtraction(url)
    }

    fun startUrlExtraction(
        rawUrl: String = _urlInput.value,
        keepOverrides: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        val normalized = UrlUtils.normalizeInputUrl(rawUrl)
        if (normalized == null) {
            _scanState.value = ScanState.Error("INVALID_URL", rawUrl)
            return
        }
        _urlInput.value = normalized
        if (!keepOverrides && !forceRefresh && isActivelyScanningUrl(normalized)) {
            return
        }
        if (!keepOverrides) {
            _dismissedDiagnosticIds.value = emptySet()
            reportedResetImageIds.clear()
            reported403ImageIds.clear()
            _coilErrorCounts.value = 0 to 0

            val domainKey = normalizeDomainKey(normalized)
            val savedProfile = domainProfiles.value[domainKey]
            _pendingDomainPrompt.value = null
            if (savedProfile != null && savedProfile.hasAnyOverride) {
                // Auto-apply matching saved profile per confirmed Phase 1 choice
                _activeOverrides.value = savedProfile
                _activeMatchedProfile.value = domainKey to (savedProfile.profileName ?: "Custom")
            } else {
                _activeOverrides.value = GalleryOverrides()
                _activeMatchedProfile.value = null
            }
        }
        val prefs = effectivePreferences()
        syncHttpClient(normalized)

        // Instant open from in-memory LRU cache (last 10 galleries) unless explicit rescan or Private Scan
        if (!forceRefresh && !keepOverrides && !preferences.value.privateScanEnabled) {
            val cached = getCachedGallery(normalized)
            if (cached != null) {
                scanJob?.cancel()
                DiagnosticLogger.info(
                    LogCategory.SCAN,
                    "Scan cache HIT host=${DiagnosticLogger.safeHost(normalized)} images=${cached.images.size} galleryLinks=${cached.detectedGalleryLinks}"
                )
                _scanState.value = cached
                dHashJob?.cancel()
                _dHashes.value = emptyMap()
                _hiddenDuplicateCount.value = 0
                _isComputingDHashes.value = false
                _filterState.update {
                    it.copy(
                        formatFilter = null,
                        searchQuery = "",
                        sortOption = SortOption.ORIGINAL,
                        transparentOnly = false,
                        animatedOnly = false,
                        smartDeduplicate = false
                    )
                }
                viewModelScope.launch {
                    _isCurrentBookmarked.value = historyRepo.isBookmarked(cached.sourceUrl)
                }
                return
            }
        }

        val scanStartMs = System.currentTimeMillis()
        val activeProfileName = _activeOverrides.value.profileName ?: prefs.deepScanMode.name
        val scanProxy = HttpClientProvider.resolveProxyForUrl(normalized)
        val scanProxyLabel = if (scanProxy == null) "Direct" else "Proxy ${scanProxy.type.name} ${scanProxy.host.trim()}:${scanProxy.port}"
        DiagnosticLogger.info(
            LogCategory.SCAN,
            "Scan start host=${DiagnosticLogger.safeHost(normalized)} profile=$activeProfileName deepMode=${prefs.deepScanMode.name} forceRefresh=$forceRefresh proxy=$scanProxyLabel"
        )
        scannedGalleryKeys.clear()
        lastGalleryLinks = emptyList()
        activeCheckpoint = null
        pausedNetworkGeneration = -1L
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                _scanState.value = ScanState.Scanning(
                    phase = ScanPhase.CONNECTING,
                    activeUrl = normalized
                )

                if (UrlUtils.isDirectImageUrl(normalized)) {
                    val fmt = ImageFormat.fromUrlOrMime(normalized)
                    val single = ExtractedImage(
                        id = UrlUtils.canonicalKey(normalized),
                        url = normalized,
                        previewUrl = normalized,
                        filename = UrlUtils.deriveFilename(normalized, fmt, 0),
                        format = fmt,
                        sourceType = ImageSourceType.STATIC_IMG,
                        referer = normalized
                    )
                    val domain = UrlUtils.extractDomain(normalized)
                    finishScan(normalized, domain, listOf(single), 0, usedJs = false, usedDeep = false)
                    return@launch
                }

                val fetchResult = extractor.fetchHtmlWithStatus(normalized, prefs = prefs)
                if (fetchResult.isRateLimited) {
                    markDomainProtected(normalized)
                    _scanState.value = ScanState.Error(
                        message = ScanErrorCodes.RATE_LIMITED,
                        targetUrl = normalized,
                        retryAfterSec = fetchResult.retryAfterSec
                    )
                    return@launch
                }
                val html = fetchResult.html
                var pageTitle = UrlUtils.extractDomain(normalized)
                var workingImages = emptyList<ExtractedImage>()
                var galleryLinks = emptyList<Pair<String, String>>()
                var paginationUrls = emptyList<String>()
                var usedJs = false
                var usedDeep = false
                var stoppedAtMaxPages = false
                var scannedIndexPages = 0
                var skippedGalleryLinks = 0
                var rateLimitedInScan = false
                var htmlHasChallenge = false

                if (!html.isNullOrBlank()) {
                    _scanState.value = ScanState.Scanning(
                        phase = ScanPhase.PARSING,
                        activeUrl = normalized
                    )
                    val parsed = extractor.parseDocument(html, normalized, prefs = prefs)
                    pageTitle = parsed.pageTitle
                    workingImages = parsed.images
                    galleryLinks = parsed.galleryLinks
                    paginationUrls = parsed.paginationUrls

                    htmlHasChallenge = HeadlessWebViewExtractor.isSecurityChallengeContent(html)
                    if (htmlHasChallenge && workingImages.count { !it.isTrackingPixel } <= 1) {
                        markDomainProtected(normalized)
                        _scanState.value = ScanState.Error(ScanErrorCodes.SECURITY_VERIFICATION_REQUIRED, normalized)
                        return@launch
                    }

                    // Automatic multi-page gallery index crawler
                    if (prefs.deepScanEnabled && prefs.deepScanAllPages && paginationUrls.isNotEmpty() && prefs.deepScanMaxPages > 1) {
                        val crawlResult = extractor.crawlGalleryIndexPages(
                            startUrl = normalized,
                            firstParsed = parsed,
                            prefs = prefs,
                            onIndexProgress = { scannedIdx, totalIdx, uniqueItems ->
                                _scanState.value = ScanState.Scanning(
                                    phase = ScanPhase.DEEP_SCANNING,
                                    indexPageCurrent = scannedIdx,
                                    indexPageTotal = totalIdx,
                                    currentPage = 0,
                                    totalPages = if (prefs.deepScanUnlimited) uniqueItems else uniqueItems.coerceAtMost(prefs.deepScanLimit),
                                    foundSoFar = workingImages.size,
                                    activeUrl = normalized
                                )
                            }
                        )
                        galleryLinks = crawlResult.galleryLinks
                        lastGalleryLinks = galleryLinks
                        val totalIdxPages = crawlResult.pagesScanned
                        scannedIndexPages = crawlResult.pagesScanned
                        stoppedAtMaxPages = crawlResult.stoppedAtMaxPages

                        // Configurable Deep Gallery Scan across all collected pages 1..N
                        val shouldDeepScan = when (prefs.deepScanMode) {
                            DeepScanMode.OFF -> false
                            DeepScanMode.AUTO_DETECT -> galleryLinks.size >= 3
                            DeepScanMode.ALWAYS_ON -> galleryLinks.isNotEmpty()
                        }
                        if (shouldDeepScan) {
                            val targetSlice = if (prefs.deepScanUnlimited) galleryLinks else galleryLinks.take(prefs.deepScanLimit.coerceIn(5, 500))
                            val totalTargets = targetSlice.size
                            val streamLock = Any()
                            val streamBuffer = workingImages.toMutableList()
                            val streamKeys = streamBuffer.mapTo(mutableSetOf()) { it.url.substringBefore('#') }
                            val baseCount = workingImages.size
                            _scanState.value = ScanState.Scanning(
                                phase = ScanPhase.DEEP_SCANNING,
                                indexPageCurrent = totalIdxPages,
                                indexPageTotal = totalIdxPages,
                                currentPage = 0,
                                totalPages = totalTargets,
                                foundSoFar = baseCount,
                                activeUrl = normalized,
                                streamedImages = workingImages
                            )
                            val cp = DeepScanCheckpoint(
                                sourceUrl = normalized,
                                pageTitle = pageTitle,
                                usedJs = usedJs,
                                usedDeep = true,
                                stoppedAtMaxPages = stoppedAtMaxPages,
                                scannedGalleryPages = scannedIndexPages,
                                maxGalleryPagesLimit = prefs.deepScanMaxPages,
                                baseSkipped = skippedGalleryLinks,
                                baseRateLimited = rateLimitedInScan,
                                totalGalleryLinks = galleryLinks.size,
                                imagesSnapshot = workingImages
                            )
                            activeCheckpoint = cp
                            val deepBatch = extractor.deepScanGalleryLinksWithStats(
                                galleryLinks = galleryLinks,
                                sourceUrl = normalized,
                                prefs = prefs,
                                onProgress = { scanned, total, foundDeep ->
                                    _scanState.update { cur ->
                                        if (cur is ScanState.Scanning && cur.activeUrl == normalized) {
                                            cur.copy(
                                                phase = ScanPhase.DEEP_SCANNING,
                                                indexPageCurrent = totalIdxPages,
                                                indexPageTotal = totalIdxPages,
                                                currentPage = scanned,
                                                totalPages = total,
                                                foundSoFar = maxOf(cur.foundSoFar, baseCount + foundDeep)
                                            )
                                        } else cur
                                    }
                                },
                                onImageFound = { newImg ->
                                    val snapshot = synchronized(streamLock) {
                                        if (streamKeys.add(newImg.url.substringBefore('#'))) {
                                            streamBuffer.add(newImg)
                                            streamBuffer.toList()
                                        } else null
                                    }
                                    if (snapshot != null) {
                                        cp.imagesSnapshot = snapshot
                                        cp.foundAnyDeep = true
                                        _scanState.update { cur ->
                                            if (cur is ScanState.Scanning && cur.activeUrl == normalized) {
                                                cur.copy(
                                                    foundSoFar = snapshot.size,
                                                    streamedImages = snapshot
                                                )
                                            } else cur
                                        }
                                    }
                                },
                                onItemScanned = { itemUrl ->
                                    scannedGalleryKeys.add(itemUrl.substringBefore('#'))
                                }
                            )
                            activeCheckpoint = null
                            val deepImages = deepBatch.images
                            skippedGalleryLinks += deepBatch.skippedOrBlockedCount
                            if (deepBatch.rateLimited) rateLimitedInScan = true
                            if (deepImages.isNotEmpty()) {
                                usedDeep = true
                                workingImages = extractor.combineDeepScanResults(
                                    deepImages = deepImages,
                                    pageImages = workingImages,
                                    resultMode = prefs.deepScanResultMode
                                )
                            }
                        }
                    } else {
                        // Single-page optional Smart Original URL Resolver before Deep Scan
                        if (prefs.resolveOriginals && workingImages.isNotEmpty()) {
                            _scanState.value = ScanState.Scanning(
                                phase = ScanPhase.RESOLVING_ORIGINALS,
                                foundSoFar = workingImages.size,
                                activeUrl = normalized
                            )
                            workingImages = extractor.resolveOriginalUrls(workingImages, referer = normalized, prefs = prefs)
                        }

                        lastGalleryLinks = galleryLinks
                        val shouldDeepScan = when (prefs.deepScanMode) {
                            DeepScanMode.OFF -> false
                            DeepScanMode.AUTO_DETECT -> galleryLinks.size >= 3
                            DeepScanMode.ALWAYS_ON -> galleryLinks.isNotEmpty()
                        }
                        if (shouldDeepScan) {
                            val targetSlice = if (prefs.deepScanUnlimited) galleryLinks else galleryLinks.take(prefs.deepScanLimit.coerceIn(5, 500))
                            val totalTargets = targetSlice.size
                            val streamLock = Any()
                            val streamBuffer = workingImages.toMutableList()
                            val streamKeys = streamBuffer.mapTo(mutableSetOf()) { it.url.substringBefore('#') }
                            val baseCount = workingImages.size
                            _scanState.value = ScanState.Scanning(
                                phase = ScanPhase.DEEP_SCANNING,
                                currentPage = 0,
                                totalPages = totalTargets,
                                foundSoFar = baseCount,
                                activeUrl = normalized,
                                streamedImages = workingImages
                            )
                            val cp = DeepScanCheckpoint(
                                sourceUrl = normalized,
                                pageTitle = pageTitle,
                                usedJs = usedJs,
                                usedDeep = true,
                                stoppedAtMaxPages = stoppedAtMaxPages,
                                scannedGalleryPages = scannedIndexPages,
                                maxGalleryPagesLimit = prefs.deepScanMaxPages,
                                baseSkipped = skippedGalleryLinks,
                                baseRateLimited = rateLimitedInScan,
                                totalGalleryLinks = galleryLinks.size,
                                imagesSnapshot = workingImages
                            )
                            activeCheckpoint = cp
                            val deepBatch = extractor.deepScanGalleryLinksWithStats(
                                galleryLinks = galleryLinks,
                                sourceUrl = normalized,
                                prefs = prefs,
                                onProgress = { scanned, total, foundDeep ->
                                    _scanState.update { cur ->
                                        if (cur is ScanState.Scanning && cur.activeUrl == normalized) {
                                            cur.copy(
                                                phase = ScanPhase.DEEP_SCANNING,
                                                currentPage = scanned,
                                                totalPages = total,
                                                foundSoFar = maxOf(cur.foundSoFar, baseCount + foundDeep)
                                            )
                                        } else cur
                                    }
                                },
                                onImageFound = { newImg ->
                                    val snapshot = synchronized(streamLock) {
                                        if (streamKeys.add(newImg.url.substringBefore('#'))) {
                                            streamBuffer.add(newImg)
                                            streamBuffer.toList()
                                        } else null
                                    }
                                    if (snapshot != null) {
                                        cp.imagesSnapshot = snapshot
                                        cp.foundAnyDeep = true
                                        _scanState.update { cur ->
                                            if (cur is ScanState.Scanning && cur.activeUrl == normalized) {
                                                cur.copy(
                                                    foundSoFar = snapshot.size,
                                                    streamedImages = snapshot
                                                )
                                            } else cur
                                        }
                                    }
                                },
                                onItemScanned = { itemUrl ->
                                    scannedGalleryKeys.add(itemUrl.substringBefore('#'))
                                }
                            )
                            activeCheckpoint = null
                            val deepImages = deepBatch.images
                            skippedGalleryLinks += deepBatch.skippedOrBlockedCount
                            if (deepBatch.rateLimited) rateLimitedInScan = true
                            if (deepImages.isNotEmpty()) {
                                usedDeep = true
                                workingImages = extractor.combineDeepScanResults(
                                    deepImages = deepImages,
                                    pageImages = workingImages,
                                    resultMode = prefs.deepScanResultMode
                                )
                            }
                        }
                    }
                }

                // Optional Smart Original URL Resolver for remaining non-deep-scanned items
                if (prefs.resolveOriginals && !usedDeep && workingImages.isNotEmpty()) {
                    _scanState.value = ScanState.Scanning(
                        phase = ScanPhase.RESOLVING_ORIGINALS,
                        foundSoFar = workingImages.size,
                        activeUrl = normalized
                    )
                    workingImages = extractor.resolveOriginalUrls(workingImages, referer = normalized, prefs = prefs)
                }

                // Fall back to offscreen Chromium WebView only when user enabled it and no security verification challenge was detected
                val nonTrackingCount = workingImages.count { !it.isTrackingPixel }
                val shouldRunJsFallback = prefs.autoJsFallback &&
                    !htmlHasChallenge &&
                    !fetchResult.isRateLimited &&
                    (fetchResult.isBlocked || html.isNullOrBlank() || nonTrackingCount < 3)
                if (shouldRunJsFallback) {
                    _scanState.value = ScanState.Scanning(
                        phase = ScanPhase.JS_FALLBACK,
                        foundSoFar = workingImages.size,
                        activeUrl = normalized
                    )
                    val jsResult = HeadlessWebViewExtractor.extractViaWebViewWithStatus(
                        context = app,
                        url = normalized,
                        jsWaitTimeMs = prefs.jsWaitTimeMs
                    )
                    HttpClientProvider.syncWebViewCookiesForUrl(normalized)
                    when (jsResult) {
                        is WebViewExtractResult.SecurityChallenge -> {
                            markDomainProtected(normalized)
                            if (workingImages.none { !it.isTrackingPixel }) {
                                _scanState.value = ScanState.Error(ScanErrorCodes.SECURITY_VERIFICATION_REQUIRED, normalized)
                                return@launch
                            }
                        }
                        is WebViewExtractResult.Success -> {
                            if (jsResult.candidates.isNotEmpty()) {
                                usedJs = true
                                val jsImages = extractor.fromJsCandidates(jsResult.candidates, normalized, ImageSourceType.JS_WEBVIEW)
                                workingImages = extractor.mergeUniqueImages(workingImages, jsImages)
                            }
                        }
                        WebViewExtractResult.Failed -> Unit
                    }
                }

                if (html.isNullOrBlank() && workingImages.isEmpty()) {
                    markDomainProtected(normalized)
                    _scanState.value = ScanState.Error(fetchResult.errorMessage ?: "FETCH_FAILED", normalized)
                    return@launch
                }

                val remainingCount = if (galleryLinks.isNotEmpty()) {
                    galleryLinks.count { it.first.substringBefore('#') !in scannedGalleryKeys }
                } else 0
                val totalScanMs = (System.currentTimeMillis() - scanStartMs).coerceAtLeast(0L)
                DiagnosticLogger.info(
                    LogCategory.SCAN,
                    "Scan done host=${DiagnosticLogger.safeHost(normalized)} images=${workingImages.size} pagination=${paginationUrls.size} galleryLinks=${galleryLinks.size} skipped=$skippedGalleryLinks remaining=$remainingCount usedJs=$usedJs usedDeep=$usedDeep rateLimited=$rateLimitedInScan elapsed=${totalScanMs}ms"
                )
                finishScan(
                    sourceUrl = normalized,
                    pageTitle = pageTitle,
                    images = workingImages,
                    galleryLinkCount = galleryLinks.size,
                    usedJs = usedJs,
                    usedDeep = usedDeep,
                    remainingGalleryLinks = remainingCount,
                    stoppedAtMaxPages = stoppedAtMaxPages,
                    scannedGalleryPages = scannedIndexPages,
                    maxGalleryPagesLimit = prefs.deepScanMaxPages,
                    skippedGalleryLinks = skippedGalleryLinks,
                    rateLimited = rateLimitedInScan
                )
            } catch (ce: CancellationException) {
                DiagnosticLogger.info(
                    LogCategory.SCAN,
                    "Scan cancelled host=${DiagnosticLogger.safeHost(normalized)} elapsed=${System.currentTimeMillis() - scanStartMs}ms"
                )
                throw ce
            } catch (t: Throwable) {
                markDomainProtected(normalized)
                DiagnosticLogger.error(
                    LogCategory.SCAN,
                    "Scan error host=${DiagnosticLogger.safeHost(normalized)}: ${t.javaClass.simpleName}: ${t.localizedMessage.orEmpty()}"
                )
                _scanState.value = ScanState.Error(t.localizedMessage ?: "EXTRACTION_ERROR", normalized)
            }
        }
    }

    fun parsePastedHtml() {
        val rawHtml = _htmlInput.value.trim()
        if (rawHtml.isEmpty()) {
            _scanState.value = ScanState.Error("EMPTY_HTML", "")
            return
        }
        val base = UrlUtils.normalizeInputUrl(_htmlBaseUrl.value).orEmpty()
        val prefs = preferences.value
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                _scanState.value = ScanState.Scanning(phase = ScanPhase.PARSING, activeUrl = base)
                val parsed = extractor.parseDocument(rawHtml, base, ImageSourceType.PASTED_HTML, prefs = prefs)
                finishScan(
                    sourceUrl = base.ifBlank { "html://pasted" },
                    pageTitle = parsed.pageTitle,
                    images = parsed.images,
                    galleryLinkCount = parsed.galleryLinks.size,
                    usedJs = false,
                    usedDeep = false
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _scanState.value = ScanState.Error(t.localizedMessage ?: "PARSE_ERROR", base)
            }
        }
    }

    fun ingestFromMiniBrowser(
        pageUrl: String,
        pageTitle: String,
        candidates: List<JsExtractedCandidate>,
        pageHtml: String? = null,
        singlePageOnly: Boolean = false
    ) {
        val jsImages = extractor.fromJsCandidates(candidates, pageUrl, ImageSourceType.MINI_BROWSER)
        markDomainSessionVerified(pageUrl)
        activeCheckpoint = null
        pausedNetworkGeneration = -1L
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                val prefs = effectivePreferences()
                syncHttpClient(pageUrl)
                HttpClientProvider.syncWebViewCookiesForUrl(pageUrl, flushFirst = !prefs.privateScanEnabled)
                val includeKws = UrlUtils.parseKeywords(prefs.deepScanIncludeKeywords)
                val excludeKws = UrlUtils.parseKeywords(prefs.deepScanExcludeKeywords)

                val parsedFromHtml = if (!pageHtml.isNullOrBlank()) {
                    extractor.parseDocument(pageHtml, pageUrl, ImageSourceType.MINI_BROWSER, prefs = prefs)
                } else {
                    null
                }

                var workingImages = if (parsedFromHtml != null && parsedFromHtml.images.isNotEmpty()) {
                    extractor.mergeUniqueImages(jsImages, parsedFromHtml.images)
                } else {
                    jsImages
                }
                val resolvedTitle = pageTitle.ifBlank {
                    parsedFromHtml?.pageTitle?.takeIf { it.isNotBlank() } ?: UrlUtils.extractDomain(pageUrl)
                }

                val linkedTargetsMap = LinkedHashMap<String, String>()
                if (!singlePageOnly) {
                    parsedFromHtml?.galleryLinks?.forEach { (subPage, thumb) ->
                        val clean = subPage.substringBefore('#')
                        if (clean.isNotBlank()) {
                            linkedTargetsMap.putIfAbsent(clean, thumb)
                        }
                    }
                    jsImages.forEach { img ->
                        val subPage = img.pageUrl?.trim().orEmpty()
                        if (subPage.isNotBlank() && UrlUtils.isLikelySubPageLink(
                                href = subPage,
                                sourceUrl = pageUrl,
                                sameDomainOnly = prefs.deepScanSameDomainOnly,
                                includeKeywords = includeKws,
                                excludeKeywords = excludeKws
                            )
                        ) {
                            val fallbackThumb = if (img.isSpriteTile) "" else img.previewUrl
                            linkedTargetsMap.putIfAbsent(subPage.substringBefore('#'), fallbackThumb)
                        }
                    }
                }
                var linkedTargets = linkedTargetsMap.entries.map { it.key to it.value }
                var usedDeep = false
                var skippedGalleryLinks = 0
                var stoppedAtMaxPages = false
                var scannedIndexPages = 0

                val paginationUrls = if (singlePageOnly) emptyList() else parsedFromHtml?.paginationUrls.orEmpty()
                if (!singlePageOnly && prefs.deepScanEnabled && prefs.deepScanAllPages && paginationUrls.isNotEmpty() && prefs.deepScanMaxPages > 1) {
                    val firstParsedSeed = io.github.amirgamet1144.imagegrab.data.extraction.PageParseResult(
                        pageTitle = resolvedTitle,
                        images = workingImages,
                        galleryLinks = linkedTargets,
                        paginationUrls = paginationUrls
                    )
                    val crawlResult = extractor.crawlGalleryIndexPages(
                        startUrl = pageUrl,
                        firstParsed = firstParsedSeed,
                        prefs = prefs,
                        onIndexProgress = { scannedIdx, totalIdx, uniqueItems ->
                            _scanState.value = ScanState.Scanning(
                                phase = ScanPhase.DEEP_SCANNING,
                                indexPageCurrent = scannedIdx,
                                indexPageTotal = totalIdx,
                                currentPage = 0,
                                totalPages = if (prefs.deepScanUnlimited) uniqueItems else uniqueItems.coerceAtMost(prefs.deepScanLimit),
                                foundSoFar = workingImages.size,
                                activeUrl = pageUrl
                            )
                        }
                    )
                    linkedTargets = crawlResult.galleryLinks
                    scannedIndexPages = crawlResult.pagesScanned
                    stoppedAtMaxPages = crawlResult.stoppedAtMaxPages
                    if (crawlResult.pageImages.isNotEmpty()) {
                        workingImages = extractor.mergeUniqueImages(workingImages, crawlResult.pageImages)
                    }
                }

                lastGalleryLinks = linkedTargets
                scannedGalleryKeys.clear()
                val basePageImages = workingImages

                if (!singlePageOnly && prefs.deepScanEnabled && linkedTargets.isNotEmpty()) {
                    val targetSlice = if (prefs.deepScanUnlimited) linkedTargets else linkedTargets.take(prefs.deepScanLimit.coerceIn(5, 500))
                    val totalTargets = targetSlice.size
                    val streamLock = Any()
                    val streamBuffer = basePageImages.toMutableList()
                    val streamKeys = streamBuffer.mapTo(mutableSetOf()) { it.url.substringBefore('#') }
                    val baseCount = basePageImages.size
                    _scanState.value = ScanState.Scanning(
                        phase = ScanPhase.DEEP_SCANNING,
                        indexPageCurrent = scannedIndexPages,
                        indexPageTotal = scannedIndexPages,
                        currentPage = 0,
                        totalPages = totalTargets,
                        foundSoFar = baseCount,
                        activeUrl = pageUrl,
                        streamedImages = basePageImages
                    )
                    val cp = DeepScanCheckpoint(
                        sourceUrl = pageUrl,
                        pageTitle = resolvedTitle,
                        usedJs = true,
                        usedDeep = true,
                        stoppedAtMaxPages = stoppedAtMaxPages,
                        scannedGalleryPages = scannedIndexPages,
                        maxGalleryPagesLimit = prefs.deepScanMaxPages,
                        baseSkipped = skippedGalleryLinks,
                        baseRateLimited = false,
                        totalGalleryLinks = linkedTargets.size,
                        imagesSnapshot = basePageImages
                    )
                    activeCheckpoint = cp
                    val deepBatch = extractor.deepScanGalleryLinksWithStats(
                        galleryLinks = linkedTargets,
                        sourceUrl = pageUrl,
                        prefs = prefs,
                        onProgress = { scanned, total, foundDeep ->
                            _scanState.update { cur ->
                                if (cur is ScanState.Scanning && cur.activeUrl == pageUrl) {
                                    cur.copy(
                                        phase = ScanPhase.DEEP_SCANNING,
                                        indexPageCurrent = scannedIndexPages,
                                        indexPageTotal = scannedIndexPages,
                                        currentPage = scanned,
                                        totalPages = total,
                                        foundSoFar = maxOf(cur.foundSoFar, baseCount + foundDeep)
                                    )
                                } else cur
                            }
                        },
                        onImageFound = { newImg ->
                            val snapshot = synchronized(streamLock) {
                                if (streamKeys.add(newImg.url.substringBefore('#'))) {
                                    streamBuffer.add(newImg)
                                    streamBuffer.toList()
                                } else null
                            }
                            if (snapshot != null) {
                                cp.imagesSnapshot = snapshot
                                cp.foundAnyDeep = true
                                _scanState.update { cur ->
                                    if (cur is ScanState.Scanning && cur.activeUrl == pageUrl) {
                                        cur.copy(
                                            foundSoFar = snapshot.size,
                                            streamedImages = snapshot
                                        )
                                    } else cur
                                }
                            }
                        },
                        onItemScanned = { itemUrl ->
                            scannedGalleryKeys.add(itemUrl.substringBefore('#'))
                        }
                    )
                    activeCheckpoint = null
                    val deepImages = deepBatch.images
                    skippedGalleryLinks += deepBatch.skippedOrBlockedCount
                    val rateLimitedMini = deepBatch.rateLimited
                    if (deepImages.isNotEmpty()) {
                        usedDeep = true
                        workingImages = extractor.combineDeepScanResults(
                            deepImages = deepImages,
                            pageImages = basePageImages,
                            resultMode = prefs.deepScanResultMode
                        )
                    }
                    if (rateLimitedMini) {
                        val remainingMini = if (linkedTargets.isNotEmpty()) {
                            linkedTargets.count { it.first.substringBefore('#') !in scannedGalleryKeys }
                        } else 0
                        finishScan(
                            sourceUrl = pageUrl,
                            pageTitle = resolvedTitle,
                            images = workingImages,
                            galleryLinkCount = linkedTargets.size,
                            usedJs = true,
                            usedDeep = usedDeep,
                            remainingGalleryLinks = remainingMini,
                            stoppedAtMaxPages = stoppedAtMaxPages,
                            scannedGalleryPages = scannedIndexPages,
                            maxGalleryPagesLimit = prefs.deepScanMaxPages,
                            skippedGalleryLinks = skippedGalleryLinks,
                            rateLimited = true
                        )
                        return@launch
                    }
                }

                val resolved = if (prefs.resolveOriginals && workingImages.isNotEmpty()) {
                    extractor.resolveOriginalUrls(workingImages, referer = pageUrl, prefs = prefs)
                } else workingImages

                val current = _scanState.value
                val merged = if (current is ScanState.Success && current.sourceUrl == pageUrl) {
                    extractor.mergeUniqueImages(current.images, resolved)
                } else resolved

                val remainingCount = if (linkedTargets.isNotEmpty()) {
                    linkedTargets.count { it.first.substringBefore('#') !in scannedGalleryKeys }
                } else 0
                finishScan(
                    sourceUrl = pageUrl,
                    pageTitle = resolvedTitle,
                    images = merged,
                    galleryLinkCount = linkedTargets.size,
                    usedJs = true,
                    usedDeep = usedDeep,
                    remainingGalleryLinks = remainingCount,
                    stoppedAtMaxPages = stoppedAtMaxPages,
                    scannedGalleryPages = scannedIndexPages,
                    maxGalleryPagesLimit = prefs.deepScanMaxPages,
                    skippedGalleryLinks = skippedGalleryLinks
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _scanState.value = ScanState.Error(t.localizedMessage ?: "MINI_BROWSER_ERROR", pageUrl)
            }
        }
    }

    private suspend fun finishScan(
        sourceUrl: String,
        pageTitle: String,
        images: List<ExtractedImage>,
        galleryLinkCount: Int,
        usedJs: Boolean,
        usedDeep: Boolean,
        remainingGalleryLinks: Int = 0,
        stoppedAtMaxPages: Boolean = false,
        scannedGalleryPages: Int = 0,
        maxGalleryPagesLimit: Int = 0,
        skippedGalleryLinks: Int = 0,
        rateLimited: Boolean = false,
        isPausedCheckpoint: Boolean = false,
        pausedScannedCount: Int = 0
    ) {
        if (skippedGalleryLinks > 0 || rateLimited) {
            markDomainProtected(sourceUrl)
        }
        val successState = ScanState.Success(
            sourceUrl = sourceUrl,
            pageTitle = pageTitle,
            images = images,
            detectedGalleryLinks = galleryLinkCount,
            usedJsFallback = usedJs,
            usedDeepScan = usedDeep,
            remainingGalleryLinks = remainingGalleryLinks,
            stoppedAtMaxPages = stoppedAtMaxPages,
            scannedGalleryPages = scannedGalleryPages,
            maxGalleryPagesLimit = maxGalleryPagesLimit,
            skippedGalleryLinks = skippedGalleryLinks,
            rateLimited = rateLimited,
            isPausedCheckpoint = isPausedCheckpoint,
            pausedScannedCount = pausedScannedCount
        )
        _scanState.value = successState
        val isPrivate = preferences.value.privateScanEnabled
        if (!isPrivate) {
            putCachedGallery(successState)
        }
        dHashJob?.cancel()
        _dHashes.value = emptyMap()
        _hiddenDuplicateCount.value = 0
        _isComputingDHashes.value = false
        _filterState.update {
            it.copy(
                formatFilter = null,
                searchQuery = "",
                sortOption = SortOption.ORIGINAL,
                transparentOnly = false,
                animatedOnly = false,
                smartDeduplicate = false
            )
        }

        val isBookmark = if (isPrivate) false else historyRepo.isBookmarked(sourceUrl)
        _isCurrentBookmarked.value = isBookmark

        if (!isPrivate && sourceUrl.startsWith("http", ignoreCase = true) && images.isNotEmpty()) {
            val domain = UrlUtils.extractDomain(sourceUrl)
            val thumb = images.firstOrNull { !it.isTrackingPixel && !it.isSpriteTile }?.previewUrl
                ?: images.firstOrNull { !it.isTrackingPixel }?.previewUrl
            historyRepo.recordScan(
                url = sourceUrl,
                title = pageTitle,
                domain = domain,
                thumbnailUrl = thumb,
                imageCount = images.count { !it.isTrackingPixel },
                projectName = UrlUtils.sanitizeFolderName(pageTitle, domain)
            )
        }
    }

    fun scanRemainingGalleryLinks() {
        val current = _scanState.value as? ScanState.Success ?: return
        val remaining = lastGalleryLinks.filterNot { it.first.substringBefore('#') in scannedGalleryKeys }
        if (remaining.isEmpty()) return

        // Automatically drop dead sockets & old cooldowns if network/VPN changed while paused
        val currentGen = HttpClientProvider.networkGeneration
        if (pausedNetworkGeneration != -1L && pausedNetworkGeneration != currentGen) {
            HttpClientProvider.evictStaleConnections(reason = "resume_after_network_change")
            io.github.amirgamet1144.imagegrab.data.network.RateLimitGate.clearAll(reason = "resume_after_network_change")
            DiagnosticLogger.info(
                LogCategory.DEEP_SCAN,
                "Resuming Deep Scan after network/VPN change host=${DiagnosticLogger.safeHost(current.sourceUrl)} remaining=${remaining.size}"
            )
        } else {
            DiagnosticLogger.info(
                LogCategory.DEEP_SCAN,
                "Resuming Deep Scan host=${DiagnosticLogger.safeHost(current.sourceUrl)} from item #${lastGalleryLinks.size - remaining.size + 1}/${lastGalleryLinks.size} (remaining=${remaining.size})"
            )
        }
        pausedNetworkGeneration = -1L

        val prefs = effectivePreferences().copy(deepScanUnlimited = true)
        syncHttpClient(current.sourceUrl)
        val prevImages = current.images
        val prevTitle = current.pageTitle
        val prevSource = current.sourceUrl
        val prevUsedJs = current.usedJsFallback
        val totalGalleryLinks = lastGalleryLinks.size
        val alreadyScannedCount = (totalGalleryLinks - remaining.size).coerceAtLeast(0)

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                val streamLock = Any()
                val streamBuffer = prevImages.toMutableList()
                val streamKeys = streamBuffer.mapTo(mutableSetOf()) { it.url.substringBefore('#') }
                val baseCount = prevImages.size
                val cp = DeepScanCheckpoint(
                    sourceUrl = prevSource,
                    pageTitle = prevTitle,
                    usedJs = prevUsedJs,
                    usedDeep = true,
                    stoppedAtMaxPages = current.stoppedAtMaxPages,
                    scannedGalleryPages = current.scannedGalleryPages,
                    maxGalleryPagesLimit = current.maxGalleryPagesLimit,
                    baseSkipped = current.skippedGalleryLinks,
                    baseRateLimited = current.rateLimited,
                    totalGalleryLinks = totalGalleryLinks,
                    imagesSnapshot = prevImages,
                    foundAnyDeep = current.usedDeepScan
                )
                activeCheckpoint = cp
                _scanState.value = ScanState.Scanning(
                    phase = ScanPhase.DEEP_SCANNING,
                    currentPage = alreadyScannedCount,
                    totalPages = totalGalleryLinks,
                    foundSoFar = baseCount,
                    activeUrl = prevSource,
                    streamedImages = prevImages
                )
                val deepBatch = extractor.deepScanGalleryLinksWithStats(
                    galleryLinks = remaining,
                    sourceUrl = prevSource,
                    prefs = prefs,
                    onProgress = { scanned, _, foundDeep ->
                        _scanState.update { cur ->
                            if (cur is ScanState.Scanning && cur.activeUrl == prevSource) {
                                cur.copy(
                                    phase = ScanPhase.DEEP_SCANNING,
                                    currentPage = alreadyScannedCount + scanned,
                                    totalPages = totalGalleryLinks,
                                    foundSoFar = maxOf(cur.foundSoFar, baseCount + foundDeep)
                                )
                            } else cur
                        }
                    },
                    onImageFound = { newImg ->
                        val snapshot = synchronized(streamLock) {
                            if (streamKeys.add(newImg.url.substringBefore('#'))) {
                                streamBuffer.add(newImg)
                                streamBuffer.toList()
                            } else null
                        }
                        if (snapshot != null) {
                            cp.imagesSnapshot = snapshot
                            cp.foundAnyDeep = true
                            _scanState.update { cur ->
                                if (cur is ScanState.Scanning && cur.activeUrl == prevSource) {
                                    cur.copy(
                                        foundSoFar = snapshot.size,
                                        streamedImages = snapshot
                                    )
                                } else cur
                            }
                        }
                    },
                    onItemScanned = { itemUrl ->
                        scannedGalleryKeys.add(itemUrl.substringBefore('#'))
                    }
                )
                activeCheckpoint = null
                val deepImages = deepBatch.images
                val merged = if (deepImages.isNotEmpty()) {
                    extractor.combineDeepScanResults(
                        deepImages = deepImages,
                        pageImages = prevImages,
                        resultMode = prefs.deepScanResultMode
                    )
                } else prevImages
                val remainingAfter = lastGalleryLinks.count { it.first.substringBefore('#') !in scannedGalleryKeys }

                finishScan(
                    sourceUrl = prevSource,
                    pageTitle = prevTitle,
                    images = merged,
                    galleryLinkCount = totalGalleryLinks,
                    usedJs = prevUsedJs,
                    usedDeep = true,
                    remainingGalleryLinks = remainingAfter,
                    stoppedAtMaxPages = current.stoppedAtMaxPages,
                    scannedGalleryPages = current.scannedGalleryPages,
                    maxGalleryPagesLimit = current.maxGalleryPagesLimit,
                    skippedGalleryLinks = current.skippedGalleryLinks + deepBatch.skippedOrBlockedCount,
                    rateLimited = current.rateLimited || deepBatch.rateLimited,
                    isPausedCheckpoint = false,
                    pausedScannedCount = 0
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                activeCheckpoint = null
                markDomainProtected(prevSource)
                _scanState.value = ScanState.Error(t.localizedMessage ?: "EXTRACTION_ERROR", prevSource)
            }
        }
    }

    /**
     * Pauses an active Deep Scan immediately while preserving all found images
     * and the exact scanned vs. remaining gallery item checkpoint for instant resume.
     * Returns true if a Gallery checkpoint state is now active.
     */
    fun pauseScan(): Boolean {
        val cp = activeCheckpoint
        val currentScan = _scanState.value as? ScanState.Scanning
        scanJob?.cancel()
        scanJob = null
        activeCheckpoint = null

        if (cp != null && lastGalleryLinks.isNotEmpty()) {
            pausedNetworkGeneration = HttpClientProvider.networkGeneration
            val remaining = lastGalleryLinks.count { it.first.substringBefore('#') !in scannedGalleryKeys }
            val scannedSoFar = (lastGalleryLinks.size - remaining).coerceAtLeast(0)
            val keptImages = currentScan?.streamedImages?.takeIf { it.size >= cp.imagesSnapshot.size }
                ?: cp.imagesSnapshot
            DiagnosticLogger.info(
                LogCategory.DEEP_SCAN,
                "Deep Scan paused host=${DiagnosticLogger.safeHost(cp.sourceUrl)} scanned=$scannedSoFar/${lastGalleryLinks.size} remaining=$remaining keptImages=${keptImages.size}"
            )
            viewModelScope.launch {
                finishScan(
                    sourceUrl = cp.sourceUrl,
                    pageTitle = cp.pageTitle,
                    images = keptImages,
                    galleryLinkCount = lastGalleryLinks.size,
                    usedJs = cp.usedJs,
                    usedDeep = cp.usedDeep && cp.foundAnyDeep,
                    remainingGalleryLinks = remaining,
                    stoppedAtMaxPages = cp.stoppedAtMaxPages,
                    scannedGalleryPages = cp.scannedGalleryPages,
                    maxGalleryPagesLimit = cp.maxGalleryPagesLimit,
                    skippedGalleryLinks = cp.baseSkipped,
                    rateLimited = cp.baseRateLimited,
                    isPausedCheckpoint = remaining > 0,
                    pausedScannedCount = scannedSoFar
                )
            }
            return true
        }

        if (_scanState.value is ScanState.Scanning) {
            _scanState.value = ScanState.Idle
        }
        return false
    }

    fun cancelScan(): Boolean {
        if (_scanState.value is ScanState.Scanning && activeCheckpoint != null && lastGalleryLinks.isNotEmpty()) {
            return pauseScan()
        }
        scanJob?.cancel()
        scanJob = null
        activeCheckpoint = null
        if (_scanState.value is ScanState.Scanning) {
            _scanState.value = ScanState.Idle
        }
        return false
    }

    fun dismissRateLimitError() {
        val current = _scanState.value
        if (current is ScanState.Error && current.message == ScanErrorCodes.RATE_LIMITED) {
            _scanState.value = ScanState.Idle
        }
    }

    fun toggleImageSelection(imageId: String) {
        val current = _scanState.value as? ScanState.Success ?: return
        _scanState.value = current.copy(
            images = current.images.map { img ->
                if (img.id == imageId) img.copy(isSelected = !img.isSelected) else img
            }
        )
    }

    fun selectAllVisible() {
        val current = _scanState.value as? ScanState.Success ?: return
        val visibleIds = visibleImages.value.map { it.id }.toSet()
        _scanState.value = current.copy(
            images = current.images.map { img ->
                if (img.id in visibleIds) img.copy(isSelected = true) else img
            }
        )
    }

    fun clearSelection() {
        val current = _scanState.value as? ScanState.Success ?: return
        _scanState.value = current.copy(
            images = current.images.map { img -> img.copy(isSelected = false) }
        )
    }

    fun splitImageIntoTiles(
        imageId: String,
        columns: Int,
        rows: Int,
        horizontalInsetPct: Int,
        verticalInsetPct: Int
    ): Int {
        val current = _scanState.value as? ScanState.Success ?: return 0
        val idx = current.images.indexOfFirst { it.id == imageId }
        if (idx < 0) return 0
        val target = current.images[idx]
        val tiles = SpriteCropHelper.sliceIntoTiles(
            source = target,
            columns = columns,
            rows = rows,
            horizontalInsetPct = horizontalInsetPct,
            verticalInsetPct = verticalInsetPct
        )
        if (tiles.size <= 1) return 1

        val updated = buildList(current.images.size + tiles.size - 1) {
            current.images.forEachIndexed { i, img ->
                if (i == idx) addAll(tiles) else add(img)
            }
        }.mapIndexed { newIdx, img -> img.copy(orderIndex = newIdx) }

        _scanState.value = current.copy(images = updated)
        return tiles.size
    }

    fun toggleCurrentBookmark() {
        val current = _scanState.value as? ScanState.Success ?: return
        if (!current.sourceUrl.startsWith("http", true)) return
        val next = !_isCurrentBookmarked.value
        _isCurrentBookmarked.value = next
        viewModelScope.launch { historyRepo.toggleBookmark(current.sourceUrl, !next) }
    }

    fun toggleHistoryBookmark(entry: GalleryHistoryEntity) {
        viewModelScope.launch {
            historyRepo.toggleBookmarkById(entry.id, entry.isBookmarked)
            val current = _scanState.value as? ScanState.Success
            if (current != null && current.sourceUrl == entry.url) {
                _isCurrentBookmarked.value = !entry.isBookmarked
            }
        }
    }

    fun deleteHistoryEntry(id: Long) = viewModelScope.launch { historyRepo.deleteById(id) }
    fun clearHistory() = viewModelScope.launch { historyRepo.clearHistory() }

    fun startBatchDownload(context: Context, config: DownloadConfig) {
        val state = _scanState.value as? ScanState.Success ?: return
        val targets = if (config.selectedOnly) {
            state.images.filter { it.isSelected }
        } else {
            visibleImages.value
        }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            prefsRepo.setDownloadDefaults(
                quality = config.qualityPreset,
                maxWidth = config.maxWidth,
                format = config.outputFormat,
                skipDuplicates = config.skipDuplicates,
                exportZip = config.exportAsZip
            )
        }
        val eff = effectivePreferences()
        syncHttpClient()
        val effectiveConfig = config.copy(
            concurrentDownloads = config.concurrentDownloads.coerceIn(1, 6),
            downloadDelayMs = _activeOverrides.value.requestDelayMs?.coerceIn(0, 2000) ?: config.downloadDelayMs
        )
        DownloadCoordinator.enqueueBatch(context, targets, effectiveConfig)
    }

    fun retryFailedDownloads(context: Context) {
        val failed = downloadProgress.value.failedItems
        val lastConfig = DownloadCoordinator.pendingConfig ?: return
        if (failed.isEmpty()) return
        HttpClientProvider.evictStaleConnections(reason = "banner_retry_failed")
        val clearedHosts = failed.map { it.url }.distinct().count {
            io.github.amirgamet1144.imagegrab.data.network.RateLimitGate.clearForHost(it, reason = "banner_retry_failed")
        }
        if (clearedHosts > 0) {
            DiagnosticLogger.info(
                LogCategory.NETWORK,
                "Cleared local cooldown for $clearedHosts failed host(s) (reason=manual_retry_failed)"
            )
        }
        syncHttpClient()
        val retryTargets = failed.mapIndexed { idx, item ->
            val fmt = ImageFormat.fromUrlOrMime(item.url)
            ExtractedImage(
                id = UrlUtils.canonicalKey(item.url),
                url = item.url,
                filename = item.filename,
                format = fmt,
                referer = item.referer,
                orderIndex = idx
            )
        }
        DownloadCoordinator.enqueueBatch(
            context,
            retryTargets,
            lastConfig.copy(
                skipDuplicates = false,
                concurrentDownloads = 1,
                downloadDelayMs = (_activeOverrides.value.requestDelayMs ?: lastConfig.downloadDelayMs).coerceAtLeast(600),
                retryMode = true
            )
        )
    }

    fun cancelActiveDownload(context: Context) = DownloadCoordinator.cancelActive(context)
    fun dismissDownloadSummary() = DownloadCoordinator.dismissSummary()

    suspend fun downloadSingleImage(image: ExtractedImage, useOriginalPreset: Boolean): SingleDownloadResult {
        val prefs = effectivePreferences()
        syncHttpClient()
        val state = _scanState.value as? ScanState.Success
        val projectName = state?.let { UrlUtils.sanitizeFolderName(it.pageTitle, UrlUtils.extractDomain(it.sourceUrl)) }
            ?: "QuickDownloads"
        val config = DownloadConfig(
            projectName = projectName,
            baseFolderDisplay = prefs.baseFolderDisplay,
            customBaseFolderUri = prefs.customBaseFolderUri,
            qualityPreset = if (useOriginalPreset) QualityPreset.ORIGINAL else prefs.defaultQualityPreset,
            maxWidth = if (useOriginalPreset) MaxWidthOption.ORIGINAL else prefs.defaultMaxWidth,
            outputFormat = if (useOriginalPreset) OutputFormat.ORIGINAL else prefs.defaultOutputFormat,
            skipDuplicates = false,
            exportAsZip = false,
            concurrentDownloads = prefs.concurrentDownloads,
            downloadDelayMs = prefs.downloadDelayMs,
            useForegroundService = prefs.useForegroundService
        )
        return downloadEngine.downloadSingleImage(image, config, image.orderIndex)
    }

    // Per-Gallery Overrides & Diagnostics Actions
    fun reportImageLoadError(imageId: String, errorLabel: String) {
        val lower = errorLabel.lowercase()
        var changed = false
        if (lower.contains("reset") || lower.contains("429") || lower.contains("503") || lower.contains("502") ||
            lower.contains("eof") || lower.contains("pipe") || lower.contains("stream") || lower.contains("timeout")
        ) {
            if (reportedResetImageIds.add(imageId)) changed = true
        }
        if (lower.contains("403")) {
            if (reported403ImageIds.add(imageId)) {
                changed = true
                val activeUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
                    ?: (_scanState.value as? ScanState.Scanning)?.activeUrl
                if (!activeUrl.isNullOrBlank()) markDomainProtected(activeUrl)
            }
        }
        if (changed) {
            _coilErrorCounts.value = reportedResetImageIds.size to reported403ImageIds.size
        }
    }

    fun dismissDiagnostic(id: String) {
        _dismissedDiagnosticIds.value = _dismissedDiagnosticIds.value + id
    }

    fun updateActiveOverrides(overrides: GalleryOverrides, bumpReload: Boolean = false) {
        val prev = _activeOverrides.value
        _activeOverrides.value = overrides
        val activeUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
            ?: (_scanState.value as? ScanState.Scanning)?.activeUrl
            ?: _urlInput.value
        syncHttpClient(activeUrl)
        if (bumpReload ||
            prev.http1SafeMode != overrides.http1SafeMode ||
            prev.sendReferer != overrides.sendReferer ||
            prev.useProxy != overrides.useProxy
        ) {
            _imageReloadEpoch.value = _imageReloadEpoch.value + 1
        }
    }

    fun resetActiveOverrides() {
        val prev = _activeOverrides.value
        _activeOverrides.value = GalleryOverrides()
        syncHttpClient()
        if (prev.http1SafeMode != null || prev.sendReferer != null || prev.useProxy != null) {
            _imageReloadEpoch.value = _imageReloadEpoch.value + 1
        }
    }

    fun saveActiveOverridesAsGlobal() {
        val ov = _activeOverrides.value
        viewModelScope.launch {
            ov.scanUnlimited?.let { prefsRepo.setDeepScanUnlimited(it) }
            ov.scanLimit?.let { prefsRepo.setDeepScanLimit(it) }
            ov.maxGalleryPages?.let { prefsRepo.setDeepScanMaxPages(it) }
            ov.concurrentWorkers?.let {
                prefsRepo.setDeepScanWorkers(it)
            }
            ov.requestDelayMs?.let {
                prefsRepo.setDeepScanDelayMs(it)
                prefsRepo.setDownloadDelayMs(it)
            }
            ov.sendReferer?.let { prefsRepo.setSendRefererHeader(it) }
        }
    }

    fun saveActiveOverridesForCurrentDomain(overrides: GalleryOverrides = _activeOverrides.value) {
        val sourceUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
            ?: (_scanState.value as? ScanState.Scanning)?.activeUrl
            ?: (_scanState.value as? ScanState.Error)?.targetUrl
            ?: _urlInput.value
        val domainKey = normalizeDomainKey(sourceUrl)
        if (domainKey.isBlank()) return
        updateActiveOverrides(overrides)
        viewModelScope.launch {
            prefsRepo.saveDomainProfile(domainKey, overrides)
        }
    }

    fun applyCautiousProfileForCurrentDomain(): String? {
        val sourceUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
            ?: (_scanState.value as? ScanState.Scanning)?.activeUrl
            ?: (_scanState.value as? ScanState.Error)?.targetUrl
            ?: _urlInput.value
        val domainKey = normalizeDomainKey(sourceUrl)
        val cautiousBase = BuiltInSiteProfiles.all
            .firstOrNull { it.id == BuiltInSiteProfiles.ID_CAUTIOUS }
            ?.overrides
            ?: GalleryOverrides(
                profileName = "Cautious",
                concurrentWorkers = 2,
                requestDelayMs = 550,
                http1SafeMode = true,
                sendReferer = true
            )
        // Preserve any explicit per-domain proxy choice instead of overwriting it silently
        val preservedProxy = _activeOverrides.value.useProxy
            ?: domainKey.takeIf { it.isNotBlank() }?.let { domainProfiles.value[it]?.useProxy }
        val resolvedOverrides = cautiousBase.copy(useProxy = preservedProxy)

        updateActiveOverrides(resolvedOverrides)
        if (domainKey.isBlank()) {
            _activeMatchedProfile.value = null
            return null
        }
        _activeMatchedProfile.value = domainKey to (resolvedOverrides.profileName ?: "Cautious")
        viewModelScope.launch {
            prefsRepo.saveDomainProfile(domainKey, resolvedOverrides)
        }
        return domainKey
    }

    fun enableHttp1SafeModeForCurrentDomain(): String? {
        val sourceUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
            ?: (_scanState.value as? ScanState.Scanning)?.activeUrl
            ?: (_scanState.value as? ScanState.Error)?.targetUrl
            ?: _urlInput.value
        val domainKey = normalizeDomainKey(sourceUrl)
        val base = _activeOverrides.value
        val preservedProxy = base.useProxy
            ?: domainKey.takeIf { it.isNotBlank() }?.let { domainProfiles.value[it]?.useProxy }
        val resolved = base.copy(
            http1SafeMode = true,
            useProxy = preservedProxy
        )
        HttpClientProvider.evictStaleConnections(reason = "banner_http1_safe_mode")
        if (sourceUrl.isNotBlank() &&
            io.github.amirgamet1144.imagegrab.data.network.RateLimitGate.clearForHost(sourceUrl, reason = "banner_http1_safe_mode")
        ) {
            DiagnosticLogger.info(
                LogCategory.NETWORK,
                "Cleared local cooldown for domain=$domainKey (reason=http1_safe_mode_retry)"
            )
        }
        updateActiveOverrides(resolved, bumpReload = true)
        reportedResetImageIds.clear()
        _coilErrorCounts.value = 0 to reported403ImageIds.size
        _dismissedDiagnosticIds.value = _dismissedDiagnosticIds.value - "high_error_rate"
        if (domainKey.isBlank()) return null
        viewModelScope.launch {
            prefsRepo.saveDomainProfile(domainKey, resolved)
        }
        return domainKey
    }

    fun acceptPendingDomainProfile() {
        val (_, profile) = _pendingDomainPrompt.value ?: return
        _pendingDomainPrompt.value = null
        updateActiveOverrides(profile, bumpReload = true)
    }

    fun dismissPendingDomainProfile() {
        _pendingDomainPrompt.value = null
    }

    fun applySafeModeAndRetry(context: Context) {
        val currentDelay = effectivePreferences().deepScanDelayMs
        val next = _activeOverrides.value.copy(
            http1SafeMode = true,
            concurrentWorkers = 2,
            requestDelayMs = currentDelay.coerceAtLeast(500)
        )
        HttpClientProvider.evictStaleConnections(reason = "banner_safe_mode_retry")
        val activeUrl = (_scanState.value as? ScanState.Success)?.sourceUrl
            ?: (_scanState.value as? ScanState.Error)?.targetUrl
            ?: _urlInput.value
        if (activeUrl.isNotBlank() &&
            io.github.amirgamet1144.imagegrab.data.network.RateLimitGate.clearForHost(activeUrl, reason = "banner_safe_mode_retry")
        ) {
            DiagnosticLogger.info(
                LogCategory.NETWORK,
                "Cleared local cooldown for host=${DiagnosticLogger.safeHost(activeUrl)} (reason=safe_mode_retry)"
            )
        }
        updateActiveOverrides(next, bumpReload = true)
        reportedResetImageIds.clear()
        _coilErrorCounts.value = 0 to reported403ImageIds.size
        _dismissedDiagnosticIds.value = _dismissedDiagnosticIds.value - "high_error_rate"
        if (downloadProgress.value.failedItems.isNotEmpty()) {
            retryFailedDownloads(context)
        }
    }

    fun retryWithoutReferer(context: Context) {
        val next = _activeOverrides.value.copy(sendReferer = false)
        updateActiveOverrides(next, bumpReload = true)
        reported403ImageIds.clear()
        _coilErrorCounts.value = reportedResetImageIds.size to 0
        _dismissedDiagnosticIds.value = _dismissedDiagnosticIds.value - "referer_blocked"
        if (downloadProgress.value.failedItems.any { it.reason.contains("403") }) {
            retryFailedDownloads(context)
        }
    }

    fun scanMoreGalleryPages() {
        val current = _scanState.value as? ScanState.Success ?: return
        val nextPages = (effectivePreferences().deepScanMaxPages + 10).coerceAtMost(50)
        updateActiveOverrides(_activeOverrides.value.copy(maxGalleryPages = nextPages))
        startUrlExtraction(current.sourceUrl, keepOverrides = true, forceRefresh = true)
    }

    fun runJsScanForCurrentGallery() {
        val current = _scanState.value as? ScanState.Success ?: return
        val prefs = effectivePreferences()
        val prevImages = current.images
        val prevSource = current.sourceUrl
        val prevTitle = current.pageTitle
        val prevGalleryCount = current.detectedGalleryLinks
        val prevUsedDeep = current.usedDeepScan
        val prevRemaining = current.remainingGalleryLinks

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                _scanState.value = ScanState.Scanning(
                    phase = ScanPhase.JS_FALLBACK,
                    foundSoFar = prevImages.size,
                    activeUrl = prevSource
                )
                val jsResult = HeadlessWebViewExtractor.extractViaWebViewWithStatus(
                    context = app,
                    url = prevSource,
                    jsWaitTimeMs = prefs.jsWaitTimeMs
                )
                HttpClientProvider.syncWebViewCookiesForUrl(prevSource)
                when (jsResult) {
                    is WebViewExtractResult.SecurityChallenge -> {
                        if (prevImages.none { !it.isTrackingPixel }) {
                            _scanState.value = ScanState.Error(ScanErrorCodes.SECURITY_VERIFICATION_REQUIRED, prevSource)
                        } else {
                            _scanState.value = current
                        }
                    }
                    is WebViewExtractResult.Success -> {
                        val jsImages = extractor.fromJsCandidates(jsResult.candidates, prevSource, ImageSourceType.JS_WEBVIEW)
                        val merged = extractor.mergeUniqueImages(prevImages, jsImages)
                        finishScan(
                            sourceUrl = prevSource,
                            pageTitle = prevTitle,
                            images = merged,
                            galleryLinkCount = prevGalleryCount,
                            usedJs = jsResult.candidates.isNotEmpty() || current.usedJsFallback,
                            usedDeep = prevUsedDeep,
                            remainingGalleryLinks = prevRemaining,
                            skippedGalleryLinks = current.skippedGalleryLinks
                        )
                    }
                    WebViewExtractResult.Failed -> {
                        _scanState.value = current
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _scanState.value = current
            }
        }
    }

    fun speedUpCurrentGallery() {
        val next = _activeOverrides.value.copy(requestDelayMs = 150)
        updateActiveOverrides(next)
    }

    // Visual & Language setters
    fun setVisualStyle(style: VisualStyle) = viewModelScope.launch { prefsRepo.setVisualStyle(style) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setOledTrueBlack(enabled: Boolean) = viewModelScope.launch { prefsRepo.setOledTrueBlack(enabled) }
    fun setPrivateScanEnabled(enabled: Boolean) {
        val current = HttpClientProvider.currentPrefs
        HttpClientProvider.currentPrefs = current.copy(privateScanEnabled = enabled)
        viewModelScope.launch { prefsRepo.setPrivateScanEnabled(enabled) }
    }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDynamicColor(enabled) }
    fun setColorPalette(palette: ColorPaletteSeed) = viewModelScope.launch { prefsRepo.setColorPalette(palette) }
    fun setCustomTheme(config: CustomThemeConfig) = viewModelScope.launch { prefsRepo.setCustomTheme(config) }
    fun resetCustomTheme() = viewModelScope.launch { prefsRepo.resetCustomTheme() }
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            LocaleHelper.applySystemLocale(app, language)
        }
    }

    fun applySmartAutoPreset() = viewModelScope.launch {
        prefsRepo.setDeepScanMode(DeepScanMode.AUTO_DETECT)
        prefsRepo.setResolveOriginals(true)
        prefsRepo.setAutoJsFallback(true)
    }

    fun applyFastScanPreset() = viewModelScope.launch {
        prefsRepo.setDeepScanMode(DeepScanMode.OFF)
        prefsRepo.setResolveOriginals(true)
        prefsRepo.setAutoJsFallback(false)
    }

    fun applyDeepMaxPreset() = viewModelScope.launch {
        prefsRepo.setDeepScanMode(DeepScanMode.ALWAYS_ON)
        prefsRepo.setResolveOriginals(true)
        prefsRepo.setAutoJsFallback(true)
    }

    /**
     * Clears non-bookmarked history, in-memory gallery cache, Coil memory/disk cache,
     * and WebView/OkHttp cookies while preserving Bookmarks.
     */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearHistoryCacheAndCookies(context: Context, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            historyRepo.clearHistory()
            synchronized(galleryCacheLock) { galleryResultCache.clear() }
            runCatching {
                val loader = coil.Coil.imageLoader(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
            runCatching { HttpClientProvider.clearCookies() }
            runCatching {
                android.webkit.CookieManager.getInstance().apply {
                    removeAllCookies(null)
                    flush()
                }
            }
            onComplete()
        }
    }

    // Smart Site Profiles & Naming & Updater setters
    fun setFileNamingTemplate(template: FileNamingTemplate) = viewModelScope.launch { prefsRepo.setFileNamingTemplate(template) }
    fun setCustomFileNamePattern(pattern: String) = viewModelScope.launch { prefsRepo.setCustomFileNamePattern(pattern) }
    fun setZeroPadWidth(width: ZeroPadWidth) = viewModelScope.launch { prefsRepo.setZeroPadWidth(width) }
    fun setGithubRepoSlug(slug: String) = viewModelScope.launch { prefsRepo.setGithubRepoSlug(slug) }
    fun setVerboseDebugLogging(enabled: Boolean) {
        DiagnosticLogger.verboseDebugEnabled = enabled
        viewModelScope.launch { prefsRepo.setVerboseDebugLogging(enabled) }
        if (enabled) {
            DiagnosticLogger.info(LogCategory.APP, "Verbose debug logging enabled")
        }
    }

    fun saveCustomSiteProfile(profile: SiteProfilePreset) = viewModelScope.launch {
        prefsRepo.saveCustomSiteProfile(profile)
    }

    fun deleteCustomSiteProfile(id: String) = viewModelScope.launch {
        prefsRepo.removeCustomSiteProfile(id)
    }

    fun bindProfileToDomain(domain: String, profile: SiteProfilePreset) = viewModelScope.launch {
        prefsRepo.saveDomainProfile(domain, profile.overrides.copy(profileName = profile.name))
    }

    fun removeDomainProfile(domain: String) = viewModelScope.launch {
        prefsRepo.removeDomainProfile(domain)
    }

    fun applySiteProfileGlobally(profile: SiteProfilePreset) = viewModelScope.launch {
        val next = profile.overrides.applyTo(preferences.value)
        prefsRepo.applyAll(next)
        HttpClientProvider.forceHttp1SafeMode = profile.overrides.http1SafeMode == true
    }

    // Batch Queue delegates
    fun addUrlsToQueue(rawText: String): Int = BatchQueueManager.addUrls(rawText)
    fun updateQueueRecipe(recipe: BatchQueueRecipe) = BatchQueueManager.updateRecipe(recipe)
    fun startBatchQueue(context: Context) = BatchQueueManager.start(context) { effectivePreferences() }
    fun toggleBatchQueuePause() = BatchQueueManager.togglePause()
    fun cancelBatchQueue() = BatchQueueManager.cancelAll()
    fun retryAllFailedQueue(context: Context) = BatchQueueManager.retryAllFailed(context) { effectivePreferences() }
    fun moveQueueItem(id: String, dir: Int) = BatchQueueManager.moveItem(id, dir)
    fun removeQueueItem(id: String) = BatchQueueManager.removeItem(id)
    fun clearCompletedQueueItems() = BatchQueueManager.clearCompleted()

    // Deep Gallery Scan setters
    fun setDeepScanEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setDeepScanMode(if (enabled) DeepScanMode.AUTO_DETECT else DeepScanMode.OFF)
    }
    fun setDeepScanMode(mode: DeepScanMode) = viewModelScope.launch { prefsRepo.setDeepScanMode(mode) }
    fun setDeepScanAllPages(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDeepScanAllPages(enabled) }
    fun setDeepScanMaxPages(pages: Int) = viewModelScope.launch { prefsRepo.setDeepScanMaxPages(pages) }
    fun setDeepScanUnlimited(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDeepScanUnlimited(enabled) }
    fun setDeepScanLimit(limit: Int) = viewModelScope.launch { prefsRepo.setDeepScanLimit(limit) }
    fun setDeepScanWorkers(workers: Int) = viewModelScope.launch { prefsRepo.setDeepScanWorkers(workers) }
    fun setDeepScanTimeoutSec(sec: Int) = viewModelScope.launch { prefsRepo.setDeepScanTimeoutSec(sec) }
    fun setDeepScanDelayMs(ms: Int) = viewModelScope.launch { prefsRepo.setDeepScanDelayMs(ms) }
    fun setDeepScanSameDomainOnly(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDeepScanSameDomainOnly(enabled) }
    fun setDeepScanOnlyImgWrappedLinks(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDeepScanOnlyImgWrappedLinks(enabled) }
    fun setDeepScanIncludeKeywords(kw: String) = viewModelScope.launch { prefsRepo.setDeepScanIncludeKeywords(kw) }
    fun setDeepScanExcludeKeywords(kw: String) = viewModelScope.launch { prefsRepo.setDeepScanExcludeKeywords(kw) }
    fun setDeepScanResultMode(mode: DeepScanResultMode) = viewModelScope.launch { prefsRepo.setDeepScanResultMode(mode) }

    // Extraction Engine setters
    fun setStandardHtmlEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setStandardHtmlEnabled(enabled) }
    fun setResolveOriginals(enabled: Boolean) = viewModelScope.launch { prefsRepo.setResolveOriginals(enabled) }
    fun setAutoJsFallback(enabled: Boolean) = viewModelScope.launch { prefsRepo.setAutoJsFallback(enabled) }
    fun setJsWaitTimeMs(ms: Int) = viewModelScope.launch { prefsRepo.setJsWaitTimeMs(ms) }
    fun setMinImageWidthPx(px: Int) = viewModelScope.launch { prefsRepo.setMinImageWidthPx(px) }
    fun setMinImageHeightPx(px: Int) = viewModelScope.launch { prefsRepo.setMinImageHeightPx(px) }
    fun setHideTrackingPixels(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHideTrackingPixels(enabled) }

    // Network setters
    fun setUserAgentPreset(preset: UserAgentPreset) = viewModelScope.launch { prefsRepo.setUserAgentPreset(preset) }
    fun setCustomUserAgent(ua: String) = viewModelScope.launch { prefsRepo.setCustomUserAgent(ua) }
    fun setSendRefererHeader(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSendRefererHeader(enabled) }
    fun setMaxRetries(retries: Int) = viewModelScope.launch { prefsRepo.setMaxRetries(retries) }
    fun setCookiesEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setCookiesEnabled(enabled)
        if (!enabled) HttpClientProvider.clearCookies()
    }
    fun setProxyConfig(config: ProxyConfig) = viewModelScope.launch {
        prefsRepo.setProxyConfig(config)
    }

    // Download & Storage setters
    fun setProjectSubfolderPattern(pattern: ProjectNameMode) = viewModelScope.launch { prefsRepo.setProjectSubfolderPattern(pattern) }
    fun setConcurrentDownloads(count: Int) = viewModelScope.launch { prefsRepo.setConcurrentDownloads(count) }
    fun setDownloadDelayMs(delayMs: Int) = viewModelScope.launch { prefsRepo.setDownloadDelayMs(delayMs) }
    fun setDefaultQualityPreset(quality: QualityPreset) = viewModelScope.launch { prefsRepo.setDefaultQualityPreset(quality) }
    fun setDefaultMaxWidth(maxWidth: MaxWidthOption) = viewModelScope.launch { prefsRepo.setDefaultMaxWidth(maxWidth) }
    fun setDefaultOutputFormat(format: OutputFormat) = viewModelScope.launch { prefsRepo.setDefaultOutputFormat(format) }
    fun setSkipDuplicates(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSkipDuplicates(enabled) }
    fun setExportZipByDefault(enabled: Boolean) = viewModelScope.launch { prefsRepo.setExportZipByDefault(enabled) }
    fun setUseForegroundService(enabled: Boolean) = viewModelScope.launch { prefsRepo.setUseForegroundService(enabled) }

    fun setCustomBaseFolder(uri: Uri?) {
        viewModelScope.launch {
            if (uri == null) {
                prefsRepo.setBaseFolder("Pictures/ImageGrab", null)
            } else {
                val label = uri.lastPathSegment?.substringAfter(':', uri.lastPathSegment ?: "Custom") ?: "Custom"
                prefsRepo.setBaseFolder(label, uri.toString())
            }
        }
    }

    // Resets & JSON Export/Import
    fun resetDeepScanDefaults() = viewModelScope.launch { prefsRepo.resetDeepScanDefaults() }
    fun resetExtractionDefaults() = viewModelScope.launch { prefsRepo.resetExtractionDefaults() }
    fun resetNetworkDefaults() = viewModelScope.launch { prefsRepo.resetNetworkDefaults() }
    fun resetDownloadDefaults() = viewModelScope.launch { prefsRepo.resetDownloadDefaults() }
    fun resetAllDefaults() = viewModelScope.launch { prefsRepo.resetAllDefaults() }

    fun exportSettingsJson(): String = SettingsJsonCodec.encode(preferences.value)

    fun importSettingsJson(rawJson: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val decoded = SettingsJsonCodec.decode(rawJson, preferences.value)
            if (decoded.isSuccess) {
                val next = decoded.getOrThrow()
                prefsRepo.applyAll(next)
                LocaleHelper.applySystemLocale(app, next.language)
                onResult(true)
            } else {
                onResult(false)
            }
        }
    }
}
