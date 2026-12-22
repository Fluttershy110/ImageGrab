package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ImageGrabApp
import com.example.data.download.ImageDownloadEngine
import com.example.data.download.SingleDownloadResult
import com.example.data.extraction.HeadlessWebViewExtractor
import com.example.data.extraction.ImageExtractor
import com.example.data.extraction.JsExtractedCandidate
import com.example.data.extraction.SpriteCropHelper
import com.example.data.extraction.UrlUtils
import com.example.data.local.GalleryHistoryEntity
import com.example.data.local.SettingsJsonCodec
import com.example.data.network.HttpClientProvider
import com.example.domain.model.AppLanguage
import com.example.domain.model.AppPreferences
import com.example.domain.model.DeepScanMode
import com.example.domain.model.DeepScanResultMode
import com.example.domain.model.DownloadConfig
import com.example.domain.model.DownloadProgressState
import com.example.domain.model.ExtractedImage
import com.example.domain.model.ImageFormat
import com.example.domain.model.ImageSourceType
import com.example.domain.model.InputMode
import com.example.domain.model.MaxWidthOption
import com.example.domain.model.OutputFormat
import com.example.domain.model.ProjectNameMode
import com.example.domain.model.QualityPreset
import com.example.domain.model.ScanPhase
import com.example.domain.model.ScanState
import com.example.domain.model.SortOption
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserAgentPreset
import com.example.domain.model.VisualStyle
import com.example.service.DownloadCoordinator
import com.example.util.LocaleHelper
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

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                HttpClientProvider.currentPrefs = prefs
                _filterState.value = _filterState.value.copy(hideTrackingPixels = prefs.hideTrackingPixels)
            }
        }
    }

    fun updateUrlInput(value: String) { _urlInput.value = value }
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

    fun startUrlExtraction(rawUrl: String = _urlInput.value) {
        val normalized = UrlUtils.normalizeInputUrl(rawUrl)
        if (normalized == null) {
            _scanState.value = ScanState.Error("INVALID_URL", rawUrl)
            return
        }
        _urlInput.value = normalized
        val prefs = preferences.value
        HttpClientProvider.currentPrefs = prefs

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
                                    totalPages = uniqueItems.coerceAtMost(prefs.deepScanLimit),
                                    foundSoFar = workingImages.size,
                                    activeUrl = normalized
                                )
                            }
                        )
                        galleryLinks = crawlResult.galleryLinks
                        val totalIdxPages = crawlResult.pagesScanned

                        // Configurable Deep Gallery Scan across all collected pages 1..N
                        val shouldDeepScan = when (prefs.deepScanMode) {
                            DeepScanMode.OFF -> false
                            DeepScanMode.AUTO_DETECT -> galleryLinks.size >= 3
                            DeepScanMode.ALWAYS_ON -> galleryLinks.isNotEmpty()
                        }
                        if (shouldDeepScan) {
                            val totalTargets = galleryLinks.size.coerceAtMost(prefs.deepScanLimit)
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

                        val shouldDeepScan = when (prefs.deepScanMode) {
                            DeepScanMode.OFF -> false
                            DeepScanMode.AUTO_DETECT -> galleryLinks.size >= 3
                            DeepScanMode.ALWAYS_ON -> galleryLinks.isNotEmpty()
                        }
                        if (shouldDeepScan) {
                            val totalTargets = galleryLinks.size.coerceAtMost(prefs.deepScanLimit)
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

                finishScan(
                    sourceUrl = normalized,
                    pageTitle = pageTitle,
                    images = workingImages,
                    galleryLinkCount = galleryLinks.size,
                    usedJs = usedJs,
                    usedDeep = usedDeep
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

                var workingImages = jsImages
                var usedDeep = false

                // Automatically deep-scan captured sub-pages when Deep Scan is enabled
                if (prefs.deepScanEnabled && linkedTargets.isNotEmpty()) {
                    val totalTargets = linkedTargets.size.coerceAtMost(prefs.deepScanLimit)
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

                finishScan(
                    sourceUrl = pageUrl,
                    pageTitle = pageTitle.ifBlank { UrlUtils.extractDomain(pageUrl) },
                    images = merged,
                    galleryLinkCount = linkedTargets.size,
                    usedJs = true,
                    usedDeep = usedDeep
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
        usedDeep: Boolean
    ) {
        _scanState.value = ScanState.Success(
            sourceUrl = sourceUrl,
            pageTitle = pageTitle,
            images = images,
            detectedGalleryLinks = galleryLinkCount,
            usedJsFallback = usedJs,
            usedDeepScan = usedDeep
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
        DownloadCoordinator.enqueueBatch(context, targets, config)
    }

    fun retryFailedDownloads(context: Context) {
        val failed = downloadProgress.value.failedItems
        val lastConfig = DownloadCoordinator.pendingConfig ?: return
        if (failed.isEmpty()) return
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
                downloadDelayMs = lastConfig.downloadDelayMs.coerceAtLeast(600),
                retryMode = true
            )
        )
    }

    fun cancelActiveDownload(context: Context) = DownloadCoordinator.cancelActive(context)
    fun dismissDownloadSummary() = DownloadCoordinator.dismissSummary()

    suspend fun downloadSingleImage(image: ExtractedImage, useOriginalPreset: Boolean): SingleDownloadResult {
        val prefs = preferences.value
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

    // Visual & Language setters
    fun setVisualStyle(style: VisualStyle) = viewModelScope.launch { prefsRepo.setVisualStyle(style) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDynamicColor(enabled) }
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            prefsRepo.setLanguage(language)
            LocaleHelper.applySystemLocale(app, language)
        }
    }

    // Deep Gallery Scan setters
    fun setDeepScanEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setDeepScanMode(if (enabled) DeepScanMode.AUTO_DETECT else DeepScanMode.OFF)
    }
    fun setDeepScanMode(mode: DeepScanMode) = viewModelScope.launch { prefsRepo.setDeepScanMode(mode) }
    fun setDeepScanAllPages(enabled: Boolean) = viewModelScope.launch { prefsRepo.setDeepScanAllPages(enabled) }
    fun setDeepScanMaxPages(pages: Int) = viewModelScope.launch { prefsRepo.setDeepScanMaxPages(pages) }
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
