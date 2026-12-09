package com.habit1.app.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Standalone custom reminder / nudge independent of Habits and Daily Goals.
 * Supports:
 * - SPECIFIC_TIME: once per matching weekday at [timeMinutes] (e.g., 17:00 "Eat a fruit")
 * - SPECIFIC_HOURS: at selected hours [specificHoursCsv] (e.g., "10,13,16,19")
 * - EVERY_HOUR: every [intervalHours] within [startHour]..[endHour]
 */
@Entity(tableName = "custom_reminders")
data class CustomReminderEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "message")
    val message: String? = null,

    @ColumnInfo(name = "frequency_type")
    val frequencyType: String = "SPECIFIC_TIME",

    @ColumnInfo(name = "interval_hours")
    val intervalHours: Int = 1,

    @ColumnInfo(name = "start_hour")
    val startHour: Int = 8,

    @ColumnInfo(name = "end_hour")
    val endHour: Int = 22,

    @ColumnInfo(name = "specific_hours_csv")
    val specificHoursCsv: String = "9,13,17",

    @ColumnInfo(name = "time_minutes")
    val timeMinutes: Int = 17 * 60,

    /** 7-bit mask: bit 0 = Mon (1) ... bit 6 = Sun (64). 127 = all days. */
    @ColumnInfo(name = "days_mask")
    val daysMask: Int = 127,

    @ColumnInfo(name = "is_enabled")
    val isEnabled: Boolean = true,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
