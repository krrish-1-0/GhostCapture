package com.ghostcapture.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ghostcapture.app.data.CaptureStatusSnapshot
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.ui.theme.GhostGreen
import com.ghostcapture.app.ui.theme.GhostRed
import com.ghostcapture.app.update.UpdateInfo
import com.ghostcapture.app.util.CaptureMath
import kotlin.math.roundToInt

data class PermissionSummary(
    val canDrawOverlays: Boolean,
    val hasNotifications: Boolean,
    val hasRecordAudio: Boolean,
    val isAccessibilityConnected: Boolean,
    val isAccessibilityEnabledInSettings: Boolean,
    val isIgnoringBatteryOptimizations: Boolean
)

@Composable
fun HomeScreen(
    runtime: CaptureStatusSnapshot,
    settings: GhostSettings,
    permissions: PermissionSummary,
    updateInfo: UpdateInfo?,
    downloadProgress: Float?,
    onInstallUpdate: (UpdateInfo) -> Unit,
    onToggleOverlay: (Boolean) -> Unit,
    onQuickScreenshot: () -> Unit,
    onToggleRecording: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationsPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (updateInfo?.isNewerThanCurrent == true) {
            item {
                HomeUpdateBannerCard(
                    updateInfo = updateInfo,
                    downloadProgress = downloadProgress,
                    onInstallUpdate = { onInstallUpdate(updateInfo) }
                )
            }
        }

        item {
            HeroControlCard(
                runtime = runtime,
                settings = settings,
                canDrawOverlays = permissions.canDrawOverlays,
                onToggleOverlay = onToggleOverlay,
                onQuickScreenshot = onQuickScreenshot,
                onToggleRecording = onToggleRecording
            )
        }

        if (!permissions.isAccessibilityConnected) {
            item {
                ZeroPopupBannerCard(
                    isPausedByOs = permissions.isAccessibilityEnabledInSettings,
                    onSetupAccessibility = onRequestAccessibility
                )
            }
        }

        item {
            GestureGuideCard(
                shakeToStop = settings.shakeToStop,
                isAccessibilityConnected = permissions.isAccessibilityConnected
            )
        }

        item {
            PermissionsCard(
                permissions = permissions,
                onRequestOverlay = onRequestOverlayPermission,
                onRequestNotifications = onRequestNotificationsPermission,
                onRequestAudio = onRequestAudioPermission,
                onRequestAccessibility = onRequestAccessibility,
                onRequestBatteryUnrestricted = onRequestBatteryUnrestricted
            )
        }

        item {
            LimitationsCard()
        }
    }
}

@Composable
private fun HeroControlCard(
    runtime: CaptureStatusSnapshot,
    settings: GhostSettings,
    canDrawOverlays: Boolean,
    onToggleOverlay: (Boolean) -> Unit,
    onQuickScreenshot: () -> Unit,
    onToggleRecording: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ghost Trigger",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (runtime.isOverlayActive) {
                            "Active • ${(settings.idleOpacity * 100).roundToInt()}% opacity (${settings.snapEdge.name.lowercase()} edge)"
                        } else {
                            "Docked near-invisible floating trigger"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = runtime.isOverlayActive,
                    onCheckedChange = onToggleOverlay
                )
            }

            if (runtime.isRecording) {
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(GhostRed.copy(alpha = 0.16f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(GhostRed)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Recording • ${CaptureMath.formatDuration(runtime.recordingDurationSec)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = GhostRed
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = onQuickScreenshot,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Screenshot")
                }

                Button(
                    onClick = onToggleRecording,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = if (runtime.isRecording) {
                        ButtonDefaults.buttonColors(containerColor = GhostRed)
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    Icon(
                        imageVector = if (runtime.isRecording) Icons.Outlined.Stop else Icons.Outlined.FiberManualRecord,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (runtime.isRecording) "Stop" else "Record")
                }
            }

            if (!canDrawOverlays) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Grant \"Display over other apps\" below to enable the floating Ghost Trigger.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun ZeroPopupBannerCard(
    isPausedByOs: Boolean,
    onSetupAccessibility: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.AccessibilityNew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isPausedByOs) {
                        "Reconnect Instant Screenshot Service"
                    } else {
                        "Zero-Popup Instant Screenshots"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = if (isPausedByOs) {
                    "Android paused GhostCapture's Instant Screenshot service in the background. Open Accessibility Settings and toggle GhostCapture off and on to reconnect 1-tap screenshots."
                } else {
                    "Turn on GhostCapture's Instant Screenshot service so single-tap screenshots capture immediately with zero \"Share your screen\" popups. Double-tap video recording uses Android 14+'s 1-tap \"Start now\" prompt (pre-selected to Entire Screen)."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Button(
                onClick = onSetupAccessibility,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isPausedByOs) "Open Accessibility Settings" else "Enable Zero-Popup Screenshots")
            }
        }
    }
}

