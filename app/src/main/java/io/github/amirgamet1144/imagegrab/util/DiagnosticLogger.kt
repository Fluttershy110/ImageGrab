package io.github.amirgamet1144.imagegrab.util

import android.content.Context
import android.os.Build
import android.os.PowerManager
import io.github.amirgamet1144.imagegrab.BuildConfig
import io.github.amirgamet1144.imagegrab.ImageGrabApp
import io.github.amirgamet1144.imagegrab.data.extraction.UrlUtils
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.domain.model.ProxyConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class LogLevel {
    DEBUG,
    INFO,
    WARN,
    ERROR
}

enum class LogCategory {
    SCAN,
    DEEP_SCAN,
    COIL,
    DOWNLOAD,
    NETWORK,
    WEBVIEW,
    MINIBROWSER,
    PROXY,
    UPDATE,
    APP
}

enum class LogFilter {
    ALL,
    ERRORS_WARNINGS,
    NETWORK,
    DEEP_SCAN,
    DOWNLOADS;

    fun matches(entry: StructuredLogEntry): Boolean = when (this) {
        ALL -> true
        ERRORS_WARNINGS -> entry.level == LogLevel.ERROR.name || entry.level == LogLevel.WARN.name
        NETWORK -> entry.category in NETWORK_CATEGORIES
        DEEP_SCAN -> entry.category in SCAN_CATEGORIES
        DOWNLOADS -> entry.category == LogCategory.DOWNLOAD.name
    }

    companion object {
        private val NETWORK_CATEGORIES = setOf(
            LogCategory.NETWORK.name,
            LogCategory.PROXY.name,
            LogCategory.COIL.name,
            "RATE_LIMIT"
        )
        private val SCAN_CATEGORIES = setOf(
            LogCategory.SCAN.name,
            LogCategory.DEEP_SCAN.name,
            LogCategory.WEBVIEW.name,
            LogCategory.MINIBROWSER.name
        )
    }
}

object DiagnosticLogger {
    const val MAX_ENTRIES = 1500
    const val LOG_FILE_NAME = "diagnostic_log.txt"
    private const val FLUSH_DEBOUNCE_MS = 750L

    private val LINE_REGEX = Regex("""^\[([^\]]+)]\s+\[([^\]]+)]\s+\[([^\]]+)]\s+(.*)$""")
    private val lock = Any()
    private val entries = ArrayDeque<StructuredLogEntry>(MAX_ENTRIES)
    private val versionCounter = AtomicLong(0L)
    private val _version = MutableStateFlow(0L)
    val versionFlow: StateFlow<Long> = _version.asStateFlow()

    @Volatile
    var verboseDebugEnabled: Boolean = true

    @Volatile
    private var logFile: File? = null

    @Volatile
    private var initialized: Boolean = false

