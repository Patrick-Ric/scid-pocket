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

    @Test fun keepsMovesWithAShareUpToTheDepth() {
        val start = after()
        val input = book(listOf(
            Triple(start, "e2e4", 6), Triple(start, "d2d4", 3), Triple(start, "b2b3", 1),   // 60 %, 30 %, 10 %
            Triple(after("e2e4"), "e7e5", 2), Triple(after("e2e4"), "c7c5", 2), Triple(after("e2e4"), "e7e6", 1),
            Triple(after("b2b3"), "e7e5", 1),                                // small weight, but 100 % here: stays
            Triple(after("d2d4"), "d7d5", 1), Triple(after("d2d4"), "g8f6", 1), Triple(after("d2d4"), "e7e6", 1),
            Triple(after("d2d4"), "c7c5", 1), Triple(after("d2d4"), "g7g6", 1),          // 20 % each: the first top move stays
            Triple(after("e2e4", "e7e5"), "g1f3", 99),                       // third half move: beyond 2 plies
        ))
        val out = File.createTempFile("pruned", ".bin")
        val r = BookPrune.prune(input, out, minSharePercent = 25, maxPlies = 2)
        assertEquals(13, r.entriesIn)
        val b = PolyglotBook(out)
        assertEquals(listOf("e4", "d4"), b.moves(start).map { it.san })
        assertEquals(listOf("e5", "c5"), b.moves(after("e2e4")).map { it.san })
        assertEquals(listOf("e5"), b.moves(after("b2b3")).map { it.san })
        assertEquals(5, b.moves(after("d2d4")).size)                      // all have the top weight 1
        assertEquals(emptyList<String>(), b.moves(after("e2e4", "e7e5")).map { it.san })
        assertEquals(10, r.entriesOut)
        input.delete(); out.delete()
    }
}
