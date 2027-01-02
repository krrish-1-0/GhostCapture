package com.ghostcapture.app.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import com.ghostcapture.app.util.CaptureMath
import com.ghostcapture.app.util.runSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class CapturedMediaType { SCREENSHOT, RECORDING }

data class CapturedMediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val type: CapturedMediaType,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
)

data class PendingRecordingTarget(
    val uri: Uri,
    val pfd: ParcelFileDescriptor,
    val displayName: String
)

object MediaRepository {

    const val FILE_PREFIX = "GhostCapture_"

    fun saveScreenshotBitmap(context: Context, bitmap: Bitmap): Uri? {
        val nowMs = System.currentTimeMillis()
        val displayName = CaptureMath.buildScreenshotFileName(nowMs)
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/Screenshots"
            )
            put(MediaStore.Images.Media.DATE_TAKEN, nowMs)
            put(MediaStore.Images.Media.WIDTH, bitmap.width)
            put(MediaStore.Images.Media.HEIGHT, bitmap.height)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null

        return try {
            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("Bitmap PNG compression returned false")
                }
                out.flush()
            } ?: throw IllegalStateException("Failed to open output stream for screenshot")

            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
            CaptureRuntimeState.notifyMediaChanged()
            uri
        } catch (e: Exception) {
            runSafely { resolver.delete(uri, null, null) }
            null
        }
    }

    fun createPendingRecording(context: Context): PendingRecordingTarget? {
        val nowMs = System.currentTimeMillis()
        val displayName = CaptureMath.buildRecordingFileName(nowMs)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/Recordings"
            )
            put(MediaStore.Video.Media.DATE_TAKEN, nowMs)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        val pfd = try {
            resolver.openFileDescriptor(uri, "rw")
        } catch (e: Exception) {
            runSafely { resolver.delete(uri, null, null) }
            null
        } ?: return null

        return PendingRecordingTarget(uri = uri, pfd = pfd, displayName = displayName)
    }

    fun finalizeRecording(context: Context, uri: Uri, durationMs: Long = 0L): Boolean {
        val resolver = context.contentResolver
        val fileSize = runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
        }.getOrDefault(0L)

        if (fileSize <= 0L) {
            discardRecording(context, uri)
            return false
        }

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.IS_PENDING, 0)
            put(MediaStore.Video.Media.SIZE, fileSize)
            if (durationMs > 0L) {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
        }
        runSafely {
            resolver.update(uri, values, null, null)
        }
        CaptureRuntimeState.notifyMediaChanged()
        return true
    }

    fun discardRecording(context: Context, uri: Uri) {
        runSafely {
            context.contentResolver.delete(uri, null, null)
        }
    }

    suspend fun loadCaptures(context: Context): List<CapturedMediaItem> {
        return loadCapturesResult(context).getOrDefault(emptyList())
    }

    suspend fun loadCapturesResult(context: Context): Result<List<CapturedMediaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val items = mutableListOf<CapturedMediaItem>()
            val resolver = context.contentResolver

            // Query app-created PNG screenshots (works under Scoped Storage without READ_MEDIA_IMAGES)
            val imageProjection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.WIDTH,
                MediaStore.Images.Media.HEIGHT
            )
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imageProjection,
                "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ? AND ${MediaStore.Images.Media.IS_PENDING} = 0",
                arrayOf("$FILE_PREFIX%"),
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    items += CapturedMediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id
                        ),
                        displayName = cursor.getString(nameCol) ?: "Screenshot.png",
                        type = CapturedMediaType.SCREENSHOT,
                        dateAddedSec = cursor.getLong(dateCol),
                        sizeBytes = cursor.getLong(sizeCol),
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol)
                    )
                }
            }

            // Query app-created MP4 recordings (works under Scoped Storage without READ_MEDIA_VIDEO)
            val videoProjection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT
            )
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                videoProjection,
                "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0",
                arrayOf("$FILE_PREFIX%"),
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    items += CapturedMediaItem(
                        id = id,
                        uri = ContentUris.withAppendedId(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            id
                        ),
                        displayName = cursor.getString(nameCol) ?: "Recording.mp4",
                        type = CapturedMediaType.RECORDING,
                        dateAddedSec = cursor.getLong(dateCol),
                        sizeBytes = cursor.getLong(sizeCol),
                        durationMs = cursor.getLong(durCol),
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol)
                    )
                }
            }

            items.sortedByDescending { it.dateAddedSec }
        }
    }

    suspend fun deleteCapture(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val deleted = runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
        if (deleted) {
            CaptureRuntimeState.notifyMediaChanged()
        }
        deleted
    }
}
