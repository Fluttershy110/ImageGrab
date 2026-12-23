package io.github.amirgamet1144.imagegrab.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.amirgamet1144.imagegrab.R
import io.github.amirgamet1144.imagegrab.data.extraction.HeadlessWebViewExtractor
import io.github.amirgamet1144.imagegrab.data.extraction.JsExtractedCandidate
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.ui.theme.LocalStyleTokens
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import org.json.JSONTokener
import java.util.concurrent.atomic.AtomicBoolean

private const val JS_DETECT_PAGINATION_SCRIPT: String = """
    (function() {
        try {
            var nextLink = document.querySelector('link[rel="next"], a[rel="next"]');
            if (nextLink && (nextLink.getAttribute('href') || '').trim().length > 0) return true;
            var pagerLinks = document.querySelectorAll('nav[aria-label*="pag" i] a, [class*="pagination"] a, [class*="pager"] a, [id*="pagination"] a');
            if (pagerLinks.length >= 2) return true;
            var numbered = document.querySelectorAll('a[href*="page="], a[href*="/page/"], a[href*="p="]');
            return numbered.length >= 1;
        } catch (e) {
            return false;
        }
    })();
"""

private const val JS_CAPTURE_HTML_SCRIPT: String = """
    (function() {
        var MAX_LEN = 300000;
        try {
            var root = document.documentElement;
            if (!root) return '';
            var nodeCount = document.getElementsByTagName('*').length;
            if (nodeCount > 3500) {
                var parts = ['<!DOCTYPE html><html><head>'];
                parts.push('<title>' + (document.title || '').replace(/</g, '&lt;') + '</title>');
                var headTags = document.querySelectorAll('head meta[property="og:image"], head meta[name="twitter:image"], head link[rel="next"]');
                for (var h = 0; h < headTags.length && h < 20; h++) {
                    parts.push(headTags[h].outerHTML || '');
                }
                parts.push('</head><body>');
                var pagers = document.querySelectorAll('link[rel="next"], a[rel="next"], nav[aria-label*="pag" i] a, [class*="pagination"] a, [class*="pager"] a, a[href*="page="], a[href*="/page/"]');
                for (var p = 0; p < pagers.length && p < 60; p++) {
                    var ph = pagers[p].getAttribute('href');
                    if (ph) parts.push('<a href="' + ph.replace(/"/g, '&quot;') + '">' + (pagers[p].textContent || '').slice(0, 40).replace(/</g, '&lt;') + '</a>');
                }
                var links = document.querySelectorAll('a[href]');
                var addedLinks = 0;
                for (var l = 0; l < links.length && addedLinks < 250; l++) {
                    var lk = links[l];
                    var img = lk.querySelector ? lk.querySelector('img') : null;
                    if (!img) continue;
                    var href = lk.getAttribute('href') || '';
                    var src = img.currentSrc || img.getAttribute('data-src') || img.getAttribute('src') || '';
                    if (href && src && !src.startsWith('data:')) {
                        parts.push('<a href="' + href.replace(/"/g, '&quot;') + '"><img src="' + src.replace(/"/g, '&quot;') + '" alt="' + (img.alt || '').slice(0, 80).replace(/"/g, '&quot;') + '"></a>');
                        addedLinks++;
                    }
                }
                parts.push('</body></html>');
                var compact = parts.join('');
                return compact.length > MAX_LEN ? compact.slice(0, MAX_LEN) : compact;
            }
            var clone = root.cloneNode(true);
            var heavy = clone.querySelectorAll('script, style, svg, noscript');
            for (var i = 0; i < heavy.length; i++) {
                heavy[i].textContent = '';
            }
            var html = clone.outerHTML || '';
            return html.length > MAX_LEN ? html.slice(0, MAX_LEN) : html;
        } catch (e) {
            return '';
        }
    })();
"""

