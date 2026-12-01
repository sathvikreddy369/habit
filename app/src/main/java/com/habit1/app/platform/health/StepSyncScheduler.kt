package com.habit1.app.platform.health

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.habit1.app.platform.receiver.AlarmReceiver
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class StepSyncCheckpoint(
    val time: LocalTime,
    val requestCode: Int,
    val uriString: String,
    val targetOffsetDays: Long
) {
    EVENING_9PM(LocalTime.of(21, 0), 880900, "habit1://healthsync/2100", 0L),
    NIGHT_1030PM(LocalTime.of(22, 30), 881030, "habit1://healthsync/2230", 0L),
    MIDNIGHT_1205AM(LocalTime.of(0, 5), 880005, "habit1://healthsync/0005", -1L);

    companion object {
        fun fromName(name: String?): StepSyncCheckpoint? {
            return entries.firstOrNull { it.name == name }
        }
    }
}

interface StepSyncScheduler {
    fun scheduleAllCheckpoints(zoneId: ZoneId = ZoneId.systemDefault())
    fun scheduleCheckpoint(checkpoint: StepSyncCheckpoint, zoneId: ZoneId = ZoneId.systemDefault())
    fun cancelAllCheckpoints()
}

/**
 * Battery-conscious AlarmManager scheduler for the 3 daily Health Connect
 * step sync checkpoints (9:00 PM, 10:30 PM, and 12:05 AM previous-day sync).
 * Uses inexact `setAndAllowWhileIdle` alarms — never requests exact-alarm privileges.
 */
class AlarmManagerStepSyncScheduler(
    private val context: Context
) : StepSyncScheduler {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    override fun scheduleAllCheckpoints(zoneId: ZoneId) {
        StepSyncCheckpoint.entries.forEach { checkpoint ->
            scheduleCheckpoint(checkpoint, zoneId)
        }
    }

    override fun scheduleCheckpoint(checkpoint: StepSyncCheckpoint, zoneId: ZoneId) {
        val now = LocalDateTime.now(zoneId)
        val triggerEpochMillis = computeNextTriggerEpochMillis(now, checkpoint.time, zoneId)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_HEALTH_STEP_SYNC
            data = Uri.parse(checkpoint.uriString)
            putExtra(AlarmReceiver.EXTRA_STEP_SYNC_CHECKPOINT, checkpoint.name)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            checkpoint.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerEpochMillis,
            pendingIntent
        )
    }

    override fun cancelAllCheckpoints() {
        StepSyncCheckpoint.entries.forEach { checkpoint ->
            val intent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_HEALTH_STEP_SYNC
                data = Uri.parse(checkpoint.uriString)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                checkpoint.requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    companion object {
        fun computeNextTriggerEpochMillis(
            now: LocalDateTime,
            checkpointTime: LocalTime,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): Long {
            var triggerDateTime = LocalDateTime.of(now.toLocalDate(), checkpointTime)
            if (!triggerDateTime.isAfter(now)) {
                triggerDateTime = triggerDateTime.plusDays(1)
            }
            return triggerDateTime.atZone(zoneId).toInstant().toEpochMilli()
        }
    }
}
