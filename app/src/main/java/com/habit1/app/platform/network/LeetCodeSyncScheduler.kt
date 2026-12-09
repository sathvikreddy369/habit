package com.habit1.app.platform.network

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.habit1.app.platform.receiver.AlarmReceiver
import java.time.ZoneId
import java.time.ZonedDateTime

class LeetCodeSyncScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleDaily9Pm(zoneId: ZoneId = ZoneId.systemDefault()) {
        val now = ZonedDateTime.now(zoneId)
        var target = now.toLocalDate().atTime(21, 0).atZone(zoneId)
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_LEETCODE_SYNC
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            target.toInstant().toEpochMilli(),
            pendingIntent
        )
    }

    fun cancel() {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_LEETCODE_SYNC
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    companion object {
        private const val REQUEST_CODE = 72_001
    }
}
