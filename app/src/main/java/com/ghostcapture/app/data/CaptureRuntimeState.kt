package com.ghostcapture.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CaptureStatusSnapshot(
    val isOverlayActive: Boolean = false,
    val isRecording: Boolean = false,
    val recordingDurationSec: Long = 0L,
    val isAccessibilityConnected: Boolean = false,
    val isConsentDialogActive: Boolean = false,
    val lastStatusMessage: String? = null,
    val mediaChangeCounter: Long = 0L
)

object CaptureRuntimeState {
    private val _state = MutableStateFlow(CaptureStatusSnapshot())
    val state: StateFlow<CaptureStatusSnapshot> = _state.asStateFlow()

    fun setOverlayActive(active: Boolean) {
        _state.update { it.copy(isOverlayActive = active) }
    }

    fun setRecording(recording: Boolean, durationSec: Long = 0L) {
        _state.update {
            it.copy(
                isRecording = recording,
                recordingDurationSec = if (recording) durationSec else 0L
            )
        }
    }

    fun updateRecordingDuration(durationSec: Long) {
        _state.update { it.copy(recordingDurationSec = durationSec) }
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _state.update { it.copy(isAccessibilityConnected = connected) }
    }

    fun setConsentDialogActive(active: Boolean) {
        _state.update { it.copy(isConsentDialogActive = active) }
    }

    fun postStatus(message: String) {
        _state.update { it.copy(lastStatusMessage = message) }
    }

    fun clearStatus() {
        _state.update { it.copy(lastStatusMessage = null) }
    }

    fun notifyMediaChanged() {
        _state.update { it.copy(mediaChangeCounter = it.mediaChangeCounter + 1) }
    }
}
