package com.ghostcapture.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ghostDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ghost_capture_settings"
)

enum class EdgeSide { LEFT, RIGHT }

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class RecordingResolution(val label: String, val maxShortSide: Int?) {
    P720("720p HD", 720),
    P1080("1080p FHD", 1080),
    NATIVE("Native", null)
}

data class GhostSettings(
    val idleOpacity: Float = 0.08f, // 0% to 15% recommended Ghost Mode
    val triggerSizeDp: Int = 40,
    val snapEdge: EdgeSide = EdgeSide.RIGHT,
    val triggerYFraction: Float = 0.45f,
    val keepAlwaysOn: Boolean = true,
    val overlayDesiredActive: Boolean = false,
    val hapticFeedback: Boolean = true,
    val recordingResolution: RecordingResolution = RecordingResolution.P1080,
    val recordingFps: Int = 30,
    val videoBitrateMbps: Int = 10,
    val captureInternalAudio: Boolean = true,
    val shakeToStop: Boolean = true,
    val shakeThresholdG: Float = 2.7f,
    val accessibilityDisclosureAccepted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val IDLE_OPACITY = floatPreferencesKey("idle_opacity")
        val TRIGGER_SIZE_DP = intPreferencesKey("trigger_size_dp")
        val SNAP_EDGE = stringPreferencesKey("snap_edge")
        val TRIGGER_Y_FRACTION = floatPreferencesKey("trigger_y_fraction")
        val KEEP_ALWAYS_ON = booleanPreferencesKey("keep_always_on")
        val OVERLAY_DESIRED_ACTIVE = booleanPreferencesKey("overlay_desired_active")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val RECORDING_RESOLUTION = stringPreferencesKey("recording_resolution")
        val RECORDING_FPS = intPreferencesKey("recording_fps")
        val VIDEO_BITRATE_MBPS = intPreferencesKey("video_bitrate_mbps")
        val CAPTURE_INTERNAL_AUDIO = booleanPreferencesKey("capture_internal_audio")
        val SHAKE_TO_STOP = booleanPreferencesKey("shake_to_stop")
        val SHAKE_THRESHOLD_G = floatPreferencesKey("shake_threshold_g")
        val ACCESSIBILITY_DISCLOSURE_ACCEPTED = booleanPreferencesKey("a11y_disclosure_accepted")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<GhostSettings> = context.ghostDataStore.data.map { prefs ->
        GhostSettings(
            idleOpacity = (prefs[Keys.IDLE_OPACITY] ?: 0.08f).coerceIn(0f, 1f),
            triggerSizeDp = (prefs[Keys.TRIGGER_SIZE_DP] ?: 40).coerceIn(32, 64),
            snapEdge = prefs[Keys.SNAP_EDGE]?.let { runCatching { EdgeSide.valueOf(it) }.getOrNull() }
                ?: EdgeSide.RIGHT,
            triggerYFraction = (prefs[Keys.TRIGGER_Y_FRACTION] ?: 0.45f).coerceIn(0.05f, 0.90f),
            keepAlwaysOn = prefs[Keys.KEEP_ALWAYS_ON] ?: true,
            overlayDesiredActive = prefs[Keys.OVERLAY_DESIRED_ACTIVE] ?: false,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            recordingResolution = prefs[Keys.RECORDING_RESOLUTION]?.let {
                runCatching { RecordingResolution.valueOf(it) }.getOrNull()
            } ?: RecordingResolution.P1080,
            recordingFps = prefs[Keys.RECORDING_FPS] ?: 30,
            videoBitrateMbps = prefs[Keys.VIDEO_BITRATE_MBPS] ?: 10,
            captureInternalAudio = prefs[Keys.CAPTURE_INTERNAL_AUDIO] ?: true,
            shakeToStop = prefs[Keys.SHAKE_TO_STOP] ?: true,
            shakeThresholdG = (prefs[Keys.SHAKE_THRESHOLD_G] ?: 2.7f).coerceIn(1.8f, 4.5f),
            accessibilityDisclosureAccepted = prefs[Keys.ACCESSIBILITY_DISCLOSURE_ACCEPTED] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM
        )
    }

    suspend fun setIdleOpacity(value: Float) {
        context.ghostDataStore.edit { it[Keys.IDLE_OPACITY] = value.coerceIn(0f, 1f) }
    }

    suspend fun setTriggerSizeDp(dp: Int) {
        context.ghostDataStore.edit { it[Keys.TRIGGER_SIZE_DP] = dp.coerceIn(32, 64) }
    }

    suspend fun setSnapEdge(edge: EdgeSide) {
        context.ghostDataStore.edit { it[Keys.SNAP_EDGE] = edge.name }
    }

    suspend fun setTriggerPosition(edge: EdgeSide, yFraction: Float) {
        context.ghostDataStore.edit {
            it[Keys.SNAP_EDGE] = edge.name
            it[Keys.TRIGGER_Y_FRACTION] = yFraction.coerceIn(0.05f, 0.90f)
        }
    }

    suspend fun setKeepAlwaysOn(enabled: Boolean) {
        context.ghostDataStore.edit { it[Keys.KEEP_ALWAYS_ON] = enabled }
    }

    suspend fun setOverlayDesiredActive(active: Boolean) {
        context.ghostDataStore.edit { it[Keys.OVERLAY_DESIRED_ACTIVE] = active }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.ghostDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setRecordingResolution(resolution: RecordingResolution) {
        context.ghostDataStore.edit { it[Keys.RECORDING_RESOLUTION] = resolution.name }
    }

    suspend fun setRecordingFps(fps: Int) {
        context.ghostDataStore.edit { it[Keys.RECORDING_FPS] = fps }
    }

    suspend fun setVideoBitrateMbps(mbps: Int) {
        context.ghostDataStore.edit { it[Keys.VIDEO_BITRATE_MBPS] = mbps }
    }

    suspend fun setCaptureInternalAudio(enabled: Boolean) {
        context.ghostDataStore.edit { it[Keys.CAPTURE_INTERNAL_AUDIO] = enabled }
    }

    suspend fun setShakeToStop(enabled: Boolean) {
        context.ghostDataStore.edit { it[Keys.SHAKE_TO_STOP] = enabled }
    }

    suspend fun setShakeThresholdG(threshold: Float) {
        context.ghostDataStore.edit { it[Keys.SHAKE_THRESHOLD_G] = threshold.coerceIn(1.8f, 4.5f) }
    }

    suspend fun setAccessibilityDisclosureAccepted(accepted: Boolean) {
        context.ghostDataStore.edit { it[Keys.ACCESSIBILITY_DISCLOSURE_ACCEPTED] = accepted }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.ghostDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }
}
