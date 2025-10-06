package com.ivy.wallet

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ivy.base.legacy.SharedPrefs
import java.util.*

class DailyReminder : BroadcastReceiver() {

    companion object {
        private const val CHANNEL_ID = "DAILY_REMINDER_CHANNEL"
        private const val MORNING_ALARM_ID = 1001
        private const val EVENING_ALARM_ID = 1002
        private const val MORNING_HOUR = 9 // 9 AM
        private const val EVENING_HOUR = 20 // 8 PM

        fun createNotificationChannel(context: Context) {
            val name = context.getString(com.ivy.ui.R.string.notification_1)
            val descriptionText = context.getString(com.ivy.ui.R.string.notification_2)

            val importance = NotificationManager.IMPORTANCE_HIGH
            val ch = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(ch)
        }

        fun setupDailyReminder(context: Context) {
            val sharedPrefs = SharedPrefs(context)
            
            // Check if daily reminder is enabled
            if (!sharedPrefs.getBoolean(SharedPrefs.GET_DIALY_REMINDER, false)) {
                cancelDailyReminder(context)
                return
            }

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            
            // Setup morning reminder (9 AM)
            setupAlarm(context, alarmManager, MORNING_HOUR, MORNING_ALARM_ID)
            
            // Setup evening reminder (8 PM)
            setupAlarm(context, alarmManager, EVENING_HOUR, EVENING_ALARM_ID)
        }

        private fun setupAlarm(context: Context, alarmManager: AlarmManager, hour: Int, alarmId: Int) {
            val intent = Intent(context, DailyReminder::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context, 
                alarmId, 
                intent, 
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val calendar = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                
                // If the time has already passed today, schedule for tomorrow
                if (timeInMillis <= System.currentTimeMillis()) {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
            }

            alarmManager.setRepeating(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
        }

        fun cancelDailyReminder(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            
            // Cancel morning alarm
            val morningIntent = Intent(context, DailyReminder::class.java)
            val morningPendingIntent = PendingIntent.getBroadcast(
                context, 
                MORNING_ALARM_ID, 
                morningIntent, 
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(morningPendingIntent)
            
            // Cancel evening alarm
            val eveningIntent = Intent(context, DailyReminder::class.java)
            val eveningPendingIntent = PendingIntent.getBroadcast(
                context, 
                EVENING_ALARM_ID, 
                eveningIntent, 
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(eveningPendingIntent)
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context != null) {
            val sharedPrefs = SharedPrefs(context)
            // Check preferences before sending notification
            if (isDailyReminderEnabled(sharedPrefs) && isNotificationEnabled(sharedPrefs)) {
                sendNotification(context)
            }
        }
    }

    private fun sendNotification(context: Context) {
        // Create intent to open add expense screen when notification is clicked
        val intent = Intent(context, RootActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("open_add_expense", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            context, 
            0, 
            intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.ivy.ui.R.drawable.ic_notification)
            .setContentTitle(context.getString(com.ivy.ui.R.string.notification_1))
            .setContentText(context.getString(com.ivy.ui.R.string.notification_2))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(context)) {
            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            notify(System.currentTimeMillis().toInt(), builder.build())
        }
    }

    private fun isNotificationEnabled(sharedPrefs: SharedPrefs): Boolean {
        return sharedPrefs.getBoolean(SharedPrefs.SHOW_NOTIFICATIONS, false)
    }

    private fun isDailyReminderEnabled(sharedPrefs: SharedPrefs): Boolean {
        return sharedPrefs.getBoolean(SharedPrefs.GET_DIALY_REMINDER, false)
    }
}
