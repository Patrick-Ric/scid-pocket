package io.github.patrickric.scidpocket.chess

import io.github.patrickric.scidpocket.chess.analysis.Analysis
import io.github.patrickric.scidpocket.chess.analysis.Judgement
import io.github.patrickric.scidpocket.chess.analysis.Score
import io.github.patrickric.scidpocket.chess.analysis.TrafficLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Compares the Kotlin formulas with values produced by the Tcl code of Scid vs PC (tools/gen-tl-table.tcl). */
class AnalysisTest {
    private val table = javaClass.getResource("/scid-formulas.txt")!!.readText().lines().filter { it.isNotEmpty() }.map { it.split(' ') }

    @Test fun evalColours() {
        val rows = table.filter { it[0] == "eval" }
        assertTrue(rows.size > 150)
        for (r in rows) assertEquals("eval ${r[1]}", r[2], String.format("#%06x", TrafficLight.evalColor(r[1].toDouble())))
    }

    @Test fun dropColours() {
        val rows = table.filter { it[0] == "drop" }
        assertTrue(rows.size > 100)
        for (r in rows) {
            val drop = r[1].toDouble()
            assertEquals("drop ${r[1]}", r[2].toDouble(), TrafficLight.dropToEval(drop), 1e-6)
            assertEquals("drop ${r[1]}", r[3], String.format("#%06x", TrafficLight.dropColor(drop, 0)))
        }
        assertEquals(TrafficLight.MAGENTA, TrafficLight.dropColor(0.0, -3))
        assertEquals(TrafficLight.evalColor(5.0), TrafficLight.dropColor(9.0, 2))
    }

    @Test fun accuracy() {
        val rows = table.filter { it[0] == "acc" }
        assertEquals(40, rows.size)
        for ((i, r) in rows.withIndex()) {
            val scores = r[2].split(',').map { if (it == "-") null else it.toDouble() }
            val (w, b) = Analysis.gameAccuracy(scores, r[1] == "1")
            for ((ours, theirs) in listOf(w to r[3], b to r[4])) {
                if (theirs == "-") assertNull("game $i", ours) else assertEquals("game $i", theirs.toDouble(), ours!!, 1e-5)
            }
        }
    }

    @Test fun labelsAndJudgements() {
        assertEquals("0.3", TrafficLight.tenth(0.32))
        assertEquals("-1.2", TrafficLight.tenth(-1.19))
        assertEquals("2", TrafficLight.tenth(2.04))
        assertEquals("M7", TrafficLight.mateLabel(7))
        assertEquals("-M99", TrafficLight.mateLabel(-140))
        assertEquals("+", TrafficLight.diffLabel(true, 0.0))
        assertEquals("4", TrafficLight.diffLabel(false, 0.43))
        assertEquals(50.0, Analysis.winPercent(0.0), 1e-9)
        assertNull(Analysis.judge(Score(0.2), Score(0.1), true))
        assertEquals(Judgement.Blunder, Analysis.judge(Score(0.0), Score(-5.0), true))
        assertEquals(Judgement.Blunder, Analysis.judge(Score(0.0), Score(5.0), false))
        assertNull(Analysis.judge(Score(0.0), Score(5.0), true))
        assertEquals(Judgement.Inaccuracy, Analysis.judge(Score(0.0), Score(-0.7), true))
        assertEquals(Judgement.Blunder, Analysis.judge(Score(3.0), Score(0.0, mate = -4), true))
    }
}
