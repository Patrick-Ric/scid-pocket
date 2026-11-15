package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo

/**
 * One move in the game tree. The root node has no move.
 * children[0] is the main continuation, the others are variations (alternatives to children[0]).
 */
class Node(val parent: Node?, val move: Move?, val san: String) {
    val children = ArrayList<Node>()
    val nags = ArrayList<Int>()

    /** Comment written before the move (only possible at the start of a line). */
    var commentBefore: String = ""

    /** Comment written after the move. For the root: comment before the first move of the game. */
    var commentAfter: String = ""

    val isRoot: Boolean get() = parent == null
    val mainChild: Node? get() = children.firstOrNull()

    /** Number of half moves from the root to this node. */
    val ply: Int
        get() {
            var n = 0
            var p = parent
            while (p != null) { n++; p = p.parent }
            return n
        }

    /** True if this node is on the main line of the game. */
    val isMainLine: Boolean
        get() {
            var n: Node = this
            while (true) {
                val p = n.parent ?: return true
                if (p.children[0] !== n) return false
                n = p
            }
        }

    fun addChild(move: Move, san: String): Node {
        val n = Node(this, move, san)
        children.add(n)
        return n
    }
}

/** A complete game: header tags, start position and the tree of moves. */
class GameTree(val startPosition: Position = TextIO.readFEN(TextIO.startPosFEN)) {
    /** PGN tags in the order they were read. */
    val headers = LinkedHashMap<String, String>()
    val root = Node(null, null, "")

    /** Problems found while reading (unknown moves and so on). Empty if the game was read cleanly. */
    val warnings = ArrayList<String>()

    fun header(name: String): String = headers[name] ?: ""

    /** The position after the move of [node] (for the root: the start position). */
    fun positionAt(node: Node): Position {
        val path = ArrayList<Node>()
        var n: Node? = node
        while (n != null && !n.isRoot) { path.add(n); n = n.parent }
        val pos = Position(startPosition)
        val ui = UndoInfo()
        for (i in path.indices.reversed()) pos.makeMove(path[i].move, ui)
        return pos
    }

    /** All nodes of the main line, without the root. */
    fun mainLine(): List<Node> {
        val list = ArrayList<Node>()
        var n = root.mainChild
        while (n != null) { list.add(n); n = n.mainChild }
        return list
    }

    /** Move number text for [node], for example "12." or "12...". */
    fun moveNumber(node: Node): String {
        val startFull = startPosition.fullMoveCounter
        val startWhite = startPosition.whiteMove
        val ply = node.ply - 1                       // 0 = first move of the game
        val halfFromStart = ply + if (startWhite) 0 else 1
        val full = startFull + halfFromStart / 2
        return if (halfFromStart % 2 == 0) "$full." else "$full..."
    }
}

/** Standard algebraic notation as PGN wants it. */
object San {
    private val PROMOTION = Regex("([a-h][18])([QRBN])")

    /** SAN of [move] in [pos] (the position before the move), with "=" for promotions: "e8=Q+". */
    fun of(pos: Position, move: Move): String {
        if (move.from == move.to) return "--"
        val s = TextIO.moveToString(pos, move, false, false)
        return if (move.promoteTo != org.petero.droidfish.gamelogic.Piece.EMPTY) PROMOTION.replace(s, "$1=$2") else s
    }
}
