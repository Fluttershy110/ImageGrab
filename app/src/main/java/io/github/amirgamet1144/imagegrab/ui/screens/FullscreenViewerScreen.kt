package io.github.amirgamet1144.imagegrab.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.download.SingleDownloadResult
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect
import io.github.amirgamet1144.imagegrab.ui.components.LiquidGlassSurface
import io.github.amirgamet1144.imagegrab.ui.components.liquidGlassBackdrop
import io.github.amirgamet1144.imagegrab.ui.components.rememberLiquidGlassParams
import io.github.amirgamet1144.imagegrab.ui.components.rememberLiquidGlassState
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullscreenViewerScreen(
    images: List<ExtractedImage>,
    initialIndex: Int,
    onClose: () -> Unit,
    onSplitImage: (ExtractedImage) -> Unit,
    onDownloadSingle: suspend (ExtractedImage, Boolean) -> SingleDownloadResult,
    onToggleSelection: (String) -> Unit = {}
) {
    BackHandler { onClose() }
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(images.isEmpty()) {
        if (images.isEmpty()) {
            currentOnClose()
        }
    }
    if (images.isEmpty()) {
        return
    }

    val safeStart = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart) { images.size }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalStyleTokens.current
    val viewerGlassState = rememberLiquidGlassState()
    var showMetadata by remember { mutableStateOf(false) }

    val safePage = pagerState.currentPage.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    val currentImage = images.getOrNull(safePage) ?: return
    val prevImage = images.getOrNull(safePage - 1)
    val nextImage = images.getOrNull(safePage + 1)
    val totalSelectedCount = remember(images) { images.count { it.isSelected } }
    val urlCopiedMsg = stringResource(R.string.toast_url_copied)
    val saveFailedMsg = stringResource(R.string.toast_save_failed)
    var currentIsStrip by remember(currentImage.id) { mutableStateOf(false) }

    val dragOffsetY = remember { Animatable(0f) }
    var dragJob by remember { mutableStateOf<Job?>(null) }
    var activeScale by remember { mutableFloatStateOf(1f) }
    var isDismissing by remember { mutableStateOf(false) }
    val latestActiveScale by rememberUpdatedState(activeScale)
    val latestIsDismissing by rememberUpdatedState(isDismissing)
    val viewerBlurEnabled = tokens.isGlass && activeScale <= 1.05f

    LaunchedEffect(pagerState.currentPage) {
        activeScale = 1f
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val containerHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(480f)
        val dismissThresholdPx = min(containerHeightPx * 0.22f, with(density) { 130.dp.toPx() })
        val fadeDistancePx = (containerHeightPx * 0.55f).coerceAtLeast(320f)
        val exitDistancePx = containerHeightPx * 0.92f
        val flingVelocityPx = with(density) { 680.dp.toPx() }

        val dismissProgress = (dragOffsetY.value / fadeDistancePx).coerceIn(0f, 1f)
        val backdropAlpha = (1f - dismissProgress * 0.80f).coerceIn(0f, 1f)
        val imageDismissScale = (1f - dismissProgress * 0.24f).coerceIn(0.74f, 1f)
        val chromeAlpha = (1f - dismissProgress * 2.4f).coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = backdropAlpha))
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(dismissThresholdPx, exitDistancePx, flingVelocityPx) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        if (latestActiveScale > 1.05f || latestIsDismissing) return@awaitEachGesture

                        var totalDx = 0f
                        var totalDy = 0f
                        var draggingDismiss = false
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val pressedChanges = event.changes.filter { it.pressed }
                            // Yield immediately to pinch-to-zoom if a second finger touches down
                            if (pressedChanges.size >= 2 || latestActiveScale > 1.05f) {
                                if (draggingDismiss) {
                                    draggingDismiss = false
                                    dragJob?.cancel()
                                    dragJob = scope.launch {
                                        dragOffsetY.animateTo(
                                            0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                                return@awaitEachGesture
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            if (!change.pressed) {
                                if (draggingDismiss) {
                                    change.consume()
                                    val velocityY = velocityTracker.calculateVelocity().y
                                    val shouldDismiss = dragOffsetY.value >= dismissThresholdPx ||
                                        (dragOffsetY.value > touchSlop * 2f && velocityY >= flingVelocityPx)
                                    dragJob?.cancel()
                                    if (shouldDismiss) {
                                        isDismissing = true
                                        dragJob = scope.launch {
                                            dragOffsetY.animateTo(
                                                targetValue = exitDistancePx,
                                                animationSpec = tween(durationMillis = 190)
                                            )
                                            currentOnClose()
                                        }
                                    } else {
                                        dragJob = scope.launch {
                                            dragOffsetY.animateTo(
                                                0f,
                                                animationSpec = spring(
                                                    dampingRatio = 0.78f,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    }
                                }
                                break
                            }

                            val delta = change.positionChange()
                            if (!draggingDismiss) {
                                totalDx += delta.x
                                totalDy += delta.y
                                // Claim ONLY unmistakable downward single-finger drags
                                if (totalDy > touchSlop && totalDy > abs(totalDx) * 1.2f) {
                                    draggingDismiss = true
                                    dragJob?.cancel()
                                    change.consume()
                                    val next = (dragOffsetY.value + totalDy).coerceAtLeast(0f)
                                    dragJob = scope.launch { dragOffsetY.snapTo(next) }
                                } else if (abs(totalDx) > touchSlop && abs(totalDx) >= abs(totalDy)) {
                                    // Horizontal paging gesture — stop intercepting immediately
                                    return@awaitEachGesture
                                }
                            } else {
                                change.consume()
                                val next = (dragOffsetY.value + delta.y).coerceAtLeast(0f)
                                dragJob?.cancel()
                                dragJob = scope.launch { dragOffsetY.snapTo(next) }
                            }
                        }
                    }
                }
        ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = activeScale <= 1.05f && dragOffsetY.value < 8f,
            key = { page -> images.getOrNull(page)?.let { "${it.id}_${it.cropRect?.cacheKey ?: "full"}" } ?: page },
            modifier = Modifier
                .fillMaxSize()
                .liquidGlassBackdrop(viewerGlassState, enabled = viewerBlurEnabled)
                .graphicsLayer {
                    translationY = dragOffsetY.value
                    scaleX = imageDismissScale
                    scaleY = imageDismissScale
                }
        ) { page ->
            val img = images.getOrNull(page) ?: return@HorizontalPager
            ZoomableImage(
                imageId = img.id,
                imageUrl = img.url,
                fallbackThumbnailUrl = img.fallbackThumbnailUrl,
                referer = img.referer,
                cropRect = img.cropRect,
                contentDesc = img.altText.ifBlank { img.filename },
                onScaleChanged = { newScale ->
                    if (page == pagerState.currentPage) {
                        activeScale = newScale
                    }
                },
                onOpenBrowser = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(img.url)))
                    }
                },
                onDirectDownloadTest = {
                    onDownloadSingle(img, true)
                },
                onDimensionsDetected = { w, h ->
                    if (page == pagerState.currentPage && !img.isSpriteTile && w > 0 && h > 0) {
                        val ratio = w.toFloat() / h.toFloat()
                        currentIsStrip = ratio >= 2.6f || ratio <= 0.36f
                    }
                }
            )
        }
        }

        val viewerPillGlass = rememberLiquidGlassParams(
            baseTintLight = Color(0xFF14181A),
            baseTintDark = Color(0xFF101214),
            cornerRadiusDp = 999.dp,
            extraBorderColor = Color.White.copy(alpha = 0.22f),
            borderWidth = 0.75.dp,
            alphaOverride = (tokens.glassSurfaceAlpha * 0.72f).coerceIn(0.45f, 0.78f),
            minBlurDp = 12f,
            maxBlurDp = 24f
        )
        val viewerSheetGlass = rememberLiquidGlassParams(
            baseTintLight = Color(0xFF121517),
            baseTintDark = Color(0xFF0E1012),
            cornerRadiusDp = tokens.sheetCorner,
            extraBorderColor = Color.White.copy(alpha = 0.16f),
            borderWidth = 0.75.dp,
            alphaOverride = (tokens.glassSurfaceAlpha * 0.84f).coerceIn(0.56f, 0.86f),
            minBlurDp = 14f,
            maxBlurDp = 28f
        )
        val selectPillScale by animateFloatAsState(
            targetValue = if (currentImage.isSelected) 1.05f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "viewer_select_scale"
        )

        // Top overlay bar (real Liquid Glass pills + Select/Deselect pill with live selected count badge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .graphicsLayer { alpha = chromeAlpha }
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LiquidGlassSurface(
                shape = RoundedCornerShape(999.dp),
                glassState = viewerGlassState,
                params = viewerPillGlass,
                enableBlur = viewerBlurEnabled
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.content_desc_close),
                        tint = Color.White
                    )
                }
            }

            // Center page counter
            LiquidGlassSurface(
                shape = RoundedCornerShape(999.dp),
                glassState = viewerGlassState,
                params = viewerPillGlass,
                enableBlur = viewerBlurEnabled
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            // In-viewer Select / Deselect checkbox pill with live selected count badge (min 48dp touch height)
            LiquidGlassSurface(
                shape = RoundedCornerShape(999.dp),
                glassState = viewerGlassState,
                params = viewerPillGlass.copy(
                    tintColor = if (currentImage.isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                    } else {
                        viewerPillGlass.tintColor
                    },
                    borderColor = if (currentImage.isSelected) {
                        Color.White.copy(alpha = 0.52f)
                    } else {
                        viewerPillGlass.borderColor
                    }
                ),
                enableBlur = viewerBlurEnabled,
                modifier = Modifier
                    .height(48.dp)
                    .graphicsLayer {
                        scaleX = selectPillScale
                        scaleY = selectPillScale
                    }
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSelection(currentImage.id)
                    }
                    .testTag("viewer_select_pill")
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (currentImage.isSelected) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = stringResource(R.string.content_desc_toggle_selection),
                        tint = if (currentImage.isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(
                            if (currentImage.isSelected) R.string.viewer_selected else R.string.viewer_select
                        ),
                        color = if (currentImage.isSelected) MaterialTheme.colorScheme.onPrimary else Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                    if (totalSelectedCount > 0) {
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (currentImage.isSelected) {
                                        Color.White.copy(alpha = 0.24f)
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                                    },
                                    shape = CircleShape
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = totalSelectedCount.toString(),
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            LiquidGlassSurface(
                shape = RoundedCornerShape(999.dp),
                glassState = viewerGlassState,
                params = viewerPillGlass,
                enableBlur = viewerBlurEnabled
            ) {
                IconButton(onClick = { showMetadata = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.viewer_metadata),
                        tint = Color.White
                    )
                }
            }
        }

        // Bottom controls (real Liquid Glass frosted sheet with comparison hint + Skip / Keep actions)
        val sheetShape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner)
        LiquidGlassSurface(
            shape = sheetShape,
            glassState = viewerGlassState,
            params = viewerSheetGlass,
            enableBlur = viewerBlurEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = chromeAlpha }
                .align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact previous / next comparison hint + quick jump buttons
                if (images.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val prevHint = prevImage?.let { p ->
                            p.dimensionText ?: p.format.label
                        }
                        Surface(
                            onClick = {
                                if (prevImage != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch { pagerState.animateScrollToPage(safePage - 1) }
                                }
                            },
                            enabled = prevImage != null,
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = if (prevImage != null) 0.12f else 0.04f),
                            border = BorderStroke(0.5.dp, Color.White.copy(alpha = if (prevImage != null) 0.18f else 0.06f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.NavigateBefore,
                                    contentDescription = stringResource(R.string.viewer_compare_prev),
                                    tint = Color.White.copy(alpha = if (prevImage != null) 0.9f else 0.3f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = prevHint ?: stringResource(R.string.viewer_compare_prev),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = Color.White.copy(alpha = if (prevImage != null) 0.85f else 0.3f),
                                    maxLines = 1
                                )
                            }
                        }

                        // Quick Skip / Keep actions for fast triage
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (currentImage.isSelected) {
                                        onToggleSelection(currentImage.id)
                                    }
                                    if (nextImage != null) {
                                        scope.launch { pagerState.animateScrollToPage(safePage + 1) }
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("viewer_skip_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ThumbDownOffAlt,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.viewer_skip),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!currentImage.isSelected) {
                                        onToggleSelection(currentImage.id)
                                    }
                                    if (nextImage != null) {
                                        scope.launch { pagerState.animateScrollToPage(safePage + 1) }
                                    }
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.36f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("viewer_keep_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ThumbUpOffAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.viewer_keep),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        val nextHint = nextImage?.let { n ->
                            n.dimensionText ?: n.format.label
                        }
                        Surface(
                            onClick = {
                                if (nextImage != null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch { pagerState.animateScrollToPage(safePage + 1) }
                                }
                            },
                            enabled = nextImage != null,
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = if (nextImage != null) 0.12f else 0.04f),
                            border = BorderStroke(0.5.dp, Color.White.copy(alpha = if (nextImage != null) 0.18f else 0.06f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = nextHint ?: stringResource(R.string.viewer_compare_next),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = Color.White.copy(alpha = if (nextImage != null) 0.85f else 0.3f),
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.NavigateNext,
                                    contentDescription = stringResource(R.string.viewer_compare_next),
                                    tint = Color.White.copy(alpha = if (nextImage != null) 0.9f else 0.3f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                if (currentIsStrip && !currentImage.isSpriteTile) {
                    Surface(
                        onClick = { onSplitImage(currentImage) },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCut,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.strip_detected_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Text(
                    text = currentImage.filename,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            scope.launch {
                                when (val res = onDownloadSingle(currentImage, true)) {
                                    is SingleDownloadResult.Saved -> Toast.makeText(
                                        context,
                                        context.getString(R.string.toast_saved_single, res.displayPath),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    is SingleDownloadResult.QueuedDownloadManager -> Toast.makeText(
                                        context,
                                        context.getString(R.string.toast_download_started),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    else -> Toast.makeText(context, saveFailedMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(tokens.buttonCorner),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.viewer_download_original))
                    }

                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                when (val res = onDownloadSingle(currentImage, false)) {
                                    is SingleDownloadResult.Saved -> Toast.makeText(
                                        context,
                                        context.getString(R.string.toast_saved_single, res.displayPath),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    else -> Toast.makeText(context, saveFailedMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(tokens.buttonCorner),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        )
                    ) {
                        Text(stringResource(R.string.viewer_download_preset))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = { onSplitImage(currentImage) }) {
                        Icon(
                            Icons.Rounded.ContentCut,
                            contentDescription = stringResource(R.string.btn_split_strip),
                            tint = if (currentIsStrip) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(currentImage.url))
                        Toast.makeText(context, urlCopiedMsg, Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.viewer_copy_url),
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, currentImage.url)
                        }
                        runCatching { context.startActivity(Intent.createChooser(send, currentImage.filename)) }
                    }) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.viewer_share),
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentImage.url)))
                        }
                    }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.viewer_open_browser),
                            tint = Color.White
                        )
                    }
                }
            }
        }
        }
    }

    if (showMetadata) {
        ModalBottomSheet(
            onDismissRequest = { showMetadata = false },
            shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.viewer_metadata), style = MaterialTheme.typography.headlineSmall)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MetaRow(stringResource(R.string.meta_filename), currentImage.filename)
                MetaRow(stringResource(R.string.meta_format), currentImage.format.label)
                MetaRow(
                    stringResource(R.string.meta_dimensions),
                    currentImage.dimensionText ?: stringResource(R.string.unknown_size)
                )
                currentImage.cropRect?.let { crop ->
                    MetaRow(stringResource(R.string.meta_crop_region), crop.formatLabel())
                }
                UrlUtils.formatBytes(currentImage.fileSizeBytes)?.let { sizeStr ->
                    MetaRow(stringResource(R.string.meta_file_size), sizeStr)
                }
                MetaRow(stringResource(R.string.meta_source), currentImage.sourceType.name)
                if (currentImage.altText.isNotBlank()) {
                    MetaRow(stringResource(R.string.meta_alt), currentImage.altText)
                }
                MetaRow(stringResource(R.string.meta_url), currentImage.url)
                currentImage.pageUrl?.let { MetaRow(stringResource(R.string.meta_page_url), it) }
            }
        }
    }
}

