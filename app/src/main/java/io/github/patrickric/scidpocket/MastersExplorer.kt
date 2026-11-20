package io.github.patrickric.scidpocket

import android.content.Context
import android.util.Log
import io.github.patrickric.scidpocket.scidcore.TreeMove
import io.github.patrickric.scidpocket.scidcore.TreeResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A game of the Lichess masters database (its id loads the PGN). [winner]: "white", "black" or null (draw). */
data class MastersGame(
    val id: String, val white: String, val whiteElo: Int, val black: String, val blackElo: Int,
    val winner: String?, val year: Int,
) {
    val resultText: String get() = when (winner) { "white" -> "1-0"; "black" -> "0-1"; else -> "½-½" }
}

/** Moves of a position in the masters database (as a Scid tree) and its best games. */
class MastersResult(val tree: TreeResult, val games: List<MastersGame>)

/**
 * The masters database of the Lichess opening explorer (over-the-board games of players rated 2200
 * and more since 1952; Patrick 20.11.: "Lichess Master"), shown in the tree panel as a base of its own.
 * Needs no account (the database of Lichess games needs one since 2025: answer 401). Answers are kept
 * in a cache of [CACHE_SIZE] positions, as the cloud evaluations; without the switch "ask the server"
 * of the cloud only the cache is used.
 */
class MastersExplorer(context: Context, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "masters-cache.txt")
    /** key (FEN without move counters) -> (time in s, compact entry); oldest first */
    private val cache = LinkedHashMap<String, Pair<Long, String>>(256, 0.75f, true)
    private var loaded = false
    private var saveJob: Job? = null

    val cacheCount: Int get() { load(); return cache.size }

    /** The result for [fen] from the cache, or from Lichess when [online]; null = not known (offline or error). */
    suspend fun lookup(fen: String, online: Boolean): MastersResult? = withContext(Dispatchers.IO) {
        load()
        val key = key(fen)
        val hit = synchronized(cache) { cache[key] }
        if (hit != null || !online) return@withContext hit?.let { decode(fen, it.second) }
        val body = try { get("$BASE?fen=" + URLEncoder.encode(fen, "UTF-8") + "&topGames=15&moves=20") } catch (e: IOException) {
            Log.i(TAG, "masters: $e")
            return@withContext null
        }
        val compact = encode(JSONObject(body))
        synchronized(cache) {
            cache[key] = System.currentTimeMillis() / 1000 to compact
            while (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
        }
        scheduleSave()
        decode(fen, compact)
    }

    /** PGN of a masters game (with event, date and Elo). */
    suspend fun gamePgn(id: String): String = withContext(Dispatchers.IO) { get("$BASE/pgn/$id") }

    private fun load() {
        if (loaded) return
        loaded = true
        if (!file.exists()) return
        try {
            synchronized(cache) {
                for (line in file.readLines()) {
                    val f = line.split('\t')
                    if (f.size == 3) cache[f[0]] = (f[1].toLongOrNull() ?: 0L) to f[2]
                }
            }
        } catch (e: Exception) { Log.w(TAG, "masters cache", e) }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(5000)
            withContext(Dispatchers.IO) {
                val text = synchronized(cache) { cache.entries.joinToString("") { (k, v) -> "$k\t${v.first}\t${v.second}\n" } }
                try {
                    val tmp = File(file.path + ".tmp")
                    tmp.writeText(text)
                    tmp.renameTo(file)
                } catch (e: Exception) { Log.w(TAG, "masters save", e) }
            }
        }
    }

    companion object {
        private const val TAG = "ScidPocket"
        private const val BASE = "https://explorer.lichess.ovh/masters"
        const val CACHE_SIZE = 5000

        /** The explorer does not care for the move counters: one entry per position. */
        fun key(fen: String) = fen.split(' ').take(4).joinToString(" ")

        // separators that never stand in names ("Carlsen, M." has a comma): part, record, field
        private const val PART = '\u001D'
        private const val REC = '\u001E'
        private const val FLD = '\u001F'

        /**
         * The answer in one short line: moves (san, white, draws, black, average rating) and best games
         * (id, white, elo, black, elo, winner, year), separated by ASCII group/record/unit separators.
         */
        fun encode(o: JSONObject): String {
            val sb = StringBuilder()
            val moves = o.optJSONArray("moves")
            if (moves != null) for (i in 0 until moves.length()) {
                val m = moves.getJSONObject(i)
                if (i > 0) sb.append(REC)
                sb.append(m.optString("san")).append(FLD).append(m.optLong("white")).append(FLD).append(m.optLong("draws"))
                    .append(FLD).append(m.optLong("black")).append(FLD).append(m.optInt("averageRating"))
            }
            sb.append(PART)
            val games = o.optJSONArray("topGames")
            if (games != null) for (i in 0 until games.length()) {
                val g = games.getJSONObject(i)
                fun clean(s: String) = s.replace(Regex("[\u001D\u001E\u001F\t\n\r]"), " ")
                val w = g.optJSONObject("white") ?: JSONObject()
                val b = g.optJSONObject("black") ?: JSONObject()
                if (i > 0) sb.append(REC)
                sb.append(g.optString("id")).append(FLD).append(clean(w.optString("name"))).append(FLD).append(w.optInt("rating"))
                    .append(FLD).append(clean(b.optString("name"))).append(FLD).append(b.optInt("rating"))
                    .append(FLD).append(if (g.isNull("winner")) "" else g.optString("winner")).append(FLD).append(g.optInt("year"))
            }
            return sb.toString()
        }

        fun decode(fen: String, s: String): MastersResult {
            val (movePart, gamePart) = s.split(PART, limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            val moves = movePart.split(REC).filter { it.isNotEmpty() }.mapNotNull { m ->
                val f = m.split(FLD)
                if (f.size < 5) return@mapNotNull null
                val w = f[1].toInt(); val d = f[2].toInt(); val b = f[3].toInt(); val avg = f[4].toInt()
                val n = w + d + b
                TreeMove(f[0], n, w, b, d, 0, avg.toLong() * n, if (avg > 0) n else 0, 0, 0, 0, 0)
            }.sortedByDescending { it.total }
            val games = gamePart.split(REC).filter { it.isNotEmpty() }.mapNotNull { g ->
                val f = g.split(FLD)
                if (f.size < 7) return@mapNotNull null
                MastersGame(f[0], f[1], f[2].toIntOrNull() ?: 0, f[3], f[4].toIntOrNull() ?: 0, f[5].ifEmpty { null }, f[6].toIntOrNull() ?: 0)
            }
            return MastersResult(TreeResult(fen, moves.sumOf { it.total }, moves, IntArray(0)), games)
        }

        private fun get(url: String): String {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "ScidPocket")
            try {
                val code = c.responseCode
                if (code != 200) throw IOException("HTTP $code")
                return c.inputStream.bufferedReader().use { it.readText() }
            } finally {
                c.disconnect()
            }
        }
    }
}
