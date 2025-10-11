package com.ivy.wallet

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SettingsChangeReceiver : BroadcastReceiver() {
    
    companion object {
        const val ACTION_DAILY_REMINDER_CHANGED = "com.ivy.wallet.DAILY_REMINDER_CHANGED"
        const val ACTION_SMS_MONITORING_CHANGED = "com.ivy.wallet.SMS_MONITORING_CHANGED"
        
        fun sendDailyReminderChanged(context: Context) {
            val intent = Intent(ACTION_DAILY_REMINDER_CHANGED)
            context.sendBroadcast(intent)
        }
        
        fun sendSmsMonitoringChanged(context: Context) {
            val intent = Intent(ACTION_SMS_MONITORING_CHANGED)
            context.sendBroadcast(intent)
        }
    }
    
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        
        when (intent.action) {
            ACTION_DAILY_REMINDER_CHANGED -> {
                // Re-setup daily reminder based on current preferences
                DailyReminder.setupDailyReminder(context)
            }
            ACTION_SMS_MONITORING_CHANGED -> {
                // Handle SMS monitoring changes if needed
                // Currently no action needed as SMS receiver checks preferences on each message
            }
        }
    }
}