package pl.cksslavia.slavsztanga.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayStoreTest {
    @Test
    fun listingUris_useApplicationPackage() {
        assertEquals(
            "market://details?id=pl.cksslavia.slavsztanga",
            PlayStore.marketUri("pl.cksslavia.slavsztanga"),
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=pl.cksslavia.slavsztanga.trener",
            PlayStore.webUri("pl.cksslavia.slavsztanga.trener"),
        )
    }

    @Test
    fun clientHealth_newerWhenBelowMinOrLatest() {
        val health = ClientHealth(minCode = 29, latestCode = 40, version = "1.6.7")
        assertTrue(health.newerThan(28))
        assertTrue(health.updateRequired(28))
        assertTrue(health.newerThan(39))
        assertTrue(health.updateAvailable(39))
        assertFalse(health.newerThan(40))
        assertFalse(health.newerThan(41))
    }
}
