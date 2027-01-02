package com.ghostcapture.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ghostcapture.app.ui.theme.GhostRadii
import com.ghostcapture.app.ui.theme.GhostTheme

/**
 * Prominent standalone in-app disclosure required by Google Play AccessibilityService policy:
 * - Clearly explains why AccessibilityService is requested (single-tap screenshot only).
 * - Affirms zero screen text reading and 100% on-device storage.
 * - Provides explicit Agree / Decline buttons and accurately describes behavior if declined.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onAgree: () -> Unit,
    onDecline: () -> Unit
) {
    val colors = GhostTheme.colors
    AlertDialog(
        onDismissRequest = onDecline,
        containerColor = colors.surfaceDefault,
        icon = {
            Icon(
                imageVector = Icons.Outlined.AccessibilityNew,
                contentDescription = null,
                tint = colors.accent
            )
        },
        title = {
            Text(
                text = "Optional Accessibility Service Disclosure",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "GhostCapture uses Android's AccessibilityService API solely to take instant single-tap screenshots when you tap the floating Ghost Trigger, without showing a system popup every time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "• Does NOT read screen text, passwords, or app content.\n" +
                        "• Does NOT collect, share, or upload any personal data.\n" +
                        "• All captures stay 100% on your device in Pictures/Screenshots.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Text(
                    text = "This permission is optional. If you decline, single-tap screenshots will remain disabled, while double-tap screen recording continues to work via Android's standard screen-capture confirmation dialog.",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onAgree,
                shape = RoundedCornerShape(GhostRadii.Control),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Agree & Open Settings")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDecline,
                shape = RoundedCornerShape(GhostRadii.Control),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Decline")
            }
        }
    )
}
