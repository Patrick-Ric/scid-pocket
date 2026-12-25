package io.github.patrickric.scidpocket

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.patrickric.scidpocket.chess.Lines
import io.github.patrickric.scidpocket.chess.San
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class CloudSource(val label: String) { Chessdb("Chessdb.cn"), Lichess("Lichess") }

/** Status line of the cloud panel, as in the cloud window of Scid vs PC (CloudCache, CloudWait, ...). */
enum class CloudStatus { Cache, Wait, Online, Offline, NoConnection, Unknown, Off }

/** One line of the cloud panel. [score] is from White's view, as in the tree and in Scid vs PC. */
data class CloudLine(val san: String, val uci: String, val score: String, val info: String, val pv: String, val mark: String)

/**
 * Cloud evaluations as in the cloud window of Scid vs PC (tcl/tools/cloud.tcl, written by Patrick):
 * chessdb.cn (all moves with score, rank and win rate) or the Lichess cloud evaluation (up to five
 * engine lines). Results are kept in a cache (5000 positions per source, E24); the positions that
 * come with Scid vs PC (books/cloud.dat, chessdb.cn) work offline too. The cache file has the format
 * of Scid vs PC: "key TAB time TAB moves (Tcl list)", Lichess keys start with "L:".
 * A position is asked again after [MAX_AGE_DAYS]; "no data" is remembered for 10 minutes; after
 * "429 Too Many Requests" Lichess is left alone for a minute.
 */
