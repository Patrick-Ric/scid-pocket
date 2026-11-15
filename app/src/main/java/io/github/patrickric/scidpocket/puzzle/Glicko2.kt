package io.github.patrickric.scidpocket.puzzle

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** A Glicko-2 rating: [rating] and [deviation] on the usual scale (1500, 350), [volatility] as in the paper. */
data class Glicko(val rating: Double, val deviation: Double, val volatility: Double) {
    /** Lichess shows a "?" while the deviation is high. */
    val provisional: Boolean get() = deviation > 110.0
}

/**
 * Glicko-2 as described by Mark Glickman ("Example of the Glicko-2 system", 2013), the system that
 * Lichess uses for puzzle ratings. One rating period = one puzzle.
 */
object Glicko2 {
    private const val SCALE = 173.7178
    private const val EPSILON = 0.000001

    /** Start values of a new player on Lichess (puzzles). */
    val START = Glicko(1500.0, 500.0, 0.09)

    /** One game (puzzle) against an opponent with [rating]/[deviation]; [score] 1 = won, 0 = lost. */
    class Result(val rating: Double, val deviation: Double, val score: Double)

    fun update(player: Glicko, results: List<Result>, tau: Double = 0.75, minDeviation: Double = 45.0, maxDeviation: Double = 500.0): Glicko {
        val mu = (player.rating - 1500.0) / SCALE
        val phi = player.deviation / SCALE
        if (results.isEmpty()) {
            val p = sqrt(phi * phi + player.volatility * player.volatility)
            return player.copy(deviation = (p * SCALE).coerceIn(minDeviation, maxDeviation))
        }
        var vInv = 0.0
        var deltaSum = 0.0
        for (r in results) {
            val muJ = (r.rating - 1500.0) / SCALE
            val phiJ = r.deviation / SCALE
            val g = g(phiJ)
            val e = 1.0 / (1.0 + exp(-g * (mu - muJ)))
            vInv += g * g * e * (1 - e)
            deltaSum += g * (r.score - e)
        }
        val v = 1.0 / vInv
        val delta = v * deltaSum

        // new volatility (Illinois algorithm, step 5 of the paper)
        val a = ln(player.volatility * player.volatility)
        fun f(x: Double): Double {
            val ex = exp(x)
            val d = phi * phi + v + ex
            return ex * (delta * delta - phi * phi - v - ex) / (2 * d * d) - (x - a) / (tau * tau)
        }
        var bigA = a
        var bigB: Double
        if (delta * delta > phi * phi + v) {
            bigB = ln(delta * delta - phi * phi - v)
        } else {
            var k = 1
            while (f(a - k * tau) < 0) k++
            bigB = a - k * tau
        }
        var fA = f(bigA)
        var fB = f(bigB)
        var guard = 0
        while (abs(bigB - bigA) > EPSILON && guard++ < 100) {
            val c = bigA + (bigA - bigB) * fA / (fB - fA)
            val fC = f(c)
            if (fC * fB <= 0) { bigA = bigB; fA = fB } else fA /= 2
            bigB = c
            fB = fC
        }
        val sigma = exp(bigA / 2)

        val phiStar = sqrt(phi * phi + sigma * sigma)
        val phiNew = 1.0 / sqrt(1.0 / (phiStar * phiStar) + 1.0 / v)
        val muNew = mu + phiNew * phiNew * deltaSum
        return Glicko(muNew * SCALE + 1500.0, (phiNew * SCALE).coerceIn(minDeviation, maxDeviation), sigma)
    }

    private fun g(phi: Double) = 1.0 / sqrt(1.0 + 3.0 * phi * phi / (PI * PI))
}
