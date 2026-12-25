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

    /** Lichess Games without a token does not ask Lichess at all, it asks for the token (as Scid vs PC). */
    @Test fun gamesNeedAToken() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = app.getSharedPreferences("explorer-test", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val x = MastersExplorer(app, prefs, kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
        val a = kotlinx.coroutines.runBlocking { x.lookup(ExplorerSource.Games, fen, online = true) }
        assertEquals(ExplorerProblem.NeedsToken, a.problem)
        // Masters offline and not cached (a position no one plays): missing, not a token problem
        val odd = "rnbqkbnr/pppppppp/8/8/8/P6P/1PPPPPP1/RNBQKBNR b KQkq - 0 2"
        val b = kotlinx.coroutines.runBlocking { x.lookup(ExplorerSource.Masters, odd, online = false) }
        assertEquals(ExplorerProblem.Missing, b.problem)
        // the start position comes with the app (assets/books/explorer.dat, tools/prefill-explorer.py): also offline
        val c = kotlinx.coroutines.runBlocking { x.lookup(ExplorerSource.Masters, fen, online = false) }
        assertEquals(null, c.problem)
        assertEquals(listOf("e4", "d4"), c.result!!.tree.moves.take(2).map { it.san })
        assertEquals("the bundled positions are not counted as own cache", 0, x.cacheCount)
        // filter: a group never becomes empty
        x.changeFilter(emptySet(), setOf(2000))
        assertEquals(MastersExplorer.DEFAULT_SPEEDS, x.speeds)
        x.changeToken("  lip_abc  ")
        assertEquals("lip_abc", x.token)
    }

    /** Patrick 20.11.: from a million on only four digits and M or G. */
    @Test fun shortNumbers() {
        val de = java.util.Locale.GERMANY
        assertEquals("997.412", io.github.patrickric.scidpocket.ui.shortCount(997_412, de))
        assertEquals("1,234M", io.github.patrickric.scidpocket.ui.shortCount(1_234_567, de))
        assertEquals("2,997M", io.github.patrickric.scidpocket.ui.shortCount(2_997_412, de))
        assertEquals("692,1M", io.github.patrickric.scidpocket.ui.shortCount(692_113_648, de))
        assertEquals("1,240G", io.github.patrickric.scidpocket.ui.shortCount(1_240_584_121, de))
        assertEquals("1.234M", io.github.patrickric.scidpocket.ui.shortCount(1_234_567, java.util.Locale.US))
    }

    /** Review F10: Lichess Games with all filters counts billions of games in the start position. */
    @Test fun billionsOfGames() {
        val json = org.json.JSONObject("""{"moves":[{"san":"e4","white":3400000000,"draws":300000000,"black":3100000000,"averageRating":1650},
            {"san":"d4","white":1500000000,"draws":200000000,"black":1300000000,"averageRating":1700}],"topGames":[]}""")
        val r = MastersExplorer.decode("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -", MastersExplorer.encode(json))
        org.junit.Assert.assertEquals(listOf("e4", "d4"), r.tree.moves.map { it.san })
        org.junit.Assert.assertEquals(6_800_000_000L, r.tree.moves[0].total)
        org.junit.Assert.assertEquals(9_800_000_000L, r.tree.total)
        org.junit.Assert.assertEquals(52.2, r.tree.moves[0].whiteScore, 0.1)
        org.junit.Assert.assertEquals(53.3, r.tree.moves[1].whiteScore, 0.1)
        org.junit.Assert.assertEquals(1650, r.tree.moves[0].averageElo)
    }
}
