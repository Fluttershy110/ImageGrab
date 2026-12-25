package io.github.amirgamet1144.imagegrab.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueItemStatus
import io.github.amirgamet1144.imagegrab.domain.model.BatchQueueState
import io.github.amirgamet1144.imagegrab.domain.model.DownloadProgressState
import io.github.amirgamet1144.imagegrab.domain.model.ScanPhase
import io.github.amirgamet1144.imagegrab.domain.model.ScanState
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

/**
 * Dynamic Island-style floating progress capsule.
 * Compact state: animated progress ring, subtle pulse indicator, concise tabular status text.
 * Expanded state (on tap): Pause/Resume, Stop/Cancel, and Open Gallery/Queue actions.
 */
@Composable
fun DynamicIslandCapsule(
    scanState: ScanState,
    downloadProgress: DownloadProgressState,
    queueState: BatchQueueState,
    isTopPosition: Boolean,
    onOpenGallery: () -> Unit,
    onOpenQueue: () -> Unit,
    onToggleQueuePause: () -> Unit,
    onPauseScan: () -> Unit,
    onCancelScan: () -> Unit,
    onCancelDownload: () -> Unit,
    onCancelQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalStyleTokens.current
    val showQueue = queueState.isRunning || queueState.isPaused
    val showDownload = downloadProgress.isRunning && !showQueue
    val showScan = scanState is ScanState.Scanning && !showQueue && !showDownload
    val visible = showQueue || showDownload || showScan
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) expanded = false
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = tokens.springDamping, stiffness = tokens.springStiffness),
            initialOffsetY = { if (isTopPosition) -it else it }
        ) + fadeIn(tween(180)) + scaleIn(initialScale = 0.88f),
        exit = slideOutVertically(
            targetOffsetY = { if (isTopPosition) -it else it }
        ) + fadeOut(tween(160)) + scaleOut(targetScale = 0.9f),
        modifier = modifier
            .fillMaxWidth()
            .then(if (isTopPosition) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = 16.dp, vertical = if (isTopPosition) 8.dp else 6.dp)
    ) {
        val model = when {
            showQueue -> {
                val active = queueState.items.firstOrNull { it.id == queueState.activeItemId }
                val done = queueState.completedCount + queueState.failedCount
                val total = queueState.items.size.coerceAtLeast(1)
                val frac = if (active != null && active.totalImages > 0) {
                    (active.downloadedImages.toFloat() / active.totalImages.coerceAtLeast(1)).coerceIn(0f, 1f)
                } else {
                    (done.toFloat() / total).coerceIn(0f, 1f)
                }
                val compactLabel = "$done / $total"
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
                IslandModel(
                    compactText = compactLabel,
                    title = title,
                    subtitle = sub,
                    progress = frac,
                    isScan = false,
                    canPause = true,
                    isPaused = queueState.isPaused,
                    openLabel = stringResource(R.string.island_open_queue),
                    onOpen = onOpenQueue,
                    onPauseToggle = onToggleQueuePause,
                    onStop = onCancelQueue
                )
            }
            showDownload -> {
                val frac = if (downloadProgress.totalCount > 0) {
                    (downloadProgress.completedCount.toFloat() / downloadProgress.totalCount).coerceIn(0f, 1f)
                } else -1f
                IslandModel(
                    compactText = "${downloadProgress.completedCount} / ${downloadProgress.totalCount}",
                    title = stringResource(
                        R.string.mini_bar_dl_count,
                        downloadProgress.completedCount,
                        downloadProgress.totalCount
                    ),
                    subtitle = downloadProgress.currentFile.ifBlank { downloadProgress.projectName },
                    progress = frac,
                    isScan = false,
                    canPause = false,
                    isPaused = false,
                    openLabel = stringResource(R.string.island_open_gallery),
                    onOpen = onOpenGallery,
                    onPauseToggle = {},
                    onStop = onCancelDownload
                )
            }
            else -> {
                val scan = scanState as? ScanState.Scanning ?: return@AnimatedVisibility
                val compact = when {
                    scan.phase == ScanPhase.DEEP_SCANNING && scan.totalPages > 0 ->
                        "${scan.currentPage} / ${scan.totalPages}"
                    scan.foundSoFar > 0 ->
                        stringResource(R.string.island_found_count, scan.foundSoFar)
                    else -> stringResource(R.string.island_finding_photos)
                }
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
                IslandModel(
                    compactText = compact,
                    title = title,
                    subtitle = stringResource(R.string.mini_bar_tap_open),
                    progress = frac,
                    isScan = true,
                    canPause = scan.phase == ScanPhase.DEEP_SCANNING,
                    isPaused = false,
                    openLabel = stringResource(R.string.island_open_gallery),
                    onOpen = onOpenGallery,
                    onPauseToggle = onPauseScan,
                    onStop = onCancelScan
                )
            }
        }

        val pulseTransition = rememberInfiniteTransition(label = "island_pulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "island_pulse_alpha"
        )

        val islandBg = when {
            tokens.isGlass && tokens.isDark -> if (tokens.oledTrueBlack) Color(0xFF121314) else Color(0xFF10171A)
            tokens.isGlass -> Color(0xFF142024)
            tokens.isUltraMinimal -> MaterialTheme.colorScheme.inverseSurface
            else -> MaterialTheme.colorScheme.secondaryContainer
        }
        val islandFg = when {
            tokens.isGlass -> Color.White
            tokens.isUltraMinimal -> MaterialTheme.colorScheme.inverseOnSurface
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        }
        val islandAccent = when {
            tokens.isGlass -> if (tokens.isDark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.inversePrimary
            tokens.isUltraMinimal -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.primary
        }
        val islandShape = RoundedCornerShape(if (expanded) 26.dp else 999.dp)
        val glassState = LocalLiquidGlassState.current
        val islandGlassParams = rememberLiquidGlassParams(
            baseTintLight = Color(0xFF142024),
            baseTintDark = if (tokens.oledTrueBlack) Color(0xFF121314) else Color(0xFF10171A),
            cornerRadiusDp = if (expanded) 26.dp else 999.dp,
            extraBorderColor = Color.White.copy(alpha = 0.22f),
            borderWidth = 0.75.dp,
            alphaOverride = (tokens.glassSurfaceAlpha * 0.80f).coerceIn(0.46f, 0.86f),
            minBlurDp = 12f,
            maxBlurDp = 28f
        )

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val capsuleContainerModifier = Modifier
                .then(if (expanded) Modifier.fillMaxWidth().widthIn(max = 460.dp) else Modifier.heightIn(min = 48.dp))
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = tokens.springDamping,
                        stiffness = tokens.springStiffness
                    )
                )
                .clickable { expanded = !expanded }
                .testTag("dynamic_island_capsule")

            val capsuleInner: @Composable () -> Unit = {
                if (!expanded) {
                    // Compact pill state
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
                            if (model.progress >= 0f) {
                                val smoothProgress by animateFloatAsState(
                                    targetValue = model.progress.coerceIn(0f, 1f),
                                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                                    label = "island_ring_progress"
                                )
                                CircularProgressIndicator(
                                    progress = { smoothProgress },
                                    color = islandAccent,
                                    trackColor = islandFg.copy(alpha = 0.22f),
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = islandAccent,
                                    trackColor = islandFg.copy(alpha = 0.22f),
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .graphicsLayer { alpha = if (model.isPaused) 0.5f else pulseAlpha }
                                    .clip(CircleShape)
                                    .background(islandAccent)
                            )
                        }
                        Text(
                            text = model.compactText,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = islandFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = islandFg.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    // Expanded interactive controls state
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(islandAccent.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (model.isScan) Icons.Rounded.TravelExplore else Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = islandAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = model.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = islandFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (model.subtitle.isNotBlank()) {
                                    Text(
                                        text = model.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = islandFg.copy(alpha = 0.74f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.ExpandLess,
                                contentDescription = null,
                                tint = islandFg.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (model.progress >= 0f) {
                            val smoothBarProgress by animateFloatAsState(
                                targetValue = model.progress.coerceIn(0f, 1f),
                                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                                label = "island_bar_progress"
                            )
                            LinearProgressIndicator(
                                progress = { smoothBarProgress },
                                color = islandAccent,
                                trackColor = islandFg.copy(alpha = 0.18f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            LinearProgressIndicator(
                                color = islandAccent,
                                trackColor = islandFg.copy(alpha = 0.18f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    expanded = false
                                    model.onOpen()
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = islandAccent.copy(alpha = 0.24f),
                                    contentColor = islandFg
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("island_open_button")
                            ) {
                                Text(
                                    text = model.openLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (model.canPause) {
                                FilledTonalButton(
                                    onClick = model.onPauseToggle,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = islandFg.copy(alpha = 0.14f),
                                        contentColor = islandFg
                                    ),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("island_pause_button")
                                ) {
                                    Icon(
                                        imageVector = if (model.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = stringResource(
                                            if (model.isPaused) R.string.queue_resume else R.string.queue_pause
                                        ),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    expanded = false
                                    model.onStop()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.24f),
                                    contentColor = if (tokens.isGlass || (tokens.isUltraMinimal && !tokens.isDark)) Color(0xFFFFB4AB) else MaterialTheme.colorScheme.error
                                ),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("island_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.notif_action_cancel),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (tokens.isGlass) {
                LiquidGlassSurface(
                    shape = islandShape,
                    glassState = glassState,
                    params = islandGlassParams,
                    modifier = capsuleContainerModifier
                ) {
                    capsuleInner()
                }
            } else {
                Surface(
                    shape = islandShape,
                    color = islandBg,
                    border = if (tokens.isUltraMinimal) {
                        BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    } else null,
                    shadowElevation = if (tokens.isUltraMinimal) 2.dp else 8.dp,
                    modifier = capsuleContainerModifier
                ) {
                    capsuleInner()
                }
            }
        }
    }
}

private data class IslandModel(
    val compactText: String,
    val title: String,
    val subtitle: String,
    val progress: Float,
    val isScan: Boolean,
    val canPause: Boolean,
    val isPaused: Boolean,
    val openLabel: String,
    val onOpen: () -> Unit,
    val onPauseToggle: () -> Unit,
    val onStop: () -> Unit
)
