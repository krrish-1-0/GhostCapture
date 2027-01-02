package com.ghostcapture.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ghostcapture.app.ui.theme.GhostRadii
import com.ghostcapture.app.ui.theme.GhostSpacing
import com.ghostcapture.app.ui.theme.GhostTheme
import com.ghostcapture.app.ui.theme.TabularNumberStyle

enum class StatusPillTone { NEUTRAL, SUCCESS, WARNING, RECORD }

/**
 * Standardized surface container with crisp 1dp border and 8pt spacing rhythm.
 */
@Composable
fun GhostCard(
    modifier: Modifier = Modifier,
    containerColor: Color = GhostTheme.colors.surfaceDefault,
    borderColor: Color = GhostTheme.colors.borderSubtle,
    contentPadding: PaddingValues = PaddingValues(GhostSpacing.Base),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(GhostRadii.Card),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(GhostSpacing.Md),
            content = content
        )
    }
}

/**
 * Uppercase compact section overline marked as an accessibility heading.
 */
@Composable
fun GhostSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = GhostSpacing.Xs)
            .semantics { heading() }
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = GhostTheme.colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

/**
 * Compact status indicator pill with optional live pulsing dot (e.g., Recording / Ready / Setup Needed).
 */
@Composable
fun GhostStatusPill(
    text: String,
    tone: StatusPillTone,
    modifier: Modifier = Modifier,
    pulse: Boolean = false
) {
    val colors = GhostTheme.colors
    val (bg, fg, dotColor) = when (tone) {
        StatusPillTone.NEUTRAL -> Triple(colors.surfaceElevated, colors.textSecondary, colors.textMuted)
        StatusPillTone.SUCCESS -> Triple(colors.successSubtle, colors.success, colors.success)
        StatusPillTone.WARNING -> Triple(colors.warningSubtle, colors.warning, colors.warning)
        StatusPillTone.RECORD -> Triple(colors.recordSubtle, colors.record, colors.record)
    }

    val dotAlpha = if (pulse) {
        val transition = rememberInfiniteTransition(label = "pillPulse")
        val anim by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pillPulseAlpha"
        )
        anim
    } else {
        1f
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(GhostRadii.Pill),
        color = bg,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.28f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = GhostSpacing.Md, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor.copy(alpha = dotAlpha))
            )
            Spacer(Modifier.width(GhostSpacing.Sm))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.merge(TabularNumberStyle),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Standardized confirmation dialog for destructive or high-impact user actions.
 */
@Composable
fun GhostConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    cancelLabel: String = "Cancel",
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = GhostTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceDefault,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(cancelLabel)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(GhostRadii.Control),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = colors.record,
                        contentColor = Color.White
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(confirmLabel)
            }
        }
    )
}

/**
 * Consistent empty state block with icon, title, subtitle, and optional CTA.
 * Scrollable so large font scales or short landscape viewports never clip the CTA.
 */
@Composable
fun GhostEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = GhostTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GhostSpacing.Sm),
            modifier = Modifier.padding(GhostSpacing.Lg)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = colors.textSecondary
                )
            }
            Spacer(Modifier.height(GhostSpacing.Xs))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(GhostSpacing.Sm))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(GhostRadii.Control),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

/**
 * Consistent error state with explicit Retry affordance.
 */
@Composable
fun GhostErrorState(
    title: String,
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    GhostEmptyState(
        icon = Icons.Outlined.ErrorOutline,
        title = title,
        subtitle = message,
        actionLabel = "Retry",
        onAction = onRetry,
        modifier = modifier
    )
}

/**
 * Subtle shimmer skeleton grid shown while MediaStore gallery queries execute.
 */
@Composable
fun GhostSkeletonGrid(
    modifier: Modifier = Modifier,
    count: Int = 6
) {
    val colors = GhostTheme.colors
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        contentPadding = PaddingValues(bottom = GhostSpacing.Base),
        verticalArrangement = Arrangement.spacedBy(GhostSpacing.Md),
        horizontalArrangement = Arrangement.spacedBy(GhostSpacing.Md),
        userScrollEnabled = false,
        modifier = modifier.fillMaxSize()
    ) {
        items(count) {
            Surface(
                shape = RoundedCornerShape(GhostRadii.Card),
                color = colors.surfaceDefault,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.85f)
                            .background(colors.surfaceElevated.copy(alpha = alpha))
                    )
                    Column(
                        modifier = Modifier.padding(GhostSpacing.Md),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.35f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceElevated.copy(alpha = alpha))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceElevated.copy(alpha = alpha * 0.8f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Standardized preference toggle row with 48dp+ touch comfort and merged accessibility semantics.
 */
@Composable
fun GhostToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = GhostTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(GhostRadii.Control))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = GhostSpacing.Md)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
