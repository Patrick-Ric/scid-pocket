package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.petero.droidfish.gamelogic.TextIO

class PgnReaderTest {
    @Test fun tagsAndMainLine() {
        val g = PgnReader.read("""
            [Event "Test \"quoted\" event"]
            [White "A, B"]
            [Result "1-0"]

            1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 1-0
        """.trimIndent())
        assertEquals("Test \"quoted\" event", g.header("Event"))
        assertEquals("A, B", g.header("White"))
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6", "Bb5", "a6"), g.mainLine().map { it.san })
        assertTrue(g.warnings.isEmpty())
    }

    @Test fun variationsCommentsNags() {
        val g = PgnReader.read("""
            [Event "?"]

            {Start} 1.e4! {best by test} e5?! (1...c5 {Sicilian} 2.Nf3 (2.c3 d5) 2...d6) 2.Nf3 $1 Nc6 *
        """.trimIndent())
        assertEquals("Start", g.root.commentAfter)
        val e4 = g.root.children[0]
        assertEquals(listOf(1), e4.nags)
        assertEquals("best by test", e4.commentAfter)
        assertEquals(2, e4.children.size)
        val e5 = e4.children[0]
        assertEquals(listOf(6), e5.nags)
        val c5 = e4.children[1]
        assertEquals("c5", c5.san)
        assertEquals("Sicilian", c5.commentAfter)
        assertEquals(2, c5.children.size)                 // 2.Nf3 and 2.c3
        assertEquals("c3", c5.children[1].san)
        assertEquals("d5", c5.children[1].children[0].san)
        assertEquals("d6", c5.children[0].children[0].san)
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6"), g.mainLine().map { it.san })
        assertEquals(listOf(1), g.mainLine()[2].nags)
        assertEquals("1...", g.moveNumber(c5))
        assertEquals("2.", g.moveNumber(c5.children[1]))
        assertTrue(g.warnings.isEmpty())
    }

    @Test fun puzzleFromFenWithBlackToMove() {
        val g = PgnReader.read("""
            [Event " mate mateIn2 middlegame short "]
            [WhiteElo "1375"]
            [PuzzleId "jJqOA"]
            [FEN "1rbr2k1/p4ppB/1pp1p3/8/8/5Q2/q1P1N1PP/3RK3 b - - 0 21"]

            21...Kxh7 22.Qh5+ Kg8 23.Rxd8# *
        """.trimIndent())
        assertEquals(listOf("Kxh7", "Qh5+", "Kg8", "Rxd8#"), g.mainLine().map { it.san })
        assertEquals("21...", g.moveNumber(g.mainLine()[0]))
        assertEquals("22.", g.moveNumber(g.mainLine()[1]))
        val end = g.positionAt(g.mainLine().last())
        assertEquals("1rbR2k1/p4pp1/1pp1p3/7Q/8/8/q1P1N1PP/4K3 b - - 0 23", TextIO.toFEN(end))
    }

    @Test fun lichessCommentsStayInText() {
        val g = PgnReader.read("""
            1. e4 { [%eval 0.17] [%clk 0:03:00] } 1... c5 { [%eval 0.25] [%clk 0:03:00] }
            2. Nf3 { [%cal Gd2d4,Rb1c3] [%csl Ye5] } 0-1
        """.trimIndent())
        val ml = g.mainLine()
        assertEquals("[%eval 0.17] [%clk 0:03:00]", ml[0].commentAfter)
        assertEquals("[%cal Gd2d4,Rb1c3] [%csl Ye5]", ml[2].commentAfter)
    }

    @Test fun badMoveEndsOnlyItsLine() {
        val g = PgnReader.read("1. e4 e5 (1... c5 2. Zz9 Nc6) 2. Nf3 Nc6 *")
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6"), g.mainLine().map { it.san })
        assertEquals(1, g.warnings.size)
        assertEquals("c5", g.root.children[0].children[1].san)
        assertEquals(0, g.root.children[0].children[1].children.size)
    }

    @Test fun castlingWithZerosAndSemicolonComment() {
        val g = PgnReader.read("1.e4 e5 2.Nf3 Nc6 3.Bc4 Bc5 4.0-0 ; castles\nNf6 1/2-1/2")
        val ml = g.mainLine()
        assertEquals("O-O", ml[6].san)
        assertEquals("castles", ml[6].commentAfter)
        assertEquals("Nf6", ml[7].san)
    }

    /** Review F11: after a null move the en passant square of the move before is gone (as in Position.makeMove). */
    @Test fun nullMoveClearsEnPassant() {
        val g = PgnReader.read("1. e4 d5 2. e5 f5 3. -- exf6 *")
        assertEquals(listOf("e4", "d5", "e5", "f5", "--"), g.mainLine().map { it.san })
        assertTrue(g.warnings.toString(), g.warnings.any { it.contains("exf6") })
        // a real en passant capture right after the double step still works
        assertEquals("exf6", PgnReader.read("1. e4 d5 2. e5 f5 3. exf6 *").mainLine().last().san)
    }

    /** Review F14: "[%eval NaN]" is no score (the score bar threw on it); the command stays in the comment. */
    @Test fun evalNaNIsNoScore() {
        for (bad in listOf("NaN", "Infinity", "-Infinity")) {
            val c = CommentData.parse("[%eval $bad] good move")
            assertEquals(null, c.eval)
            assertEquals(listOf("[%eval $bad]"), c.unknown)
            assertEquals("[%eval $bad] good move", c.format())
        }
        assertEquals(0.35, CommentData.parse("[%eval 0.35]").eval!!.pawns!!, 1e-9)
        for (bad in listOf("0:00:NaN", "Infinity", "1:Infinity")) {
            assertEquals(null, CommentData.parse("[%clk $bad]").clock)
            assertEquals(null, CommentData.parse("[%emt $bad]").moveTime)
        }
        assertEquals(65.5, CommentData.parse("[%clk 0:01:05.5]").clock!!, 1e-9)
    }
}
