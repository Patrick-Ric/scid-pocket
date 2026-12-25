package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.gamelogic.ChessParseError
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo

/**
 * Reads one game in PGN into a [GameTree]: tags, moves, variations, comments and NAGs.
 *
 * Rules:
 *  - A move that cannot be played ends its line with a warning. The rest of the game is kept.
 *  - Comment text is kept exactly as written (commands like [%eval 0.3] stay inside the text;
 *    they are split off later by the annotation parser).
 */
object PgnReader {

    private const val RESULTS = "1-0 0-1 1/2-1/2 * ½-½"

    private val CHESS960_VARIANTS = setOf("chess960", "chess 960", "fischerandom", "fischer random", "fischerrandom", "freestyle")
    private val STANDARD_VARIANTS = setOf("standard", "from position", "chess", "normal", "regular")

    /** NAG numbers of the move suffixes. */
    private val suffixNag = mapOf("!" to 1, "?" to 2, "!!" to 3, "??" to 4, "!?" to 5, "?!" to 6)

    fun read(pgn: String): GameTree = read(Scanner(pgn))

    /** Reads all games of a PGN text (a file with many games). */
    fun readAll(pgn: String): List<GameTree> {
        val s = Scanner(pgn)
        val list = ArrayList<GameTree>()
        while (true) {
            s.skipWhitespaceAndEscapeLines()
            if (s.atEnd()) break
            val before = s.pos
            val g = read(s)
            if (s.pos == before) s.pos++            // never loop on text that cannot be read
            else if (g.headers.isNotEmpty() || g.root.children.isNotEmpty() || g.root.commentAfter.isNotEmpty()) list.add(g)
        }
        return list
    }

    private fun read(s: Scanner): GameTree {
        val headers = LinkedHashMap<String, String>()
        readTags(s, headers)

        val start: Position = headers["FEN"]?.let { fen ->
            try { TextIO.readFEN(fen) } catch (e: ChessParseError) { null }
        } ?: TextIO.readFEN(TextIO.startPosFEN)

        val game = GameTree(start)
        game.headers.putAll(headers)
        if (headers.containsKey("FEN") && TextIO.toFEN(start) == TextIO.startPosFEN && headers["FEN"] != TextIO.startPosFEN) {
            game.warnings.add("FEN tag could not be read: ${headers["FEN"]}")
        }
        // Only standard chess: other variants (Chess960, Atomic, ...) have other rules.
        val variant = headers["Variant"]?.trim()?.lowercase() ?: ""
        // A "Chess960" game from the usual start position is ordinary chess (seen in real databases).
        val is960 = variant in CHESS960_VARIANTS && TextIO.toFEN(start) != TextIO.startPosFEN
        if (variant.isNotEmpty() && variant !in STANDARD_VARIANTS && (variant !in CHESS960_VARIANTS || is960)) {
            game.warnings.add("Variant not supported: ${headers["Variant"]}")
            skipGame(s)
            return game
        }
        readMoves(s, game)
        return game
    }

    // ---------------------------------------------------------------- tags

    private fun readTags(s: Scanner, headers: MutableMap<String, String>) {
        while (true) {
            s.skipWhitespaceAndEscapeLines()
            if (s.peek() != '[') return
            val save = s.pos
            s.pos++
            val name = StringBuilder()
            while (!s.atEnd() && (s.peek().isLetterOrDigit() || s.peek() == '_')) name.append(s.next())
            // PGN allows any white space between tag name and value, also a line break (seen in real files).
            while (!s.atEnd() && s.peek().isWhitespace()) s.pos++
            if (name.isEmpty() || s.peek() != '"') { s.pos = save; return }   // not a tag: movetext starts
            s.pos++
            val value = StringBuilder()
            while (!s.atEnd()) {
                val c = s.next()
                if (c == '\\' && !s.atEnd() && (s.peek() == '"' || s.peek() == '\\')) { value.append(s.next()); continue }
                if (c == '"') break
                if (c == '\n') break                                          // broken tag: stop at line end
                value.append(c)
            }
            while (!s.atEnd() && s.peek() != ']' && s.peek() != '\n') s.pos++
            if (s.peek() == ']') s.pos++
            headers[name.toString()] = value.toString()
        }
    }

    // ---------------------------------------------------------------- moves

    /** Moves the scanner to the start of the next game without reading the moves. */
    private fun skipGame(s: Scanner) {
        while (!s.atEnd()) {
            s.skipWhitespaceAndEscapeLines()
            when (s.peek()) {
                '{' -> { s.pos++; s.readUntil('}') }
                ';' -> s.readUntil('\n')
                '[' -> if (looksLikeTag(s)) return else s.pos++
                else -> if (!s.atEnd()) s.pos++
            }
        }
    }

    /** State of one line (main line or variation) while reading. */
    private class Line(var node: Node, var pos: Position) {
        val startNode = node                   // node this line started from (no move of its own yet)
        var pendingComment = StringBuilder()   // comment before the next move
        var dead = false                       // an unreadable move was found: skip the rest of this line
    }

