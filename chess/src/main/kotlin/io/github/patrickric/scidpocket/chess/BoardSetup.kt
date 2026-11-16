package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO

/**
 * Rules for setting up a position (board editor as in the Lichess app and DroidFish's EditBoard):
 * which castling rights and en passant squares are possible, and what makes a position illegal.
 */
object BoardSetup {
    enum class Problem { WhiteKings, BlackKings, PawnOnEdge, TooManyWhite, TooManyBlack, KingCapture }

    /** Castling flag (Position.H1_CASTLE ...) -> king square and rook square it needs. */
    private val CASTLE = mapOf(
        Position.H1_CASTLE to Triple(4, 7, Piece.WKING), Position.A1_CASTLE to Triple(4, 0, Piece.WKING),
        Position.H8_CASTLE to Triple(60, 63, Piece.BKING), Position.A8_CASTLE to Triple(60, 56, Piece.BKING),
    )

    /** True if king and rook stand on their start squares, so that the castling right can exist. */
    fun castlingPossible(pos: Position, flag: Int): Boolean {
        val (k, r, king) = CASTLE[flag] ?: return false
        val rook = if (king == Piece.WKING) Piece.WROOK else Piece.BROOK
        return pos.getPiece(k) == king && pos.getPiece(r) == rook
    }

    /** [mask] without the rights that are not possible in [pos]. */
    fun possibleCastling(pos: Position, mask: Int): Int {
        var m = 0
        for (flag in CASTLE.keys) if (mask and (1 shl flag) != 0 && castlingPossible(pos, flag)) m = m or (1 shl flag)
        return m
    }

    /**
     * En passant squares that make sense: the side that just moved has a pawn that could have come
     * two squares, the two squares behind it are empty, and a pawn of the side to move can take it
     * (as the Lichess editor offers them).
     */
    fun epOptions(pos: Position): List<Int> {
        val white = pos.whiteMove
        val pawnRank = if (white) 4 else 3          // rank of the pawn that moved two squares (0-based)
        val dir = if (white) 1 else -1
        val theirPawn = if (white) Piece.BPAWN else Piece.WPAWN
        val myPawn = if (white) Piece.WPAWN else Piece.BPAWN
        val out = ArrayList<Int>()
        for (x in 0 until 8) {
            if (pos.getPiece(Position.getSquare(x, pawnRank)) != theirPawn) continue
            val target = Position.getSquare(x, pawnRank + dir)
            val start = Position.getSquare(x, pawnRank + 2 * dir)
            if (pos.getPiece(target) != Piece.EMPTY || pos.getPiece(start) != Piece.EMPTY) continue
            val beside = listOf(x - 1, x + 1).filter { it in 0..7 }.any { pos.getPiece(Position.getSquare(it, pawnRank)) == myPawn }
            if (beside) out.add(target)
        }
        return out
    }

    /** What is wrong with [pos], or null if it can be played from. */
    fun problem(pos: Position): Problem? {
        var wk = 0; var bk = 0; var w = 0; var b = 0; var wp = 0; var bp = 0
        for (sq in 0 until 64) {
            val p = pos.getPiece(sq)
            if (p == Piece.EMPTY) continue
            if (Piece.isWhite(p)) w++ else b++
            when (p) {
                Piece.WKING -> wk++
                Piece.BKING -> bk++
                Piece.WPAWN -> wp++
                Piece.BPAWN -> bp++
            }
            if ((p == Piece.WPAWN || p == Piece.BPAWN) && (sq < 8 || sq >= 56)) return Problem.PawnOnEdge
        }
        if (wk != 1) return Problem.WhiteKings
        if (bk != 1) return Problem.BlackKings
        if (w > 16 || wp > 8) return Problem.TooManyWhite
        if (b > 16 || bp > 8) return Problem.TooManyBlack
        // the side that is not to move must not be in check (its king could be taken)
        val other = Position(pos)
        other.setWhiteMove(!pos.whiteMove)
        if (MoveGen.inCheck(other)) return Problem.KingCapture
        return null
    }

    /**
     * FEN of the set-up position: castling rights that are not possible and an en passant square
     * that is not offered are left out. Null if the position has a [problem].
     */
    fun fen(pos: Position): String? {
        if (problem(pos) != null) return null
        val p = Position(pos)
        p.setCastleMask(possibleCastling(p, p.getCastleMask()))
        if (p.getEpSquare() >= 0 && p.getEpSquare() !in epOptions(p)) p.setEpSquare(-1)
        return TextIO.toFEN(p)
    }
}
