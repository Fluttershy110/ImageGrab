package io.github.amirgamet1144.imagegrab.data.extraction

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import kotlin.coroutines.resume

object HeadlessWebViewExtractor {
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
                if (!url || typeof url !== 'string') return;
                url = url.trim();
                if (!url || url.startsWith('data:') || url.startsWith('blob:')) return;
                try { url = new URL(url, window.location.href).href; } catch(e) {}
                var cropKey = crop ? (Math.round(crop.x) + '_' + Math.round(crop.y) + '_' + Math.round(crop.w) + '_' + Math.round(crop.h)) : '';
                var key = url + '|' + cropKey;
                if (seen[key]) return;
                seen[key] = true;
                items.push({
                    url: url,
                    alt: alt || '',
                    w: parseInt(w) || 0,
                    h: parseInt(h) || 0,
                    crop: crop || null,
                    pageUrl: pageUrl || ''
                });
            }
            var imgs = document.querySelectorAll('img');
            for (var i = 0; i < imgs.length; i++) {
                var el = imgs[i];
                var best = el.currentSrc || el.getAttribute('data-full-url') || el.getAttribute('data-original') || el.getAttribute('data-src') || el.src;
                var aParent = el.closest ? el.closest('a[href]') : null;
                push(best, el.alt || el.title || '', el.naturalWidth || el.width || 0, el.naturalHeight || el.height || 0, null, aParent ? aParent.href : '');
            }
            var spriteCounts = {};
            var skipTags = { SCRIPT: 1, STYLE: 1, META: 1, LINK: 1, HEAD: 1, TITLE: 1, NOSCRIPT: 1, BR: 1, HR: 1, OPTION: 1, PATH: 1, SVG: 1 };
            var all = document.querySelectorAll('[style*="background"], div, span, a, figure, li, section, article');
            var limit = Math.min(all.length, 500);
            for (var j = 0; j < limit; j++) {
                var node = all[j];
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
            // Drop unsplit base sprite strips if >=2 tiles exist for that URL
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
        val unquoted = if (rawJson.startsWith("\"") && rawJson.endsWith("\"")) {
            runCatching { JSONArray("[$rawJson]").getString(0) }.getOrDefault(rawJson)
        } else rawJson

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

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun extractViaWebView(
        context: Context,
        url: String,
        jsWaitTimeMs: Int = HttpClientProvider.currentPrefs.jsWaitTimeMs,
        timeoutMs: Long = (jsWaitTimeMs.toLong() + 14_000L).coerceAtLeast(15_000L)
    ): List<JsExtractedCandidate> = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val mainHandler = Handler(Looper.getMainLooper())
            mainHandler.post {
                val webView = try {
                    WebView(context.applicationContext)
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(emptyList())
                    return@post
                }

                var finished = false
                var pageExtracted = false
                var destroyed = false
                val pendingRunnables = mutableListOf<Runnable>()

                fun destroyNow() {
                    if (destroyed) return
                    destroyed = true
                    runCatching {
                        (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                        webView.stopLoading()
                        webView.webChromeClient = null
                        webView.webViewClient = WebViewClient()
                        webView.removeAllViews()
                        webView.destroy()
                    }
                }

                fun cleanupAndDestroy(rendererGone: Boolean) {
                    pendingRunnables.forEach { mainHandler.removeCallbacks(it) }
                    pendingRunnables.clear()
                    if (rendererGone) {
                        destroyNow()
                        return
                    }
                    runCatching {
                        webView.stopLoading()
                        webView.settings.javaScriptEnabled = false
                        webView.webChromeClient = null
                        webView.webViewClient = WebViewClient()
                        webView.loadUrl("about:blank")
                    }
                    // Allow Chromium IPC to settle on about:blank before tearing down the offscreen WebView
                    mainHandler.postDelayed({ destroyNow() }, 700L)
                }

                fun finish(result: List<JsExtractedCandidate>, rendererGone: Boolean = false) {
                    if (finished) return
                    finished = true
                    if (!rendererGone) {
                        runCatching {
                            if (HttpClientProvider.currentPrefs.cookiesEnabled) {
                                val cookies = CookieManager.getInstance().getCookie(url)
                                HttpClientProvider.mergeWebViewCookies(url, cookies)
                            }
                        }
                    }
                    cleanupAndDestroy(rendererGone)
                    if (cont.isActive) cont.resume(result)
                }

                cont.invokeOnCancellation {
                    mainHandler.post { finish(emptyList()) }
                }

                val waitClamped = jsWaitTimeMs.coerceIn(500, 8000).toLong()

                runCatching {
                    // Use software layer and a non-zero layout box for offscreen WebView so SwiftShader/EGL doesn't kill the renderer
                    webView.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                    webView.layout(0, 0, 1080, 1920)
                }

                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    // Block decoding full images inside the offscreen headless scraper to prevent renderer OOM crashes
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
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
                    // Keep renderer priority important (never waive when offscreen, otherwise LMKD kills it with code -1)
                    runCatching { webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }
                }

                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, loadedUrl: String) {
                        if (finished || pageExtracted || loadedUrl == "about:blank") return
                        pageExtracted = true

                        runCatching {
                            view.evaluateJavascript("window.scrollTo(0, document.body.scrollHeight * 0.5);", null)
                        }

                        val scrollTask = Runnable {
                            if (!finished) {
                                runCatching {
                                    view.evaluateJavascript("window.scrollTo(0, document.body.scrollHeight);", null)
                                }
                            }
                        }
                        val extractTask = Runnable {
                            if (!finished) {
                                runCatching {
                                    view.evaluateJavascript(JS_EXTRACT_IMAGES_SCRIPT) { value ->
                                        finish(parseJsResult(value))
                                    }
                                }.onFailure { finish(emptyList()) }
                            }
                        }
                        pendingRunnables.add(scrollTask)
                        pendingRunnables.add(extractTask)
                        mainHandler.postDelayed(scrollTask, (waitClamped / 3L).coerceAtLeast(250L))
                        mainHandler.postDelayed(extractTask, waitClamped)
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        if (request.isForMainFrame) {
                            finish(emptyList())
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail
                    ): Boolean {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            // Returning true prevents the host app process from being killed by WebView
                            finish(emptyList(), rendererGone = true)
                            return true
                        }
                        return super.onRenderProcessGone(view, detail)
                    }
                }

                runCatching { webView.loadUrl(url) }.onFailure { finish(emptyList()) }
            }
        }
    }.orEmpty()
}
