package com.habit1.app.platform.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.habit1.app.HabitApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * System BroadcastReceiver responsible for rescheduling reminders after:
 * - Device boot (ACTION_BOOT_COMPLETED)
 * - Application update (ACTION_MY_PACKAGE_REPLACED)
 * - Timezone changes (ACTION_TIMEZONE_CHANGED)
 * - System clock changes (ACTION_TIME_SET)
 *
 * Guaranteed to execute promptly and exit.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return

        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> {
                val pendingResult = goAsync()
                val app = context.applicationContext as? HabitApplication

                if (app == null) {
                    pendingResult?.finish()
                    return
                }

                val coordinator = app.container.reminderCoordinator
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val zoneId = ZoneId.systemDefault()
                        coordinator.reconcileAllReminders(zoneId)
                        val prefs = app.container.userPreferences.userPreferencesFlow.first()
                        if (prefs.healthSyncEnabled) {
                            app.container.stepSyncScheduler.scheduleAllCheckpoints(zoneId)
                        }
                        if (prefs.autoBackupEnabled && !prefs.autoBackupTreeUri.isNullOrBlank()) {
                            app.container.autoBackupScheduler.scheduleWeeklyBackup(zoneId)
                        }
                        if (prefs.leetcodeSyncEnabled) {
                            app.container.leetCodeSyncScheduler.schedule(prefs.leetcodeLastCheckEpochMillis)
                        }
                        app.container.database.customReminderDao().getEnabledList().forEach { reminder ->
                            app.container.customReminderScheduler.schedule(reminder, zoneId)
                        }
                        com.habit1.app.platform.widget.EventsWidgetProvider.refresh(context)
                        com.habit1.app.platform.widget.WidgetUpdater.refreshAllWidgets(context)
                    } catch (t: Throwable) {
                        t.printStackTrace()
                    } finally {
                        pendingResult?.finish()
                    }
                }
            }
        }
    }
}
