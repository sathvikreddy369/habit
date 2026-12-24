package com.habit1.app.ui

import com.habit1.app.data.local.db.CalendarEvent
import java.time.LocalDate
import java.time.MonthDay
import com.habit1.app.data.local.db.nextAnnualDate
import java.time.ZoneId
import com.habit1.app.platform.network.LeetCodeSyncScheduler
import org.junit.Assert.assertEquals
import org.junit.Test

class EventsAndTimerTest {
    @Test
    fun yearlyPickerUsesNextValidDateWithoutChoosingAYear() {
        val today = LocalDate.of(2026, 12, 24)
        assertEquals(today, nextAnnualDate(MonthDay.of(12, 24), today))
        assertEquals(LocalDate.of(2027, 3, 7), nextAnnualDate(MonthDay.of(3, 7), today))
        assertEquals(LocalDate.of(2028, 2, 29), nextAnnualDate(MonthDay.of(2, 29), today))
    }

    @Test
    fun yearlyEventsReturnOnTheirAnniversary() {
        val birthday = CalendarEvent("1", "Birthday", "2020-01-01", 1, yearly = true)
        val day = LocalDate.of(2027, 1, 1)
        assertEquals(listOf(birthday), eventsForToday(listOf(birthday), day.minusDays(1)))
        assertEquals(listOf(birthday), eventsForToday(listOf(birthday), day))
        assertEquals(emptyList<CalendarEvent>(), eventsForToday(listOf(birthday), day.plusDays(1)))
        val leap = birthday.copy(date = "2024-02-29")
        assertEquals(LocalDate.of(2028, 2, 29), leap.occurrence(day))
    }

    @Test
    fun morningCheckUsesLocalTimeAndRunsOnceAfterReconnection() {
        val zone = ZoneId.of("Asia/Kolkata")
        val day = LocalDate.of(2026, 12, 24)
        val due = day.atTime(5, 45).atZone(zone).toInstant().toEpochMilli()
        val online = due + 3_600_000
        assertEquals(due, LeetCodeSyncScheduler.nextCheckMillis(due - 1, null, zone))
        assertEquals(online, LeetCodeSyncScheduler.nextCheckMillis(online, null, zone))
        assertEquals(due + 86_400_000, LeetCodeSyncScheduler.nextCheckMillis(online, online, zone))
    }

    @Test
    fun eventAppearsOnlyOnTheDayBeforeAndItsDateAcrossNewYear() {
        val event = CalendarEvent("1", "Birthday", "2027-01-01", 1)
        val date = LocalDate.parse(event.date)
        val events = listOf(event)
        assertEquals(emptyList<CalendarEvent>(), eventsForToday(events, date.minusDays(2)))
        assertEquals(events, eventsForToday(events, date.minusDays(1)))
        assertEquals(events, eventsForToday(events, date))
        assertEquals(emptyList<CalendarEvent>(), eventsForToday(events, date.plusDays(1)))
    }

    @Test
    fun pausedTimeIsExcludedAndElapsedTimeSurvivesLongGaps() {
        val paused = Timer().toggle(1000).toggle(61_000)
        assertEquals(60_000L, paused.elapsed(900_000))
        assertEquals(1_560_000L, paused.toggle(900_000).elapsed(2_400_000))
    }
}
