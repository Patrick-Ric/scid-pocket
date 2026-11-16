package io.github.patrickric.scidpocket.chess.analysis

import io.github.patrickric.scidpocket.chess.PgnReader
import io.github.patrickric.scidpocket.chess.annotation
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class MoveTimesTest {
    @Test fun incrementAndAddedTimeFromTag() {
        // 90 min + 30 s, 30 min added after move 40: White's clock goes up at move 41
        val clocks = listOf(5400.0, 5400.0, 5380.0, 5410.0, 5350.0, 5300.0)
        assertEquals(listOf(31.0, 31.0, 50.0, 20.0, 60.0, 140.0), MoveTimes.fromClocks(clocks, "40/5400+30:1800+30"))
        // a jump of 30 minutes plus increment is the added time, not a negative move time
        val jump = listOf(100.0, 100.0, 1920.0, 90.0)
        assertEquals(listOf(31.0, 31.0, 10.0, 40.0), MoveTimes.fromClocks(jump, "40/5400+30:1800+30"))
    }

    @Test fun missingClock() {
        // Black's clock is missing at the second move: that move and Black's next move are unknown
        val clocks = listOf(5400.0, 5400.0, 5380.0, null, 5350.0, 5300.0, 5340.0, 5290.0)
        assertEquals(listOf(31.0, 31.0, 50.0, null, 60.0, null, 40.0, 40.0), MoveTimes.fromClocks(clocks, "40/5400+30:1800+30"))
    }

    @Test fun guessedIncrement() {
        // every move about 2 s faster than the increment of 10 s
        val clocks = (0 until 12).map { 300.0 + (it / 2) * 8.0 }
        assertEquals(10, MoveTimes.guessIncrement(clocks))
    }

    /**
     * Patrick's 2199 broadcast games from the Scid vs PC patch: the same move times as the Tcl code
     * (data/expected.txt, whole seconds). Skipped where the files are not there.
     */
    @Test fun sameAsScidVsPcPatch() {
        val dir = File("/home/pg/Projekte/scid-bench/timegraph2/data")
        assumeTrue(File(dir, "expected.txt").exists())
        val expected = File(dir, "expected.txt").readLines()
        val texts = File(dir, "all.pgn").readText().split("\n[Event ").mapIndexed { i, t -> if (i == 0) t else "[Event $t" }
        assertEquals(expected.size, texts.size)
        var same = 0
        val wrong = ArrayList<Int>()
        for ((i, t) in texts.withIndex()) {
            val g = PgnReader.read(t)
            val nodes = g.mainLine()
            val clocks = nodes.map { it.annotation.clock }
            val want = expected[i].trim().split(' ').filter { it.isNotEmpty() }.map { it.toInt() }
            // The comparison list puts all clocks of a game together, also across a missing [%clk];
            // the algorithm is checked on exactly that (the app leaves the moves at a gap empty).
            val all = clocks.filterNotNull()
            val got = if (all.size > 1) MoveTimes.fromClocks(all, g.header("TimeControl")).map { it!!.toInt() } else emptyList()
            if (got == want) same++ else wrong.add(i)
        }
        println("MoveTimes: $same of ${texts.size} games the same; different: ${wrong.take(20)}")
        assertEquals("games with other move times than Scid vs PC: ${wrong.take(20)}", texts.size, same)
    }
}
