package com.habit1.app.domain.health

import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.entity.HabitEntity
import com.habit1.app.data.local.db.entity.HabitRecordEntity
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.data.repository.HabitRecordRepository
import com.habit1.app.data.repository.HabitRepository
import com.habit1.app.domain.mapper.EntityMappers.toDomain
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.domain.reminder.HabitReminderCoordinator
import com.habit1.app.platform.health.HealthConnectAvailability
import com.habit1.app.platform.health.HealthConnectStepClient
import com.habit1.app.platform.health.StepReadResult
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

sealed interface StepSyncOutcome {
    data class Synced(val steps: Long, val date: LocalDate, val isCompleted: Boolean) : StepSyncOutcome
    data class SkippedManualOverride(val preservedValue: Double, val date: LocalDate) : StepSyncOutcome
    data class NoStepsData(val date: LocalDate) : StepSyncOutcome
    data object SkippedFutureDate : StepSyncOutcome
    data object SkippedPreStartDate : StepSyncOutcome
    data object NoStepsHabit : StepSyncOutcome
    data class Unavailable(val availability: HealthConnectAvailability) : StepSyncOutcome
    data object PermissionDenied : StepSyncOutcome
    data object BackgroundPermissionDenied : StepSyncOutcome
    data class Failed(val message: String) : StepSyncOutcome
}

/**
 * Coordinates reading aggregated daily step counts from Health Connect and
 * safely updating the existing quantitative Steps habit record without
 * overwriting manual edits or creating duplicate/false-missed records.
 */
