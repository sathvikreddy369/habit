package com.habit1.app.data.backup

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.habit1.app.HabitApplication
import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.AppDatabase
import com.habit1.app.data.local.db.entity.HabitEntity
import com.habit1.app.data.local.db.entity.HabitRecordEntity
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.data.repository.HabitRecordRepositoryImpl
import com.habit1.app.data.repository.HabitRepositoryImpl
import com.habit1.app.domain.health.StepSyncCoordinator
import com.habit1.app.domain.health.StepSyncOutcome
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.platform.health.HealthConnectAvailability
import com.habit1.app.platform.health.HealthConnectStepClient
import com.habit1.app.platform.health.StepReadResult
import kotlinx.coroutines.Dispatchers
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
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(application = HabitApplication::class, sdk = [34])
class BackupCryptoAndMigration6To7Test {

    private lateinit var context: HabitApplication
    private lateinit var db: AppDatabase
    private lateinit var habitRepo: HabitRepositoryImpl
    private lateinit var recordRepo: HabitRecordRepositoryImpl
    private lateinit var prefs: UserPreferencesDataStore

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = DateTimeUtils.today(zone)
    private val createdMillis = 1704067200000L

    @Before
    fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = AppDatabase.buildInMemoryDatabase(context)
        habitRepo = HabitRepositoryImpl(db.habitDao(), Dispatchers.Unconfined)
        recordRepo = HabitRecordRepositoryImpl(db.habitRecordDao(), Dispatchers.Unconfined)
        prefs = UserPreferencesDataStore(context)
        prefs.clear()
    }

    @After
    fun tearDown() = runBlocking {
        prefs.clear()
        db.close()
    }

    @Test
    fun backupCrypto_roundtripWrongPassphraseAndDetection() {
        val sampleJson = """{"schemaVersion":6,"habits":[{"id":"h1","name":"Read"}]}"""
        assertFalse(BackupCrypto.isEncryptedBackup(sampleJson))

        val encrypted = BackupCrypto.encrypt(sampleJson, "correct-horse-battery")
        assertTrue(BackupCrypto.isEncryptedBackup(encrypted))

        val decrypted = BackupCrypto.decrypt(encrypted, "correct-horse-battery")
        assertTrue(decrypted.isSuccess)
        assertEquals(sampleJson, decrypted.getOrThrow())

        val wrong = BackupCrypto.decrypt(encrypted, "wrong-passphrase")
        assertTrue(wrong.isFailure)
    }

    @Test
    fun migration6To7_preservesExistingHabitsAndDefaultsRoutineSlotAndStackCue() {
        val dbFile = File(context.cacheDir, "migration_6_7_test.db").apply {
            if (exists()) delete()
        }
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper: SupportSQLiteOpenHelper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `habits` (
                                `id` TEXT NOT NULL PRIMARY KEY,
                                `name` TEXT NOT NULL,
                                `description` TEXT NOT NULL,
                                `measurement_type` TEXT NOT NULL,
                                `target_value` REAL NOT NULL,
                                `unit` TEXT DEFAULT NULL,
                                `color_hex` TEXT NOT NULL,
                                `icon` TEXT NOT NULL,
                                `schedule_type` TEXT NOT NULL,
                                `schedule_config` TEXT NOT NULL,
                                `is_paused` INTEGER NOT NULL,
                                `is_archived` INTEGER NOT NULL,
                                `display_order` INTEGER NOT NULL,
                                `created_at` INTEGER NOT NULL,
                                `updated_at` INTEGER NOT NULL,
                                `start_date` TEXT NOT NULL DEFAULT '',
                                `category_id` TEXT DEFAULT NULL,
                                `is_currently_paused` INTEGER NOT NULL DEFAULT 0,
                                `archived_at` INTEGER DEFAULT NULL
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqliteDb = helper.writableDatabase
        sqliteDb.insert(
            "habits",
            SQLiteDatabase.CONFLICT_ABORT,
            ContentValues().apply {
                put("id", "habit-1")
                put("name", "Morning Walk")
                put("description", "Daily walk")
                put("measurement_type", "DURATION")
                put("target_value", 30.0)
                put("unit", "min")
                put("color_hex", "#10B981")
                put("icon", "walk")
                put("schedule_type", "DAILY")
                put("schedule_config", "{}")
                put("is_paused", 0)
                put("is_archived", 0)
                put("display_order", 0)
                put("created_at", createdMillis)
                put("updated_at", createdMillis)
                put("start_date", "2024-01-01")
                put("is_currently_paused", 0)
            }
        )

        AppDatabase.MIGRATION_6_7.migrate(sqliteDb)

        sqliteDb.query("SELECT name, routine_slot, stack_cue FROM habits WHERE id = 'habit-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Morning Walk", cursor.getString(0))
            assertEquals("ANYTIME", cursor.getString(1))
            assertTrue(cursor.isNull(2))
        }

        helper.close()
        dbFile.delete()
    }

    @Test
    fun stepSyncCoordinator_syncsSleepDurationHabitAndPreservesManualOverride() = runBlocking {
        habitRepo.createHabit(
            HabitEntity(
                id = "steps-habit",
                name = "Steps",
                measurementType = "COUNT",
                targetValue = 8000.0,
                unit = "steps",
                colorHex = "#10B981",
                scheduleType = "DAILY",
                scheduleConfig = "{}",
                isPaused = false,
                isArchived = false,
                displayOrder = 0,
                createdAt = createdMillis,
                updatedAt = createdMillis,
                startDate = DateTimeUtils.formatDate(today.minusDays(7))
            )
        )
        habitRepo.createHabit(
            HabitEntity(
                id = "sleep-habit",
                name = "Sleep",
                measurementType = "DURATION",
                targetValue = 420.0,
                unit = "min",
                colorHex = "#6366F1",
                scheduleType = "DAILY",
                scheduleConfig = "{}",
                isPaused = false,
                isArchived = false,
                displayOrder = 1,
                createdAt = createdMillis,
                updatedAt = createdMillis,
                startDate = DateTimeUtils.formatDate(today.minusDays(7))
            )
        )

        val fakeClient = object : HealthConnectStepClient {
            var sleepMinutesToReturn: Long? = 450L
            override fun getSdkStatus() = HealthConnectAvailability.AVAILABLE
            override suspend fun hasStepPermission() = true
            override suspend fun hasBackgroundReadPermission() = true
            override fun getRequiredPermissions() = emptySet<String>()
            override suspend fun readAggregatedSteps(date: LocalDate, zoneId: ZoneId) = StepReadResult.Success(5200L)
            override suspend fun readSleepMinutes(date: LocalDate, zoneId: ZoneId) = sleepMinutesToReturn
        }

        val coordinator = StepSyncCoordinator(
            habitRepository = habitRepo,
            habitRecordRepository = recordRepo,
            stepClient = fakeClient,
            userPreferences = prefs
        )

        val firstOutcome = coordinator.syncDate(today, zone, nowEpochMillis = 1000L)
        assertTrue(firstOutcome is StepSyncOutcome.Synced)

        val todayStr = DateTimeUtils.formatDate(today)
        val sleepRecord = recordRepo.getRecord("sleep-habit", todayStr)
        assertNotNull(sleepRecord)
        assertEquals(450.0, sleepRecord!!.actualValue, 0.01)
        assertTrue(sleepRecord.isCompleted)
        assertEquals(HabitRecordStatus.DONE.name, sleepRecord.status)
        assertEquals(StepSyncCoordinator.SYNC_SOURCE_HEALTH_CONNECT, sleepRecord.syncSource)

        // Simulate manual override on Sleep record (syncSource = null)
        recordRepo.recordProgress(
            HabitRecordEntity(
                id = sleepRecord.id,
                habitId = "sleep-habit",
                date = todayStr,
                actualValue = 390.0,
                targetValue = 420.0,
                measurementType = "DURATION",
                unit = "min",
                isCompleted = false,
                notes = "Manual edit",
                recordedAt = 2000L,
                status = HabitRecordStatus.PARTIAL.name,
                syncSource = null,
                lastSyncedAt = null
            )
        )

        fakeClient.sleepMinutesToReturn = 480L
        coordinator.syncDate(today, zone, nowEpochMillis = 3000L)

        val preservedSleepRecord = recordRepo.getRecord("sleep-habit", todayStr)
        assertNotNull(preservedSleepRecord)
        assertEquals(390.0, preservedSleepRecord!!.actualValue, 0.01)
        assertNull(preservedSleepRecord.syncSource)
        assertEquals("Manual edit", preservedSleepRecord.notes)
    }
}