class CloudFeatures(private val context: Context, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    var source by mutableStateOf(CloudSource.entries.firstOrNull { it.name == prefs.getString("cloudSource", null) } ?: CloudSource.Chessdb)
        private set
    var online by mutableStateOf(prefs.getBoolean("cloudOnline", true))
        private set
    /** Days after which a cached position is asked again (1, 30 or 365 as in Scid vs PC). */
    var maxAgeDays by mutableStateOf(prefs.getInt("cloudMaxAge", MAX_AGE_DAYS.toInt()))
        private set

    fun changeMaxAge(days: Int) {
        maxAgeDays = days
        prefs.edit().putInt("cloudMaxAge", days).apply()
        shownPos?.let { refresh(it, force = true) }
    }
    var status by mutableStateOf(CloudStatus.Off)
        private set
    /** Time (seconds) the shown data was received. */
    var statusTime by mutableStateOf(0L)
        private set
    var lines: List<CloudLine> by mutableStateOf(emptyList())
        private set
    /** Number of cached positions per source, for the menu. */
    var cacheCount by mutableIntStateOf(0)
        private set

    private class Entry(val time: Long, val moves: String)
    // Concurrent maps: the main thread puts answers in while save() goes through them in the background,
    // and countFor() may load them while refresh() does (review 25.12.2026, F6: a plain HashMap threw
    // ConcurrentModificationException there, which ended the app).
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Entry>()
    private val nodata = HashMap<String, Long>()
    /** Time of the entries that come with the app: those are not written to the user's cache file. */
    private val bundled = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private var loaded = false
    private var changed = false
    private var blockedUntil = 0L
    private var job: Job? = null
    private var saveJob: Job? = null
    private var shownPos: Position? = null
    private val userFile get() = File(context.filesDir, "cloud.dat")

    fun changeSource(s: CloudSource) {
        source = s
        prefs.edit().putString("cloudSource", s.name).apply()
        shownPos?.let { refresh(it, force = true) }
    }

    fun toggleOnline() {
        online = !online
        prefs.edit().putBoolean("cloudOnline", online).apply()
        shownPos?.let { refresh(it, force = true) }
    }

    private fun key(pos: Position): String {
        val fen = TextIO.toFEN(pos).split(' ').take(4).joinToString(" ")
        return if (source == CloudSource.Lichess) "L:$fen" else fen
    }

    private var shownKey = ""

    /** Called when the position changes and the cloud panel is shown. */
    fun refresh(pos: Position, force: Boolean = false) {
        val p = Position(pos)
        val k = key(p)
        if (k == shownKey && !force) return
        shownKey = k
        shownPos = p
        job?.cancel()
        job = scope.launch {
            if (!loaded) withContext(Dispatchers.IO) { load() }
            val now = System.currentTimeMillis() / 1000
            val entry = cache[k]
            when {
                entry != null -> {
                    show(p, k, CloudStatus.Cache)
                    if (!online || now - entry.time < maxAgeDays * 86400L) return@launch
                }
                !online -> { show(p, k, CloudStatus.Off); return@launch }
                nodata[k]?.let { now - it < 600 } == true -> { show(p, k, CloudStatus.Unknown); return@launch }
                else -> show(p, k, CloudStatus.Wait)
            }
            // the user may be moving through the game
            delay(QUERY_DELAY)
            query(p, k)
        }
    }

    private suspend fun query(p: Position, k: String) {
        val lichess = k.startsWith("L:")
        if (lichess && System.currentTimeMillis() < blockedUntil) { failed(p, k); return }
        val fen = k.removePrefix("L:")
        val url = if (lichess) "https://lichess.org/api/cloud-eval?fen=" + enc("$fen 0 1") + "&multiPv=5"
        else "https://www.chessdb.cn/cdb.php?action=queryall&board=" + enc(fen)
        val answer = withContext(Dispatchers.IO) {
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("User-Agent", "ScidPocket")
                val code = c.responseCode
                val body = if (code == 200) c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } else ""
                c.disconnect()
                code to body
            } catch (e: Exception) {
                Log.i(TAG, "cloud $url: $e")
                null
            }
        }
        if (answer == null) { failed(p, k); return }
        val (code, body) = answer
        if (code == 429) blockedUntil = System.currentTimeMillis() + 60_000
        // Lichess answers 404 for positions without an evaluation
        if (code != 200 && code != 404) { failed(p, k); return }
        val moves = if (lichess) CloudFormat.parseLichess(body) else CloudFormat.parseChessdb(body)
        if (moves.isEmpty()) {
            nodata[k] = System.currentTimeMillis() / 1000
            show(p, k, if (cache[k] != null) CloudStatus.Cache else CloudStatus.Unknown)
            return
        }
        cache[k] = Entry(System.currentTimeMillis() / 1000, moves)
        changed = true
        scheduleSave()
        show(p, k, CloudStatus.Online)
    }

    private fun failed(p: Position, k: String) = show(p, k, if (cache[k] != null) CloudStatus.Offline else CloudStatus.NoConnection)

    private fun show(p: Position, k: String, s: CloudStatus) {
        if (k != shownKey) return
        status = s
        val entry = cache[k]
        statusTime = entry?.time ?: 0L
        lines = if (entry == null) emptyList()
        else if (k.startsWith("L:")) CloudFormat.lichessLines(p, entry.moves) else CloudFormat.chessdbLines(p, entry.moves)
        cacheCount = cache.keys.count { it.startsWith("L:") == (source == CloudSource.Lichess) }
    }

    /** Positions in the own cache of [src] (without the ones that come with the app). */
    fun countFor(src: CloudSource): Int { if (!loaded) load(); return cache.keys.count { it.startsWith("L:") == (src == CloudSource.Lichess) } }

    /** The positions of Scid vs PC first, then the user's cache (newer entries win). */
    private fun load() {
        loaded = true
        // chessdb.cn positions of Scid vs PC, and the Lichess evaluations of the same positions
        // (tools/prefill-lichess.py); then the user's cache (newer entries win)
        val texts = ArrayList<Pair<String, Boolean>>()
        for (name in listOf("cloud.dat", "cloud-lichess.dat")) {
            val file = System.getProperty("scidpocket.books")?.let { File(it, name) }?.takeIf { it.exists() }
            if (file != null) texts.add(file.readText() to true)
            else try { context.assets.open("books/$name").use { texts.add(it.readBytes().toString(Charsets.UTF_8) to true) } } catch (e: Exception) { Log.i(TAG, "no $name in assets") }
        }
        if (userFile.exists()) texts.add(userFile.readText() to false)
        for ((t, isBundled) in texts) for (line in t.lineSequence()) {
            val f = line.split('\t')
            if (f.size < 3) continue
            val time = f[1].toLongOrNull() ?: continue
            if (isBundled) bundled[f[0]] = time
            val old = cache[f[0]]
            if (old == null || old.time < time) cache[f[0]] = Entry(time, f[2])
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(5000); withContext(Dispatchers.IO) { save() } }
    }

    /** Writes the newest [CACHE_SIZE] entries of each source. */
    fun save() {
        if (!changed) return
        changed = false
        val n = IntArray(2)
        val sb = StringBuilder()
        for ((k, e) in cache.entries.sortedByDescending { it.value.time }) {
            if (bundled[k] == e.time) continue          // comes with the app anyway
            val i = if (k.startsWith("L:")) 1 else 0
            if (++n[i] > CACHE_SIZE) continue
            sb.append(k).append('\t').append(e.time).append('\t').append(e.moves).append('\n')
        }
        try {
            val tmp = File(userFile.path + ".tmp")
            tmp.writeText(sb.toString())
            tmp.renameTo(userFile)
        } catch (e: Exception) { Log.w(TAG, "cloud save", e) }
    }

    fun clearCache() {
        cache.clear()
        nodata.clear()
        userFile.delete()
        loaded = false
        changed = false
        shownPos?.let { refresh(it, force = true) }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    companion object {
        private const val TAG = "ScidPocket"
        const val CACHE_SIZE = 5000
        const val MAX_AGE_DAYS = 365L
        const val QUERY_DELAY = 300L
    }
}

