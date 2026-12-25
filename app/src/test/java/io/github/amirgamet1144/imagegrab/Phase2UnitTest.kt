package io.github.amirgamet1144.imagegrab

import io.github.amirgamet1144.imagegrab.data.extraction.ImageHashHelper
import io.github.amirgamet1144.imagegrab.data.network.NetscapeCookieHelper
import io.github.amirgamet1144.imagegrab.domain.model.ExtractedImage
import io.github.amirgamet1144.imagegrab.domain.model.FilenameTemplateFormatter
import io.github.amirgamet1144.imagegrab.domain.model.ImageFormat
import io.github.amirgamet1144.imagegrab.domain.model.RecipeParseResult
import io.github.amirgamet1144.imagegrab.domain.model.SiteRecipe
import io.github.amirgamet1144.imagegrab.domain.model.SiteRecipeValidator
import io.github.amirgamet1144.imagegrab.domain.model.ZeroPadWidth
import io.github.amirgamet1144.imagegrab.util.LogExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase2UnitTest {

    @Test
    fun dHash_detectsIdenticalAndNearDuplicates_keepsHighestRes() {
        val grad = IntArray(9 * 8) { idx -> (idx % 9) * 25 }
        val reversed = IntArray(9 * 8) { idx -> (8 - (idx % 9)) * 25 }
        val h1 = ImageHashHelper.computeDHashFromLuminance(grad)
        val h2 = ImageHashHelper.computeDHashFromLuminance(reversed)
        assertEquals(64, ImageHashHelper.hammingDistance(h1, h2))

        // Flip 2 bits -> Hamming distance == 2 (<= 5)
        val hNear = h1 xor 0b11L
        assertEquals(2, ImageHashHelper.hammingDistance(h1, hNear))

        val small = ExtractedImage(
            id = "small",
            url = "https://example.com/small.jpg",
            filename = "small.jpg",
            format = ImageFormat.JPG,
            width = 400,
            height = 300,
            orderIndex = 0
        )
        val highRes = ExtractedImage(
            id = "high",
            url = "https://example.com/high.jpg",
            filename = "high.jpg",
            format = ImageFormat.JPG,
            width = 2400,
            height = 1800,
            orderIndex = 1
        )
        val unique = ExtractedImage(
            id = "uniq",
            url = "https://example.com/uniq.jpg",
            filename = "uniq.jpg",
            format = ImageFormat.JPG,
            width = 800,
            height = 600,
            orderIndex = 2
        )

        val dedup = ImageHashHelper.deduplicateByDHash(
            images = listOf(small, highRes, unique),
            hashes = mapOf("small" to h1, "high" to hNear, "uniq" to h2),
            maxDistance = 5
        )
        assertEquals(1, dedup.hiddenCount)
        assertEquals(setOf("high", "uniq"), dedup.keptIds)
    }

    @Test
    fun netscapeCookies_parsesHttpOnly_validatesAndRoundTrips() {
        val now = 1_700_000_000L
        val future = now + 86_400L
        val past = now - 86_400L
        val raw = """
            # Netscape HTTP Cookie File
            #HttpOnly_.sub.example.co.uk	TRUE	/gallery	TRUE	$future	sid	secret123
              #HttpOnly_indented.example.com	FALSE	/	TRUE	notanumber	tok	abc
            cdn.example.com	FALSE	/	FALSE	0	theme	dark
            expired.example.com	FALSE	/	FALSE	$past	old	val
            bad domain	FALSE	/	FALSE	$future	x	y
            malformed_line_without_tabs
        """.trimIndent()

        val parsed = NetscapeCookieHelper.parse(raw, nowEpochSec = now)
        assertEquals(3, parsed.entries.size)
        assertEquals(3, parsed.skippedLines)
        assertTrue(parsed.entries[0].httpOnly)
        assertEquals("example.co.uk", parsed.entries[0].rootDomain)
        assertTrue(parsed.entries[1].httpOnly)
        assertEquals(0L, parsed.entries[1].expiresAtEpochSec)
        assertEquals("example.com", parsed.entries[2].rootDomain)

        val exported = NetscapeCookieHelper.export(parsed.entries)
        assertTrue(exported.contains("#HttpOnly_.sub.example.co.uk"))
        val reparsed = NetscapeCookieHelper.parse(exported, nowEpochSec = now)
        assertEquals(3, reparsed.entries.size)

        // Ensure diagnostic log scrubber redacts Netscape cookie lines
        val scrubbed = LogExportHelper.scrubSensitiveData(raw)
        assertFalse(scrubbed.contains("secret123"))
        assertTrue(scrubbed.contains("[redacted-cookie-line]"))
    }

    @Test
    fun filenameFormatter_expandsAllTokensAndSanitizes() {
        val formatted = FilenameTemplateFormatter.format(
            pattern = "{domain}/{title}_{date}_{w}x{h}_{index}.{ext}",
            domain = "gallery.example.com",
            title = "Summer: Trip? 2026",
            width = 1920,
            height = 1080,
            index = 4,
            totalCount = 120,
            zeroPadWidth = ZeroPadWidth.AUTO,
            extension = "PNG",
            dateOverride = "2026-12-25"
        )
        assertEquals("gallery.example.com_Summer_Trip_2026_2026-12-25_1920x1080_005.png", formatted.fileName)
        assertEquals("png", formatted.extension)

        // Ensure {ext} without a leading dot never truncates at the dot inside {domain}
        val noDotExt = FilenameTemplateFormatter.format(
            pattern = "{domain}_{title}_{ext}",
            domain = "example.com",
            title = "My*Gallery|Set",
            width = null,
            height = null,
            index = 0,
            totalCount = 10,
            zeroPadWidth = ZeroPadWidth.AUTO,
            extension = "webp"
        )
        assertEquals("example.com_My_Gallery_Set.webp", noDotExt.fileName)
    }

    @Test
    fun siteRecipeValidator_validatesSafePatternsAndBlocksUnsafeInput() {
        val json = """
            {
              "name": "Demo Gallery",
              "domainPattern": "*.demo.example.com",
              "imageSelector": "div.grid img",
              "originalAttr": "data-full",
              "nextPageSelector": "a.next",
              "headers": {
                "Accept-Language": "fa,en;q=0.9",
                "Host": "evil.com",
                "X-Bad": "val\r\nInjected: 1"
              },
              "enabled": true
            }
        """.trimIndent()
        val res = SiteRecipeValidator.parseJson(json)
        assertTrue(res is RecipeParseResult.Success)
        val recipe = (res as RecipeParseResult.Success).recipes.first()
        assertTrue(SiteRecipeValidator.matchesDomain(recipe, "https://img.demo.example.com/album"))
        assertFalse(SiteRecipeValidator.matchesDomain(recipe, "https://other.org/album"))
        assertEquals(mapOf("Accept-Language" to "fa,en;q=0.9"), recipe.headers)

        // Unsafe ReDoS patterns rejected
        assertTrue(SiteRecipeValidator.validate(SiteRecipe(id = "bad1", name = "Bad", domainPattern = "(a+)+$", imageSelector = "img")) != null)
        assertTrue(SiteRecipeValidator.validate(SiteRecipe(id = "bad2", name = "Bad", domainPattern = "(a{1,})+", imageSelector = "img")) != null)
        assertTrue(SiteRecipeValidator.validate(SiteRecipe(id = "bad3", name = "Bad", domainPattern = "((a+))+", imageSelector = "img")) != null)

        // Invalid CSS selector rejected safely
        assertTrue(SiteRecipeValidator.validate(SiteRecipe(id = "css", name = "BadCss", domainPattern = "example.com", imageSelector = "div[[[bad")) != null)

        // Malformed JSON returns friendly Error
        assertTrue(SiteRecipeValidator.parseJson("{not valid json") is RecipeParseResult.Error)
    }

    @Test
    fun imageMagicBytes_validatesFormats_rejectsHtml_andComputesSafeSampleSize() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val webp = "RIFF\u0024\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.ISO_8859_1)
        val avif = byteArrayOf(0, 0, 0, 0x1C) + "ftypavif".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0, 0, 0, 0)
        val html = "<!DOCTYPE html><html><body>Error</body></html>".toByteArray(Charsets.ISO_8859_1)

        assertEquals("jpg", io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.validatePayload("image/jpeg", jpeg)?.extension)
        assertEquals("png", io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.validatePayload("application/octet-stream", png)?.extension)
        assertEquals("webp", io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.validatePayload("image/jpeg", webp)?.extension)
        assertEquals("avif", io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.validatePayload("image/jpeg", avif)?.extension)
        assertEquals(null, io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.validatePayload("text/html", html))
        assertEquals(null, io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.validatePayload("image/jpeg", html))

        // Extension auto-correction
        assertEquals("photo.webp", io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.replaceExtension("photo.jpg", "webp"))
        assertEquals("shot.avif", io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.replaceExtension("shot.jpg", "avif"))
        assertEquals("keep.jpg", io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.replaceExtension("keep.jpg", "jpg"))

        // OOM-safe power-of-2 sample size for huge 8000x12000 image
        val sample = io.github.amirgamet1144.imagegrab.data.download.ImageMagicBytes.computeSafeSampleSize(
            srcW = 8000,
            srcH = 12000,
            maxDimensionCap = 4096
        )
        assertTrue(sample >= 4)
        assertTrue((8000 / sample) <= 4096 && (12000 / sample) <= 4096)
    }
}
