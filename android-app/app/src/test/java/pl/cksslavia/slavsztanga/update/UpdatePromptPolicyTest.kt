package pl.cksslavia.slavsztanga.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePromptPolicyTest {
    @Test
    fun promptKey_includesVersionAndCode() {
        assertEquals("0.10.0@31", UpdatePromptPolicy.promptKey("0.10.0", 31))
        assertEquals("code:31", UpdatePromptPolicy.promptKey("  ", 31))
    }

    @Test
    fun shouldShow_respectsSnoozeUntilANewerBuild() {
        val now = 1_000_000L
        assertTrue(UpdatePromptPolicy.shouldShow("0.10.0@31", snoozedKey = null, snoozeUntilMs = 0, nowMs = now))
        assertFalse(
            UpdatePromptPolicy.shouldShow(
                "0.10.0@31",
                snoozedKey = "0.10.0@31",
                snoozeUntilMs = now + 1,
                nowMs = now,
            ),
        )
        assertTrue(
            UpdatePromptPolicy.shouldShow(
                "0.10.0@31",
                snoozedKey = "0.10.0@31",
                snoozeUntilMs = now,
                nowMs = now,
            ),
        )
        assertTrue(
            UpdatePromptPolicy.shouldShow(
                "0.11.0@32",
                snoozedKey = "0.10.0@31",
                snoozeUntilMs = now + UpdatePromptPolicy.SNOOZE_MS,
                nowMs = now,
            ),
        )
        assertFalse(UpdatePromptPolicy.shouldShow("", snoozedKey = null, snoozeUntilMs = 0, nowMs = now))
    }
}
