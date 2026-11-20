package io.github.patrickric.scidpocket.uci

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Runs against the PC build of Stockfish (tools/build-engines.sh host). Skipped if it is not there. */
class UciEngineTest {
    private val binary = File("../engines/build/host/stockfish")

    private fun engine(): UciEngine {
        assumeTrue("no host engine, run tools/build-engines.sh host", binary.canExecute())
        return UciEngine(listOf(binary.absolutePath)).also { it.start() }
    }

    @Test fun optionsAreParsed() {
        val o = UciEngine.parseOption("option name Skill Level type spin default 20 min 0 max 20")!!
        assertEquals(UciOption("Skill Level", "spin", "20", 0, 20), o)
        val c = UciEngine.parseOption("option name Style type combo default Normal var Solid var Normal var Very Risky")!!
        assertEquals(listOf("Solid", "Normal", "Very Risky"), c.choices)
        assertEquals("", UciEngine.parseOption("option name SyzygyPath type string default <empty>")!!.default)
        val e = engine()
        try {
            assertTrue(e.name.startsWith("Stockfish"))
            assertEquals("spin", e.options["MultiPV"]!!.type)
            assertEquals("check", e.options["UCI_LimitStrength"]!!.type)
        } finally { e.quit() }
    }

    @Test fun fixedSearchGivesBestMoveAndLines() {
        val e = engine()
        try {
            val done = CountDownLatch(1)
            var best: String? = null
            var last: SearchInfo? = null
            // Mate in one: Qxf7#
            e.search(SearchRequest(1, "fen r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", "depth 8", multiPv = 3,
                onDone = { m, info -> best = m; last = info; done.countDown() }))
            assertTrue(done.await(20, TimeUnit.SECONDS))
            assertEquals("h5f7", best)
            assertEquals(3, last!!.lines.size)
            assertEquals(listOf(1, 2, 3), last!!.lines.map { it.multiPv })
            assertEquals(1, last!!.best!!.mate)
        } finally { e.quit() }
    }

    /** Jumping quickly through positions: only results of the newest position are handed out. */
    @Test fun replacedSearchesStaySilent() {
        val e = engine()
        try {
            val newest = AtomicInteger(0)
            val stale = Collections.synchronizedList(ArrayList<String>())
            val cancelledDone = AtomicInteger(0)
            val moves = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6", "e1g1", "f8e7")
            val gotLast = CountDownLatch(1)
            for (round in 0 until 30) {
                val id = round + 1
                val n = round % (moves.size + 1)
                // The first move of every line must be legal in the position of this request.
                val pos = TextIO.readFEN(TextIO.startPosFEN)
                for (m in moves.take(n)) pos.makeMove(TextIO.UCIstringToMove(m), UndoInfo())
                val legal = MoveGen.instance.legalMoves(pos).map { TextIO.moveToUCIString(it) }.toSet()
                e.search(SearchRequest(id, "startpos moves " + moves.take(n).joinToString(" "), "infinite", multiPv = 2,
                    onInfo = { info ->
                        // once search() of a newer request has returned, no info of an older one may come
                        // (before 20.11.2026 "newest" was set before search(): an info of the old search in
                        // that gap is still right, the test failed now and then without a fault)
                        if (info.requestId < newest.get()) stale.add("info of ${info.requestId} while ${newest.get()} is newest")
                        for (l in info.lines) if (l.moves[0] !in legal) stale.add("request $id: move ${l.moves[0]} is not legal here")
                        if (info.requestId == 30 && info.depth >= 6) gotLast.countDown()
                    },
                    onDone = { m, _ -> if (m == null) cancelledDone.incrementAndGet() }))
                newest.set(id)
                Thread.sleep(if (round % 4 == 0) 40 else 3)
            }
            assertTrue("the last search must deliver", gotLast.await(20, TimeUnit.SECONDS))
            assertTrue(stale.toString(), stale.isEmpty())
            assertEquals(29, cancelledDone.get())
            // stop() ends the search with a best move
            val done = CountDownLatch(1)
            var best: String? = null
            e.search(SearchRequest(99, "startpos", "infinite", onDone = { m, _ -> best = m; done.countDown() }))
            Thread.sleep(200)
            e.stop()
            assertTrue(done.await(5, TimeUnit.SECONDS))
            assertNotNull(best)
        } finally { e.quit() }
    }

    @Test fun optionsApplyAndEngineEnds() {
        val e = engine()
        val died = CountDownLatch(1)
        e.onDied = { died.countDown() }
        e.setOption("Threads", "2")
        e.setOption("Hash", "32")
        val done = CountDownLatch(1)
        var info: SearchInfo? = null
        e.search(SearchRequest(1, "startpos", "nodes 20000", onDone = { _, i -> info = i; done.countDown() }))
        assertTrue(done.await(20, TimeUnit.SECONDS))
        assertTrue(info!!.nodes >= 10000)
        e.quit()
        Thread.sleep(1800)
        assertFalse(e.isAlive)
        assertEquals("quit is not a crash", 1L, died.count)
        var answer: String? = "x"
        e.search(SearchRequest(2, "startpos", onDone = { m, _ -> answer = m }))
        assertNull(answer)
    }
}
