package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.gamelogic.TextIO

/**
 * Writes a [GameTree] as PGN text: tags, moves, variations, comments, NAGs (as $n).
 * Comments are written exactly as stored in the tree, so reading and writing again changes
 * nothing but blanks and line breaks.
 */
/** Where a move stands in the written PGN text: [start] until [end] (exclusive). */
data class MoveSpan(val start: Int, val end: Int, val node: Node)

/** A variation in the written text, from its "(" to its ")" (inclusive); [depth] 1 = side line of the game. */
data class VariationSpan(val start: Int, val end: Int, val depth: Int)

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
    /**
     * For reading on the screen, not for export (Patrick 19.11.): "1.d4 Nf6 2.c4" – the number joined to the
     * move, Black's number only after a comment that is shown or a variation.
     */
    val readable: Boolean = false,
    /** "♘f6" instead of "Nf6" (only with [readable]; the same length, so the move positions stay right). */
    val figurines: Boolean = false,
    /** Piece letters of the user's language, e.g. "Sf6" in German ([PieceLetters]; only with [readable]). */
    val letters: Map<Char, Char> = emptyMap(),
    /** headers not shown (still saved and copied), e.g. the links of Lichess broadcasts */
    val hiddenHeaders: Set<String> = emptySet()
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
    fun write(
        game: GameTree, wrap: Int = 80, spans: MutableList<MoveSpan>? = null, style: PgnStyle = PgnStyle.FULL,
        /** filled with the variations in the text (for colouring them, Patrick 20.11.) */
        variations: MutableList<VariationSpan>? = null,
    ): String {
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
                if (k in style.hiddenHeaders) continue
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
        out.variations = variations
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
    private fun line(game: GameTree, out: Tokens, start: Node, firstNeedsNumber: Boolean = true, depth: Int = 0) {
        var parent = start
        var forceNumber = firstNeedsNumber
        while (true) {
            val main = parent.mainChild ?: break
            // after a comment that was written, Black's move needs its number again
            forceNumber = move(game, out, main, forceNumber)
            for (i in 1 until parent.children.size) {
                if (!out.style.variations) break
                val v = parent.children[i]
                out.add("(", glueNext = true)
                val from = out.sb.length - 1
                val commented = move(game, out, v, true)
                line(game, out, v, commented, depth + 1)
                out.glue(")")
                out.variations?.add(VariationSpan(from, out.sb.length, depth + 1))
                forceNumber = true
            }
            parent = main
        }
    }

    /** Writes one move; returns true if a comment was written after it. */
    private fun move(game: GameTree, out: Tokens, n: Node, forceNumber: Boolean): Boolean {
        val before = comment(out, n.commentBefore)
        val number = game.moveNumber(n)
        val white = !number.endsWith("...")
        val san = when {
            !out.style.readable -> n.san
            out.style.figurines -> if (n.san.startsWith("O-")) n.san else n.san.map { FIGURINE[it] ?: it }.joinToString("")
            else -> PieceLetters.apply(n.san, out.style.letters)
        }
        // A comment before the move separates it from its number in the reader's eyes: repeat it.
        val withNumber = white || forceNumber || before
        if (withNumber && out.style.readable) {
            out.add(number + san)                   // "1.d4" as one token
        } else if (withNumber) {
            // "12. e4" is two tokens for wrapping but must keep the blank.
            out.add(number); out.add(san)
        } else {
            out.add(san)
        }
        // the SAN is at the end of what was just written
        out.spans?.add(MoveSpan(out.sb.length - san.length, out.sb.length, n))
        for (nag in n.nags) {
            val sym = if (out.style.symbols) NAG_SYMBOLS[nag] else null
            if (sym != null) out.glue(sym) else out.add("$$nag")
        }
        return comment(out, n.commentAfter)
    }

    private val FIGURINE = mapOf('K' to '♔', 'Q' to '♕', 'R' to '♖', 'B' to '♗', 'N' to '♘')

    /** NAGs written as symbols when [PgnStyle.symbols] is on (move assessments stick to the move). */
    private val NAG_SYMBOLS = mapOf(1 to "!", 2 to "?", 3 to "!!", 4 to "??", 5 to "!?", 6 to "?!")

    /** Writes the part of a comment the style shows; returns true if something was written. */
    private fun comment(out: Tokens, raw: String): Boolean {
        if (raw.isEmpty()) return false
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
        if (text.isEmpty()) return false
        // "}" would end the comment early; there is no way to escape it in PGN.
        out.add("{" + text.replace('}', ')').replace('\n', ' ') + "}")
        return true
    }

    /** Collects tokens into lines of at most [wrap] characters. */
    private class Tokens(val sb: StringBuilder, val wrap: Int) {
        var spans: MutableList<MoveSpan>? = null
        var variations: MutableList<VariationSpan>? = null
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
