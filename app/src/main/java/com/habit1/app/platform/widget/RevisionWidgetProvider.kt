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
import com.habit1.app.domain.reminder.RevisionScheduleCalculator
import com.habit1.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

class RevisionWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_COMPLETE_REVISION = "com.habit1.app.ACTION_COMPLETE_REVISION"
        const val EXTRA_REVISION_ID = "extra_revision_id"

        private val ROW_IDS = intArrayOf(
            R.id.rev_row_1,
            R.id.rev_row_2,
            R.id.rev_row_3,
            R.id.rev_row_4
        )
        private val TEXT_IDS = intArrayOf(
            R.id.rev_row_1_text,
            R.id.rev_row_2_text,
            R.id.rev_row_3_text,
            R.id.rev_row_4_text
        )
        private val TAG_IDS = intArrayOf(
            R.id.rev_row_1_tag,
            R.id.rev_row_2_tag,
            R.id.rev_row_3_tag,
            R.id.rev_row_4_tag
        )
        private val CHECK_IDS = intArrayOf(
            R.id.rev_row_1_check,
            R.id.rev_row_2_check,
            R.id.rev_row_3_check,
            R.id.rev_row_4_check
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
                renderWidgets(context, app, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult?.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_COMPLETE_REVISION) {
            val itemId = intent.getStringExtra(EXTRA_REVISION_ID) ?: return
            val pendingResult = goAsync()
            val app = context.applicationContext as? HabitApplication
            if (app == null) {
                pendingResult?.finish()
                return
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = app.container.userPreferences.userPreferencesFlow.first()
                    if (prefs.appLockEnabled) {
                        val openIntent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        context.startActivity(openIntent)
                        return@launch
                    }
                    val dao = app.container.database.revisionDao()
                    val existing = dao.getById(itemId) ?: return@launch
                    val today = DateTimeUtils.today(ZoneId.systemDefault())
                    val updated = RevisionScheduleCalculator.completeOrAdvance(existing, today)
                    dao.upsert(updated)
                    WidgetUpdater.refreshAllWidgets(context)
                } finally {
                    pendingResult?.finish()
                }
            }
        }
    }

    private suspend fun renderWidgets(
        context: Context,
        app: HabitApplication,
        manager: AppWidgetManager,
        widgetIds: IntArray
    ) {
        val today = DateTimeUtils.today(ZoneId.systemDefault())
        val todayStr = DateTimeUtils.formatDate(today)
        val dueItems = app.container.database.revisionDao().getDueOnOrBefore(todayStr)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            88_001,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (widgetId in widgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_revision)
            views.setOnClickPendingIntent(R.id.rev_widget_root, openAppPi)
            views.setTextViewText(
                R.id.rev_widget_summary,
                if (dueItems.isEmpty()) "ALL CLEAR" else "${dueItems.size} DUE"
            )
            views.setViewVisibility(
                R.id.rev_widget_empty,
                if (dueItems.isEmpty()) View.VISIBLE else View.GONE
            )

            for (i in 0 until 4) {
                val item = dueItems.getOrNull(i)
                if (item == null) {
                    views.setViewVisibility(ROW_IDS[i], View.GONE)
                } else {
                    views.setViewVisibility(ROW_IDS[i], View.VISIBLE)
                    views.setTextViewText(TEXT_IDS[i], item.title)
                    views.setTextViewText(TAG_IDS[i], RevisionScheduleCalculator.stageLabel(item))

                    val checkIntent = Intent(context, RevisionWidgetProvider::class.java).apply {
                        action = ACTION_COMPLETE_REVISION
                        putExtra(EXTRA_REVISION_ID, item.id)
                    }
                    val checkPi = PendingIntent.getBroadcast(
                        context,
                        88_100 + i + (widgetId shl 3),
                        checkIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    views.setOnClickPendingIntent(CHECK_IDS[i], checkPi)
                }
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}