    private val ioExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "ig-diag-logger").apply { isDaemon = true }
    }

    @Volatile
    private var pendingFlush: ScheduledFuture<*>? = null

    private val timeFormatThreadLocal = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }

    private fun nowTimeMs(): String =
        timeFormatThreadLocal.get()?.format(Date()) ?: LogExportHelper.nowIsoTimestamp()

    fun init(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val appCtx = context.applicationContext
            val target = File(appCtx.filesDir, LOG_FILE_NAME)
            logFile = target
            initialized = true
            if (target.exists()) {
                runCatching {
                    val loadedLines = target.readLines(Charsets.UTF_8).takeLast(MAX_ENTRIES)
                    entries.clear()
                    for (raw in loadedLines) {
                        val scrubbedLine = LogExportHelper.scrubSensitiveData(raw.trim())
                        if (scrubbedLine.isBlank()) continue
                        val m = LINE_REGEX.matchEntire(scrubbedLine)
                        if (m != null) {
                            entries.addLast(
                                StructuredLogEntry(
                                    timestamp = m.groupValues[1].trim(),
                                    level = m.groupValues[2].trim(),
                                    category = m.groupValues[3].trim(),
                                    message = m.groupValues[4].trim()
                                )
                            )
                        } else {
                            entries.addLast(
                                StructuredLogEntry(
                                    timestamp = nowTimeMs(),
                                    level = LogExportHelper.inferLevel(scrubbedLine),
                                    category = LogExportHelper.inferCategory(scrubbedLine, LogCategory.APP.name),
                                    message = scrubbedLine
                                )
                            )
                        }
                    }
                    _version.value = versionCounter.incrementAndGet()
                }
            }
        }
        recordAppStartupSummary(context.applicationContext)
    }

    private fun recordAppStartupSummary(context: Context) {
        val batteryExempt = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        }.getOrDefault(false)
        val proxySummary = formatProxySummary(runCatching { HttpClientProvider.currentPrefs.proxyConfig }.getOrNull())
        info(
            LogCategory.APP,
            "Session started v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | SDK ${Build.VERSION.SDK_INT} (Android ${Build.VERSION.RELEASE}) | ${Build.MANUFACTURER} ${Build.MODEL} | batteryExempt=$batteryExempt | proxy=$proxySummary"
        )
        val crashSummary = runCatching {
            val text = ImageGrabApp.readLastCrashLog(context)
            if (text.isBlank()) null
            else text.lines().firstOrNull { it.startsWith("Exception:") } ?: text.lines().firstOrNull()
        }.getOrNull()
        if (!crashSummary.isNullOrBlank()) {
            warn(LogCategory.APP, "Previous crash log present: $crashSummary")
        }
    }

    fun debug(category: LogCategory, message: String) = log(LogLevel.DEBUG, category, message)
    fun info(category: LogCategory, message: String) = log(LogLevel.INFO, category, message)
    fun warn(category: LogCategory, message: String) = log(LogLevel.WARN, category, message)
    fun error(category: LogCategory, message: String) = log(LogLevel.ERROR, category, message)

    fun log(level: LogLevel, category: LogCategory, message: String) {
        if (level == LogLevel.DEBUG && !verboseDebugEnabled) return
        val scrubbed = LogExportHelper.scrubSensitiveData(message.replace('\n', ' ').replace('\r', ' ').trim())
        if (scrubbed.isEmpty()) return
        val entry = StructuredLogEntry(
            timestamp = nowTimeMs(),
            level = level.name,
            category = category.name,
            message = scrubbed
        )
        synchronized(lock) {
            entries.addLast(entry)
            while (entries.size > MAX_ENTRIES) {
                entries.removeFirst()
            }
        }
        _version.value = versionCounter.incrementAndGet()
        scheduleFlush()
    }

    fun recordLegacy(message: String) {
        val scrubbed = LogExportHelper.scrubSensitiveData(message)
        val inferredLevel = when (LogExportHelper.inferLevel(scrubbed)) {
            "ERROR" -> LogLevel.ERROR
            "WARN" -> LogLevel.WARN
            else -> LogLevel.INFO
        }
        val inferredCat = when (LogExportHelper.inferCategory(scrubbed, LogCategory.NETWORK.name)) {
            "SCAN" -> LogCategory.SCAN
            "WEBVIEW" -> LogCategory.WEBVIEW
            "DOWNLOAD" -> LogCategory.DOWNLOAD
            "CRASH" -> LogCategory.APP
            "RATE_LIMIT" -> LogCategory.NETWORK
            else -> LogCategory.NETWORK
        }
        log(inferredLevel, inferredCat, scrubbed)
    }

    fun getEntries(filter: LogFilter = LogFilter.ALL): List<StructuredLogEntry> {
        val snapshot = synchronized(lock) { entries.toList() }
        return snapshot.asSequence()
            .filter { filter.matches(it) }
            .map { e -> e.copy(message = LogExportHelper.scrubSensitiveData(e.message)) }
            .toList()
    }

    fun getFormattedText(filter: LogFilter = LogFilter.ALL): String {
        val list = getEntries(filter)
        if (list.isEmpty()) return ""
        return list.joinToString("\n") { e ->
            "[${e.timestamp}] [${e.level}] [${e.category}] ${e.message}"
        }
    }

    fun totalCount(): Int = synchronized(lock) { entries.size }

    fun clear() {
        synchronized(lock) {
            entries.clear()
        }
        _version.value = versionCounter.incrementAndGet()
        runCatching {
            pendingFlush?.cancel(false)
            pendingFlush = null
            val target = logFile
            ioExecutor.execute {
                runCatching {
                    if (target != null && target.exists()) target.delete()
                }
            }
        }
    }

    fun flushNow() {
        val target = logFile ?: return
        runCatching {
            pendingFlush?.cancel(false)
            pendingFlush = null
            val content = getFormattedText(LogFilter.ALL)
            writeAtomically(target, content)
        }
    }

    private fun scheduleFlush() {
        val target = logFile ?: return
        synchronized(ioExecutor) {
            if (pendingFlush?.isDone == false) return
            pendingFlush = runCatching {
                ioExecutor.schedule({
                    runCatching {
                        val content = getFormattedText(LogFilter.ALL)
                        writeAtomically(target, content)
                    }
                }, FLUSH_DEBOUNCE_MS, TimeUnit.MILLISECONDS)
            }.getOrNull()
        }
    }

    private fun writeAtomically(target: File, content: String) {
        val parent = target.parentFile ?: return
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun formatProxySummary(config: ProxyConfig?): String {
        if (config == null || !config.isUsable) return "Direct"
        return "Proxy ${config.type.name} ${config.host.trim()}:${config.port} (${config.mode.name})"
    }

    fun safeHost(url: String?): String {
        if (url.isNullOrBlank()) return "unknown"
        return url.toHttpUrlOrNull()?.host?.lowercase()?.removePrefix("www.")
            ?: UrlUtils.extractDomain(url).ifBlank { "unknown" }
    }
}
