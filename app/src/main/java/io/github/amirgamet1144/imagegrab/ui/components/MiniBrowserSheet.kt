package io.github.amirgamet1144.imagegrab.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.extraction.HeadlessWebViewExtractor
import io.github.amirgamet1144.imagegrab.data.extraction.JsExtractedCandidate
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniBrowserSheet(
    initialUrl: String,
    onGrabImages: (pageUrl: String, pageTitle: String, candidates: List<JsExtractedCandidate>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val startUrl = remember(initialUrl) {
        UrlUtils.normalizeInputUrl(initialUrl) ?: "https://unsplash.com"
    }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var currentTitle by remember { mutableStateOf("") }
    var loadProgress by remember { mutableIntStateOf(0) }

    var rendererGone by remember { mutableStateOf(false) }
    var isDisposed by remember { mutableStateOf(false) }
    var pendingDestroyRunnable by remember { mutableStateOf<Runnable?>(null) }

    val webView = remember {
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                allowFileAccess = false
                allowContentAccess = false
                setSupportMultipleWindows(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                userAgentString = HttpClientProvider.BROWSER_USER_AGENT
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    currentUrl = url
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (url == "about:blank") return
                    currentUrl = url
                    currentTitle = view.title.orEmpty()
                    if (HttpClientProvider.currentPrefs.cookiesEnabled) {
                        val cookies = CookieManager.getInstance().getCookie(url)
                        HttpClientProvider.mergeWebViewCookies(url, cookies)
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView,
                    detail: android.webkit.RenderProcessGoneDetail
                ): Boolean {
                    rendererGone = true
                    view.post {
                        if (!isDisposed) {
                            onDismiss()
                        }
                    }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    loadProgress = newProgress
                }

                override fun onReceivedTitle(view: WebView, title: String?) {
                    if (!title.isNullOrBlank()) currentTitle = title
                }
            }
            loadUrl(startUrl)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed = true
            pendingDestroyRunnable?.let { webView.removeCallbacks(it) }
            pendingDestroyRunnable = null
            val hostFinishing = (context as? android.app.Activity)?.let { it.isFinishing || it.isDestroyed } == true
            runCatching {
                (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                webView.webChromeClient = null
                if (rendererGone || hostFinishing) {
                    webView.webViewClient = WebViewClient()
                    webView.removeAllViews()
                    webView.destroy()
                } else {
                    webView.stopLoading()
                    webView.settings.javaScriptEnabled = false
                    webView.webViewClient = WebViewClient()
                    webView.loadUrl("about:blank")
                    val destroyTask = Runnable {
                        runCatching {
                            webView.removeAllViews()
                            webView.destroy()
                        }
                    }
                    pendingDestroyRunnable = destroyTask
                    webView.postDelayed(destroyTask, 600L)
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = tokens.sheetCorner, topEnd = tokens.sheetCorner),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.content_desc_close))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTitle.ifBlank { stringResource(R.string.mini_browser_title) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { webView.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.scan_retry))
                }
            }

            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Bottom action bar: Grab Images from This Page
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Button(
                    onClick = {
                        val cookies = CookieManager.getInstance().getCookie(currentUrl)
                        HttpClientProvider.mergeWebViewCookies(currentUrl, cookies)
                        webView.evaluateJavascript(HeadlessWebViewExtractor.JS_EXTRACT_IMAGES_SCRIPT) { value ->
                            val candidates = HeadlessWebViewExtractor.parseJsResult(value)
                            onGrabImages(currentUrl, currentTitle, candidates)
                        }
                    },
                    shape = RoundedCornerShape(tokens.buttonCorner),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("mini_browser_grab_button")
                ) {
                    Icon(Icons.Rounded.ImageSearch, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.mini_browser_grab_btn),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
