package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.petero.droidfish.gamelogic.TextIO

class PgnWriterTest {

    /** The whole tree as one text, to compare two trees. */
    private fun dump(g: GameTree): String = buildString {
        append(g.headers.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}=${it.value}" }).append('\n')
        append(TextIO.toFEN(g.startPosition)).append('\n')
        fun node(n: Node, depth: Int) {
            append("  ".repeat(depth)).append(n.san).append(' ').append(n.nags).append(" <").append(n.commentBefore).append("> <")
                .append(n.commentAfter).append(">\n")
            for (c in n.children) node(c, depth + 1)
        }
        node(g.root, 0)
    }

    /** Links of Lichess broadcasts are not shown, but still written when saving (Patrick 21.11.). */
    @Test fun hiddenHeaders() {
        val g = PgnReader.read("[Event \"E\"]\n[GameURL \"https://lichess.org/x\"]\n\n1. e4 e5 *")
        val shown = PgnWriter.write(g, 0, null, PgnStyle(hiddenHeaders = setOf("GameURL")))
        assertTrue(!shown.contains("GameURL") && shown.contains("[Event"))
        assertTrue(PgnWriter.write(g, 0).contains("GameURL"))
    }

    private fun resource(name: String): String = javaClass.getResource("/$name")!!.readText()

    private fun roundTrip(name: String, expectedGames: Int) {
        val all = PgnReader.readAll(resource(name))
        // Chess960 and other variants are recognised and refused (one such game is in the Lichess file).
        val games = all.filter { g -> g.warnings.none { it.startsWith("Variant not supported") } }
        for (g in all - games.toSet()) assertTrue(g.root.children.isEmpty())
        assertEquals(expectedGames, games.size)
        var moves = 0
        for ((i, g) in games.withIndex()) {
            assertTrue("game $i has warnings: ${g.warnings}", g.warnings.isEmpty())
            for (wrap in intArrayOf(80, 0)) {
                val text = PgnWriter.write(g, wrap)
                val again = PgnReader.read(text)
                assertTrue("game $i after writing: ${again.warnings}", again.warnings.isEmpty())
                // The writer adds the tags of the Seven Tag Roster that are missing.
                val expected = dump(g.also { for (t in listOf("Event", "Site", "Round", "White", "Black")) it.headers.putIfAbsent(t, "?") }
                    .also { it.headers.putIfAbsent("Date", "????.??.??"); it.headers.putIfAbsent("Result", "*") })
                assertEquals("game $i (wrap $wrap)", expected, dump(again))
                // Writing a second time gives the same text.
                assertEquals(text, PgnWriter.write(again, wrap))
            }
            moves += g.mainLine().size
        }
        println("PgnWriterTest: $name, ${games.size} games, $moves main line moves")
    }

    @Test fun fiftyLichessGames() = roundTrip("lichess50.pgn", 50)   // 52 games in the file, 2 of them Chess960

    @Test fun gamesWithVariationsAndArrows() = roundTrip("annotated30.pgn", 30)

    @Test fun layout() {
        val g = PgnReader.read("""
            [White "A \"x\" B"]
            [Black "C\\D"]
            [Result "1-0"]

            {Start} 1.e4! {best} e5 (1...c5 2.Nf3 (2.c3 d5) 2...d6) ({pre} 1...e6 $6) 2.Nf3 Nc6 1-0
        """.trimIndent())
        val text = PgnWriter.write(g, 0)
        val expectedTags = "[Event \"?\"]\n[Site \"?\"]\n[Date \"????.??.??\"]\n[Round \"?\"]\n" +
            "[White \"A \\\"x\\\" B\"]\n[Black \"C\\\\D\"]\n[Result \"1-0\"]\n\n"
        assertEquals(
            expectedTags + "{Start} 1. e4 \$1 {best} 1... e5 (1... c5 2. Nf3 (2. c3 d5) 2... d6) ({pre} 1... e6 \$6) 2. Nf3 Nc6 1-0\n",
            text,
        )
        for (line in PgnWriter.write(g, 30).substringAfter("\n\n").lines()) assertTrue(line, line.length <= 30)
    }

    @Test fun tagValueOnNextLine() {
        val games = PgnReader.readAll("[Event \"a\"]\n[Opening\n\"Sicilian Defense\"]\n\n1. e4 c5 *\n\n[Event \"b\"]\n\n1. d4 *\n")
        assertEquals(2, games.size)
        assertEquals("Sicilian Defense", games[0].header("Opening"))
        assertEquals(listOf("e4", "c5"), games[0].mainLine().map { it.san })
    }

