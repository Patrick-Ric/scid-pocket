package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Editing the move tree: promote/delete variations, delete moves, assessments (NAGs). */
class GameEditTest {
    private fun game(moves: String) = PgnReader.read("[Event \"t\"]\n\n$moves *\n").also { assertTrue(it.warnings.toString(), it.warnings.isEmpty()) }

    /** Movetext only, on one line. */
    private fun text(g: GameTree) = PgnWriter.write(g, 0).substringAfter("\n\n").trim().removeSuffix("*").trim()

    /** The node reached by the SAN moves, each taken from the children of the previous one. */
    private fun at(g: GameTree, vararg san: String): Node {
        var n = g.root
        for (s in san) n = n.children.first { it.san == s }
        return n
    }

    @Test fun promoteOneLevelAndMakeMainLine() {
        val g = game("1.e4 e5 (1...c5 2.Nf3 (2.c3 d5) 2...d6) 2.Nf3")
        val c3 = at(g, "e4", "c5", "c3")
        assertSame(at(g, "e4", "c5", "c3"), c3.variationStart)
        // first: 2.c3 becomes the main move after 1...c5
        assertTrue(c3.promoteVariation())
        assertEquals("1. e4 e5 (1... c5 2. c3 (2. Nf3 d6) 2... d5) 2. Nf3", text(g))
        // second call: the line climbs further, 1...c5 becomes the main move
        assertTrue(c3.promoteVariation())
        assertTrue(c3.isMainLine)
        assertFalse(c3.promoteVariation())
        assertEquals(listOf("e4", "c5", "c3", "d5"), g.mainLine().map { it.san })
    }

    @Test fun makeMainLineAtOnce() {
        val g = game("1.e4 e5 (1...c5 2.Nf3 (2.c3 d5) 2...d6) 2.Nf3")
        val d5 = at(g, "e4", "c5", "c3", "d5")
        assertTrue(d5.makeMainLine())
        assertTrue(d5.isMainLine)
        assertEquals(listOf("e4", "c5", "c3", "d5"), g.mainLine().map { it.san })
        // nothing is lost: e5 and Nf3 are now variations
        assertEquals(listOf("c5", "e5"), at(g, "e4").children.map { it.san })
        assertEquals(listOf("c3", "Nf3"), at(g, "e4", "c5").children.map { it.san })
        assertFalse(d5.makeMainLine())
    }

    @Test fun deleteVariation() {
        val g = game("1.e4 e5 (1...c5 2.Nf3 (2.c3 d5) 2...d6) 2.Nf3")
        val d5 = at(g, "e4", "c5", "c3", "d5")
        assertSame(at(g, "e4", "c5"), d5.deleteVariation())
        assertEquals(listOf("Nf3"), at(g, "e4", "c5").children.map { it.san })
        assertNull(at(g, "e4", "e5").deleteVariation())          // main line: nothing to delete
        assertSame(at(g, "e4"), at(g, "e4", "c5", "Nf3").deleteVariation())
        assertEquals("1. e4 e5 2. Nf3", text(g))
    }

    @Test fun deleteFromHere() {
        val g = game("1.e4 e5 (1...c5 2.Nf3) 2.Nf3 Nc6 3.Bb5")
        // the main move goes, the variation 1...c5 becomes the main line
        assertSame(at(g, "e4"), at(g, "e4", "e5").deleteFromHere())
        assertEquals("1. e4 c5 2. Nf3", text(g))
        assertNull(g.root.deleteFromHere())
        val h = game("1.e4 e5 2.Nf3 Nc6 3.Bb5")
        at(h, "e4", "e5", "Nf3", "Nc6").deleteFromHere()
        assertEquals("1. e4 e5 2. Nf3", text(h))
    }

    @Test fun nags() {
        val g = game("1.e4 e5")
        val e4 = at(g, "e4")
        Nags.toggle(e4, 14)
        Nags.toggle(e4, 1)
        assertEquals(listOf(1, 14), e4.nags)
        Nags.toggle(e4, 2)                        // "?" replaces "!"
        Nags.toggle(e4, 16)                       // "±" replaces "⩲"
        assertEquals(listOf(2, 16), e4.nags)
        Nags.toggle(e4, 2)                        // the same again: removed
        assertEquals(listOf(16), e4.nags)
        assertEquals("1. e4 \$16 e5", text(g))
    }

    @Test fun displayStyle() {
        val g = game("1.e4 { [%eval 0.3] [%clk 0:05:00] gut } 1...e5 \$2 (1...c5 { Sizilianisch }) 2.Nf3 { [%cal Ge2e4] }")
        fun t(st: PgnStyle) = PgnWriter.write(g, 0, null, st).trim().removeSuffix("*").trim()
        assertEquals("1. e4 {[%eval 0.3] [%clk 0:05:00] gut} 1... e5 \$2 (1... c5 {Sizilianisch}) 2. Nf3 {[%cal Ge2e4]}",
            t(PgnStyle(headers = false)))
        assertEquals("1. e4 {gut} 1... e5? 2. Nf3",
            t(PgnStyle(headers = false, variations = false, evals = false, times = false, marks = false, symbols = true)))
        assertEquals("1. e4 {[%eval 0.3]} 1... e5 \$2 (1... c5) 2. Nf3",
            t(PgnStyle(headers = false, comments = false, times = false, marks = false)))
        // the full text for copying is unchanged
        assertTrue(PgnWriter.write(g).contains("[Event \"t\"]"))
    }
}
