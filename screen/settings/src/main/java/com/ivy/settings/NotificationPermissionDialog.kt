package com.ivy.settings

import androidx.compose.material3.*
import androidx.compose.runtime.Composable

@Composable
fun NotificationPermissionDialog(
    showDialog: Boolean,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    if (showDialog) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text("Enable Notifications")
            },
            text = {
                Text(
                    "To receive notifications from Ivy Wallet, please enable notifications for this app in your device settings."
                )
            },
            confirmButton = {
                TextButton(onClick = onOpenSettings) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        )
    }
}