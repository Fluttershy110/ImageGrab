package io.github.amirgamet1144.imagegrab.service

import android.content.Context
import io.github.amirgamet1144.imagegrab.data.download.ImageDownloadEngine
import io.github.amirgamet1144.imagegrab.data.download.SingleDownloadResult
import io.github.amirgamet1144.imagegrab.data.extraction.ImageExtractor
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.BatchFolderRule
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueItem
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueItemStatus
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueRecipe
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueState
import io.github.amirgamet1144.imagegrab.domain.model.BatchRecipeTarget
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanMode
import io.github.amirgamet1144.imagegrab.domain.model.DownloadConfig
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

object BatchQueueManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var queueJob: Job? = null

    private val _state = MutableStateFlow(BatchQueueState())
    val state: StateFlow<BatchQueueState> = _state.asStateFlow()

    @Volatile
    private var paused = false

    fun updateRecipe(recipe: BatchQueueRecipe) {
        _state.value = _state.value.copy(recipe = recipe)
    }

    fun addUrls(rawText: String): Int {
        val lines = rawText.lines()
            .mapNotNull { UrlUtils.normalizeInputUrl(it.trim()) }
            .distinct()
        if (lines.isEmpty()) return 0

        val current = _state.value
        val existingUrls = current.items.map { it.url.lowercase() }.toSet()
        val added = lines
            .filterNot { it.lowercase() in existingUrls }
            .map { url ->
                BatchQueueItem(
                    id = UUID.randomUUID().toString(),
                    url = url,
                    title = UrlUtils.extractDomain(url)
                )
            }
        if (added.isNotEmpty()) {
            _state.value = current.copy(items = current.items + added)
        }
        return added.size
    }

    fun removeItem(id: String) {
        val current = _state.value
        val target = current.items.firstOrNull { it.id == id } ?: return
        if (target.status == BatchQueueItemStatus.SCANNING || target.status == BatchQueueItemStatus.DOWNLOADING) return
        _state.value = current.copy(items = current.items.filterNot { it.id == id })
    }

    fun moveItem(id: String, direction: Int) {
        val list = _state.value.items.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val item = list[idx]
        if (item.status != BatchQueueItemStatus.PENDING) return
        val targetIdx = (idx + direction).coerceIn(0, list.lastIndex)
        if (targetIdx == idx) return
        if (list[targetIdx].status != BatchQueueItemStatus.PENDING) return
        list.removeAt(idx)
        list.add(targetIdx, item)
        _state.value = _state.value.copy(items = list)
    }

    fun clearCompleted() {
        _state.value = _state.value.copy(
            items = _state.value.items.filterNot {
                it.status == BatchQueueItemStatus.COMPLETED || it.status == BatchQueueItemStatus.CANCELLED
            }
        )
    }

    fun retryAllFailed(context: Context, prefsProvider: () -> AppPreferences) {
        val updated = _state.value.items.map { item ->
            if (item.status == BatchQueueItemStatus.FAILED || item.status == BatchQueueItemStatus.CANCELLED) {
                item.copy(
                    status = BatchQueueItemStatus.PENDING,
                    failedImages = 0,
                    lastError = null,
                    round = 1
                )
            } else {
                item
            }
        }
        _state.value = _state.value.copy(items = updated)
        if (!_state.value.isRunning) {
            start(context, prefsProvider)
        }
    }

    fun togglePause() {
        if (!_state.value.isRunning) return
        paused = !paused
        _state.value = _state.value.copy(isPaused = paused)
    }

    fun cancelAll() {
        paused = false
        queueJob?.cancel()
        queueJob = null
        val next = _state.value.items.map { item ->
            if (item.status == BatchQueueItemStatus.SCANNING || item.status == BatchQueueItemStatus.DOWNLOADING || item.status == BatchQueueItemStatus.PAUSED) {
                item.copy(status = BatchQueueItemStatus.CANCELLED)
            } else {
                item
            }
        }
        _state.value = _state.value.copy(
            items = next,
            isRunning = false,
            isPaused = false,
            activeItemId = null,
            statusText = ""
        )
    }

    fun start(context: Context, prefsProvider: () -> AppPreferences) {
        if (_state.value.isRunning) {
            if (paused) {
                paused = false
                _state.value = _state.value.copy(isPaused = false)
            }
            return
        }
        paused = false
        val appContext = context.applicationContext
        val extractor = ImageExtractor()
        val engine = ImageDownloadEngine(appContext)

        queueJob = scope.launch {
            _state.value = _state.value.copy(isRunning = true, isPaused = false)
            try {
                while (true) {
                    waitIfPaused()
                    val nextItem = _state.value.items.firstOrNull { it.status == BatchQueueItemStatus.PENDING }
                        ?: break
                    val recipe = _state.value.recipe
                    val basePrefs = prefsProvider()
                    val effectivePrefs = when (recipe.target) {
                        BatchRecipeTarget.ALL_ORIGINALS -> basePrefs.copy(
                            deepScanMode = DeepScanMode.AUTO_DETECT,
                            resolveOriginals = true
                        )
                        BatchRecipeTarget.FOLLOW_SUBPAGES -> basePrefs.copy(
                            deepScanMode = DeepScanMode.ALWAYS_ON,
                            deepScanAllPages = true,
                            resolveOriginals = true
                        )
                        BatchRecipeTarget.IMAGES_ON_PAGE -> basePrefs.copy(
                            deepScanMode = DeepScanMode.OFF,
                            deepScanAllPages = false
                        )
                    }

                    updateItem(nextItem.id) {
                        it.copy(status = BatchQueueItemStatus.SCANNING, lastError = null)
                    }
                    _state.value = _state.value.copy(
                        activeItemId = nextItem.id,
                        statusText = UrlUtils.extractDomain(nextItem.url)
                    )

                    val prevForceHttp1 = HttpClientProvider.forceHttp1SafeMode
                    if (recipe.persistentRetry) {
                        HttpClientProvider.forceHttp1SafeMode = false
                    }
                    val collectedImages = try {
                        DiagnosticLogger.info(
                            LogCategory.DOWNLOAD,
                            "Queue item start host=${DiagnosticLogger.safeHost(nextItem.url)} target=${recipe.target.name} persistent=${recipe.persistentRetry}"
                        )
                        extractForRecipe(extractor, nextItem.url, effectivePrefs, recipe)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        DiagnosticLogger.error(
                            LogCategory.DOWNLOAD,
                            "Queue scan fail host=${DiagnosticLogger.safeHost(nextItem.url)}: ${t.localizedMessage ?: t.javaClass.simpleName}"
                        )
                        updateItem(nextItem.id) {
                            it.copy(
                                status = BatchQueueItemStatus.FAILED,
                                lastError = t.localizedMessage ?: "Scan error"
                            )
                        }
                        HttpClientProvider.forceHttp1SafeMode = prevForceHttp1
                        continue
                    }

                    val title = collectedImages.firstOrNull()?.altText?.takeIf { it.isNotBlank() }
                        ?: UrlUtils.extractDomain(nextItem.url)
                    val images = collectedImages
                    if (images.isEmpty()) {
                        updateItem(nextItem.id) {
                            it.copy(
                                status = BatchQueueItemStatus.FAILED,
                                totalImages = 0,
                                lastError = "No images found"
                            )
                        }
                        HttpClientProvider.forceHttp1SafeMode = prevForceHttp1
                        continue
                    }

                    val folderName = when (recipe.folderRule) {
                        BatchFolderRule.SEPARATE_PER_URL -> UrlUtils.sanitizeFolderName(
                            "${UrlUtils.extractDomain(nextItem.url)}_${nextItem.url.hashCode().toUInt().toString(16)}",
                            "BatchItem"
                        )
                        BatchFolderRule.COMBINED_FOLDER -> UrlUtils.sanitizeFolderName(
                            recipe.combinedFolderName,
                            "BatchGallery"
                        )
                    }

                    updateItem(nextItem.id) {
                        it.copy(
                            title = title,
                            status = BatchQueueItemStatus.DOWNLOADING,
                            totalImages = images.size,
                            downloadedImages = 0,
                            failedImages = 0,
                            round = 1
                        )
                    }

                    val maxRounds = if (recipe.persistentRetry) 3 else 1
                    var remaining: List<Pair<Int, ExtractedImage>> = images.mapIndexed { idx, img -> idx to img }
                    var savedCount = 0
                    var lastErr: String? = null

                    for (round in 1..maxRounds) {
                        if (remaining.isEmpty()) break
                        val useSafeMode = round >= 2
                        if (useSafeMode) {
                            HttpClientProvider.forceHttp1SafeMode = true
                            delay(1600L * (round - 1))
                        }
                        updateItem(nextItem.id) { it.copy(round = round) }

                        val nextRemaining = mutableListOf<Pair<Int, ExtractedImage>>()
                        val dlConfig = DownloadConfig(
                            projectName = folderName,
                            baseFolderDisplay = basePrefs.baseFolderDisplay,
                            customBaseFolderUri = basePrefs.customBaseFolderUri,
                            qualityPreset = basePrefs.defaultQualityPreset,
                            maxWidth = basePrefs.defaultMaxWidth,
                            outputFormat = basePrefs.defaultOutputFormat,
                            skipDuplicates = basePrefs.skipDuplicates,
                            exportAsZip = false,
                            concurrentDownloads = if (useSafeMode) 1 else basePrefs.concurrentDownloads,
                            downloadDelayMs = if (useSafeMode) maxOf(basePrefs.downloadDelayMs, 750) else basePrefs.downloadDelayMs,
                            useForegroundService = false,
                            retryMode = useSafeMode,
                            fileNamingTemplate = recipe.namingTemplate,
                            zeroPadWidth = recipe.zeroPadWidth
                        )

                        for ((origIdx, img) in remaining) {
                            waitIfPaused()
                            if (dlConfig.downloadDelayMs > 0 && origIdx > 0) {
                                delay(dlConfig.downloadDelayMs.toLong())
                            }
                            when (val res = engine.downloadSingleImage(img, dlConfig, origIdx, images.size)) {
                                is SingleDownloadResult.Saved,
                                is SingleDownloadResult.QueuedDownloadManager,
                                is SingleDownloadResult.SkippedDuplicate -> {
                                    savedCount++
                                    updateItem(nextItem.id) { it.copy(downloadedImages = savedCount) }
                                }
                                is SingleDownloadResult.Failed -> {
                                    lastErr = res.reason
                                    DiagnosticLogger.warn(
                                        LogCategory.DOWNLOAD,
                                        "Queue dl fail '${img.filename}' host=${DiagnosticLogger.safeHost(img.url)} (r$round): ${res.reason}"
                                    )
                                    nextRemaining.add(origIdx to img)
                                    updateItem(nextItem.id) { it.copy(failedImages = nextRemaining.size, lastError = res.reason) }
                                }
                            }
                        }
                        remaining = nextRemaining
                    }

                    HttpClientProvider.forceHttp1SafeMode = prevForceHttp1

                    val finalStatus = if (remaining.isEmpty() || savedCount > 0) {
                        if (remaining.isEmpty()) BatchQueueItemStatus.COMPLETED else BatchQueueItemStatus.FAILED
                    } else {
                        BatchQueueItemStatus.FAILED
                    }
                    DiagnosticLogger.info(
                        LogCategory.DOWNLOAD,
                        "Queue item done host=${DiagnosticLogger.safeHost(nextItem.url)} status=${finalStatus.name} saved=$savedCount failed=${remaining.size} total=${images.size}"
                    )
                    updateItem(nextItem.id) {
                        it.copy(
                            status = finalStatus,
                            downloadedImages = savedCount,
                            failedImages = remaining.size,
                            lastError = if (remaining.isNotEmpty()) lastErr else null
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                _state.value = _state.value.copy(
                    isRunning = false,
                    isPaused = false,
                    activeItemId = null,
                    statusText = ""
                )
            }
        }
    }

    private suspend fun waitIfPaused() {
        while (paused) {
            delay(250L)
        }
    }

    private suspend fun extractForRecipe(
        extractor: ImageExtractor,
        url: String,
        prefs: AppPreferences,
        recipe: BatchQueueRecipe
    ): List<ExtractedImage> {
        val html = extractor.fetchHtml(url, prefs = prefs)
        if (html.isNullOrBlank()) return emptyList()
        val parsed = extractor.parseDocument(html, url, prefs = prefs)
        var images = parsed.images
        if (recipe.target == BatchRecipeTarget.FOLLOW_SUBPAGES && parsed.galleryLinks.isNotEmpty()) {
            val subLinks = if (prefs.deepScanUnlimited) parsed.galleryLinks else parsed.galleryLinks.take(prefs.deepScanLimit)
            val deepImages = extractor.deepScanGalleryLinks(
                galleryLinks = subLinks,
                sourceUrl = url,
                prefs = prefs,
                onProgress = { _, _, _ -> }
            )
            images = extractor.mergeUniqueImages(images, deepImages)
        } else if (recipe.target == BatchRecipeTarget.ALL_ORIGINALS && prefs.resolveOriginals && images.isNotEmpty()) {
            images = extractor.resolveOriginalUrls(images, referer = url, prefs = prefs)
        }
        return images.filterNot { it.isTrackingPixel }
    }

    private fun updateItem(id: String, transform: (BatchQueueItem) -> BatchQueueItem) {
        _state.value = _state.value.copy(
            items = _state.value.items.map { if (it.id == id) transform(it) else it }
        )
    }
}
