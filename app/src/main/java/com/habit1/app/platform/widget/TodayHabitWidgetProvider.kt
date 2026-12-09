package com.habit1.app.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.habit1.app.HabitApplication
import com.habit1.app.R
import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.domain.mapper.EntityMappers.toDomain
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.domain.model.MeasurementType
import com.habit1.app.domain.usecase.EvaluateScheduleUseCase
import com.habit1.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

class TodayHabitWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_WIDGET_TOGGLE_HABIT = "com.habit1.app.ACTION_WIDGET_TOGGLE_HABIT"
        const val EXTRA_WIDGET_HABIT_ID = "extra_widget_habit_id"

        private val ROW_IDS = intArrayOf(
            R.id.widget_row_1,
            R.id.widget_row_2,
            R.id.widget_row_3,
            R.id.widget_row_4
        )
        private val TEXT_IDS = intArrayOf(
            R.id.widget_row_1_text,
            R.id.widget_row_2_text,
            R.id.widget_row_3_text,
            R.id.widget_row_4_text
        )
        private val STATUS_IDS = intArrayOf(
            R.id.widget_row_1_status,
            R.id.widget_row_2_status,
            R.id.widget_row_3_status,
            R.id.widget_row_4_status
        )
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? HabitApplication
        if (app == null) {
            pendingResult?.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = buildRemoteViews(context, app)
                appWidgetIds.forEach { id ->
                    appWidgetManager.updateAppWidget(id, views)
                }
            } catch (t: Throwable) {
                t.printStackTrace()
            } finally {
                pendingResult?.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_WIDGET_TOGGLE_HABIT) {
            val habitId = intent.getStringExtra(EXTRA_WIDGET_HABIT_ID) ?: return
            val pendingResult = goAsync()
            val app = context.applicationContext as? HabitApplication
            if (app == null) {
                pendingResult?.finish()
                return
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val zoneId = ZoneId.systemDefault()
                    val today = DateTimeUtils.today(zoneId)
                    val isLocked = app.container.appLockManager.isLocked.value
                    if (!isLocked) {
                        app.container.recordHabitProgressUseCase.toggleHabit(habitId, today, zoneId)
                    }
                    WidgetUpdater.refreshAllWidgets(context)
                } catch (t: Throwable) {
                    t.printStackTrace()
                } finally {
                    pendingResult?.finish()
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    private suspend fun buildRemoteViews(context: Context, app: HabitApplication): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        val openAppIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppIntent)

        val zoneId = ZoneId.systemDefault()
        val today = DateTimeUtils.today(zoneId)
        val dateStr = DateTimeUtils.formatDate(today)

        val prefs = app.container.userPreferences.userPreferencesFlow.first()
        if (prefs.appLockEnabled && app.container.appLockManager.isLocked.value) {
            views.setTextViewText(R.id.widget_title, "Habit1 • Locked")
            views.setTextViewText(R.id.widget_progress, "🔒")
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            views.setTextViewText(R.id.widget_empty, "Unlock Habit1 to view and log habits")
            ROW_IDS.forEach { views.setViewVisibility(it, View.GONE) }
            return views
        }

        val evaluateSchedule = EvaluateScheduleUseCase()
        val habits = app.container.habitRepository.getActiveHabitsList()
            .filter { !it.isArchived && !it.isPaused && !it.isCurrentlyPaused }
            .map { it.toDomain(zoneId) }
            .filter { evaluateSchedule.isScheduledOn(it, today, zoneId) }

        val records = app.container.habitRecordRepository.getRecordsForDateRange(dateStr, dateStr)
            .associateBy { it.habitId }

        val completedCount = habits.count { h ->
            val r = records[h.id]
            r != null && (r.isCompleted || r.status == HabitRecordStatus.DONE.name)
        }
        views.setTextViewText(R.id.widget_title, "Habit1 • Today")
        views.setTextViewText(R.id.widget_progress, "$completedCount/${habits.size}")

        if (habits.isEmpty()) {
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            views.setTextViewText(R.id.widget_empty, "No habits scheduled today")
            ROW_IDS.forEach { views.setViewVisibility(it, View.GONE) }
            return views
        }

        views.setViewVisibility(R.id.widget_empty, View.GONE)
        val displayed = habits.take(ROW_IDS.size)
        for (i in ROW_IDS.indices) {
            if (i < displayed.size) {
                val habit = displayed[i]
                val rec = records[habit.id]
                val isDone = rec != null && (rec.isCompleted || rec.status == HabitRecordStatus.DONE.name)
                views.setViewVisibility(ROW_IDS[i], View.VISIBLE)
                views.setTextViewText(TEXT_IDS[i], habit.name)
                val statusLabel = when {
                    isDone -> "✓"
                    habit.measurement is MeasurementType.BooleanChoice -> "○"
                    else -> "${rec?.actualValue?.toInt() ?: 0}"
                }
                views.setTextViewText(STATUS_IDS[i], statusLabel)

                if (habit.measurement is MeasurementType.BooleanChoice) {
                    val toggleIntent = Intent(context, TodayHabitWidgetProvider::class.java).apply {
                        action = ACTION_WIDGET_TOGGLE_HABIT
                        putExtra(EXTRA_WIDGET_HABIT_ID, habit.id)
                    }
                    val togglePending = PendingIntent.getBroadcast(
                        context,
                        200 + i,
                        toggleIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(ROW_IDS[i], togglePending)
                } else {
                    views.setOnClickPendingIntent(ROW_IDS[i], openAppIntent)
                }
            } else {
                views.setViewVisibility(ROW_IDS[i], View.GONE)
            }
        }
        return views
    }
}
