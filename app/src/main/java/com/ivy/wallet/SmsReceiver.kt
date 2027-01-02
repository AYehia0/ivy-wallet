package com.ivy.wallet

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsMessage
import android.util.Log
import com.ivy.base.legacy.BankSmsParser
import com.ivy.base.legacy.SharedPrefs

class SmsReceiver : BroadcastReceiver() {

    companion object {
        private const val SMS_NOTIFICATION_CHANNEL = "SMS_BANK_CHANNEL"

        fun createSmsNotificationChannel(context: Context) {
            val name = context.getString(com.ivy.ui.R.string.sms_notification_channel)
            val descriptionText = context.getString(com.ivy.ui.R.string.bank_notification_channel_description)
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(SMS_NOTIFICATION_CHANNEL, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) {
            return
        }

        val sharedPrefs = SharedPrefs(context)
        val isEnabled = isSmsMonitoringEnabled(sharedPrefs)

        if (!isEnabled) {
            return
        }

        if (Telephony.Sms.Intents.SMS_RECEIVED_ACTION == intent.action) {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)

            // Initialize ML Kit and process messages when ready
            BankSmsParser.initialize { success ->
                for (message in messages) {
                    processSmsMessage(context, message)
                }
            }
        } else {
            Log.d("IvyWallet_SmsReceiver", "❌ Not SMS_RECEIVED_ACTION: ${intent.action}")
        }
    }

    private fun processSmsMessage(context: Context, message: SmsMessage) {
        val sender = message.originatingAddress ?: return
        val messageBody = message.messageBody ?: return
        val sharedPrefs = SharedPrefs(context)

        // Use ML Kit async parser for better accuracy
        BankSmsParser.parseWithMLKitAsync(sender, messageBody) { bankTransaction ->
            if (bankTransaction == null) {
                return@parseWithMLKitAsync
            }

            // Check if confidence is high enough (above 70%)
            if (bankTransaction.confidence < 0.7f) {
                return@parseWithMLKitAsync
            }

            // Show notification for detected transaction
            Log.d("IvyWallet_SmsReceiver", "🔔 Showing notification for transaction")
            BankTransactionNotificationService.showTransactionNotification(context, bankTransaction)

            // Future: Check if auto-add is enabled
            if (getSmsAutoAddEnabled(sharedPrefs)) {
                Log.d("IvyWallet_SmsReceiver", "🤖 Auto-add enabled (future feature)")
                // TODO: Implement auto-add functionality
            }
        }
    }

    private fun isSmsMonitoringEnabled(sharedPrefs: SharedPrefs): Boolean {
        return sharedPrefs.getBoolean(SharedPrefs.SMS_MONITORING_ENABLED, false)
    }

    private fun getSmsAutoAddEnabled(sharedPrefs: SharedPrefs): Boolean {
        return sharedPrefs.getBoolean(SharedPrefs.SMS_AUTO_ADD_ENABLED, false)
    }
}
