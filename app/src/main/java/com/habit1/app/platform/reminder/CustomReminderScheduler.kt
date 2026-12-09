package com.habit1.app.platform.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.habit1.app.data.local.db.entity.CustomReminderEntity
import com.habit1.app.domain.reminder.CustomReminderScheduleCalculator
import com.habit1.app.platform.receiver.AlarmReceiver
import java.time.ZoneId
import java.time.ZonedDateTime

class CustomReminderScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun schedule(reminder: CustomReminderEntity, zoneId: ZoneId = ZoneId.systemDefault()) {
        if (!reminder.isEnabled) {
            cancel(reminder.id)
            return
        }
        val nextTrigger = CustomReminderScheduleCalculator.nextTriggerAfter(
            reminder = reminder,
            now = ZonedDateTime.now(zoneId)
        ) ?: run {
            cancel(reminder.id)
            return
        }

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_CUSTOM_REMINDER
            putExtra(AlarmReceiver.EXTRA_CUSTOM_REMINDER_ID, reminder.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminder.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            nextTrigger.toInstant().toEpochMilli(),
            pendingIntent
        )
    }

    fun cancel(reminderId: String) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_CUSTOM_REMINDER
            putExtra(AlarmReceiver.EXTRA_CUSTOM_REMINDER_ID, reminderId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun requestCodeFor(id: String): Int {
        return 71_000 + (id.hashCode() and 0x7FFF)
    }
}
