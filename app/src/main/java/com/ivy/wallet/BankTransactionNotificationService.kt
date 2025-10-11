package com.ivy.wallet

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ivy.base.legacy.BankSmsParser

object BankTransactionNotificationService {
    private const val TAG = "IvyWallet_BankNotification"
    private const val CHANNEL_ID = "BANK_TRANSACTION_CHANNEL"
    private const val NOTIFICATION_ID_BASE = 3000
    
    /**
     * Create notification channel for bank transactions
     */
    fun createNotificationChannel(context: Context) {
        val name = "Bank Transactions"
        val descriptionText = "Notifications for detected bank transactions"
        val importance = NotificationManager.IMPORTANCE_HIGH
        val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
            description = descriptionText
            enableVibration(true)
            setShowBadge(true)
        }
        
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
        
        Log.d(TAG, "✅ Bank transaction notification channel created")
    }
    
    /**
     * Show notification for detected bank transaction
     */
    fun showTransactionNotification(
        context: Context,
        transaction: BankSmsParser.BankTransaction
    ) {
        Log.d(TAG, "=== Showing Bank Transaction Notification ===")
        Log.d(TAG, "Bank: ${transaction.bankName}")
        Log.d(TAG, "Amount: ${transaction.amount} ${transaction.currency}")
        Log.d(TAG, "Type: ${transaction.transactionType}")
        
        if (!hasNotificationPermission(context)) {
            Log.w(TAG, "❌ Notification permission not granted")
            return
        }
        
        // Create intent to open add expense screen with pre-filled data
        val intent = Intent(context, RootActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("open_add_expense", true)
            putExtra("bank_transaction_amount", transaction.amount)
            putExtra("bank_transaction_description", createTransactionDescription(transaction))
            putExtra("bank_transaction_bank", transaction.bankName)
            putExtra("bank_transaction_merchant", transaction.merchant)
        }
        
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_BASE + transaction.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        // Create notification
        val title = "💰 ${transaction.bankName} Transaction Detected"
        val text = "${getTransactionTypeEmoji(transaction.transactionType)} ${transaction.amount} ${transaction.currency}" +
                (transaction.merchant?.let { " at $it" } ?: "")
        
        val bigText = buildString {
            append("Bank: ${transaction.bankName}\n")
            append("Amount: ${transaction.amount} ${transaction.currency}\n")
            append("Type: ${transaction.transactionType.name}\n")
            transaction.merchant?.let { append("Merchant: $it\n") }
            transaction.accountNumber?.let { append("Account: *$it\n") }
            transaction.balance?.let { append("Balance: $it ${transaction.currency}\n") }
            append("\nTap to add to Ivy Wallet")
        }
        
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.ivy.ui.R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        
        // Add action buttons for future phases
        addNotificationActions(builder, context, transaction)
        
        try {
            with(NotificationManagerCompat.from(context)) {
                if (ActivityCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED ||
                    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU
                ) {
                    notify(NOTIFICATION_ID_BASE + transaction.hashCode(), builder.build())
                    Log.d(TAG, "✅ Bank transaction notification sent successfully")
                }
            }
            Log.d(TAG, "✅ Bank transaction notification sent successfully")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to send notification", e)
        }
    }
    
    private fun addNotificationActions(
        builder: NotificationCompat.Builder,
        context: Context,
        transaction: BankSmsParser.BankTransaction
    ) {
        // Action 1: Quick Add (for future implementation)
        val quickAddIntent = Intent(context, RootActivity::class.java).apply {
            putExtra("quick_add_transaction", true)
            putExtra("bank_transaction_amount", transaction.amount)
            putExtra("bank_transaction_description", createTransactionDescription(transaction))
        }
        val quickAddPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_BASE + transaction.hashCode() + 1,
            quickAddIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        builder.addAction(
            com.ivy.ui.R.drawable.ic_notification,
            "Quick Add",
            quickAddPendingIntent
        )
        
        // Action 2: Dismiss
        val dismissIntent = Intent(context, BankTransactionNotificationReceiver::class.java).apply {
            action = "DISMISS_TRANSACTION"
            putExtra("notification_id", NOTIFICATION_ID_BASE + transaction.hashCode())
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID_BASE + transaction.hashCode() + 2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        builder.addAction(
            com.ivy.ui.R.drawable.ic_delete,
            "Dismiss",
            dismissPendingIntent
        )
    }
    
    private fun createTransactionDescription(transaction: BankSmsParser.BankTransaction): String {
        return buildString {
            append("${transaction.bankName} ")
            append(transaction.transactionType.name.lowercase().replaceFirstChar { it.uppercase() })
            transaction.merchant?.let { append(" at $it") }
            transaction.accountNumber?.let { append(" (*$it)") }
        }
    }
    
    private fun getTransactionTypeEmoji(type: BankSmsParser.TransactionType): String {
        return when (type) {
            BankSmsParser.TransactionType.DEBIT -> "💸"
            BankSmsParser.TransactionType.CREDIT -> "💰"
            BankSmsParser.TransactionType.TRANSFER -> "🔄"
            BankSmsParser.TransactionType.UNKNOWN -> "💳"
        }
    }
    
    private fun hasNotificationPermission(context: Context): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.areNotificationsEnabled()
        }
    }
}