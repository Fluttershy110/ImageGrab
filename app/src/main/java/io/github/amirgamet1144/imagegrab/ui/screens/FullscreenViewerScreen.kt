package io.github.amirgamet1144.imagegrab.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.download.SingleDownloadResult
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullscreenViewerScreen(
    images: List<ExtractedImage>,
    initialIndex: Int,
    onClose: () -> Unit,
    onSplitImage: (ExtractedImage) -> Unit,
    onDownloadSingle: suspend (ExtractedImage, Boolean) -> SingleDownloadResult
) {
    BackHandler { onClose() }
    if (images.isEmpty()) {
        onClose()
        return
    }

    val safeStart = initialIndex.coerceIn(0, images.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart) { images.size }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val tokens = LocalStyleTokens.current
    var showMetadata by remember { mutableStateOf(false) }

    val safePage = pagerState.currentPage.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    val currentImage = images.getOrNull(safePage) ?: return
    val urlCopiedMsg = stringResource(R.string.toast_url_copied)
    val saveFailedMsg = stringResource(R.string.toast_save_failed)
    var currentIsStrip by remember(currentImage.id) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            key = { page -> images.getOrNull(page)?.let { "${it.id}_${it.cropRect?.cacheKey ?: "full"}" } ?: page },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val img = images.getOrNull(page) ?: return@HorizontalPager
            ZoomableImage(
                imageId = img.id,
                imageUrl = img.url,
                fallbackThumbnailUrl = img.fallbackThumbnailUrl,
                referer = img.referer,
                cropRect = img.cropRect,
                contentDesc = img.altText.ifBlank { img.filename },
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

        // Top overlay bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.56f)
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.content_desc_close),
                        tint = Color.White
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.56f)
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / ${images.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.56f)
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

        // Bottom controls
        Surface(
            color = Color.Black.copy(alpha = 0.72f),
            shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
    onDimensionsDetected: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scale by remember(imageId) { mutableFloatStateOf(1f) }
    var offset by remember(imageId) { mutableStateOf(Offset.Zero) }
    var retryNonce by remember(imageId) { mutableIntStateOf(0) }
    var isLoading by remember(imageId, retryNonce) { mutableStateOf(true) }
    var isError by remember(imageId, retryNonce) { mutableStateOf(false) }
    var errorDetail by remember(imageId, retryNonce) { mutableStateOf<String?>(null) }
    var directTestStatus by remember(imageId) { mutableStateOf<String?>(null) }
    var directTesting by remember(imageId) { mutableStateOf(false) }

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
            .pointerInput(imageId) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(imageId) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = newScale
                    offset = if (newScale > 1f) {
                        offset + pan
                    } else {
                        Offset.Zero
                    }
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
