package io.github.amirgamet1144.imagegrab

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import io.github.amirgamet1144.imagegrab.data.extraction.HeadlessWebViewExtractor
import io.github.amirgamet1144.imagegrab.data.extraction.ImageExtractor
import io.github.amirgamet1144.imagegrab.data.extraction.SpriteCropHelper
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.domain.model.DownloadConfig
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.ImageSourceType
import io.github.amirgamet1144.imagegrab.service.DownloadCoordinator
import io.github.amirgamet1144.imagegrab.ui.theme.ImageGrabTheme
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import io.github.amirgamet1144.imagegrab.util.ProvideAppLocale

class QuickGrabActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sharedText = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)
        } else null
        val sharedUrl = UrlUtils.extractFirstUrlFromText(sharedText) ?: UrlUtils.normalizeInputUrl(sharedText.orEmpty())

        val app = application as ImageGrabApp

        setContent {
            val prefs by app.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = io.github.amirgamet1144.imagegrab.domain.model.AppPreferences()
            )

            ProvideAppLocale(language = prefs.language) {
                ImageGrabTheme(
                    visualStyle = prefs.visualStyle,
                    themeMode = prefs.themeMode,
                    oledTrueBlack = prefs.oledTrueBlack,
                    dynamicColor = prefs.dynamicColor,
                    language = prefs.language
                ) {
                    QuickGrabOverlayContent(
                        sharedUrl = sharedUrl,
                        prefs = prefs,
                        onDismiss = { finish() },
                        onExpandFull = { targetUrl ->
                            val launch = Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(MainActivity.EXTRA_SHARED_URL, targetUrl)
                            }
                            runCatching { startActivity(launch) }
                            finish()
                        },
                        onDownloadAll = { projectName, images ->
                            DownloadCoordinator.enqueueBatch(
                                context = this,
                                images = images,
                                config = DownloadConfig(
                                    projectName = UrlUtils.sanitizeFolderName(projectName, "QuickGrab"),
                                    baseFolderDisplay = prefs.baseFolderDisplay,
                                    customBaseFolderUri = prefs.customBaseFolderUri,
                                    qualityPreset = prefs.defaultQualityPreset,
                                    maxWidth = prefs.defaultMaxWidth,
                                    outputFormat = prefs.defaultOutputFormat,
                                    skipDuplicates = prefs.skipDuplicates,
                                    exportAsZip = prefs.exportZipByDefault,
                                    concurrentDownloads = prefs.concurrentDownloads,
                                    downloadDelayMs = prefs.downloadDelayMs,
                                    useForegroundService = prefs.useForegroundService
                                )
                            )
                            finish()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickGrabOverlayContent(
    sharedUrl: String?,
    prefs: io.github.amirgamet1144.imagegrab.domain.model.AppPreferences,
    onDismiss: () -> Unit,
    onExpandFull: (String) -> Unit,
    onDownloadAll: (projectName: String, images: List<ExtractedImage>) -> Unit
) {
    val tokens = LocalStyleTokens.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val extractor = remember { ImageExtractor() }

    var isScanning by remember { mutableStateOf(true) }
    var pageTitle by remember { mutableStateOf(sharedUrl?.let { UrlUtils.extractDomain(it) }.orEmpty()) }
    var images by remember { mutableStateOf<List<ExtractedImage>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sharedUrl) {
        if (sharedUrl.isNullOrBlank()) {
            isScanning = false
            errorMessage = "INVALID_URL"
            return@LaunchedEffect
        }
        io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider.currentPrefs = prefs
        isScanning = true
        val html = extractor.fetchHtml(sharedUrl, prefs = prefs)
        var list = emptyList<ExtractedImage>()
        if (!html.isNullOrBlank()) {
            val parsed = extractor.parseDocument(html, sharedUrl, prefs = prefs)
            pageTitle = parsed.pageTitle
            list = parsed.images.filterNot { prefs.hideTrackingPixels && it.isTrackingPixel }
        }
        if (prefs.autoJsFallback && list.size < 2) {
            val js = HeadlessWebViewExtractor.extractViaWebView(
                context = context,
                url = sharedUrl,
                jsWaitTimeMs = prefs.jsWaitTimeMs
            )
            if (js.isNotEmpty()) {
                val jsImgs = extractor.fromJsCandidates(js, sharedUrl, ImageSourceType.JS_WEBVIEW)
                list = extractor.mergeUniqueImages(list, jsImgs)
                    .filterNot { prefs.hideTrackingPixels && it.isTrackingPixel }
            }
        }
        images = list
        isScanning = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.quick_grab_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (!sharedUrl.isNullOrBlank()) {
                            Text(
                                text = sharedUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.content_desc_close))
                    }
                }

                when {
                    isScanning -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.quick_grab_scanning),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    errorMessage != null -> {
                        Text(
                            text = stringResource(R.string.error_invalid_url),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    images.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.scan_empty_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.scan_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    else -> {
                        Text(
                            text = stringResource(R.string.scan_complete_summary, images.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val context = LocalContext.current
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            itemsIndexed(
                                items = images.take(10),
                                key = { idx, img -> "${img.id}_${img.cropRect?.cacheKey ?: "full"}_$idx" }
                            ) { _, img ->
                                val req = remember(img.previewUrl, img.cropRect, img.referer) {
                                    SpriteCropHelper.buildImageRequest(
                                        context = context,
                                        imageUrl = img.previewUrl,
                                        cropRect = img.cropRect,
                                        referer = img.referer,
                                        isThumbnail = true
                                    )
                                }
                                AsyncImage(
                                    model = req,
                                    contentDescription = img.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!sharedUrl.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = { onExpandFull(sharedUrl) },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.quick_grab_expand))
                        }
                    }
                    if (images.isNotEmpty()) {
                        Button(
                            onClick = { onDownloadAll(pageTitle, images) },
                            shape = RoundedCornerShape(tokens.buttonCorner),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.quick_grab_download_now, images.size))
                        }
                    }
                }
            }
        }
    }
}
