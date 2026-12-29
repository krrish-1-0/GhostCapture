package com.ghostcapture.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ghostcapture.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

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

    suspend fun checkForUpdate(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cacheBuster = System.currentTimeMillis()
            val url = "$REPO_BASE_URL$MANIFEST_PATH?_t=$cacheBuster"
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                useCaches = false
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "GhostCapture/${BuildConfig.VERSION_NAME}")
            }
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
        runCatching {
            require(apkUrl.startsWith(REPO_BASE_URL)) { "Invalid APK download URL" }
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            // Clean up any stale APKs or temp files from previous updates
            updatesDir.listFiles()?.forEach { it.delete() }

            val tmpFile = File(updatesDir, "GhostCapture-$versionName.apk.tmp")
            val outFile = File(updatesDir, "GhostCapture-$versionName.apk")

            val connection = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 45_000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", "GhostCapture/${BuildConfig.VERSION_NAME}")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP ${connection.responseCode}")
                }
                val totalBytes = connection.contentLengthLong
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

            if (!tmpFile.exists() || tmpFile.length() <= 0L) {
                tmpFile.delete()
                throw IllegalStateException("Downloaded APK file is empty.")
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            onProgress(1f)
            outFile
        }
    }

    fun installApk(context: Context, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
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
