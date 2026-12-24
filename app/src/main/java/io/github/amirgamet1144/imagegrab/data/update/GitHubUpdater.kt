package io.github.amirgamet1144.imagegrab.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.amirgamet1144.imagegrab.BuildConfig
import io.github.amirgamet1144.imagegrab.data.network.HttpClientProvider
import io.github.amirgamet1144.imagegrab.util.DiagnosticLogger
import io.github.amirgamet1144.imagegrab.util.LogCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
    val isNewerThanCurrent: Boolean
)

sealed interface UpdateCheckResult {
    data class Success(val release: GitHubReleaseInfo) : UpdateCheckResult
    data object NoReleaseFound : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object GitHubUpdater {

    const val REPOSITORY_SLUG = "amirgamet1144-arch/ImageGrab"

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    fun normalizeRepoSlug(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trim('/')
        return cleaned.ifBlank { REPOSITORY_SLUG }
    }

    suspend fun checkLatestRelease(repoSlug: String = REPOSITORY_SLUG): UpdateCheckResult = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(repoSlug)
        if (!slug.contains('/') || slug.split('/').size != 2) {
            return@withContext UpdateCheckResult.Error("Invalid repository format")
        }
        val apiUrl = "https://api.github.com/repos/$slug/releases/latest"
        val req = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "ImageGrab/${BuildConfig.VERSION_NAME}")
            .build()
        return@withContext try {
            HttpClientProvider.http1FallbackClientForTimeout(15).newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    if (res.code == 404) {
                        DiagnosticLogger.info(LogCategory.UPDATE, "Update check returned HTTP 404 (no public release) repo=$slug")
                        return@use UpdateCheckResult.NoReleaseFound
                    }
                    DiagnosticLogger.warn(LogCategory.UPDATE, "Update check failed repo=$slug HTTP ${res.code}")
                    return@use UpdateCheckResult.Error("HTTP ${res.code}")
                }
                val body = res.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim()
                val title = json.optString("name").ifBlank { tag }
                val notes = json.optString("body").trim()
                val htmlUrl = json.optString("html_url").ifBlank { "https://github.com/$slug/releases" }

                var apkUrl: String? = null
                var apkName: String? = null
                var apkSize = 0L
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                val isNewer = isVersionNewer(tag, BuildConfig.VERSION_NAME)
                DiagnosticLogger.info(
                    LogCategory.UPDATE,
                    "Update check ok repo=$slug latest=${tag.ifBlank { "none" }} current=${BuildConfig.VERSION_NAME} newer=$isNewer apkSize=$apkSize"
                )
                UpdateCheckResult.Success(
                    GitHubReleaseInfo(
                        tagName = tag.ifBlank { "v${BuildConfig.VERSION_NAME}" },
                        title = title,
                        releaseNotes = notes,
                        htmlUrl = htmlUrl,
                        apkDownloadUrl = apkUrl,
                        apkName = apkName,
                        apkSizeBytes = apkSize,
                        isNewerThanCurrent = isNewer
                    )
                )
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val err = t.localizedMessage ?: t.javaClass.simpleName
            DiagnosticLogger.error(LogCategory.UPDATE, "Update check error repo=$slug: $err")
            UpdateCheckResult.Error(err)
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        fileName: String,
        onProgress: (Float, Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "ImageGrab-update.apk" }
            val outFile = File(updatesDir, safeName)

            val req = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "ImageGrab/${BuildConfig.VERSION_NAME}")
                .build()

            HttpClientProvider.http1FallbackClientForTimeout(60).newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code}")
                val body = res.body ?: throw IllegalStateException("Empty APK body")
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val fraction = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else -1f
                            onProgress(fraction, downloaded, total)
                        }
                        output.flush()
                    }
                }
            }
            outFile
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    internal fun isVersionNewer(remoteTag: String, currentVersion: String): Boolean {
        return compareVersions(remoteTag, currentVersion) > 0
    }

    internal fun compareVersions(a: String, b: String): Int {
        val parsedA = parseVersion(a)
        val parsedB = parseVersion(b)
        if (parsedA == null || parsedB == null) {
            val cleanA = a.trim().removePrefix("v").removePrefix("V")
            val cleanB = b.trim().removePrefix("v").removePrefix("V")
            return cleanA.compareTo(cleanB, ignoreCase = true)
        }
        val maxLen = maxOf(parsedA.core.size, parsedB.core.size)
        for (i in 0 until maxLen) {
            val partA = parsedA.core.getOrElse(i) { 0 }
            val partB = parsedB.core.getOrElse(i) { 0 }
            if (partA != partB) return partA.compareTo(partB)
        }
        return comparePrerelease(parsedA.preRelease, parsedB.preRelease)
    }

    private data class ParsedVersion(val core: List<Int>, val preRelease: List<String>)

    private fun parseVersion(raw: String): ParsedVersion? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        if (cleaned.isBlank()) return null
        val corePart = cleaned.substringBefore('-')
        val prePart = if (cleaned.contains('-')) cleaned.substringAfter('-') else ""
        val coreNumbers = corePart.split('.').map { segment ->
            segment.toIntOrNull() ?: return null
        }
        if (coreNumbers.isEmpty()) return null
        val preTokens = if (prePart.isBlank()) emptyList() else prePart.split('.').filter { it.isNotBlank() }
        return ParsedVersion(core = coreNumbers, preRelease = preTokens)
    }

    private fun comparePrerelease(a: List<String>, b: List<String>): Int {
        if (a.isEmpty() && b.isEmpty()) return 0
        if (a.isEmpty()) return 1
        if (b.isEmpty()) return -1
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val tokenA = a.getOrNull(i) ?: return -1
            val tokenB = b.getOrNull(i) ?: return 1
            val numA = tokenA.toIntOrNull()
            val numB = tokenB.toIntOrNull()
            val cmp = when {
                numA != null && numB != null -> numA.compareTo(numB)
                numA != null -> -1
                numB != null -> 1
                else -> tokenA.compareTo(tokenB, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}
