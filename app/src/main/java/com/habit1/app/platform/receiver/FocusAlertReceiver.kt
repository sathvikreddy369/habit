package com.habit1.app.platform.receiver

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.media.RingtoneManager
import android.media.AudioAttributes
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.habit1.app.R
import com.habit1.app.ui.MainActivity

class FocusAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val deadline = intent.getLongExtra("deadline", -1)
        deliver(context, deadline)
    }

    companion object {
        fun deliver(context: Context, deadline: Long) {
            val prefs = context.getSharedPreferences("focus", Context.MODE_PRIVATE)
            if (deadline <= 0 || !prefs.getBoolean("alerts", false) || prefs.getLong("deadline", 0) != deadline ||
                SystemClock.elapsedRealtime() < deadline
            ) return

            val manager = context.getSystemService(NotificationManager::class.java)
            val vibrate = prefs.getBoolean("vibrate", true)
            val channelId = if (vibrate) "focus_vibration" else "focus_sound"
            val channel = NotificationChannel(
                channelId,
                if (vibrate) "Focus timer · Vibration" else "Focus timer · Sound",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(vibrate)
                if (vibrate) {
                    setSound(null, null)
                    vibrationPattern = longArrayOf(0, 350, 180, 350)
                } else {
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
                    )
                }
            }
            manager.createNotificationChannel(channel)
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            val open = PendingIntent.getActivity(
                context, ID, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(if (prefs.getBoolean("break", false)) "Break complete" else "Focus complete")
                .setContentText("Tap to open Habit1")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            manager.notify(ID, notification)
            prefs.edit().putLong("deadline", 0L).apply()
            context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, 0L))
        }

        private const val ID = 73001

        private fun pendingIntent(context: Context, deadline: Long): PendingIntent {
            val intent = Intent(context, FocusAlertReceiver::class.java).putExtra("deadline", deadline)
            return PendingIntent.getBroadcast(
                context, ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        fun schedule(context: Context, deadline: Long?) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            val pending = pendingIntent(context, deadline ?: 0L)
            alarms.cancel(pending)
            context.getSystemService(NotificationManager::class.java).cancel(ID)
            if (deadline == null) return
            if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
                try {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, pending)
                    return
                } catch (_: SecurityException) {
                    // Exact alarm access can change while scheduling.
                }
            }
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, pending)
        }
    }
}
