package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AuthInputTest {
    @Test
    fun passwordTrimsPastedWhitespaceButKeepsCase() {
        assertEquals("AbC123xYz9", normalizePasswordInput("  AbC123xYz9\n"))
        assertEquals("AbC123xYz9", normalizePasswordInput("AbC123xYz9"))
    }

    @Test
    fun loginTrimsAndLowercases() {
        assertEquals("jan.kowalski", normalizeLoginInput("  Jan.Kowalski "))
    }
}
