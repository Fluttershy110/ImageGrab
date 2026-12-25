package io.github.amirgamet1144.imagegrab.ui.components

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniBrowserSheet(
    initialUrl: String,
    isPrivateMode: Boolean = false,
    onGrabImages: (
        pageUrl: String,
        pageTitle: String,
        candidates: List<JsExtractedCandidate>,
        pageHtml: String?,
        singlePageOnly: Boolean
    ) -> Unit,
    onSaveImageDirect: ((imageUrl: String, referer: String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalStyleTokens.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val startUrl = remember(initialUrl) {
        resolveAddressInput(initialUrl)
    }

    var currentUrl by remember { mutableStateOf(startUrl) }
    var currentTitle by remember { mutableStateOf("") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var hasPagination by remember { mutableStateOf(false) }
    var liveImageCount by remember { mutableIntStateOf(0) }
    var isGrabbing by remember { mutableStateOf(false) }
    var sessionSyncedDomain by remember { mutableStateOf<String?>(null) }

    var isEditingAddress by remember { mutableStateOf(false) }
    var addressInput by remember { mutableStateOf(startUrl) }
    val addressFocusRequester = remember { FocusRequester() }

    var desktopSiteEnabled by remember { mutableStateOf(false) }
    var trackerBlockerEnabled by remember { mutableStateOf(true) }
    var blockedCount by remember { mutableIntStateOf(0) }
    var showActionSheet by remember { mutableStateOf(false) }
    var showPaginationChoice by remember { mutableStateOf(false) }

    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findActiveIndex by remember { mutableIntStateOf(0) }
    var findTotalMatches by remember { mutableIntStateOf(0) }
    val findFocusRequester = remember { FocusRequester() }

    var hitTarget by remember { mutableStateOf<MiniBrowserHitTarget?>(null) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }

    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customVideoCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    var isAtTop by remember { mutableStateOf(true) }
    var pullDistancePx by remember { mutableFloatStateOf(0f) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val isDisposed = remember { AtomicBoolean(false) }
    val isDestroyed = remember { AtomicBoolean(false) }
    val rendererGone = remember { AtomicBoolean(false) }
    val dismissRequested = remember { AtomicBoolean(false) }
    val initialLoadStarted = remember { AtomicBoolean(false) }
    val trackerBlockerRef = remember { AtomicBoolean(true) }
    val blockedCountAtomic = remember { AtomicInteger(0) }
    val isCountInFlight = remember { AtomicBoolean(false) }
    val lastCountScanMs = remember { longArrayOf(0L) }
    val defaultUserAgentRef = remember { arrayOf("") }
    val currentUrlRef = remember { arrayOf(startUrl) }
    val findActiveRef = remember { AtomicBoolean(false) }
    val findQueryRef = remember { arrayOf("") }

    trackerBlockerRef.set(trackerBlockerEnabled)
    currentUrlRef[0] = currentUrl
    findActiveRef.set(showFindBar)
    findQueryRef[0] = findQuery

    fun copyToClipboard(label: String, text: String, toastRes: Int) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, context.getString(toastRes), Toast.LENGTH_SHORT).show()
    }

    fun probePageImagesAndPagination(targetView: WebView, checkPagination: Boolean) {
        if (isDisposed.get() || rendererGone.get()) return
        val now = System.currentTimeMillis()
        if (!checkPagination && now - lastCountScanMs[0] < 1600L) return
        if (isCountInFlight.compareAndSet(false, true)) {
            lastCountScanMs[0] = now
            val started = runCatching {
                targetView.evaluateJavascript(JS_COUNT_IMAGES_SCRIPT) { value ->
                    isCountInFlight.set(false)
                    if (!isDisposed.get() && !rendererGone.get()) {
                        liveImageCount = parseJsCount(value)
                    }
                }
            }.isSuccess
            if (!started) isCountInFlight.set(false)
        }
        if (checkPagination) {
            runCatching {
                targetView.evaluateJavascript(JS_DETECT_PAGINATION_SCRIPT) { value ->
                    if (!isDisposed.get() && !rendererGone.get()) {
                        hasPagination = value == "true"
                    }
                }
            }
        }
    }

    val webView = remember {
        HeadlessWebViewExtractor.markInteractiveWebViewActive()
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            // Use native display-list hardware acceleration (avoid extra offscreen FBO texture clipping/OOM on deep zoom)
            setLayerType(View.LAYER_TYPE_NONE, null)
            isNestedScrollingEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = true
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                mediaPlaybackRequiresUserGesture = true
                javaScriptCanOpenWindowsAutomatically = false
                allowFileAccess = false
                allowContentAccess = false
                setSupportMultipleWindows(false)
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                if (isPrivateMode) {
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    @Suppress("DEPRECATION")
                    saveFormData = false
                }
                defaultUserAgentRef[0] = userAgentString.orEmpty()
            }
            if (isPrivateMode) {
                runCatching {
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                }
            }
            setOnScrollChangeListener { _, _, scrollY, _, _ ->
                isAtTop = scrollY <= 2
                if (!isDisposed.get() && !rendererGone.get()) {
                    probePageImagesAndPagination(this, checkPagination = false)
                }
            }
            setFindListener { activeMatchOrdinal, numberOfMatches, _ ->
                if (!isDisposed.get() && !rendererGone.get()) {
                    findTotalMatches = numberOfMatches
                    findActiveIndex = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0
                }
            }
            setOnLongClickListener { view ->
                val wv = view as? WebView ?: return@setOnLongClickListener false
                val result = wv.hitTestResult
                val extra = result.extra?.takeIf { isSafeHttpUrl(it) }
                when (result.type) {
                    WebView.HitTestResult.IMAGE_TYPE -> {
                        if (extra != null) {
                            wv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            hitTarget = MiniBrowserHitTarget(imageUrl = extra)
                            true
                        } else {
                            false
                        }
                    }

                    WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                        wv.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        val msgHandler = object : Handler(Looper.getMainLooper()) {
                            override fun handleMessage(msg: Message) {
                                if (isDisposed.get() || rendererGone.get()) return
                                val srcUrl = msg.data?.getString("src")?.takeIf { isSafeHttpUrl(it) }
                                val anchorUrl = msg.data?.getString("url")?.takeIf { isSafeHttpUrl(it) }
                                val resolvedImg = srcUrl ?: extra ?: return
                                val resolvedLink = anchorUrl?.takeIf { it != resolvedImg }
                                hitTarget = MiniBrowserHitTarget(imageUrl = resolvedImg, linkUrl = resolvedLink)
                            }
                        }
                        val msg = msgHandler.obtainMessage()
                        runCatching { wv.requestFocusNodeHref(msg) }
                            .onFailure {
                                if (extra != null) hitTarget = MiniBrowserHitTarget(imageUrl = extra)
                            }
                        true
                    }

                    else -> false
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val uri = request.url ?: return true
                    val urlStr = uri.toString()
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    if (urlStr == "about:blank") return false
                    if (scheme != "http" && scheme != "https") {
                        if (trackerBlockerRef.get()) {
                            val total = blockedCountAtomic.incrementAndGet()
                            mainHandler.post {
                                if (!isDisposed.get()) {
                                    blockedCount = total
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.mini_browser_popup_blocked),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                        return true
                    }
                    if (trackerBlockerRef.get() && isBlockedTrackerHost(uri.host)) {
                        blockedCount = blockedCountAtomic.incrementAndGet()
                        return true
                    }
                    return false
                }

                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? {
                    if (trackerBlockerRef.get() && !request.isForMainFrame && isBlockedTrackerHost(request.url?.host)) {
                        blockedCountAtomic.incrementAndGet()
                        return emptyBlockedResponse()
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    if (isDisposed.get() || rendererGone.get()) return
                    currentUrl = url
                    currentUrlRef[0] = url
                    isLoading = true
                    hasPagination = false
                    liveImageCount = 0
                    findActiveIndex = 0
                    findTotalMatches = 0
                    canGoBack = view.canGoBack()
                    canGoForward = view.canGoForward()
                    if (!isEditingAddress) addressInput = url
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (url == "about:blank" || isDisposed.get() || rendererGone.get()) return
                    currentUrl = url
                    currentUrlRef[0] = url
                    currentTitle = view.title.orEmpty()
                    isLoading = false
                    blockedCount = blockedCountAtomic.get()
                    canGoBack = view.canGoBack()
                    canGoForward = view.canGoForward()
                    if (!isEditingAddress) addressInput = url

                    val verifiedUa = runCatching { view.settings.userAgentString }.getOrNull()
                    HttpClientProvider.registerVerifiedSessionUserAgent(url, verifiedUa)
                    HttpClientProvider.syncWebViewCookiesForUrl(url, flushFirst = false)
                    sessionSyncedDomain = displayDomainOf(url).takeIf { it.isNotBlank() }

                    if (findActiveRef.get() && findQueryRef[0].isNotBlank()) {
                        runCatching { view.findAllAsync(findQueryRef[0]) }
                    }

                    DiagnosticLogger.info(
                        LogCategory.MINIBROWSER,
                        "Page finished host=${DiagnosticLogger.safeHost(url)}"
                    )
                    probePageImagesAndPagination(view, checkPagination = true)
                    // Second pass for JS-hydrated galleries
                    mainHandler.postDelayed({
                        if (!isDisposed.get() && !rendererGone.get() && currentUrlRef[0] == url) {
                            probePageImagesAndPagination(view, checkPagination = true)
                        }
                    }, 1400L)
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
                        if (!isDisposed.get() && dismissRequested.compareAndSet(false, true)) {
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
                    if (!isDisposed.get() && !rendererGone.get()) {
                        loadProgress = newProgress
                        isLoading = newProgress in 1..99
                        canGoBack = view.canGoBack()
                        canGoForward = view.canGoForward()
                    }
                }

                override fun onReceivedTitle(view: WebView, title: String?) {
                    if (!isDisposed.get() && !rendererGone.get() && !title.isNullOrBlank()) {
                        currentTitle = title
                    }
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) return
                    if (customVideoView === view) return
                    val previousCallback = customVideoCallback
                    customVideoCallback = callback
                    customVideoView = view
                    runCatching { previousCallback?.onCustomViewHidden() }
                }

                override fun onHideCustomView() {
                    val cb = customVideoCallback
                    customVideoCallback = null
                    customVideoView = null
                    runCatching { cb?.onCustomViewHidden() }
                }
            }
            DiagnosticLogger.info(
                LogCategory.MINIBROWSER,
                "MiniBrowser session started host=${DiagnosticLogger.safeHost(startUrl)} private=$isPrivateMode"
            )
        }
    }

    fun executeGrab(singlePageOnly: Boolean) {
        if (isGrabbing || isDisposed.get() || rendererGone.get()) return
        isGrabbing = true
        val targetUrl = runCatching { webView.url }.getOrNull()?.takeIf { isSafeHttpUrl(it) } ?: currentUrl
        val targetTitle = runCatching { webView.title }.getOrNull()?.takeIf { it.isNotBlank() } ?: currentTitle
        if (!isPrivateMode) {
            runCatching { CookieManager.getInstance().flush() }
        }
        HttpClientProvider.registerVerifiedSessionUserAgent(
            targetUrl,
            runCatching { webView.settings.userAgentString }.getOrNull()
        )
        HttpClientProvider.syncWebViewCookiesForUrl(targetUrl, flushFirst = false)
        val dispatchGrab = { candidates: List<JsExtractedCandidate>, capturedHtml: String? ->
            mainHandler.post {
                isGrabbing = false
                if (!isDisposed.get()) {
                    onGrabImages(targetUrl, targetTitle, candidates, capturedHtml, singlePageOnly)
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
    }

    fun navigateToInput(rawInput: String) {
        val target = resolveAddressInput(rawInput)
        isEditingAddress = false
        focusManager.clearFocus()
        keyboardController?.hide()
        addressInput = target
        if (!isDisposed.get() && !rendererGone.get()) {
            runCatching { webView.loadUrl(target) }
        }
    }

    fun closeFindBar() {
        showFindBar = false
        findQuery = ""
        findActiveIndex = 0
        findTotalMatches = 0
        if (!isDisposed.get() && !rendererGone.get()) {
            runCatching { webView.clearMatches() }
        }
    }

    fun exitCustomVideo(updateUiState: Boolean = true) {
        val cb = customVideoCallback
        customVideoCallback = null
        if (updateUiState) customVideoView = null
        runCatching { cb?.onCustomViewHidden() }
    }

    fun requestCloseBrowser() {
        if (dismissRequested.compareAndSet(false, true)) {
            onDismiss()
        }
    }

    fun handleBackAction() {
        when {
            previewImageUrl != null -> previewImageUrl = null
            customVideoView != null -> exitCustomVideo()
            showFindBar -> closeFindBar()
            isEditingAddress -> {
                isEditingAddress = false
                focusManager.clearFocus()
            }
            !isDisposed.get() && !rendererGone.get() && runCatching { webView.canGoBack() }.getOrDefault(false) -> {
                runCatching { webView.goBack() }
            }
            else -> requestCloseBrowser()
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

    LaunchedEffect(isEditingAddress) {
        if (isEditingAddress) {
            addressInput = currentUrl
            runCatching { addressFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    LaunchedEffect(showFindBar) {
        if (showFindBar) {
            runCatching { findFocusRequester.requestFocus() }
            keyboardController?.show()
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
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            isDisposed.set(true)
            exitCustomVideo(updateUiState = false)
            mainHandler.removeCallbacksAndMessages(null)
            val crashed = rendererGone.get()
            DiagnosticLogger.debug(
                LogCategory.MINIBROWSER,
                "MiniBrowser cleanup host=${DiagnosticLogger.safeHost(currentUrl)} rendererGone=$crashed private=$isPrivateMode"
            )
            runCatching {
                webView.visibility = View.GONE
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.setOnScrollChangeListener(null)
                webView.setOnLongClickListener(null)
                webView.setFindListener(null)
                webView.setDownloadListener(null)
                webView.webChromeClient = null
                webView.webViewClient = createSafeTeardownClient()
                if (!crashed) {
                    webView.stopLoading()
                    webView.clearMatches()
                    webView.loadUrl("about:blank")
                    webView.onPause()
                    webView.clearHistory()
                    if (isPrivateMode) {
                        webView.clearFormData()
                        webView.clearCache(true)
                        webView.clearSslPreferences()
                    }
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
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        destroyBlock.run()
                    } else {
                        mainHandler.post(destroyBlock)
                    }
                } else {
                    mainHandler.postDelayed(destroyBlock, 250L)
                }
            }
        }
    }

    val isGlass = tokens.isGlass
    val isMinimal = tokens.isUltraMinimal
    val chromeBg = when {
        isGlass && tokens.isDark -> (if (tokens.oledTrueBlack) Color(0xFF101112) else Color(0xFF151E22)).copy(alpha = tokens.glassSurfaceAlpha)
        isGlass -> Color.White.copy(alpha = tokens.glassSurfaceAlpha)
        isMinimal -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val chromeBorder = when {
        isGlass && tokens.isDark -> BorderStroke(tokens.borderWidth.coerceAtLeast(0.75.dp), Color.White.copy(alpha = 0.16f))
        isGlass -> BorderStroke(tokens.borderWidth.coerceAtLeast(0.75.dp), Color.Black.copy(alpha = 0.09f))
        tokens.showHairlineBorder && tokens.borderWidth > 0.dp -> BorderStroke(tokens.borderWidth, MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.borderAlpha))
        else -> null
    }

    val animatedPullOffset by animateFloatAsState(
        targetValue = pullDistancePx,
        animationSpec = spring(stiffness = 420f),
        label = "pull_refresh_offset"
    )
    val pullTriggerThreshold = 150f

    Dialog(
        onDismissRequest = { handleBackAction() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { handleBackAction() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .imePadding()
        ) {
            // Full-bleed WebView with non-conflicting single-finger pull-to-refresh at scrollY == 0
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isAtTop, isLoading) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val liveAtTop = isAtTop &&
                                !isDisposed.get() &&
                                !rendererGone.get() &&
                                runCatching { !webView.canScrollVertically(-1) && webView.scrollY <= 2 }.getOrDefault(false)
                            if (!liveAtTop || isLoading) return@awaitEachGesture
                            var totalDy = 0f
                            var totalDx = 0f
                            var tracking = false
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                if (event.changes.size > 1) {
                                    // Pinch-to-zoom started — yield completely to WebView
                                    pullDistancePx = 0f
                                    return@awaitEachGesture
                                }
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val stillAtTop = !isDisposed.get() &&
                                    !rendererGone.get() &&
                                    runCatching { !webView.canScrollVertically(-1) && webView.scrollY <= 2 }.getOrDefault(false)
                                if (!stillAtTop) {
                                    pullDistancePx = 0f
                                    return@awaitEachGesture
                                }
                                val delta = change.position - change.previousPosition
                                totalDy += delta.y
                                totalDx += delta.x
                                if (!tracking) {
                                    if (totalDy < -12f || (abs(totalDx) > abs(totalDy) * 1.1f && abs(totalDx) > 20f)) {
                                        pullDistancePx = 0f
                                        return@awaitEachGesture
                                    }
                                    if (totalDy > 24f && totalDy > abs(totalDx) * 1.4f) {
                                        tracking = true
                                    }
                                }
                                if (tracking) {
                                    pullDistancePx = ((totalDy - 24f) * 0.45f).coerceIn(0f, 190f)
                                }
                            }
                            if (tracking && pullDistancePx >= pullTriggerThreshold * 0.72f) {
                                if (!isDisposed.get() && !rendererGone.get()) {
                                    runCatching { webView.reload() }
                                }
                            }
                            pullDistancePx = 0f
                        }
                    }
            ) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(top = 68.dp, bottom = 0.dp)
                )
            }

            // Pull-to-refresh floating indicator
            if (animatedPullOffset > 8f) {
                val ready = animatedPullOffset >= pullTriggerThreshold * 0.72f
                Surface(
                    shape = CircleShape,
                    color = chromeBg,
                    border = chromeBorder,
                    shadowElevation = if (isGlass) 6.dp else 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 74.dp)
                        .offset { IntOffset(0, (animatedPullOffset * 0.45f).roundToInt()) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = animatedPullOffset * 2.2f }
                        )
                        if (ready) {
                            Text(
                                text = stringResource(R.string.mini_browser_pull_refresh),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Top Floating Capsule Address Bar + Loading Progress + Session Synced chip + Find Bar
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = if (isGlass) RoundedCornerShape(999.dp) else RoundedCornerShape(tokens.cardCorner),
                    color = chromeBg,
                    border = chromeBorder,
                    shadowElevation = if (isGlass) 8.dp else if (isMinimal) 0.dp else 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (isEditingAddress) {
                                        isEditingAddress = false
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    } else {
                                        requestCloseBrowser()
                                    }
                                },
                                modifier = Modifier.testTag("mini_browser_close_btn")
                            ) {
                                Icon(
                                    imageVector = if (isEditingAddress) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Close,
                                    contentDescription = stringResource(
                                        if (isEditingAddress) R.string.mini_browser_back
                                        else R.string.content_desc_close
                                    ),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (isEditingAddress) {
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    BasicTextField(
                                        value = addressInput,
                                        onValueChange = { addressInput = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textDirection = TextDirection.Ltr
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Go
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onGo = { navigateToInput(addressInput) }
                                        ),
                                        decorationBox = { inner ->
                                            Box(
                                                modifier = Modifier.fillMaxWidth(),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (addressInput.isBlank()) {
                                                    Text(
                                                        text = stringResource(R.string.mini_browser_address_hint),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1
                                                    )
                                                }
                                                inner()
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .focusRequester(addressFocusRequester)
                                            .testTag("mini_browser_address_input")
                                    )
                                }
                                if (addressInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = { addressInput = "" },
                                        modifier = Modifier.testTag("mini_browser_clear_address_btn")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.mini_browser_clear_url),
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { navigateToInput(addressInput) },
                                        modifier = Modifier.testTag("mini_browser_go_btn")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = stringResource(R.string.mini_browser_forward),
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            } else {
                                val isHttps = currentUrl.startsWith("https://", ignoreCase = true)
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { isEditingAddress = true }
                                        .padding(horizontal = 6.dp, vertical = 10.dp)
                                        .testTag("mini_browser_address_bar"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            strokeWidth = 1.8.dp,
                                            modifier = Modifier.size(15.dp),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (isHttps) Icons.Rounded.Lock else Icons.Rounded.WarningAmber,
                                            contentDescription = stringResource(
                                                if (isHttps) R.string.mini_browser_secure_connection
                                                else R.string.mini_browser_insecure_warning
                                            ),
                                            tint = if (isHttps) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }

                                    if (isPrivateMode) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.VisibilityOff,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.mini_browser_private_badge),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = displayDomainOf(currentUrl).ifBlank {
                                            stringResource(R.string.mini_browser_address_hint)
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDirection = TextDirection.Ltr
                                        ),
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (isDisposed.get() || rendererGone.get()) return@IconButton
                                        if (isLoading) {
                                            runCatching { webView.stopLoading() }
                                            isLoading = false
                                        } else {
                                            runCatching { webView.reload() }
                                        }
                                    },
                                    modifier = Modifier.testTag("mini_browser_reload_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                        contentDescription = stringResource(
                                            if (isLoading) R.string.mini_browser_stop_loading
                                            else R.string.mini_browser_reload
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (loadProgress in 1..99) {
                            LinearProgressIndicator(
                                progress = { loadProgress / 100f },
                                trackColor = Color.Transparent,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = if (isGlass) 20.dp else 0.dp)
                                    .height(2.dp)
                                    .clip(CircleShape)
                            )
                        }
                    }
                }

                // Inline Find-in-Page Bar
                AnimatedVisibility(
                    visible = showFindBar,
                    enter = fadeIn() + slideInVertically { -it / 2 },
                    exit = fadeOut() + slideOutVertically { -it / 2 }
                ) {
                    Surface(
                        shape = RoundedCornerShape(tokens.cardCorner),
                        color = chromeBg,
                        border = chromeBorder,
                        shadowElevation = if (isGlass) 6.dp else 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            BasicTextField(
                                value = findQuery,
                                onValueChange = { q ->
                                    findQuery = q
                                    if (!isDisposed.get() && !rendererGone.get()) {
                                        if (q.isBlank()) {
                                            findActiveIndex = 0
                                            findTotalMatches = 0
                                            runCatching { webView.clearMatches() }
                                        } else {
                                            runCatching { webView.findAllAsync(q) }
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        if (findQuery.isNotBlank() && !isDisposed.get() && !rendererGone.get()) {
                                            runCatching { webView.findNext(true) }
                                        }
                                    }
                                ),
                                decorationBox = { inner ->
                                    Box(contentAlignment = Alignment.CenterStart) {
                                        if (findQuery.isBlank()) {
                                            Text(
                                                text = stringResource(R.string.mini_browser_find_hint),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        inner()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(findFocusRequester)
                                    .testTag("mini_browser_find_input")
                            )
                            if (findQuery.isNotBlank()) {
                                Text(
                                    text = if (findTotalMatches > 0) {
                                        stringResource(R.string.mini_browser_find_count, findActiveIndex, findTotalMatches)
                                    } else {
                                        stringResource(R.string.mini_browser_find_none)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (!isDisposed.get() && !rendererGone.get()) {
                                        runCatching { webView.findNext(false) }
                                    }
                                },
                                enabled = findTotalMatches > 0,
                                modifier = Modifier.testTag("mini_browser_find_prev")
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.mini_browser_find_prev)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (!isDisposed.get() && !rendererGone.get()) {
                                        runCatching { webView.findNext(true) }
                                    }
                                },
                                enabled = findTotalMatches > 0,
                                modifier = Modifier.testTag("mini_browser_find_next")
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.mini_browser_find_next)
                                )
                            }
                            IconButton(
                                onClick = { closeFindBar() },
                                modifier = Modifier.testTag("mini_browser_find_close")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.content_desc_close)
                                )
                            }
                        }
                    }
                }

                // Compact "Session synced" chip when cookies & UA are captured
                AnimatedVisibility(
                    visible = !showFindBar && !isEditingAddress && !isLoading && sessionSyncedDomain == displayDomainOf(currentUrl) && !sessionSyncedDomain.isNullOrBlank(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = chromeBg,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                        shadowElevation = if (isGlass) 4.dp else 0.dp,
                        modifier = Modifier.testTag("mini_browser_session_synced_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(R.string.mini_browser_session_synced),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Floating Bottom Action Bar (auto-tucks while editing URL or Find-in-Page so keyboard never crowds viewport)
            AnimatedVisibility(
                visible = !isEditingAddress && !showFindBar,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Surface(
                    shape = if (isGlass) RoundedCornerShape(999.dp) else RoundedCornerShape(tokens.cardCorner),
                    color = chromeBg,
                    border = chromeBorder,
                    shadowElevation = if (isGlass) 10.dp else if (isMinimal) 0.dp else 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (!isDisposed.get() && !rendererGone.get() && webView.canGoBack()) {
                                    runCatching { webView.goBack() }
                                }
                            },
                            enabled = canGoBack,
                            modifier = Modifier.testTag("mini_browser_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.mini_browser_back),
                                tint = if (canGoBack) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                }
                            )
                        }

                        IconButton(
                            onClick = {
                                if (!isDisposed.get() && !rendererGone.get() && webView.canGoForward()) {
                                    runCatching { webView.goForward() }
                                }
                            },
                            enabled = canGoForward,
                            modifier = Modifier.testTag("mini_browser_forward_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = stringResource(R.string.mini_browser_forward),
                                tint = if (canGoForward) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                }
                            )
                        }

                        IconButton(
                            onClick = {
                                blockedCount = blockedCountAtomic.get()
                                showActionSheet = true
                            },
                            modifier = Modifier.testTag("mini_browser_menu_btn")
                        ) {
                            Icon(
                                Icons.Rounded.MoreHoriz,
                                contentDescription = stringResource(R.string.mini_browser_menu),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        Button(
                            onClick = {
                                if (isGrabbing || isDisposed.get() || rendererGone.get()) return@Button
                                if (hasPagination) {
                                    showPaginationChoice = true
                                } else {
                                    executeGrab(singlePageOnly = false)
                                }
                            },
                            enabled = !isGrabbing,
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .animateContentSize()
                                .testTag("mini_browser_grab_button")
                        ) {
                            if (isGrabbing) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.ImageSearch,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (liveImageCount > 0) {
                                    stringResource(R.string.mini_browser_grab_count, liveImageCount)
                                } else {
                                    stringResource(R.string.mini_browser_grab_short)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Fullscreen Video Container
            customVideoView?.let { videoView ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    key(videoView) {
                        AndroidView(
                            factory = {
                                (videoView.parent as? ViewGroup)?.removeView(videoView)
                                videoView.layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                videoView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.52f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(12.dp)
                    ) {
                        IconButton(
                            onClick = { exitCustomVideo() },
                            modifier = Modifier.testTag("mini_browser_video_close")
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.content_desc_close),
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Fullscreen Image Preview Overlay (from long-press menu)
            previewImageUrl?.let { imgUrl ->
                MiniBrowserImagePreviewOverlay(
                    imageUrl = imgUrl,
                    referer = currentUrl,
                    isPrivateMode = isPrivateMode,
                    onSaveImage = {
                        onSaveImageDirect?.invoke(imgUrl, currentUrl)
                    },
                    onClose = { previewImageUrl = null }
                )
            }
        }
    }

    if (showActionSheet) {
        MiniBrowserActionSheet(
            currentUrl = currentUrl,
            desktopSiteEnabled = desktopSiteEnabled,
            trackerBlockerEnabled = trackerBlockerEnabled,
            blockedCount = blockedCount,
            onToggleDesktopSite = {
                val next = !desktopSiteEnabled
                desktopSiteEnabled = next
                showActionSheet = false
                sessionSyncedDomain = null
                if (!isDisposed.get() && !rendererGone.get()) {
                    val ua = if (next) {
                        buildDesktopUserAgent(defaultUserAgentRef[0])
                    } else {
                        defaultUserAgentRef[0]
                    }
                    runCatching {
                        webView.settings.userAgentString = ua
                        webView.settings.useWideViewPort = true
                        webView.settings.loadWithOverviewMode = true
                        webView.reload()
                    }
                }
            },
            onFindInPage = { showFindBar = true },
            onToggleTrackerBlocker = {
                val next = !trackerBlockerEnabled
                trackerBlockerEnabled = next
                trackerBlockerRef.set(next)
            },
            onOpenExternal = {
                if (isSafeHttpUrl(currentUrl)) {
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl))
                        context.startActivity(intent)
                    }.onFailure {
                        Toast.makeText(
                            context,
                            context.getString(R.string.mini_browser_no_external_browser),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onCopyUrl = {
                if (currentUrl.isNotBlank()) {
                    copyToClipboard("url", currentUrl, R.string.mini_browser_url_copied)
                }
            },
            onShareUrl = {
                if (currentUrl.isNotBlank()) {
                    runCatching {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, currentUrl)
                            if (currentTitle.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, currentTitle)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, null))
                    }
                }
            },
            onClearSiteCookies = {
                val domain = UrlUtils.extractDomain(currentUrl).trim().lowercase().removePrefix("www.")
                if (domain.isNotBlank()) {
                    HttpClientProvider.clearCookiesForDomain(domain)
                    runCatching {
                        val cm = CookieManager.getInstance()
                        listOf("https://$domain/", "https://www.$domain/", "http://$domain/", currentUrl)
                            .distinct()
                            .forEach { target ->
                                val raw = cm.getCookie(target).orEmpty()
                                raw.split(";").forEach { item ->
                                    val name = item.substringBefore("=").trim()
                                    if (name.isNotBlank()) {
                                        cm.setCookie(target, "$name=; Max-Age=0; path=/")
                                    }
                                }
                            }
                        if (!isPrivateMode) cm.flush()
                    }
                    sessionSyncedDomain = null
                    Toast.makeText(
                        context,
                        context.getString(R.string.mini_browser_cookies_cleared, domain),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { showActionSheet = false }
        )
    }

    if (showPaginationChoice) {
        MiniBrowserPaginationChoiceSheet(
            detectedCount = liveImageCount,
            onThisPageOnly = { executeGrab(singlePageOnly = true) },
            onFullGallery = { executeGrab(singlePageOnly = false) },
            onDismiss = { showPaginationChoice = false }
        )
    }

    hitTarget?.let { target ->
        MiniBrowserImageContextSheet(
            target = target,
            referer = currentUrl,
            isPrivateMode = isPrivateMode,
            onSaveImage = {
                onSaveImageDirect?.invoke(target.imageUrl, currentUrl)
            },
            onPreviewImage = {
                previewImageUrl = target.imageUrl
            },
            onCopyImageUrl = {
                copyToClipboard("image_url", target.imageUrl, R.string.mini_browser_img_url_copied)
            },
            onOpenLink = target.linkUrl?.let { link ->
                { navigateToInput(link) }
            },
            onDismiss = { hitTarget = null }
        )
    }
}
