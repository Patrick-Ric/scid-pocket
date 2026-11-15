package io.github.patrickric.scidpocket.chess.analysis

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * A score of one position from White's point of view: pawns, or mate in n
 * ([mate] > 0: White mates, < 0: Black mates).
 */
data class Score(val pawns: Double, val mate: Int = 0) {
    /** Pawns, with mate as a large value (for formulas that clamp at 10 pawns anyway). */
    val asPawns: Double get() = if (mate > 0) 100.0 else if (mate < 0) -100.0 else pawns
}

/** Mistake classes as on Lichess. */
enum class Judgement(val nag: Int) { Inaccuracy(6), Mistake(2), Blunder(4) }

object Analysis {

    /** Winning percentage for White (0..100) as Lichess computes it, from at most 1000 centipawns. */
    fun winPercent(pawns: Double): Double {
        val cp = max(-1000.0, min(1000.0, (pawns * 100).roundToLong().toDouble()))
        return 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)
    }

    fun winPercent(s: Score): Double = if (s.mate > 0) 100.0 else if (s.mate < 0) 0.0 else winPercent(s.pawns)

    /**
     * Accuracy of White and Black as Lichess computes it (lila AccuracyPercent.scala): the mean of a
     * volatility weighted mean and the harmonic mean of the accuracies of their moves.
     * Ported from gameAccuracy in tools/analysis.tcl of Scid vs PC.
     * [scores]: White's view in pawns (null if unknown) of every position, from the start position.
     * Returns null for a side without a scored move.
     */
    fun gameAccuracy(scores: List<Double?>, startWhite: Boolean): Pair<Double?, Double?> {
        val wps = scores.map { s -> s?.let { winPercent(it) } }
        val n = wps.size
        val size = max(2, min(8, (n - 1) / 10))
        val windows = ArrayList<List<Double?>>()
        var i = 2
        while (i < min(size, n)) { windows.add(wps.subList(0, min(size, n))); i++ }
        i = 0
        while (i == 0 || i + size <= n) { windows.add(wps.subList(min(i, n), min(i + size, n))); i++ }
        val moves = arrayOf(ArrayList<DoubleArray>(), ArrayList<DoubleArray>())
        i = 0
        while (i + 1 < n) {
            val p = wps[i]
            val q = wps[i + 1]
            val window = windows.getOrNull(i)
            if (p != null && q != null && window != null && window.none { it == null }) {
                // the weight is the standard deviation of the winning percentages around the move
                val w = window.map { it!! }
                val mean = w.sum() / w.size
                val variance = w.sumOf { (it - mean) * (it - mean) } / w.size
                val white = (i % 2 == 0) == startWhite
                val loss = if (white) p - q else q - p
                val acc = if (loss <= 0) 100.0
                else max(0.0, min(100.0, 103.1668100711649 * exp(-0.04354415386753951 * loss) - 2.166924740191411))
                moves[if (white) 0 else 1].add(doubleArrayOf(acc, max(0.5, min(12.0, sqrt(variance)))))
            }
            i++
        }
        fun side(list: List<DoubleArray>): Double? {
            if (list.isEmpty()) return null
            var weights = 0.0
            var weighted = 0.0
            var inverse = 0.0
            for (m in list) {
                weights += m[1]
                weighted += m[0] * m[1]
                inverse += 1.0 / max(1.0, m[0])
            }
            return (weighted / weights + list.size / inverse) / 2
        }
        return side(moves[0]) to side(moves[1])
    }

    /**
     * Class of the move that led from a position with score [before] to one with score [after]
     * (both White's view), played by White if [whiteMoved]. Lichess rule (lila Advice.scala):
     * loss of winning chances on the scale -1..1 of at least 0.1 / 0.2 / 0.3.
     */
    fun judge(before: Score, after: Score, whiteMoved: Boolean): Judgement? {
        val delta = (winPercent(before) - winPercent(after)) / 50.0 * (if (whiteMoved) 1 else -1)
        return when {
            delta >= 0.3 -> Judgement.Blunder
            delta >= 0.2 -> Judgement.Mistake
            delta >= 0.1 -> Judgement.Inaccuracy
            else -> null
        }
    }

    /** Mean loss in centipawns per move for White and Black (scores clamped to +-10 pawns). */
    fun averageCentipawnLoss(scores: List<Double?>, startWhite: Boolean): Pair<Int?, Int?> {
        val sum = DoubleArray(2)
        val count = IntArray(2)
        for (i in 0 until scores.size - 1) {
            val p = scores[i]?.coerceIn(-10.0, 10.0) ?: continue
            val q = scores[i + 1]?.coerceIn(-10.0, 10.0) ?: continue
            val white = (i % 2 == 0) == startWhite
            val side = if (white) 0 else 1
            sum[side] += max(0.0, if (white) p - q else q - p) * 100
            count[side]++
        }
        return (if (count[0] > 0) (sum[0] / count[0]).roundToInt() else null) to (if (count[1] > 0) (sum[1] / count[1]).roundToInt() else null)
    }
}

