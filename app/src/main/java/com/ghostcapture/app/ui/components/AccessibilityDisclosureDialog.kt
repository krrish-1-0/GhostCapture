package com.ghostcapture.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * Prominent standalone in-app disclosure required by Google Play AccessibilityService policy:
 * - Clearly explains why AccessibilityService is requested (single-tap screenshot only).
 * - Affirms zero screen text reading and 100% on-device storage.
 * - Provides explicit Agree / Decline buttons and keeps the app usable if declined.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onAgree: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDecline,
        icon = {
            Icon(
                imageVector = Icons.Outlined.AccessibilityNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Optional Accessibility Service Disclosure",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "GhostCapture uses Android's AccessibilityService API solely to take instant single-tap screenshots when you tap the floating Ghost Trigger, without showing a system popup every time.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "• Does NOT read screen text, passwords, or app content.\n" +
                        "• Does NOT collect, share, or upload any personal data.\n" +
                        "• All captures stay 100% on your device in Pictures/Screenshots.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "This permission is optional. If you decline, GhostCapture remains usable using Android's standard screen-capture confirmation dialog.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        confirmButton = {
            Button(onClick = onAgree) {
                Text("Agree & Open Settings")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDecline) {
                Text("Decline")
            }
        }
    )
}
