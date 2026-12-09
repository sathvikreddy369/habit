package com.habit1.app.di

import android.content.Context
import com.habit1.app.data.local.db.AppDatabase
import com.habit1.app.data.local.preferences.UserPreferencesDataStore
import com.habit1.app.data.repository.DailyGoalRepository
import com.habit1.app.data.repository.DailyGoalRepositoryImpl
import com.habit1.app.data.repository.DailyReviewRepository
import com.habit1.app.data.repository.DailyReviewRepositoryImpl
import com.habit1.app.data.repository.HabitRecordRepository
import com.habit1.app.data.repository.HabitRecordRepositoryImpl
import com.habit1.app.data.repository.HabitRepository
import com.habit1.app.data.repository.HabitRepositoryImpl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Dependency container interface.
 * Defines dependencies available to ViewModels and services.
 * Implemented manually without reflection or code generation per ADR-01.
 */
interface AppContainer {
    val context: Context
    val ioDispatcher: CoroutineDispatcher
    val defaultDispatcher: CoroutineDispatcher
    val mainDispatcher: CoroutineDispatcher

    val database: AppDatabase
    val userPreferences: UserPreferencesDataStore
    val habitRepository: HabitRepository
    val categoryRepository: com.habit1.app.data.repository.CategoryRepository
    val habitRecordRepository: HabitRecordRepository
    val dailyGoalRepository: DailyGoalRepository
    val dailyReviewRepository: DailyReviewRepository

    val notificationHelper: com.habit1.app.platform.notification.NotificationHelper
    val reminderScheduler: com.habit1.app.platform.reminder.HabitReminderScheduler
    val eveningDigestScheduler: com.habit1.app.platform.reminder.EveningDigestScheduler
    val goalReminderScheduler: com.habit1.app.platform.reminder.GoalReminderScheduler
    val reminderCoordinator: com.habit1.app.domain.reminder.HabitReminderCoordinator
    val backupRepository: com.habit1.app.data.repository.BackupRepository
    val recordHabitProgressUseCase: com.habit1.app.domain.usecase.RecordHabitProgressUseCase
    val computeHabitAnalyticsUseCase: com.habit1.app.domain.usecase.ComputeHabitAnalyticsUseCase
    val computeGlobalAnalyticsUseCase: com.habit1.app.domain.usecase.ComputeGlobalAnalyticsUseCase
    val biometricAuthManager: com.habit1.app.platform.security.BiometricAuthManager
    val appLockManager: com.habit1.app.platform.security.AppLockManager
    val healthConnectStepClient: com.habit1.app.platform.health.HealthConnectStepClient
    val stepSyncScheduler: com.habit1.app.platform.health.StepSyncScheduler
    val stepSyncCoordinator: com.habit1.app.domain.health.StepSyncCoordinator
    val autoBackupScheduler: com.habit1.app.platform.reminder.AutoBackupScheduler
    val customReminderScheduler: com.habit1.app.platform.reminder.CustomReminderScheduler
    val leetCodeClient: com.habit1.app.platform.network.LeetCodeClient
    val leetCodeSyncScheduler: com.habit1.app.platform.network.LeetCodeSyncScheduler
    val leetCodeSyncCoordinator: com.habit1.app.domain.leetcode.LeetCodeSyncCoordinator
}

/**
 * Default implementation of AppContainer.
 * Repositories and database are instantiated lazily upon first access.
 */
