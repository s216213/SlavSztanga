package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AthleteGroupsTest {
    @Test
    fun `nazwy grup glowna pierwsza bez duplikatow`() {
        assertEquals(
            listOf("Cały klub", "65 kg"),
            AthleteGroups.names(listOf("Cały klub", "65 kg", "65 kg"), "Cały klub"),
        )
        assertEquals("Cały klub · 65 kg", AthleteGroups.label(listOf("Cały klub", "65 kg"), null))
    }

    @Test
    fun `stara odpowiedz API tylko z grupa glowna`() {
        assertEquals(listOf("Seniorzy"), AthleteGroups.names(null, "Seniorzy"))
        assertNull(AthleteGroups.label(null, null))
        assertNull(AthleteGroups.label(emptyList(), ""))
    }

    @Test
    fun `toggle multi-wyboru zachowuje kolejnosc`() {
        assertEquals(listOf("a"), AthleteGroups.toggle(emptyList(), "a"))
        assertEquals(listOf("a", "b"), AthleteGroups.toggle(listOf("a"), "b"))
        assertEquals(listOf("b"), AthleteGroups.toggle(listOf("a", "b"), "a"))
    }
}
