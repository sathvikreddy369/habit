package com.habit1.app.domain.mapper

import com.habit1.app.data.local.db.entity.CategoryEntity
import com.habit1.app.data.local.db.entity.DailyGoalEntity
import com.habit1.app.data.local.db.entity.DailyGoalWithSubtasks
import com.habit1.app.data.local.db.entity.DailyReviewEntity
import com.habit1.app.data.local.db.entity.GoalSubtaskEntity
import com.habit1.app.data.local.db.entity.HabitEntity
import com.habit1.app.data.local.db.entity.HabitPauseEntity
import com.habit1.app.data.local.db.entity.HabitRecordEntity
import com.habit1.app.data.local.db.entity.HabitScheduleEntity
import com.habit1.app.domain.model.Category
import com.habit1.app.domain.model.DailyGoal
import com.habit1.app.domain.model.DailyReview
import com.habit1.app.domain.model.GoalSubtask
import com.habit1.app.domain.model.Habit
import com.habit1.app.domain.model.HabitPause
import com.habit1.app.domain.model.HabitRecord
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.domain.model.HabitScheduleVersion
import com.habit1.app.domain.model.MeasurementType
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object EntityMappers {

    fun HabitEntity.toDomain(zoneId: ZoneId = ZoneId.systemDefault()): Habit {
        val measurement = when (measurementType) {
            MeasurementType.Count.TYPE_NAME -> MeasurementType.Count(
                target = targetValue.toInt().coerceAtLeast(1),
                unit = unit
            )
            MeasurementType.Duration.TYPE_NAME -> MeasurementType.Duration(
                targetMinutes = targetValue.toInt().coerceAtLeast(1)
            )
            MeasurementType.Quantity.TYPE_NAME -> MeasurementType.Quantity(
                target = targetValue.coerceAtLeast(0.001),
                unit = unit ?: ""
            )
            else -> MeasurementType.BooleanChoice
        }

        val createdInstant = Instant.ofEpochMilli(createdAt)
        val resolvedStartDate = if (startDate.isNotBlank()) {
            try {
                LocalDate.parse(startDate)
            } catch (_: Exception) {
                createdInstant.atZone(zoneId).toLocalDate()
            }
        } else {
            createdInstant.atZone(zoneId).toLocalDate()
        }

        val schedule = ScheduleConfigSerializer.deserialize(
            scheduleType = scheduleType,
            scheduleConfig = scheduleConfig,
            fallbackAnchorDate = resolvedStartDate
        )

        val reminder = reminderTime?.let {
            try {
                LocalTime.parse(it)
            } catch (_: Exception) {
                null
            }
        }

        return Habit(
            id = id,
            name = name,
            description = description,
            measurement = measurement,
            schedule = schedule,
            reminderTime = reminder,
            displayOrder = displayOrder,
            isPaused = isPaused,
            isArchived = isArchived,
            colorHex = colorHex,
            startDate = resolvedStartDate,
            categoryId = categoryId,
            isCurrentlyPaused = isCurrentlyPaused,
            archivedAt = archivedAt?.let { Instant.ofEpochMilli(it) },
            routineSlot = com.habit1.app.domain.model.RoutineSlot.fromString(routineSlot),
            stackCue = stackCue,
            createdAt = createdInstant,
            updatedAt = Instant.ofEpochMilli(updatedAt)
        )
    }

    fun Habit.toEntity(): HabitEntity {
        val (schedType, schedConfig) = ScheduleConfigSerializer.serialize(schedule)
        val (targetVal, unitVal) = when (val m = measurement) {
            is MeasurementType.BooleanChoice -> Pair(1.0, null)
            is MeasurementType.Count -> Pair(m.target.toDouble(), m.unit)
            is MeasurementType.Duration -> Pair(m.targetMinutes.toDouble(), "min")
            is MeasurementType.Quantity -> Pair(m.target, m.unit)
        }

        return HabitEntity(
            id = id,
            name = name,
            description = description,
            measurementType = measurement.typeName,
            targetValue = targetVal,
            unit = unitVal,
            scheduleType = schedType,
            scheduleConfig = schedConfig,
            reminderTime = reminderTime?.toString(),
            displayOrder = displayOrder,
            isPaused = isPaused,
            isArchived = isArchived,
            colorHex = colorHex,
            startDate = startDate.toString(),
            categoryId = categoryId,
            isCurrentlyPaused = isCurrentlyPaused,
            archivedAt = archivedAt?.toEpochMilli(),
            routineSlot = routineSlot.name,
            stackCue = stackCue,
            createdAt = createdAt.toEpochMilli(),
            updatedAt = updatedAt.toEpochMilli()
        )
    }

    fun HabitRecordEntity.toDomain(): HabitRecord {
        val domainStatus = HabitRecordStatus.fromString(status)
        return HabitRecord(
            id = id,
            habitId = habitId,
            date = LocalDate.parse(date),
            actualValue = actualValue,
            targetValue = targetValue,
            measurementType = measurementType,
            unit = unit,
            status = domainStatus,
            notes = notes,
            recordedAt = Instant.ofEpochMilli(recordedAt),
            syncSource = syncSource,
            lastSyncedAt = lastSyncedAt?.let { Instant.ofEpochMilli(it) }
        )
    }

    fun HabitRecord.toEntity(): HabitRecordEntity {
        return HabitRecordEntity(
            id = id,
            habitId = habitId,
            date = date.toString(),
            actualValue = actualValue,
            targetValue = targetValue,
            measurementType = measurementType,
            unit = unit,
            status = status.name,
            isCompleted = (status == HabitRecordStatus.DONE),
            notes = notes,
            recordedAt = recordedAt.toEpochMilli(),
            syncSource = syncSource,
            lastSyncedAt = lastSyncedAt?.toEpochMilli()
        )
    }

    fun CategoryEntity.toDomain(): Category {
        return Category(
            id = id,
            name = name,
            colorHex = colorHex,
            icon = icon,
            displayOrder = displayOrder,
            createdAt = Instant.ofEpochMilli(createdAt)
        )
    }

    fun Category.toEntity(): CategoryEntity {
        return CategoryEntity(
            id = id,
            name = name,
            colorHex = colorHex,
            icon = icon,
            displayOrder = displayOrder,
            createdAt = createdAt.toEpochMilli()
        )
    }

    fun HabitPauseEntity.toDomain(): HabitPause {
        return HabitPause(
            id = id,
            habitId = habitId,
            startDate = LocalDate.parse(startDate),
            endDate = endDate?.let { LocalDate.parse(it) },
            reason = reason
        )
    }

    fun HabitPause.toEntity(): HabitPauseEntity {
        return HabitPauseEntity(
            id = id,
            habitId = habitId,
            startDate = startDate.toString(),
            endDate = endDate?.toString(),
            reason = reason
        )
    }

    fun HabitScheduleEntity.toDomain(): HabitScheduleVersion {
        val schedule = ScheduleConfigSerializer.deserialize(
            scheduleType = scheduleType,
            scheduleConfig = scheduleConfig,
            fallbackAnchorDate = LocalDate.parse(effectiveFrom)
        )
        return HabitScheduleVersion(
            id = id,
            habitId = habitId,
            schedule = schedule,
            effectiveFrom = LocalDate.parse(effectiveFrom),
            effectiveTo = effectiveTo?.let { LocalDate.parse(it) }
        )
    }

    fun HabitScheduleVersion.toEntity(): HabitScheduleEntity {
        val (schedType, schedConfig) = ScheduleConfigSerializer.serialize(schedule)
        return HabitScheduleEntity(
            id = id,
            habitId = habitId,
            scheduleType = schedType,
            scheduleConfig = schedConfig,
            effectiveFrom = effectiveFrom.toString(),
            effectiveTo = effectiveTo?.toString()
        )
    }

    fun GoalSubtaskEntity.toDomain(): GoalSubtask {
        return GoalSubtask(
            id = id,
            goalId = goalId,
            title = title,
            isCompleted = isCompleted,
            displayOrder = displayOrder,
            createdAt = Instant.ofEpochMilli(createdAt)
        )
    }

    fun GoalSubtask.toEntity(): GoalSubtaskEntity {
        return GoalSubtaskEntity(
            id = id,
            goalId = goalId,
            title = title,
            isCompleted = isCompleted,
            displayOrder = displayOrder,
            createdAt = createdAt.toEpochMilli()
        )
    }

    fun DailyGoalWithSubtasks.toDomain(): DailyGoal {
        return DailyGoal(
            id = goal.id,
            title = goal.title,
            targetDate = LocalDate.parse(goal.targetDate),
            isCompleted = goal.isCompleted,
            displayOrder = goal.displayOrder,
            subtasks = subtasks.sortedWith(compareBy({ it.displayOrder }, { it.createdAt })).map { it.toDomain() },
            notes = goal.notes,
            reminderTime = goal.reminderTime?.let {
                try {
                    com.habit1.app.core.util.DateTimeUtils.parseTime(it)
                } catch (e: Exception) {
                    null
                }
            },
            createdAt = Instant.ofEpochMilli(goal.createdAt),
            updatedAt = Instant.ofEpochMilli(goal.updatedAt)
        )
    }

    fun DailyGoal.toEntity(): DailyGoalEntity {
        return DailyGoalEntity(
            id = id,
            title = title,
            targetDate = targetDate.toString(),
            isCompleted = isCompleted,
            displayOrder = displayOrder,
            notes = notes,
            reminderTime = reminderTime?.let { com.habit1.app.core.util.DateTimeUtils.formatTime(it) },
            createdAt = createdAt.toEpochMilli(),
            updatedAt = updatedAt.toEpochMilli()
        )
    }

    fun DailyReviewEntity.toDomain(): DailyReview {
        return DailyReview(
            date = LocalDate.parse(date),
            notes = notes,
            mood = mood,
            createdAt = Instant.ofEpochMilli(createdAt),
            updatedAt = Instant.ofEpochMilli(updatedAt)
        )
    }

    fun DailyReview.toEntity(): DailyReviewEntity {
        return DailyReviewEntity(
            date = date.toString(),
            notes = notes,
            mood = mood,
            createdAt = createdAt.toEpochMilli(),
            updatedAt = updatedAt.toEpochMilli()
        )
    }

    fun com.habit1.app.data.local.db.entity.DailyGoalHistoryAggregateEntity.toDomain(): com.habit1.app.domain.model.DailyGoalHistoryAggregate {
        return com.habit1.app.domain.model.DailyGoalHistoryAggregate(
            date = date,
            completedCount = completedCount,
            totalCount = totalCount
        )
    }

    fun com.habit1.app.domain.model.DailyGoalHistoryAggregate.toEntity(): com.habit1.app.data.local.db.entity.DailyGoalHistoryAggregateEntity {
        return com.habit1.app.data.local.db.entity.DailyGoalHistoryAggregateEntity(
            date = date,
            completedCount = completedCount,
            totalCount = totalCount
        )
    }
}
