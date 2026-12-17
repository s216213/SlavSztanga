package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClubsTest {
    @Test
    fun roleLabelsArePolish() {
        assertEquals("Admin klubu", Clubs.roleLabel("club_admin"))
        assertEquals("Trener", Clubs.roleLabel("coach"))
        assertEquals("Zawodnik", Clubs.roleLabel("athlete"))
    }

    @Test
    fun scopeHintDistinguishesCoachFromClubAdmin() {
        assertTrue(Clubs.scopeHint("coach", canManage = false).contains("tylko swoich"))
        assertTrue(Clubs.scopeHint("club_admin", canManage = true).contains("cały klub"))
    }

    @Test
    fun activeClubFallsBackWhenStoredClubIsGone() {
        assertEquals("b", Clubs.activeClubId(listOf("a", "b"), "b"))
        assertEquals("a", Clubs.activeClubId(listOf("a", "b"), "usuniety"))
        assertNull(Clubs.activeClubId(emptyList(), "a"))
    }
}
