package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ReportTest {
    @Test
    fun `opcje miesięcy - bieżący pierwszy, polskie nazwy`() {
        val options = monthOptions(3, LocalDate.of(2026, 12, 17))
        assertEquals(
            listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11), YearMonth.of(2026, 10)),
            options,
        )
        assertEquals("grudzień 2026", monthLabel(options[0]))
        assertEquals("styczeń 2027", monthLabel(YearMonth.of(2027, 1)))
    }

    @Test
    fun `etykiety zmian i procentów`() {
        assertEquals("+4 kg w miesiącu", deltaLabel(4.0, " kg"))
        assertEquals("−0,4 kg w miesiącu", deltaLabel(-0.4, " kg"))
        assertEquals("bez zmian kg", deltaLabel(0.0, " kg"))
        assertEquals("—", deltaLabel(null, " kg"))
        assertEquals("92%", percentLabel(0.916))
        assertEquals("—", percentLabel(null))
    }
}
