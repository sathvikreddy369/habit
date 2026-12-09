package com.habit1.app.domain.reminder

import com.habit1.app.data.local.db.entity.CustomReminderEntity
import java.time.DayOfWeek
import java.time.ZonedDateTime

object CustomReminderScheduleCalculator {

    fun nextTriggerAfter(
        reminder: CustomReminderEntity,
        now: ZonedDateTime
    ): ZonedDateTime? {
        if (!reminder.isEnabled || reminder.daysMask == 0) return null

        return when (reminder.frequencyType) {
            "EVERY_HOUR" -> nextEveryHour(reminder, now)
            "SPECIFIC_HOURS" -> nextSpecificHours(reminder, now)
            else -> nextSpecificTime(reminder, now)
        }
    }

    private fun isDayAllowed(dayOfWeek: DayOfWeek, daysMask: Int): Boolean {
        val bit = 1 shl (dayOfWeek.value - 1) // Mon=1..Sun=7 -> bit 0..6
        return (daysMask and bit) != 0
    }

    private fun nextSpecificTime(reminder: CustomReminderEntity, now: ZonedDateTime): ZonedDateTime? {
        val hour = (reminder.timeMinutes / 60).coerceIn(0, 23)
        val minute = (reminder.timeMinutes % 60).coerceIn(0, 59)

        for (dayOffset in 0..7) {
            val candidateDate = now.toLocalDate().plusDays(dayOffset.toLong())
            if (!isDayAllowed(candidateDate.dayOfWeek, reminder.daysMask)) continue
            val candidate = candidateDate.atTime(hour, minute).atZone(now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    private fun nextSpecificHours(reminder: CustomReminderEntity, now: ZonedDateTime): ZonedDateTime? {
        val hours = reminder.specificHoursCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 0..23 }
            .distinct()
            .sorted()
        if (hours.isEmpty()) return null

        for (dayOffset in 0..7) {
            val candidateDate = now.toLocalDate().plusDays(dayOffset.toLong())
            if (!isDayAllowed(candidateDate.dayOfWeek, reminder.daysMask)) continue
            for (h in hours) {
                val candidate = candidateDate.atTime(h, 0).atZone(now.zone)
                if (candidate.isAfter(now)) return candidate
            }
        }
        return null
    }

    private fun nextEveryHour(reminder: CustomReminderEntity, now: ZonedDateTime): ZonedDateTime? {
        val step = reminder.intervalHours.coerceIn(1, 12)
        val startH = reminder.startHour.coerceIn(0, 23)
        val endH = reminder.endHour.coerceIn(startH, 23)

        val hours = mutableListOf<Int>()
        var h = startH
        while (h <= endH) {
            hours.add(h)
            h += step
        }
        if (hours.isEmpty()) return null

        for (dayOffset in 0..7) {
            val candidateDate = now.toLocalDate().plusDays(dayOffset.toLong())
            if (!isDayAllowed(candidateDate.dayOfWeek, reminder.daysMask)) continue
            for (hr in hours) {
                val candidate = candidateDate.atTime(hr, 0).atZone(now.zone)
                if (candidate.isAfter(now)) return candidate
            }
        }
        return null
    }
}
