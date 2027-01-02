package com.ghostcapture.app.util

import com.ghostcapture.app.data.MediaRepository
import com.ghostcapture.app.data.RecordingResolution
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

object CaptureMath {

    /**
     * Rounds a video dimension down to the nearest multiple of 16 (at least 16)
     * for maximum compatibility across hardware H.264 MediaCodec implementations.
     */
    fun alignCodecDimension(value: Int): Int {
        val safe = value.coerceAtLeast(16)
        return (safe / 16) * 16
    }

    /**
     * Computes codec-safe recording dimensions preserving aspect ratio based on the chosen target.
     */
    fun computeRecordingSize(
        displayWidth: Int,
        displayHeight: Int,
        resolution: RecordingResolution
    ): Pair<Int, Int> {
        val maxShort = resolution.maxShortSide
        if (maxShort == null) {
            return alignCodecDimension(displayWidth) to alignCodecDimension(displayHeight)
        }
        val shortSide = min(displayWidth, displayHeight)
        if (shortSide <= maxShort) {
            return alignCodecDimension(displayWidth) to alignCodecDimension(displayHeight)
        }
        val scale = maxShort.toFloat() / shortSide.toFloat()
        val targetW = alignCodecDimension((displayWidth * scale).roundToInt())
        val targetH = alignCodecDimension((displayHeight * scale).roundToInt())
        return targetW to targetH
    }

    /**
     * Normalizes a raw presentation timestamp onto a zero-based monotonic timeline so video
     * (Surface/CLOCK_MONOTONIC) and audio (AudioRecord) tracks align cleanly inside MediaMuxer.
     */
    fun rebaseMonotonicPtsUs(rawPtsUs: Long, basePtsUs: Long, lastPtsUs: Long): Long {
        val rebased = (rawPtsUs - basePtsUs).coerceAtLeast(0L)
        return if (lastPtsUs >= 0L && rebased <= lastPtsUs) {
            lastPtsUs + 1L
        } else {
            rebased
        }
    }

    /**
     * Enforces Android 12+ Untrusted Touch Events compliance:
     * any non-touchable visual layer must stay at or below the OS maximum obscuring opacity (0.8f).
     */
    fun clampObscuringAlpha(desiredAlpha: Float, systemMaxAlpha: Float = 0.8f): Float {
        val safeMax = systemMaxAlpha.coerceIn(0.1f, 0.8f)
        return desiredAlpha.coerceIn(0f, safeMax)
    }

    fun buildScreenshotFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(nowMillis))
        return "${MediaRepository.FILE_PREFIX}${stamp}.png"
    }

    fun buildRecordingFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(nowMillis))
        return "${MediaRepository.FILE_PREFIX}${stamp}.mp4"
    }

    fun formatDuration(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun formatTimestamp(epochSeconds: Long, locale: Locale = Locale.US): String {
        if (epochSeconds <= 0L) return ""
        val formatter = SimpleDateFormat("MMM d, yyyy · HH:mm", locale)
        return formatter.format(Date(epochSeconds * 1000L))
    }
}
