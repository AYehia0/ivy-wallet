package com.ivy.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * A complete notification permission manager that handles both checking and requesting permissions
 */
@Composable
fun rememberNotificationPermissionManager(
    onPermissionResult: (Boolean) -> Unit = {}
): NotificationPermissionManager {
    val context = LocalContext.current
    
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        onPermissionResult(isGranted)
    }
    
    return remember {
        NotificationPermissionManager(
            context = context,
            requestPermission = { 
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        )
    }
}

class NotificationPermissionManager(
    private val context: Context,
    private val requestPermission: () -> Unit
) {
    
    /**
     * Check if notification permission is granted
     */
    fun hasPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.areNotificationsEnabled()
        }
    }
    
    /**
     * Request notification permission (Android 13+) or return false for older versions
     */
    fun requestPermissionIfNeeded(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (!hasPermission()) {
                requestPermission()
                true // Permission request launched
            } else {
                false // Permission already granted
            }
        } else {
            false // Older Android - handle via settings dialog
        }
    }
    
    /**
     * Check if this is Android 13+ where we can request permission directly
     */
    fun canRequestPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }
}