package com.habit1.app.domain.leetcode

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.habit1.app.HabitApplication
import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.data.local.db.AppDatabase
import com.habit1.app.data.local.db.entity.CustomReminderEntity
import com.habit1.app.data.local.db.entity.HabitEntity
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.data.repository.HabitRecordRepositoryImpl
import com.habit1.app.data.repository.HabitRepositoryImpl
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.domain.reminder.CustomReminderScheduleCalculator
import com.habit1.app.platform.network.LeetCodeCheckResult
import com.habit1.app.platform.network.LeetCodeClient
import com.habit1.app.platform.network.LeetCodePotdInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(application = HabitApplication::class, sdk = [34])
class CustomReminderAndLeetCodeTest {

    private lateinit var context: HabitApplication
    private lateinit var db: AppDatabase
    private lateinit var habitRepo: HabitRepositoryImpl
    private lateinit var recordRepo: HabitRecordRepositoryImpl
    private lateinit var prefs: UserPreferencesDataStore

    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = DateTimeUtils.today(zone)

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
    fun customReminderCalculator_supportsSpecificTimeEveryHourAndSpecificHours() {
        val now = ZonedDateTime.of(2026, 12, 9, 14, 30, 0, 0, zone)

        val specificTime = CustomReminderEntity(
            id = "r1",
            title = "Eat a fruit",
            frequencyType = "SPECIFIC_TIME",
            timeMinutes = 17 * 60
        )
        val nextSpecific = CustomReminderScheduleCalculator.nextTriggerAfter(specificTime, now)
        assertNotNull(nextSpecific)
        assertEquals(17, nextSpecific!!.hour)
        assertEquals(0, nextSpecific.minute)
        assertEquals(9, nextSpecific.dayOfMonth)

        val everyHour = CustomReminderEntity(
            id = "r2",
            title = "Drink water",
            frequencyType = "EVERY_HOUR",
            intervalHours = 2,
            startHour = 8,
            endHour = 22
        )
        val nextHourly = CustomReminderScheduleCalculator.nextTriggerAfter(everyHour, now)
        assertNotNull(nextHourly)
        assertEquals(16, nextHourly!!.hour)

        val specificHours = CustomReminderEntity(
            id = "r3",
            title = "Posture check",
            frequencyType = "SPECIFIC_HOURS",
            specificHoursCsv = "10,15,20"
        )
        val nextHours = CustomReminderScheduleCalculator.nextTriggerAfter(specificHours, now)
        assertNotNull(nextHours)
        assertEquals(15, nextHours!!.hour)
    }

    @Test
    fun migration7To8_createsCustomRemindersTable() {
        val dbFile = File(context.cacheDir, "migration_7_8_test.db").apply {
            if (exists()) delete()
        }
        val helper: SupportSQLiteOpenHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `habits` (`id` TEXT NOT NULL PRIMARY KEY, `name` TEXT NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqliteDb = helper.writableDatabase
        AppDatabase.MIGRATION_7_8.migrate(sqliteDb)

        sqliteDb.insert(
            "custom_reminders",
            SQLiteDatabase.CONFLICT_ABORT,
            ContentValues().apply {
                put("id", "cr-1")
                put("title", "Eat a fruit")
                put("frequency_type", "SPECIFIC_TIME")
                put("time_minutes", 1020)
                put("created_at", 1000L)
            }
        )
        sqliteDb.query("SELECT title, time_minutes FROM custom_reminders WHERE id = 'cr-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Eat a fruit", c.getString(0))
            assertEquals(1020, c.getInt(1))
        }
        helper.close()
        dbFile.delete()
    }

    @Test
    fun leetCodeSyncCoordinator_autoMarksHabitDoneAndSkipsEarlyDoneOnAlarm() = runBlocking {
        habitRepo.createHabit(
            HabitEntity(
                id = "lc-habit",
                name = "LeetCode POTD",
                measurementType = "BOOLEAN",
                targetValue = 1.0,
                scheduleType = "DAILY",
                scheduleConfig = "{}",
                isPaused = false,
                isArchived = false,
                displayOrder = 0,
                createdAt = 1704067200000L,
                updatedAt = 1704067200000L,
                startDate = DateTimeUtils.formatDate(today.minusDays(5))
            )
        )
        prefs.updateLeetCodeConfig(enabled = true, username = "sathvik", autoComplete = true)

        var networkCalls = 0
        val fakeClient = object : LeetCodeClient {
            override suspend fun checkDailyProgress(
                username: String,
                targetDate: LocalDate,
                zoneId: ZoneId
            ): Result<LeetCodeCheckResult> {
                networkCalls++
                return Result.success(
                    LeetCodeCheckResult(
                        potd = LeetCodePotdInfo(
                            date = DateTimeUtils.formatDate(today),
                            title = "Maximum Beauty of an Array",
                            titleSlug = "maximum-beauty-of-an-array",
                            difficulty = "Medium"
                        ),
                        solvedPotdToday = true,
                        totalAcceptedToday = 1
                    )
                )
            }
        }

        val coordinator = LeetCodeSyncCoordinator(habitRepo, recordRepo, fakeClient, prefs)
        val first = coordinator.syncToday(force = false, zoneId = zone, nowEpochMillis = 5000L)
        assertTrue(first is LeetCodeSyncOutcome.Solved)
        assertEquals(1, networkCalls)

        val record = recordRepo.getRecord("lc-habit", DateTimeUtils.formatDate(today))
        assertNotNull(record)
        assertEquals(HabitRecordStatus.DONE.name, record!!.status)
        assertTrue(record.notes!!.contains("Maximum Beauty"))

        // Second non-forced check should skip network call since already marked Done
        val second = coordinator.syncToday(force = false, zoneId = zone, nowEpochMillis = 6000L)
        assertTrue(second is LeetCodeSyncOutcome.SkippedAlreadyDone)
        assertEquals(1, networkCalls)
        assertTrue(prefs.userPreferencesFlow.first().networkAuditLogJson.contains("200 OK"))
    }
}
