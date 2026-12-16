package pl.cksslavia.slavsztanga.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test
    fun trenerDomyslnieCiemny() {
        assertEquals(ThemeMode.DARK, defaultThemeMode(trainerApp = true))
        assertTrue(resolveDarkTheme(defaultThemeMode(trainerApp = true), systemDark = false))
    }

    @Test
    fun zawodnikDomyslnieSystemowy() {
        assertEquals(ThemeMode.SYSTEM, defaultThemeMode(trainerApp = false))
        assertTrue(resolveDarkTheme(defaultThemeMode(trainerApp = false), systemDark = true))
        assertFalse(resolveDarkTheme(defaultThemeMode(trainerApp = false), systemDark = false))
    }

    @Test
    fun jawnyWyborWygrywaZSystemem() {
        assertTrue(resolveDarkTheme(ThemeMode.DARK, systemDark = false))
        assertFalse(resolveDarkTheme(ThemeMode.LIGHT, systemDark = true))
    }

    @Test
    fun zapisIOdczytWyboru() {
        ThemeMode.entries.forEach { mode ->
            assertEquals(mode, ThemeMode.fromStorage(mode.storageValue))
        }
    }

    @Test
    fun brakLubNieznanyZapisToBrakWyboru() {
        assertNull(ThemeMode.fromStorage(null))
        assertNull(ThemeMode.fromStorage(""))
        assertNull(ThemeMode.fromStorage("limonka"))
    }
}
