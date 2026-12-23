package io.github.amirgamet1144.imagegrab.data.extraction

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

sealed interface WebViewExtractResult {
    data class Success(val candidates: List<JsExtractedCandidate>) : WebViewExtractResult
    data object SecurityChallenge : WebViewExtractResult
    data object Failed : WebViewExtractResult
}

object HeadlessWebViewExtractor {
    private val webViewMutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeInteractiveWebViews = AtomicInteger(0)

    fun markInteractiveWebViewActive() {
        activeInteractiveWebViews.incrementAndGet()
    }

    fun markInteractiveWebViewClosed() {
        activeInteractiveWebViews.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
    }

    private val challengeMarkers = listOf(
        "performing security verification",
        "just a moment",
        "cf-challenge",
        "cf_chl_",
        "challenge-platform",
        "verify you are human",
        "enable javascript and cookies",
        "checking your browser",
        "attention required",
        "ddos-guard",
        "access denied |",
        "akamai"
    )

    fun isSecurityChallengeContent(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val lower = text.lowercase()
        return challengeMarkers.any { lower.contains(it) }
    }

    private const val JS_DETECT_CHALLENGE_SCRIPT: String = """
        (function() {
            var title = (document.title || '');
            var body = document.body ? (document.body.innerText || '').slice(0, 2200) : '';
            var htmlHint = '';
            try {
                if (document.querySelector('#challenge-form, #cf-challenge-running, .cf-browser-verification, #challenge-stage, [name="cf_chl_opt"], script[src*="challenge-platform"]')) {
                    htmlHint = ' cf-challenge ';
                }
            } catch(e) {}
            return JSON.stringify(title + ' ' + htmlHint + ' ' + body);
        })();
    """

    const val JS_EXTRACT_IMAGES_SCRIPT: String = """
        (function() {
            var seen = {};
            var items = [];
            function parsePx(v) {
                if (!v || typeof v !== 'string') return null;
                if (v.indexOf('%') !== -1) return null;
                var m = v.match(/-?\d+(?:\.\d+)?/);
                return m ? parseFloat(m[0]) : null;
            }
            function push(url, alt, w, h, crop, pageUrl) {
                if (items.length >= 400) return;
                if (!url || typeof url !== 'string') return;
                url = url.trim();
                if (!url || url.startsWith('data:') || url.startsWith('blob:')) return;
                try { url = new URL(url, window.location.href).href; } catch(e) {}
                var cropKey = crop ? (Math.round(crop.x) + '_' + Math.round(crop.y) + '_' + Math.round(crop.w) + '_' + Math.round(crop.h)) : '';
                var key = url + '|' + cropKey;
                if (seen[key]) return;
                seen[key] = true;
                var safeAlt = alt ? String(alt).slice(0, 200) : '';
                items.push({
                    url: url,
                    alt: safeAlt,
                    w: parseInt(w) || 0,
                    h: parseInt(h) || 0,
                    crop: crop || null,
                    pageUrl: pageUrl ? String(pageUrl).slice(0, 500) : ''
                });
            }
            var imgs = document.querySelectorAll('img');
            for (var i = 0; i < imgs.length && items.length < 400; i++) {
                var el = imgs[i];
                var best = el.currentSrc || el.getAttribute('data-full-url') || el.getAttribute('data-original') || el.getAttribute('data-src') || el.src;
                var aParent = el.closest ? el.closest('a[href]') : null;
                push(best, el.alt || el.title || '', el.naturalWidth || el.width || 0, el.naturalHeight || el.height || 0, null, aParent ? aParent.href : '');
            }
            var spriteCounts = {};
            var skipTags = { SCRIPT: 1, STYLE: 1, META: 1, LINK: 1, HEAD: 1, TITLE: 1, NOSCRIPT: 1, BR: 1, HR: 1, OPTION: 1, PATH: 1, SVG: 1 };
            var inlineBg = document.querySelectorAll('[style*="background"]');
            var generalBg = inlineBg.length >= 20 ? [] : document.querySelectorAll('div, span, a, figure, li, section, article');
            var candidates = [];
            for (var a = 0; a < inlineBg.length && candidates.length < 180; a++) {
                candidates.push(inlineBg[a]);
            }
            for (var b = 0; b < generalBg.length && candidates.length < 180; b++) {
                var gn = generalBg[b];
                if (gn && gn.offsetParent !== null) candidates.push(gn);
            }
            for (var j = 0; j < candidates.length && items.length < 400; j++) {
                var node = candidates[j];
                if (!node || skipTags[node.tagName]) continue;
                var cs = window.getComputedStyle(node);
                var bg = cs.backgroundImage;
                if (bg && bg !== 'none' && bg.indexOf('url(') !== -1) {
                    var matches = bg.match(/url\(['"]?([^'")]+)['"]?\)/g);
                    if (matches) {
                        var rw = parsePx(cs.width) || 0;
                        var rh = parsePx(cs.height) || 0;
                        if (rw <= 0 || rh <= 0) {
                            var rect = node.getBoundingClientRect();
                            rw = rw || rect.width || 0;
                            rh = rh || rect.height || 0;
                        }
                        var posParts = (cs.backgroundPosition || '').split(/\s+/);
                        var px = posParts.length >= 1 ? parsePx(posParts[0]) : null;
                        var py = posParts.length >= 2 ? parsePx(posParts[1]) : 0;
                        var crop = null;
                        if (rw >= 24 && rh >= 24 && px !== null && px <= 1 && (py === null || py <= 1)) {
                            crop = { x: Math.max(0, -px), y: Math.max(0, -(py || 0)), w: rw, h: rh };
                        }
                        var aLink = node.closest ? node.closest('a[href]') : null;
                        var title = node.getAttribute('title') || (aLink ? (aLink.getAttribute('title') || '') : '');
                        for (var m = 0; m < matches.length; m++) {
                            var clean = matches[m].replace(/^url\(['"]?/, '').replace(/['"]?\)$/, '');
                            if (crop) {
                                var absUrl = clean;
                                try { absUrl = new URL(clean, window.location.href).href; } catch(e) {}
                                spriteCounts[absUrl] = (spriteCounts[absUrl] || 0) + 1;
                            }
                            push(clean, title, Math.round(rw), Math.round(rh), crop, aLink ? aLink.href : '');
                        }
                    }
                }
            }
            var filtered = [];
            for (var k = 0; k < items.length; k++) {
                var it = items[k];
                if (!it.crop && spriteCounts[it.url] >= 2) continue;
                filtered.push(it);
            }
            return JSON.stringify(filtered);
        })();
    """

