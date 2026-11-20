package io.github.patrickric.scidpocket

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The answer of the Lichess masters explorer for 1.e4 as it came on 20.11.2026 (src/test/resources/masters). */
@RunWith(RobolectricTestRunner::class)
class MastersExplorerTest {
    @Test fun answerToTreeAndBack() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val json = JSONObject(javaClass.getResource("/masters/after-e4.json")!!.readText())
        val compact = MastersExplorer.encode(json)
        val r = MastersExplorer.decode(fen, compact)
        val c5 = r.tree.moves.first()
        assertEquals("c5", c5.san)
        assertEquals(194269, c5.whiteWins)
        assertEquals(273851, c5.draws)
        assertEquals(159166, c5.blackWins)
        assertEquals(2396, c5.averageElo)
        // the total of the position is the sum of its moves (as the tree of a base)
        assertEquals(r.tree.moves.sumOf { it.total }, r.tree.total)
        assertEquals(listOf("c5", "e5", "e6"), r.tree.moves.take(3).map { it.san })
        // best games: the newest first, as Lichess sends them
        val g = r.games.first()
        assertEquals("bjSF8DMw", g.id)
        assertEquals("Nakamura, Hi", g.white)
        assertEquals("Carlsen, M.", g.black)
        assertEquals(2839, g.blackElo)
        assertEquals("½-½", g.resultText)
        assertEquals(2025, g.year)
        assertTrue(r.games.size >= 5)
        // one cache entry per position, whatever the move counters say
        assertEquals(MastersExplorer.key(fen), MastersExplorer.key(fen.replace(" 0 1", " 3 17")))
    }
}
