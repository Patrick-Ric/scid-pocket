package io.github.patrickric.scidpocket

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/** The two databases of the Lichess opening explorer. */
enum class ExplorerSource { Masters, Games }

/** Why the explorer has nothing to show. */
enum class ExplorerProblem {
    /** not in the cache, and Lichess could not be asked (offline, or asking switched off) */
    Missing,
    /** Lichess Games needs a personal access token */
    NeedsToken,
    /** Lichess answered 401: the token is wrong or was deleted */
    TokenRejected,
    /** Lichess answered 429 (too many requests): wait a minute, as Lichess asks */
    TooMany,
}

/** Answer of [MastersExplorer.lookup]: a result, or the reason why there is none. */
class ExplorerAnswer(val result: MastersResult?, val problem: ExplorerProblem?)

/**
 * The Lichess opening explorer (Patrick 20.11.: "Lichess Master und Lichess Games"), shown in the tree panel
 * as a base of its own, as in the cloud window of Scid vs PC (clouddb/work/l/tcl/tools/cloud.tcl):
 * - Masters: over-the-board games of players rated 2200 and more since 1952; answers without an account.
 * - Games: the games played on Lichess, with filters for the time control and the average rating; since
 *   2025 Lichess answers only with a personal access token (401 without one).
 * The token, when there is one, goes with every request (as Scid vs PC does). Answers are kept in a cache
 * of [CACHE_SIZE] positions; Games with the filter in the key, so that changing the filter loses nothing.
 * Without the switch "ask the server" of the cloud only the cache is used.
 */
