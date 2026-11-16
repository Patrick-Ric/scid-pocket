package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo

/**
 * ECO codes and opening names from Scid vs PC's file scid.eco (Patrick 16.11.: name of the opening
 * of the position). Each entry is a code ("B90a"), a name in quotes and moves ending with "*", maybe
 * over several lines; lines starting with "#" are comments. As in Scid vs PC the deepest position of
 * the game that is in the table names the opening.
 */
object Eco {
    data class Entry(val code: String, val name: String)

    /** Position key: the FEN without the two move counters. */
    fun key(pos: Position): String = TextIO.toFEN(pos).split(' ').take(4).joinToString(" ")

    private val CODE = Regex("^[A-E]\\d\\d[a-z]?\\d?$")

    /** Reads scid.eco: position key -> entry (the first entry of a position is kept). */
    fun parse(text: String): HashMap<String, Entry> {
        val map = HashMap<String, Entry>(16000)
        val body = text.lineSequence().filter { !it.trimStart().startsWith("#") }.joinToString("\n")
        var i = 0
        val n = body.length
        fun skipBlanks() { while (i < n && body[i].isWhitespace()) i++ }
        fun word(): String { val st = i; while (i < n && !body[i].isWhitespace()) i++; return body.substring(st, i) }
        while (true) {
            skipBlanks()
            if (i >= n) break
            val code = word()
            if (!CODE.matches(code)) continue
            skipBlanks()
            if (i >= n || body[i] != '"') continue
            val end = body.indexOf('"', i + 1)
            if (end < 0) break
            val name = body.substring(i + 1, end)
            i = end + 1
            // moves until "*"
            val pos = TextIO.readFEN(TextIO.startPosFEN)
            val ui = UndoInfo()
            var ok = true
            while (true) {
                skipBlanks()
                if (i >= n) break
                val t = word()
                if (t == "*") break
                if (!ok) continue
                val san = t.substringAfterLast('.').ifEmpty { continue }
                val m = TextIO.stringToMove(pos, san)
                if (m == null) { ok = false; continue }
                pos.makeMove(m, ui)
            }
            if (ok) map.putIfAbsent(key(pos), Entry(code, name))
        }
        return map
    }

    /** The deepest position from the start of [game] to [node] that has an entry. */
    fun lookup(table: Map<String, Entry>, game: GameTree, node: Node): Entry? {
        val pos = Position(game.startPosition)
        val ui = UndoInfo()
        var found = table[key(pos)]
        for (n in game.pathTo(node)) {
            val m = n.move ?: break
            if (m.from == m.to) break
            pos.makeMove(m, ui)
            table[key(pos)]?.let { found = it }
        }
        return found
    }
}
