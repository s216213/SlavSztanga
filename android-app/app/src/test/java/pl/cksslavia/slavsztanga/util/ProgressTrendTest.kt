package pl.cksslavia.slavsztanga.util

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressTrendTest {
    @Test
    fun weeklyLoadGroupsMondayToSunday() {
        // 2026-12-14 to poniedziałek, 2026-12-20 niedziela, 2026-12-21 kolejny poniedziałek.
        val weeks = weeklyLoad(
            listOf(
                "2026-12-14" to 1000.0,
                "2026-12-16" to 2000.0,
                "2026-12-20" to 500.0,
                "2026-12-21" to 3000.0,
            ),
        )
        assertEquals(2, weeks.size)
        assertEquals(LocalDate.of(2026, 12, 14), weeks[0].weekStart)
        assertEquals(3500.0, weeks[0].volumeKg, 0.001)
        assertEquals(LocalDate.of(2026, 12, 21), weeks[1].weekStart)
        assertEquals(3000.0, weeks[1].volumeKg, 0.001)
    }

    @Test
    fun weeklyLoadSkipsBadDatesAndKeepsLastWeeks() {
        val sessions = (0 until 12).map { week ->
            LocalDate.of(2026, 1, 5).plusWeeks(week.toLong()).toString() to 100.0
        } + listOf("nie-data" to 999.0)
        val weeks = weeklyLoad(sessions, maxWeeks = 8)
        assertEquals(8, weeks.size)
        assertEquals(LocalDate.of(2026, 2, 2), weeks.first().weekStart)
    }

    @Test
    fun totalTrendNeedsBothLiftsAndNeverDrops() {
        val trend = totalTrend(
            listOf(
                Triple("snatch", "2026-01-10", 80.0),
                Triple("back_squat", "2026-01-12", 140.0),
                Triple("clean_and_jerk", "2026-02-01", 95.0),
                Triple("snatch", "2026-03-01", 84.0),
                Triple("snatch", "2026-03-15", 82.0),
                Triple("clean_and_jerk", "2026-04-01", 98.0),
            ),
        )
        assertEquals(
            listOf(175.0, 179.0, 182.0),
            trend.map { it.totalKg },
        )
        assertEquals(LocalDate.of(2026, 2, 1), trend.first().date)
    }

    @Test
    fun totalTrendCollapsesSameDay() {
        val trend = totalTrend(
            listOf(
                Triple("snatch", "2026-01-10", 80.0),
                Triple("clean_and_jerk", "2026-01-10", 90.0),
                Triple("snatch", "2026-01-10", 82.0),
            ),
        )
        assertEquals(1, trend.size)
        assertEquals(172.0, trend.single().totalKg, 0.001)
    }
}
