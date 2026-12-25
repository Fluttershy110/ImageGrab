package io.github.amirgamet1144.imagegrab.ui.components

import android.net.Uri
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import org.json.JSONTokener
import java.io.ByteArrayInputStream

internal data class MiniBrowserHitTarget(
    val imageUrl: String,
    val linkUrl: String? = null
)

internal const val JS_DETECT_PAGINATION_SCRIPT: String = """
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

internal const val JS_COUNT_IMAGES_SCRIPT: String = """
    (function() {
        try {
            var seen = Object.create(null);
            var count = 0;
            var imgs = document.images || [];
            for (var i = 0; i < imgs.length; i++) {
                var img = imgs[i];
                var src = img.currentSrc || img.getAttribute('data-src') || img.getAttribute('data-original') || img.getAttribute('src') || '';
                if (!src || src.indexOf('data:') === 0 || src.indexOf('blob:') === 0) continue;
                var rect = img.getBoundingClientRect ? img.getBoundingClientRect() : null;
                var w = img.naturalWidth || (rect ? rect.width : 0) || 0;
                var h = img.naturalHeight || (rect ? rect.height : 0) || 0;
                if (w > 0 && h > 0 && w < 80 && h < 80) continue;
                if (!seen[src]) {
                    seen[src] = 1;
                    count++;
                }
            }
            var anchors = document.querySelectorAll('a[href]');
            for (var j = 0; j < anchors.length && j < 400; j++) {
                var href = anchors[j].getAttribute('href') || '';
                if (/\.(jpe?g|png|webp|gif|avif)(\?|#|$)/i.test(href) && !seen[href]) {
                    seen[href] = 1;
                    count++;
                }
            }
            return count;
        } catch (e) {
            return 0;
        }
    })();
"""

internal const val JS_CAPTURE_HTML_SCRIPT: String = """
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

private val BLOCKED_TRACKER_DOMAINS = listOf(
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "google-analytics.com",
    "googletagmanager.com",
    "adservice.google.com",
    "adnxs.com",
    "adsrvr.org",
    "adsystem.com",
    "criteo.com",
    "criteo.net",
    "taboola.com",
    "outbrain.com",
    "popads.net",
    "popcash.net",
    "propellerads.com",
    "exoclick.com",
    "exosrv.com",
    "juicyads.com",
    "trafficjunky.net",
    "trafficjunky.com",
    "realsrv.com",
    "syndication.realsrv.com",
    "clickadu.com",
    "hilltopads.net",
    "adsterra.com",
    "monetag.com",
    "scorecardresearch.com",
    "quantserve.com",
    "hotjar.com",
    "mixpanel.com",
    "connect.facebook.net",
    "amazon-adsystem.com",
    "pubmatic.com",
    "rubiconproject.com",
    "openx.net",
    "casalemedia.com",
    "moatads.com"
)

internal fun isBlockedTrackerHost(host: String?): Boolean {
    val clean = host?.trim()?.lowercase()?.removePrefix("www.") ?: return false
    if (clean.isEmpty()) return false
    return BLOCKED_TRACKER_DOMAINS.any { blocked ->
        clean == blocked || clean.endsWith(".$blocked")
    }
}

internal fun emptyBlockedResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))

internal fun isSafeHttpUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val lower = url.trim().lowercase()
    return lower.startsWith("https://") || lower.startsWith("http://")
}

internal fun resolveAddressInput(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "https://unsplash.com"
    val normalized = UrlUtils.normalizeInputUrl(trimmed)
    if (normalized != null) return normalized
    val encoded = Uri.encode(trimmed)
    return "https://duckduckgo.com/?q=$encoded"
}

internal fun buildDesktopUserAgent(defaultUa: String): String {
    val base = defaultUa.trim().ifBlank {
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
    return base
        .replace(Regex("""\([^)]*Android[^)]*\)""", RegexOption.IGNORE_CASE), "(X11; Linux x86_64)")
        .replace(Regex("""\s+Mobile\b""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*;\s*wv\b""", RegexOption.IGNORE_CASE), "")
}

internal fun decodeJsString(raw: String?): String? {
    if (raw.isNullOrBlank() || raw == "null" || raw == "undefined") return null
    return runCatching {
        val value = JSONTokener(raw).nextValue()
        (value as? String)?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

internal fun parseJsCount(raw: String?): Int {
    if (raw.isNullOrBlank() || raw == "null" || raw == "undefined") return 0
    return raw.trim().trim('"').toIntOrNull()?.coerceAtLeast(0) ?: 0
}

internal fun createSafeTeardownClient(): WebViewClient = object : WebViewClient() {
    override fun onRenderProcessGone(
        view: WebView,
        detail: android.webkit.RenderProcessGoneDetail
    ): Boolean = true
}

internal fun displayDomainOf(url: String): String {
    if (url.isBlank() || url == "about:blank") return ""
    return runCatching {
        val uri = Uri.parse(url)
        uri.host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: url
    }.getOrDefault(url)
}
