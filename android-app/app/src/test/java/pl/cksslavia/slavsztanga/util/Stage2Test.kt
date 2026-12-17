package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage2Test {
    @Test
    fun platesWithAndWithoutCollars() {
        assertEquals(listOf(25.0, 15.0), platesPerSide(100.0, 20.0, 0.0).platesPerSide)
        val withCollars = platesPerSide(84.0, 20.0, 2.5)
        assertEquals(listOf(25.0, 2.5, 2.0), withCollars.platesPerSide)
        assertTrue(withCollars.exact)
        val odd = platesPerSide(84.5, 20.0, 2.5)
        assertEquals(84.0, odd.loadedKg, 0.0)
        assertEquals(0.5, odd.remainderKg, 0.0)
        assertFalse(odd.exact)
        assertTrue(platesPerSide(15.0, 15.0, 0.0).platesPerSide.isEmpty())
    }

    @Test
    fun readinessScoreAndAlerts() {
        assertEquals(100, readinessScore(8.0, 5, 1, 1).score)
        val bad = readinessScore(4.5, 2, 4, 5)
        assertTrue(bad.alert)
        assertEquals(3, bad.reasons.size)
        assertFalse(readinessScore(5.0, 3, 3, 3).alert)
    }
}
