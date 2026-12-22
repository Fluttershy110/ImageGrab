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
import io.github.amirgamet1144.imagegrab.data.local.GalleryHistoryEntity
import io.github.amirgamet1144.imagegrab.data.local.SettingsJsonCodec
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.domain.model.AppLanguage
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueRecipe
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueState
import io.github.amirgamet1144.imagegrab.domain.model.ColorPaletteSeed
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
import io.github.amirgamet1144.imagegrab.domain.model.QualityPreset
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
import kotlinx.coroutines.launch

data class GalleryFilterState(
    val formatFilter: ImageFormat? = null,
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.ORIGINAL,
    val hideTrackingPixels: Boolean = true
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

    private val _clipboardCandidate = MutableStateFlow<String?>(null)
    val clipboardCandidate: StateFlow<String?> = _clipboardCandidate.asStateFlow()

    private val _isCurrentBookmarked = MutableStateFlow(false)
    val isCurrentBookmarked: StateFlow<Boolean> = _isCurrentBookmarked.asStateFlow()

    private var lastDismissedClipboardUrl: String? = null
    private var scanJob: Job? = null
    private var lastGalleryLinks: List<Pair<String, String>> = emptyList()
    private val scannedGalleryKeys: MutableSet<String> = LinkedHashSet()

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

    fun effectivePreferences(): AppPreferences = _activeOverrides.value.applyTo(preferences.value)

    private fun normalizeDomainKey(rawUrl: String): String =
        UrlUtils.extractDomain(rawUrl).trim().lowercase().removePrefix("www.")

    private fun syncHttpClient() {
        HttpClientProvider.currentPrefs = effectivePreferences()
        HttpClientProvider.forceHttp1SafeMode = _activeOverrides.value.http1SafeMode == true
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

    val visibleImages: StateFlow<List<ExtractedImage>> = combine(_scanState, _filterState, preferences) { state, filter, prefs ->
        if (state !is ScanState.Success) return@combine emptyList()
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
            if (scan.remainingGalleryLinks > 0) {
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
                _filterState.value = _filterState.value.copy(hideTrackingPixels = prefs.hideTrackingPixels)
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
    fun updateSearchQuery(query: String) { _filterState.value = _filterState.value.copy(searchQuery = query) }
    fun setFormatFilter(format: ImageFormat?) { _filterState.value = _filterState.value.copy(formatFilter = format) }
    fun setSortOption(sort: SortOption) { _filterState.value = _filterState.value.copy(sortOption = sort) }

    fun toggleHideTrackingPixels() {
        val next = !_filterState.value.hideTrackingPixels
        _filterState.value = _filterState.value.copy(hideTrackingPixels = next)
        viewModelScope.launch { prefsRepo.setHideTrackingPixels(next) }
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

    fun startUrlExtraction(rawUrl: String = _urlInput.value, keepOverrides: Boolean = false) {
        val normalized = UrlUtils.normalizeInputUrl(rawUrl)
        if (normalized == null) {
            _scanState.value = ScanState.Error("INVALID_URL", rawUrl)
            return
        }
        _urlInput.value = normalized
        if (!keepOverrides && isActivelyScanningUrl(normalized)) {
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
        syncHttpClient()

        scannedGalleryKeys.clear()
        lastGalleryLinks = emptyList()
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

                val html = extractor.fetchHtml(normalized, prefs = prefs)
                var pageTitle = UrlUtils.extractDomain(normalized)
                var workingImages = emptyList<ExtractedImage>()
                var galleryLinks = emptyList<Pair<String, String>>()
                var paginationUrls = emptyList<String>()
                var usedJs = false
                var usedDeep = false
                var stoppedAtMaxPages = false
                var scannedIndexPages = 0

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
                            _scanState.value = ScanState.Scanning(
                                phase = ScanPhase.DEEP_SCANNING,
                                indexPageCurrent = totalIdxPages,
                                indexPageTotal = totalIdxPages,
                                currentPage = 0,
                                totalPages = totalTargets,
                                foundSoFar = workingImages.size,
                                activeUrl = normalized
                            )
                            val deepImages = extractor.deepScanGalleryLinks(
                                galleryLinks = galleryLinks,
                                sourceUrl = normalized,
                                prefs = prefs,
                                onProgress = { scanned, total, foundDeep ->
                                    _scanState.value = ScanState.Scanning(
                                        phase = ScanPhase.DEEP_SCANNING,
                                        indexPageCurrent = totalIdxPages,
                                        indexPageTotal = totalIdxPages,
                                        currentPage = scanned,
                                        totalPages = total,
                                        foundSoFar = workingImages.size + foundDeep,
                                        activeUrl = normalized
                                    )
                                }
                            )
                            scannedGalleryKeys.addAll(targetSlice.map { it.first.substringBefore('#') })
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
                            _scanState.value = ScanState.Scanning(
                                phase = ScanPhase.DEEP_SCANNING,
                                currentPage = 0,
                                totalPages = totalTargets,
                                foundSoFar = workingImages.size,
                                activeUrl = normalized
                            )
                            val deepImages = extractor.deepScanGalleryLinks(
                                galleryLinks = galleryLinks,
                                sourceUrl = normalized,
                                prefs = prefs,
                                onProgress = { scanned, total, foundDeep ->
                                    _scanState.value = ScanState.Scanning(
                                        phase = ScanPhase.DEEP_SCANNING,
                                        currentPage = scanned,
                                        totalPages = total,
                                        foundSoFar = workingImages.size + foundDeep,
                                        activeUrl = normalized
                                    )
                                }
                            )
                            scannedGalleryKeys.addAll(targetSlice.map { it.first.substringBefore('#') })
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

                // Optional Hidden JS WebView fallback with configurable wait time
                val nonTrackingCount = workingImages.count { !it.isTrackingPixel }
                if (prefs.autoJsFallback && nonTrackingCount < 3) {
                    _scanState.value = ScanState.Scanning(
                        phase = ScanPhase.JS_FALLBACK,
                        foundSoFar = workingImages.size,
                        activeUrl = normalized
                    )
                    val jsCandidates = HeadlessWebViewExtractor.extractViaWebView(
                        context = app,
                        url = normalized,
                        jsWaitTimeMs = prefs.jsWaitTimeMs
                    )
                    if (jsCandidates.isNotEmpty()) {
                        usedJs = true
                        val jsImages = extractor.fromJsCandidates(jsCandidates, normalized, ImageSourceType.JS_WEBVIEW)
                        workingImages = extractor.mergeUniqueImages(workingImages, jsImages)
                    }
                }

                if (html.isNullOrBlank() && workingImages.isEmpty()) {
                    _scanState.value = ScanState.Error("FETCH_FAILED", normalized)
                    return@launch
                }

                val remainingCount = if (galleryLinks.isNotEmpty()) {
                    galleryLinks.count { it.first.substringBefore('#') !in scannedGalleryKeys }
                } else 0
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
                    maxGalleryPagesLimit = prefs.deepScanMaxPages
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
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

    fun ingestFromMiniBrowser(pageUrl: String, pageTitle: String, candidates: List<JsExtractedCandidate>) {
        val jsImages = extractor.fromJsCandidates(candidates, pageUrl, ImageSourceType.MINI_BROWSER)
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                val prefs = preferences.value
                HttpClientProvider.currentPrefs = prefs
                val includeKws = UrlUtils.parseKeywords(prefs.deepScanIncludeKeywords)
                val excludeKws = UrlUtils.parseKeywords(prefs.deepScanExcludeKeywords)

                // Collect unique (subPageUrl, fallbackPreviewUrl) pairs so we can fetch full-res originals instead of 200x113 sprite tiles
                val linkedTargetsMap = LinkedHashMap<String, String>()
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
                val linkedTargets = linkedTargetsMap.entries.map { it.key to it.value }
                lastGalleryLinks = linkedTargets
                scannedGalleryKeys.clear()

                var workingImages = jsImages
                var usedDeep = false

                // Automatically deep-scan captured sub-pages when Deep Scan is enabled
                if (prefs.deepScanEnabled && linkedTargets.isNotEmpty()) {
                    val targetSlice = if (prefs.deepScanUnlimited) linkedTargets else linkedTargets.take(prefs.deepScanLimit.coerceIn(5, 500))
                    val totalTargets = targetSlice.size
                    _scanState.value = ScanState.Scanning(
                        phase = ScanPhase.DEEP_SCANNING,
                        currentPage = 0,
                        totalPages = totalTargets,
                        foundSoFar = 0,
                        activeUrl = pageUrl
                    )
                    val deepImages = extractor.deepScanGalleryLinks(
                        galleryLinks = linkedTargets,
                        sourceUrl = pageUrl,
                        prefs = prefs,
                        onProgress = { scanned, total, foundDeep ->
                            _scanState.value = ScanState.Scanning(
                                phase = ScanPhase.DEEP_SCANNING,
                                currentPage = scanned,
                                totalPages = total,
                                foundSoFar = foundDeep,
                                activeUrl = pageUrl
                            )
                        }
                    )
                    scannedGalleryKeys.addAll(targetSlice.map { it.first.substringBefore('#') })
                    if (deepImages.isNotEmpty()) {
                        usedDeep = true
                        workingImages = extractor.combineDeepScanResults(
                            deepImages = deepImages,
                            pageImages = jsImages,
                            resultMode = prefs.deepScanResultMode
                        )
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
                    pageTitle = pageTitle.ifBlank { UrlUtils.extractDomain(pageUrl) },
                    images = merged,
                    galleryLinkCount = linkedTargets.size,
                    usedJs = true,
                    usedDeep = usedDeep,
                    remainingGalleryLinks = remainingCount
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
        maxGalleryPagesLimit: Int = 0
    ) {
        _scanState.value = ScanState.Success(
            sourceUrl = sourceUrl,
            pageTitle = pageTitle,
            images = images,
            detectedGalleryLinks = galleryLinkCount,
            usedJsFallback = usedJs,
            usedDeepScan = usedDeep,
            remainingGalleryLinks = remainingGalleryLinks,
            stoppedAtMaxPages = stoppedAtMaxPages,
            scannedGalleryPages = scannedGalleryPages,
            maxGalleryPagesLimit = maxGalleryPagesLimit
        )
        _filterState.value = _filterState.value.copy(
            formatFilter = null,
            searchQuery = "",
            sortOption = SortOption.ORIGINAL
        )

        val isBookmark = historyRepo.isBookmarked(sourceUrl)
        _isCurrentBookmarked.value = isBookmark

        if (sourceUrl.startsWith("http", ignoreCase = true) && images.isNotEmpty()) {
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

        val prefs = effectivePreferences().copy(deepScanUnlimited = true)
        syncHttpClient()
        val prevImages = current.images
        val prevTitle = current.pageTitle
        val prevSource = current.sourceUrl
        val prevUsedJs = current.usedJsFallback
        val totalGalleryLinks = lastGalleryLinks.size

        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            try {
                _scanState.value = ScanState.Scanning(
                    phase = ScanPhase.DEEP_SCANNING,
                    currentPage = 0,
                    totalPages = remaining.size,
                    foundSoFar = prevImages.size,
                    activeUrl = prevSource
                )
                val deepImages = extractor.deepScanGalleryLinks(
                    galleryLinks = remaining,
                    sourceUrl = prevSource,
                    prefs = prefs,
                    onProgress = { scanned, total, foundDeep ->
                        _scanState.value = ScanState.Scanning(
                            phase = ScanPhase.DEEP_SCANNING,
                            currentPage = scanned,
                            totalPages = total,
                            foundSoFar = prevImages.size + foundDeep,
                            activeUrl = prevSource
                        )
                    }
                )
                scannedGalleryKeys.addAll(remaining.map { it.first.substringBefore('#') })
                val merged = if (deepImages.isNotEmpty()) {
                    extractor.combineDeepScanResults(
                        deepImages = deepImages,
                        pageImages = prevImages,
                        resultMode = prefs.deepScanResultMode
                    )
                } else prevImages

                finishScan(
                    sourceUrl = prevSource,
                    pageTitle = prevTitle,
                    images = merged,
                    galleryLinkCount = totalGalleryLinks,
                    usedJs = prevUsedJs,
                    usedDeep = true,
                    remainingGalleryLinks = 0
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _scanState.value = ScanState.Error(t.localizedMessage ?: "EXTRACTION_ERROR", prevSource)
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        if (_scanState.value is ScanState.Scanning) {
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
            concurrentDownloads = _activeOverrides.value.concurrentWorkers?.coerceIn(1, 6) ?: config.concurrentDownloads,
            downloadDelayMs = _activeOverrides.value.requestDelayMs?.coerceIn(0, 2000) ?: config.downloadDelayMs
        )
        DownloadCoordinator.enqueueBatch(context, targets, effectiveConfig)
    }

    fun retryFailedDownloads(context: Context) {
        val failed = downloadProgress.value.failedItems
        val lastConfig = DownloadCoordinator.pendingConfig ?: return
        if (failed.isEmpty()) return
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
            if (reported403ImageIds.add(imageId)) changed = true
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
        syncHttpClient()
        if (bumpReload || prev.http1SafeMode != overrides.http1SafeMode || prev.sendReferer != overrides.sendReferer) {
            _imageReloadEpoch.value = _imageReloadEpoch.value + 1
        }
    }

    fun resetActiveOverrides() {
        val prev = _activeOverrides.value
        _activeOverrides.value = GalleryOverrides()
        syncHttpClient()
        if (prev.http1SafeMode != null || prev.sendReferer != null) {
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
                prefsRepo.setConcurrentDownloads(it.coerceIn(1, 6))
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
            ?: _urlInput.value
        val domainKey = normalizeDomainKey(sourceUrl)
        if (domainKey.isBlank()) return
        updateActiveOverrides(overrides)
        viewModelScope.launch {
            prefsRepo.saveDomainProfile(domainKey, overrides)
        }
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
        startUrlExtraction(current.sourceUrl, keepOverrides = true)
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
                val jsCandidates = HeadlessWebViewExtractor.extractViaWebView(
                    context = app,
                    url = prevSource,
                    jsWaitTimeMs = prefs.jsWaitTimeMs
                )
                val jsImages = extractor.fromJsCandidates(jsCandidates, prevSource, ImageSourceType.JS_WEBVIEW)
                val merged = extractor.mergeUniqueImages(prevImages, jsImages)
                finishScan(
                    sourceUrl = prevSource,
                    pageTitle = prevTitle,
                    images = merged,
                    galleryLinkCount = prevGalleryCount,
                    usedJs = true,
                    usedDeep = prevUsedDeep,
                    remainingGalleryLinks = prevRemaining
                )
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
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDynamicColor(enabled) }
    fun setColorPalette(palette: ColorPaletteSeed) = viewModelScope.launch { prefsRepo.setColorPalette(palette) }
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            LocaleHelper.applySystemLocale(app, language)
        }
    }

    // Smart Site Profiles & Naming & Updater setters
    fun setFileNamingTemplate(template: FileNamingTemplate) = viewModelScope.launch { prefsRepo.setFileNamingTemplate(template) }
    fun setZeroPadWidth(width: ZeroPadWidth) = viewModelScope.launch { prefsRepo.setZeroPadWidth(width) }
    fun setGithubRepoSlug(slug: String) = viewModelScope.launch { prefsRepo.setGithubRepoSlug(slug) }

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
