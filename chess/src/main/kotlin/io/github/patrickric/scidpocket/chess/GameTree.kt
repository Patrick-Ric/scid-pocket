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

    /**
     * The first move of the variation this node lies in: the nearest node from here back to the
     * root that is not the main continuation of its parent. Null on the main line.
     */
    val variationStart: Node?
        get() {
            var n: Node = this
            while (true) {
                val p = n.parent ?: return null
                if (p.children[0] !== n) return n
                n = p
            }
        }

    // ---- editing (Scid vs PC: "Promote variation", "Delete variation", "Delete moves from here")

    /**
     * Makes the variation of this node the main continuation at its branch point (the old main
     * continuation becomes the first variation there). Returns false on the main line.
     * Called again, the line climbs one branch point further up, as in Scid vs PC.
     */
    fun promoteVariation(): Boolean {
        val v = variationStart ?: return false
        val p = v.parent!!
        p.children.remove(v)
        p.children.add(0, v)
        return true
    }

    /** Promotes until this node is on the main line of the game (Lichess "Make main line"). */
    fun makeMainLine(): Boolean {
        var any = false
        while (promoteVariation()) any = true
        return any
    }

    /** Removes the variation of this node. Returns the branch point (the parent of the variation), or null on the main line. */
    fun deleteVariation(): Node? {
        val v = variationStart ?: return null
        val p = v.parent!!
        p.children.remove(v)
        return p
    }

    // ---- DroidFish "Move variation up" / "Move variation down" (Game.moveVariation)

    /**
     * From this node back to the root, the nearest branch point where the line through this node
     * can move by [delta] places (−1 up, +1 down); there it moves one place, as in DroidFish.
     * Moving up to the first place makes it the main continuation there. False if nothing moved.
     */
    fun moveVariation(delta: Int): Boolean {
        val (p, i) = branchFor(delta) ?: return false
        val child = p.children.removeAt(i)
        p.children.add((i + delta).coerceIn(0, p.children.size), child)
        return true
    }

    fun canMoveVariation(delta: Int): Boolean = branchFor(delta) != null

    /** The branch point for [moveVariation] and the index of this line's child there. */
    private fun branchFor(delta: Int): Pair<Node, Int>? {
        var child: Node = this
        while (true) {
            val p = child.parent ?: return null
            val i = p.children.indexOf(child)
            if ((delta < 0 && i > 0) || (delta > 0 && i < p.children.size - 1)) return p to i
            child = p
        }
    }

    /**
     * Removes this move and everything after it (also the variations that start later). If this
     * is the main continuation and there are variations, the first of them becomes the main one,
     * as in Lichess and Scid vs PC. Returns the parent; null for the root.
     */
    fun deleteFromHere(): Node? {
        val p = parent ?: return null
        p.children.remove(this)
        return p
    }
}

/** Move assessments (NAG 1-6) and position assessments (NAG 10-19) as Scid vs PC and Lichess offer them. */
object Nags {
    val MOVE = listOf(1, 2, 3, 4, 5, 6)
    val POSITION = listOf(10, 13, 14, 15, 16, 17, 18, 19)

    /**
     * Sets [nag] on [node]: a move or position assessment replaces the other one of its group (a move
     * is not "!" and "?" at the same time); setting the same one again removes it.
     */
    fun toggle(node: Node, nag: Int) {
        val group = when (nag) { in MOVE -> MOVE; in POSITION -> POSITION; else -> listOf(nag) }
        val had = nag in node.nags
        node.nags.removeAll { it in group }
        if (!had) {
            // move assessment first, as PGN writers do ("e4 $1 $14")
            if (nag in MOVE) node.nags.add(0, nag) else node.nags.add(nag)
        }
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

    /** The nodes from the first move to [node] (empty for the root). */
    fun pathTo(node: Node): List<Node> {
        val path = ArrayList<Node>()
        var n: Node? = node
        while (n != null && !n.isRoot) { path.add(n); n = n.parent }
        path.reverse()
        return path
    }

    /** The moves that lead to [node] in UCI notation ("e2e4"); null moves end the list (engines do not know them). */
    fun uciMovesTo(node: Node): List<String>? {
        val list = ArrayList<String>()
        for (n in pathTo(node)) {
            val m = n.move ?: return null
            if (m.from == m.to) return null
            list.add(TextIO.moveToUCIString(m))
        }
        return list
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

/** Helpers for lines of moves that come from an engine. */
object Lines {
    /**
     * Turns UCI moves into SAN with move numbers ("12.Nf3 Nc6 13.Bb5"), starting from [start].
     * Stops at the first move that is not legal. At most [maxMoves] moves.
     */
    fun toSan(start: Position, uci: List<String>, maxMoves: Int = 99): String {
        val pos = Position(start)
        val ui = UndoInfo()
        val sb = StringBuilder()
        var first = true
        for (u in uci.take(maxMoves)) {
            val move = legalMove(pos, u) ?: break
            if (sb.isNotEmpty()) sb.append(' ')
            if (pos.whiteMove) sb.append(pos.fullMoveCounter).append('.')
            else if (first) sb.append(pos.fullMoveCounter).append("...")
            sb.append(San.of(pos, move))
            pos.makeMove(move, ui)
            first = false
        }
        return sb.toString()
    }

    /** The legal move of [pos] written as [uci], or null. */
    fun legalMove(pos: Position, uci: String): Move? {
        val m = TextIO.UCIstringToMove(uci) ?: return null
        return org.petero.droidfish.gamelogic.MoveGen.instance.legalMoves(Position(pos)).firstOrNull { it == m }
    }
}
