package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WeightGoalTest {
    @Test
    fun `prognoza liniowa spadku do celu`() {
        val entries = listOf(
            LocalDate.parse("2026-11-21") to 68.0,
            LocalDate.parse("2026-12-21") to 66.0,
        )
        val forecast = WeightGoal.forecast(entries, 65.0, LocalDate.parse("2026-12-21"))
        assertEquals(-1.0, forecast!!.remainingKg, 0.001)
        assertEquals(LocalDate.parse("2027-01-05"), forecast.etaDate)
    }

    @Test
    fun `trend od celu bez prognozy`() {
        val entries = listOf(
            LocalDate.parse("2026-11-21") to 66.0,
            LocalDate.parse("2026-12-21") to 67.0,
        )
        val forecast = WeightGoal.forecast(entries, 65.0, LocalDate.parse("2026-12-21"))
        assertNull(forecast!!.etaDate)
        assertEquals(-2.0, forecast.remainingKg, 0.001)
    }

    @Test
    fun `zakres miesiaca odcina starsze wpisy`() {
        val entries = listOf(
            LocalDate.parse("2026-09-01") to 70.0,
            LocalDate.parse("2026-12-10") to 66.0,
        )
        assertEquals(1, WeightGoal.filterRange(entries, "1m", LocalDate.parse("2026-12-21")).size)
        assertEquals(2, WeightGoal.filterRange(entries, "all", LocalDate.parse("2026-12-21")).size)
    }
}
