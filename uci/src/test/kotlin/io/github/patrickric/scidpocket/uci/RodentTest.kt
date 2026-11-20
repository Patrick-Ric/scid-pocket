package io.github.patrickric.scidpocket.uci

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Rodent IV, the second engine (PC build from tools/build-engines.sh rodent). It finds its
 * personalities through RODENT4HOME, as the app starts it on the phone. Skipped if it is not there.
 */
class RodentTest {
    private val binary = File("../engines/build/host/rodent")
    private val home = File("../engines/build/host/rodent-home")

    private fun engine(): UciEngine {
        assumeTrue("no host Rodent, run tools/build-engines.sh rodent", binary.canExecute() && File(home, "personalities/basic.ini").isFile)
        // without its book (the tests that want it switch it on): a book move has no score
        return UciEngine(listOf(binary.absolutePath), env = mapOf("RODENT4HOME" to home.absolutePath + "/"))
            .also { it.start(); it.setOption("UseBook", "false") }
    }

    private fun scoreOf(e: UciEngine, fen: String): Int {
        val done = CountDownLatch(1)
        var last: SearchInfo? = null
        e.search(SearchRequest(1, "fen $fen", "depth 6", multiPv = 1, onDone = { _, info -> last = info; done.countDown() }))
        assertTrue(done.await(20, TimeUnit.SECONDS))
        return last!!.best!!.cp!!
    }

    @Test fun personalitiesAndStrength() {
        val e = engine()
        try {
            assertTrue(e.name, e.name.startsWith("Rodent IV"))
            val p = e.options["Personality"]!!
            assertEquals("combo", p.type)
            assertEquals("---", p.default)
            // the names from basic.ini, Bosboom without ".txt" (tools/rodent-scidpocket.patch)
            assertTrue(p.choices.containsAll(listOf("Tal", "Morphy", "Karpov", "Bosboom")))
            val elo = e.options["UCI_Elo"]!!
            assertEquals(800L, elo.min)
            assertEquals(2800L, elo.max)

            // a personality changes the evaluation: Tal values attack and material differently
            val fen = "r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq - 3 3"
            e.setOption("UCI_LimitStrength", "false")
            val plain = scoreOf(e, fen)
            e.setOption("Personality", "Tal")
            e.clearHash()
            val tal = scoreOf(e, fen)
            assertNotEquals("Tal evaluates like plain Rodent", plain, tal)
            // "---" (none) brings back Rodent's own values
            e.setOption("Personality", "---")
            e.clearHash()
            assertEquals(plain, scoreOf(e, fen))
        } finally { e.quit() }
    }

    /** With one thread Rodent gives all requested lines (the app uses one thread for more than one line). */
    @Test fun threeLinesWithOneThread() {
        val e = engine()
        try {
            e.setOption("UCI_LimitStrength", "false")
            e.setOption("Threads", "1")
            val done = CountDownLatch(1)
            var last: SearchInfo? = null
            e.search(SearchRequest(1, "startpos", "depth 10", multiPv = 3, onDone = { _, info -> last = info; done.countDown() }))
            assertTrue(done.await(20, TimeUnit.SECONDS))
            assertEquals(listOf(1, 2, 3), last!!.lines.map { it.multiPv })
            assertEquals(3, last!!.lines.map { it.moves[0] }.toSet().size)
        } finally { e.quit() }
    }

    /**
     * Rodent's order of lines at a change of depth (seen on the PC, 20.11.2026): e2e4 comes as
     * line 2 of depth 12 while line 3 of depth 11 still is e2e4. A small script plays the engine.
     */
    @Test fun noMoveTwiceWhenLinesAreReordered() {
        val script = File.createTempFile("fake-uci", ".sh")
        script.writeText("""#!/bin/sh
while read cmd; do
  case "${'$'}cmd" in
    uci) echo "id name Fake"; echo "uciok";;
    isready) echo "readyok";;
    go*) echo "info depth 11 multipv 1 score cp 30 pv g1f3"
         echo "info depth 11 multipv 2 score cp 20 pv d2d4"
         echo "info depth 11 multipv 3 score cp 10 pv e2e4"
         echo "info depth 12 multipv 1 score cp 30 pv g1f3"
         echo "info depth 12 multipv 2 score cp 25 pv e2e4"
         echo "bestmove g1f3";;
    quit) exit 0;;
  esac
done
""")
        script.setExecutable(true)
        val e = UciEngine(listOf(script.absolutePath)).also { it.start() }
        try {
            val done = CountDownLatch(1)
            var last: SearchInfo? = null
            e.search(SearchRequest(1, "startpos", "depth 12", multiPv = 3, onDone = { _, info -> last = info; done.countDown() }))
            assertTrue(done.await(10, TimeUnit.SECONDS))
            assertEquals(listOf("g1f3", "e2e4"), last!!.lines.map { it.moves[0] })
        } finally { e.quit(); script.delete() }
    }

    /** The shortened book of Tal (players/ph-tal2.bin): after 1.e4 e5 2.Nf3 at once Nc6, not after 3 s of search. */
    @Test fun bookOfThePersonality() {
        assumeTrue("no shortened books, run tools/build-engines.sh rodent", File(home, "books/players/ph-tal2.bin").isFile)
        val e = engine()
        try {
            e.setOption("Personality", "Tal")
            e.setOption("UseBook", "true")
            val done = CountDownLatch(1)
            var best: String? = null
            val t0 = System.currentTimeMillis()
            e.search(SearchRequest(1, "startpos moves e2e4 e7e5 g1f3", "movetime 3000", multiPv = 1, onDone = { m, _ -> best = m; done.countDown() }))
            assertTrue(done.await(10, TimeUnit.SECONDS))
            assertEquals("b8c6", best)
            assertTrue("book move took ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < 1500)
        } finally { e.quit() }
    }
}