    fun parseJsResult(rawJson: String?): List<JsExtractedCandidate> {
        if (rawJson.isNullOrBlank() || rawJson == "null") return emptyList()
        val unquoted = unquoteJsString(rawJson)

        return runCatching {
            val arr = JSONArray(unquoted)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isNotBlank()) {
                        val cropObj = obj.optJSONObject("crop")
                        val crop = if (cropObj != null) {
                            val cw = cropObj.optDouble("w", 0.0).toFloat()
                            val ch = cropObj.optDouble("h", 0.0).toFloat()
                            if (cw >= 24f && ch >= 24f) {
                                io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect(
                                    x = cropObj.optDouble("x", 0.0).toFloat().coerceAtLeast(0f),
                                    y = cropObj.optDouble("y", 0.0).toFloat().coerceAtLeast(0f),
                                    width = cw,
                                    height = ch,
                                    isNormalized = false
                                )
                            } else null
                        } else null
                        add(
                            JsExtractedCandidate(
                                url = url,
                                alt = obj.optString("alt"),
                                width = obj.optInt("w").takeIf { it > 0 },
                                height = obj.optInt("h").takeIf { it > 0 },
                                cropRect = crop,
                                pageUrl = obj.optString("pageUrl").takeIf { it.isNotBlank() }
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun unquoteJsString(raw: String): String =
        if (raw.startsWith("\"") && raw.endsWith("\"")) {
            runCatching { JSONArray("[$raw]").getString(0) }.getOrDefault(raw)
        } else raw

    suspend fun extractViaWebView(
        context: Context,
        url: String,
        jsWaitTimeMs: Int = HttpClientProvider.currentPrefs.jsWaitTimeMs,
        timeoutMs: Long = (jsWaitTimeMs.toLong() + 14_000L).coerceAtLeast(15_000L)
    ): List<JsExtractedCandidate> = when (val res = extractViaWebViewWithStatus(context, url, jsWaitTimeMs, timeoutMs)) {
        is WebViewExtractResult.Success -> res.candidates
        else -> emptyList()
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun extractViaWebViewWithStatus(
        context: Context,
        url: String,
        jsWaitTimeMs: Int = HttpClientProvider.currentPrefs.jsWaitTimeMs,
        timeoutMs: Long = (jsWaitTimeMs.toLong() + 14_000L).coerceAtLeast(15_000L)
    ): WebViewExtractResult = webViewMutex.withLock {
        if (activeInteractiveWebViews.get() > 0) {
            DiagnosticLogger.info(
                LogCategory.WEBVIEW,
                "Skipped headless WebView because MiniBrowser is active host=${DiagnosticLogger.safeHost(url)}"
            )
            return@withLock WebViewExtractResult.Failed
        }
        val destroyedSignal = CompletableDeferred<Unit>()
        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<WebViewExtractResult> { cont ->
                val runBlock = Runnable {
                    val webView = try {
                        WebView(context.applicationContext)
                    } catch (_: Throwable) {
                        destroyedSignal.complete(Unit)
                        if (cont.isActive) cont.resume(WebViewExtractResult.Failed)
                        return@Runnable
                    }

                    val finished = AtomicBoolean(false)
                    val destroyed = AtomicBoolean(false)
                    val pageExtracted = AtomicBoolean(false)
                    val pendingRunnables = mutableListOf<Runnable>()
                    val wvStartMs = System.currentTimeMillis()
                    val wvHost = DiagnosticLogger.safeHost(url)
                    DiagnosticLogger.info(LogCategory.WEBVIEW, "Headless WebView start host=$wvHost waitMs=$jsWaitTimeMs")

                    fun clearPendingCallbacks() {
                        pendingRunnables.forEach { mainHandler.removeCallbacks(it) }
                        pendingRunnables.clear()
                    }

                    fun destroySafelyOnMain(rendererGone: Boolean) {
                        if (!destroyed.compareAndSet(false, true)) return
                        clearPendingCallbacks()
                        DiagnosticLogger.debug(LogCategory.WEBVIEW, "Headless WebView cleanup host=$wvHost rendererGone=$rendererGone")
                        runCatching {
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            webView.webChromeClient = null
                            webView.webViewClient = object : WebViewClient() {
                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: RenderProcessGoneDetail
                                ): Boolean = true
                            }
                            if (!rendererGone) {
                                webView.stopLoading()
                                webView.loadUrl("about:blank")
                                webView.onPause()
                                webView.clearHistory()
                            }
                        }
                        val destroyAction = Runnable {
                            runCatching {
                                webView.removeAllViews()
                                webView.destroy()
                            }
                            destroyedSignal.complete(Unit)
                        }
                        if (rendererGone) {
                            mainHandler.post(destroyAction)
                        } else {
                            mainHandler.postDelayed(destroyAction, 200L)
                        }
                    }

                    fun finish(outcome: WebViewExtractResult, rendererGone: Boolean = false) {
                        if (!finished.compareAndSet(false, true)) return
                        clearPendingCallbacks()
                        val elapsedMs = (System.currentTimeMillis() - wvStartMs).coerceAtLeast(0L)
                        val outcomeLabel = when (outcome) {
                            is WebViewExtractResult.Success -> "success(candidates=${outcome.candidates.size})"
                            WebViewExtractResult.SecurityChallenge -> "security_challenge"
                            WebViewExtractResult.Failed -> "failed"
                        }
                        DiagnosticLogger.info(
                            LogCategory.WEBVIEW,
                            "Headless WebView finish host=$wvHost outcome=$outcomeLabel rendererGone=$rendererGone elapsed=${elapsedMs}ms"
                        )
                        if (!rendererGone && !destroyed.get()) {
                            runCatching {
                                if (HttpClientProvider.currentPrefs.cookiesEnabled) {
                                    val cookies = CookieManager.getInstance().getCookie(url)
                                    HttpClientProvider.mergeWebViewCookies(url, cookies)
                                    HttpClientProvider.syncWebViewCookiesForUrl(url)
                                    CookieManager.getInstance().flush()
                                }
                            }
                        }
                        destroySafelyOnMain(rendererGone = rendererGone)
                        if (cont.isActive) cont.resume(outcome)
                    }

                    cont.invokeOnCancellation {
                        DiagnosticLogger.debug(LogCategory.WEBVIEW, "Headless WebView cancelled host=$wvHost")
                        if (Looper.myLooper() == Looper.getMainLooper()) {
                            finish(WebViewExtractResult.Failed)
                        } else {
                            mainHandler.post { finish(WebViewExtractResult.Failed) }
                        }
                    }

                    val waitClamped = jsWaitTimeMs.coerceIn(500, 8000).toLong()

                    runCatching {
                        // Use software layer for unattached headless WebView to avoid GPU/EGL renderer crashes
                        webView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                        webView.settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            loadsImagesAutomatically = false
                            blockNetworkImage = true
                            mediaPlaybackRequiresUserGesture = true
                            javaScriptCanOpenWindowsAutomatically = false
                            allowFileAccess = false
                            allowContentAccess = false
                            setSupportMultipleWindows(false)
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            cacheMode = WebSettings.LOAD_DEFAULT
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            userAgentString = HttpClientProvider.BROWSER_USER_AGENT
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            runCatching {
                                webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                            }
                        }
                    }.onFailure {
                        finish(WebViewExtractResult.Failed)
                        return@Runnable
                    }

                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, loadedUrl: String) {
                            if (finished.get() || destroyed.get() || loadedUrl == "about:blank") return
                            if (!pageExtracted.compareAndSet(false, true)) return

                            // Detect Cloudflare/Akamai/bot verification challenges immediately before scrolling
                            runCatching {
                                view.evaluateJavascript(JS_DETECT_CHALLENGE_SCRIPT) { probeValue ->
                                    if (finished.get() || destroyed.get()) return@evaluateJavascript
                                    val decoded = probeValue?.let { unquoteJsString(it) }.orEmpty()
                                    if (isSecurityChallengeContent(decoded)) {
                                        DiagnosticLogger.warn(LogCategory.WEBVIEW, "Security verification challenge detected host=$wvHost (WebView aborted)")
                                        finish(WebViewExtractResult.SecurityChallenge)
                                        return@evaluateJavascript
                                    }

                                    val maxSteps = 4
                                    val stepDelayMs = (waitClamped / maxSteps).coerceIn(300L, 900L)
                                    for (step in 1..maxSteps) {
                                        val ratio = (step.toFloat() / maxSteps.toFloat()).coerceAtMost(1f)
                                        val scrollTask = Runnable {
                                            if (!finished.get() && !destroyed.get()) {
                                                runCatching {
                                                    view.evaluateJavascript(
                                                        "window.scrollTo(0, Math.round((document.body ? document.body.scrollHeight : 0) * $ratio));",
                                                        null
                                                    )
                                                }
                                            }
                                        }
                                        pendingRunnables.add(scrollTask)
                                        mainHandler.postDelayed(scrollTask, stepDelayMs * step)
                                    }

                                    val extractTask = Runnable {
                                        if (!finished.get() && !destroyed.get()) {
                                            runCatching {
                                                view.evaluateJavascript(JS_EXTRACT_IMAGES_SCRIPT) { value ->
                                                    if (!finished.get() && !destroyed.get()) {
                                                        finish(WebViewExtractResult.Success(parseJsResult(value)))
                                                    }
                                                }
                                            }.onFailure { finish(WebViewExtractResult.Failed) }
                                        }
                                    }
                                    pendingRunnables.add(extractTask)
                                    mainHandler.postDelayed(extractTask, (stepDelayMs * maxSteps) + 500L)
                                }
                            }.onFailure { finish(WebViewExtractResult.Failed) }
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: WebResourceRequest,
                            error: WebResourceError
                        ) {
                            if (request.isForMainFrame) {
                                finish(WebViewExtractResult.Failed)
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView,
                            detail: RenderProcessGoneDetail
                        ): Boolean {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                DiagnosticLogger.error(
                                    LogCategory.WEBVIEW,
                                    "WebView renderer exited host=$wvHost crashed=${detail.didCrash()}"
                                )
                                finish(WebViewExtractResult.Failed, rendererGone = true)
                                return true
                            }
                            return super.onRenderProcessGone(view, detail)
                        }
                    }

                    runCatching { webView.loadUrl(url) }.onFailure { finish(WebViewExtractResult.Failed) }
                }

                if (Looper.myLooper() == Looper.getMainLooper()) {
                    runBlock.run()
                } else {
                    mainHandler.post(runBlock)
                }
            }
        }
        // Wait for the previous WebView's delayed destroy() before releasing mutex so instances never overlap
        withTimeoutOrNull(1_000L) { destroyedSignal.await() }
        result ?: WebViewExtractResult.Failed
    }
}
