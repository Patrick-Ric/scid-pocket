package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Test
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo

/** Checks the move generator taken from DroidFish with known perft numbers. */
class RulesTest {
    private fun perft(pos: Position, depth: Int): Long {
        if (depth == 0) return 1
        val moves = MoveGen.instance.legalMoves(pos)
        if (depth == 1) return moves.size.toLong()
        var n = 0L
        val ui = UndoInfo()
        for (m in moves) {
            pos.makeMove(m, ui)
            n += perft(pos, depth - 1)
            pos.unMakeMove(m, ui)
        }
        return n
    }

    @Test fun perftStartPosition() {
        val pos = TextIO.readFEN(TextIO.startPosFEN)
        assertEquals(20, perft(pos, 1))
        assertEquals(400, perft(pos, 2))
        assertEquals(8902, perft(pos, 3))
        assertEquals(197281, perft(pos, 4))
    }

    @Test fun perftKiwipete() {
        val pos = TextIO.readFEN("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        assertEquals(48, perft(pos, 1))
        assertEquals(2039, perft(pos, 2))
        assertEquals(97862, perft(pos, 3))
    }
}