    @Test fun promotionHasEqualsSign() {
        val g = PgnReader.read("[FEN \"8/4P1k1/8/8/8/8/6K1/8 w - - 0 1\"]\n\n1. e8N+ Kf8 *")
        assertEquals(listOf("e8=N+", "Kf8"), g.mainLine().map { it.san })
        assertTrue(PgnWriter.write(g, 0).endsWith("1. e8=N+ Kf8 *\n"))
    }

    @Test fun fenGame() {
        val g = PgnReader.read("[FEN \"1rbr2k1/p4ppB/1pp1p3/8/8/5Q2/q1P1N1PP/3RK3 b - - 0 21\"]\n\n21...Kxh7 22.Qh5+ Kg8 23.Rxd8# *")
        val text = PgnWriter.write(g, 0)
        assertTrue(text, text.contains("[SetUp \"1\"]\n[FEN \"1rbr2k1/p4ppB/1pp1p3/8/8/5Q2/q1P1N1PP/3RK3 b - - 0 21\"]"))
        assertTrue(text, text.endsWith("\n21... Kxh7 22. Qh5+ Kg8 23. Rxd8# *\n"))
    }

    @Test fun commentCommands() {
        val c = CommentData.parse("[%eval 0.17] [%clk 0:03:00] nice [%cal Gd2d4,Rb1c3] [%csl Ye5] [%foo bar] move")
        assertEquals(Eval(0.17, null, null), c.eval)
        assertEquals(180.0, c.clock!!, 0.0)
        assertEquals(listOf(Arrow('G', 11, 27), Arrow('R', 1, 18)), c.arrows)
        assertEquals(listOf(SquareMark('Y', 36)), c.marks)
        assertEquals(listOf("[%foo bar]"), c.unknown)
        assertEquals("nice move", c.text)
        assertEquals("[%eval 0.17] [%clk 0:03:00] [%cal Gd2d4,Rb1c3] [%csl Ye5] [%foo bar] nice move", c.format())

        assertEquals(Eval(null, -3, null), CommentData.parse("[%eval #-3]").eval)
        assertEquals(Eval(0.3, null, 18), CommentData.parse("[%eval 0.3,18]").eval)
        assertEquals("[%eval 0.3,18]", CommentData.parse("[%eval 0.3,18]").format())
        assertEquals("[%eval 0.0]", CommentData.parse("[%eval 0.0]").format())
        assertEquals("[%eval -1.25]", CommentData.parse("[%eval -1.25]").format())
        assertEquals(5.3, CommentData.parse("[%clk 0:00:05.3]").clock!!, 1e-9)
        assertEquals("[%clk 0:00:05.3]", CommentData.parse("[%clk 0:00:05.3]").format())
        assertEquals("[%emt 0:00:12]", CommentData.parse("[%emt 0:00:12]").format())
        assertEquals("[%clk 1:30:56]", CommentData.parse("[%clk 1:30:56]").format())
        // A command that cannot be understood is kept as written.
        val bad = CommentData.parse("[%eval abc] [%cal Gd2] text")
        assertNull(bad.eval)
        assertEquals(listOf("[%eval abc]", "[%cal Gd2]"), bad.unknown)
        assertEquals("plain", CommentData.parse("plain").text)
    }

    /** Every command comment of the Lichess games is understood and written back unchanged. */
    @Test fun commandsOfRealGames() {
        var n = 0
        assertEquals(52, PgnReader.readAll(resource("lichess50.pgn")).size)
        for (g in PgnReader.readAll(resource("lichess50.pgn")) + PgnReader.readAll(resource("annotated30.pgn"))) {
            fun walk(node: Node) {
                if (node.commentAfter.contains("[%")) {
                    val c = CommentData.parse(node.commentAfter)
                    assertTrue(node.commentAfter, c.unknown.isEmpty())
                    // (a line break inside a command, as in "[%emt 0:00:\n04]", is not written back)
                    assertEquals(node.commentAfter.replace(" ", ""), c.format().replace(" ", ""))
                    n++
                }
                node.children.forEach(::walk)
            }
            walk(g.root)
        }
        println("PgnWriterTest: $n comments with commands checked")
        assertTrue(n > 1000)   // (the Chess960 game has no nodes, so none of its comments are counted)
    }
}