class MastersExplorer(private val context: Context, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "masters-cache.txt")
    /**
     * The ~215 positions of Scid vs PC's cloud.dat, fetched by tools/prefill-explorer.py (assets/books/explorer.dat;
     * Patrick 20.11.: the same positions as for chessdb.cn and Lichess Eval). Never written; the own cache wins.
     */
    private val bundled = HashMap<String, String>()
    /** key -> (time in s, compact entry); oldest first. Masters: FEN without counters; Games: "G:filter:" + FEN */
    private val cache = LinkedHashMap<String, Pair<Long, String>>(256, 0.75f, true)
    private var loaded = false
    private var saveJob: Job? = null

    /** Positions in the own cache (without the ones that come with the app, as the cloud counts them). */
    val cacheCount: Int get() { load(); return cache.size }

    /** Personal access token of Lichess ("lip_…"); "" = none. The user enters it in the token dialog. */
    var token by mutableStateOf(prefs.getString("lichessToken", "") ?: "")
        private set

    fun changeToken(t: String) {
        token = t.trim()
        prefs.edit().putString("lichessToken", token).apply()
    }

    /** Filter of Lichess Games: time controls (Lichess names) and rating groups, as the Lichess app offers them. */
    var speeds: Set<String> by mutableStateOf(prefs.getStringSet("explorerSpeeds", null)?.toSet() ?: DEFAULT_SPEEDS)
        private set
    var ratings: Set<Int> by mutableStateOf(prefs.getStringSet("explorerRatings", null)?.mapNotNull { it.toIntOrNull() }?.toSet() ?: DEFAULT_RATINGS)
        private set

    /** A group must not be empty (Lichess would answer nothing): the last box stays ticked. */
    fun changeFilter(sp: Set<String>, ra: Set<Int>) {
        if (sp.isEmpty() || ra.isEmpty()) return
        speeds = sp
        ratings = ra
        prefs.edit().putStringSet("explorerSpeeds", sp).putStringSet("explorerRatings", ra.map { it.toString() }.toSet()).apply()
    }

    private val filterKey: String get() = SPEEDS.filter { it in speeds }.joinToString(",") + "/" + RATINGS.filter { it in ratings }.joinToString(",")

    /** The result for [fen] from the cache, or from Lichess when [online]. */
    suspend fun lookup(source: ExplorerSource, fen: String, online: Boolean): ExplorerAnswer = withContext(Dispatchers.IO) {
        load()
        val key = if (source == ExplorerSource.Masters) key(fen) else "G:$filterKey:" + key(fen)
        val hit = synchronized(cache) { cache[key]?.second } ?: bundled[key]
        if (hit != null) return@withContext ExplorerAnswer(decode(fen, hit), null)
        if (source == ExplorerSource.Games && token.isEmpty()) return@withContext ExplorerAnswer(null, ExplorerProblem.NeedsToken)
        if (!online) return@withContext ExplorerAnswer(null, ExplorerProblem.Missing)
        val f = URLEncoder.encode(fen, "UTF-8")
        val url = if (source == ExplorerSource.Masters) "$EXPLORER/masters?fen=$f&moves=20&topGames=15"
        else "$EXPLORER/lichess?fen=$f&moves=20&topGames=4&recentGames=0" +
            "&speeds=" + SPEEDS.filter { it in speeds }.joinToString(",") + "&ratings=" + RATINGS.filter { it in ratings }.joinToString(",")
        val body = try { get(url, token) } catch (e: TokenException) {
            return@withContext ExplorerAnswer(null, if (token.isEmpty()) ExplorerProblem.NeedsToken else ExplorerProblem.TokenRejected)
        } catch (e: TooManyException) {
            Log.i(TAG, "explorer: 429")
            return@withContext ExplorerAnswer(null, ExplorerProblem.TooMany)
        } catch (e: IOException) {
            Log.i(TAG, "explorer: $e")
            return@withContext ExplorerAnswer(null, ExplorerProblem.Missing)
        }
        // Lichess Games sends "topGames" empty (seen on the Moto G30, 20.11.2026, with a token): only Masters lists games
        val compact = encode(JSONObject(body))
        synchronized(cache) {
            cache[key] = System.currentTimeMillis() / 1000 to compact
            while (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
        }
        scheduleSave()
        ExplorerAnswer(decode(fen, compact), null)
    }

    /** Positions of Lichess Games still to be fetched in the background (0 = none), for the settings. */
    var prefillLeft by mutableIntStateOf(0)
        private set
    private var prefillJob: Job? = null

    /**
     * Lichess Games for the positions that come with the app (the same ~215 as for Masters and the cloud;
     * Patrick 20.11.: the token is in the app, not on the PC): fetched once in the background with the
     * user's token, one request a second, into the own cache. Again after a new token or another filter;
     * a connection problem stops it, the next start goes on with the positions still missing.
     */
    fun prefillGames(online: Boolean) {
        if (token.isEmpty() || !online || prefillJob?.isActive == true) return
        val mark = token.hashCode().toString() + "|" + filterKey
        if (prefs.getString("explorerPrefill", null) == mark) return
        prefillJob = scope.launch(Dispatchers.IO) {
            load()
            val filter = filterKey
            val todo = bundled.keys.filter { !it.startsWith("G:") }
                .filter { synchronized(cache) { cache["G:$filter:$it"] } == null && bundled["G:$filter:$it"] == null }
            var left = todo.size
            prefillLeft = left
            for (k in todo) {
                if (filterKey != filter || token.isEmpty()) break
                var a = lookup(ExplorerSource.Games, "$k 0 1", true)
                // 429 (seen on the Moto G30 after ~40 requests at one a second): a minute's pause, then on
                while (a.problem == ExplorerProblem.TooMany && filterKey == filter) {
                    delay(60_000)
                    a = lookup(ExplorerSource.Games, "$k 0 1", true)
                }
                if (a.problem != null) { Log.i(TAG, "explorer prefill stopped: ${a.problem}"); break }
                prefillLeft = --left
                delay(PREFILL_PAUSE)
            }
            if (left == 0) prefs.edit().putString("explorerPrefill", mark).apply()
            prefillLeft = 0
        }
    }

    /** PGN of a game: Masters from the explorer, Lichess Games from lichess.org (with event, date and Elo). */
    suspend fun gamePgn(source: ExplorerSource, id: String): String = withContext(Dispatchers.IO) {
        if (source == ExplorerSource.Masters) get("$EXPLORER/masters/pgn/$id", token) else get("https://lichess.org/game/export/$id", token)
    }

    private fun load() {
        if (loaded) return
        loaded = true
        try {
            val text = System.getProperty("scidpocket.explorer")?.let { File(it).readText() }
                ?: context.assets.open("books/explorer.dat").use { it.readBytes().toString(Charsets.UTF_8) }
            for (line in text.lineSequence()) {
                val f = line.split('\t')
                if (f.size == 3) bundled[f[0]] = f[2]
            }
        } catch (e: Exception) { Log.i(TAG, "no explorer.dat: $e") }
        if (!file.exists()) return
        try {
            synchronized(cache) {
                for (line in file.readLines()) {
                    val f = line.split('\t')
                    if (f.size == 3) cache[f[0]] = (f[1].toLongOrNull() ?: 0L) to f[2]
                }
            }
        } catch (e: Exception) { Log.w(TAG, "explorer cache", e) }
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
                } catch (e: Exception) { Log.w(TAG, "explorer save", e) }
            }
        }
    }

    private class TokenException : IOException("401")
    private class TooManyException : IOException("429")

    companion object {
        private const val TAG = "ScidPocket"
        private const val EXPLORER = "https://explorer.lichess.org"
        /** Time controls of Lichess Games in the order of the Lichess app; rating groups (0 = below 1000). */
        val SPEEDS = listOf("ultraBullet", "bullet", "blitz", "rapid", "classical", "correspondence")
        val RATINGS = listOf(0, 1000, 1200, 1400, 1600, 1800, 2000, 2200, 2500)
        /** As in Scid vs PC: blitz and slower, average rating 2000 and more. */
        val DEFAULT_SPEEDS = setOf("blitz", "rapid", "classical")
        val DEFAULT_RATINGS = setOf(2000, 2200, 2500)
        /** Page of Lichess where the user makes a personal token (nothing to tick: public data only). */
        const val TOKEN_URL = "https://lichess.org/account/oauth/token/create?description=Scid+Pocket"
        const val CACHE_SIZE = 5000
        /** Pause between two requests of the background prefill (ms); 1 s led to 429 after ~40 requests. */
        const val PREFILL_PAUSE = 2000L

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
                // Long: Lichess Games counts billions of games in the first positions (F10: toInt() threw)
                val w = f[1].toLongOrNull() ?: return@mapNotNull null
                val d = f[2].toLongOrNull() ?: return@mapNotNull null
                val b = f[3].toLongOrNull() ?: return@mapNotNull null
                val avg = f[4].toIntOrNull() ?: 0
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

        private fun get(url: String, token: String): String {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "ScidPocket")
            if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
            try {
                val code = c.responseCode
                if (code == 401) throw TokenException()
                if (code == 429) throw TooManyException()
                if (code != 200) throw IOException("HTTP $code")
                return c.inputStream.bufferedReader().use { it.readText() }
            } finally {
                c.disconnect()
            }
        }
    }
}
