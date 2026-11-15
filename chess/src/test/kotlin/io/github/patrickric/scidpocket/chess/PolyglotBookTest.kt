package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.petero.droidfish.book.PolyglotHash
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo
import java.io.File

class PolyglotBookTest {
    private fun after(vararg uci: String): Position {
        val pos = TextIO.readFEN(TextIO.startPosFEN)
        for (u in uci) pos.makeMove(TextIO.UCIstringToMove(u), UndoInfo())
        return pos
    }

    /** The test keys of the Polyglot book format description (Michel Van den Bergh). */
    @Test fun keysOfTheSpecification() {
        assertEquals("463b96181691fc9c", java.lang.Long.toHexString(PolyglotHash.getHashKey(after())).padStart(16, '0'))
        assertEquals("823c9b50fd114196", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("e2e4"))))
        assertEquals("756b94461c50fb0", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("e2e4", "d7d5"))))
        assertEquals("662fafb965db29d4", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("e2e4", "d7d5", "e4e5"))))
        assertEquals("22a48b5a8e47ff78", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("e2e4", "d7d5", "e4e5", "f7f5"))))
        assertEquals("652a607ca3f242c1", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("e2e4", "d7d5", "e4e5", "f7f5", "e1e2"))))
        assertEquals("fdd303c946bdd9", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("e2e4", "d7d5", "e4e5", "f7f5", "e1e2", "e8f7"))))
        assertEquals("3c8123ea7b067637", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("a2a4", "b7b5", "h2h4", "b5b4", "c2c4"))))
        assertEquals("5c3f9b829b279560", java.lang.Long.toHexString(PolyglotHash.getHashKey(after("a2a4", "b7b5", "h2h4", "b5b4", "c2c4", "b4c3", "a1a3"))))
    }

    /** gm2600.bin of Scid vs PC: the start position has book moves, all legal, shares add up to 1. */
    @Test fun scidBook() {
        val book = PolyglotBook(File(javaClass.getResource("/books/gm2600.bin")!!.toURI()))
        val start = book.moves(after())
        assertTrue(start.isNotEmpty())
        assertTrue(start.any { it.san == "e4" } && start.any { it.san == "d4" })
        assertEquals(1.0, start.sumOf { it.share }, 1e-9)
        println("gm2600 start: " + start.joinToString { "${it.san} ${it.weight}" })
        // a castling move in the book is turned into the move of the rules (e1g1)
        val ruy = after("e2e4", "e7e5", "g1f3", "b8c6", "f1b5", "a7a6", "b5a4", "g8f6")
        val moves = book.moves(ruy)
        println("gm2600 Ruy Lopez: " + moves.joinToString { "${it.san} ${it.weight}" })
        assertTrue(moves.any { it.san == "O-O" })
    }
}
