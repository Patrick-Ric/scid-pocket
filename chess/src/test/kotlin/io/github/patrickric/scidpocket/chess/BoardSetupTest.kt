package io.github.patrickric.scidpocket.chess

import io.github.patrickric.scidpocket.chess.BoardSetup.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO

class BoardSetupTest {
    private fun pos(fen: String) = TextIO.readFEN(fen)
    private fun sq(name: String) = TextIO.getSquare(name)

    @Test fun startPositionIsFine() {
        val p = pos(TextIO.startPosFEN)
        assertNull(BoardSetup.problem(p))
        assertEquals(TextIO.startPosFEN, BoardSetup.fen(p))
        for (f in listOf(Position.A1_CASTLE, Position.H1_CASTLE, Position.A8_CASTLE, Position.H8_CASTLE)) assertTrue(BoardSetup.castlingPossible(p, f))
    }

    @Test fun problems() {
        val p = Position()
        assertEquals(Problem.WhiteKings, BoardSetup.problem(p))
        p.setPiece(sq("e1"), Piece.WKING)
        assertEquals(Problem.BlackKings, BoardSetup.problem(p))
        p.setPiece(sq("e8"), Piece.BKING)
        assertNull(BoardSetup.problem(p))
        p.setPiece(sq("a8"), Piece.WPAWN)
        assertEquals(Problem.PawnOnEdge, BoardSetup.problem(p))
        p.setPiece(sq("a8"), Piece.EMPTY)
        // White to move, but the black king is in check by the rook: it could be taken
        p.setPiece(sq("e4"), Piece.WROOK)
        assertEquals(Problem.KingCapture, BoardSetup.problem(p))
        p.setWhiteMove(false)
        assertNull(BoardSetup.problem(p))
        assertEquals("4k3/8/8/8/4R3/8/8/4K3 b - - 0 1", BoardSetup.fen(p))
    }

    @Test fun castlingOnlyWithKingAndRookAtHome() {
        val p = pos(TextIO.startPosFEN)
        p.setPiece(sq("h1"), Piece.EMPTY)
        assertFalse(BoardSetup.castlingPossible(p, Position.H1_CASTLE))
        assertTrue(BoardSetup.castlingPossible(p, Position.A1_CASTLE))
        assertEquals("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBN1 w Qkq - 0 1", BoardSetup.fen(p))
    }

    @Test fun enPassantOptions() {
        // Black just played ...d5, the white pawn on e5 can take it
        val p = pos("4k3/8/8/3pP3/8/8/8/4K3 w - - 0 1")
        assertEquals(listOf(sq("d6")), BoardSetup.epOptions(p))
        p.setEpSquare(sq("d6"))
        assertEquals("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1", BoardSetup.fen(p))
        // no white pawn beside it: nothing to offer
        val q = pos("4k3/8/8/3p4/8/8/8/4K3 w - - 0 1")
        assertTrue(BoardSetup.epOptions(q).isEmpty())
    }
}
