package com.ghostcapture.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ghostcapture.app.data.CaptureStatusSnapshot
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.ui.components.GhostCard
import com.ghostcapture.app.ui.components.GhostSectionHeader
import com.ghostcapture.app.ui.components.GhostStatusPill
import com.ghostcapture.app.ui.components.StatusPillTone
import com.ghostcapture.app.ui.theme.GhostRadii
import com.ghostcapture.app.ui.theme.GhostSpacing
import com.ghostcapture.app.ui.theme.GhostTheme
import com.ghostcapture.app.ui.theme.TabularNumberStyle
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

private data class SetupItem(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val granted: Boolean,
    val actionLabel: String,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    runtime: CaptureStatusSnapshot,
    settings: GhostSettings,
    permissions: PermissionSummary,
    updateInfo: UpdateInfo?,
    downloadProgress: Float?,
    downloadError: String?,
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
    val colors = GhostTheme.colors
    var showHelpSheet by rememberSaveable { mutableStateOf(false) }
    var showAllPermissions by rememberSaveable { mutableStateOf(false) }

    val setupItems = listOf(
        SetupItem(
            icon = Icons.Outlined.Layers,
            title = "Display Over Other Apps",
            subtitle = "Required for the floating Ghost Trigger.",
            granted = permissions.canDrawOverlays,
            actionLabel = "Allow",
            onClick = onRequestOverlayPermission
        ),
        SetupItem(
            icon = Icons.Outlined.AccessibilityNew,
            title = "Instant Screenshot Service",
            subtitle = when {
                permissions.isAccessibilityConnected -> "Connected for zero-popup 1-tap screenshots."
                permissions.isAccessibilityEnabledInSettings -> "Paused by Android — toggle off & on to reconnect."
                else -> "Enables 1-tap screenshots with zero popups."
            },
            granted = permissions.isAccessibilityConnected,
            actionLabel = if (permissions.isAccessibilityEnabledInSettings) "Reconnect" else "Enable",
            onClick = onRequestAccessibility
        ),
        SetupItem(
            icon = Icons.Outlined.Bolt,
            title = "Unrestricted Battery",
            subtitle = "Keeps the floating trigger alive in background.",
            granted = permissions.isIgnoringBatteryOptimizations,
            actionLabel = "Allow",
            onClick = onRequestBatteryUnrestricted
        ),
        SetupItem(
            icon = Icons.Outlined.Mic,
            title = "Internal Audio Capture",
            subtitle = "Required for Reels, media, and game sound.",
            granted = permissions.hasRecordAudio,
            actionLabel = "Grant",
            onClick = onRequestAudioPermission
        ),
        SetupItem(
            icon = Icons.Outlined.Notifications,
            title = "Notifications",
            subtitle = "Shows active recording timer and Stop control.",
            granted = permissions.hasNotifications,
            actionLabel = "Grant",
            onClick = onRequestNotificationsPermission
        )
    )

    val grantedCount = setupItems.count { it.granted }
    val pendingItems = setupItems.filterNot { it.granted }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(GhostSpacing.Base),
        verticalArrangement = Arrangement.spacedBy(GhostSpacing.Base)
    ) {
        if (updateInfo?.isNewerThanCurrent == true) {
            item {
                HomeUpdateBannerCard(
                    updateInfo = updateInfo,
                    downloadProgress = downloadProgress,
                    downloadError = downloadError,
                    onInstallUpdate = { onInstallUpdate(updateInfo) }
                )
            }
        }

        item {
            HeroCockpitCard(
                runtime = runtime,
                settings = settings,
                canDrawOverlays = permissions.canDrawOverlays,
                onToggleOverlay = onToggleOverlay,
                onQuickScreenshot = onQuickScreenshot,
                onToggleRecording = onToggleRecording
            )
        }

        item {
            GhostSectionHeader(
                title = if (pendingItems.isEmpty()) "System Status" else "Setup Checklist ($grantedCount/${setupItems.size})"
            )
            Spacer(Modifier.height(GhostSpacing.Sm))
            SetupChecklistCard(
                allItems = setupItems,
                pendingItems = pendingItems,
                expanded = showAllPermissions,
                onToggleExpanded = { showAllPermissions = !showAllPermissions }
            )
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(GhostRadii.Card))
                    .clickable { showHelpSheet = true },
                shape = RoundedCornerShape(GhostRadii.Card),
                color = colors.surfaceDefault,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .padding(GhostSpacing.Base)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(GhostSpacing.Md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gestures & Android OS Guardrails",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Single tap, double tap, drag, shake, and DRM limits",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Open gestures and guardrails guide",
                        tint = colors.textMuted
                    )
                }
            }
        }
    }

    if (showHelpSheet) {
        ModalBottomSheet(
            onDismissRequest = { showHelpSheet = false },
            containerColor = colors.surfaceDefault
        ) {
            GesturesAndGuardrailsSheetContent(
                shakeToStop = settings.shakeToStop,
                isAccessibilityConnected = permissions.isAccessibilityConnected
            )
        }
    }
}

