package com.habit1.app.platform.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.habit1.app.HabitApplication
import com.habit1.app.R
import com.habit1.app.ui.MainActivity
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class EventsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updates.withLock {
                    val ids = widgetIds(context)
                    if (ids.isEmpty()) return@withLock
                    val app = context.applicationContext as HabitApplication
                    val today = LocalDate.now()
                    val views = RemoteViews(context.packageName, R.layout.widget_events)
                    val intent = Intent(context, MainActivity::class.java).apply {
                        data = Uri.parse("habit1://events")
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    views.setOnClickPendingIntent(R.id.events_widget, PendingIntent.getActivity(
                        context, 89_001, intent, PendingIntent.FLAG_IMMUTABLE
                    ))
                    val locked = app.container.userPreferences.userPreferencesFlow.first().appLockEnabled
                    if (locked) {
                        views.setTextViewText(R.id.events_today_label, "Events")
                        views.setTextViewText(R.id.events_today, "Open Habit1 to view events")
                        views.setViewVisibility(R.id.events_tomorrow_label, View.GONE)
                        views.setViewVisibility(R.id.events_tomorrow, View.GONE)
                    } else {
                        val dao = app.container.database.calendarEventDao()
                        views.setTextViewText(R.id.events_today, summary(dao.titlesForDay(today.toString())))
                        views.setTextViewText(R.id.events_tomorrow, summary(dao.titlesForDay(today.plusDays(1).toString())))
                    }
                    manager.updateAppWidget(ids, views)
                    if (!locked) scheduleTomorrow(context, today)
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(midnightIntent(context))
    }

    companion object {
        private val updates = Mutex()

        private fun widgetIds(context: Context) = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, EventsWidgetProvider::class.java))

        fun refresh(context: Context) {
            val ids = widgetIds(context)
            if (ids.isEmpty()) return
            context.sendBroadcast(Intent(context, EventsWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            })
        }

        private fun midnightIntent(context: Context) = PendingIntent.getBroadcast(
            context, 89_002, Intent(context, EventsWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds(context))
            }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        private fun scheduleTomorrow(context: Context, today: LocalDate) {
            val midnight = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            context.getSystemService(AlarmManager::class.java).set(
                AlarmManager.RTC, midnight, midnightIntent(context)
            )
        }

        private fun summary(titles: List<String>): String = when {
            titles.isEmpty() -> "No events"
            titles.size > 2 -> titles.take(2).joinToString(" · ") + " · More…"
            else -> titles.joinToString(" · ")
        }
    }
}