/** Parsing and display of the cloud answers; plain functions, so they can be tested on the PC. */
object CloudFormat {
    private val CASTLING = mapOf("e1h1" to "e1g1", "e1a1" to "e1c1", "e8h8" to "e8g8", "e8a8" to "e8c8")

    /** "move:e2e4,score:1,rank:2,note:! (20-06),winrate:50.08|move:..." -> Tcl list "{e2e4 1 2 50.08} ...". */
    fun parseChessdb(data: String): String {
        val out = ArrayList<String>()
        for (m in data.trim().split('|')) {
            val r = HashMap<String, String>()
            for (item in m.split(',')) {
                val match = Regex("^([a-z]+):(.*)$").find(item.trim()) ?: continue
                r[match.groupValues[1]] = match.groupValues[2]
            }
            val move = r["move"] ?: continue
            val score = r["score"]?.toIntOrNull() ?: continue
            // Since 2026 chessdb.cn sends winrate, drawrate and lossrate separately (checked 15.11.2026:
            // "winrate:1.73,drawrate:96.40"); before, winrate was the expected score, as in the cloud.dat
            // of Scid vs PC (50.08 for 1.e4). The cache keeps the old meaning: win + draw / 2.
            val win = r["winrate"]?.toDoubleOrNull()
            val draw = r["drawrate"]?.toDoubleOrNull()
            val expected = if (win != null && draw != null) String.format(java.util.Locale.ROOT, "%.2f", win + draw / 2) else r["winrate"] ?: ""
            out.add("{" + listOf(move, score.toString(), r["rank"] ?: "0", expected).joinToString(" ").trim() + "}")
        }
        return out.joinToString(" ")
    }

    /** {"depth":60,"pvs":[{"moves":"e7e5 g1f3","cp":22},...]} -> Tcl list "{{e7e5 g1f3} 22 60} ...". */
    fun parseLichess(data: String): String {
        val depth = Regex("\"depth\":(\\d+)").find(data)?.groupValues?.get(1) ?: "0"
        return Regex("\"moves\":\"([^\"]*)\",\"(cp|mate)\":(-?\\d+)").findAll(data).joinToString(" ") { m ->
            val (pv, type, score) = m.destructured
            // Lichess writes castling as "king takes rook" (e1h1); a king never moves so otherwise
            val moves = pv.split(' ').joinToString(" ") { CASTLING[it] ?: it }
            "{{$moves} ${if (type == "mate") "#$score" else score} $depth}"
        }
    }

    /** Splits a Tcl list (braces group words). */
    fun tclList(s: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < s.length) {
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length) break
            if (s[i] == '{') {
                var depth = 1
                val start = ++i
                while (i < s.length && depth > 0) { if (s[i] == '{') depth++ else if (s[i] == '}') depth--; i++ }
                // an open brace without its end (damaged cache line) takes the rest; "{" alone threw (review F9)
                out.add(s.substring(start, if (depth == 0) i - 1 else i))
            } else {
                val start = i
                while (i < s.length && !s[i].isWhitespace()) i++
                out.add(s.substring(start, i))
            }
        }
        return out
    }

    /** chessdb.cn: scores are for the side to move; shown for White like the tree (Scid vs PC showChessdb). */
    fun chessdbLines(pos: Position, moves: String): List<CloudLine> {
        val black = !pos.whiteMove
        return tclList(moves).mapNotNull { item ->
            val f = tclList(item)
            if (f.size < 3) return@mapNotNull null
            val move = Lines.legalMove(pos, f[0]) ?: return@mapNotNull null
            var score = f[1].toIntOrNull() ?: return@mapNotNull null
            var win = f.getOrNull(3)?.toDoubleOrNull()
            if (black) { score = -score; win = win?.let { 100.0 - it } }
            val text = when {
                score >= 20000 -> "1-0"
                score <= -20000 -> "0-1"
                else -> String.format(java.util.Locale.ROOT, "%+.2f", score / 100.0)
            }
            val mark = when (f[2]) { "0" -> "?"; "2" -> "!"; else -> "" }
            CloudLine(San.of(pos, move), f[0], text, win?.let { String.format("%.1f%%", it) } ?: "", "", mark)
        }
    }

    /** Lichess: scores are already for White; the line is shown in SAN. */
    fun lichessLines(pos: Position, moves: String): List<CloudLine> = tclList(moves).mapNotNull { item ->
        val f = tclList(item)
        if (f.size < 3) return@mapNotNull null
        val uci = f[0].split(' ').filter { it.isNotEmpty() }
        val first = uci.firstOrNull()?.let { Lines.legalMove(pos, it) } ?: return@mapNotNull null
        val score = if (f[1].startsWith("#")) f[1] else f[1].toIntOrNull()?.let { String.format(java.util.Locale.ROOT, "%+.2f", it / 100.0) } ?: return@mapNotNull null
        val sanLine = Lines.toSan(pos, uci, 12)
        CloudLine(San.of(pos, first), uci[0], score, f[2], sanLine, "")
    }
}
