package io.github.patrickric.scidpocket

import io.github.patrickric.scidpocket.chess.PolyglotBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo
import java.io.File

/** The entry "Rodent (Tal)" of the book panel finds the books Rodent uses (tools/build-engines.sh rodent). */
class RodentBooksTest {
    private val home = File(System.getProperty("scidpocket.rodentHome") ?: "")

    @Test fun booksOfAPersonality() {
        assumeTrue("no Rodent folder, run tools/build-engines.sh rodent", File(home, "books/players/ph-tal2.bin").isFile)
        val tal = RodentBooks.of(home, "Tal")
        assertEquals("Rodent (Tal)", tal.label)
        assertEquals("ph-tal2.bin", tal.guide!!.name)
        assertEquals("_31to80.bin", tal.main!!.name)
        val pos = TextIO.readFEN(TextIO.startPosFEN).also { it.makeMove(TextIO.UCIstringToMove("e2e4"), UndoInfo()) }
        assertEquals(listOf("c5"), PolyglotBook(tal.guide!!).moves(pos).map { it.san })
        // without personality: Rodent's own two books
        val none = RodentBooks.of(home, "---")
        assertEquals("Rodent", none.label)
        assertTrue(none.guide!!.isFile && none.guide!!.name == "guide.bin")
        assertTrue(none.main!!.isFile && none.main!!.name == "rodent.bin")
        // Bosboom: alias without ".txt" since tools/rodent-scidpocket.patch, file bosboom.txt
        assertEquals("bn-bosboom.bin", RodentBooks.of(home, "Bosboom").guide!!.name)
    }
}
