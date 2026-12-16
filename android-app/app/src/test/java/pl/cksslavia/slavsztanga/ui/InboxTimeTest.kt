package pl.cksslavia.slavsztanga.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class InboxTimeTest {
    private val now: Instant = Instant.parse("2026-12-16T15:00:00Z")

    @Test
    fun relativeTimePolish() {
        assertEquals("przed chwilą", relativeTimePl("2026-12-16T14:59:40Z", now))
        assertEquals("5 min temu", relativeTimePl("2026-12-16T14:55:00Z", now))
        assertEquals("dziś 13:44", relativeTimePl("2026-12-16T12:44:00Z", now))
        assertEquals("wczoraj 15:44", relativeTimePl("2026-12-15T14:44:00Z", now))
    }
}
