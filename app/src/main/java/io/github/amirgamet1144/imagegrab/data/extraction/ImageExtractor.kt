package io.github.amirgamet1144.imagegrab.data.extraction

import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.domain.model.AppPreferences
import io.github.amirgamet1144.imagegrab.domain.model.DeepScanResultMode
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.ImageFormat
import io.github.amirgamet1144.imagegrab.domain.model.ImageSourceType
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.atomic.AtomicInteger

data class PageParseResult(
    val pageTitle: String,
    val images: List<ExtractedImage>,
    val galleryLinks: List<Pair<String, String>>, // Pair(itemPageUrl, thumbnailPreviewUrl)
    val paginationUrls: List<String> = emptyList()
)

data class HtmlFetchResult(
    val html: String?,
    val statusCode: Int? = null,
    val isBlocked: Boolean = false,
    val isRateLimited: Boolean = false,
    val retryAfterSec: Int? = null,
    val errorMessage: String? = null
)

data class MultiPageCrawlResult(
    val galleryLinks: List<Pair<String, String>>,
    val pagesScanned: Int,
    val totalDiscoveredPages: Int,
    val stoppedAtMaxPages: Boolean = false,
    val pageImages: List<ExtractedImage> = emptyList()
)

data class JsExtractedCandidate(
    val url: String,
    val alt: String = "",
    val width: Int? = null,
    val height: Int? = null,
    val cropRect: io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect? = null,
    val pageUrl: String? = null
)

private data class CssSpriteInfo(
    val url: String,
    val widthPx: Float?,
    val heightPx: Float?,
    val posXPx: Float?,
    val posYPx: Float?
) {
    fun toCropRect(): io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect? {
        val w = widthPx?.takeIf { it >= 24f } ?: return null
        val h = heightPx?.takeIf { it >= 24f } ?: return null
        val px = posXPx ?: return null
        val py = posYPx ?: 0f
        // Only treat as sprite crop when offset is <= 0 (standard CSS sprite shift) and dimensions are plausible card sizes
        if (px > 1f || py > 1f) return null
        val cropX = (-px).coerceAtLeast(0f)
        val cropY = (-py).coerceAtLeast(0f)
        return io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect(
            x = cropX,
            y = cropY,
            width = w,
            height = h,
            isNormalized = false
        )
    }
}

class ImageExtractor {
    private val cssBgUrlRegex = Regex("""url\s*\(\s*['"]?([^'")]+)['"]?\s*\)""", RegexOption.IGNORE_CASE)
    private val cssDeclRegex = Regex("""([a-zA-Z-]+)\s*:\s*([^;]+)""")
    private val cssPxPairRegex = Regex("""(-?\d+(?:\.\d+)?)(?:px)?\s+(-?\d+(?:\.\d+)?)(?:px)?""", RegexOption.IGNORE_CASE)
    private val cssSingleLenRegex = Regex("""(-?\d+(?:\.\d+)?)(?:px)?""", RegexOption.IGNORE_CASE)
    private val cssBlockRegex = Regex("""([^{}]+)\{([^{}]+)\}""")

