package com.habit1.app.data.local.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.MonthDay

@Serializable
@Entity(tableName = "calendar_events")
data class CalendarEvent(
    @PrimaryKey val id: String,
    val title: String,
    val date: String,
    val updatedAt: Long,
    @ColumnInfo(defaultValue = "0")
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val yearly: Boolean = false
) {
    /** The first occurrence on or after today. A leap-day event stays on February 29. */
    fun occurrence(today: LocalDate): LocalDate {
        val first = LocalDate.parse(date)
        if (!yearly || first >= today) return first
        return nextAnnualDate(MonthDay.from(first), today)
    }
}

internal fun nextAnnualDate(day: MonthDay, today: LocalDate): LocalDate {
    var year = today.year
    while (!day.isValidYear(year) || day.atYear(year) < today) year++
    return day.atYear(year)
}

@Dao
interface CalendarEventDao {
    @Query("SELECT * FROM calendar_events ORDER BY date, title COLLATE NOCASE")
    fun observeAll(): Flow<List<CalendarEvent>>

    @Query("""
        SELECT title FROM calendar_events
        WHERE date = :day OR (yearly = 1 AND date <= :day AND substr(date, 6) = substr(:day, 6))
        ORDER BY title COLLATE NOCASE LIMIT 3
    """)
    suspend fun titlesForDay(day: String): List<String>

    @Query("SELECT * FROM calendar_events")
    suspend fun getAll(): List<CalendarEvent>

    @Upsert
    suspend fun save(event: CalendarEvent)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM calendar_events")
    suspend fun deleteAll()
}
