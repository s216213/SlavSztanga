package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionsTest {
    @Test
    fun labelsAndBadgeInPolish() {
        assertEquals("Klub", Sessions.locationLabel("club"))
        assertEquals("Siłownia publiczna", Sessions.locationLabel("public_gym"))
        assertEquals("Klub", Sessions.locationLabel(null))
        assertEquals(
            "Siłownia publiczna · FitPark · 19:30",
            Sessions.badge("public_gym", "FitPark", "19:30"),
        )
        assertEquals("Klub · 15:00", Sessions.badge("club", "", "15:00"))
        assertEquals("Trening własny", Sessions.sessionTypeLabel("own"))
        assertEquals("Czeka na potwierdzenie trenera", Sessions.confirmationLabel("pending"))
        assertNull(Sessions.confirmationLabel("confirmed"))
    }

    @Test
    fun defaultsAndTimeValidation() {
        assertEquals("club", Sessions.defaultSessionType("club"))
        assertEquals("additional", Sessions.defaultSessionType("home"))
        assertTrue(Sessions.validTime(""))
        assertTrue(Sessions.validTime("07:05"))
        assertFalse(Sessions.validTime("24:00"))
        assertFalse(Sessions.validTime("17:60"))
        assertFalse(Sessions.validTime("17"))
    }
}
