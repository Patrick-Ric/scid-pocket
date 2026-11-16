package io.github.patrickric.scidpocket.chess.analysis

import kotlin.math.ceil
import kotlin.math.max

/**
 * Time used per half move, from the clock times of a game ([%clk]) or the move times ([%emt]).
 * The same calculation as Patrick's time graph patch for Scid vs PC (tools/graphs.tcl,
 * GuessIncrement and ClockTimes): the increment comes from a TimeControl tag in standard form,
 * else it is guessed from the clocks; where a clock goes up by much more than the increment, time
 * was added (for example after move 40), taken from the tag or guessed from both clocks.
 */
object MoveTimes {
    private val USUAL_INCREMENTS = intArrayOf(1, 2, 3, 4, 5, 10, 15, 20, 30, 60)

    /**
     * Seconds per half move. [clocks]: seconds on the clock after each move (White, Black, White ...),
     * null where missing; [moveTimes]: [%emt] values. The clocks are used if there are more of them
     * than move times. The result has one entry per half move, null where nothing is known.
     */
    fun of(clocks: List<Double?>, moveTimes: List<Double?>, timeControl: String): List<Double?> {
        if (clocks.count { it != null } > 1 && clocks.count { it != null } > moveTimes.count { it != null }) {
            return fromClocks(clocks, timeControl)
        }
        return moveTimes
    }

    /**
     * Seconds per half move from clock times (White, Black, White ...). A missing clock (null) makes
     * that move and the next move of the same side unknown; the Tcl code stops at the first gap,
     * here the rest of the game is still shown. Without gaps the result is the same as in Tcl.
     */
    fun fromClocks(clocks: List<Double?>, timeControl: String): List<Double?> {
        val first = clocks.firstOrNull() ?: return clocks.map { null }
        // the start time is guessed so that the first move took about one second
        val start = ceil(max(first, clocks.getOrNull(1) ?: first) + 0.1)
        val tc = timeControl.trim()
        var inc = 0
        val added = ArrayList<Int>()
        if (tc.isNotEmpty() && tc.all { it.isDigit() || it in "/+:" }) {
            // "40/5400+30:1800+30": increment 30 s, 1800 s added after the first period
            val periods = tc.split(':')
            for ((k, period) in periods.withIndex()) {
                val p = period.replace(Regex("^[0-9]+/"), "")
                val seconds = p.substringBefore('+').toIntOrNull() ?: 0
                val i = if ('+' in p) p.substringAfter('+').toIntOrNull() ?: 0 else 0
                if (i > inc) inc = i
                if (k > 0) added.add(seconds)
            }
        } else {
            inc = guessIncrement(clocks)
        }
        return clockTimes(clocks, start, inc, added)
    }

    /** The biggest usual increment that at least three moves need. */
    fun guessIncrement(clocks: List<Double?>): Int {
        var inc = 0
        var lower = 0
        for (i in USUAL_INCREMENTS) {
            var n = 0
            for (k in 2 until clocks.size) {
                val a = clocks[k] ?: continue
                val b = clocks[k - 2] ?: continue
                val rise = a - b
                if (rise > lower && rise <= i) n++
            }
            if (n >= 3) inc = i
            lower = i
        }
        return inc
    }

    /**
     * Move times from the clocks. Where a clock goes up by more than the increment plus two minutes,
     * time was added; if the tag does not say how much, it is guessed from both clocks, rounded up
     * to 5 minutes. Bad clock data could give negative times; they are shown as zero.
     */
    fun clockTimes(clocks: List<Double?>, start: Double, inc: Int, addedFromTag: List<Int>): List<Double?> {
        val added = ArrayList(addedFromTag)
        val tagged = added.size
        var result = emptyList<Double?>()
        for (pass in 1..2) {
            val prev = arrayOf<Double?>(start, start)
            val jump = intArrayOf(0, 0)
            val out = ArrayList<Double?>(clocks.size)
            for ((k, clk) in clocks.withIndex()) {
                val side = k % 2
                val before = prev[side]
                prev[side] = clk
                if (clk == null || before == null) { out.add(null); continue }
                var emt = before - clk + inc
                if (emt < -120) {
                    val j = jump[side]++
                    if (pass == 1) {
                        val guess = ceil(-emt / 300.0).toInt() * 300
                        if (j >= added.size) added.add(guess)
                        else if (j >= tagged && guess > added[j]) added[j] = guess
                    }
                    emt += added.getOrElse(j) { 0 }
                }
                out.add(if (emt < 0) 0.0 else emt)
            }
            result = out
        }
        return result
    }
}
