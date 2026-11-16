package io.github.patrickric.scidpocket

import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.patrickric.scidpocket.chess.San
import io.github.patrickric.scidpocket.scidcore.Syzygy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo

/** Result of a tablebase probe: win, draw or loss for one side, with the distance to zeroing (DTZ, plies) if known. */
data class TbResult(val wdl: Int, val dtz: Int?, val mate: Boolean = false) {
    /** Sort key from the point of view of the side this result belongs to: higher is better. */
    val rank: Int
        get() = when {
            mate -> 3_000_000
            wdl > 0 -> 2_000_000 - (dtz ?: 999)          // the shortest win first (as the Lichess app)
            wdl == 0 -> 1_000_000
            else -> dtz ?: 0                              // the longest resistance first
        }
}

/** A legal move with the result for the side that makes it. */
class TbMove(val move: Move, val san: String, val result: TbResult)

/** What the tables say about a position. [moves] are sorted, best first. */
class TbInfo(val fen: String, val status: Status, val position: TbResult? = null, val moves: List<TbMove> = emptyList(), val pieces: Int = 0) {
    enum class Status { Ok, NoTables, TooManyPieces, Castling, Unknown }
}

/**
 * Win, draw or loss per move from the Syzygy tablebases at the board (Patrick 16.11.), probed by
 * DroidFish's code (libsyzygy). Probing follows DroidFish's Probe.java (rtbProbe, movePieceProbe);
 * the list of moves is ordered like the tablebase view of the Lichess app.
 */
class TablebaseFeatures(private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    var info: TbInfo? by mutableStateOf(null)
        private set

    /** Show win/draw/loss on the target squares when a piece is picked up (DroidFish). */
    var boardHints by mutableStateOf(prefs.getBoolean("tbBoardHints", true))
        private set

    fun toggleBoardHints() {
        boardHints = !boardHints
        prefs.edit().putBoolean("tbBoardHints", boardHints).apply()
    }

    private var path: String? = null
    private var largest = 0
    private var job: Job? = null

    /** Opens the tables of [newPath] if it changed ("" or "-" = none). */
    private fun open(newPath: String) {
        val p = newPath.takeIf { it != "-" } ?: ""
        if (p == path) return
        largest = try { Syzygy.nativeInit(p) } catch (e: Throwable) { Log.w("Tablebase", "init", e); 0 }
        path = p
    }

    /** Probes [pos] and all its moves in the background; [tablePath] is the Syzygy folder of the engine. */
    fun refresh(pos: Position, tablePath: String) {
        val fen = TextIO.toFEN(pos)
        if (info?.fen == fen && path == tablePath.takeIf { it != "-" }.orEmpty()) return
        job?.cancel()
        val copy = Position(pos)
        job = scope.launch {
            val result = withContext(Dispatchers.Default) {
                synchronized(this@TablebaseFeatures) {
                    open(tablePath)
                    analyse(copy, fen)
                }
            }
            info = result
        }
    }

    private fun analyse(pos: Position, fen: String): TbInfo {
        val pieces = (0 until 64).count { pos.getPiece(it) != Piece.EMPTY }
        if (largest == 0) return TbInfo(fen, TbInfo.Status.NoTables, pieces = pieces)
        if (pieces > largest) return TbInfo(fen, TbInfo.Status.TooManyPieces, pieces = pieces)
        if (pos.castleMask != 0) return TbInfo(fen, TbInfo.Status.Castling, pieces = pieces)
        val here = probe(pos) ?: return TbInfo(fen, TbInfo.Status.Unknown, pieces = pieces)
        val moves = ArrayList<TbMove>()
        val ui = UndoInfo()
        for (m in MoveGen.instance.legalMoves(Position(pos))) {
            val san = San.of(pos, m)
            pos.makeMove(m, ui)
            val zeroing = pos.halfMoveClock == 0
            val replies = MoveGen.instance.legalMoves(Position(pos))
            val r = when {
                replies.isEmpty() && MoveGen.inCheck(pos) -> TbResult(1, 1, mate = true)
                replies.isEmpty() -> TbResult(0, null)                    // stalemate
                else -> probe(pos)?.let { after ->
                    // DroidFish movePieceProbe: the other side's result, one ply more (1 if this move zeroes)
                    TbResult(-after.wdl, after.dtz?.let { if (zeroing) 1 else it + 1 })
                }
            }
            pos.unMakeMove(m, ui)
            if (r != null) moves.add(TbMove(m, san, r))
        }
        moves.sortByDescending { it.result.rank }
        return TbInfo(fen, TbInfo.Status.Ok, here, moves, pieces)
    }

    private val squares = ByteArray(64)
    private val result = IntArray(2)

    /** The tables' verdict for the side to move in [pos], or null. */
    private fun probe(pos: Position): TbResult? {
        // the native code needs a valid position (DroidFish checks the same way)
        try { TextIO.readFEN(TextIO.toFEN(pos)) } catch (e: Exception) { return null }
        for (sq in 0 until 64) squares[sq] = pos.getPiece(sq).toByte()
        Syzygy.nativeProbe(squares, pos.whiteMove, pos.epSquare, pos.castleMask, pos.halfMoveClock, pos.fullMoveCounter, result)
        return when {
            result[1] != Syzygy.NOINFO -> {
                val d = result[1]
                TbResult(Integer.signum(d), if (d == 0) null else Math.abs(d))
            }
            result[0] != Syzygy.NOINFO -> TbResult(result[0], null)
            else -> null
        }
    }
}
