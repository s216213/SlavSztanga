package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kolejka offline i konflikty (1.4.0): klasyfikacja błędów i pasek stanu. */
class SyncLogicTest {
    @Test
    fun httpClassification() {
        assertEquals(SyncDecision.DONE, SyncLogic.classifyHttp(200))
        assertEquals(SyncDecision.RETRY, SyncLogic.classifyHttp(500))
        assertEquals(SyncDecision.RETRY, SyncLogic.classifyHttp(429))
        assertEquals(SyncDecision.RETRY, SyncLogic.classifyHttp(408))
        assertEquals(SyncDecision.CONFLICT, SyncLogic.classifyHttp(409))
        assertEquals(SyncDecision.PERMANENT, SyncLogic.classifyHttp(422))
        assertEquals(SyncDecision.PERMANENT, SyncLogic.classifyHttp(403))
    }

    @Test
    fun syncResultCodes() {
        // Wpis zawodnika zawsze dochodzi: zniknięte przypisanie = trening wolny.
        assertEquals(SyncDecision.RESEND_FREE, SyncLogic.classifySyncCode("assignment_gone"))
        assertEquals(SyncDecision.CONFLICT, SyncLogic.classifySyncCode("conflict"))
        assertEquals(SyncDecision.PERMANENT, SyncLogic.classifySyncCode("validation"))
        assertEquals(SyncDecision.DONE, SyncLogic.classifySyncCode(null))
    }

    @Test
    fun statusLabelStates() {
        assertNull(SyncLogic.statusLabel(online = true, pending = 0, conflicts = 0, updatedLabel = "14:32"))
        assertEquals(
            "Tryb offline · dane z 14:32 · czeka na wysłanie: 2",
            SyncLogic.statusLabel(online = false, pending = 2, conflicts = 0, updatedLabel = "14:32"),
        )
        assertEquals(
            "Tryb offline",
            SyncLogic.statusLabel(online = false, pending = 0, conflicts = 0, updatedLabel = null),
        )
        assertEquals(
            "Synchronizacja: czeka na wysłanie: 1",
            SyncLogic.statusLabel(online = true, pending = 1, conflicts = 0, updatedLabel = null),
        )
        assertTrue(
            SyncLogic.statusLabel(online = true, pending = 1, conflicts = 1, updatedLabel = null)!!
                .startsWith("Konflikt zapisu"),
        )
    }

    @Test
    fun blockedEntriesWaitForManualDelete() {
        // Uszkodzony/odrzucony wpis nie wysyła się sam w kółko.
        assertTrue(SyncLogic.isBlockedError("invalid:Uszkodzony wpis"))
        assertTrue(SyncLogic.isBlockedError("conflict:Plan zmienił się"))
        assertTrue(SyncLogic.isBlockedError("Serwer odrzucił wpis"))
        assertFalse(SyncLogic.isBlockedError(null))
        assertFalse(SyncLogic.isBlockedError(""))
        assertTrue(SyncLogic.isInvalidError("invalid:Uszkodzony wpis"))
        assertEquals("Uszkodzony wpis", SyncLogic.errorLabel("invalid:Uszkodzony wpis"))
        assertEquals("Plan zmienił się", SyncLogic.errorLabel("conflict:Plan zmienił się"))
        assertEquals("Wpis treningu", SyncLogic.kindLabel("log"))
        assertEquals("Przypisanie planu", SyncLogic.kindLabel("plan_assign"))
    }

    @Test
    fun cacheOnlyForOwner() {
        assertTrue(SyncLogic.cacheVisible("u1", "u1"))
        assertFalse(SyncLogic.cacheVisible("u1", "u2"))
        assertFalse(SyncLogic.cacheVisible(null, "u1"))
        assertFalse(SyncLogic.cacheVisible("u1", null))
        assertTrue(SyncLogic.isConflictError("conflict:Plan zmienił się"))
        assertFalse(SyncLogic.isConflictError("Serwer odrzucił wpis"))
        assertFalse(SyncLogic.isConflictError(null))
    }
}
