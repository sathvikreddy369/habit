package com.habit1.app.platform.health

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.habit1.app.HabitApplication
import com.habit1.app.data.backup.BackupExportSummary
import com.habit1.app.data.backup.BackupPreviewInfo
import com.habit1.app.data.backup.BackupRestoreSummary
import com.habit1.app.data.backup.RestoreMode
import com.habit1.app.data.backup.model.BackupEnvelopeDto
import com.habit1.app.data.local.db.AppDatabase
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.data.repository.BackupRepository
import com.habit1.app.data.repository.HabitRecordRepositoryImpl
import com.habit1.app.data.repository.HabitRepositoryImpl
import com.habit1.app.domain.health.StepSyncCoordinator
import com.habit1.app.domain.health.StepSyncCoordinatorTest.FakeHealthConnectStepClient
import com.habit1.app.platform.receiver.BootReceiver
import com.habit1.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(application = HabitApplication::class, sdk = [34])
class StepSyncSchedulerAndSettingsTest {

    private lateinit var app: HabitApplication
    private lateinit var alarmManager: AlarmManager
    private lateinit var scheduler: AlarmManagerStepSyncScheduler
    private lateinit var prefs: UserPreferencesDataStore

    @Before
    fun setup() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        scheduler = AlarmManagerStepSyncScheduler(app)
        prefs = app.container.userPreferences
        prefs.clear()
        scheduler.cancelAllCheckpoints()
    }

    @After
    fun tearDown() = runBlocking {
        scheduler.cancelAllCheckpoints()
        prefs.clear()
    }

    @Test
    fun computeNextTriggerEpochMillis_handlesBeforeAndAfterCheckpointsAndMidnight() {
        val zone = ZoneId.of("Asia/Kolkata")

        // Before 9:00 PM -> today 9:00 PM
        val afternoon = LocalDateTime.of(2026, 11, 30, 15, 0)
        val t9pm = AlarmManagerStepSyncScheduler.computeNextTriggerEpochMillis(afternoon, LocalTime.of(21, 0), zone)
        assertEquals(
            LocalDateTime.of(2026, 11, 30, 21, 0).atZone(zone).toInstant().toEpochMilli(),
            t9pm
        )

        // Exactly at 9:00 PM -> tomorrow 9:00 PM
        val at9pm = LocalDateTime.of(2026, 11, 30, 21, 0)
        val next9pm = AlarmManagerStepSyncScheduler.computeNextTriggerEpochMillis(at9pm, LocalTime.of(21, 0), zone)
        assertEquals(
            LocalDateTime.of(2026, 12, 1, 21, 0).atZone(zone).toInstant().toEpochMilli(),
            next9pm
        )

        // At 10:45 PM -> 12:05 AM checkpoint schedules for next day (Dec 1, 00:05)
        val at1045pm = LocalDateTime.of(2026, 11, 30, 22, 45)
        val nextMidnight = AlarmManagerStepSyncScheduler.computeNextTriggerEpochMillis(at1045pm, LocalTime.of(0, 5), zone)
        assertEquals(
            LocalDateTime.of(2026, 12, 1, 0, 5).atZone(zone).toInstant().toEpochMilli(),
            nextMidnight
        )
    }

    @Test
    fun scheduleAllCheckpoints_schedulesThreeInexactAlarms_andCancelRemovesThem() {
        val shadowAlarmManager = shadowOf(alarmManager)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        scheduler.scheduleAllCheckpoints(ZoneId.of("UTC"))
        assertEquals(3, shadowAlarmManager.scheduledAlarms.size)

        scheduler.cancelAllCheckpoints()
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun bootReceiver_reschedulesStepSyncCheckpoints_onlyWhenEnabled() = runBlocking {
        val shadowAlarmManager = shadowOf(alarmManager)
        val receiver = BootReceiver()

        // 1. Disabled -> does not schedule step sync alarms
        prefs.updateHealthSyncEnabled(false)
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        delay(200)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // 2. Enabled -> reschedules all 3 checkpoints on BOOT_COMPLETED
        prefs.updateHealthSyncEnabled(true)
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        delay(200)
        assertEquals(3, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun settingsViewModel_connectRevokeAndDisconnectFlow() = runBlocking {
        val db = AppDatabase.buildInMemoryDatabase(app)
        val habitRepo = HabitRepositoryImpl(db.habitDao(), Dispatchers.Unconfined)
        val recordRepo = HabitRecordRepositoryImpl(db.habitRecordDao(), Dispatchers.Unconfined)
        val fakeClient = FakeHealthConnectStepClient()
        val fakeScheduler = FakeStepSyncScheduler()
        val coordinator = StepSyncCoordinator(habitRepo, recordRepo, fakeClient, prefs)

        val vm = SettingsViewModel(
            backupRepository = StubBackupRepository(),
            userPreferences = prefs,
            habitRepository = habitRepo,
            habitRecordRepository = recordRepo,
            healthConnectStepClient = fakeClient,
            stepSyncScheduler = fakeScheduler,
            stepSyncCoordinator = coordinator
        )

        delay(100)
        assertEquals(HealthConnectAvailability.AVAILABLE, vm.uiState.value.healthConnectAvailability)
        assertFalse(vm.uiState.value.healthSyncEnabled)

        // 1. Permission denied
        fakeClient.stepPermissionGranted = false
        vm.onHealthPermissionsResult(emptySet())
        delay(100)
        assertFalse(vm.uiState.value.healthSyncEnabled)
        assertFalse(fakeScheduler.scheduled)

        // 2. Permission granted -> enables sync and schedules checkpoints
        fakeClient.stepPermissionGranted = true
        vm.onHealthPermissionsResult(setOf("android.permission.health.READ_STEPS"))
        delay(100)
        assertTrue(vm.uiState.value.healthSyncEnabled)
        assertTrue(vm.uiState.value.healthStepPermissionGranted)
        assertTrue(fakeScheduler.scheduled)

        // 3. Permission revoked externally -> gracefully disables and cancels checkpoints
        fakeClient.stepPermissionGranted = false
        vm.refreshHealthConnectStatus()
        delay(100)
        assertFalse(prefs.userPreferencesFlow.first().healthSyncEnabled)
        assertFalse(fakeScheduler.scheduled)

        // 4. Reconnect then disconnect
        fakeClient.stepPermissionGranted = true
        vm.onHealthPermissionsResult(setOf("android.permission.health.READ_STEPS"))
        delay(100)
        assertTrue(fakeScheduler.scheduled)
        vm.disconnectHealthSync()
        delay(100)
        assertFalse(vm.uiState.value.healthSyncEnabled)
        assertFalse(fakeScheduler.scheduled)

        db.close()
    }

    @Test
    fun migration5To6_addsSyncColumnsAndPreservesExistingRecords() {
        val helperFactory = FrameworkSQLiteOpenHelperFactory()
        val config = SupportSQLiteOpenHelper.Configuration.builder(app)
            .name("test_migration_5_6.db")
            .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `habits` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `name` TEXT NOT NULL,
                            `description` TEXT,
                            `measurement_type` TEXT NOT NULL,
                            `target_value` REAL NOT NULL,
                            `unit` TEXT,
                            `schedule_type` TEXT NOT NULL,
                            `schedule_config` TEXT NOT NULL,
                            `reminder_time` TEXT,
                            `display_order` INTEGER NOT NULL,
                            `is_paused` INTEGER NOT NULL,
                            `is_archived` INTEGER NOT NULL,
                            `color_hex` TEXT DEFAULT NULL,
                            `created_at` INTEGER NOT NULL,
                            `updated_at` INTEGER NOT NULL,
                            `start_date` TEXT NOT NULL DEFAULT '',
                            `category_id` TEXT DEFAULT NULL,
                            `is_currently_paused` INTEGER NOT NULL DEFAULT 0,
                            `archived_at` INTEGER DEFAULT NULL
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `habit_records` (
                            `id` TEXT NOT NULL PRIMARY KEY,
                            `habit_id` TEXT NOT NULL,
                            `date` TEXT NOT NULL,
                            `actual_value` REAL NOT NULL,
                            `target_value` REAL NOT NULL,
                            `measurement_type` TEXT NOT NULL,
                            `unit` TEXT,
                            `is_completed` INTEGER NOT NULL,
                            `notes` TEXT,
                            `recorded_at` INTEGER NOT NULL,
                            `status` TEXT NOT NULL DEFAULT 'DONE',
                            FOREIGN KEY(`habit_id`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                        )
                        """.trimIndent()
                    )
                    db.execSQL("INSERT INTO `habits` (`id`, `name`, `measurement_type`, `target_value`, `unit`, `schedule_type`, `schedule_config`, `display_order`, `is_paused`, `is_archived`, `created_at`, `updated_at`) VALUES ('h1', 'Steps', 'COUNT', 8000, 'steps', 'DAILY', '{}', 0, 0, 0, 1000, 1000)")
                    db.execSQL("INSERT INTO `habit_records` (`id`, `habit_id`, `date`, `actual_value`, `target_value`, `measurement_type`, `unit`, `is_completed`, `recorded_at`, `status`) VALUES ('r1', 'h1', '2026-11-29', 8200, 8000, 'COUNT', 'steps', 1, 2000, 'DONE')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()

        val db = helperFactory.create(config).writableDatabase
        AppDatabase.MIGRATION_5_6.migrate(db)

        val cursor = db.query("SELECT actual_value, sync_source, last_synced_at FROM habit_records WHERE id = 'r1'")
        assertTrue(cursor.moveToFirst())
        assertEquals(8200.0, cursor.getDouble(0), 0.01)
        assertTrue(cursor.isNull(1))
        assertTrue(cursor.isNull(2))
        cursor.close()
        db.close()
    }

    private class FakeStepSyncScheduler : StepSyncScheduler {
        var scheduled = false
        override fun scheduleAllCheckpoints(zoneId: ZoneId) { scheduled = true }
        override fun scheduleCheckpoint(checkpoint: StepSyncCheckpoint, zoneId: ZoneId) { scheduled = true }
        override fun cancelAllCheckpoints() { scheduled = false }
    }

    private class StubBackupRepository : BackupRepository {
        override suspend fun exportBackup(uri: android.net.Uri): Result<BackupExportSummary> =
            Result.failure(UnsupportedOperationException())
        override suspend fun inspectBackup(uri: android.net.Uri): Result<BackupPreviewInfo> =
            Result.failure(UnsupportedOperationException())
        override suspend fun restoreBackup(uri: android.net.Uri, mode: RestoreMode): Result<BackupRestoreSummary> =
            Result.failure(UnsupportedOperationException())
        override suspend fun restoreBackup(envelope: BackupEnvelopeDto, mode: RestoreMode): Result<BackupRestoreSummary> =
            Result.failure(UnsupportedOperationException())
    }
}
