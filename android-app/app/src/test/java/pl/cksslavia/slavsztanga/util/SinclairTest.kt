package pl.cksslavia.slavsztanga.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Wartości kontrolne policzone wzorem backendu (`rules/core.rs`,
 * współczynniki 2025–2028) — kalkulator ma dawać te same punkty co ranking.
 */
class SinclairTest {
    @Test
    fun menPointsMatchBackendFormula() {
        // 182 kg dwuboju przy 65 kg masy: współczynnik 1.4746… -> 268.384 pkt.
        assertEquals(1.4746352513748124, Sinclair.coefficient(65.0, SinclairSex.Male), 1e-12)
        assertEquals(268.384, Sinclair.points(182.0, 65.0, SinclairSex.Male)!!, 0.001)
    }

    @Test
    fun womenPointsMatchBackendFormula() {
        assertEquals(201.612, Sinclair.points(150.0, 60.0, SinclairSex.Female)!!, 0.001)
    }

    @Test
    fun coefficientIsOneAtOrAboveLimitWeight() {
        assertEquals(1.0, Sinclair.coefficient(201.159, SinclairSex.Male), 0.0)
        assertEquals(1.0, Sinclair.coefficient(250.0, SinclairSex.Male), 0.0)
        assertEquals(1.0, Sinclair.coefficient(163.918, SinclairSex.Female), 0.0)
        assertEquals(300.0, Sinclair.points(300.0, 250.0, SinclairSex.Male)!!, 0.001)
    }

    @Test
    fun invalidInputGivesNoPoints() {
        assertNull(Sinclair.points(182.0, 0.0, SinclairSex.Male))
        assertNull(Sinclair.points(0.0, 65.0, SinclairSex.Male))
        assertNull(Sinclair.points(-10.0, 65.0, SinclairSex.Female))
        assertTrue(Sinclair.scenarios(182.0, 0.0, SinclairSex.Male).isEmpty())
    }

    @Test
    fun totalFromSnatchAndCleanWinsOverManualTotal() {
        assertEquals(182.0, Sinclair.effectiveTotal(84.0, 98.0, 150.0)!!, 0.001)
        assertEquals(150.0, Sinclair.effectiveTotal(84.0, null, 150.0)!!, 0.001)
        assertEquals(150.0, Sinclair.effectiveTotal(null, null, 150.0)!!, 0.001)
        assertNull(Sinclair.effectiveTotal(84.0, null, null))
        assertNull(Sinclair.effectiveTotal(null, null, 0.0))
    }

    @Test
    fun scenariosShowPointDeltas() {
        val scenarios = Sinclair.scenarios(182.0, 65.0, SinclairSex.Male)
        assertEquals(4, scenarios.size)
        assertEquals(275.757, scenarios[0].points, 0.001)
        assertEquals(7.373, scenarios[0].deltaPoints, 0.001)
        assertEquals(283.13, scenarios[1].points, 0.001)
        assertEquals(274.295, scenarios[2].points, 0.001)
        assertEquals(262.922, scenarios[3].points, 0.001)
        assertEquals(-5.462, scenarios[3].deltaPoints, 0.001)
    }
}