class DefaultAppContainer(
    override val context: Context,
    override val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    override val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    override val mainDispatcher: CoroutineDispatcher = Dispatchers.Main
) : AppContainer {

    override val database: AppDatabase by lazy {
        AppDatabase.buildDatabase(context)
    }

    override val userPreferences: UserPreferencesDataStore by lazy {
        UserPreferencesDataStore(context)
    }

    override val habitRepository: HabitRepository by lazy {
        HabitRepositoryImpl(database.habitDao(), ioDispatcher)
    }

    override val categoryRepository: com.habit1.app.data.repository.CategoryRepository by lazy {
        com.habit1.app.data.repository.CategoryRepositoryImpl(database.categoryDao(), database.habitDao(), ioDispatcher)
    }

    override val habitRecordRepository: HabitRecordRepository by lazy {
        HabitRecordRepositoryImpl(database.habitRecordDao(), ioDispatcher)
    }

    override val dailyGoalRepository: DailyGoalRepository by lazy {
        DailyGoalRepositoryImpl(database.dailyGoalDao(), ioDispatcher)
    }

    override val dailyReviewRepository: DailyReviewRepository by lazy {
        DailyReviewRepositoryImpl(database.dailyReviewDao(), ioDispatcher)
    }

    override val notificationHelper: com.habit1.app.platform.notification.NotificationHelper by lazy {
        com.habit1.app.platform.notification.NotificationHelper(context)
    }

    override val reminderScheduler: com.habit1.app.platform.reminder.HabitReminderScheduler by lazy {
        com.habit1.app.platform.reminder.AlarmManagerHabitReminderScheduler(context)
    }

    override val eveningDigestScheduler: com.habit1.app.platform.reminder.EveningDigestScheduler by lazy {
        com.habit1.app.platform.reminder.AlarmManagerEveningDigestScheduler(context)
    }

    override val goalReminderScheduler: com.habit1.app.platform.reminder.GoalReminderScheduler by lazy {
        com.habit1.app.platform.reminder.AlarmManagerGoalReminderScheduler(context)
    }

    override val reminderCoordinator: com.habit1.app.domain.reminder.HabitReminderCoordinator by lazy {
        com.habit1.app.domain.reminder.HabitReminderCoordinator(
            habitRepository = habitRepository,
            scheduler = reminderScheduler,
            notificationHelper = notificationHelper,
            habitRecordRepository = habitRecordRepository,
            eveningDigestScheduler = eveningDigestScheduler,
            userPreferences = userPreferences
        )
    }

    override val backupRepository: com.habit1.app.data.repository.BackupRepository by lazy {
        val exporter = com.habit1.app.data.backup.BackupExporter(database)
        val importer = com.habit1.app.data.backup.BackupImporter(
            database = database,
            reminderCoordinator = reminderCoordinator,
            reminderScheduler = reminderScheduler,
            notificationHelper = notificationHelper
        )
        com.habit1.app.data.repository.BackupRepositoryImpl(
            context = context,
            database = database,
            exporter = exporter,
            importer = importer,
            ioDispatcher = ioDispatcher
        )
    }

    override val recordHabitProgressUseCase: com.habit1.app.domain.usecase.RecordHabitProgressUseCase by lazy {
        com.habit1.app.domain.usecase.RecordHabitProgressUseCase(
            habitRepository = habitRepository,
            habitRecordRepository = habitRecordRepository,
            reminderCoordinator = reminderCoordinator,
            onRecordChanged = {
                com.habit1.app.platform.widget.WidgetUpdater.refreshAllWidgets(context)
            }
        )
    }

    override val computeHabitAnalyticsUseCase: com.habit1.app.domain.usecase.ComputeHabitAnalyticsUseCase by lazy {
        com.habit1.app.domain.usecase.ComputeHabitAnalyticsUseCase()
    }

    override val computeGlobalAnalyticsUseCase: com.habit1.app.domain.usecase.ComputeGlobalAnalyticsUseCase by lazy {
        com.habit1.app.domain.usecase.ComputeGlobalAnalyticsUseCase(computeHabitAnalyticsUseCase)
    }

    override val biometricAuthManager: com.habit1.app.platform.security.BiometricAuthManager by lazy {
        com.habit1.app.platform.security.BiometricAuthManagerImpl(context)
    }

    override val appLockManager: com.habit1.app.platform.security.AppLockManager by lazy {
        com.habit1.app.platform.security.AppLockManagerImpl(userPreferences)
    }

    override val healthConnectStepClient: com.habit1.app.platform.health.HealthConnectStepClient by lazy {
        com.habit1.app.platform.health.AndroidHealthConnectStepClient(context)
    }

    override val stepSyncScheduler: com.habit1.app.platform.health.StepSyncScheduler by lazy {
        com.habit1.app.platform.health.AlarmManagerStepSyncScheduler(context)
    }

    override val stepSyncCoordinator: com.habit1.app.domain.health.StepSyncCoordinator by lazy {
        com.habit1.app.domain.health.StepSyncCoordinator(
            habitRepository = habitRepository,
            habitRecordRepository = habitRecordRepository,
            stepClient = healthConnectStepClient,
            userPreferences = userPreferences,
            reminderCoordinator = reminderCoordinator
        )
    }

    override val autoBackupScheduler: com.habit1.app.platform.reminder.AutoBackupScheduler by lazy {
        com.habit1.app.platform.reminder.AlarmManagerAutoBackupScheduler(context)
    }

    override val customReminderScheduler: com.habit1.app.platform.reminder.CustomReminderScheduler by lazy {
        com.habit1.app.platform.reminder.CustomReminderScheduler(context)
    }

    override val leetCodeClient: com.habit1.app.platform.network.LeetCodeClient by lazy {
        com.habit1.app.platform.network.HttpLeetCodeClient()
    }

    override val leetCodeSyncScheduler: com.habit1.app.platform.network.LeetCodeSyncScheduler by lazy {
        com.habit1.app.platform.network.LeetCodeSyncScheduler(context)
    }

    override val leetCodeSyncCoordinator: com.habit1.app.domain.leetcode.LeetCodeSyncCoordinator by lazy {
        com.habit1.app.domain.leetcode.LeetCodeSyncCoordinator(
            habitRepository = habitRepository,
            habitRecordRepository = habitRecordRepository,
            leetCodeClient = leetCodeClient,
            userPreferences = userPreferences
        )
    }
}
