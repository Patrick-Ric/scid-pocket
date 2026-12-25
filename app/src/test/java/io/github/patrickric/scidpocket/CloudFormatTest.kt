package io.github.patrickric.scidpocket

import org.junit.Assert.assertEquals
import org.junit.Test
import org.petero.droidfish.gamelogic.TextIO

/** Answers as the servers sent them on 15.11.2026 (shortened). */
class CloudFormatTest {
    private val afterE4 = TextIO.readFEN("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1")

    @Test fun chessdb() {
        val data = "move:b8c6,score:-1,rank:2,note:! (30-11),winrate:1.73,drawrate:96.40,lossrate:1.87|move:a7a6,score:-10,rank:0,note:? (00-00),winrate:1.00,drawrate:90.00,lossrate:9.00"
        val stored = CloudFormat.parseChessdb(data)
        assertEquals("{b8c6 -1 2 49.93} {a7a6 -10 0 46.00}", stored)
        val lines = CloudFormat.chessdbLines(afterE4, stored)
        // Black to move: shown for White, like the tree
        assertEquals(listOf("Nc6", "a6"), lines.map { it.san })
        assertEquals(listOf("+0.01", "+0.10"), lines.map { it.score })
        assertEquals(listOf("!", "?"), lines.map { it.mark })
    }

    @Test fun scidCacheLine() {
        // first line of books/cloud.dat of Scid vs PC (old meaning of winrate)
        val lines = CloudFormat.chessdbLines(TextIO.readFEN(TextIO.startPosFEN), "{e2e4 1 2 50.08} {d2d4 0 1 50.00} {g2g4 -206 0 34.88}")
        assertEquals(listOf("e4", "d4", "g4"), lines.map { it.san })
        assertEquals("-2.06", lines[2].score)
    }

    /** Review F9: damaged cache lines (a brace without its end) must not throw. */
    @Test fun damagedTclList() {
        assertEquals(listOf(""), CloudFormat.tclList("{"))
        assertEquals(listOf("e2e4 1 2"), CloudFormat.tclList("{e2e4 1 2"))
        assertEquals(emptyList<Any>(), CloudFormat.chessdbLines(TextIO.readFEN(TextIO.startPosFEN), "{"))
        assertEquals(emptyList<Any>(), CloudFormat.lichessLines(TextIO.readFEN(TextIO.startPosFEN), "{{e2e4"))
    }

    @Test fun lichess() {
        val data = """{"fen":"x","knodes":119133,"depth":60,"pvs":[{"moves":"e7e5 g1f3 b8c6 f1b5 g8f6 e1h1 f6e4","cp":22},{"moves":"c7c6 d2d4","mate":-3}]}"""
        val stored = CloudFormat.parseLichess(data)
        assertEquals("{{e7e5 g1f3 b8c6 f1b5 g8f6 e1g1 f6e4} 22 60} {{c7c6 d2d4} #-3 60}", stored)
        val lines = CloudFormat.lichessLines(afterE4, stored)
        assertEquals(listOf("e5", "c6"), lines.map { it.san })
        assertEquals("+0.22", lines[0].score)
        assertEquals("#-3", lines[1].score)
        assertEquals(true, lines[0].pv.contains("O-O"))
    }
}
