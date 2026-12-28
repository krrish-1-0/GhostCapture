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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import com.ghostcapture.app.util.CaptureMath
import kotlin.math.roundToInt

data class PermissionSummary(
    val canDrawOverlays: Boolean,
    val hasNotifications: Boolean,
    val hasRecordAudio: Boolean,
    val isAccessibilityEnabled: Boolean
)

@Composable
fun HomeScreen(
    runtime: CaptureStatusSnapshot,
    settings: GhostSettings,
    permissions: PermissionSummary,
    onToggleOverlay: (Boolean) -> Unit,
    onQuickScreenshot: () -> Unit,
    onToggleRecording: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationsPermission: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestAccessibility: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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

        item {
            GestureGuideCard(shakeToStop = settings.shakeToStop)
        }

        item {
            PermissionsCard(
                permissions = permissions,
                onRequestOverlay = onRequestOverlayPermission,
                onRequestNotifications = onRequestNotificationsPermission,
                onRequestAudio = onRequestAudioPermission,
                onRequestAccessibility = onRequestAccessibility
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
private fun GestureGuideCard(shakeToStop: Boolean) {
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
            GestureRow("Single Tap", "Auto-hides trigger for 2 frames, captures PNG, single haptic buzz.")
            GestureRow("Double Tap", "Starts or stops H.264 + internal audio recording (0% trigger opacity).")
            GestureRow("Long Press + Drag", "Raises opacity to 80% to snap to left/right edge or drop on Dismiss (×).")
            if (shakeToStop) {
                GestureRow("Shake Phone", "Quickly stops active screen recording without touching the screen.")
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
    onRequestAccessibility: () -> Unit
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
                icon = Icons.Outlined.AccessibilityNew,
                title = "Instant Screenshot Service (Optional)",
                subtitle = if (permissions.isAccessibilityEnabled) {
                    "Zero-popup single-tap screenshots active."
                } else {
                    "Zero-popup screenshots via AccessibilityService. Falls back to MediaProjection if off."
                },
                granted = permissions.isAccessibilityEnabled,
                actionLabel = "Setup",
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
                text = "• Protected Windows (FLAG_SECURE): Banking, DRM/OTT streaming, and private chat screens block capture at the OS level (producing black frames).\n" +
                    "• Audio Opt-Out: Apps that set allowAudioPlaybackCapture=\"false\" record video without internal audio.\n" +
                    "• Android 14–16 Security: Recording consent is requested once per session, and recording auto-saves cleanly if you lock your screen.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