    suspend fun fetchHtmlWithStatus(
        url: String,
        referer: String? = null,
        prefs: AppPreferences = HttpClientProvider.currentPrefs
    ): HtmlFetchResult = withContext(Dispatchers.IO) {
        val matchedRecipe = io.github.amirgamet1144.imagegrab.data.local.SiteRecipeRepository.matchingRecipeForUrl(url)
        val request = HttpClientProvider.buildRequest(
            url = url,
            referer = referer,
            extraHeaders = matchedRecipe?.headers ?: emptyMap(),
            isDocumentRequest = true
        )
        var lastStatus: Int? = null
        var retryAfterSec: Int? = null
        var bodyRateLimited = false
        val startMs = System.currentTimeMillis()
        val host = DiagnosticLogger.safeHost(url)
        val html = HttpClientProvider.executeWithRetry(
            request = request,
            timeoutSec = prefs.deepScanTimeoutSec,
            maxRetries = prefs.maxRetries,
            preemptiveHttp1Close = false,
            retryOn429 = false,
            onStatusCode = { code -> lastStatus = code },
            onRetryAfterHeader = { hdr ->
                retryAfterSec = HttpClientProvider.parseRetryAfterSeconds(hdr)
            },
            onErrorBodySample = { _, sample ->
                if (HttpClientProvider.isRateLimitBody(sample)) {
                    bodyRateLimited = true
                }
            }
        ) { response ->
            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.startsWith("image/", ignoreCase = true)) {
                "<html><head><title>${UrlUtils.extractDomain(url)}</title></head><body><img src=\"$url\" /></body></html>"
            } else {
                response.body?.string()
            }
        }
        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        val sizeBytes = html?.toByteArray(Charsets.UTF_8)?.size ?: 0
        val rateLimited = lastStatus == 429 || bodyRateLimited
        val blocked = rateLimited || lastStatus == 403 || lastStatus == 503
        if (rateLimited) {
            val suffix = retryAfterSec?.let { " (Retry-After: ${it}s)" }.orEmpty()
            DiagnosticLogger.warn(
                LogCategory.SCAN,
                "Rate limited (HTTP ${lastStatus ?: 429} / Error 1015) host=$host (${elapsedMs}ms)$suffix"
            )
        } else if (blocked) {
            DiagnosticLogger.warn(
                LogCategory.SCAN,
                "HTML blocked HTTP $lastStatus host=$host (${elapsedMs}ms, bytes=$sizeBytes)"
            )
        } else if (html.isNullOrBlank()) {
            DiagnosticLogger.warn(
                LogCategory.SCAN,
                "HTML empty host=$host status=${lastStatus ?: "none"} (${elapsedMs}ms)"
            )
        } else {
            DiagnosticLogger.debug(
                LogCategory.SCAN,
                "HTML fetched HTTP ${lastStatus ?: 200} host=$host bytes=$sizeBytes (${elapsedMs}ms)"
            )
        }
        HtmlFetchResult(
            html = html,
            statusCode = lastStatus,
            isBlocked = blocked,
            isRateLimited = rateLimited,
            retryAfterSec = retryAfterSec,
            errorMessage = if (rateLimited) "HTTP 429" else if (html.isNullOrBlank() && lastStatus != null) "HTTP $lastStatus" else null
        )
    }

    suspend fun fetchHtml(
        url: String,
        referer: String? = null,
        prefs: AppPreferences = HttpClientProvider.currentPrefs
    ): String? = fetchHtmlWithStatus(url, referer, prefs).html

    private fun uniqueKey(url: String, cropRect: io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect?): String {
        val base = url.substringBefore('#').trim()
        return if (cropRect != null) "$base|crop_${cropRect.cacheKey}" else base
    }

    private fun parseStyleMap(rawStyle: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        cssDeclRegex.findAll(rawStyle).forEach { m ->
            val prop = m.groupValues[1].trim().lowercase()
            val value = m.groupValues[2].trim()
            if (prop.isNotEmpty() && value.isNotEmpty()) {
                map[prop] = value
            }
        }
        return map
    }

    private fun parseLengthPx(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim().lowercase()
        if (t.endsWith("%") || t == "auto" || t == "inherit" || t == "none") return null
        return cssSingleLenRegex.find(t)?.groupValues?.getOrNull(1)?.toFloatOrNull()
    }

    private fun extractSpriteInfosFromStyle(styleProps: Map<String, String>): List<CssSpriteInfo> {
        val bgImage = styleProps["background-image"]
        val bgShort = styleProps["background"]
        val urlSource = when {
            !bgImage.isNullOrBlank() && bgImage.contains("url(", true) -> bgImage
            !bgShort.isNullOrBlank() && bgShort.contains("url(", true) -> bgShort
            else -> return emptyList()
        }

        val widthPx = parseLengthPx(styleProps["width"])
            ?: parseLengthPx(styleProps["min-width"])
            ?: parseLengthPx(styleProps["max-width"])
        val heightPx = parseLengthPx(styleProps["height"])
            ?: parseLengthPx(styleProps["min-height"])
            ?: parseLengthPx(styleProps["max-height"])

        var posX: Float? = null
        var posY: Float? = null

        val explicitPos = styleProps["background-position"]
        if (!explicitPos.isNullOrBlank()) {
            val cleaned = explicitPos.lowercase().replace("left", "0px").replace("top", "0px")
            val pair = cssPxPairRegex.find(cleaned)
            if (pair != null && !cleaned.contains("%")) {
                posX = pair.groupValues[1].toFloatOrNull()
                posY = pair.groupValues[2].toFloatOrNull()
            }
        }
        if (posX == null && styleProps.containsKey("background-position-x")) {
            posX = parseLengthPx(styleProps["background-position-x"])
        }
        if (posY == null && styleProps.containsKey("background-position-y")) {
            posY = parseLengthPx(styleProps["background-position-y"])
        }
        // Fallback: parse trailing offset from shorthand `background: transparent url(...) -200px 0px no-repeat`
        if (posX == null && !bgShort.isNullOrBlank()) {
            val afterUrl = bgShort.substringAfterLast(')', "")
                .lowercase()
                .replace(Regex("""\b(no-repeat|repeat-x|repeat-y|repeat|scroll|fixed|local|center|border-box|padding-box|content-box|cover|contain)\b"""), " ")
                .replace(Regex("""\b(left|top)\b"""), " 0px ")
                .trim()
            if (afterUrl.isNotBlank() && !afterUrl.contains("%")) {
                val pair = cssPxPairRegex.find(afterUrl)
                if (pair != null) {
                    posX = pair.groupValues[1].toFloatOrNull()
                    posY = pair.groupValues[2].toFloatOrNull()
                }
            }
        }

        return cssBgUrlRegex.findAll(urlSource)
            .mapNotNull { it.groupValues.getOrNull(1)?.trim() }
            .filter { it.isNotBlank() }
            .map { rawUrl ->
                CssSpriteInfo(
                    url = rawUrl,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    posXPx = posX,
                    posYPx = posY
                )
            }.toList()
    }

    private fun buildEmbeddedCssRuleMap(doc: Document): Map<String, Map<String, String>> {
        val rules = LinkedHashMap<String, Map<String, String>>()
        doc.select("style").forEach { styleEl ->
            val rawCss = styleEl.data()
            if (rawCss.isBlank() || !rawCss.contains("url(", true)) return@forEach
            cssBlockRegex.findAll(rawCss).forEach { block ->
                val selectors = block.groupValues[1]
                val body = block.groupValues[2]
                if (!body.contains("background", true) && !body.contains("width", true)) return@forEach
                val props = parseStyleMap(body)
                selectors.split(',').forEach { selRaw ->
                    val sel = selRaw.trim()
                    if (sel.isNotEmpty() && !sel.startsWith("@")) {
                        val existing = rules[sel]
                        rules[sel] = if (existing == null) props else existing + props
                    }
                }
            }
        }
        return rules
    }

    fun parseDocument(
        html: String,
        baseUrl: String,
        defaultSource: ImageSourceType = ImageSourceType.STATIC_IMG,
        prefs: AppPreferences = HttpClientProvider.currentPrefs
    ): PageParseResult {
        val doc: Document = if (baseUrl.isNotBlank()) Jsoup.parse(html, baseUrl) else Jsoup.parse(html)
        val title = doc.title().trim()
            .ifBlank { doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim().orEmpty() }
            .ifBlank { if (baseUrl.isNotBlank()) UrlUtils.extractDomain(baseUrl) else "HTML Export" }

        val collected = LinkedHashMap<String, ExtractedImage>()
        val galleryLinksMap = LinkedHashMap<String, String>()
        val spriteTileCounts = HashMap<String, Int>()
        val spriteNegativeOffsetUrls = HashSet<String>()
        val includeKws = UrlUtils.parseKeywords(prefs.deepScanIncludeKeywords)
        val excludeKws = UrlUtils.parseKeywords(prefs.deepScanExcludeKeywords)
        var orderCounter = 0

        fun resolve(raw: String): String {
            val cleaned = raw.trim()
            if (cleaned.isBlank() || cleaned.startsWith("data:", ignoreCase = true) || cleaned.startsWith("blob:", ignoreCase = true)) {
                return ""
            }
            return if (baseUrl.isNotBlank()) {
                runCatching { java.net.URI(baseUrl).resolve(cleaned).toString() }.getOrDefault(cleaned)
            } else cleaned
        }

        fun isTinyLqipCandidate(url: String, w: Int? = null, h: Int? = null): Boolean {
            if ((w != null && w in 1..120) || (h != null && h in 1..120)) return true
            val lower = url.lowercase()
            if (lower.startsWith("data:image/")) return true
            val query = lower.substringAfter('?', "")
            if (query.isNotEmpty()) {
                val wMatch = Regex("""(?:^|&)(?:w|width)=(\d+)""").find(query)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val hMatch = Regex("""(?:^|&)(?:h|height)=(\d+)""").find(query)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val qMatch = Regex("""(?:^|&)(?:q|quality)=(\d+)""").find(query)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if ((wMatch != null && wMatch in 1..120) || (hMatch != null && hMatch in 1..120)) return true
                if (qMatch != null && qMatch in 1..20 && query.contains("blur")) return true
                if (query.contains("blur=") && (wMatch == null || wMatch <= 200)) return true
            }
            return false
        }

        fun addImage(
            rawUrl: String,
            source: ImageSourceType,
            alt: String = "",
            width: Int? = null,
            height: Int? = null,
            pageUrl: String? = null,
            previewOverride: String? = null,
            cropRect: io.github.amirgamet1144.imagegrab.domain.model.SpriteCropRect? = null
        ) {
            val abs = resolve(rawUrl)
            if (abs.isBlank() || abs.length > 2048) return
            val lowerClean = abs.substringBefore('?').substringBefore('#').lowercase()
            if (lowerClean.endsWith(".ico")) return

            val key = uniqueKey(abs, cropRect)
            val isTiny = (width != null && width in 1..9) && (height != null && height in 1..9)
            val format = ImageFormat.fromUrlOrMime(abs)

            val existing = collected[key]
            if (existing != null) {
                val candidatePreview = previewOverride?.let { resolve(it).ifBlank { abs } } ?: abs
                val shouldUpgradePreview = isTinyLqipCandidate(existing.previewUrl, existing.width, existing.height) &&
                    !isTinyLqipCandidate(candidatePreview, width, height)
                collected[key] = existing.copy(
                    previewUrl = if (shouldUpgradePreview) candidatePreview else existing.previewUrl,
                    altText = existing.altText.ifBlank { alt },
                    width = existing.width ?: width,
                    height = existing.height ?: height,
                    pageUrl = existing.pageUrl ?: pageUrl
                )
                return
            }

            if (cropRect != null) {
                val baseKey = abs.substringBefore('#')
                spriteTileCounts[baseKey] = (spriteTileCounts[baseKey] ?: 0) + 1
                if (cropRect.x > 0.5f || cropRect.y > 0.5f) {
                    spriteNegativeOffsetUrls.add(baseKey)
                }
            }

            val finalSource = if (defaultSource == ImageSourceType.PASTED_HTML) ImageSourceType.PASTED_HTML else source
            val baseFilename = UrlUtils.deriveFilename(abs, format, orderCounter)
            val finalFilename = if (cropRect != null) {
                val base = baseFilename.substringBeforeLast('.')
                val ext = baseFilename.substringAfterLast('.', "jpg")
                val tileIdx = (spriteTileCounts[abs.substringBefore('#')] ?: 1)
                "${base}_tile_${tileIdx.toString().padStart(2, '0')}.$ext"
            } else baseFilename

            collected[key] = ExtractedImage(
                id = UrlUtils.canonicalKey(key),
                url = abs,
                previewUrl = previewOverride?.let { resolve(it).ifBlank { abs } } ?: abs,
                pageUrl = pageUrl,
                filename = finalFilename,
                altText = alt.trim(),
                format = format,
                width = width?.takeIf { it > 0 },
                height = height?.takeIf { it > 0 },
                sourceType = finalSource,
                isTrackingPixel = isTiny,
                referer = baseUrl.ifBlank { null },
                orderIndex = orderCounter++,
                cropRect = cropRect
            )
        }

        // 0. Declarative SiteRecipe custom CSS selector (zero code execution)
        val activeRecipe = io.github.amirgamet1144.imagegrab.data.local.SiteRecipeRepository.matchingRecipeForUrl(baseUrl)
        if (activeRecipe != null && activeRecipe.imageSelector.isNotBlank()) {
            runCatching {
                doc.select(activeRecipe.imageSelector).forEach { el ->
                    val preferredAttr = activeRecipe.originalAttr.trim()
                    val candidateUrl = when {
                        preferredAttr.isNotBlank() && el.hasAttr(preferredAttr) -> el.attr(preferredAttr)
                        el.hasAttr("data-original") -> el.attr("data-original")
                        el.hasAttr("data-src") -> el.attr("data-src")
                        el.hasAttr("href") && UrlUtils.isDirectImageUrl(resolve(el.attr("href"))) -> el.attr("href")
                        else -> el.attr("src")
                    }
                    if (candidateUrl.isNotBlank()) {
                        addImage(
                            rawUrl = candidateUrl,
                            source = ImageSourceType.RESOLVED_ORIGINAL,
                            alt = el.attr("alt").ifBlank { title }
                        )
                    }
                }
            }
        }

        if (prefs.standardHtmlEnabled) {
            // 1. Open Graph & Twitter meta images
            val metaSelectors = listOf(
                "meta[property=og:image]",
                "meta[property=og:image:url]",
                "meta[property=og:image:secure_url]",
                "meta[name=twitter:image]",
                "meta[name=twitter:image:src]",
                "link[rel=image_src]"
            )
            metaSelectors.forEach { sel ->
                doc.select(sel).forEach { el ->
                    val url = el.attr("content").ifBlank { el.attr("href") }
                    if (url.isNotBlank()) addImage(url, ImageSourceType.META_OG, alt = title)
                }
            }

            // 2. JSON-LD image fields
            doc.select("script[type=application/ld+json]").forEach { script ->
                val rawJson = script.data().trim()
                if (rawJson.isNotBlank()) {
                    extractImagesFromJsonLd(rawJson).forEach { url ->
                        addImage(url, ImageSourceType.JSON_LD, alt = title)
                    }
                }
            }

            // 3. <picture><source>
            doc.select("picture source[srcset]").forEach { source ->
                val srcset = source.attr("srcset")
                UrlUtils.pickBestSrcsetCandidate(srcset, ::resolve)?.let { best ->
                    addImage(best, ImageSourceType.PICTURE)
                }
            }
        }

        // 4. Inline CSS backgrounds & CSS Sprite Sheet tiles (also discovers <a href> gallery cards!)
        val embeddedCssRules = buildEmbeddedCssRuleMap(doc)
        doc.select("[style*=background]").forEach { el ->
            val inlineProps = parseStyleMap(el.attr("style"))
            // Merge simple matching class/id rules for width/height when omitted inline
            val mergedProps = LinkedHashMap<String, String>()
            val elId = el.id().takeIf { it.isNotBlank() }?.let { "#$it" }
            if (elId != null) embeddedCssRules[elId]?.let { mergedProps.putAll(it) }
            el.classNames().forEach { cls ->
                embeddedCssRules[".$cls"]?.let { mergedProps.putAll(it) }
            }
            mergedProps.putAll(inlineProps)

            val sprites = extractSpriteInfosFromStyle(mergedProps)
            if (sprites.isEmpty()) return@forEach

            val parentLink = el.closest("a[href]")
            val linkHref = if (parentLink != null && baseUrl.isNotBlank()) {
                resolve(parentLink.attr("href")).takeIf { it.isNotBlank() }
            } else null
            val altText = el.attr("title")
                .ifBlank { parentLink?.attr("title").orEmpty() }
                .ifBlank { el.attr("aria-label") }

            sprites.forEach { info ->
                val cropRect = info.toCropRect()
                val tileW = info.widthPx?.toInt()?.takeIf { it > 0 }
                val tileH = info.heightPx?.toInt()?.takeIf { it > 0 }

                if (prefs.standardHtmlEnabled) {
                    addImage(
                        rawUrl = info.url,
                        source = ImageSourceType.CSS_BG,
                        alt = altText,
                        width = tileW,
                        height = tileH,
                        pageUrl = linkHref,
                        cropRect = cropRect
                    )
                }

                // Treat CSS-background cards inside <a href> as visual gallery cards for Deep Scan
                if (linkHref != null && baseUrl.isNotBlank()) {
                    val isReasonableCard = (tileW == null || tileW >= 48) && (tileH == null || tileH >= 48)
                    if (isReasonableCard && UrlUtils.isLikelySubPageLink(
                            href = linkHref,
                            sourceUrl = baseUrl,
                            sameDomainOnly = prefs.deepScanSameDomainOnly,
                            includeKeywords = includeKws,
                            excludeKeywords = excludeKws
                        )
                    ) {
                        // Pass empty preview so Deep Scan renders the real full-res photo instead of a stitched sprite sheet
                        galleryLinksMap.putIfAbsent(linkHref, "")
                    }
                }
            }
        }

        // Remove raw unsplit sprite sheets if we extracted positioned tiles from the exact same URL
        val spriteUrlsToSuppress = spriteTileCounts.entries
            .filter { (url, count) -> count >= 2 || url in spriteNegativeOffsetUrls }
            .map { it.key }
            .toSet()
        if (spriteUrlsToSuppress.isNotEmpty()) {
            val iterator = collected.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val img = entry.value
                if (img.cropRect == null && img.url.substringBefore('#') in spriteUrlsToSuppress) {
                    iterator.remove()
                }
            }
        }

        // 5. <img> tags (always scanned for deep gallery link discovery when enabled; images added when standardHtmlEnabled)
        doc.select("img").forEach { img ->
            val alt = img.attr("alt").ifBlank { img.attr("title") }
            val width = img.attr("width").toIntOrNull()
                ?: img.attr("data-width").toIntOrNull()
                ?: img.attr("data-orig-size").substringBefore(',').toIntOrNull()
            val height = img.attr("height").toIntOrNull()
                ?: img.attr("data-height").toIntOrNull()
                ?: img.attr("data-orig-size").substringAfter(',', "").toIntOrNull()

            val fullAttr = img.attr("data-full-url")
                .ifBlank { img.attr("data-large-file") }
                .ifBlank { img.attr("data-orig-file") }
                .ifBlank { img.attr("data-original") }
                .ifBlank { img.attr("data-highres") }
                .ifBlank { img.attr("data-zoom-image") }

            val lazyAttr = img.attr("data-src")
                .ifBlank { img.attr("data-lazy-src") }
                .ifBlank { img.attr("data-ll-src") }
                .ifBlank { img.attr("data-actualsrc") }

            val pictureBest = img.parent()?.takeIf { it.tagName().equals("picture", ignoreCase = true) }
                ?.select("source[srcset]")
                ?.mapNotNull { src -> UrlUtils.pickBestSrcsetCandidate(src.attr("srcset"), ::resolve) }
                ?.firstOrNull()

            val srcsetBest = img.attr("srcset")
                .ifBlank { img.attr("data-srcset") }
                .takeIf { it.isNotBlank() }
                ?.let { UrlUtils.pickBestSrcsetCandidate(it, ::resolve) }
                ?: pictureBest

            val srcAttr = img.attr("src")

            val srcIsLqip = srcAttr.isNotBlank() && isTinyLqipCandidate(resolve(srcAttr), width, height)
            val primaryCandidate = fullAttr
                .ifBlank { srcsetBest.orEmpty() }
                .ifBlank { lazyAttr }
                .ifBlank { if (!srcIsLqip) srcAttr else "" }
                .ifBlank { srcAttr }

            val bestPreviewCandidate = listOf(
                fullAttr,
                srcsetBest.orEmpty(),
                lazyAttr,
                srcAttr
            ).map { resolve(it) }
                .firstOrNull { it.isNotBlank() && !isTinyLqipCandidate(it, if (it == resolve(srcAttr)) width else null, if (it == resolve(srcAttr)) height else null) }
                ?: resolve(primaryCandidate)

            val sourceType = when {
                fullAttr.isNotBlank() -> ImageSourceType.STATIC_IMG
                srcsetBest != null -> ImageSourceType.SRCSET
                else -> ImageSourceType.STATIC_IMG
            }

            if (prefs.standardHtmlEnabled && primaryCandidate.isNotBlank()) {
                val safeDims = if (srcIsLqip && resolve(primaryCandidate) != resolve(srcAttr)) null to null else width to height
                addImage(
                    rawUrl = primaryCandidate,
                    source = sourceType,
                    alt = alt,
                    width = safeDims.first,
                    height = safeDims.second,
                    previewOverride = bestPreviewCandidate.takeIf { it.isNotBlank() && it != resolve(primaryCandidate) }
                )
            }

            val parentLink = img.closest("a[href]")
            if (parentLink != null && baseUrl.isNotBlank()) {
                val absHref = resolve(parentLink.attr("href"))
                if (absHref.isNotBlank()) {
                    if (prefs.standardHtmlEnabled && UrlUtils.isDirectImageUrl(absHref)) {
                        val previewForLinked = bestPreviewCandidate.takeIf {
                            it.isNotBlank() && !isTinyLqipCandidate(it, if (it == resolve(srcAttr)) width else null, if (it == resolve(srcAttr)) height else null)
                        }
                        addImage(
                            rawUrl = absHref,
                            source = ImageSourceType.STATIC_IMG,
                            alt = alt.ifBlank { parentLink.attr("title") },
                            previewOverride = previewForLinked
                        )
                    } else if (UrlUtils.isLikelySubPageLink(
                            href = absHref,
                            sourceUrl = baseUrl,
                            sameDomainOnly = prefs.deepScanSameDomainOnly,
                            includeKeywords = includeKws,
                            excludeKeywords = excludeKws
                        )
                    ) {
                        val isTiny = (width != null && width in 1..40) && (height != null && height in 1..40)
                        if (!isTiny) {
                            galleryLinksMap.putIfAbsent(absHref, bestPreviewCandidate)
                        }
                    }
                }
            }
        }

        // Optional: also follow non-image-wrapped <a> links when configured
        if (!prefs.deepScanOnlyImgWrappedLinks && baseUrl.isNotBlank()) {
            doc.select("a[href]").forEach { a ->
                val absHref = resolve(a.attr("href"))
                if (absHref.isNotBlank() && UrlUtils.isLikelySubPageLink(
                        href = absHref,
                        sourceUrl = baseUrl,
                        sameDomainOnly = prefs.deepScanSameDomainOnly,
                        includeKeywords = includeKws,
                        excludeKeywords = excludeKws
                    )
                ) {
                    galleryLinksMap.putIfAbsent(absHref, "")
                }
            }
        }

        val paginationUrls = if (baseUrl.isNotBlank()) {
            extractPaginationLinks(doc, baseUrl, prefs)
        } else emptyList()

        return PageParseResult(
            pageTitle = title,
            images = collected.values.toList(),
            galleryLinks = galleryLinksMap.entries.map { it.key to it.value },
            paginationUrls = paginationUrls
        )
    }

    private fun extractPaginationLinks(
        doc: Document,
        baseUrl: String,
        prefs: AppPreferences
    ): List<String> {
        val baseClean = baseUrl.substringBefore('#').trimEnd('/')
        val baseDomain = UrlUtils.extractDomain(baseUrl)
        val found = LinkedHashMap<String, String>() // canonicalKey -> url

        fun resolveAndAccept(rawHref: String): String? {
            val trimmed = rawHref.trim()
            if (trimmed.isBlank() || trimmed.startsWith("#") || trimmed.startsWith("javascript:", true) ||
                trimmed.startsWith("mailto:", true) || trimmed.startsWith("tel:", true)
            ) return null
            val abs = runCatching { java.net.URI(baseUrl).resolve(trimmed).toString() }.getOrNull() ?: return null
            val clean = abs.substringBefore('#')
            if (clean.trimEnd('/') == baseClean) return null
            if (UrlUtils.isDirectImageUrl(clean)) return null
            val domain = UrlUtils.extractDomain(clean)
            if (prefs.deepScanSameDomainOnly && baseDomain.isNotBlank() &&
                !domain.equals(baseDomain, ignoreCase = true) && !domain.endsWith(".$baseDomain", ignoreCase = true)
            ) return null
            return clean
        }

        // 0. Declarative SiteRecipe nextPageSelector
        val recipe = io.github.amirgamet1144.imagegrab.data.local.SiteRecipeRepository.matchingRecipeForUrl(baseUrl)
        if (recipe != null && recipe.nextPageSelector.isNotBlank()) {
            runCatching {
                doc.select(recipe.nextPageSelector).forEach { el ->
                    val href = el.attr("href").ifBlank { el.attr("data-next-page") }
                    resolveAndAccept(href)?.let { url ->
                        found.putIfAbsent(UrlUtils.canonicalKey(url), url)
                    }
                }
            }
        }

        // 1. Explicit rel="next" and data-next attributes
        doc.select("a[rel~=next], link[rel~=next], a[data-next-page], button[data-next-page]").forEach { el ->
            val attr = el.attr("href").ifBlank { el.attr("data-next-page") }
            resolveAndAccept(attr)?.let { url ->
                found.putIfAbsent(UrlUtils.canonicalKey(url), url)
            }
        }

        // 2. Numeric pagination patterns & next buttons inside pagination bars/tables
        val pageQueryRegex = Regex("""[?&](?:p|page|pg|paged|start|offset|from|pageNum)=\d+""", RegexOption.IGNORE_CASE)
        val pagePathRegex = Regex("""/(?:page|p)/\d+(?:/|$|\?)""", RegexOption.IGNORE_CASE)
        val nextTextSet = setOf(">", "»", "›", "next", "next ›", "next »", "next page", "load more", "بعدی", "صفحه بعد")

        doc.select("a[href]").forEach { a ->
            val rawHref = a.attr("href")
            val text = a.text().trim().lowercase()
            val aria = a.attr("aria-label").trim().lowercase()
            val testId = a.attr("data-testid").trim().lowercase()
            val inPager = a.closest(".pagination, .pager, .ptt, .ptb, .pages, nav[aria-label*=pag], td.ptds, div[class*=pag], section[class*=pag]") != null
            val matchesPattern = pageQueryRegex.containsMatchIn(rawHref) || pagePathRegex.containsMatchIn(rawHref)
            val isNextButton = text in nextTextSet || aria.contains("next") || testId.contains("next") ||
                a.hasClass("next") || a.hasClass("pagination-next")
            val isNumericInPager = inPager && text.matches(Regex("""^\d{1,3}$"""))

            if (isNextButton || isNumericInPager || (matchesPattern && (inPager || text.matches(Regex("""^\d{1,3}$""")) || aria.contains("page")))) {
                resolveAndAccept(rawHref)?.let { url ->
                    found.putIfAbsent(UrlUtils.canonicalKey(url), url)
                }
            }
        }

        return found.values.toList()
    }

    suspend fun crawlGalleryIndexPages(
        startUrl: String,
        firstParsed: PageParseResult,
        prefs: AppPreferences = HttpClientProvider.currentPrefs,
        onIndexProgress: (scannedPages: Int, totalPages: Int, uniqueItemLinks: Int) -> Unit
    ): MultiPageCrawlResult {
        val maxPages = prefs.deepScanMaxPages.coerceIn(1, 50)
        val mergedLinks = LinkedHashMap<String, String>() // canonicalKey -> itemUrl
        val urlByKey = HashMap<String, String>()

        fun addLinks(links: List<Pair<String, String>>) {
            links.forEach { (itemUrl, thumb) ->
                val clean = itemUrl.substringBefore('#')
                val key = UrlUtils.canonicalKey(clean)
                if (!urlByKey.containsKey(key)) {
                    urlByKey[key] = clean
                    mergedLinks[key] = thumb
                } else if (mergedLinks[key].isNullOrBlank() && thumb.isNotBlank()) {
                    mergedLinks[key] = thumb
                }
            }
        }

        addLinks(firstParsed.galleryLinks)
        if (!prefs.deepScanAllPages || maxPages <= 1 || firstParsed.paginationUrls.isEmpty()) {
            return MultiPageCrawlResult(
                galleryLinks = mergedLinks.entries.mapNotNull { (k, thumb) -> urlByKey[k]?.let { it to thumb } },
                pagesScanned = 1,
                totalDiscoveredPages = 1
            )
        }

        val visited = HashSet<String>().apply { add(UrlUtils.canonicalKey(startUrl.substringBefore('#'))) }
        val queue = ArrayDeque<String>()
        val queuedKeys = HashSet<String>()

        firstParsed.paginationUrls.forEach { url ->
            val key = UrlUtils.canonicalKey(url)
            if (key !in visited && queuedKeys.add(key)) queue.add(url)
        }

        val delayMs = prefs.deepScanDelayMs.coerceIn(0, 2000).toLong()
        var pagesScanned = 1
        var collectedImages: List<ExtractedImage> = firstParsed.images
        onIndexProgress(pagesScanned, (pagesScanned + queue.size).coerceAtMost(maxPages), mergedLinks.size)

        while (queue.isNotEmpty() && pagesScanned < maxPages) {
            val nextUrl = queue.removeFirst()
            val nextKey = UrlUtils.canonicalKey(nextUrl)
            if (!visited.add(nextKey)) continue

            if (delayMs > 0L) delay(delayMs)
            val fetchRes = fetchHtmlWithStatus(nextUrl, referer = startUrl, prefs = prefs)
            if (fetchRes.isRateLimited) {
                break
            }
            val pageHtml = fetchRes.html
            pagesScanned++

            if (!pageHtml.isNullOrBlank()) {
                val parsedPage = parseDocument(pageHtml, nextUrl, prefs = prefs)
                addLinks(parsedPage.galleryLinks)
                if (parsedPage.images.isNotEmpty()) {
                    collectedImages = mergeUniqueImages(collectedImages, parsedPage.images)
                }
                parsedPage.paginationUrls.forEach { discovered ->
                    val dKey = UrlUtils.canonicalKey(discovered)
                    if (dKey !in visited && queuedKeys.add(dKey) && (pagesScanned + queue.size) < maxPages) {
                        queue.add(discovered)
                    }
                }
            }
            val estTotal = (pagesScanned + queue.size).coerceAtMost(maxPages)
            onIndexProgress(pagesScanned, estTotal, mergedLinks.size)
        }

        val deduped = mergedLinks.entries.mapNotNull { (k, thumb) -> urlByKey[k]?.let { it to thumb } }
        val hitCap = queue.isNotEmpty() && pagesScanned >= maxPages
        return MultiPageCrawlResult(
            galleryLinks = deduped,
            pagesScanned = pagesScanned,
            totalDiscoveredPages = pagesScanned + queue.size,
            stoppedAtMaxPages = hitCap,
            pageImages = collectedImages
        )
    }

    suspend fun resolveOriginalUrls(
        images: List<ExtractedImage>,
        referer: String,
        prefs: AppPreferences = HttpClientProvider.currentPrefs
    ): List<ExtractedImage> = coroutineScope {
        val semaphore = Semaphore(prefs.deepScanWorkers.coerceIn(1, 10))
        val probeCount = AtomicInteger(0)
        val maxProbes = if (prefs.deepScanUnlimited) Int.MAX_VALUE else prefs.deepScanLimit.coerceIn(5, 500)

        images.map { img ->
            async(Dispatchers.IO) {
                if (img.isTrackingPixel || img.isDeepScanned || img.isSpriteTile) return@async img
                // Skip redundant HEAD/probe requests when dimensions and MIME format are already known from srcset/JSON-LD/HTML
                val hasKnownDimensions = (img.width != null && img.width > 0) && (img.height != null && img.height > 0)
                val hasKnownFormat = img.format != ImageFormat.UNKNOWN
                val isRichMetadataSource = img.sourceType == ImageSourceType.SRCSET ||
                    img.sourceType == ImageSourceType.JSON_LD ||
                    img.sourceType == ImageSourceType.META_OG
                if (hasKnownDimensions && hasKnownFormat &&
                    (isRichMetadataSource || maxOf(img.width ?: 0, img.height ?: 0) >= 600)
                ) {
                    return@async img
                }
                val candidates = UrlUtils.buildOriginalUrlCandidates(img.url)
                    .filterNot { it.substringBefore('#') == img.url.substringBefore('#') }
                if (candidates.isEmpty() || probeCount.get() >= maxProbes) return@async img
                probeCount.incrementAndGet()

                semaphore.withPermit {
                    for (candidate in candidates.take(2)) {
                        val probe = probeImageUrl(candidate, referer, prefs)
                        if (probe != null) {
                            val newFormat = ImageFormat.fromUrlOrMime(candidate, probe.mimeType)
                            return@withPermit img.copy(
                                url = candidate,
                                previewUrl = img.previewUrl,
                                format = if (newFormat != ImageFormat.UNKNOWN) newFormat else img.format,
                                fileSizeBytes = probe.contentLength ?: img.fileSizeBytes,
                                isResolvedOriginal = true,
                                sourceType = ImageSourceType.RESOLVED_ORIGINAL,
                                filename = UrlUtils.deriveFilename(candidate, newFormat, img.orderIndex)
                            )
                        }
                    }
                    img
                }
            }
        }.awaitAll()
    }

    data class DeepScanBatchResult(
        val images: List<ExtractedImage>,
        val skippedOrBlockedCount: Int,
        val rateLimited: Boolean = false
    )

    suspend fun deepScanGalleryLinks(
        galleryLinks: List<Pair<String, String>>,
        sourceUrl: String,
        prefs: AppPreferences = HttpClientProvider.currentPrefs,
        onProgress: (scanned: Int, total: Int, foundSoFar: Int) -> Unit,
        onImageFound: ((ExtractedImage) -> Unit)? = null
    ): List<ExtractedImage> = deepScanGalleryLinksWithStats(
        galleryLinks = galleryLinks,
        sourceUrl = sourceUrl,
        prefs = prefs,
        onProgress = onProgress,
        onImageFound = onImageFound
    ).images

    suspend fun deepScanGalleryLinksWithStats(
        galleryLinks: List<Pair<String, String>>,
        sourceUrl: String,
        prefs: AppPreferences = HttpClientProvider.currentPrefs,
        onProgress: (scanned: Int, total: Int, foundSoFar: Int) -> Unit,
        onImageFound: ((ExtractedImage) -> Unit)? = null,
        onItemScanned: ((itemPageUrl: String) -> Unit)? = null
    ): DeepScanBatchResult = coroutineScope {
        val targets = if (prefs.deepScanUnlimited) galleryLinks else galleryLinks.take(prefs.deepScanLimit.coerceIn(5, 500))
        if (targets.isEmpty()) return@coroutineScope DeepScanBatchResult(emptyList(), 0)

        // Apply gentle default pacing when user left delay at 0 to avoid triggering HTTP 429 / Error 1015
        val effectiveWorkers = if (prefs.deepScanDelayMs == 0) {
            prefs.deepScanWorkers.coerceIn(1, 2)
        } else {
            prefs.deepScanWorkers.coerceIn(1, 10)
        }
        val delayMs = if (prefs.deepScanDelayMs == 0) {
            250L
        } else {
            prefs.deepScanDelayMs.coerceIn(0, 2000).toLong()
        }
        val semaphore = Semaphore(effectiveWorkers)
        val scanned = AtomicInteger(0)
        val found = AtomicInteger(0)
        val skipped = AtomicInteger(0)
        val skipped403 = AtomicInteger(0)
        val rateLimitTripped = java.util.concurrent.atomic.AtomicBoolean(false)
        val deepStartMs = System.currentTimeMillis()
        DiagnosticLogger.info(
            LogCategory.DEEP_SCAN,
            "Deep Scan start host=${DiagnosticLogger.safeHost(sourceUrl)} targets=${targets.size}/${galleryLinks.size} workers=$effectiveWorkers delay=${delayMs}ms unlimited=${prefs.deepScanUnlimited}"
        )

        val results = targets.mapIndexed { idx, (itemPageUrl, thumbPreviewUrl) ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val itemHost = DiagnosticLogger.safeHost(itemPageUrl)
                    if (rateLimitTripped.get()) {
                        skipped.incrementAndGet()
                        onProgress(scanned.incrementAndGet(), targets.size, found.get())
                        return@withPermit null
                    }
                    if (delayMs > 0L && idx > 0) delay(delayMs)
                    if (rateLimitTripped.get()) {
                        skipped.incrementAndGet()
                        onProgress(scanned.incrementAndGet(), targets.size, found.get())
                        return@withPermit null
                    }
                    var fetch = fetchHtmlWithStatus(itemPageUrl, referer = sourceUrl, prefs = prefs)
                    if (fetch.isRateLimited) {
                        if (rateLimitTripped.compareAndSet(false, true)) {
                            DiagnosticLogger.error(
                                LogCategory.DEEP_SCAN,
                                "Circuit breaker tripped on item #${idx + 1} host=$itemHost status=${fetch.statusCode ?: 429} (Error 1015 / HTTP 429)"
                            )
                        }
                        skipped.incrementAndGet()
                        onProgress(scanned.incrementAndGet(), targets.size, found.get())
                        return@withPermit null
                    }
                    // Retry once only for non-rate-limit transient empty/403 responses
                    if (fetch.html.isNullOrBlank() || fetch.isBlocked) {
                        val backoffMs = (800L..1200L).random()
                        DiagnosticLogger.debug(
                            LogCategory.DEEP_SCAN,
                            "Retrying item #${idx + 1} host=$itemHost status=${fetch.statusCode ?: "empty"} in ${backoffMs}ms"
                        )
                        delay(backoffMs)
                        if (rateLimitTripped.get()) {
                            skipped.incrementAndGet()
                            onProgress(scanned.incrementAndGet(), targets.size, found.get())
                            return@withPermit null
                        }
                        HttpClientProvider.syncWebViewCookiesForUrl(itemPageUrl)
                        fetch = fetchHtmlWithStatus(itemPageUrl, referer = sourceUrl, prefs = prefs)
                        if (fetch.isRateLimited) {
                            if (rateLimitTripped.compareAndSet(false, true)) {
                                DiagnosticLogger.error(
                                    LogCategory.DEEP_SCAN,
                                    "Circuit breaker tripped on retry item #${idx + 1} host=$itemHost status=${fetch.statusCode ?: 429} (Error 1015 / HTTP 429)"
                                )
                            }
                            skipped.incrementAndGet()
                            onProgress(scanned.incrementAndGet(), targets.size, found.get())
                            return@withPermit null
                        }
                    }
                    val html = fetch.html
                    val bestImage = if (!html.isNullOrBlank()) {
                        extractBestHeroImage(html, itemPageUrl, thumbPreviewUrl, idx, prefs)
                    } else null
                    if (bestImage == null) {
                        skipped.incrementAndGet()
                        val reason = when {
                            !fetch.isRateLimited && fetch.statusCode == 403 -> {
                                skipped403.incrementAndGet()
                                "HTTP 403"
                            }
                            html.isNullOrBlank() -> "empty/blocked (${fetch.statusCode ?: "no status"})"
                            else -> "no hero image matched"
                        }
                        DiagnosticLogger.warn(
                            LogCategory.DEEP_SCAN,
                            "Skipped item #${idx + 1}/${targets.size} host=$itemHost reason=$reason"
                        )
                    } else {
                        found.incrementAndGet()
                        if (!rateLimitTripped.get()) {
                            onImageFound?.invoke(bestImage)
                        }
                    }
                    onItemScanned?.invoke(itemPageUrl)
                    val currentScanned = scanned.incrementAndGet()
                    onProgress(currentScanned, targets.size, found.get())
                    bestImage
                }
            }
        }.awaitAll().filterNotNull()

        val unique = results.distinctBy { it.url.substringBefore('#') }
        val totalMs = (System.currentTimeMillis() - deepStartMs).coerceAtLeast(0L)
        val detail403 = if (skipped403.get() > 0) " (${skipped403.get()} HTTP 403)" else ""
        val cbNote = if (rateLimitTripped.get()) " [circuitBreaker=TRIPPED]" else ""
        DiagnosticLogger.info(
            LogCategory.DEEP_SCAN,
            "Deep Scan done host=${DiagnosticLogger.safeHost(sourceUrl)} found=${unique.size} skipped=${skipped.get()}$detail403 total=${targets.size} elapsed=${totalMs}ms$cbNote"
        )
        DeepScanBatchResult(
            images = unique,
            skippedOrBlockedCount = skipped.get(),
            rateLimited = rateLimitTripped.get()
        )
    }

    private suspend fun extractBestHeroImage(
        html: String,
        itemPageUrl: String,
        thumbPreviewUrl: String,
        orderHint: Int,
        prefs: AppPreferences
    ): ExtractedImage? {
        val doc = Jsoup.parse(html, itemPageUrl)
        val parsed = parseDocument(html, itemPageUrl, prefs = prefs.copy(standardHtmlEnabled = true))

        fun resolveUrl(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isBlank() || trimmed.startsWith("data:", true) || trimmed.startsWith("blob:", true)) return null
            return runCatching { java.net.URI(itemPageUrl).resolve(trimmed).toString() }.getOrNull()
        }

        fun isJunkUrl(url: String): Boolean {
            val l = url.lowercase()
            return l.contains("logo") || l.contains("sprite") || l.contains("favicon") ||
                l.contains("badge") || l.contains("avatar") || l.contains("icon") ||
                l.contains("blank.") || l.contains("spacer") || l.contains("loading") ||
                l.endsWith(".svg") || l.endsWith(".ico")
        }

        fun buildHeroResult(
            finalUrl: String,
            mime: String? = null,
            w: Int? = null,
            h: Int? = null,
            sizeBytes: Long? = null
        ): ExtractedImage {
            val fmt = ImageFormat.fromUrlOrMime(finalUrl, mime)
            val fallbackThumb = thumbPreviewUrl
                .takeIf { it.isNotBlank() && !isJunkUrl(it) && it != finalUrl }
            return ExtractedImage(
                id = UrlUtils.canonicalKey(finalUrl),
                url = finalUrl,
                // Always prefer the real resolved viewer image URL with itemPageUrl as referer, falling back to thumbnail only if blank
                previewUrl = finalUrl.ifBlank { thumbPreviewUrl },
                pageUrl = itemPageUrl,
                filename = UrlUtils.deriveFilename(finalUrl, fmt, orderHint),
                altText = parsed.pageTitle,
                format = fmt,
                width = w?.takeIf { it > 0 },
                height = h?.takeIf { it > 0 },
                fileSizeBytes = sizeBytes,
                sourceType = ImageSourceType.DEEP_SCAN,
                isDeepScanned = true,
                referer = itemPageUrl,
                orderIndex = orderHint,
                fallbackThumbnailUrl = fallbackThumb
            )
        }

        // Priority 1: Explicit viewer main <img> elements (e.g. #img, class="main|full|image|viewer")
        val prioritySelectors = listOf(
            "img#img",
            "img#image",
            "img#main-image",
            "img[id*=viewer]",
            "img[class*=main]",
            "img[class*=full]",
            "img[class*=viewer]",
            "img[class*=image]"
        )
        for (selector in prioritySelectors) {
            for (el in doc.select(selector)) {
                val rawSrc = el.attr("data-full-url")
                    .ifBlank { el.attr("data-original") }
                    .ifBlank { el.attr("data-src") }
                    .ifBlank { el.attr("src") }
                val abs = resolveUrl(rawSrc) ?: continue
                if (isJunkUrl(abs)) continue
                val w = el.attr("width").toIntOrNull()
                val h = el.attr("height").toIntOrNull()
                if ((w != null && w in 1..48) || (h != null && h in 1..48)) continue
                return buildHeroResult(abs, w = w, h = h)
            }
        }

        // Priority 2: Open Graph / Twitter meta hero image
        val ogCandidate = parsed.images.firstOrNull {
            it.sourceType == ImageSourceType.META_OG && !it.isTrackingPixel && !isJunkUrl(it.url)
        }
        if (ogCandidate != null) {
            return buildHeroResult(ogCandidate.url, w = ogCandidate.width, h = ogCandidate.height)
        }

        // Priority 3: Largest content <img> (excluding tiny icons, avatars, badges, sprites)
        val contentCandidates = parsed.images.filterNot { img ->
            img.isTrackingPixel || img.isSpriteTile || isJunkUrl(img.url) ||
                ((img.width != null && img.width in 1..60) && (img.height != null && img.height in 1..60))
        }
        val bestContent = contentCandidates.maxByOrNull { img ->
            var score = img.pixelArea
            if (img.sourceType == ImageSourceType.SRCSET) score += 250_000L
            if (img.url.contains("full", true) || img.url.contains("original", true) || img.url.contains("large", true)) {
                score += 200_000L
            }
            score
        }
        if (bestContent != null) {
            return buildHeroResult(bestContent.url, w = bestContent.width, h = bestContent.height)
        }

        // Priority 4: Fallback to direct image <a> links, strictly verifying Content-Type for redirect scripts like fullimg.php
        val hrefLinks = doc.select("a[href]").mapNotNull { el ->
            val abs = resolveUrl(el.attr("href")) ?: return@mapNotNull null
            if (isJunkUrl(abs) || abs.contains("thumb", true) || abs.contains("small", true)) return@mapNotNull null
            val looksDirect = UrlUtils.isDirectImageUrl(abs)
            val looksFullScript = abs.contains("fullimg", true) || abs.contains("getimage", true) || abs.contains("download", true)
            if (looksDirect || looksFullScript) abs to looksFullScript else null
        }.take(3)

        for ((href, needsStrictProbe) in hrefLinks) {
            val knownFormat = ImageFormat.fromUrlOrMime(href)
            if (needsStrictProbe && knownFormat == ImageFormat.UNKNOWN) {
                val probe = probeImageUrl(href, itemPageUrl, prefs)
                if (probe != null && probe.mimeType?.startsWith("image/", ignoreCase = true) == true) {
                    return buildHeroResult(href, mime = probe.mimeType, sizeBytes = probe.contentLength)
                }
            } else {
                return buildHeroResult(href)
            }
        }

        // Last-resort fallback: preserve non-empty thumbnail preview with itemPageUrl referer
        if (thumbPreviewUrl.isNotBlank() && !isJunkUrl(thumbPreviewUrl)) {
            return buildHeroResult(thumbPreviewUrl)
        }
        return null
    }

    fun combineDeepScanResults(
        deepImages: List<ExtractedImage>,
        pageImages: List<ExtractedImage>,
        resultMode: DeepScanResultMode
    ): List<ExtractedImage> {
        return when (resultMode) {
            DeepScanResultMode.REPLACE_THUMBNAIL -> {
                val replacedThumbs = deepImages
                    .flatMap { listOfNotNull(it.previewUrl, it.fallbackThumbnailUrl) }
                    .map { it.substringBefore('#') }
                    .filter { it.isNotBlank() }
                    .toSet()
                val replacedPages = deepImages
                    .mapNotNull { it.pageUrl?.substringBefore('#') }
                    .filter { it.isNotBlank() }
                    .toSet()
                val filteredPage = pageImages.filterNot { img ->
                    val pageMatch = img.pageUrl?.substringBefore('#') in replacedPages
                    val thumbMatch = !img.isSpriteTile && img.url.substringBefore('#') in replacedThumbs
                    pageMatch || thumbMatch
                }
                mergeUniqueImages(deepImages, filteredPage)
            }
            DeepScanResultMode.KEEP_BOTH -> {
                mergeUniqueImages(deepImages, pageImages)
            }
        }
    }

    fun mergeUniqueImages(
        primary: List<ExtractedImage>,
        secondary: List<ExtractedImage>
    ): List<ExtractedImage> {
        val map = LinkedHashMap<String, ExtractedImage>()
        var index = 0
        (primary + secondary).forEach { img ->
            val key = uniqueKey(img.url, img.cropRect)
            val existing = map[key]
            if (existing == null) {
                map[key] = img.copy(orderIndex = index++)
            } else {
                map[key] = existing.copy(
                    previewUrl = if (img.isDeepScanned) img.previewUrl else existing.previewUrl,
                    pageUrl = existing.pageUrl ?: img.pageUrl,
                    width = existing.width ?: img.width,
                    height = existing.height ?: img.height,
                    fileSizeBytes = existing.fileSizeBytes ?: img.fileSizeBytes,
                    altText = existing.altText.ifBlank { img.altText },
                    isDeepScanned = existing.isDeepScanned || img.isDeepScanned,
                    isResolvedOriginal = existing.isResolvedOriginal || img.isResolvedOriginal,
                    fallbackThumbnailUrl = existing.fallbackThumbnailUrl ?: img.fallbackThumbnailUrl
                )
            }
        }
        return map.values.toList()
    }

    fun fromJsCandidates(
        candidates: List<JsExtractedCandidate>,
        baseUrl: String,
        sourceType: ImageSourceType
    ): List<ExtractedImage> {
        val result = LinkedHashMap<String, ExtractedImage>()
        val spriteCounts = HashMap<String, Int>()
        var idx = 0
        candidates.forEach { c ->
            val clean = c.url.trim()
            if (clean.isBlank() || clean.startsWith("data:", ignoreCase = true) || clean.startsWith("blob:", ignoreCase = true)) {
                return@forEach
            }
            val key = uniqueKey(clean, c.cropRect)
            if (result.containsKey(key)) return@forEach
            val format = ImageFormat.fromUrlOrMime(clean)
            val isTiny = (c.width != null && c.width in 1..9) && (c.height != null && c.height in 1..9)
            val baseFilename = UrlUtils.deriveFilename(clean, format, idx)
            val finalFilename = if (c.cropRect != null) {
                val baseUrlKey = clean.substringBefore('#')
                val nextCount = (spriteCounts[baseUrlKey] ?: 0) + 1
                spriteCounts[baseUrlKey] = nextCount
                val base = baseFilename.substringBeforeLast('.')
                val ext = baseFilename.substringAfterLast('.', "jpg")
                "${base}_tile_${nextCount.toString().padStart(2, '0')}.$ext"
            } else baseFilename

            result[key] = ExtractedImage(
                id = UrlUtils.canonicalKey(key),
                url = clean,
                previewUrl = clean,
                pageUrl = c.pageUrl,
                filename = finalFilename,
                altText = c.alt.trim(),
                format = format,
                width = c.width?.takeIf { it > 0 },
                height = c.height?.takeIf { it > 0 },
                sourceType = sourceType,
                isTrackingPixel = isTiny,
                referer = baseUrl.ifBlank { null },
                orderIndex = idx++,
                cropRect = c.cropRect
            )
        }
        return result.values.toList()
    }

    private data class ProbeInfo(val mimeType: String?, val contentLength: Long?)

    private suspend fun probeImageUrl(url: String, referer: String, prefs: AppPreferences): ProbeInfo? {
        val headReq = HttpClientProvider.buildRequest(
            url = url,
            referer = referer,
            accept = "image/*,*/*;q=0.8",
            headOnly = true
        )
        var lastHeadStatus = 0
        val headResult = HttpClientProvider.executeWithRetry(
            request = headReq,
            timeoutSec = prefs.deepScanTimeoutSec,
            maxRetries = prefs.maxRetries.coerceAtMost(1),
            retryOn429 = false,
            onStatusCode = { lastHeadStatus = it }
        ) { res ->
            val mime = res.header("Content-Type")
            if (mime != null && !mime.startsWith("image/", ignoreCase = true)) return@executeWithRetry null
            val len = res.header("Content-Length")?.toLongOrNull()
            if (len != null && len < 1024L) return@executeWithRetry null
            ProbeInfo(mime, len)
        }
        if (headResult != null) return headResult
        // Do not send a second Range request if server already returned 404, 410, or 429
        if (lastHeadStatus in listOf(404, 410, 429)) return null

        val rangeReq = HttpClientProvider.buildRequest(
            url = url,
            referer = referer,
            accept = "image/*,*/*;q=0.8",
            extraHeaders = mapOf("Range" to "bytes=0-1023")
        )
        return HttpClientProvider.executeWithRetry(
            request = rangeReq,
            timeoutSec = prefs.deepScanTimeoutSec,
            maxRetries = 0,
            retryOn429 = false
        ) { res ->
            val mime = res.header("Content-Type")
            if (mime != null && !mime.startsWith("image/", ignoreCase = true)) return@executeWithRetry null
            val contentRangeTotal = res.header("Content-Range")
                ?.substringAfter('/', "")
                ?.toLongOrNull()
            val len = contentRangeTotal ?: res.header("Content-Length")?.toLongOrNull()
            ProbeInfo(mime, len)
        }
    }

    private fun extractImagesFromJsonLd(rawJson: String): List<String> {
        val urls = mutableListOf<String>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    if (node.has("image")) {
                        when (val imgVal = node.opt("image")) {
                            is String -> if (imgVal.startsWith("http", true)) urls.add(imgVal)
                            is JSONObject -> {
                                imgVal.optString("url").takeIf { it.startsWith("http", true) }?.let { urls.add(it) }
                                imgVal.optString("contentUrl").takeIf { it.startsWith("http", true) }?.let { urls.add(it) }
                            }
                            is JSONArray -> walk(imgVal)
                        }
                    }
                    if (node.has("contentUrl")) {
                        node.optString("contentUrl").takeIf { it.startsWith("http", true) }?.let { urls.add(it) }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k != "image" && k != "contentUrl") {
                            walk(node.opt(k))
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val item = node.opt(i)
                        if (item is String && item.startsWith("http", true)) {
                            urls.add(item)
                        } else {
                            walk(item)
                        }
                    }
                }
            }
        }
        runCatching {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) walk(JSONArray(trimmed))
            else if (trimmed.startsWith("{")) walk(JSONObject(trimmed))
        }
        return urls
    }
}
