package com.habit1.app.domain.health

import androidx.test.core.app.ApplicationProvider
import com.habit1.app.HabitApplication
import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.AppDatabase
import com.habit1.app.data.local.db.entity.HabitEntity
import com.habit1.app.data.local.db.entity.HabitRecordEntity
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.data.repository.HabitRecordRepositoryImpl
import com.habit1.app.data.repository.HabitRepositoryImpl
import com.habit1.app.domain.mapper.EntityMappers.toDomain
import com.habit1.app.domain.model.AnalyticsRange
import com.habit1.app.domain.model.CalendarDayStatus
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.domain.usecase.CalculateStreaksUseCase
import com.habit1.app.domain.usecase.ComputeHabitAnalyticsUseCase
import com.habit1.app.domain.usecase.RecordHabitProgressUseCase
import com.habit1.app.platform.health.HealthConnectAvailability
import com.habit1.app.platform.health.HealthConnectStepClient
import com.habit1.app.platform.health.StepReadResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(application = HabitApplication::class, sdk = [34])
class StepSyncCoordinatorTest {

    private lateinit var db: AppDatabase
    private lateinit var habitRepo: HabitRepositoryImpl
    private lateinit var recordRepo: HabitRecordRepositoryImpl
    private lateinit var prefs: UserPreferencesDataStore
    private lateinit var fakeClient: FakeHealthConnectStepClient
    private lateinit var coordinator: StepSyncCoordinator
    private lateinit var recordUseCase: RecordHabitProgressUseCase

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = DateTimeUtils.today(zone)
    private val yesterday = today.minusDays(1)
    private val createdMillis = 1704067200000L // 2024-01-01

