package pl.cksslavia.slavsztanga.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionGateTest {
    @Test
    fun `starszy kod niz minimalny wymaga aktualizacji`() {
        assertTrue(VersionGate.updateRequired(installedCode = 28, minCode = 29))
        assertFalse(VersionGate.updateRequired(installedCode = 29, minCode = 29))
        assertFalse(VersionGate.updateRequired(installedCode = 30, minCode = 29))
        // Brak informacji z serwera nigdy nie blokuje aplikacji.
        assertFalse(VersionGate.updateRequired(installedCode = 28, minCode = 0))
        assertFalse(VersionGate.updateRequired(installedCode = 0, minCode = 29))
    }

    @Test
    fun `minimalny kod czytany osobno dla kazdej aplikacji`() {
        val health = """
            {"status":"ok","min_client":{
              "athlete_android_version_code":29,
              "trainer_android_version_code":31}}
        """.trimIndent()
        assertEquals(29L, VersionGate.minCodeFromHealth(health, trainerApp = false))
        assertEquals(31L, VersionGate.minCodeFromHealth(health, trainerApp = true))
        assertNull(VersionGate.minCodeFromHealth("{}", trainerApp = false))
        assertNull(VersionGate.minCodeFromHealth("nie-json", trainerApp = true))
    }

    @Test
    fun `najnowszy kod i wersja platformy sa osobno od minimum`() {
        val health = """
            {"status":"ok","version":"0.10.0","min_client":{
              "athlete_android_version_code":29,
              "trainer_android_version_code":29},
             "latest_client":{
              "athlete_android_version_code":31,
              "trainer_android_version_code":34}}
        """.trimIndent()
        assertEquals(29L, VersionGate.minCodeFromHealth(health, trainerApp = false))
        assertEquals(31L, VersionGate.latestCodeFromHealth(health, trainerApp = false))
        assertEquals(34L, VersionGate.latestCodeFromHealth(health, trainerApp = true))
        assertEquals("0.10.0", VersionGate.platformVersionFromHealth(health))
        assertNull(VersionGate.platformVersionFromHealth("{}"))
        assertTrue(VersionGate.updateAvailable(installedCode = 29, latestCode = 31))
        assertFalse(VersionGate.updateAvailable(installedCode = 31, latestCode = 31))
        assertFalse(VersionGate.updateAvailable(installedCode = 32, latestCode = 31))
        assertFalse(VersionGate.updateAvailable(installedCode = 0, latestCode = 31))
        assertFalse(VersionGate.updateAvailable(installedCode = 29, latestCode = 0))
    }
}
