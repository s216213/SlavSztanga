package pl.cksslavia.slavsztanga.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun isNewer_comparesSemverParts() {
        assertTrue(AppUpdater.isNewer("0.1.1", "0.1.0"))
        assertTrue(AppUpdater.isNewer("0.2.0", "0.1.9"))
        assertTrue(AppUpdater.isNewer("1.0.0", "0.9.9"))
        assertFalse(AppUpdater.isNewer("0.1.0", "0.1.0"))
        assertFalse(AppUpdater.isNewer("0.1.0", "0.1.1"))
    }

    @Test
    fun releaseNotesExcerpt_stripsMarkdownAndCuts() {
        assertNull(AppUpdater.releaseNotesExcerpt(null))
        assertNull(AppUpdater.releaseNotesExcerpt("  \n"))
        assertEquals(
            "Plan treningowy\nLepsze powiadomienia",
            AppUpdater.releaseNotesExcerpt("## Plan treningowy\n\n**Lepsze** powiadomienia"),
        )
        assertEquals(
            "Opis zmiany i kod",
            AppUpdater.releaseNotesExcerpt("[Opis zmiany](https://example.com) i `kod`"),
        )
        val long = "a".repeat(300)
        val cut = AppUpdater.releaseNotesExcerpt(long, maxChars = 20)
        assertEquals(21, cut?.length)
        assertTrue(cut!!.endsWith("…"))
    }
}
