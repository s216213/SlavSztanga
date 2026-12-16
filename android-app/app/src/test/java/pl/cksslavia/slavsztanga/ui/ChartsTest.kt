package pl.cksslavia.slavsztanga.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class ChartsTest {
    @Test
    fun heatmapaKonczySieBiezacymTygodniem() {
        // Środa 2026-12-16: ostatni tydzień pon 14.12 – nd 20.12.
        val today = LocalDate.of(2026, 12, 16)
        val marks = mapOf(
            LocalDate.of(2026, 12, 14) to HeatmapDay.PRESENT,
            LocalDate.of(2026, 12, 16) to HeatmapDay.LATE,
        )
        val cells = heatmapCells(marks, today, weeks = 26)
        assertEquals(26, cells.size)
        assertTrue(cells.all { it.size == 7 })
        assertEquals(DayOfWeek.MONDAY, cells.first().first().first.dayOfWeek)
        val lastWeek = cells.last()
        assertEquals(LocalDate.of(2026, 12, 14), lastWeek[0].first)
        assertEquals(HeatmapDay.PRESENT, lastWeek[0].second)
        assertEquals(HeatmapDay.NONE, lastWeek[1].second)
        assertEquals(HeatmapDay.LATE, lastWeek[2].second)
        // Przyszłe dni bieżącego tygodnia nie udają nieobecności.
        assertEquals(HeatmapDay.FUTURE, lastWeek[3].second)
        assertEquals(HeatmapDay.FUTURE, lastWeek[6].second)
    }

    private fun assertTrue(value: Boolean) = org.junit.Assert.assertTrue(value)
}
