package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AthleteQueueLabelTest {
    @Test
    fun pendingAndConflictCopy() {
        assertNull(SyncLogic.athleteQueueLabel(0, 0))
        assertEquals("Wpis czeka na wysłanie (2)", SyncLogic.athleteQueueLabel(2, 0))
        assertEquals("Serwer ma nowszą wersję — sprawdź konflikt", SyncLogic.athleteQueueLabel(1, 1))
    }
}