@Composable
private fun ZoomableImage(
    imageId: String,
    imageUrl: String,
    fallbackThumbnailUrl: String?,
    referer: String?,
    cropRect: SpriteCropRect?,
    contentDesc: String,
    onOpenBrowser: () -> Unit,
    onDirectDownloadTest: suspend () -> SingleDownloadResult,
    onDimensionsDetected: (Int, Int) -> Unit,
    onScaleChanged: (Float) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scale by remember(imageId) { mutableFloatStateOf(1f) }
    var offset by remember(imageId) { mutableStateOf(Offset.Zero) }
    var containerSize by remember(imageId) { mutableStateOf(IntSize.Zero) }
    var retryNonce by remember(imageId) { mutableIntStateOf(0) }
    var isLoading by remember(imageId, retryNonce) { mutableStateOf(true) }
    var isError by remember(imageId, retryNonce) { mutableStateOf(false) }
    var errorDetail by remember(imageId, retryNonce) { mutableStateOf<String?>(null) }
    var directTestStatus by remember(imageId) { mutableStateOf<String?>(null) }
    var directTesting by remember(imageId) { mutableStateOf(false) }

    val latestScale by rememberUpdatedState(scale)
    val latestOffset by rememberUpdatedState(offset)
    val latestContainerSize by rememberUpdatedState(containerSize)
    val latestOnScaleChanged by rememberUpdatedState(onScaleChanged)

    val strategyIndex = retryNonce % 3
    val safeFallbackUrl = fallbackThumbnailUrl?.takeIf { it.isNotBlank() && it != imageUrl }
    val hasDistinctFallback = safeFallbackUrl != null
    val targetUrl = if (strategyIndex == 2 && safeFallbackUrl != null) safeFallbackUrl else imageUrl
    val includeReferer = when (strategyIndex) {
        1 -> false
        2 -> hasDistinctFallback
        else -> true
    }

    val request = remember(targetUrl, cropRect, referer, retryNonce, includeReferer) {
        SpriteCropHelper.buildImageRequest(
            context = context,
            imageUrl = targetUrl,
            cropRect = if (strategyIndex == 2 && hasDistinctFallback) null else cropRect,
            referer = referer,
            isThumbnail = false,
            retryNonce = retryNonce,
            bypassCache = retryNonce > 0,
            includeReferer = includeReferer
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(imageId) {
                detectTapGestures(
                    onDoubleTap = {
                        if (latestScale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                            latestOnScaleChanged(1f)
                        } else {
                            scale = 2.5f
                            offset = Offset.Zero
                            latestOnScaleChanged(2.5f)
                        }
                    }
                )
            }
            .pointerInput(imageId) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val isMultiTouch = pointerCount >= 2
                        val isZoomed = latestScale > 1.02f
                        // Only consume when pinching or panning a zoomed image; leave 1x single-finger swipes
                        // completely untouched for HorizontalPager and swipe-down-to-dismiss.
                        if (isMultiTouch || isZoomed) {
                            val zoomChange = if (isMultiTouch) event.calculateZoom() else 1f
                            val panChange = event.calculatePan()
                            val newScale = (latestScale * zoomChange).coerceIn(1f, 5f)
                            scale = newScale
                            latestOnScaleChanged(newScale)
                            offset = if (newScale > 1.02f) {
                                val maxX = (latestContainerSize.width * (newScale - 1f)) / 2f
                                val maxY = (latestContainerSize.height * (newScale - 1f)) / 2f
                                val next = latestOffset + panChange
                                Offset(
                                    x = next.x.coerceIn(-maxX, maxX),
                                    y = next.y.coerceIn(-maxY, maxY)
                                )
                            } else {
                                Offset.Zero
                            }
                            event.changes.forEach { change ->
                                if (change.pressed) {
                                    change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = request,
            contentDescription = contentDesc,
            contentScale = ContentScale.Fit,
            onLoading = {
                isLoading = true
                isError = false
                errorDetail = null
            },
            onError = { state ->
                isLoading = false
                isError = true
                errorDetail = SpriteCropHelper.formatImageLoadError(state.result.throwable)
            },
            onSuccess = { state ->
                isLoading = false
                isError = false
                errorDetail = null
                onDimensionsDetected(state.result.drawable.intrinsicWidth, state.result.drawable.intrinsicHeight)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )

        if (isLoading && !isError) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(36.dp)
                )
                val hintRes = when (strategyIndex) {
                    1 -> R.string.image_retry_no_referer
                    2 -> if (hasDistinctFallback) R.string.image_retry_fallback_thumb else null
                    else -> null
                }
                if (retryNonce > 0 && hintRes != null) {
                    Text(
                        text = stringResource(hintRes),
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        if (isError) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = stringResource(R.string.image_load_failed),
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = stringResource(R.string.image_load_failed),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall
                )
                errorDetail?.takeIf { it.isNotBlank() }?.let { detail ->
                    Text(
                        text = stringResource(R.string.viewer_error_detail, detail),
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = { retryNonce++ },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.2f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.scan_retry))
                    }
                    FilledTonalButton(
                        onClick = onOpenBrowser,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.viewer_open_browser))
                    }
                }
                FilledTonalButton(
                    enabled = !directTesting,
                    onClick = {
                        directTesting = true
                        directTestStatus = null
                        scope.launch {
                            val result = onDirectDownloadTest()
                            directTesting = false
                            directTestStatus = when (result) {
                                is SingleDownloadResult.Saved -> context.getString(R.string.toast_saved_single, result.displayPath)
                                is SingleDownloadResult.QueuedDownloadManager -> context.getString(R.string.toast_download_started)
                                is SingleDownloadResult.Failed -> context.getString(R.string.viewer_error_detail, result.reason)
                                SingleDownloadResult.SkippedDuplicate -> context.getString(R.string.download_summary_skipped)
                            }
                        }
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White
                    )
                ) {
                    if (directTesting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.viewer_direct_download_test))
                }
                directTestStatus?.takeIf { it.isNotBlank() }?.let { statusText ->
                    Text(
                        text = statusText,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
