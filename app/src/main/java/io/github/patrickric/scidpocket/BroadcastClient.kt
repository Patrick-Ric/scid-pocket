package io.github.patrickric.scidpocket

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A tournament of Lichess Broadcast. [dates]: first and last day (ms), may be empty. */
data class BcTour(
    val id: String, val name: String, val slug: String, val tier: Int,
    val format: String, val timeControl: String, val location: String, val players: String,
    val dates: List<Long>, val url: String,
)

/** A round. [ongoing] = games are being played now. */
data class BcRound(val id: String, val name: String, val startsAt: Long, val ongoing: Boolean, val finished: Boolean, val url: String)

/** One entry of the list of broadcasts: a tournament with its current (or next, or last) round. */
data class BcEntry(val tour: BcTour, val round: BcRound?)

/** A player of a broadcast game. [clockMs] < 0 = unknown. */
data class BcPlayer(val name: String, val title: String, val rating: Int, val fed: String, val clockMs: Long)

/** A game of a round as the round overview shows it: current position, players, clocks, status ("*" = running). */
data class BcGame(
    val id: String, val name: String, val fen: String, val lastMove: String,
    val white: BcPlayer, val black: BcPlayer, val status: String, val thinkTime: Int,
) {
    val running: Boolean get() = status == "*"
}

class BcRoundData(val tour: BcTour, val round: BcRound, val games: List<BcGame>)
class BcTourData(val tour: BcTour, val rounds: List<BcRound>, val defaultRoundId: String?)
class BcTop(val active: List<BcEntry>, val past: List<BcEntry>, val nextPage: Int?)

/**
 * The public Lichess Broadcast API (as the Lichess app uses it: lichess-mobile
 * lib/src/model/broadcast/broadcast_repository.dart). No account needed.
 */
object BroadcastClient {
    private const val BASE = "https://lichess.org"

    fun top(page: Int = 1): BcTop {
        val o = JSONObject(get("$BASE/api/broadcast/top?page=$page"))
        val active = o.optJSONArray("active").objects().map(::entry)
        val upcoming = o.optJSONArray("upcoming").objects().map(::entry)
        val pastObj = o.optJSONObject("past")
        val past = pastObj?.optJSONArray("currentPageResults").objects().map(::entry)
        val next = pastObj?.let { if (it.isNull("nextPage")) null else it.optInt("nextPage") }
        return BcTop(active + upcoming, past, next)
    }

    fun tour(id: String): BcTourData {
        val o = JSONObject(get("$BASE/api/broadcast/$id"))
        return BcTourData(tour(o.getJSONObject("tour")), o.optJSONArray("rounds").objects().map(::round), o.optString("defaultRoundId").ifEmpty { null })
    }

    fun round(id: String): BcRoundData {
        val o = JSONObject(get("$BASE/api/broadcast/-/-/$id"))
        return BcRoundData(tour(o.getJSONObject("tour")), round(o.getJSONObject("round")), o.optJSONArray("games").objects().map(::game))
    }

    /** All games of a round as PGN (moves, clocks, Lichess's evaluations and comments). */
    fun roundPgn(id: String): String = get("$BASE/api/broadcast/round/$id.pgn")

    /** One game of a round (a broadcast round is a Lichess study, a game one of its chapters). */
    fun gamePgn(roundId: String, gameId: String): String = get("$BASE/api/study/$roundId/$gameId.pgn?clocks=true&comments=true")

    /** All games of all rounds of a tournament as PGN. */
    fun tourPgn(id: String): String = get("$BASE/api/broadcast/$id.pgn")

    // ------------------------------------------------------------------ parsing

    internal fun entry(o: JSONObject) = BcEntry(tour(o.getJSONObject("tour")), o.optJSONObject("round")?.let(::round))

    internal fun tour(o: JSONObject): BcTour {
        val info = o.optJSONObject("info") ?: JSONObject()
        val dates = o.optJSONArray("dates")?.let { a -> (0 until a.length()).map { a.getLong(it) } } ?: emptyList()
        return BcTour(
            o.getString("id"), o.optString("name"), o.optString("slug"), o.optInt("tier", 0),
            info.optString("format"), info.optString("tc").ifEmpty { info.optString("fideTC") },
            info.optString("location"), info.optString("players"), dates, o.optString("url"),
        )
    }

    internal fun round(o: JSONObject) = BcRound(
        o.getString("id"), o.optString("name"), o.optLong("startsAt", 0),
        o.optBoolean("ongoing", false), o.optBoolean("finished", false), o.optString("url"),
    )

    internal fun game(o: JSONObject): BcGame {
        val ps = o.optJSONArray("players").objects().map { p ->
            BcPlayer(
                p.optString("name"), p.optString("title"), p.optInt("rating", 0), p.optString("fed"),
                if (p.has("clock")) p.optLong("clock") * 10 else -1,             // centiseconds
            )
        }
        val none = BcPlayer("?", "", 0, "", -1)
        return BcGame(
            o.getString("id"), o.optString("name"), o.optString("fen"), o.optString("lastMove"),
            ps.getOrElse(0) { none }, ps.getOrElse(1) { none }, o.optString("status", "*"), o.optInt("thinkTime", -1),
        )
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "ScidPocket")
        try {
            val code = c.responseCode
            if (code == 429) throw IOException("429")
            if (code != 200) throw IOException("HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
