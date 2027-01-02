package com.ivy.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * A complete SMS permission manager that handles both checking and requesting permissions
 */
@Composable
fun rememberSmsPermissionManager(
    onPermissionResult: (Boolean) -> Unit = {}
): SmsPermissionManager {
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        onPermissionResult(allGranted)
    }

    return remember {
        SmsPermissionManager(
            context = context,
            requestPermissions = {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_SMS,
                        Manifest.permission.RECEIVE_SMS
                    )
                )
            }
        )
    }
}

class SmsPermissionManager(
    private val context: Context,
    private val requestPermissions: () -> Unit
) {

    /**
     * Check if SMS permissions are granted
     */
    fun hasPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECEIVE_SMS
            ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Request SMS permissions
     */
    fun requestPermissionsIfNeeded(): Boolean {
        return if (!hasPermissions()) {
            requestPermissions()
            true // Permission request launched
        } else {
            false // Permissions already granted
        }
    }

    /**
     * Get required SMS permissions
     */
    fun getRequiredPermissions(): Array<String> {
        return arrayOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS
        )
    }
}
