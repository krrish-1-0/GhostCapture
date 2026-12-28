package com.ghostcapture.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ghostcapture.app.BuildConfig
import com.ghostcapture.app.data.EdgeSide
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.data.RecordingResolution
import com.ghostcapture.app.ui.theme.GhostIndigo
import com.ghostcapture.app.update.UpdateInfo
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: GhostSettings,
    updateInfo: UpdateInfo?,
    isCheckingUpdate: Boolean,
    downloadProgress: Float?,
    onCheckForUpdate: () -> Unit,
    onInstallUpdate: (UpdateInfo) -> Unit,
    onIdleOpacityChange: (Float) -> Unit,
    onTriggerSizeChange: (Int) -> Unit,
    onSnapEdgeChange: (EdgeSide) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onResolutionChange: (RecordingResolution) -> Unit,
    onFpsChange: (Int) -> Unit,
    onBitrateChange: (Int) -> Unit,
    onInternalAudioChange: (Boolean) -> Unit,
    onShakeToStopChange: (Boolean) -> Unit,
    onShakeThresholdChange: (Float) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsCard(title = "Ghost Overlay Appearance") {
                val opacityPct = (settings.idleOpacity * 100).roundToInt()
                val inGhostZone = opacityPct <= 15

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Idle Opacity: $opacityPct%",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (inGhostZone) {
                                "Ghost Zone (0–15%): near-invisible while watching Reels."
                            } else {
                                "Visible mode. Lower to 0–15% for Ghost Mode."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (inGhostZone) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Live preview of trigger dot over dark video surface
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(settings.triggerSizeDp.coerceAtMost(44).dp)
                                .alpha(settings.idleOpacity)
                                .clip(CircleShape)
                                .background(GhostIndigo)
                                .border(2.dp, Color(0xFFE2E8F0), CircleShape)
                        )
                    }
                }

                Slider(
                    value = settings.idleOpacity,
                    onValueChange = onIdleOpacityChange,
                    valueRange = 0f..1f
                )

                Text(
                    text = "Trigger Size: ${settings.triggerSizeDp} dp (recommended 40 dp)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.triggerSizeDp.toFloat(),
                    onValueChange = { onTriggerSizeChange(it.roundToInt()) },
                    valueRange = 36f..56f,
                    steps = 9
                )

                Text("Dock Edge", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EdgeSide.entries.forEach { edge ->
                        FilterChip(
                            selected = settings.snapEdge == edge,
                            onClick = { onSnapEdgeChange(edge) },
                            label = { Text(if (edge == EdgeSide.LEFT) "Left Edge" else "Right Edge") }
                        )
                    }
                }

                ToggleRow(
                    title = "Haptic Feedback",
                    subtitle = "Single buzz on screenshot, double pulse on record start/stop.",
                    checked = settings.hapticFeedback,
                    onCheckedChange = onHapticsChange
                )
            }
        }

        item {
            SettingsCard(title = "Video & Internal Audio Recorder") {
                Text("Resolution", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecordingResolution.entries.forEach { res ->
                        FilterChip(
                            selected = settings.recordingResolution == res,
                            onClick = { onResolutionChange(res) },
                            label = { Text(res.label) }
                        )
                    }
                }

                Text("Frame Rate (FPS)", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60).forEach { fps ->
                        FilterChip(
                            selected = settings.recordingFps == fps,
                            onClick = { onFpsChange(fps) },
                            label = { Text("$fps FPS") }
                        )
                    }
                }

                Text("H.264 Bitrate", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(6, 10, 16).forEach { mbps ->
                        FilterChip(
                            selected = settings.videoBitrateMbps == mbps,
                            onClick = { onBitrateChange(mbps) },
                            label = { Text("$mbps Mbps") }
                        )
                    }
                }

                ToggleRow(
                    title = "Capture Internal Audio (AAC 48 kHz)",
                    subtitle = "Uses AudioPlaybackCapture for Reels, media, and game audio.",
                    checked = settings.captureInternalAudio,
                    onCheckedChange = onInternalAudioChange
                )
            }
        }

        item {
            SettingsCard(title = "Stop Controls") {
                ToggleRow(
                    title = "Shake to Stop Recording",
                    subtitle = "Firmly shake your phone to end and save an active recording.",
                    checked = settings.shakeToStop,
                    onCheckedChange = onShakeToStopChange
                )

                if (settings.shakeToStop) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Shake Threshold: ${String.format("%.1f", settings.shakeThresholdG)} G",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.shakeThresholdG,
                        onValueChange = onShakeThresholdChange,
                        valueRange = 1.8f..4.2f
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Auto-Update (GitHub Releases)") {
                Text(
                    text = "Installed version: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (updateInfo != null && updateInfo.isNewerThanCurrent) {
                    Text(
                        text = "New version v${updateInfo.versionName} available!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (updateInfo.releaseNotes.isNotBlank()) {
                        Text(
                            text = updateInfo.releaseNotes,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (downloadProgress != null) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading… ${(downloadProgress * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                    } else {
                        Button(
                            onClick = { onInstallUpdate(updateInfo) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Download & Install v${updateInfo.versionName}")
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onCheckForUpdate,
                        enabled = !isCheckingUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isCheckingUpdate) "Checking GitHub…" else "Check for Updates")
                    }
                }
            }
        }

        item {
            SettingsCard(title = "Privacy & Play Compliance") {
                Text(
                    text = "• 100% On-Device Captures: Zero analytics, zero cloud upload, zero storage permissions (Scoped Storage via MediaStore).\n" +
                        "• Screenshots save to Pictures/Screenshots (PNG).\n" +
                        "• Recordings save to Movies/Recordings (H.264 + AAC MP4).\n" +
                        "• Built for Android 16 (API 36) with 16 KB page-size alignment.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
