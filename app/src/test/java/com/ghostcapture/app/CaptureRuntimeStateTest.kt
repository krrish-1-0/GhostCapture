package com.ghostcapture.app

import com.ghostcapture.app.data.CaptureRuntimeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CaptureRuntimeStateTest {

    @Before
    fun resetState() {
        CaptureRuntimeState.setOverlayActive(false)
        CaptureRuntimeState.setRecording(false)
        CaptureRuntimeState.setAccessibilityConnected(false)
        CaptureRuntimeState.setConsentDialogActive(false)
        CaptureRuntimeState.clearStatus()
    }

    @Test
    fun overlayAndAccessibilityFlags_updateIndependently() {
        CaptureRuntimeState.setOverlayActive(true)
        CaptureRuntimeState.setAccessibilityConnected(true)

        val snap = CaptureRuntimeState.state.value
        assertTrue(snap.isOverlayActive)
        assertTrue(snap.isAccessibilityConnected)
        assertFalse(snap.isRecording)
    }

    @Test
    fun recordingLifecycle_resetsDurationOnStop() {
        CaptureRuntimeState.setRecording(true, 0L)
        CaptureRuntimeState.updateRecordingDuration(42L)
        assertTrue(CaptureRuntimeState.state.value.isRecording)
        assertEquals(42L, CaptureRuntimeState.state.value.recordingDurationSec)

        CaptureRuntimeState.setRecording(false, 99L)
        assertFalse(CaptureRuntimeState.state.value.isRecording)
        assertEquals(0L, CaptureRuntimeState.state.value.recordingDurationSec)
    }

    @Test
    fun consentDialogAndStatusMessages_updateAndClearCleanly() {
        CaptureRuntimeState.setConsentDialogActive(true)
        CaptureRuntimeState.postStatus("Recording started")
        assertTrue(CaptureRuntimeState.state.value.isConsentDialogActive)
        assertEquals("Recording started", CaptureRuntimeState.state.value.lastStatusMessage)

        CaptureRuntimeState.setConsentDialogActive(false)
        CaptureRuntimeState.clearStatus()
        assertFalse(CaptureRuntimeState.state.value.isConsentDialogActive)
        assertNull(CaptureRuntimeState.state.value.lastStatusMessage)
    }

    @Test
    fun notifyMediaChanged_incrementsMonotonically() {
        val before = CaptureRuntimeState.state.value.mediaChangeCounter
        CaptureRuntimeState.notifyMediaChanged()
        CaptureRuntimeState.notifyMediaChanged()
        assertEquals(before + 2L, CaptureRuntimeState.state.value.mediaChangeCounter)
    }
}
