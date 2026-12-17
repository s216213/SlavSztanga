package pl.cksslavia.slavsztanga.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class WidgetTextTest {
    private val today = LocalDate.of(2026, 12, 17)

    @Test
    fun `odliczanie do zawodow po polsku`() {
        assertEquals("Zawody dzisiaj!", WidgetText.countdown("2026-12-17", today))
        assertEquals("Zawody jutro", WidgetText.countdown("2026-12-18T08:00:00Z", today))
        assertEquals("Zawody za 3 dni", WidgetText.countdown("2026-12-20", today))
        assertEquals("Zawody za 30 dni", WidgetText.countdown("2027-01-16", today))
        assertNull(WidgetText.countdown("2026-12-16", today))
        assertNull(WidgetText.countdown(null, today))
        assertNull(WidgetText.countdown("nie-data", today))
    }

    @Test
    fun `podsumowanie planu na dzis`() {
        assertEquals("Brak zajęć na dziś", WidgetText.planSummary(null, emptyList()))
        assertEquals(
            "Dzień A\nRwanie · Przysiad",
            WidgetText.planSummary("Dzień A", listOf("Rwanie", "Przysiad")),
        )
        assertEquals(
            "Dzień B\nA · B · C +2",
            WidgetText.planSummary("Dzień B", listOf("A", "B", "C", "D", "E")),
        )
    }
}
