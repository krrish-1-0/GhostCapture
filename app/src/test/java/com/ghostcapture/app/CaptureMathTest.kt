package com.ghostcapture.app

import com.ghostcapture.app.data.RecordingResolution
import com.ghostcapture.app.util.CaptureMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun clampObscuringAlpha_enforcesAndroid12MaxOpacity() {
        assertEquals(0.8f, CaptureMath.clampObscuringAlpha(0.95f, 0.8f), 0.0001f)
        assertEquals(0.75f, CaptureMath.clampObscuringAlpha(0.95f, 0.75f), 0.0001f)
        assertEquals(0.08f, CaptureMath.clampObscuringAlpha(0.08f, 0.8f), 0.0001f)
        assertEquals(0.0f, CaptureMath.clampObscuringAlpha(-0.2f, 0.8f), 0.0001f)
    }

    @Test
    fun formatDuration_handlesMinutesAndHours() {
        assertEquals("00:00", CaptureMath.formatDuration(0))
        assertEquals("01:05", CaptureMath.formatDuration(65))
        assertEquals("1:01:01", CaptureMath.formatDuration(3661))
    }

    @Test
    fun buildFileNames_useGhostCapturePrefixAndExtensions() {
        val png = CaptureMath.buildScreenshotFileName(1_700_000_000_000L)
        val mp4 = CaptureMath.buildRecordingFileName(1_700_000_000_000L)
        assertTrue(png.startsWith("GhostCapture_") && png.endsWith(".png"))
        assertTrue(mp4.startsWith("GhostCapture_") && mp4.endsWith(".mp4"))
    }
}
