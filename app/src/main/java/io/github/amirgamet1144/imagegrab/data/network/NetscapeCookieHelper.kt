package io.github.amirgamet1144.imagegrab.data.network

import java.util.Locale

/**
 * Validated parsed entry from a standard Netscape cookies.txt file.
 */
data class NetscapeCookieEntry(
    val domain: String,
    val rootDomain: String,
    val includeSubdomains: Boolean,
    val path: String,
    val secure: Boolean,
    val httpOnly: Boolean,
    val expiresAtEpochSec: Long,
    val name: String,
    val value: String
)

data class NetscapeImportResult(
    val entries: List<NetscapeCookieEntry>,
    val skippedLines: Int
) {
    val domainsCount: Int
        get() = entries.map { it.domain }.toSet().size
}

/**
 * Pure-Kotlin parser and exporter for Netscape cookies.txt format (including #HttpOnly_ lines).
 * Performs strict domain/header validation and rejects control characters (CR/LF/NUL).
 */
object NetscapeCookieHelper {

    private val HTTP_ONLY_PREFIX = "#HttpOnly_"
    private val VALID_HOST_REGEX = Regex("""^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)*$""")
    private val VALID_COOKIE_NAME_REGEX = Regex("""^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$""")
    private val MULTI_PART_TLDS = setOf(
        "co.uk", "org.uk", "gov.uk", "ac.uk",
        "co.jp", "ne.jp", "or.jp", "ac.jp",
        "com.au", "net.au", "org.au",
        "com.br", "com.mx", "com.tr", "com.cn", "com.tw", "com.hk", "com.sg",
        "co.kr", "co.nz", "co.za", "co.in", "co.id",
        "com.ir", "co.ir", "ac.ir", "org.ir", "net.ir"
    )

    fun extractRootDomain(rawDomain: String): String {
        val clean = normalizeHost(rawDomain)
        if (clean.isBlank()) return ""
        val parts = clean.split('.')
        if (parts.size <= 2) return clean
        val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        return if (lastTwo in MULTI_PART_TLDS && parts.size >= 3) {
            parts.takeLast(3).joinToString(".")
        } else {
            lastTwo
        }
    }

    fun normalizeHost(rawDomain: String): String {
        var d = rawDomain.trim().lowercase(Locale.ROOT)
        if (d.startsWith("http://")) d = d.removePrefix("http://")
        if (d.startsWith("https://")) d = d.removePrefix("https://")
        d = d.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        d = d.trimStart('.').trimEnd('.')
        return d
    }

    fun isValidDomain(rawDomain: String): Boolean {
        val host = normalizeHost(rawDomain)
        if (host.isBlank() || host.length > 253) return false
        if (host == "localhost") return false
        return VALID_HOST_REGEX.matches(host)
    }

    private fun hasControlChars(s: String): Boolean =
        s.any { it == '\r' || it == '\n' || it == '\u0000' || it.code < 0x20 && it != '\t' }

    fun looksLikeNetscapeFormat(rawText: String): Boolean {
        val lines = rawText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(25).toList()
        return lines.any { line ->
            line.contains("Netscape HTTP Cookie File", ignoreCase = true) ||
                line.startsWith(HTTP_ONLY_PREFIX) ||
                line.split('\t').size >= 7
        }
    }

    /**
     * Parses standard Netscape cookies.txt text into validated [NetscapeCookieEntry] items.
     * Drops expired cookies, malformed rows, invalid domains, and CR/LF injection attempts.
     */
    fun parse(
        rawText: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): NetscapeImportResult {
        if (rawText.isBlank()) return NetscapeImportResult(emptyList(), 0)
        val entries = mutableListOf<NetscapeCookieEntry>()
        var skipped = 0

        for (rawLine in rawText.lineSequence()) {
            val line = rawLine.trimEnd('\r', '\n').trimStart()
            if (line.isBlank()) continue
            var httpOnly = false
            val effectiveLine = when {
                line.startsWith(HTTP_ONLY_PREFIX) -> {
                    httpOnly = true
                    line.removePrefix(HTTP_ONLY_PREFIX)
                }
                line.startsWith("#") -> continue
                else -> line
            }
            val parts = effectiveLine.split('\t')
            if (parts.size < 7) {
                skipped++
                continue
            }
            val rawDomain = parts[0].trim()
            val includeSub = parts[1].trim().equals("TRUE", ignoreCase = true)
            val rawPath = parts[2].trim().ifBlank { "/" }
            val secure = parts[3].trim().equals("TRUE", ignoreCase = true)
            val expires = parts[4].trim().toLongOrNull() ?: 0L
            val name = parts[5].trim()
            val value = parts.subList(6, parts.size).joinToString("\t")

            if (hasControlChars(rawDomain) || hasControlChars(rawPath) ||
                hasControlChars(name) || hasControlChars(value)
            ) {
                skipped++
                continue
            }
            if (!isValidDomain(rawDomain) || name.isBlank() || !VALID_COOKIE_NAME_REGEX.matches(name)) {
                skipped++
                continue
            }
            if (expires in 1 until nowEpochSec) {
                skipped++
                continue
            }
            val normalizedDomain = normalizeHost(rawDomain)
            val safePath = if (rawPath.startsWith("/")) rawPath else "/$rawPath"
            entries.add(
                NetscapeCookieEntry(
                    domain = if (includeSub || rawDomain.startsWith(".")) ".$normalizedDomain" else normalizedDomain,
                    rootDomain = extractRootDomain(normalizedDomain),
                    includeSubdomains = includeSub || rawDomain.startsWith("."),
                    path = safePath,
                    secure = secure,
                    httpOnly = httpOnly,
                    expiresAtEpochSec = expires.coerceAtLeast(0L),
                    name = name,
                    value = value
                )
            )
        }
        return NetscapeImportResult(entries = entries, skippedLines = skipped)
    }

    /**
     * Formats entries back into standard Netscape cookies.txt text.
     */
    fun export(entries: List<NetscapeCookieEntry>): String {
        val sb = StringBuilder()
        sb.append("# Netscape HTTP Cookie File\n")
        sb.append("# Exported by ImageGrab\n\n")
        entries.forEach { e ->
            if (!isValidDomain(e.domain) || hasControlChars(e.name) || hasControlChars(e.value)) return@forEach
            val prefix = if (e.httpOnly) HTTP_ONLY_PREFIX else ""
            val domainField = if (e.includeSubdomains && !e.domain.startsWith(".")) ".${e.domain}" else e.domain
            val flag = if (e.includeSubdomains || domainField.startsWith(".")) "TRUE" else "FALSE"
            val secureFlag = if (e.secure) "TRUE" else "FALSE"
            val pathField = if (e.path.startsWith("/")) e.path else "/${e.path}"
            sb.append(prefix)
                .append(domainField).append('\t')
                .append(flag).append('\t')
                .append(pathField).append('\t')
                .append(secureFlag).append('\t')
                .append(e.expiresAtEpochSec.coerceAtLeast(0L)).append('\t')
                .append(e.name).append('\t')
                .append(e.value).append('\n')
        }
        return sb.toString()
    }
}
