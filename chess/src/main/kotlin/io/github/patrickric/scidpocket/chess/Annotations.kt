package io.github.patrickric.scidpocket.chess

import java.util.Locale

/** Engine score from a `[%eval ...]` command: pawns from White's point of view, or mate in n. */
data class Eval(val pawns: Double?, val mate: Int?, val depth: Int?) {
    override fun toString(): String = buildString {
        if (mate != null) append('#').append(mate)
        else append(formatPawns(pawns ?: 0.0))
        if (depth != null) append(',').append(depth)
    }

    companion object {
        fun formatPawns(p: Double): String {
            // Lichess writes "0.17", "0.3", "0.0", "-1.25": at most two decimals, at least one.
            var s = String.format(Locale.ROOT, "%.2f", p)
            if (s.endsWith("0")) s = s.dropLast(1)
            if (s == "-0.0") s = "0.0"
            return s
        }
    }
}

/** An arrow from `[%cal ...]`. [color] is the letter of the command: G green, R red, Y yellow, B blue. */
data class Arrow(val color: Char, val from: Int, val to: Int)

/** A marked square from `[%csl ...]`. */
data class SquareMark(val color: Char, val square: Int)

/**
 * A PGN comment split into the known commands and the free text.
 * Squares are numbered as in DroidFish (a1 = 0, h8 = 63). Times are in seconds.
 *
 * The comment text in [Node] stays the original string; this class is the structured view of
 * it. [format] writes the canonical form: %eval, %clk, %emt, %cal, %csl, unknown commands, text.
 */
data class CommentData(
    val eval: Eval? = null,
    val clock: Double? = null,
    val moveTime: Double? = null,
    val arrows: List<Arrow> = emptyList(),
    val marks: List<SquareMark> = emptyList(),
    /** Commands this app does not know, exactly as written, for example "[%tqu ...]". */
    val unknown: List<String> = emptyList(),
    val text: String = "",
) {
    fun format(): String {
        val parts = ArrayList<String>()
        if (eval != null) parts.add("[%eval $eval]")
        if (clock != null) parts.add("[%clk ${formatTime(clock)}]")
        if (moveTime != null) parts.add("[%emt ${formatTime(moveTime)}]")
        if (arrows.isNotEmpty()) parts.add("[%cal " + arrows.joinToString(",") { "${it.color}${squareName(it.from)}${squareName(it.to)}" } + "]")
        if (marks.isNotEmpty()) parts.add("[%csl " + marks.joinToString(",") { "${it.color}${squareName(it.square)}" } + "]")
        parts.addAll(unknown)
        if (text.isNotEmpty()) parts.add(text)
        return parts.joinToString(" ")
    }

    companion object {
        val EMPTY = CommentData()
        private val COMMAND = Regex("\\[%(\\w+)\\s*([^\\]]*)\\]")

        fun parse(comment: String): CommentData {
            if (!comment.contains("[%")) return if (comment.isEmpty()) EMPTY else CommentData(text = comment)
            var eval: Eval? = null
            var clock: Double? = null
            var moveTime: Double? = null
            val arrows = ArrayList<Arrow>()
            val marks = ArrayList<SquareMark>()
            val unknown = ArrayList<String>()
            val text = COMMAND.replace(comment) { m ->
                val value = m.groupValues[2].trim()
                var known = true
                when (m.groupValues[1]) {
                    "eval" -> parseEval(value)?.let { eval = it } ?: run { known = false }
                    "clk" -> parseTime(value)?.let { clock = it } ?: run { known = false }
                    "emt" -> parseTime(value)?.let { moveTime = it } ?: run { known = false }
                    "cal" -> parseArrows(value)?.let { arrows.addAll(it) } ?: run { known = false }
                    "csl" -> parseMarks(value)?.let { marks.addAll(it) } ?: run { known = false }
                    else -> known = false
                }
                if (!known) unknown.add(m.value)
                ""
            }.trim().replace(Regex(" {2,}"), " ")
            return CommentData(eval, clock, moveTime, arrows, marks, unknown, text)
        }

        fun parseEval(s: String): Eval? {
            val parts = s.split(',')
            if (parts.isEmpty() || parts.size > 2) return null
            val depth = if (parts.size == 2) parts[1].trim().toIntOrNull() ?: return null else null
            val v = parts[0].trim()
            return if (v.startsWith("#")) {
                Eval(null, v.substring(1).toIntOrNull() ?: return null, depth)
            } else {
                // only a finite number: "NaN" or "Infinity" (toDoubleOrNull takes them) made the score bar throw
                // in roundToLong(); such a command stays in the comment as written (review 25.12.2026, F14)
                Eval(v.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null, null, depth)
            }
        }

        /** "1:30:56", "0:00:05.3", "12:03" or "45" -> seconds. */
        fun parseTime(s: String): Double? {
            val parts = s.split(':')
            if (parts.isEmpty() || parts.size > 3) return null
            var total = 0.0
            for ((i, p) in parts.withIndex()) {
                val last = i == parts.size - 1
                val v = (if (last) p.toDoubleOrNull() else p.toIntOrNull()?.toDouble()) ?: return null
                // "NaN" / "Infinity" are no time: the time display threw in roundToLong() (review F14)
                if (v < 0 || !v.isFinite()) return null
                total = total * 60 + v
            }
            return total
        }

        /** Seconds -> "h:mm:ss" (with tenths if there are any), as Lichess writes it. */
        fun formatTime(seconds: Double): String {
            val tenths = Math.round(seconds * 10)
            val whole = tenths / 10
            val h = whole / 3600
            val m = whole / 60 % 60
            val s = whole % 60
            val base = String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
            return if (tenths % 10 == 0L) base else "$base.${tenths % 10}"
        }

        private fun parseArrows(s: String): List<Arrow>? {
            if (s.isEmpty()) return emptyList()
            return s.split(',').map { item ->
                val t = item.trim()
                if (t.length != 5 || !t[0].isLetter()) return null
                Arrow(t[0], squareOf(t, 1) ?: return null, squareOf(t, 3) ?: return null)
            }
        }

        private fun parseMarks(s: String): List<SquareMark>? {
            if (s.isEmpty()) return emptyList()
            return s.split(',').map { item ->
                val t = item.trim()
                if (t.length != 3 || !t[0].isLetter()) return null
                SquareMark(t[0], squareOf(t, 1) ?: return null)
            }
        }

        private fun squareOf(s: String, i: Int): Int? {
            val x = s[i] - 'a'
            val y = s[i + 1] - '1'
            return if (x in 0..7 && y in 0..7) y * 8 + x else null
        }

        fun squareName(sq: Int): String = "${'a' + (sq and 7)}${'1' + (sq shr 3)}"
    }
}

/** Structured view of the comment after the move of this node. */
val Node.annotation: CommentData get() = CommentData.parse(commentAfter)
