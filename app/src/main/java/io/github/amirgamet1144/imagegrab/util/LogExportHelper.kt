package io.github.amirgamet1144.imagegrab.util

import android.content.Context
import android.net.Uri
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class LogExportFormat(val ext: String, val mimeType: String) {
    TXT("txt", "text/plain"),
    JSON("json", "application/json"),
    CSV("csv", "text/csv")
}

data class StructuredLogEntry(
    val timestamp: String,
    val level: String,
    val category: String,
    val message: String
)

object LogExportHelper {

    private val BRACKET_STAMP = Regex("""^\[([^\]]+)]\s*(.*)$""")
    private val URL_USERINFO = Regex("""(https?|socks5?)://([^:@/\s]+):([^@/\s]+)@""", RegexOption.IGNORE_CASE)
    private val AUTH_HEADER = Regex("""(?i)(authorization|proxy-authorization)\s*:\s*[^\r\n]+""")
    private val COOKIE_HEADER = Regex("""(?i)(cookie|set-cookie)\s*:\s*[^\r\n]+""")
    private val SENSITIVE_QUERY = Regex(
        """(?i)([?&](?:token|access_token|id_token|api_?key|key|secret|password|pass|auth|sig|signature|session|sessionid|sid)=)[^&\s"'<>]+"""
    )
    private val BEARER_TOKEN = Regex("""(?i)\bBearer\s+[A-Za-z0-9._\-+/=]+""")
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val NETSCAPE_COOKIE_LINE = Regex("""(?m)^(?:#HttpOnly_)?\.?[A-Za-z0-9.\-]+\t(?:TRUE|FALSE)\t[^\t\r\n]*\t(?:TRUE|FALSE)\t\d+\t[^\t\r\n]+\t[^\r\n]*$""")

    fun nowIsoTimestamp(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    fun nowFileStamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    fun defaultFileName(logType: String, format: LogExportFormat): String {
        val safeType = logType.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "")
        return "imagegrab-${safeType.ifBlank { "log" }}-${nowFileStamp()}.${format.ext}"
    }

    fun scrubSensitiveData(raw: String): String {
        if (raw.isEmpty()) return ""
        var out = raw
        val proxyCfg = runCatching { HttpClientProvider.currentPrefs.proxyConfig }.getOrNull()
        if (proxyCfg != null) {
            if (proxyCfg.password.isNotEmpty()) {
                out = out.replace(proxyCfg.password, "***")
            }
            if (proxyCfg.username.length >= 3) {
                out = out.replace(proxyCfg.username, "***")
            }
        }
        out = NETSCAPE_COOKIE_LINE.replace(out, "[redacted-cookie-line]")
        out = URL_USERINFO.replace(out) { m -> "${m.groupValues[1]}://***:***@" }
        out = AUTH_HEADER.replace(out) { m -> "${m.groupValues[1]}: ***" }
        out = COOKIE_HEADER.replace(out) { m -> "${m.groupValues[1]}: ***" }
        out = BEARER_TOKEN.replace(out, "Bearer ***")
        out = SENSITIVE_QUERY.replace(out) { m -> "${m.groupValues[1]}***" }
        out = EMAIL_REGEX.replace(out, "[redacted-email]")
        return out
    }

    fun inferLevel(message: String): String {
        val lower = message.lowercase(Locale.US)
        return when {
            lower.contains("crash") || lower.contains("exception") ||
                lower.contains("fail") || lower.contains("error") -> "ERROR"
            lower.contains("429") || lower.contains("1015") || lower.contains("rate limit") ||
                lower.contains("403") || lower.contains("blocked") || lower.contains("skipped") ||
                lower.contains("timeout") || lower.contains("reset") || lower.contains("aborted") -> "WARN"
            else -> "INFO"
        }
    }

    fun inferCategory(message: String, fallback: String = "APP"): String {
        val lower = message.lowercase(Locale.US)
        return when {
            lower.contains("429") || lower.contains("1015") || lower.contains("rate limit") ||
                lower.contains("circuit breaker") -> "RATE_LIMIT"
            lower.contains("webview") || lower.contains("minibrowser") ||
                lower.contains("renderer") -> "WEBVIEW"
            lower.contains("deep scan") || lower.contains("html http") ||
                lower.contains("crawl") -> "SCAN"
            lower.contains("download") || lower.contains("dl fail") ||
                lower.contains("zip") -> "DOWNLOAD"
            lower.contains("crash") || lower.contains("exception") -> "CRASH"
            lower.contains("http") || lower.contains("socket") ||
                lower.contains("reset") || lower.contains("timeout") ||
                lower.contains("proxy") -> "NETWORK"
            else -> fallback
        }
    }

    fun parseRawLogEntries(rawText: String, defaultCategory: String = "CRASH"): List<StructuredLogEntry> {
        val scrubbed = scrubSensitiveData(rawText).trim()
        if (scrubbed.isEmpty()) return emptyList()
        val fallbackTs = nowIsoTimestamp()
        return scrubbed.lines()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .map { line ->
                val match = BRACKET_STAMP.matchEntire(line.trim())
                if (match != null) {
                    val ts = match.groupValues[1].trim()
                    val msg = match.groupValues[2].trim()
                    StructuredLogEntry(
                        timestamp = ts.ifBlank { fallbackTs },
                        level = inferLevel(msg),
                        category = inferCategory(msg, defaultCategory),
                        message = msg
                    )
                } else {
                    val msg = line.trim()
                    StructuredLogEntry(
                        timestamp = fallbackTs,
                        level = if (defaultCategory == "CRASH") "ERROR" else inferLevel(msg),
                        category = inferCategory(msg, defaultCategory),
                        message = msg
                    )
                }
            }
    }

    fun formatLogs(entries: List<StructuredLogEntry>, format: LogExportFormat): String {
        val safeEntries = entries.map { e ->
            e.copy(message = scrubSensitiveData(e.message))
        }
        return when (format) {
            LogExportFormat.TXT -> safeEntries.joinToString("\n") { e ->
                "[${e.timestamp}] [${e.level}] [${e.category}] ${e.message}"
            }
            LogExportFormat.JSON -> {
                val arr = JSONArray()
                for (e in safeEntries) {
                    arr.put(
                        JSONObject().apply {
                            put("timestamp", e.timestamp)
                            put("level", e.level)
                            put("category", e.category)
                            put("message", e.message)
                        }
                    )
                }
                arr.toString(2)
            }
            LogExportFormat.CSV -> buildString {
                appendLine("timestamp,level,category,message")
                for (e in safeEntries) {
                    append(escapeCsv(e.timestamp))
                    append(',')
                    append(escapeCsv(e.level))
                    append(',')
                    append(escapeCsv(e.category))
                    append(',')
                    appendLine(escapeCsv(e.message))
                }
            }.trimEnd()
        }
    }

    private fun escapeCsv(value: String): String {
        val normalized = value
            .replace("\r\n", " ")
            .replace('\r', ' ')
            .replace('\n', ' ')
        val formulaSafe = if (normalized.isNotEmpty() && normalized[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$normalized"
        } else {
            normalized
        }
        val escaped = formulaSafe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun writeToUri(context: Context, uri: Uri, content: String): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(content.toByteArray(Charsets.UTF_8))
            stream.flush()
        } != null
    }.getOrDefault(false)
}
