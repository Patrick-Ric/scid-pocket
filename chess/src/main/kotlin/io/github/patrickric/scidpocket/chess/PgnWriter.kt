package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.gamelogic.TextIO

/**
 * Writes a [GameTree] as PGN text: tags, moves, variations, comments, NAGs (as $n).
 * Comments are written exactly as stored in the tree, so reading and writing again changes
 * nothing but blanks and line breaks.
 */
/** Where a move stands in the written PGN text: [start] until [end] (exclusive). */
data class MoveSpan(val start: Int, val end: Int, val node: Node)

/**
 * What the PGN text shows (the PGN window of Scid vs PC has such switches). Only for showing:
 * copying and saving always write everything ([FULL]).
 */
data class PgnStyle(
    val headers: Boolean = true,
    val variations: Boolean = true,
    /** free text of the comments */
    val comments: Boolean = true,
    /** [%eval ...] */
    val evals: Boolean = true,
    /** [%clk ...], [%emt ...] */
    val times: Boolean = true,
    /** [%cal ...], [%csl ...] and commands the app does not know */
    val marks: Boolean = true,
    /** "!?" instead of "$5" (Scid vs PC: "Symbolic annotations") */
    val symbols: Boolean = false,
) {
    companion object { val FULL = PgnStyle() }
}

object PgnWriter {

    private val ROSTER = listOf("Event", "Site", "Date", "Round", "White", "Black", "Result")
    private val ROSTER_DEFAULT = mapOf("Date" to "????.??.??", "Result" to "*")

    /**
     * @param wrap column at which lines of moves are broken (0 = one long line). Breaks are only
     *             made between moves and comments, never inside a comment.
     */
    fun write(game: GameTree, wrap: Int = 80, spans: MutableList<MoveSpan>? = null, style: PgnStyle = PgnStyle.FULL): String {
        val sb = StringBuilder()
        val headers = LinkedHashMap<String, String>()
        for (name in ROSTER) headers[name] = game.headers[name] ?: ROSTER_DEFAULT[name] ?: "?"
        for ((k, v) in game.headers) if (k !in headers) headers[k] = v
        val startFen = TextIO.toFEN(game.startPosition)
        if (startFen != TextIO.startPosFEN) {
            // A game that does not start from the usual position needs the FEN tag.
            headers.remove("SetUp"); headers.remove("FEN")
            headers["SetUp"] = "1"
            headers["FEN"] = game.headers["FEN"]?.takeIf { sameFen(it, startFen) } ?: startFen
        } else {
            headers.remove("SetUp"); headers.remove("FEN")
        }
        if (style.headers) {
            for ((k, v) in headers) {
                sb.append('[').append(k).append(" \"")
                for (c in v) {
                    if (c == '"' || c == '\\') sb.append('\\')
                    sb.append(if (c == '\n' || c == '\r') ' ' else c)
                }
                sb.append("\"]\n")
            }
            sb.append('\n')
        }

        val out = Tokens(sb, wrap)
        out.spans = spans
        out.style = style
        comment(out, game.root.commentAfter)
        line(game, out, game.root)
        out.add(headers["Result"]?.takeIf { it in RESULTS } ?: "*")
        sb.append('\n')
        return sb.toString()
    }

    private val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")

    private fun sameFen(a: String, b: String): Boolean = try {
        TextIO.toFEN(TextIO.readFEN(a)) == b
    } catch (e: Exception) { false }

    /** Writes the continuation of [start]: its main child, the alternatives to it, and so on. */
    private fun line(game: GameTree, out: Tokens, start: Node, firstNeedsNumber: Boolean = true) {
        var parent = start
        var forceNumber = firstNeedsNumber
        while (true) {
            val main = parent.mainChild ?: break
            move(game, out, main, forceNumber)
            forceNumber = main.commentAfter.isNotEmpty()
            for (i in 1 until parent.children.size) {
                if (!out.style.variations) break
                val v = parent.children[i]
                out.add("(", glueNext = true)
                move(game, out, v, true)
                line(game, out, v, v.commentAfter.isNotEmpty())
                out.glue(")")
                forceNumber = true
            }
            parent = main
        }
    }

    private fun move(game: GameTree, out: Tokens, n: Node, forceNumber: Boolean) {
        comment(out, n.commentBefore)
        val number = game.moveNumber(n)
        val white = !number.endsWith("...")
        // A comment before the move separates it from its number in the reader's eyes: repeat it.
        val text = if (white || forceNumber || n.commentBefore.isNotEmpty()) "$number ${n.san}" else n.san
        // "12. e4" is two tokens for wrapping but must keep the blank.
        if (text.contains(' ')) {
            val (a, b) = text.split(' ', limit = 2)
            out.add(a); out.add(b)
        } else {
            out.add(text)
        }
        // the SAN is at the end of what was just written
        out.spans?.add(MoveSpan(out.sb.length - n.san.length, out.sb.length, n))
        for (nag in n.nags) {
            val sym = if (out.style.symbols) NAG_SYMBOLS[nag] else null
            if (sym != null) out.glue(sym) else out.add("$$nag")
        }
        comment(out, n.commentAfter)
    }

    /** NAGs written as symbols when [PgnStyle.symbols] is on (move assessments stick to the move). */
    private val NAG_SYMBOLS = mapOf(1 to "!", 2 to "?", 3 to "!!", 4 to "??", 5 to "!?", 6 to "?!")

    private fun comment(out: Tokens, raw: String) {
        if (raw.isEmpty()) return
        val st = out.style
        val text = if (st == PgnStyle.FULL) raw else {
            val c = CommentData.parse(raw)
            c.copy(
                eval = c.eval.takeIf { st.evals },
                clock = c.clock.takeIf { st.times }, moveTime = c.moveTime.takeIf { st.times },
                arrows = if (st.marks) c.arrows else emptyList(), marks = if (st.marks) c.marks else emptyList(),
                unknown = if (st.marks) c.unknown else emptyList(),
                text = if (st.comments) c.text else "",
            ).format()
        }
        if (text.isEmpty()) return
        // "}" would end the comment early; there is no way to escape it in PGN.
        out.add("{" + text.replace('}', ')').replace('\n', ' ') + "}")
    }

    /** Collects tokens into lines of at most [wrap] characters. */
    private class Tokens(val sb: StringBuilder, val wrap: Int) {
        var spans: MutableList<MoveSpan>? = null
        var style: PgnStyle = PgnStyle.FULL
        private var column = 0
        private var glueNext = false

        fun add(token: String, glueNext: Boolean = false) {
            if (this.glueNext) {
                sb.append(token); column += token.length
            } else {
                if (column > 0) {
                    if (wrap > 0 && column + 1 + token.length > wrap) { sb.append('\n'); column = 0 }
                    else { sb.append(' '); column++ }
                }
                sb.append(token); column += token.length
            }
            this.glueNext = glueNext
        }

        /** Appends without a blank before it (closing bracket). */
        fun glue(token: String) {
            sb.append(token); column += token.length
            glueNext = false
        }
    }
}
