package com.habit1.app.domain.reminder

import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.entity.RevisionItemEntity
import java.time.LocalDate

object RevisionScheduleCalculator {

    /**
     * Marks a reminder/revision item as done for today:
     * - One-time reminder: marks [RevisionItemEntity.isCompleted] = true.
     * - Spaced-repetition item: advances stage 0 -> +7d (stage 1), stage 1 -> +21d (stage 2), stage 2+ -> Mastered/Completed (stage 3).
     */
    fun completeOrAdvance(
        item: RevisionItemEntity,
        today: LocalDate,
        nowMillis: Long = System.currentTimeMillis()
    ): RevisionItemEntity {
        if (!item.isSpacedRepetition) {
            return item.copy(
                isCompleted = true,
                completedAt = nowMillis
            )
        }
        return when (item.stage) {
            0 -> item.copy(
                stage = 1,
                dueDate = DateTimeUtils.formatDate(today.plusDays(7))
            )
            1 -> item.copy(
                stage = 2,
                dueDate = DateTimeUtils.formatDate(today.plusDays(21))
            )
            else -> item.copy(
                stage = 3,
                isCompleted = true,
                completedAt = nowMillis
            )
        }
    }

    fun snoozeOneDay(item: RevisionItemEntity, today: LocalDate): RevisionItemEntity {
        val currentDue = runCatching { DateTimeUtils.parseDate(item.dueDate) }.getOrDefault(today)
        val base = if (currentDue.isBefore(today)) today else currentDue
        return item.copy(dueDate = DateTimeUtils.formatDate(base.plusDays(1)))
    }

    fun stageLabel(item: RevisionItemEntity): String {
        if (!item.isSpacedRepetition) return item.dueDate
        return when (item.stage) {
            0 -> "3D"
            1 -> "7D"
            2 -> "21D"
            else -> "DONE"
        }
    }
}
