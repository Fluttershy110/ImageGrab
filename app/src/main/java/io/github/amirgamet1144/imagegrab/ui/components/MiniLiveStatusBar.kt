package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueItemStatus
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueState
import io.github.amirgamet1144.imagegrab.domain.model.DownloadProgressState
import io.github.amirgamet1144.imagegrab.domain.model.ScanPhase
import io.github.amirgamet1144.imagegrab.domain.model.ScanState

@Composable
fun MiniLiveStatusBar(
    scanState: ScanState,
    downloadProgress: DownloadProgressState,
    queueState: BatchQueueState,
    onOpenGallery: () -> Unit,
    onOpenQueue: () -> Unit,
    onToggleQueuePause: () -> Unit,
    onPauseScan: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showQueue = queueState.isRunning || queueState.isPaused
    val showDownload = downloadProgress.isRunning && !showQueue
    val showScan = scanState is ScanState.Scanning && !showQueue && !showDownload
    val visible = showQueue || showDownload || showScan

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        val (titleText, subtitleText, progress, onTap) = when {
            showQueue -> {
                val active = queueState.items.firstOrNull { it.id == queueState.activeItemId }
                val done = queueState.completedCount + queueState.failedCount
                val total = queueState.items.size.coerceAtLeast(1)
                val frac = if (active != null && active.totalImages > 0) {
                    (active.downloadedImages.toFloat() / active.totalImages.coerceAtLeast(1)).coerceIn(0f, 1f)
                } else {
                    (done.toFloat() / total).coerceIn(0f, 1f)
                }
                val title = if (queueState.isPaused) {
                    stringResource(R.string.mini_bar_queue_paused, done, total)
                } else {
                    stringResource(R.string.mini_bar_queue_running, done, total)
                }
                val sub = when (active?.status) {
                    BatchQueueItemStatus.SCANNING -> stringResource(R.string.queue_status_scanning)
                    BatchQueueItemStatus.DOWNLOADING -> stringResource(
                        R.string.mini_bar_dl_count,
                        active.downloadedImages,
                        active.totalImages
                    )
                    else -> queueState.statusText
                }
                MiniBarModel(title, sub, frac, onOpenQueue)
            }
            showDownload -> {
                val frac = if (downloadProgress.totalCount > 0) {
                    (downloadProgress.completedCount.toFloat() / downloadProgress.totalCount).coerceIn(0f, 1f)
                } else -1f
                MiniBarModel(
                    title = stringResource(
                        R.string.mini_bar_dl_count,
                        downloadProgress.completedCount,
                        downloadProgress.totalCount
                    ),
                    subtitle = downloadProgress.currentFile.ifBlank { downloadProgress.projectName },
                    progress = frac,
                    onClick = onOpenGallery
                )
            }
            else -> {
                val scan = scanState as? ScanState.Scanning ?: return@AnimatedVisibility
                val title = when {
                    scan.phase == ScanPhase.DEEP_SCANNING && scan.totalPages > 0 ->
                        stringResource(
                            R.string.mini_bar_scanning_progress,
                            scan.currentPage,
                            scan.totalPages,
                            scan.foundSoFar
                        )
                    scan.phase == ScanPhase.JS_FALLBACK -> stringResource(R.string.scan_js_fallback)
                    scan.phase == ScanPhase.RESOLVING_ORIGINALS -> stringResource(R.string.scan_resolving)
                    else -> stringResource(R.string.active_scan_banner_generic)
                }
                val frac = if (scan.phase == ScanPhase.DEEP_SCANNING && scan.totalPages > 0) {
                    (scan.currentPage.toFloat() / scan.totalPages.coerceAtLeast(1)).coerceIn(0f, 1f)
                } else -1f
                MiniBarModel(
                    title = title,
                    subtitle = stringResource(R.string.mini_bar_tap_open),
                    progress = frac,
                    onClick = onOpenGallery
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clickable { onTap() }
                .testTag("mini_live_status_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (showScan) Icons.Rounded.TravelExplore else Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (subtitleText.isNotBlank()) {
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (showQueue) {
                        IconButton(onClick = onToggleQueuePause) {
                            Icon(
                                imageVector = if (queueState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = stringResource(
                                    if (queueState.isPaused) R.string.queue_resume else R.string.queue_pause
                                ),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    } else if (showScan && onPauseScan != null && (scanState as? ScanState.Scanning)?.phase == ScanPhase.DEEP_SCANNING) {
                        IconButton(
                            onClick = onPauseScan,
                            modifier = Modifier.testTag("mini_bar_pause_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = stringResource(R.string.scan_pause),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                if (progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    )
                }
                Spacer(Modifier.height(0.dp))
            }
        }
    }
}

private data class MiniBarModel(
    val title: String,
    val subtitle: String,
    val progress: Float,
    val onClick: () -> Unit
)