@Composable
private fun HeroCockpitCard(
    runtime: CaptureStatusSnapshot,
    settings: GhostSettings,
    canDrawOverlays: Boolean,
    onToggleOverlay: (Boolean) -> Unit,
    onQuickScreenshot: () -> Unit,
    onToggleRecording: () -> Unit
) {
    val colors = GhostTheme.colors
    val (pillText, pillTone, pulse) = when {
        runtime.isRecording -> Triple(
            "REC ${CaptureMath.formatDuration(runtime.recordingDurationSec)}",
            StatusPillTone.RECORD,
            true
        )
        runtime.isOverlayActive -> Triple(
            "Active • ${(settings.idleOpacity * 100).roundToInt()}%",
            StatusPillTone.SUCCESS,
            false
        )
        !canDrawOverlays -> Triple("Setup Needed", StatusPillTone.WARNING, false)
        else -> Triple("Standby", StatusPillTone.NEUTRAL, false)
    }

    GhostCard(
        borderColor = if (runtime.isRecording) colors.record.copy(alpha = 0.55f) else colors.borderSubtle
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Live mini-preview of floating dot
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(GhostRadii.Control))
                    .background(colors.previewBackdrop)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(GhostRadii.Control))
                    .semantics {
                        contentDescription = if (runtime.isRecording) {
                            "Floating trigger preview, recording active"
                        } else {
                            "Floating trigger preview at ${(settings.idleOpacity * 100).roundToInt()} percent opacity"
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .alpha(
                            if (runtime.isRecording) 0.9f
                            else settings.idleOpacity.coerceIn(0.18f, 0.8f)
                        )
                        .clip(CircleShape)
                        .background(if (runtime.isRecording) colors.record else colors.accent)
                        .border(1.5.dp, Color.White, CircleShape)
                )
            }

            Spacer(Modifier.width(GhostSpacing.Md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ghost Trigger",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                GhostStatusPill(text = pillText, tone = pillTone, pulse = pulse)
            }

            Switch(
                checked = runtime.isOverlayActive,
                onCheckedChange = onToggleOverlay,
                modifier = Modifier.semantics {
                    contentDescription = if (runtime.isOverlayActive) {
                        "Turn off floating Ghost Trigger"
                    } else {
                        "Turn on floating Ghost Trigger"
                    }
                }
            )
        }

        HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)

        Row(
            horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onToggleRecording,
                modifier = Modifier
                    .weight(1.15f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(GhostRadii.Control),
                colors = if (runtime.isRecording) {
                    ButtonDefaults.buttonColors(
                        containerColor = colors.record,
                        contentColor = Color.White
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = colors.textPrimary,
                        contentColor = colors.bgCanvas
                    )
                }
            ) {
                Icon(
                    imageVector = if (runtime.isRecording) Icons.Outlined.Stop else Icons.Outlined.FiberManualRecord,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(GhostSpacing.Sm))
                Text(
                    text = if (runtime.isRecording) "Stop Rec" else "Record",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalButton(
                onClick = onQuickScreenshot,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(GhostRadii.Control),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.textPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(GhostSpacing.Sm))
                Text(
                    text = "Quick Shot",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SetupChecklistCard(
    allItems: List<SetupItem>,
    pendingItems: List<SetupItem>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    val colors = GhostTheme.colors
    if (pendingItems.isEmpty()) {
        GhostCard(
            borderColor = colors.success.copy(alpha = 0.35f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleExpanded)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = colors.success,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(GhostSpacing.Md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "All permissions active",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Zero-popup screenshots, internal audio, and always-on ready.",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse permissions list" else "Inspect permissions",
                    tint = colors.textMuted
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(GhostSpacing.Md)) {
                    HorizontalDivider(color = colors.borderSubtle)
                    allItems.forEach { item ->
                        SetupPermissionRow(item)
                    }
                }
            }
        }
    } else {
        GhostCard {
            pendingItems.forEachIndexed { index, item ->
                SetupPermissionRow(item)
                if (index < pendingItems.lastIndex) {
                    HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun SetupPermissionRow(item: SetupItem) {
    val colors = GhostTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = if (item.granted) colors.success else colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(GhostSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }
        Spacer(Modifier.width(GhostSpacing.Sm))
        if (item.granted) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = "${item.title} granted",
                tint = colors.success,
                modifier = Modifier.size(20.dp)
            )
        } else {
            FilledTonalButton(
                onClick = item.onClick,
                shape = RoundedCornerShape(GhostRadii.Control),
                contentPadding = PaddingValues(horizontal = GhostSpacing.Md, vertical = 10.dp),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.surfaceElevated,
                    contentColor = colors.textPrimary
                )
            ) {
                Text(
                    text = item.actionLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GesturesAndGuardrailsSheetContent(
    shakeToStop: Boolean,
    isAccessibilityConnected: Boolean
) {
    val colors = GhostTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = GhostSpacing.Base, vertical = GhostSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(GhostSpacing.Md)
    ) {
        Text(
            text = "Gestures & OS Guardrails",
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary
        )

        GuideItem(
            title = "Single Tap",
            detail = if (isAccessibilityConnected) {
                "Instant zero-popup PNG screenshot saved to Pictures/Screenshots."
            } else {
                "Enable Instant Screenshot Service in Setup Checklist for 1-tap PNG screenshots."
            }
        )
        GuideItem(
            title = "Double Tap",
            detail = "Starts or stops H.264 + internal audio MP4 recording (red indicator shown while active)."
        )
        GuideItem(
            title = "Long Press + Drag",
            detail = "Snap the trigger to the left or right edge, or drop on the bottom Dismiss (×) zone."
        )
        if (shakeToStop) {
            GuideItem(
                title = "Shake Phone",
                detail = "Stops an active recording without touching the screen."
            )
        }

        HorizontalDivider(color = colors.borderSubtle)

        Text(
            text = "Android OS Limits",
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary
        )
        Text(
            text = "• Android 14–16 requires 1-tap \"Start now\" confirmation per video recording session.\n" +
                "• Protected apps (banking/DRM with FLAG_SECURE) render black frames at the OS level.\n" +
                "• Apps setting allowAudioPlaybackCapture=\"false\" record video without internal audio.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(GhostSpacing.Base))
    }
}

@Composable
private fun GuideItem(title: String, detail: String) {
    val colors = GhostTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.accent
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun HomeUpdateBannerCard(
    updateInfo: UpdateInfo,
    downloadProgress: Float?,
    downloadError: String?,
    onInstallUpdate: () -> Unit
) {
    val colors = GhostTheme.colors
    GhostCard(
        containerColor = colors.accentContainer,
        borderColor = colors.accent.copy(alpha = 0.45f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.SystemUpdate,
                contentDescription = null,
                tint = colors.onAccentContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(GhostSpacing.Sm))
            Text(
                text = "Update v${updateInfo.versionName} Available",
                style = MaterialTheme.typography.titleMedium,
                color = colors.onAccentContainer
            )
        }
        if (updateInfo.releaseNotes.isNotBlank()) {
            Text(
                text = updateInfo.releaseNotes,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onAccentContainer.copy(alpha = 0.9f)
            )
        }
        when {
            downloadProgress != null && downloadProgress < 0f -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Downloading…",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onAccentContainer
                )
            }
            downloadProgress != null -> {
                LinearProgressIndicator(
                    progress = { downloadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Downloading… ${(downloadProgress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                    color = colors.onAccentContainer
                )
            }
            else -> {
                if (!downloadError.isNullOrBlank()) {
                    Text(
                        text = "Download paused: $downloadError",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.warning
                    )
                }
                Button(
                    onClick = onInstallUpdate,
                    shape = RoundedCornerShape(GhostRadii.Control),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        if (!downloadError.isNullOrBlank()) {
                            "Retry Download v${updateInfo.versionName}"
                        } else {
                            "Download & Install v${updateInfo.versionName}"
                        }
                    )
                }
            }
        }
    }
}
