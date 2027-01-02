package com.ghostcapture.app.update

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.ghostcapture.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class UpdateInfo(
    val latestVersionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String
) {
    val isNewerThanCurrent: Boolean
        get() = latestVersionCode > BuildConfig.VERSION_CODE
}

object AppUpdater {

    private const val REPO_BASE_URL = "https://github.com/krrish-1-0/GhostCapture"
    private const val MANIFEST_PATH = "/raw/main/updates/version.json"
    private const val MIN_VALID_APK_BYTES = 1_000_000L
    const val PROGRESS_INDETERMINATE = -1f

    // Single-flight mutex prevents MainActivity and OverlayService from racing on the same .apk.tmp file
    private val downloadMutex = Mutex()

    /**
     * Validates that a URL uses strict HTTPS with a non-blank host, preventing protocol downgrade
     * attacks during update checks and APK redirects.
     */
    fun isAllowedHttpsUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            val parsed = URL(url)
            parsed.protocol.equals("https", ignoreCase = true) && parsed.host.isNotBlank()
        }.getOrDefault(false)
    }

    fun formatNetworkError(error: Throwable): String {
        return when (error) {
            is UnknownHostException -> "No internet connection"
            is SocketTimeoutException -> "Connection timed out"
            else -> error.message?.takeIf { it.isNotBlank() } ?: "Network error"
        }
    }

    private fun openFollowingRedirects(
        startUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
        acceptHeader: String? = null
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(6) {
            require(isAllowedHttpsUrl(currentUrl)) { "Blocked non-HTTPS update URL." }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                useCaches = false
                requestMethod = "GET"
                if (acceptHeader != null) {
                    setRequestProperty("Accept", acceptHeader)
                }
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "GhostCapture/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header (HTTP $code)")
                }
                val resolved = URL(URL(currentUrl), location).toString()
                require(isAllowedHttpsUrl(resolved)) { "Blocked insecure redirect target." }
                currentUrl = resolved
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while contacting update server.")
    }

    fun getCachedApk(context: Context, versionName: String): File? {
        val updatesDir = File(context.cacheDir, "updates")
        val apkFile = File(updatesDir, "GhostCapture-$versionName.apk")
        return if (apkFile.exists() && apkFile.length() >= MIN_VALID_APK_BYTES) apkFile else null
    }

    suspend fun checkForUpdate(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheBuster = System.currentTimeMillis()
            val url = "$REPO_BASE_URL$MANIFEST_PATH?_t=$cacheBuster"
            val connection = openFollowingRedirects(
                startUrl = url,
                connectTimeoutMs = 10_000,
                readTimeoutMs = 10_000,
                acceptHeader = "application/json"
            )
            try {
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Update server returned HTTP ${connection.responseCode}")
                }
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                    .trimStart('\uFEFF')
                    .trim()
                val json = JSONObject(body)
                UpdateInfo(
                    latestVersionCode = json.optInt("latest_version", BuildConfig.VERSION_CODE),
                    versionName = json.optString("version_name", BuildConfig.VERSION_NAME),
                    apkUrl = json.optString("apk_url", ""),
                    releaseNotes = json.optString("release_notes", "")
                )
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        versionName: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        downloadMutex.withLock {
            runCatching {
                // Reuse already-downloaded APK instead of re-downloading
                getCachedApk(context, versionName)?.let { cached ->
                    onProgress(1f)
                    return@runCatching cached
                }

                require(apkUrl.startsWith(REPO_BASE_URL) && isAllowedHttpsUrl(apkUrl)) {
                    "Invalid APK download URL"
                }
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { it.delete() }

                val tmpFile = File(updatesDir, "GhostCapture-$versionName.apk.tmp")
                val outFile = File(updatesDir, "GhostCapture-$versionName.apk")

                val connection = openFollowingRedirects(
                    startUrl = apkUrl,
                    connectTimeoutMs = 15_000,
                    readTimeoutMs = 45_000
                )
                try {
                    if (connection.responseCode !in 200..299) {
                        throw IllegalStateException("Download failed with HTTP ${connection.responseCode}")
                    }
                    val totalBytes = connection.contentLengthLong
                    if (totalBytes <= 0L) {
                        onProgress(PROGRESS_INDETERMINATE)
                    }
                    connection.inputStream.use { input ->
                        FileOutputStream(tmpFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var downloaded = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (totalBytes > 0L) {
                                    onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                            output.flush()
                        }
                    }
                } finally {
                    connection.disconnect()
                }

                if (!tmpFile.exists() || tmpFile.length() < MIN_VALID_APK_BYTES) {
                    tmpFile.delete()
                    throw IllegalStateException("Downloaded APK file is incomplete or corrupt.")
                }
                if (!tmpFile.renameTo(outFile)) {
                    tmpFile.copyTo(outFile, overwrite = true)
                    tmpFile.delete()
                }
                onProgress(1f)
                outFile
            }
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri()
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