private fun decodeJsString(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null" || raw == "undefined") return null
    return runCatching {
        val value = JSONTokener(raw).nextValue()
        (value as? String)?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

private fun createSafeTeardownClient(): WebViewClient = object : WebViewClient() {
    override fun onRenderProcessGone(
        view: WebView,
        detail: android.webkit.RenderProcessGoneDetail
    ): Boolean = true
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniBrowserSheet(
    initialUrl: String,
    onGrabImages: (pageUrl: String, pageTitle: String, candidates: List<JsExtractedCandidate>, pageHtml: String?) -> Unit,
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
    var hasPagination by remember { mutableStateOf(false) }
    var isGrabbing by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val isDisposed = remember { AtomicBoolean(false) }
    val isDestroyed = remember { AtomicBoolean(false) }
    val rendererGone = remember { AtomicBoolean(false) }
    val initialLoadStarted = remember { AtomicBoolean(false) }

    val webView = remember {
        HeadlessWebViewExtractor.markInteractiveWebViewActive()
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                mediaPlaybackRequiresUserGesture = true
                javaScriptCanOpenWindowsAutomatically = false
                allowFileAccess = false
                allowContentAccess = false
                setSupportMultipleWindows(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    if (isDisposed.get() || rendererGone.get()) return
                    currentUrl = url
                    hasPagination = false
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (url == "about:blank" || isDisposed.get() || rendererGone.get()) return
                    currentUrl = url
                    currentTitle = view.title.orEmpty()
                    HttpClientProvider.registerVerifiedSessionUserAgent(url, runCatching { view.settings.userAgentString }.getOrNull())
                    HttpClientProvider.syncWebViewCookiesForUrl(url, flushFirst = false)
                    DiagnosticLogger.info(
                        LogCategory.MINIBROWSER,
                        "Page finished host=${DiagnosticLogger.safeHost(url)}"
                    )
                    runCatching {
                        view.evaluateJavascript(JS_DETECT_PAGINATION_SCRIPT) { value ->
                            if (!isDisposed.get() && !rendererGone.get()) {
                                hasPagination = value == "true"
                            }
                        }
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView,
                    detail: android.webkit.RenderProcessGoneDetail
                ): Boolean {
                    val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail.didCrash() else true
                    rendererGone.set(true)
                    DiagnosticLogger.error(
                        LogCategory.MINIBROWSER,
                        "Renderer gone host=${DiagnosticLogger.safeHost(currentUrl)} crashed=$didCrash"
                    )
                    mainHandler.post {
                        if (!isDisposed.get()) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.mini_browser_renderer_recovered),
                                Toast.LENGTH_SHORT
                            ).show()
                            onDismiss()
                        }
                    }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    if (!isDisposed.get() && !rendererGone.get()) loadProgress = newProgress
                }

                override fun onReceivedTitle(view: WebView, title: String?) {
                    if (!isDisposed.get() && !rendererGone.get() && !title.isNullOrBlank()) currentTitle = title
                }
            }
            DiagnosticLogger.info(
                LogCategory.MINIBROWSER,
                "MiniBrowser session started host=${DiagnosticLogger.safeHost(startUrl)}"
            )
        }
    }

    LaunchedEffect(webView, startUrl) {
        if (initialLoadStarted.compareAndSet(false, true) && !isDisposed.get() && !rendererGone.get()) {
            webView.post {
                if (!isDisposed.get() && !rendererGone.get()) {
                    runCatching { webView.loadUrl(startUrl) }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, webView) {
        val observer = LifecycleEventObserver { _, event ->
            if (isDisposed.get() || rendererGone.get()) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { webView.onResume() }
                Lifecycle.Event.ON_PAUSE -> runCatching { webView.onPause() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            val crashed = rendererGone.get()
            DiagnosticLogger.debug(
                LogCategory.MINIBROWSER,
                "MiniBrowser cleanup host=${DiagnosticLogger.safeHost(currentUrl)} rendererGone=$crashed"
            )
            runCatching {
                webView.visibility = View.GONE
                (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                webView.webChromeClient = null
                webView.webViewClient = createSafeTeardownClient()
                if (!crashed) {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                    webView.onPause()
                    webView.clearHistory()
                }
            }
            if (isDestroyed.compareAndSet(false, true)) {
                val hostFinishing = (context as? android.app.Activity)?.let { it.isFinishing || it.isDestroyed } == true
                val destroyBlock = Runnable {
                    runCatching {
                        webView.removeAllViews()
                        webView.destroy()
                    }
                    HeadlessWebViewExtractor.markInteractiveWebViewClosed()
                }
                if (crashed || hostFinishing) {
                    destroyBlock.run()
                } else {
                    mainHandler.postDelayed(destroyBlock, 250L)
                }
            } else {
                HeadlessWebViewExtractor.markInteractiveWebViewClosed()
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
                IconButton(onClick = {
                    if (!isDisposed.get() && !rendererGone.get()) {
                        runCatching { webView.reload() }
                    }
                }) {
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (hasPagination) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.testTag("mini_browser_pagination_chip")
                    ) {
                        Text(
                            text = stringResource(R.string.mini_browser_pagination_detected),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                Button(
                    onClick = {
                        if (isGrabbing || isDisposed.get() || rendererGone.get()) return@Button
                        isGrabbing = true
                        val targetUrl = currentUrl
                        val targetTitle = currentTitle
                        runCatching { CookieManager.getInstance().flush() }
                        HttpClientProvider.registerVerifiedSessionUserAgent(
                            targetUrl,
                            runCatching { webView.settings.userAgentString }.getOrNull()
                        )
                        HttpClientProvider.syncWebViewCookiesForUrl(targetUrl, flushFirst = false)
                        val dispatchGrab = { candidates: List<JsExtractedCandidate>, capturedHtml: String? ->
                            mainHandler.post {
                                isGrabbing = false
                                if (!isDisposed.get()) {
                                    onGrabImages(targetUrl, targetTitle, candidates, capturedHtml)
                                }
                            }
                        }
                        val ok = runCatching {
                            webView.evaluateJavascript(HeadlessWebViewExtractor.JS_EXTRACT_IMAGES_SCRIPT) { imagesJson ->
                                val candidates = HeadlessWebViewExtractor.parseJsResult(imagesJson)
                                if (isDisposed.get() || rendererGone.get()) {
                                    dispatchGrab(candidates, null)
                                    return@evaluateJavascript
                                }
                                runCatching {
                                    webView.evaluateJavascript(JS_CAPTURE_HTML_SCRIPT) { htmlJson ->
                                        dispatchGrab(candidates, decodeJsString(htmlJson))
                                    }
                                }.onFailure {
                                    dispatchGrab(candidates, null)
                                }
                            }
                        }.isSuccess
                        if (!ok) {
                            dispatchGrab(emptyList(), null)
                        }
                    },
                    enabled = !isGrabbing,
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
