package io.github.patrickric.scidpocket

import io.github.patrickric.scidpocket.scidcore.ScidDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

/**
 * Code review 25.12.2026: the Scid core of the app with the hardening of Scid vs Qt
 * (scid-qt6/third_party/scidvspc/scid) and the checks added to jni/scid_api.cpp, against the
 * PC build of the library (tools/hosttest.sh).
 */
// Robolectric only for the sandbox of ScreenshotTest: the Scid library can be loaded only once per test process
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ScidCoreRobustnessTest {
    private fun tempBase(): File = File(Files.createTempDirectory("scidcore").toFile(), "base")

    /** F2: a damaged .si4 whose game names a player beyond the name file. The search must not read outside its table. */
    @Test fun searchWithDamagedNameId() {
        val base = tempBase()
        ScidDatabase.create(base.path)
        ScidDatabase.open(base.path, readOnly = false).use { it.saveGame(-1, "[White \"Alpha\"]\n[Black \"Beta\"]\n\n1. e4 e5 *\n") }
        // the only index entry is the last 47 bytes; byte 9 holds the high bits of the white (upper 4) and black ID
        RandomAccessFile(File(base.path + ".si4"), "rw").use { f ->
            f.seek(f.length() - 47 + 9)
            f.write(0xF0)
        }
        ScidDatabase.open(base.path, readOnly = true).use { db ->
            assertEquals(1, db.gameCount)
            // a name that exists, so that the search really looks at the IDs of the game
            assertEquals(0, db.search(mapOf("white" to "Alpha"), null).size)
            assertEquals(1, db.search(mapOf("black" to "Beta"), null).size)
            assertEquals("", db.headers(0, 1).single().white)        // the core names the lost player ""
        }
    }

    /** F3: the 256th variation of a move made all of them disappear (numVariations was a byte). */
    @Test fun manyVariationsSurvive() {
        val base = tempBase()
        ScidDatabase.create(base.path)
        val firsts = listOf("a3", "a4", "b3", "b4", "c3", "c4", "d3", "d4", "e3", "f3", "f4", "g3", "g4", "h3", "h4", "Nc3", "Nf3", "Na3", "Nh3")
        // 300 variations: the 19 other first moves, each repeated
        val vars = (0 until 300).joinToString(" ") { "(1. ${firsts[it % firsts.size]})" }
        val pgn = "[White \"V\"]\n[Black \"W\"]\n\n1. e4 $vars 1... e5 *\n"
        ScidDatabase.open(base.path, readOnly = false).use { db ->
            db.saveGame(-1, pgn)
            val back = db.gamePgn(0)
            assertEquals(300, Regex("\\( 1\\.").findAll(back).count())
            assertTrue(back.contains("e5"))
        }
    }

    /** F3: a move token longer than the parser's buffer wrote behind it; the import must go on with the next game. */
    @Test fun overlongTokenInPgnFile() {
        val base = tempBase()
        val pgn = File(base.parentFile, "in.pgn")
        val junk = "N" + "x".repeat(20000)
        pgn.writeText(
            "[White \"A\"]\n[Black \"B\"]\n\n1. e4 $junk *\n\n" +
                "[White \"C\"]\n[Black \"D\"]\n\n1. d4 d5 2. c4 *\n"
        )
        ScidDatabase.create(base.path)
        ScidDatabase.open(base.path, readOnly = false).use { db ->
            db.importPgn(pgn.path)
            val names = db.headers(0, db.gameCount).map { it.white }
            assertTrue(names.toString(), "C" in names)
            val second = db.gamePgn(names.indexOf("C"))
            assertTrue(second, second.contains("c4"))
        }
    }

    /**
     * F12: a cut-off Syzygy file (copy stopped half way) in the tablebase folder. The probing code read past the end
     * of the mapped file (SIGBUS: the whole app ended); now such a file is left out, as Stockfish does.
     */
    @Test fun truncatedSyzygyFile() {
        val tables = File(File(System.getProperty("scidpocket.root") ?: ".."), "build/syzygy")
        org.junit.Assume.assumeTrue(File(tables, "KBNvK.rtbw").isFile)
        val dir = Files.createTempDirectory("syzygy").toFile()
        for (ext in listOf(".rtbw", ".rtbz")) {
            val whole = File(tables, "KBNvK$ext").readBytes()
            File(dir, "KBNvK$ext").writeBytes(whole.copyOf(whole.size / 10))
        }
        io.github.patrickric.scidpocket.scidcore.Syzygy.nativeInit(dir.path)
        val result = IntArray(2)
        // many positions, so that blocks behind the cut are asked for too
        for (bk in listOf(36, 63, 56, 7, 27, 45)) for (n in 0 until 64) {
            if (n == 0 || n == 1 || n == bk) continue
            val sq = ByteArray(64)
            sq[0] = org.petero.droidfish.gamelogic.Piece.WKING.toByte()
            sq[1] = org.petero.droidfish.gamelogic.Piece.WBISHOP.toByte()
            sq[n] = org.petero.droidfish.gamelogic.Piece.WKNIGHT.toByte()
            sq[bk] = org.petero.droidfish.gamelogic.Piece.BKING.toByte()
            result[0] = 0
            io.github.patrickric.scidpocket.scidcore.Syzygy.nativeProbe(sq, false, -1, 0, 0, 1, result)
        }
        val pos = org.petero.droidfish.gamelogic.TextIO.readFEN("8/8/8/4k3/8/8/8/KBN5 w - - 0 1")
        val squares = ByteArray(64) { pos.getPiece(it).toByte() }
        io.github.patrickric.scidpocket.scidcore.Syzygy.nativeProbe(squares, pos.whiteMove, pos.epSquare, pos.castleMask, pos.halfMoveClock, pos.fullMoveCounter, result)
        assertEquals(io.github.patrickric.scidpocket.scidcore.Syzygy.NOINFO, result[0])
        // the whole tables still work
        io.github.patrickric.scidpocket.scidcore.Syzygy.nativeInit(tables.path)
        io.github.patrickric.scidpocket.scidcore.Syzygy.nativeProbe(squares, pos.whiteMove, pos.epSquare, pos.castleMask, pos.halfMoveClock, pos.fullMoveCounter, result)
        assertEquals(1, result[0])
    }
}