    @Before
    fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<HabitApplication>()
        db = AppDatabase.buildInMemoryDatabase(context)
        habitRepo = HabitRepositoryImpl(db.habitDao(), Dispatchers.Unconfined)
        recordRepo = HabitRecordRepositoryImpl(db.habitRecordDao(), Dispatchers.Unconfined)
        prefs = UserPreferencesDataStore(context)
        prefs.clear()
        fakeClient = FakeHealthConnectStepClient()
        coordinator = StepSyncCoordinator(
            habitRepository = habitRepo,
            habitRecordRepository = recordRepo,
            stepClient = fakeClient,
            userPreferences = prefs
        )
        recordUseCase = RecordHabitProgressUseCase(habitRepo, recordRepo)
    }

    @After
    fun tearDown() = runBlocking {
        prefs.clear()
        db.close()
    }

    private suspend fun insertStepsHabit(
        id: String = "habit_steps",
        name: String = "Steps",
        target: Double = 8000.0,
        unit: String? = "steps",
        startDate: LocalDate = today.minusDays(30),
        isPaused: Boolean = false,
        isArchived: Boolean = false
    ): HabitEntity {
        val habit = HabitEntity(
            id = id,
            name = name,
            measurementType = "COUNT",
            targetValue = target,
            unit = unit,
            scheduleType = "DAILY",
            scheduleConfig = "{}",
            displayOrder = 0,
            isPaused = isPaused,
            isCurrentlyPaused = isPaused,
            isArchived = isArchived,
            startDate = DateTimeUtils.formatDate(startDate),
            createdAt = createdMillis,
            updatedAt = createdMillis
        )
        habitRepo.createHabit(habit)
        return habit
    }

    @Test
    fun syncDate_identifiesExistingStepsHabit_andNeverCreatesDuplicateHabit() = runBlocking {
        // Insert an unrelated habit first
        habitRepo.createHabit(
            HabitEntity(
                id = "habit_water",
                name = "Drink Water",
                measurementType = "QUANTITY",
                targetValue = 2.5,
                unit = "L",
                scheduleType = "DAILY",
                scheduleConfig = "{}",
                displayOrder = 0,
                isPaused = false,
                isArchived = false,
                startDate = DateTimeUtils.formatDate(today.minusDays(10)),
                createdAt = createdMillis,
                updatedAt = createdMillis
            )
        )
        insertStepsHabit(id = "habit_steps_main", name = "Daily Steps", target = 10000.0, unit = "steps")
        fakeClient.stepsByDate[today] = StepReadResult.Success(6400L)

        val outcome = coordinator.syncDate(today, zone, nowEpochMillis = 1000L)

        assertTrue(outcome is StepSyncOutcome.Synced)
        assertEquals(2, habitRepo.observeAllHabits().first().size) // Never creates a new habit
        val rec = recordRepo.getRecord("habit_steps_main", DateTimeUtils.formatDate(today))
        assertNotNull(rec)
        assertEquals(6400.0, rec!!.actualValue, 0.01)
        assertEquals(HabitRecordStatus.PARTIAL.name, rec.status)
        assertFalse(rec.isCompleted)
        assertEquals(StepSyncCoordinator.SYNC_SOURCE_HEALTH_CONNECT, rec.syncSource)
        assertEquals(1000L, rec.lastSyncedAt)
    }

    @Test
    fun syncDate_updatesSameDayRecordWithoutDuplication_fromPartialAt9PmToDoneAt1030Pm() = runBlocking {
        insertStepsHabit(target = 8000.0)

        // 9:00 PM checkpoint: 5,200 steps (PARTIAL)
        fakeClient.stepsByDate[today] = StepReadResult.Success(5200L)
        val firstOutcome = coordinator.syncDate(today, zone, nowEpochMillis = 2000L)
        assertEquals(StepSyncOutcome.Synced(5200L, today, isCompleted = false), firstOutcome)
        val firstRecord = recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(today))!!

        // 10:30 PM checkpoint: 8,450 steps (DONE)
        fakeClient.stepsByDate[today] = StepReadResult.Success(8450L)
        val secondOutcome = coordinator.syncDate(today, zone, nowEpochMillis = 3000L)
        assertEquals(StepSyncOutcome.Synced(8450L, today, isCompleted = true), secondOutcome)

        val allRecords = recordRepo.getRecordsForHabit("habit_steps")
        assertEquals(1, allRecords.size) // No duplicate records
        val updated = allRecords.first()
        assertEquals(firstRecord.id, updated.id) // Same record ID preserved
        assertEquals(8450.0, updated.actualValue, 0.01)
        assertEquals(8000.0, updated.targetValue, 0.01)
        assertEquals("steps", updated.unit)
        assertTrue(updated.isCompleted)
        assertEquals(HabitRecordStatus.DONE.name, updated.status)
        assertEquals(3000L, updated.lastSyncedAt)
    }

    @Test
    fun syncDate_midnightPreviousDaySync_updatesYesterdayAndAffectsStreaksAndAnalytics() = runBlocking {
        val habitEntity = insertStepsHabit(target = 6000.0)

        // Simulate 12:05 AM syncing yesterday's final step count
        fakeClient.stepsByDate[yesterday] = StepReadResult.Success(7500L)
        val outcome = coordinator.syncDate(yesterday, zone, nowEpochMillis = 4000L)
        assertEquals(StepSyncOutcome.Synced(7500L, yesterday, isCompleted = true), outcome)

        val records = recordRepo.getRecordsForHabit("habit_steps").map { it.toDomain() }
        val habit = habitEntity.toDomain(zone)

        val streakResult = CalculateStreaksUseCase().execute(habit, records, todayDate = today, zoneId = zone)
        assertEquals(1, streakResult.currentStreak)
        assertEquals(1, streakResult.longestStreak)

        val analytics = ComputeHabitAnalyticsUseCase().execute(
            habit = habit,
            records = records,
            range = AnalyticsRange(yesterday, today),
            todayDate = today,
            zoneId = zone
        )
        assertEquals(1, analytics.completedDays)
        assertNotNull(analytics.quantitativeStats)
        assertEquals(7500.0, (analytics.dailyBreakdown.first { it.date == yesterday }.status as CalendarDayStatus.Completed).actualValue, 0.01)
    }

    @Test
    fun syncDate_doesNotOverwriteManualEdit_andManualEditClaimsOwnership() = runBlocking {
        insertStepsHabit(target = 8000.0)

        // 1. User manually logs 9,000 steps
        recordUseCase.setActualValue("habit_steps", today, 9000.0, zoneId = zone)
        val manualRecord = recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(today))!!
        assertNull(manualRecord.syncSource)

        // 2. Auto-sync runs with 6,000 steps -> MUST NOT overwrite manual record
        fakeClient.stepsByDate[today] = StepReadResult.Success(6000L)
        val outcome1 = coordinator.syncDate(today, zone, nowEpochMillis = 5000L)
        assertEquals(StepSyncOutcome.SkippedManualOverride(9000.0, today), outcome1)

        val afterSync1 = recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(today))!!
        assertEquals(9000.0, afterSync1.actualValue, 0.01)

        // 3. On yesterday, auto-sync writes 4,000 steps, then user manually edits to 8,500
        fakeClient.stepsByDate[yesterday] = StepReadResult.Success(4000L)
        coordinator.syncDate(yesterday, zone, nowEpochMillis = 6000L)
        recordUseCase.setActualValue("habit_steps", yesterday, 8500.0, zoneId = zone)

        val afterManualEdit = recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(yesterday))!!
        assertNull(afterManualEdit.syncSource)
        assertEquals(8500.0, afterManualEdit.actualValue, 0.01)

        // 4. Subsequent midnight sync with 4,200 steps MUST NOT overwrite user's manual edit
        fakeClient.stepsByDate[yesterday] = StepReadResult.Success(4200L)
        val outcome2 = coordinator.syncDate(yesterday, zone, nowEpochMillis = 7000L)
        assertEquals(StepSyncOutcome.SkippedManualOverride(8500.0, yesterday), outcome2)
        assertEquals(8500.0, recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(yesterday))!!.actualValue, 0.01)
    }

    @Test
    fun syncDate_zeroStepsAndFailures_neverCreateFalseMissedOrOverwriteValidHistory() = runBlocking {
        insertStepsHabit(target = 8000.0)

        // 0 steps -> no record created
        fakeClient.stepsByDate[today] = StepReadResult.Success(0L)
        val zeroOutcome = coordinator.syncDate(today, zone)
        assertEquals(StepSyncOutcome.NoStepsData(today), zeroOutcome)
        assertNull(recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(today)))

        // Valid synced record yesterday
        fakeClient.stepsByDate[yesterday] = StepReadResult.Success(8100L)
        coordinator.syncDate(yesterday, zone)

        // Permission revoked / failure on yesterday -> preserves existing record, no false MISSED
        fakeClient.stepsByDate[yesterday] = StepReadResult.PermissionDenied
        val deniedOutcome = coordinator.syncDate(yesterday, zone)
        assertEquals(StepSyncOutcome.PermissionDenied, deniedOutcome)
        val preserved = recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(yesterday))!!
        assertEquals(8100.0, preserved.actualValue, 0.01)
        assertEquals(HabitRecordStatus.DONE.name, preserved.status)

        // Failure on today -> no record created, status recorded
        fakeClient.stepsByDate[today] = StepReadResult.Failure("IPC error")
        val failOutcome = coordinator.syncDate(today, zone)
        assertTrue(failOutcome is StepSyncOutcome.Failed)
        assertNull(recordRepo.getRecord("habit_steps", DateTimeUtils.formatDate(today)))
        assertEquals(StepSyncCoordinator.STATUS_FAILED, prefs.userPreferencesFlow.first().healthSyncLastStatus)
    }

    @Test
    fun syncDate_respectsStartDateFutureDateAndTimezone() = runBlocking {
        val nyZone = ZoneId.of("America/New_York")
        val nyToday = DateTimeUtils.today(nyZone)
        insertStepsHabit(startDate = nyToday)

        // Before start date -> skipped
        fakeClient.stepsByDate[nyToday.minusDays(1)] = StepReadResult.Success(5000L)
        val preStart = coordinator.syncDate(nyToday.minusDays(1), nyZone)
        assertEquals(StepSyncOutcome.SkippedPreStartDate, preStart)

        // Future date -> skipped
        val future = coordinator.syncDate(nyToday.plusDays(1), nyZone)
        assertEquals(StepSyncOutcome.SkippedFutureDate, future)

        // Today with NY timezone -> synced
        fakeClient.stepsByDate[nyToday] = StepReadResult.Success(3200L)
        val synced = coordinator.syncDate(nyToday, nyZone)
        assertEquals(StepSyncOutcome.Synced(3200L, nyToday, isCompleted = false), synced)
        assertEquals(nyZone, fakeClient.lastZoneId)
    }

    @Test
    fun syncDate_whenNoStepsHabitExists_returnsNoStepsHabit() = runBlocking {
        val outcome = coordinator.syncDate(today, zone)
        assertEquals(StepSyncOutcome.NoStepsHabit, outcome)
        assertEquals(StepSyncCoordinator.STATUS_NO_STEPS_HABIT, prefs.userPreferencesFlow.first().healthSyncLastStatus)
    }

    class FakeHealthConnectStepClient : HealthConnectStepClient {
        var availability: HealthConnectAvailability = HealthConnectAvailability.AVAILABLE
        var stepPermissionGranted: Boolean = true
        var backgroundPermissionGranted: Boolean = true
        val stepsByDate = mutableMapOf<LocalDate, StepReadResult>()
        var lastZoneId: ZoneId? = null

        override fun getSdkStatus(): HealthConnectAvailability = availability
        override suspend fun hasStepPermission(): Boolean = stepPermissionGranted
        override suspend fun hasBackgroundReadPermission(): Boolean = backgroundPermissionGranted
        override fun getRequiredPermissions(): Set<String> = setOf("android.permission.health.READ_STEPS")

        override suspend fun readAggregatedSteps(date: LocalDate, zoneId: ZoneId): StepReadResult {
            lastZoneId = zoneId
            if (availability != HealthConnectAvailability.AVAILABLE) {
                return StepReadResult.Unavailable(availability)
            }
            if (!stepPermissionGranted) {
                return StepReadResult.PermissionDenied
            }
            return stepsByDate[date] ?: StepReadResult.Success(0L)
        }
    }
}
