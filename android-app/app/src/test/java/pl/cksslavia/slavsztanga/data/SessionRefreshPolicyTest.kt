package pl.cksslavia.slavsztanga.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRefreshPolicyTest {
    @Test
    fun definitiveRejectionClearsSession() {
        assertTrue(SessionRefreshPolicy.shouldClearSession(401))
        assertTrue(SessionRefreshPolicy.shouldClearSession(403))
    }

    @Test
    fun transientErrorsKeepSession() {
        // Deploy/restart backendu, limit zapytań i błędy sieci nie mogą
        // wylogowywać użytkownika po aktualizacji aplikacji.
        assertFalse(SessionRefreshPolicy.shouldClearSession(429))
        assertFalse(SessionRefreshPolicy.shouldClearSession(500))
        assertFalse(SessionRefreshPolicy.shouldClearSession(502))
        assertFalse(SessionRefreshPolicy.shouldClearSession(503))
    }
}
