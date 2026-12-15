package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Test

class WeightTest {
    @Test
    fun plusOneStep() {
        assertEquals(62.5, adjustKg(60.0, 1), 0.001)
    }

    @Test
    fun twoStepsDown() {
        assertEquals(55.0, adjustKg(60.0, -2), 0.001)
    }

    @Test
    fun doesNotGoBelowZero() {
        assertEquals(0.0, adjustKg(2.0, -1), 0.001)
    }
}
