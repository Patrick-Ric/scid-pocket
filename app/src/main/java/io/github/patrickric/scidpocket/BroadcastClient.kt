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
/** A tournament with its rounds; [group]: the other parts of the same event ("Open A", "Open B"), may be empty. */
class BcTourData(val tour: BcTour, val rounds: List<BcRound>, val defaultRoundId: String?, val group: List<BcGroupTour> = emptyList())

/** A part of a tournament group: [live] = games are being played now. */
data class BcGroupTour(val id: String, val name: String, val live: Boolean)

/**
 * A row of the player list of a tournament (Scid vs Qt / Scid vs PC ::cloud::broadcastPlayer):
 * rank, score of [played] games, performance and rating change ([Int.MIN_VALUE] = unknown).
 */
data class BcStanding(
    val name: String, val title: String, val rating: Int, val fed: String, val fideId: Long,
    val played: Int, val score: Double, val rank: Int, val performance: Int, val ratingDiff: Int,
) {
    /** How Lichess addresses the player in /players/{id}: the FIDE id, else the name (::cloud::playerId). */
    val playerId: String get() = if (fideId > 0) fideId.toString() else name
}

/** A game of a player in a tournament: [points] "1", "1/2", "0", or "*" not played yet. */
data class BcPlayerGame(val roundId: String, val gameId: String, val opponent: BcStanding, val white: Boolean, val points: String, val ratingDiff: Int)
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
        return tourData(o)
    }

    /** Tournaments found at Lichess for [query] (as "Search" of Scid vs Qt), page by page. */
    fun search(query: String, page: Int = 1): BcTop {
        val o = JSONObject(get("$BASE/api/broadcast/search?q=" + java.net.URLEncoder.encode(query, "UTF-8") + "&page=$page"))
        return BcTop(emptyList(), o.optJSONArray("currentPageResults").objects().map(::entry), if (o.isNull("nextPage")) null else o.optInt("nextPage"))
    }

    /** The player list of a tournament, by rank (Scid vs Qt: "Spieler"). */
    fun players(tourId: String): List<BcStanding> = parsePlayers(get("$BASE/broadcast/$tourId/players"))

    /** A player of a tournament with his games. */
    fun playerGames(tourId: String, playerId: String): Pair<BcStanding, List<BcPlayerGame>> =
        parsePlayerGames(get("$BASE/broadcast/$tourId/players/" + java.net.URLEncoder.encode(playerId, "UTF-8").replace("+", "%20")))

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

    internal fun tourData(o: JSONObject): BcTourData {
        val group = o.optJSONObject("group")?.optJSONArray("tours").objects().map { BcGroupTour(it.getString("id"), it.optString("name"), it.optBoolean("live", false)) }
        return BcTourData(tour(o.getJSONObject("tour")), o.optJSONArray("rounds").objects().map(::round), o.optString("defaultRoundId").ifEmpty { null }, group)
    }

    internal fun standing(o: JSONObject): BcStanding {
        // performance and rating change come per time control ("standard", "rapid", ...): the first one
        fun firstInt(x: Any?): Int = when (x) {
            is Number -> x.toInt()
            is JSONObject -> x.keys().asSequence().firstOrNull()?.let { k -> x.opt(k).let { v -> if (v is JSONObject) v.optInt("rating", Int.MIN_VALUE) else firstInt(v) } } ?: Int.MIN_VALUE
            else -> Int.MIN_VALUE
        }
        return BcStanding(
            o.optString("name"), o.optString("title"), o.optInt("rating", 0), o.optString("fed"), o.optLong("fideId", 0),
            o.optInt("played", 0), o.optDouble("score", 0.0).let { if (it.isNaN()) 0.0 else it }, o.optInt("rank", 0),
            firstInt(o.opt("performances")), firstInt(o.opt("ratingDiffs")),
        )
    }

    internal fun parsePlayers(json: String): List<BcStanding> = JSONArray(json).objects().map(::standing)

    internal fun parsePlayerGames(json: String): Pair<BcStanding, List<BcPlayerGame>> {
        val o = JSONObject(json)
        val games = o.optJSONArray("games").objects().map { g ->
            BcPlayerGame(
                g.optString("round"), g.optString("id"), standing(g.optJSONObject("opponent") ?: JSONObject()),
                g.optString("color") != "black", g.optString("points").ifEmpty { "*" }, g.optInt("ratingDiff", Int.MIN_VALUE),
            )
        }
        return standing(o) to games
    }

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