    private fun readMoves(s: Scanner, game: GameTree) {
        val stack = ArrayList<Line>()
        var line = Line(game.root, Position(game.startPosition))
        val ui = UndoInfo()

        while (true) {
            s.skipWhitespaceAndEscapeLines()
            if (s.atEnd()) break
            val c = s.peek()
            when {
                c == '{' -> {
                    s.pos++
                    val text = s.readUntil('}').trim().replace(Regex("\\s*\\n\\s*"), " ")
                    addComment(line, text)
                }
                c == ';' -> {
                    s.pos++
                    addComment(line, s.readUntil('\n').trim())
                }
                c == '(' -> {
                    s.pos++
                    // A variation is an alternative to the last move of the current line.
                    val last = line.node
                    val parent = last.parent
                    val sub = if (parent == null || line.dead) {
                        Line(last, Position(line.pos)).also { it.dead = true }
                    } else {
                        Line(parent, game.positionAt(parent))
                    }
                    stack.add(line)
                    line = sub
                }
                c == ')' -> {
                    s.pos++
                    if (stack.isNotEmpty()) {
                        flushPending(line)
                        line = stack.removeAt(stack.size - 1)
                    }
                }
                c == '$' -> {
                    s.pos++
                    val num = s.readWhile { it.isDigit() }
                    val nag = num.toIntOrNull()
                    if (nag != null && !line.dead && !line.node.isRoot) line.node.nags.add(nag)
                }
                c == '[' && stack.isEmpty() && looksLikeTag(s) -> break       // next game starts
                else -> {
                    var tok = s.readWhile { !it.isWhitespace() && it !in "{}();$" }
                    if (tok.isEmpty()) { s.pos++; continue }
                    if (tok in RESULTS.split(' ')) {
                        if (stack.isEmpty()) break else continue
                    }
                    // "12." / "12..." / "12.e4" / "..."
                    val m = Regex("^(\\d+)?\\.*").find(tok)
                    if (m != null && m.value.isNotEmpty() && (m.value.contains('.') || m.value.length == tok.length)) {
                        tok = tok.substring(m.value.length)
                        if (tok.isEmpty()) continue
                    }
                    if (line.dead) continue
                    // move suffixes
                    var nag = 0
                    val suffix = tok.takeLastWhile { it == '!' || it == '?' }
                    if (suffix.isNotEmpty()) {
                        nag = suffixNag[suffix] ?: 0
                        tok = tok.dropLast(suffix.length)
                    }
                    if (tok.isEmpty() || tok.none { it.isLetterOrDigit() } && tok != "--") continue   // "+-", "=" and the like
                    if (tok == "Z0" || tok == "0000" || tok == "@@@@") tok = "--"
                    val move = try { TextIO.stringToMove(line.pos, tok) } catch (e: RuntimeException) { null }
                    if (move == null) {
                        game.warnings.add("Move not understood: ${game.moveNumber(dummyChild(line.node))} $tok")
                        line.dead = true
                        continue
                    }
                    val san = San.of(line.pos, move)
                    val node = line.node.addChild(move, san)
                    // also a null move ("--", from = to = a1): Position.makeMove clears the en passant square and counts
                    // the move, as GameTree.positionAt does; only switching the side kept a stale en passant square, and a
                    // pawn could then "capture" onto an empty square (review 25.12.2026, F11)
                    line.pos.makeMove(move, ui)
                    if (line.pendingComment.isNotEmpty()) {
                        node.commentBefore = line.pendingComment.toString()
                        line.pendingComment = StringBuilder()
                    }
                    if (nag != 0) node.nags.add(nag)
                    line.node = node
                }
            }
        }
    }

    /** Helper so that moveNumber() can name the move that failed (the one after [parent]). */
    private fun dummyChild(parent: Node): Node = Node(parent, null, "")

    private fun addComment(line: Line, text: String) {
        if (text.isEmpty() || line.dead) return
        val n = line.node
        // Directly after "(" (no move in this line yet) the comment belongs before the next move.
        // The same holds at the very start of the game, where it becomes the comment of the root.
        val lineHasMove = line.node !== line.startNode
        if (!lineHasMove && !n.isRoot) {
            if (line.pendingComment.isNotEmpty()) line.pendingComment.append(' ')
            line.pendingComment.append(text)
        } else {
            n.commentAfter = if (n.commentAfter.isEmpty()) text else n.commentAfter + " " + text
        }
    }

    private fun flushPending(line: Line) {
        if (line.pendingComment.isNotEmpty() && !line.node.isRoot) {
            val n = line.node
            n.commentAfter = if (n.commentAfter.isEmpty()) line.pendingComment.toString() else n.commentAfter + " " + line.pendingComment
        }
    }

    private fun looksLikeTag(s: Scanner): Boolean {
        var i = s.pos + 1
        val t = s.text
        while (i < t.length && (t[i].isLetterOrDigit() || t[i] == '_')) i++
        if (i == s.pos + 1) return false
        while (i < t.length && t[i].isWhitespace()) i++
        return i < t.length && t[i] == '"'
    }

    // ---------------------------------------------------------------- scanner

    private class Scanner(val text: String) {
        var pos = 0
        fun atEnd() = pos >= text.length
        fun peek(): Char = if (pos < text.length) text[pos] else '\u0000'
        fun next(): Char = text[pos++]

        /** Skips white space and lines that start with '%' (PGN escape lines). */
        fun skipWhitespaceAndEscapeLines() {
            while (pos < text.length) {
                val c = text[pos]
                if (c.isWhitespace() || c == '﻿') { pos++; continue }
                if (c == '%' && (pos == 0 || text[pos - 1] == '\n')) {
                    while (pos < text.length && text[pos] != '\n') pos++
                    continue
                }
                break
            }
        }

        fun readUntil(end: Char): String {
            val start = pos
            while (pos < text.length && text[pos] != end) pos++
            val r = text.substring(start, pos)
            if (pos < text.length) pos++
            return r
        }

        inline fun readWhile(cond: (Char) -> Boolean): String {
            val start = pos
            while (pos < text.length && cond(text[pos])) pos++
            return text.substring(start, pos)
        }
    }
}
