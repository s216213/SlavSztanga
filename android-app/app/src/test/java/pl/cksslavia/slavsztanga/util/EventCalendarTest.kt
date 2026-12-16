package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.cksslavia.slavsztanga.data.SportEvent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class EventCalendarTest {
    private fun event(
        id: String,
        startsAt: String,
        kind: String = "competition",
        status: String = "published",
    ) = SportEvent(id = id, name = id, kind = kind, startsAt = startsAt, status = status)

    @Test
    fun monthGridStartsOnMondayAndHas42Days() {
        // Grudzień 2026: 1 grudnia to wtorek, siatka zaczyna się 30 listopada (poniedziałek).
        val grid = EventCalendar.monthGrid(YearMonth.of(2026, 12))
        assertEquals(42, grid.size)
        assertEquals(LocalDate.of(2026, 11, 30), grid.first())
        assertEquals(DayOfWeek.MONDAY, grid.first().dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, grid.last().dayOfWeek)
        assertTrue(grid.contains(LocalDate.of(2026, 12, 1)))
        assertTrue(grid.contains(LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun monthGridFebruaryLeapYear() {
        val grid = EventCalendar.monthGrid(YearMonth.of(2028, 2))
        assertEquals(42, grid.size)
        assertTrue(grid.contains(LocalDate.of(2028, 2, 29)))
        assertEquals(DayOfWeek.MONDAY, grid.first().dayOfWeek)
    }

    @Test
    fun eventsByDayUsesWarsawTimezone() {
        // 23:30 UTC = 00:30 następnego dnia w Warszawie (zima, UTC+1).
        val late = event("late", "2026-12-16T23:30:00Z")
        val morning = event("morning", "2026-12-17T08:00:00Z")
        val byDay = EventCalendar.eventsByDay(listOf(morning, late))
        assertEquals(
            listOf("late", "morning"),
            byDay[LocalDate.of(2026, 12, 17)]?.map { it.id },
        )
        assertEquals(
            listOf("late", "morning"),
            EventCalendar.eventsOnDay(listOf(morning, late), LocalDate.of(2026, 12, 17))
                .map { it.id },
        )
        assertTrue(EventCalendar.eventsOnDay(listOf(late), LocalDate.of(2026, 12, 16)).isEmpty())
    }

    @Test
    fun kindsOnDayDeduplicatesInStableOrder() {
        val events = listOf(
            event("a", "2026-12-17T08:00:00Z", kind = "medical"),
            event("b", "2026-12-17T09:00:00Z", kind = "competition"),
            event("c", "2026-12-17T10:00:00Z", kind = "competition"),
            event("d", "2026-12-17T11:00:00Z", kind = "other"),
        )
        assertEquals(
            listOf("competition", "medical", "other"),
            EventCalendar.kindsOnDay(events),
        )
    }

    @Test
    fun upcomingSkipsPastAndCancelled() {
        val today = LocalDate.of(2026, 12, 16)
        val events = listOf(
            event("past", "2026-12-15T10:00:00Z"),
            event("today", "2026-12-16T10:00:00Z"),
            event("cancelled", "2026-12-20T10:00:00Z", status = "cancelled"),
            event("future", "2026-12-18T10:00:00Z"),
            event("draft", "2026-12-19T10:00:00Z", status = "draft"),
        )
        assertEquals(
            listOf("today", "future", "draft"),
            EventCalendar.upcoming(events, today).map { it.id },
        )
        assertEquals(
            listOf("past"),
            EventCalendar.past(events, today).map { it.id },
        )
    }
}
