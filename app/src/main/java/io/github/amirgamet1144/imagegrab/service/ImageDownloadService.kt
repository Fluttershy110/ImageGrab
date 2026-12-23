package io.github.amirgamet1144.imagegrab.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.amirgamet1144.imagegrab.MainActivity
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.download.ImageDownloadEngine
import io.github.amirgamet1144.imagegrab.data.download.SingleDownloadResult
import io.github.amirgamet1144.imagegrab.domain.model.DownloadConfig
import io.github.amirgamet1144.imagegrab.domain.model.DownloadProgressState
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.FailedDownloadItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

object DownloadCoordinator {
    private val _progressState = MutableStateFlow(DownloadProgressState())
    val progressState: StateFlow<DownloadProgressState> = _progressState.asStateFlow()

    private val inAppScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var inAppJob: Job? = null

    @Volatile
    var pendingImages: List<ExtractedImage> = emptyList()

    @Volatile
    var pendingConfig: DownloadConfig? = null

    fun enqueueBatch(
        context: Context,
        images: List<ExtractedImage>,
        config: DownloadConfig
    ) {
        if (images.isEmpty()) return
        pendingImages = images
        pendingConfig = config

        if (config.useForegroundService) {
            val intent = Intent(context, ImageDownloadService::class.java).apply {
                action = ImageDownloadService.ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure {
                startInAppBatch(context.applicationContext, images, config)
            }
        } else {
            startInAppBatch(context.applicationContext, images, config)
        }
    }

    private fun startInAppBatch(
        appContext: Context,
        images: List<ExtractedImage>,
        config: DownloadConfig
    ) {
        inAppJob?.cancel()
        val engine = ImageDownloadEngine(appContext)
        inAppJob = inAppScope.launch {
            executeBatch(
                engine = engine,
                images = images,
                config = config,
                onNotificationProgress = null,
                onComplete = null
            )
        }
    }

    internal suspend fun executeBatch(
        engine: ImageDownloadEngine,
        images: List<ExtractedImage>,
        config: DownloadConfig,
        onNotificationProgress: ((completed: Int, total: Int) -> Unit)?,
        onComplete: ((saved: Int, skipped: Int, failed: Int) -> Unit)?
    ) {
        val saved = AtomicInteger(0)
        val skipped = AtomicInteger(0)
        val completed = AtomicInteger(0)
        val failed = Collections.synchronizedList(mutableListOf<FailedDownloadItem>())
        var zipName: String? = null

        updateProgress(
            DownloadProgressState(
                isRunning = true,
                projectName = config.projectName,
                totalCount = images.size
            )
        )
        val batchStartMs = System.currentTimeMillis()
        io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.info(
            io.github.amirgamet1144.imagegrab.util.LogCategory.DOWNLOAD,
            "Download start project='${config.projectName}' count=${images.size} format=${config.outputFormat.name} zip=${config.exportAsZip} folder='${config.baseFolderDisplay}' workers=${if (config.retryMode) 1 else config.concurrentDownloads} delay=${config.downloadDelayMs}ms retryMode=${config.retryMode}"
        )

        try {
            if (config.exportAsZip) {
                val result = engine.exportProjectAsZip(images, config) { done, total, name ->
                    updateProgress(
                        DownloadProgressState(
                            isRunning = true,
                            projectName = config.projectName,
                            totalCount = total,
                            completedCount = done,
                            savedCount = saved.get(),
                            currentFile = name
                        )
                    )
                    onNotificationProgress?.invoke(done, total)
                }
                saved.set(result.savedCount)
                completed.set(images.size)
                zipName = result.displayPath
                io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.info(
                    io.github.amirgamet1144.imagegrab.util.LogCategory.DOWNLOAD,
                    "ZIP export done file='${result.displayPath.orEmpty()}' saved=${result.savedCount} failed=${result.failed.size}"
                )
                failed.addAll(
                    result.failed.map { (img, reason) ->
                        io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.warn(
                            io.github.amirgamet1144.imagegrab.util.LogCategory.DOWNLOAD,
                            "ZIP item fail '${img.filename}' host=${io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.safeHost(img.url)}: $reason"
                        )
                        FailedDownloadItem(img.url, img.filename, img.referer, reason)
                    }
                )
            } else {
                val workers = if (config.retryMode) 1 else config.concurrentDownloads.coerceIn(1, 6)
                val itemDelayMs = if (config.retryMode) {
                    config.downloadDelayMs.coerceAtLeast(600).toLong()
                } else {
                    config.downloadDelayMs.coerceIn(0, 2000).toLong()
                }
                val semaphore = Semaphore(workers)
                coroutineScope {
                    images.mapIndexed { idx, img ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                if (itemDelayMs > 0L && idx > 0) {
                                    kotlinx.coroutines.delay(itemDelayMs)
                                }
                                val startFailedSnapshot = synchronized(failed) { failed.toList() }
                                updateProgress(
                                    DownloadProgressState(
                                        isRunning = true,
                                        projectName = config.projectName,
                                        totalCount = images.size,
                                        completedCount = completed.get(),
                                        savedCount = saved.get(),
                                        skippedCount = skipped.get(),
                                        failedCount = startFailedSnapshot.size,
                                        currentFile = img.filename,
                                        failedItems = startFailedSnapshot
                                    )
                                )

                                when (val res = engine.downloadSingleImage(img, config, idx, images.size)) {
                                    is SingleDownloadResult.Saved,
                                    is SingleDownloadResult.QueuedDownloadManager -> saved.incrementAndGet()
                                    is SingleDownloadResult.SkippedDuplicate -> skipped.incrementAndGet()
                                    is SingleDownloadResult.Failed -> {
                                        io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.warn(
                                            io.github.amirgamet1144.imagegrab.util.LogCategory.DOWNLOAD,
                                            "Download fail '${img.filename}' host=${io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.safeHost(img.url)}: ${res.reason}"
                                        )
                                        failed.add(
                                            FailedDownloadItem(img.url, img.filename, img.referer, res.reason)
                                        )
                                    }
                                }

                                val nowDone = completed.incrementAndGet()
                                val doneFailedSnapshot = synchronized(failed) { failed.toList() }
                                updateProgress(
                                    DownloadProgressState(
                                        isRunning = true,
                                        projectName = config.projectName,
                                        totalCount = images.size,
                                        completedCount = nowDone,
                                        savedCount = saved.get(),
                                        skippedCount = skipped.get(),
                                        failedCount = doneFailedSnapshot.size,
                                        currentFile = img.filename,
                                        failedItems = doneFailedSnapshot
                                    )
                                )
                                onNotificationProgress?.invoke(nowDone, images.size)
                            }
                        }
                    }.awaitAll()
                }
            }

            val finalFailedSnapshot = synchronized(failed) { failed.toList() }
            val elapsedMs = (System.currentTimeMillis() - batchStartMs).coerceAtLeast(0L)
            io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.info(
                io.github.amirgamet1144.imagegrab.util.LogCategory.DOWNLOAD,
                "Download done project='${config.projectName}' saved=${saved.get()} skipped=${skipped.get()} failed=${finalFailedSnapshot.size} total=${images.size} elapsed=${elapsedMs}ms"
            )
            updateProgress(
                DownloadProgressState(
                    isRunning = false,
                    isComplete = true,
                    isCancelled = false,
                    projectName = config.projectName,
                    totalCount = images.size,
                    completedCount = images.size,
                    savedCount = saved.get(),
                    skippedCount = skipped.get(),
                    failedCount = finalFailedSnapshot.size,
                    exportedZipName = zipName,
                    failedItems = finalFailedSnapshot
                )
            )
            onComplete?.invoke(saved.get(), skipped.get(), finalFailedSnapshot.size)
        } catch (_: CancellationException) {
            val cancelFailedSnapshot = synchronized(failed) { failed.toList() }
            io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.info(
                io.github.amirgamet1144.imagegrab.util.LogCategory.DOWNLOAD,
                "Download cancelled project='${config.projectName}' completed=${completed.get()}/${images.size} saved=${saved.get()} failed=${cancelFailedSnapshot.size}"
            )
            updateProgress(
                DownloadProgressState(
                    isRunning = false,
                    isComplete = true,
                    isCancelled = true,
                    projectName = config.projectName,
                    totalCount = images.size,
                    completedCount = completed.get(),
                    savedCount = saved.get(),
                    skippedCount = skipped.get(),
                    failedCount = cancelFailedSnapshot.size,
                    failedItems = cancelFailedSnapshot
                )
            )
        } catch (t: Throwable) {
            val errMsg = t.localizedMessage ?: t.javaClass.simpleName
            io.github.amirgamet1144.imagegrab.util.DiagnosticLogger.error(
                io.github.amirgamet1144.imagegrab.util.LogCategory.DOWNLOAD,
                "Batch download error project='${config.projectName}': $errMsg"
            )
            val errFailedSnapshot = synchronized(failed) { failed.toList() }
            updateProgress(
                DownloadProgressState(
                    isRunning = false,
                    isComplete = true,
                    isCancelled = false,
                    projectName = config.projectName,
                    totalCount = images.size,
                    completedCount = completed.get(),
                    savedCount = saved.get(),
                    skippedCount = skipped.get(),
                    failedCount = errFailedSnapshot.size.coerceAtLeast(1),
                    failedItems = errFailedSnapshot.ifEmpty {
                        listOf(FailedDownloadItem("", config.projectName, null, errMsg))
                    }
                )
            )
            onComplete?.invoke(saved.get(), skipped.get(), errFailedSnapshot.size.coerceAtLeast(1))
        }
    }

    fun cancelActive(context: Context) {
        if (inAppJob?.isActive == true) {
            inAppJob?.cancel()
            val current = _progressState.value
            updateProgress(current.copy(isRunning = false, isComplete = true, isCancelled = true))
        }
        val intent = Intent(context, ImageDownloadService::class.java).apply {
            action = ImageDownloadService.ACTION_CANCEL
        }
        runCatching { context.startService(intent) }
    }

    internal fun updateProgress(state: DownloadProgressState) {
        _progressState.value = state
    }

    fun dismissSummary() {
        if (!_progressState.value.isRunning) {
            _progressState.value = DownloadProgressState()
        }
    }
}

class ImageDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null
    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                activeJob?.cancel()
                val current = DownloadCoordinator.progressState.value
                DownloadCoordinator.updateProgress(
                    current.copy(isRunning = false, isComplete = true, isCancelled = true)
                )
                stopForegroundCompat()
                stopSelf()
            }
            ACTION_START -> {
                val images = DownloadCoordinator.pendingImages
                val config = DownloadCoordinator.pendingConfig
                if (images.isEmpty() || config == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startBatch(images, config)
            }
        }
        return START_NOT_STICKY
    }

    private fun startBatch(images: List<ExtractedImage>, config: DownloadConfig) {
        activeJob?.cancel()

        val notif = buildProgressNotification(
            projectName = config.projectName,
            completed = 0,
            total = images.size
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }

        val engine = ImageDownloadEngine(applicationContext)
        activeJob = serviceScope.launch {
            try {
                DownloadCoordinator.executeBatch(
                    engine = engine,
                    images = images,
                    config = config,
                    onNotificationProgress = { completed, total ->
                        notificationManager.notify(
                            NOTIFICATION_ID,
                            buildProgressNotification(config.projectName, completed, total)
                        )
                    },
                    onComplete = { saved, skipped, failed ->
                        postCompleteNotification(saved, skipped, failed)
                    }
                )
            } finally {
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildProgressNotification(
        projectName: String,
        completed: Int,
        total: Int
    ) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(getString(R.string.notif_downloading_title, projectName))
        .setContentText(getString(R.string.notif_downloading_progress, completed, total))
        .setProgress(total.coerceAtLeast(1), completed, false)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(openAppPendingIntent())
        .addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            getString(R.string.notif_action_cancel),
            cancelPendingIntent()
        )
        .build()

    private fun postCompleteNotification(saved: Int, skipped: Int, failed: Int) {
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.notif_complete_title))
            .setContentText(getString(R.string.notif_complete_body, saved, skipped, failed))
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()
        notificationManager.notify(COMPLETE_NOTIFICATION_ID, notif)
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPendingIntent(): PendingIntent {
        val intent = Intent(this, ImageDownloadService::class.java).apply {
            action = ACTION_CANCEL
        }
        return PendingIntent.getService(
            this,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "imagegrab_downloads"
        const val NOTIFICATION_ID = 4201
        const val COMPLETE_NOTIFICATION_ID = 4202
        const val ACTION_START = "io.github.amirgamet1144.imagegrab.action.START_BATCH_DOWNLOAD"
        const val ACTION_CANCEL = "io.github.amirgamet1144.imagegrab.action.CANCEL_BATCH_DOWNLOAD"
    }
}
