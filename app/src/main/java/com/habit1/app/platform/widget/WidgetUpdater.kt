package com.habit1.app.platform.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object WidgetUpdater {
    fun refreshAllWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val todayIds = manager.getAppWidgetIds(ComponentName(context, TodayHabitWidgetProvider::class.java))
        if (todayIds.isNotEmpty()) {
            val intent = Intent(context, TodayHabitWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, todayIds)
            }
            context.sendBroadcast(intent)
        }
        val heatmapIds = manager.getAppWidgetIds(ComponentName(context, HeatmapWidgetProvider::class.java))
        if (heatmapIds.isNotEmpty()) {
            val intent = Intent(context, HeatmapWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, heatmapIds)
            }
            context.sendBroadcast(intent)
        }
        val revisionIds = manager.getAppWidgetIds(ComponentName(context, RevisionWidgetProvider::class.java))
        if (revisionIds.isNotEmpty()) {
            val intent = Intent(context, RevisionWidgetProvider::class.java).apply {
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, revisionIds)
            }
            context.sendBroadcast(intent)
        }
    }
}
