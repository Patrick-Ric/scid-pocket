package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.book.PolyglotHash
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import java.io.File
import java.io.RandomAccessFile
import kotlin.random.Random

/** One move of an opening book with its weight and share of all moves of the position (0..1). */
data class BookMove(val move: Move, val san: String, val weight: Int, val share: Double)

/**
 * Reader for Polyglot opening books (.bin), the format of the books of Scid vs PC and DroidFish.
 * An entry is 16 bytes: key (8), move (2), weight (2), learn (4), sorted by key. Move decoding and
 * the search follow DroidFish (PolyglotBook.java), the key comes from [PolyglotHash].
 */
class PolyglotBook(val file: File) {

    /** All moves of the book for [pos], best first. Illegal entries (broken books) are left out. */
    fun moves(pos: Position): List<BookMove> {
        val key = PolyglotHash.getHashKey(pos)
        val found = ArrayList<Pair<Move, Int>>()
        RandomAccessFile(file, "r").use { f ->
            val n = f.length() / 16
            val buf = ByteArray(16)
            fun read(i: Long): Long { f.seek(i * 16); f.readFully(buf); return long(buf, 0, 8) }
            // first entry with key >= wanted key (keys compared unsigned)
            var lo = -1L
            var hi = n
            while (hi - lo > 1) {
                val mid = (lo + hi) / 2
                if (java.lang.Long.compareUnsigned(read(mid), key) < 0) lo = mid else hi = mid
            }
            var i = hi
            while (i < n && read(i) == key) {
                found.add(decode(long(buf, 8, 2).toInt(), pos) to long(buf, 10, 2).toInt())
                i++
            }
        }
        val legal = MoveGen.instance.legalMoves(Position(pos))
        val moves = found.filter { (m, _) -> legal.any { it == m } }
            .groupBy({ it.first }, { it.second }).map { (m, w) -> m to w.sum() }
            .sortedByDescending { it.second }
        val total = moves.sumOf { it.second }.coerceAtLeast(1)
        return moves.map { (m, w) -> BookMove(m, San.of(pos, m), w, w.toDouble() / total) }
    }

    /** A move chosen at random by weight (as engines do with their own book), or null. */
    fun pick(pos: Position, random: Random = Random.Default): Move? {
        val moves = moves(pos).filter { it.weight > 0 }
        val total = moves.sumOf { it.weight }
        if (total <= 0) return null
        var r = random.nextInt(total)
        for (m in moves) { r -= m.weight; if (r < 0) return m.move }
        return moves.last().move
    }

    companion object {
        private fun long(b: ByteArray, start: Int, len: Int): Long {
            var r = 0L
            for (i in start until start + len) r = (r shl 8) or (b[i].toLong() and 0xff)
            return r
        }

        /** Polyglot move bits -> move (for [BookPrune]). */
        fun decodeMove(bits: Int, pos: Position): Move = decode(bits, pos)

        /** Polyglot move bits -> move; castling is stored as "king takes rook" (as in DroidFish). */
        private fun decode(bits: Int, pos: Position): Move {
            val wtm = pos.whiteMove
            val from = Position.getSquare((bits shr 6) and 7, (bits shr 9) and 7)
            var to = Position.getSquare(bits and 7, (bits shr 3) and 7)
            val promoteTo = when ((bits shr 12) and 7) {
                1 -> if (wtm) Piece.WKNIGHT else Piece.BKNIGHT
                2 -> if (wtm) Piece.WBISHOP else Piece.BBISHOP
                3 -> if (wtm) Piece.WROOK else Piece.BROOK
                4 -> if (wtm) Piece.WQUEEN else Piece.BQUEEN
                else -> Piece.EMPTY
            }
            if (from == 4 && pos.getPiece(from) == Piece.WKING) { if (to == 7) to = 6 else if (to == 0) to = 2 }
            if (from == 60 && pos.getPiece(from) == Piece.BKING) { if (to == 63) to = 62 else if (to == 56) to = 58 }
            return Move(from, to, promoteTo)
        }
    }
}
