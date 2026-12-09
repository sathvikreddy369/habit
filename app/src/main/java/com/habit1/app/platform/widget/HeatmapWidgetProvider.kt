package com.habit1.app.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RemoteViews
import com.habit1.app.HabitApplication
import com.habit1.app.R
import com.habit1.app.core.util.DateTimeUtils
import com.habit1.app.domain.model.HabitRecordStatus
import com.habit1.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZoneId

class HeatmapWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? HabitApplication
        if (app == null) {
            pendingResult?.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = buildHeatmapViews(context, app)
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

    private suspend fun buildHeatmapViews(context: Context, app: HabitApplication): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_heatmap)
        val openAppIntent = PendingIntent.getActivity(
            context,
            101,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.heatmap_widget_root, openAppIntent)

        val zoneId = ZoneId.systemDefault()
        val today = DateTimeUtils.today(zoneId)
        val startDate = today.minusDays(27)

        val activeHabits = app.container.habitRepository.getActiveHabitsList()
            .filter { !it.isArchived }
        val totalHabits = activeHabits.size.coerceAtLeast(1)

        val records = app.container.habitRecordRepository.getRecordsForDateRange(
            DateTimeUtils.formatDate(startDate),
            DateTimeUtils.formatDate(today)
        ).groupBy { it.date }

        val ratios = (0..27).map { offset ->
            val d = DateTimeUtils.formatDate(startDate.plusDays(offset.toLong()))
            val dayDone = records[d]?.count { it.isCompleted || it.status == HabitRecordStatus.DONE.name } ?: 0
            (dayDone.toFloat() / totalHabits.toFloat()).coerceIn(0f, 1f)
        }

        val avgPct = (ratios.average() * 100).toInt()
        views.setTextViewText(R.id.heatmap_widget_rate, "$avgPct%")
        views.setImageViewBitmap(R.id.heatmap_widget_image, renderGridBitmap(ratios))
        return views
    }

    private fun renderGridBitmap(ratios: List<Float>): Bitmap {
        val cols = 7
        val rows = 4
        val cellSize = 36f
        val gap = 10f
        val width = (cols * cellSize + (cols - 1) * gap).toInt()
        val height = (rows * cellSize + (rows - 1) * gap).toInt()

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        ratios.forEachIndexed { index, ratio ->
            val row = index / cols
            val col = index % cols
            val left = col * (cellSize + gap)
            val top = row * (cellSize + gap)
            paint.color = when {
                ratio >= 0.99f -> Color.parseColor("#22C55E")
                ratio >= 0.6f -> Color.parseColor("#16A34A")
                ratio > 0f -> Color.parseColor("#14532D")
                else -> Color.parseColor("#27272A")
            }
            canvas.drawRoundRect(
                RectF(left, top, left + cellSize, top + cellSize),
                8f,
                8f,
                paint
            )
        }
        return bitmap
    }
}
