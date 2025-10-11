package com.ivy.wallet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat

class BankTransactionNotificationReceiver : BroadcastReceiver() {
    
    companion object {
        private const val TAG = "IvyWallet_BankNotificationReceiver"
    }
    
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        
        Log.d(TAG, "=== Bank Transaction Notification Action ===")
        Log.d(TAG, "Action: ${intent.action}")
        
        when (intent.action) {
            "DISMISS_TRANSACTION" -> {
                val notificationId = intent.getIntExtra("notification_id", -1)
                if (notificationId != -1) {
                    NotificationManagerCompat.from(context).cancel(notificationId)
                    Log.d(TAG, "✅ Dismissed notification: $notificationId")
                }
            }
            
            "QUICK_ADD_TRANSACTION" -> {
                // For future implementation - auto-add transaction
                Log.d(TAG, "🚀 Quick add transaction requested (future feature)")
            }
        }
    }
}