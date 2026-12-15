package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun parsesCommaDecimal() {
        assertEquals(62.5, parseKg("62,5")!!, 0.001)
        assertEquals(62.0, parseKg("62,")!!, 0.001)
        assertEquals(0.5, parseKg(",5")!!, 0.001)
    }

    @Test
    fun emptyOrGarbageParsesToNull() {
        assertNull(parseKg(""))
        assertNull(parseKg("  "))
        assertNull(parseKg("abc"))
        assertNull(parseKg("NaN"))
    }

    @Test
    fun sanitizeKeepsOneSeparatorAndAllowsClearing() {
        assertEquals("", sanitizeDecimalInput(""))
        assertEquals("62,5", sanitizeDecimalInput("62.5"))
        assertEquals("62,5", sanitizeDecimalInput("62,5,5"))
        assertEquals("625", sanitizeDecimalInput("6a2b5"))
    }

    @Test
    fun formatsKgForInput() {
        assertEquals("60", formatKgInput(60.0))
        assertEquals("62,5", formatKgInput(62.5))
        assertEquals("62,25", formatKgInput(62.25))
    }
}
