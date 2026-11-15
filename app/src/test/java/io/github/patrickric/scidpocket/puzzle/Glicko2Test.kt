package io.github.patrickric.scidpocket.puzzle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Glicko2Test {
    /** The worked example of Glickman's paper "Example of the Glicko-2 system": 1464.06, 151.52, 0.05999. */
    @Test fun paperExample() {
        val r = Glicko2.update(
            Glicko(1500.0, 200.0, 0.06),
            listOf(Glicko2.Result(1400.0, 30.0, 1.0), Glicko2.Result(1550.0, 100.0, 0.0), Glicko2.Result(1700.0, 300.0, 0.0)),
            tau = 0.5, minDeviation = 0.0, maxDeviation = 1000.0,
        )
        assertEquals(1464.06, r.rating, 0.01)
        assertEquals(151.52, r.deviation, 0.01)
        assertEquals(0.05999, r.volatility, 0.00001)
    }

    @Test fun puzzleWinAndLoss() {
        val start = Glicko2.START
        val won = Glicko2.update(start, listOf(Glicko2.Result(1500.0, 80.0, 1.0)))
        val lost = Glicko2.update(start, listOf(Glicko2.Result(1500.0, 80.0, 0.0)))
        assertTrue(won.rating > 1500 && lost.rating < 1500)
        assertTrue("new players move fast", won.rating - 1500 > 100)
        val settled = Glicko(1500.0, 60.0, 0.06)
        val small = Glicko2.update(settled, listOf(Glicko2.Result(1500.0, 80.0, 1.0)))
        assertTrue("settled players move slowly", small.rating - 1500 in 2.0..15.0)
    }
}
