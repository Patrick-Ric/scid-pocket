package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Test
import org.petero.droidfish.book.PolyglotHash
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo
import java.io.File
import java.nio.ByteBuffer

class BookPruneTest {
    private fun bits(uci: String): Int {
        val f = uci[0] - 'a'; val r = uci[1] - '1'; val tf = uci[2] - 'a'; val tr = uci[3] - '1'
        return tf or (tr shl 3) or (f shl 6) or (r shl 9)
    }

    private fun after(vararg moves: String): Position {
        val p = TextIO.readFEN(TextIO.startPosFEN)
        for (m in moves) p.makeMove(TextIO.UCIstringToMove(m), UndoInfo())
        return p
    }

    /** (position, move, weight) -> book file sorted by key as Polyglot wants it. */
    private fun book(entries: List<Triple<Position, String, Int>>): File {
        val f = File.createTempFile("book", ".bin")
        val sorted = entries.map { Triple(PolyglotHash.getHashKey(it.first), bits(it.second), it.third) }
            .sortedWith { a, b -> java.lang.Long.compareUnsigned(a.first, b.first) }
        val buf = ByteBuffer.allocate(16 * sorted.size)
        for ((k, m, w) in sorted) { buf.putLong(k); buf.putShort(m.toShort()); buf.putShort(w.toShort()); buf.putInt(0) }
        f.writeBytes(buf.array())
        return f
    }

    @Test fun keepsHeavyMovesUpToTheDepth() {
        val start = after()
        val input = book(listOf(
            Triple(start, "e2e4", 30), Triple(start, "d2d4", 10),            // d4 too light, but its line counts for the depth
            Triple(after("e2e4"), "e7e5", 40), Triple(after("e2e4"), "c7c5", 25),
            Triple(after("d2d4"), "d7d5", 50),                               // reached only by the light d4: stays
            Triple(after("e2e4", "e7e5"), "g1f3", 99),                       // third half move: beyond 2 plies
        ))
        val out = File.createTempFile("pruned", ".bin")
        val r = BookPrune.prune(input, out, minWeight = 25, maxPlies = 2)
        assertEquals(6, r.entriesIn)
        assertEquals(4, r.entriesOut)
        val b = PolyglotBook(out)
        assertEquals(listOf("e4"), b.moves(start).map { it.san })
        assertEquals(listOf("e5", "c5"), b.moves(after("e2e4")).map { it.san })
        assertEquals(listOf("d5"), b.moves(after("d2d4")).map { it.san })
        assertEquals(emptyList<String>(), b.moves(after("e2e4", "e7e5")).map { it.san })
        input.delete(); out.delete()
    }
}
