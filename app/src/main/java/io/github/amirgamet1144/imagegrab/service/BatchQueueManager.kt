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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

object BatchQueueManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var queueJob: Job? = null

    private val _state = MutableStateFlow(BatchQueueState())
    val state: StateFlow<BatchQueueState> = _state.asStateFlow()

    private val queueLock = Any()

    @Volatile
    private var paused = false

    fun updateRecipe(recipe: BatchQueueRecipe) {
        _state.update { it.copy(recipe = recipe) }
    }

    fun addUrls(rawText: String): Int {
        val lines = rawText.lines()
            .mapNotNull { UrlUtils.normalizeInputUrl(it.trim()) }
            .distinct()
        if (lines.isEmpty()) return 0

        var addedCount = 0
        _state.update { current ->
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
            addedCount = added.size
            if (added.isNotEmpty()) current.copy(items = current.items + added) else current
        }
        return addedCount
    }

    fun removeItem(id: String) {
        _state.update { current ->
            val target = current.items.firstOrNull { it.id == id } ?: return@update current
            if (target.status == BatchQueueItemStatus.SCANNING || target.status == BatchQueueItemStatus.DOWNLOADING) {
                return@update current
            }
            current.copy(items = current.items.filterNot { it.id == id })
        }
    }

    fun moveItem(id: String, direction: Int) {
        _state.update { current ->
            val list = current.items.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@update current
            val item = list[idx]
            if (item.status != BatchQueueItemStatus.PENDING) return@update current
            val targetIdx = (idx + direction).coerceIn(0, list.lastIndex)
            if (targetIdx == idx) return@update current
            if (list[targetIdx].status != BatchQueueItemStatus.PENDING) return@update current
            list.removeAt(idx)
            list.add(targetIdx, item)
            current.copy(items = list)
        }
    }

    fun clearCompleted() {
        _state.update { current ->
            current.copy(
                items = current.items.filterNot {
                    it.status == BatchQueueItemStatus.COMPLETED || it.status == BatchQueueItemStatus.CANCELLED
                }
            )
        }
    }

    fun retryAllFailed(context: Context, prefsProvider: () -> AppPreferences) {
        var shouldStart = false
        _state.update { current ->
            val updated = current.items.map { item ->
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
            shouldStart = !current.isRunning
            current.copy(items = updated)
        }
        if (shouldStart) {
            start(context, prefsProvider)
        }
    }

    fun togglePause() {
        _state.update { current ->
            if (!current.isRunning) return@update current
            paused = !paused
            current.copy(isPaused = paused)
        }
    }

    fun cancelAll() {
        synchronized(queueLock) {
            paused = false
            queueJob?.cancel()
            queueJob = null
        }
        _state.update { current ->
            val next = current.items.map { item ->
                if (item.status == BatchQueueItemStatus.SCANNING ||
                    item.status == BatchQueueItemStatus.DOWNLOADING ||
                    item.status == BatchQueueItemStatus.PAUSED
                ) {
                    item.copy(status = BatchQueueItemStatus.CANCELLED)
                } else {
                    item
                }
            }
            current.copy(
                items = next,
                isRunning = false,
                isPaused = false,
                activeItemId = null,
                statusText = ""
            )
        }
    }

    fun start(context: Context, prefsProvider: () -> AppPreferences) {
        synchronized(queueLock) {
            if (_state.value.isRunning || queueJob?.isActive == true) {
                if (paused) {
                    paused = false
                    _state.update { it.copy(isPaused = false) }
                }
                return
            }
            paused = false
            _state.update { it.copy(isRunning = true, isPaused = false) }
        }
        val appContext = context.applicationContext
        val extractor = ImageExtractor()
        val engine = ImageDownloadEngine(appContext)

        val launchedJob = scope.launch {
            try {
                while (true) {
                    waitIfPaused()
                    val nextItem = _state.value.items.firstOrNull { it.status == BatchQueueItemStatus.PENDING }
                        ?: break
                    val recipe = _state.value.recipe
                    val basePrefs = prefsProvider()
                    val safeDeepWorkers = basePrefs.deepScanWorkers.coerceIn(1, MAX_QUEUE_CONCURRENCY)
                    val effectivePrefs = when (recipe.target) {
                        BatchRecipeTarget.ALL_ORIGINALS -> basePrefs.copy(
                            deepScanMode = DeepScanMode.AUTO_DETECT,
                            resolveOriginals = true,
                            deepScanWorkers = safeDeepWorkers
                        )
                        BatchRecipeTarget.FOLLOW_SUBPAGES -> basePrefs.copy(
                            deepScanMode = DeepScanMode.ALWAYS_ON,
                            deepScanAllPages = true,
                            resolveOriginals = true,
                            deepScanWorkers = safeDeepWorkers
                        )
                        BatchRecipeTarget.IMAGES_ON_PAGE -> basePrefs.copy(
                            deepScanMode = DeepScanMode.OFF,
                            deepScanAllPages = false,
                            deepScanWorkers = safeDeepWorkers
                        )
                    }

                    updateItem(nextItem.id) {
                        it.copy(status = BatchQueueItemStatus.SCANNING, lastError = null)
                    }
                    _state.update {
                        it.copy(
                            activeItemId = nextItem.id,
                            statusText = UrlUtils.extractDomain(nextItem.url)
                        )
                    }

                    val prevForceHttp1 = HttpClientProvider.forceHttp1SafeMode
                    try {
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
                                concurrentDownloads = if (useSafeMode) 1 else basePrefs.concurrentDownloads.coerceIn(1, MAX_QUEUE_CONCURRENCY),
                                downloadDelayMs = if (useSafeMode) maxOf(basePrefs.downloadDelayMs, 750) else basePrefs.downloadDelayMs,
                                useForegroundService = false,
                                retryMode = useSafeMode,
                                fileNamingTemplate = recipe.namingTemplate,
                                zeroPadWidth = recipe.zeroPadWidth,
                                customFileNamePattern = basePrefs.customFileNamePattern
                            )

                            for ((origIdx, img) in remaining) {
                                waitIfPaused()
                                if (dlConfig.downloadDelayMs > 0 && origIdx > 0) {
                                    delay(dlConfig.downloadDelayMs.toLong())
                                }
                                val res = try {
                                    engine.downloadSingleImage(img, dlConfig, origIdx, images.size)
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (t: Throwable) {
                                    SingleDownloadResult.Failed(t.localizedMessage ?: t.javaClass.simpleName)
                                }
                                when (res) {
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

                        val failedCount = remaining.size
                        remaining = emptyList()
                        val finalStatus = if (failedCount == 0) {
                            BatchQueueItemStatus.COMPLETED
                        } else {
                            BatchQueueItemStatus.FAILED
                        }
                        DiagnosticLogger.info(
                            LogCategory.DOWNLOAD,
                            "Queue item done host=${DiagnosticLogger.safeHost(nextItem.url)} status=${finalStatus.name} saved=$savedCount failed=$failedCount total=${images.size}"
                        )
                        updateItem(nextItem.id) {
                            it.copy(
                                status = finalStatus,
                                downloadedImages = savedCount,
                                failedImages = failedCount,
                                lastError = if (failedCount > 0) lastErr else null
                            )
                        }
                    } finally {
                        HttpClientProvider.forceHttp1SafeMode = prevForceHttp1
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                synchronized(queueLock) {
                    queueJob = null
                }
                _state.update {
                    it.copy(
                        isRunning = false,
                        isPaused = false,
                        activeItemId = null,
                        statusText = ""
                    )
                }
            }
        }
        synchronized(queueLock) {
            queueJob = launchedJob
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

    private const val MAX_QUEUE_CONCURRENCY = 2

    private fun updateItem(id: String, transform: (BatchQueueItem) -> BatchQueueItem) {
        _state.update { current ->
            current.copy(
                items = current.items.map { if (it.id == id) transform(it) else it }
            )
        }
    }
}
