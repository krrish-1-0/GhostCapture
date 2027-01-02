package com.ghostcapture.app

import com.ghostcapture.app.data.RecordingResolution
import com.ghostcapture.app.update.AppUpdater
import com.ghostcapture.app.util.CaptureMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class CaptureMathTest {

    @Test
    fun alignCodecDimension_roundsDownToMultipleOf16() {
        assertEquals(1072, CaptureMath.alignCodecDimension(1080))
        assertEquals(1920, CaptureMath.alignCodecDimension(1920))
        assertEquals(16, CaptureMath.alignCodecDimension(5))
    }

    @Test
    fun computeRecordingSize_scalesTo720pPreservingAspectRatio() {
        val (w, h) = CaptureMath.computeRecordingSize(1080, 2400, RecordingResolution.P720)
        assertEquals(720, w)
        assertEquals(1600, h)
        assertEquals(0, w % 16)
        assertEquals(0, h % 16)
    }

    @Test
    fun computeRecordingSize_nativeKeepsAlignedNativeResolution() {
        val (w, h) = CaptureMath.computeRecordingSize(1440, 3200, RecordingResolution.NATIVE)
        assertEquals(1440, w)
        assertEquals(3200, h)
    }

    @Test
    fun rebaseMonotonicPtsUs_zeroBasesLargeMonotonicTimestamps() {
        val base = 9_500_000_000L
        assertEquals(0L, CaptureMath.rebaseMonotonicPtsUs(base, base, -1L))
        assertEquals(16_666L, CaptureMath.rebaseMonotonicPtsUs(base + 16_666L, base, 0L))
        assertEquals(33_333L, CaptureMath.rebaseMonotonicPtsUs(base + 33_333L, base, 16_666L))
    }

    @Test
    fun rebaseMonotonicPtsUs_preservesSharedRecordingStartOffsetForLateVideoFrames() {
        val rawFirstVideoPts = 9_500_000_000L
        val elapsedSinceRecordingStartUs = 300_000L // 300ms after audio started
        val videoBase = rawFirstVideoPts - elapsedSinceRecordingStartUs
        val pts1 = CaptureMath.rebaseMonotonicPtsUs(rawFirstVideoPts, videoBase, -1L)
        val pts2 = CaptureMath.rebaseMonotonicPtsUs(rawFirstVideoPts + 33_333L, videoBase, pts1)
        assertEquals(300_000L, pts1)
        assertEquals(333_333L, pts2)
    }

    @Test
    fun rebaseMonotonicPtsUs_enforcesStrictMonotonicityOnDuplicateOrBackwardsPts() {
        val base = 1_000_000L
        // Duplicate timestamp must advance by 1us
        assertEquals(101L, CaptureMath.rebaseMonotonicPtsUs(base + 100L, base, 100L))
        // Out-of-order / backwards timestamp must advance by 1us past lastPtsUs
        assertEquals(101L, CaptureMath.rebaseMonotonicPtsUs(base + 50L, base, 100L))
        // Raw timestamp earlier than base clamps to 0 when no prior frame exists
        assertEquals(0L, CaptureMath.rebaseMonotonicPtsUs(base - 500L, base, -1L))
    }

    @Test
    fun clampObscuringAlpha_enforcesAndroid12MaxOpacity() {
        assertEquals(0.8f, CaptureMath.clampObscuringAlpha(0.95f, 0.8f), 0.0001f)
        assertEquals(0.75f, CaptureMath.clampObscuringAlpha(0.95f, 0.75f), 0.0001f)
        assertEquals(0.08f, CaptureMath.clampObscuringAlpha(0.08f, 0.8f), 0.0001f)
        assertEquals(0.0f, CaptureMath.clampObscuringAlpha(-0.2f, 0.8f), 0.0001f)
    }

    @Test
    fun formatDuration_handlesMinutesHoursAndNegativeValues() {
        assertEquals("00:00", CaptureMath.formatDuration(-5))
        assertEquals("00:00", CaptureMath.formatDuration(0))
        assertEquals("01:05", CaptureMath.formatDuration(65))
        assertEquals("1:01:01", CaptureMath.formatDuration(3661))
    }

    @Test
    fun formatFileSize_handlesEmptyAndLargeFiles() {
        assertEquals("0 B", CaptureMath.formatFileSize(0L))
        assertTrue(CaptureMath.formatFileSize(2_500_000L).contains("MB"))
    }

    @Test
    fun formatTimestamp_formatsValidEpochAndSkipsZero() {
        assertEquals("", CaptureMath.formatTimestamp(0L))
        val formatted = CaptureMath.formatTimestamp(1_700_000_000L)
        assertTrue(formatted.contains("2023"))
        assertTrue(formatted.contains("·"))
    }

    @Test
    fun formatNetworkError_mapsOfflineAndTimeoutCleanly() {
        assertEquals("No internet connection", AppUpdater.formatNetworkError(UnknownHostException("github.com")))
        assertEquals("Connection timed out", AppUpdater.formatNetworkError(SocketTimeoutException("Read timed out")))
        assertEquals("Download failed with HTTP 503", AppUpdater.formatNetworkError(IllegalStateException("Download failed with HTTP 503")))
        assertEquals("Network error", AppUpdater.formatNetworkError(RuntimeException()))
    }

    @Test
    fun isAllowedHttpsUrl_enforcesStrictHttpsOnly() {
        assertTrue(AppUpdater.isAllowedHttpsUrl("https://github.com/krrish-1-0/GhostCapture/releases/download/v1.1.3/app.apk"))
        assertFalse(AppUpdater.isAllowedHttpsUrl("http://github.com/krrish-1-0/GhostCapture/releases/download/v1.1.3/app.apk"))
        assertFalse(AppUpdater.isAllowedHttpsUrl("file:///sdcard/app.apk"))
        assertFalse(AppUpdater.isAllowedHttpsUrl(""))
        assertFalse(AppUpdater.isAllowedHttpsUrl("not-a-url"))
    }

    @Test
    fun buildFileNames_useGhostCapturePrefixAndExtensions() {
        val png = CaptureMath.buildScreenshotFileName(1_700_000_000_000L)
        val mp4 = CaptureMath.buildRecordingFileName(1_700_000_000_000L)
        assertTrue(png.startsWith("GhostCapture_") && png.endsWith(".png"))
        assertTrue(mp4.startsWith("GhostCapture_") && mp4.endsWith(".mp4"))
    }
}