@Composable
private fun GestureGuideCard(
    shakeToStop: Boolean,
    isAccessibilityConnected: Boolean
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text("Ghost-Mode Gestures", style = MaterialTheme.typography.titleMedium)
            }
            GestureRow(
                title = "Single Tap",
                detail = if (isAccessibilityConnected) {
                    "Zero-popup PNG screenshot — hides trigger for 2 frames, saves to Pictures/Screenshots, single haptic buzz."
                } else {
                    "Enable Instant Screenshot Service above for zero-popup 1-tap PNG screenshots."
                }
            )
            GestureRow(
                title = "Double Tap",
                detail = "Starts/stops H.264 + internal audio MP4 recording (red indicator shown while recording; 1-tap \"Start now\" on Android 14+)."
            )
            GestureRow(
                title = "Long Press + Drag",
                detail = "Raises opacity to 80% to snap to left/right edge or drop on Dismiss (×)."
            )
            if (shakeToStop) {
                GestureRow(
                    title = "Shake Phone",
                    detail = "Quickly stops active screen recording without touching the screen."
                )
            }
        }
    }
}

@Composable
private fun GestureRow(title: String, detail: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PermissionsCard(
    permissions: PermissionSummary,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestAudio: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Permissions & Capture Engine", style = MaterialTheme.typography.titleMedium)

            PermissionRow(
                icon = Icons.Outlined.Layers,
                title = "Display Over Other Apps",
                subtitle = "Required for the floating Ghost Trigger.",
                granted = permissions.canDrawOverlays,
                actionLabel = "Allow",
                onClick = onRequestOverlay
            )

            PermissionRow(
                icon = Icons.Outlined.Bolt,
                title = "Keep Always On (Unrestricted Battery)",
                subtitle = if (permissions.isIgnoringBatteryOptimizations) {
                    "Unrestricted battery active — trigger stays alive over every app."
                } else {
                    "Prevents Android from putting the floating Ghost Trigger to sleep."
                },
                granted = permissions.isIgnoringBatteryOptimizations,
                actionLabel = "Allow",
                onClick = onRequestBatteryUnrestricted
            )

            PermissionRow(
                icon = Icons.Outlined.AccessibilityNew,
                title = "Instant Screenshot Service (Zero Popups)",
                subtitle = when {
                    permissions.isAccessibilityConnected ->
                        "Connected — zero-popup single-tap screenshots active."
                    permissions.isAccessibilityEnabledInSettings ->
                        "Paused by Android — toggle off and on in Accessibility Settings to reconnect."
                    else ->
                        "Required for 1-tap screenshots without \"Share your screen\" popups."
                },
                granted = permissions.isAccessibilityConnected,
                actionLabel = if (permissions.isAccessibilityEnabledInSettings) "Reconnect" else "Setup",
                onClick = onRequestAccessibility
            )

            PermissionRow(
                icon = Icons.Outlined.Mic,
                title = "Internal Audio Capture",
                subtitle = "Required by Android for AudioPlaybackCapture (Reels/media sound).",
                granted = permissions.hasRecordAudio,
                actionLabel = "Grant",
                onClick = onRequestAudio
            )

            PermissionRow(
                icon = Icons.Outlined.Notifications,
                title = "Notifications",
                subtitle = "Shows active recording timer & quick Stop button.",
                granted = permissions.hasNotifications,
                actionLabel = "Grant",
                onClick = onRequestNotifications
            )
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) GhostGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = "Granted",
                tint = GhostGreen,
                modifier = Modifier.size(22.dp)
            )
        } else {
            FilledTonalButton(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun LimitationsCard() {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Android OS Guardrails", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = "• Android 14–16 Capture Prompts: Single-tap screenshots need zero popups when Accessibility is enabled. Double-tap video recording uses Android's mandatory 1-tap \"Start now\" dialog (pre-selected to Entire Screen, and Ghost Trigger hides itself automatically so taps are never blocked).\n" +
                    "• Protected Windows (FLAG_SECURE): Banking, DRM/OTT streaming, and private chat screens block capture at the OS level (producing black frames).\n" +
                    "• Audio Opt-Out: Apps that set allowAudioPlaybackCapture=\"false\" record video without internal audio.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HomeUpdateBannerCard(
    updateInfo: UpdateInfo,
    downloadProgress: Float?,
    onInstallUpdate: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Update v${updateInfo.versionName} Available",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            if (updateInfo.releaseNotes.isNotBlank()) {
                Text(
                    text = updateInfo.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Downloading update… ${(downloadProgress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                Button(
                    onClick = onInstallUpdate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Download & Install v${updateInfo.versionName}")
                }
            }
        }
    }
}
