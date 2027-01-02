package com.ghostcapture.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ghostcapture.app.BuildConfig
import com.ghostcapture.app.data.EdgeSide
import com.ghostcapture.app.data.GhostSettings
import com.ghostcapture.app.data.RecordingResolution
import com.ghostcapture.app.data.ThemeMode
import com.ghostcapture.app.ui.components.GhostCard
import com.ghostcapture.app.ui.components.GhostSectionHeader
import com.ghostcapture.app.ui.components.GhostToggleRow
import com.ghostcapture.app.ui.theme.GhostRadii
import com.ghostcapture.app.ui.theme.GhostSpacing
import com.ghostcapture.app.ui.theme.GhostTheme
import com.ghostcapture.app.ui.theme.TabularNumberStyle
import com.ghostcapture.app.update.UpdateInfo
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class RecordingPreset(
    val label: String,
    val resolution: RecordingResolution,
    val fps: Int,
    val bitrateMbps: Int
) {
    BALANCED("Balanced · 720p 30", RecordingResolution.P720, 30, 6),
    CRISP("Crisp · 1080p 30", RecordingResolution.P1080, 30, 10),
    SMOOTH("Smooth · 1080p 60", RecordingResolution.P1080, 60, 16)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: GhostSettings,
    isOverlayActive: Boolean,
    updateInfo: UpdateInfo?,
    isCheckingUpdate: Boolean,
    downloadProgress: Float?,
    downloadError: String?,
    onCheckForUpdate: () -> Unit,
    onInstallUpdate: (UpdateInfo) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onIdleOpacityChange: (Float) -> Unit,
    onTriggerSizeChange: (Int) -> Unit,
    onSnapEdgeChange: (EdgeSide) -> Unit,
    onKeepAlwaysOnChange: (Boolean) -> Unit,
    onLocateTrigger: () -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onResolutionChange: (RecordingResolution) -> Unit,
    onFpsChange: (Int) -> Unit,
    onBitrateChange: (Int) -> Unit,
    onInternalAudioChange: (Boolean) -> Unit,
    onShakeToStopChange: (Boolean) -> Unit,
    onShakeThresholdChange: (Float) -> Unit
) {
    val colors = GhostTheme.colors
    var showAdvancedVideo by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(GhostSpacing.Base),
        verticalArrangement = Arrangement.spacedBy(GhostSpacing.Base)
    ) {
        item {
            GhostSectionHeader(title = "Appearance")
            Spacer(Modifier.height(GhostSpacing.Sm))
            GhostCard {
                Text(
                    text = "App Theme",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemeMode.entries.size
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = colors.surfaceElevated,
                                activeContentColor = colors.textPrimary,
                                inactiveContainerColor = colors.surfaceDefault,
                                inactiveContentColor = colors.textSecondary,
                                activeBorderColor = colors.borderStrong,
                                inactiveBorderColor = colors.borderSubtle
                            ),
                            label = {
                                Text(
                                    text = mode.label,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }

        item {
            GhostSectionHeader(title = "Ghost Trigger")
            Spacer(Modifier.height(GhostSpacing.Sm))
            GhostCard {
                val opacitySliderState = rememberSliderState(settings.idleOpacity.coerceIn(0f, 0.8f), 0, 0f..0.8f)
                LaunchedEffect(settings.idleOpacity) {
                    val clamped = settings.idleOpacity.coerceIn(0f, 0.8f)
                    if (abs(opacitySliderState.value - clamped) > 0.005f) {
                        opacitySliderState.value = clamped
                    }
                }
                val sizeSliderState = rememberSliderState(settings.triggerSizeDp.toFloat(), 9, 36f..56f)
                LaunchedEffect(settings.triggerSizeDp) {
                    if (sizeSliderState.value.roundToInt() != settings.triggerSizeDp) {
                        sizeSliderState.value = settings.triggerSizeDp.toFloat()
                    }
                }

                val liveOpacity = opacitySliderState.value
                val liveSizeDp = sizeSliderState.value.roundToInt()
                val opacityPct = (liveOpacity * 100).roundToInt()
                val inGhostZone = opacityPct <= 15

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Idle Opacity · $opacityPct%",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                .merge(TabularNumberStyle),
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (inGhostZone) {
                                "Ghost Zone (0–15%): near-invisible over media."
                            } else {
                                "Visible mode (capped at 80% for Android touch safety)."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (inGhostZone) colors.accent else colors.textSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(GhostRadii.Control))
                            .background(colors.previewBackdrop)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(GhostRadii.Control))
                            .semantics {
                                contentDescription = "Live trigger preview, $opacityPct percent opacity, $liveSizeDp dp"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(liveSizeDp.coerceAtMost(44).dp)
                                .alpha(liveOpacity)
                                .clip(CircleShape)
                                .background(colors.accent)
                                .border(2.dp, Color.White, CircleShape)
                        )
                    }
                }

                Slider(
                    state = opacitySliderState,
                    onValueChange = { value -> opacitySliderState.value = value },
                    onValueChangeFinished = { onIdleOpacityChange(opacitySliderState.value) },
                    modifier = Modifier.semantics {
                        contentDescription = "Idle opacity"
                        stateDescription = "$opacityPct percent"
                    }
                )

                Text(
                    text = "Trigger Size · $liveSizeDp dp",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        .merge(TabularNumberStyle),
                    color = colors.textPrimary
                )
                Slider(
                    state = sizeSliderState,
                    onValueChange = { value -> sizeSliderState.value = value },
                    onValueChangeFinished = { onTriggerSizeChange(sizeSliderState.value.roundToInt()) },
                    modifier = Modifier.semantics {
                        contentDescription = "Trigger visual size"
                        stateDescription = "$liveSizeDp dp"
                    }
                )

                Text(
                    text = "Dock Edge",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EdgeSide.entries.forEachIndexed { index, edge ->
                        SegmentedButton(
                            selected = settings.snapEdge == edge,
                            onClick = { onSnapEdgeChange(edge) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = EdgeSide.entries.size
                            ),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = colors.surfaceElevated,
                                activeContentColor = colors.textPrimary,
                                inactiveContainerColor = colors.surfaceDefault,
                                inactiveContentColor = colors.textSecondary,
                                activeBorderColor = colors.borderStrong,
                                inactiveBorderColor = colors.borderSubtle
                            ),
                            label = {
                                Text(
                                    text = if (edge == EdgeSide.LEFT) "Left Edge" else "Right Edge",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }

                HorizontalDivider(color = colors.borderSubtle)

                GhostToggleRow(
                    title = "Keep Always On",
                    subtitle = "Restores Ghost Trigger across Recents swipes and device reboots.",
                    checked = settings.keepAlwaysOn,
                    onCheckedChange = onKeepAlwaysOnChange
                )

                GhostToggleRow(
                    title = "Haptic Feedback",
                    subtitle = "Crisp pulse on screenshot and double pulse on record start/stop.",
                    checked = settings.hapticFeedback,
                    onCheckedChange = onHapticsChange
                )

                FilledTonalButton(
                    onClick = onLocateTrigger,
                    shape = RoundedCornerShape(GhostRadii.Control),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colors.surfaceElevated,
                        contentColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(if (isOverlayActive) "Locate Trigger on Screen" else "Show & Locate Trigger")
                }
            }
        }

        item {
            GhostSectionHeader(title = "Recording")
            Spacer(Modifier.height(GhostSpacing.Sm))
            GhostCard {
                Text(
                    text = "Quality Preset",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
                    verticalArrangement = Arrangement.spacedBy(GhostSpacing.Sm)
                ) {
                    RecordingPreset.entries.forEach { preset ->
                        val selected = settings.recordingResolution == preset.resolution &&
                            settings.recordingFps == preset.fps &&
                            settings.videoBitrateMbps == preset.bitrateMbps
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onResolutionChange(preset.resolution)
                                onFpsChange(preset.fps)
                                onBitrateChange(preset.bitrateMbps)
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showAdvancedVideo = !showAdvancedVideo }
                        .padding(vertical = GhostSpacing.Xs)
                ) {
                    Text(
                        text = "Advanced Video (${settings.recordingResolution.label} · ${settings.recordingFps} FPS · ${settings.videoBitrateMbps} Mbps)",
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showAdvancedVideo) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (showAdvancedVideo) "Hide advanced video settings" else "Show advanced video settings",
                        tint = colors.textMuted
                    )
                }

                AnimatedVisibility(visible = showAdvancedVideo) {
                    Column(verticalArrangement = Arrangement.spacedBy(GhostSpacing.Md)) {
                        Text("Resolution", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
                            verticalArrangement = Arrangement.spacedBy(GhostSpacing.Sm)
                        ) {
                            RecordingResolution.entries.forEach { res ->
                                FilterChip(
                                    selected = settings.recordingResolution == res,
                                    onClick = { onResolutionChange(res) },
                                    label = { Text(res.label) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        Text("Frame Rate", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
                            verticalArrangement = Arrangement.spacedBy(GhostSpacing.Sm)
                        ) {
                            listOf(30, 60).forEach { fps ->
                                FilterChip(
                                    selected = settings.recordingFps == fps,
                                    onClick = { onFpsChange(fps) },
                                    label = { Text("$fps FPS") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        Text("H.264 Bitrate", style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
                            verticalArrangement = Arrangement.spacedBy(GhostSpacing.Sm)
                        ) {
                            listOf(6, 10, 16).forEach { mbps ->
                                FilterChip(
                                    selected = settings.videoBitrateMbps == mbps,
                                    onClick = { onBitrateChange(mbps) },
                                    label = { Text("$mbps Mbps") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = colors.borderSubtle)

                GhostToggleRow(
                    title = "Internal Audio (AAC 48 kHz)",
                    subtitle = "Captures media and game playback audio directly.",
                    checked = settings.captureInternalAudio,
                    onCheckedChange = onInternalAudioChange
                )

                GhostToggleRow(
                    title = "Shake to Stop Recording",
                    subtitle = "Firmly shake your phone to finish and save.",
                    checked = settings.shakeToStop,
                    onCheckedChange = onShakeToStopChange
                )

                if (settings.shakeToStop) {
                    val shakeSliderState = rememberSliderState(settings.shakeThresholdG, 0, 1.8f..4.2f)
                    LaunchedEffect(settings.shakeThresholdG) {
                        if (abs(shakeSliderState.value - settings.shakeThresholdG) > 0.05f) {
                            shakeSliderState.value = settings.shakeThresholdG
                        }
                    }
                    val formattedG = String.format(Locale.US, "%.1f", shakeSliderState.value)
                    Text(
                        text = "Shake Sensitivity · $formattedG G",
                        style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                        color = colors.textSecondary
                    )
                    Slider(
                        state = shakeSliderState,
                        onValueChange = { value -> shakeSliderState.value = value },
                        onValueChangeFinished = { onShakeThresholdChange(shakeSliderState.value) },
                        modifier = Modifier.semantics {
                            contentDescription = "Shake sensitivity"
                            stateDescription = "$formattedG G"
                        }
                    )
                }
            }
        }

        item {
            GhostSectionHeader(title = "App & Updates")
            Spacer(Modifier.height(GhostSpacing.Sm))
            GhostCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GhostCapture v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                .merge(TabularNumberStyle),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "100% on-device captures • Zero analytics • Scoped Storage",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                }

                if (updateInfo != null && updateInfo.isNewerThanCurrent) {
                    Text(
                        text = "New version v${updateInfo.versionName} ready",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent
                    )
                    when {
                        downloadProgress != null && downloadProgress < 0f -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "Downloading…",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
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
                                color = colors.textSecondary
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
                                onClick = { onInstallUpdate(updateInfo) },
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
                } else {
                    FilledTonalButton(
                        onClick = onCheckForUpdate,
                        enabled = !isCheckingUpdate,
                        shape = RoundedCornerShape(GhostRadii.Control),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colors.surfaceElevated,
                            contentColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text(if (isCheckingUpdate) "Checking GitHub…" else "Check for Updates")
                    }
                }
            }
        }
    }
}