class StepSyncCoordinator(
    private val habitRepository: HabitRepository,
    private val habitRecordRepository: HabitRecordRepository,
    private val stepClient: HealthConnectStepClient,
    private val userPreferences: UserPreferencesDataStore,
    private val reminderCoordinator: HabitReminderCoordinator? = null
) {

    companion object {
        const val SYNC_SOURCE_HEALTH_CONNECT = "HEALTH_CONNECT"
        const val STATUS_SUCCESS = "SUCCESS"
        const val STATUS_ZERO_STEPS = "ZERO_STEPS"
        const val STATUS_MANUAL_PRESERVED = "MANUAL_PRESERVED"
        const val STATUS_NO_STEPS_HABIT = "NO_STEPS_HABIT"
        const val STATUS_PERMISSION_DENIED = "PERMISSION_DENIED"
        const val STATUS_BACKGROUND_DENIED = "BACKGROUND_DENIED"
        const val STATUS_UNAVAILABLE = "UNAVAILABLE"
        const val STATUS_FAILED = "FAILED"
    }

    suspend fun findStepsHabit(): HabitEntity? {
        val activeHabits = habitRepository.getActiveHabitsList()
            .filter { !it.isArchived && !it.isPaused && !it.isCurrentlyPaused }
            .filter { it.measurementType == "COUNT" || it.measurementType == "QUANTITY" }

        return activeHabits.firstOrNull {
            it.unit?.equals("steps", ignoreCase = true) == true ||
                it.name.equals("Steps", ignoreCase = true)
        } ?: activeHabits.firstOrNull {
            it.unit?.contains("step", ignoreCase = true) == true ||
                it.name.contains("step", ignoreCase = true)
        }
    }

    suspend fun syncDate(
        targetDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMillis: Long = System.currentTimeMillis()
    ): StepSyncOutcome {
        val today = DateTimeUtils.today(zoneId)
        if (targetDate.isAfter(today)) {
            return StepSyncOutcome.SkippedFutureDate
        }

        val dateString = DateTimeUtils.formatDate(targetDate)

        val stepsHabitEntity = findStepsHabit()
        if (stepsHabitEntity == null) {
            userPreferences.updateHealthSyncResult(
                timestamp = nowEpochMillis,
                status = STATUS_NO_STEPS_HABIT,
                steps = null,
                targetDate = dateString
            )
            return StepSyncOutcome.NoStepsHabit
        }

        val habitDomain = stepsHabitEntity.toDomain(zoneId)
        if (stepsHabitEntity.startDate.isNotBlank() && targetDate.isBefore(habitDomain.startDate)) {
            return StepSyncOutcome.SkippedPreStartDate
        }

        return when (val readResult = stepClient.readAggregatedSteps(targetDate, zoneId)) {
            is StepReadResult.Unavailable -> {
                userPreferences.updateHealthSyncResult(
                    timestamp = nowEpochMillis,
                    status = STATUS_UNAVAILABLE,
                    steps = null,
                    targetDate = dateString
                )
                StepSyncOutcome.Unavailable(readResult.availability)
            }

            is StepReadResult.PermissionDenied -> {
                userPreferences.updateHealthSyncResult(
                    timestamp = nowEpochMillis,
                    status = STATUS_PERMISSION_DENIED,
                    steps = null,
                    targetDate = dateString
                )
                StepSyncOutcome.PermissionDenied
            }

            is StepReadResult.BackgroundPermissionDenied -> {
                userPreferences.updateHealthSyncResult(
                    timestamp = nowEpochMillis,
                    status = STATUS_BACKGROUND_DENIED,
                    steps = null,
                    targetDate = dateString
                )
                StepSyncOutcome.BackgroundPermissionDenied
            }

            is StepReadResult.Failure -> {
                userPreferences.updateHealthSyncResult(
                    timestamp = nowEpochMillis,
                    status = STATUS_FAILED,
                    steps = null,
                    targetDate = dateString
                )
                StepSyncOutcome.Failed(readResult.message)
            }

            is StepReadResult.Success -> {
                val steps = readResult.steps
                if (steps <= 0L) {
                    userPreferences.updateHealthSyncResult(
                        timestamp = nowEpochMillis,
                        status = STATUS_ZERO_STEPS,
                        steps = 0L,
                        targetDate = dateString
                    )
                    return StepSyncOutcome.NoStepsData(targetDate)
                }

                val existing = habitRecordRepository.getRecord(stepsHabitEntity.id, dateString)
                val isEmptyZeroPlaceholder = existing != null &&
                    existing.actualValue == 0.0 &&
                    existing.status == HabitRecordStatus.PARTIAL.name &&
                    existing.notes.isNullOrBlank()
                if (existing != null && existing.syncSource != SYNC_SOURCE_HEALTH_CONNECT && !isEmptyZeroPlaceholder) {
                    userPreferences.updateHealthSyncResult(
                        timestamp = nowEpochMillis,
                        status = STATUS_MANUAL_PRESERVED,
                        steps = steps,
                        targetDate = dateString
                    )
                    return StepSyncOutcome.SkippedManualOverride(existing.actualValue, targetDate)
                }

                val targetSnapshot = existing?.targetValue ?: stepsHabitEntity.targetValue
                val measurementTypeSnapshot = existing?.measurementType ?: stepsHabitEntity.measurementType
                val unitSnapshot = existing?.unit ?: stepsHabitEntity.unit
                val actualVal = steps.toDouble()
                val isCompleted = actualVal >= targetSnapshot
                val status = if (isCompleted) {
                    HabitRecordStatus.DONE.name
                } else {
                    HabitRecordStatus.PARTIAL.name
                }

                val recordToSave = HabitRecordEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    habitId = stepsHabitEntity.id,
                    date = dateString,
                    actualValue = actualVal,
                    targetValue = targetSnapshot,
                    measurementType = measurementTypeSnapshot,
                    unit = unitSnapshot,
                    isCompleted = isCompleted,
                    notes = existing?.notes,
                    recordedAt = nowEpochMillis,
                    status = status,
                    syncSource = SYNC_SOURCE_HEALTH_CONNECT,
                    lastSyncedAt = nowEpochMillis
                )

                habitRecordRepository.recordProgress(recordToSave)

                if (targetDate == today && isCompleted) {
                    reminderCoordinator?.onHabitCompletedToday(stepsHabitEntity.id, zoneId)
                }

                // Also sync Sleep & Exercise DURATION habits if matching active habits exist
                syncDurationHabitIfPresent(
                    habitMatcher = { it.measurementType == "DURATION" && it.name.contains("sleep", ignoreCase = true) },
                    readMinutes = { stepClient.readSleepMinutes(targetDate, zoneId) },
                    targetDate = targetDate,
                    today = today,
                    zoneId = zoneId,
                    nowEpochMillis = nowEpochMillis
                )
                syncDurationHabitIfPresent(
                    habitMatcher = {
                        it.measurementType == "DURATION" && (
                            it.name.contains("workout", ignoreCase = true) ||
                                it.name.contains("exercise", ignoreCase = true) ||
                                it.name.contains("gym", ignoreCase = true)
                            )
                    },
                    readMinutes = { stepClient.readExerciseMinutes(targetDate, zoneId) },
                    targetDate = targetDate,
                    today = today,
                    zoneId = zoneId,
                    nowEpochMillis = nowEpochMillis
                )

                userPreferences.updateHealthSyncResult(
                    timestamp = nowEpochMillis,
                    status = STATUS_SUCCESS,
                    steps = steps,
                    targetDate = dateString
                )
                StepSyncOutcome.Synced(steps = steps, date = targetDate, isCompleted = isCompleted)
            }
        }
    }

    suspend fun syncTodayAndYesterday(
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowEpochMillis: Long = System.currentTimeMillis()
    ): StepSyncOutcome {
        val today = DateTimeUtils.today(zoneId)
        val yesterdayOutcome = syncDate(today.minusDays(1), zoneId, nowEpochMillis)
        val todayOutcome = syncDate(today, zoneId, nowEpochMillis)
        return if (todayOutcome is StepSyncOutcome.NoStepsData && yesterdayOutcome is StepSyncOutcome.Synced) {
            yesterdayOutcome
        } else {
            todayOutcome
        }
    }

    private suspend fun syncDurationHabitIfPresent(
        habitMatcher: (HabitEntity) -> Boolean,
        readMinutes: suspend () -> Long?,
        targetDate: LocalDate,
        today: LocalDate,
        zoneId: ZoneId,
        nowEpochMillis: Long
    ) {
        val matchingHabit = habitRepository.getActiveHabitsList()
            .filter { !it.isArchived && !it.isPaused && !it.isCurrentlyPaused }
            .firstOrNull(habitMatcher) ?: return

        val domain = matchingHabit.toDomain(zoneId)
        if (matchingHabit.startDate.isNotBlank() && targetDate.isBefore(domain.startDate)) return

        val minutes = readMinutes() ?: return
        if (minutes <= 0L) return

        val dateString = DateTimeUtils.formatDate(targetDate)
        val existing = habitRecordRepository.getRecord(matchingHabit.id, dateString)
        val isEmptyPlaceholder = existing != null &&
            existing.actualValue == 0.0 &&
            existing.status == HabitRecordStatus.PARTIAL.name &&
            existing.notes.isNullOrBlank()
        if (existing != null && existing.syncSource != SYNC_SOURCE_HEALTH_CONNECT && !isEmptyPlaceholder) {
            return
        }

        val targetSnapshot = existing?.targetValue ?: matchingHabit.targetValue
        val actualVal = minutes.toDouble()
        val isCompleted = actualVal >= targetSnapshot
        val status = if (isCompleted) HabitRecordStatus.DONE.name else HabitRecordStatus.PARTIAL.name

        habitRecordRepository.recordProgress(
            HabitRecordEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                habitId = matchingHabit.id,
                date = dateString,
                actualValue = actualVal,
                targetValue = targetSnapshot,
                measurementType = existing?.measurementType ?: matchingHabit.measurementType,
                unit = existing?.unit ?: matchingHabit.unit,
                isCompleted = isCompleted,
                notes = existing?.notes,
                recordedAt = nowEpochMillis,
                status = status,
                syncSource = SYNC_SOURCE_HEALTH_CONNECT,
                lastSyncedAt = nowEpochMillis
            )
        )

        if (targetDate == today && isCompleted) {
            reminderCoordinator?.onHabitCompletedToday(matchingHabit.id, zoneId)
        }
    }
}
