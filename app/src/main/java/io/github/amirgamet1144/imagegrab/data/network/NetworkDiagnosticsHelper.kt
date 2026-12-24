package io.github.amirgamet1144.imagegrab.data.network

import okhttp3.Response
import java.text.SimpleDateFormat
import java.util.Locale

data class RateLimitInfo(
    val isCloudflare1015: Boolean,
    /** مدتی که سرور خواسته صبر کنیم؛ null یعنی چیزی نگفته */
    val retryAfterMs: Long?
)

object NetworkDiagnosticsHelper {

    private val CF_1015 = Regex("""error(\s+code)?\s*:?\s*1015|you are being rate limited""", RegexOption.IGNORE_CASE)

    /** 1015 کد HTTP نیست؛ کد خطای Cloudflare داخل بدنه‌ی پاسخ است (معمولاً همراه 429). */
    fun inspect(response: Response): RateLimitInfo? {
        if (response.isSuccessful) return null
        val body = if (response.code in listOf(403, 429, 503)) {
            runCatching { response.peekBody(16_384L).string() }.getOrDefault("")
        } else ""
        val is1015 = CF_1015.containsMatchIn(body)
        if (response.code != 429 && !is1015) return null
        return RateLimitInfo(is1015, parseRetryAfter(response.header("Retry-After")))
    }

    /** ثانیه یا تاریخ HTTP، بدون سقف ۲۰ ثانیه‌ای */
    private fun parseRetryAfter(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        value.toLongOrNull()?.let { return it.coerceIn(0L, 86_400L) * 1000L }
        return runCatching {
            val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
            val parsed = format.parse(value) ?: return@runCatching null
            (parsed.time - System.currentTimeMillis()).coerceAtLeast(0L)
        }.getOrNull()
    }
}