/**
 * Traffic light colours for engine arrows, exactly as in Scid vs PC
 * (eval2tlcolor in board.tcl, drop2tl / drop2color / engineArrowDiffLabels in tools/analysis.tcl).
 * Colours are 0xRRGGBB.
 */
object TrafficLight {
    const val MAGENTA = 0xD000A0

    /** [eval] in pawns: good (> 0.2) is green, around 0 yellow, bad red. */
    fun evalColor(eval: Double): Int = when {
        eval > 0.2 -> {
            val ratio = (min(eval, 5.0) - 0.2) / 5.0
            (((1 - ratio) * 240).toInt() shl 16) or 0x00F800
        }
        eval > -0.2 -> 0xF8F800
        else -> {
            val ratio = (abs(max(eval, -5.0)) - 0.2) / 5.0
            0xF80000 or (((1 - ratio) * 240).toInt() shl 8)
        }
    }

    /** Maps the score drop to the best line (pawns, >= 0) onto the scale of [evalColor]. */
    fun dropToEval(drop: Double): Double = when {
        drop <= 0.1 -> 5.0
        drop <= 0.2 -> 1.0
        drop < 0.3 -> 1.0 - (drop - 0.2) * 8.0
        drop <= 0.9 -> 0.2 - (drop - 0.3) / 0.6 * 0.39
        drop < 1.0 -> -0.19 - (drop - 0.9) * 23.1
        drop <= 3.0 -> -2.5 - (drop - 1.0) / 2.0 * 2.5
        else -> -5.0
    }

    /**
     * Relative colour: [drop] to the best line; [mateForMover] is the mate score of this line seen
     * from the side to move (> 0: the mover mates = best green; < 0: the mover is mated = magenta).
     */
    fun dropColor(drop: Double, mateForMover: Int): Int = when {
        mateForMover > 0 -> evalColor(5.0)
        mateForMover < 0 -> MAGENTA
        else -> evalColor(dropToEval(drop))
    }

    /** Absolute colour: the score of the line itself, seen from the side to move. */
    fun absoluteColor(pawnsForMover: Double, mateForMover: Int): Int = when {
        mateForMover > 0 -> evalColor(5.0)
        mateForMover < 0 -> MAGENTA
        else -> evalColor(pawnsForMover)
    }

    /** Score in tenths without trailing ".0": "0.3", "-1.2", "2". */
    fun tenth(pawns: Double): String {
        val t = (pawns * 10).roundToLong() / 10.0
        return if (t == t.toLong().toDouble()) t.toLong().toString() else String.format(java.util.Locale.ROOT, "%.1f", t)
    }

    fun mateLabel(mateForMover: Int): String = (if (mateForMover < 0) "-M" else "M") + min(abs(mateForMover), 99)

    /** Label for the difference to the best line in tenths of a pawn; the best line gets "+". */
    fun diffLabel(best: Boolean, drop: Double): String = if (best) "+" else abs((drop * 10).roundToLong()).toString()
}
