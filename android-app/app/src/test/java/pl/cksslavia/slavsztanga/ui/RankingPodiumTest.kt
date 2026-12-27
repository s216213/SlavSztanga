package pl.cksslavia.slavsztanga.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RankingPodiumTest {
    @Test
    fun podiumUkrytePrzyMniejNizTrzechSklasyfikowanych() {
        assertFalse(showRankingPodium(0))
        assertFalse(showRankingPodium(1))
        assertFalse(showRankingPodium(2))
    }

    @Test
    fun podiumWidoczneOdTrzechSklasyfikowanych() {
        assertTrue(showRankingPodium(3))
        assertTrue(showRankingPodium(10))
    }
}
