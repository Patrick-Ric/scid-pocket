package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EcoTest {
    private val table by lazy {
        val f = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "app/src/main/assets/eco/scid.eco") }.first { it.exists() }
        Eco.parse(f.readText())
    }

    @Test fun readsTheWholeFile() {
        // 10.360 entries; transpositions share a position, so fewer keys
        assertTrue("${table.size}", table.size in 9000..10360)
    }

    @Test fun najdorfAndTranspositions() {
        val g = PgnReader.read("[Event \"t\"]\n\n1.e4 c5 2.Nf3 d6 3.d4 cxd4 4.Nxd4 Nf6 5.Nc3 a6 6.Bg5 *\n")
        val end = g.mainLine().last()
        val e = Eco.lookup(table, g, end)!!
        assertTrue(e.toString(), e.code.startsWith("B9") && e.name.contains("Najdorf"))
        // after the first move: King's pawn
        assertEquals("B00", Eco.lookup(table, g, g.mainLine().first())!!.code.take(3))
        // an unknown move later keeps the last named position
        val h = PgnReader.read("[Event \"t\"]\n\n1.e4 c5 2.Nf3 d6 3.d4 cxd4 4.Nxd4 Nf6 5.Nc3 a6 6.Bg5 e6 7.f4 h6 8.Bh4 Qb6 9.a3 Nc6 10.Nb3 *\n")
        assertTrue(Eco.lookup(table, h, h.mainLine().last())!!.name.contains("Najdorf"))
    }
}
