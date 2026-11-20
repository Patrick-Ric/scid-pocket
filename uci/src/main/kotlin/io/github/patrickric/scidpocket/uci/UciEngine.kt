package io.github.patrickric.scidpocket.uci

import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** One option the engine offers ("option name Hash type spin default 16 min 1 max 1024"). */
data class UciOption(
    val name: String, val type: String, val default: String,
    val min: Long? = null, val max: Long? = null, val choices: List<String> = emptyList(),
)

/**
 * One line of the engine's analysis. The score is seen from the side to move:
 * [cp] centipawns, or [mate] (moves until mate, negative = the side to move is mated).
 */
data class PvLine(
    val multiPv: Int, val depth: Int, val selDepth: Int,
    val cp: Int?, val mate: Int?,
    /** 0 = exact, 1 = lower bound, -1 = upper bound. */
    val bound: Int,
    val moves: List<String>,
)

/** State of a search: the lines found so far (sorted by rank) and the counters of the newest info. */
/** [hashFull] in per mille, [tbHits] tablebase hits; -1 = the engine did not say. */
data class SearchInfo(
    val requestId: Int, val lines: List<PvLine>, val depth: Int, val nodes: Long, val nps: Long, val timeMs: Long,
    val hashFull: Int = -1, val tbHits: Long = -1,
    /** The reply the engine expects ("bestmove e2e4 ponder e7e5"), only in the final info. */
    val ponder: String? = null,
) {
    val best: PvLine? get() = lines.firstOrNull()
}

/**
 * A search request. [position] is the text after "position " ("startpos moves e2e4" or "fen ... moves ...");
 * [go] is the text after "go " ("infinite", "movetime 1000", "wtime 60000 btime 60000 ...", "nodes 50000").
 * [onInfo] is called at most about 6 times a second, [onDone] once with the best move
 * (null if the search was replaced by a newer request or the engine died). Both are called on the reader thread.
 */
class SearchRequest(
    val id: Int,
    val position: String,
    val go: String = "infinite",
    val multiPv: Int = 1,
    val onInfo: ((SearchInfo) -> Unit)? = null,
    val onDone: ((bestMove: String?, info: SearchInfo) -> Unit)? = null,
)

/**
 * A UCI engine running as its own process.
 *
 * Only one search runs at a time. A new [search] replaces the running one: the engine gets
 * "stop", and the new search starts when the old one has answered with "bestmove". Info lines
 * of a replaced search are never handed out, so the user of this class cannot see results that
 * belong to an older position.
 */
class UciEngine(
    private val command: List<String>,
    private val workDir: File? = null,
    /** Extra environment variables for the engine process (Rodent IV: RODENT4HOME). */
    private val env: Map<String, String> = emptyMap(),
) {

    var name: String = ""
        private set
    val options = LinkedHashMap<String, UciOption>()

    /** Called once (on the reader thread) when the engine process ends unexpectedly. */
    var onDied: (() -> Unit)? = null

    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private val lock = Any()
    /** Held while an info is handed to its listener; always taken before [lock]. */
    private val deliveryLock = Any()

    // All fields below are guarded by lock.
    private var running: SearchRequest? = null        // "go" was sent, "bestmove" not yet seen
    private var stopSent = false
    private var cancelled = false                     // results of [running] must not be handed out
    private var pending: SearchRequest? = null        // starts when the engine is idle
    private val lines = HashMap<Int, PvLine>()
    private var depth = 0
    private var nodes = 0L
    private var nps = 0L
    private var timeMs = 0L
    private var hashFull = -1
    private var tbHits = -1L
    private var lastInfoAt = 0L
    private var currentMultiPv = 1
    private var dead = false
    private var quitting = false
    private val pendingOptions = LinkedHashMap<String, String>()
    private val setOptions = HashMap<String, String>()
    private val ready = CountDownLatch(1)

    val isAlive: Boolean get() = synchronized(lock) { process != null && !dead }

    /** Starts the process and waits for "uciok". Throws IOException if that fails. */
    fun start(timeoutMs: Long = 10000) {
        val pb = ProcessBuilder(command).redirectErrorStream(true)
        if (workDir != null) pb.directory(workDir)
        if (env.isNotEmpty()) pb.environment().putAll(env)
        val p = pb.start()
        synchronized(lock) {
            process = p
            writer = p.outputStream.bufferedWriter()
        }
        Thread({ readLoop(p) }, "uci-reader").apply { isDaemon = true }.start()
        send("uci")
        if (!ready.await(timeoutMs, TimeUnit.MILLISECONDS) || !isAlive) {
            quit()
            throw IOException("engine did not answer \"uciok\"")
        }
    }

    /** Sets an option. Takes effect before the next search (never in the middle of one). */
    fun setOption(name: String, value: String) {
        synchronized(lock) {
            if (setOptions[name] == value && name !in pendingOptions) return
            pendingOptions[name] = value
            if (running == null) flushOptions()
        }
    }

    /** Starts [request], replacing a running search. */
    fun search(request: SearchRequest) {
        var replaced: SearchRequest? = null
        // after this block no info of an older search can still be on its way to its listener
        synchronized(deliveryLock) {
            synchronized(lock) {
                if (dead) { replaced = request }
                else {
                    replaced = pending
                    pending = request
                    if (running == null) startPending() else stopRunning()
                }
            }
        }
        replaced?.onDone?.invoke(null, SearchInfo(replaced!!.id, emptyList(), 0, 0, 0, 0))
    }

    /** The user played the move the engine was pondering on: the "go ponder" search becomes a normal one. */
    fun ponderHit() {
        synchronized(lock) { if (running != null && !stopSent) sendLocked("ponderhit") }
    }

    /** Ends the running search normally: its [SearchRequest.onDone] gets the best move found so far. */
    fun stop() {
        synchronized(lock) {
            if (running != null && !stopSent) { stopSent = true; sendLocked("stop") }
        }
    }

    /** Ends the running search and throws its result away. Nothing is searched afterwards. */
    fun cancel() {
        var dropped: SearchRequest? = null
        synchronized(deliveryLock) {
            synchronized(lock) {
                dropped = pending
                pending = null
                stopRunning()
            }
        }
        dropped?.onDone?.invoke(null, SearchInfo(dropped!!.id, emptyList(), 0, 0, 0, 0))
    }

    fun newGame() {
        synchronized(lock) { if (running == null) sendLocked("ucinewgame") }
    }

    /** Ends the engine. Safe to call more than once. */
    fun quit() {
        val p: Process?
        synchronized(lock) {
            if (quitting) return
            quitting = true
            pending = null
            cancelled = true
            sendLocked("stop")
            sendLocked("quit")
            p = process
        }
        if (p != null) {
            Thread({
                try {
                    if (!p.waitFor(1500, TimeUnit.MILLISECONDS)) p.destroyForcibly()
                } catch (e: InterruptedException) { p.destroyForcibly() }
            }, "uci-quit").apply { isDaemon = true }.start()
        }
    }

    // ------------------------------------------------------------------ internals (lock held)

    private fun stopRunning() {
        if (running != null) {
            cancelled = true
            if (!stopSent) { stopSent = true; sendLocked("stop") }
        }
    }

    private fun flushOptions() {
        for ((k, v) in pendingOptions) {
            sendLocked("setoption name $k value $v")
            setOptions[k] = v
        }
        pendingOptions.clear()
        if (clearHashPending) { clearHashPending = false; sendLocked("ucinewgame") }
    }

    private var clearHashPending = false

    /**
     * Empties the engine's hash table before the next search (UCI "ucinewgame"), never in the middle
     * of one. Needed after an option that changes the evaluation: Rodent IV kept the scores of
     * the personality Tal in its table after going back to none (PC, 20.11.2026).
     */
    fun clearHash() {
        synchronized(lock) {
            clearHashPending = true
            if (running == null) flushOptions()
        }
    }

    private fun startPending() {
        val r = pending ?: return
        pending = null
        flushOptions()
        if (r.multiPv != currentMultiPv) {
            currentMultiPv = r.multiPv
            sendLocked("setoption name MultiPV value ${r.multiPv}")
        }
        lines.clear()
        depth = 0; nodes = 0; nps = 0; timeMs = 0; lastInfoAt = 0; hashFull = -1; tbHits = -1
        running = r
        stopSent = false
        cancelled = false
        sendLocked("position ${r.position}")
        sendLocked("go ${r.go}")
    }

    private fun send(line: String) = synchronized(lock) { sendLocked(line) }

    private fun sendLocked(line: String) {
        val w = writer ?: return
        try {
            w.write(line); w.write("\n"); w.flush()
        } catch (e: IOException) {
            // The reader thread notices the end of the process.
        }
    }

    private fun snapshot(id: Int) = SearchInfo(id, lines.values.sortedBy { it.multiPv }, depth, nodes, nps, timeMs, hashFull, tbHits)

    // ------------------------------------------------------------------ reader thread

    private fun readLoop(p: Process) {
        try {
            p.inputStream.bufferedReader().forEachLine { handleLine(it.trim()) }
        } catch (e: IOException) {
            // process ended
        }
        var lost: List<SearchRequest>
        val wasQuitting: Boolean
        synchronized(lock) {
            dead = true
            wasQuitting = quitting
            lost = listOfNotNull(running, pending)
            running = null
            pending = null
        }
        ready.countDown()
        for (r in lost) r.onDone?.invoke(null, SearchInfo(r.id, emptyList(), 0, 0, 0, 0))
        if (!wasQuitting) onDied?.invoke()
    }

    private fun handleLine(line: String) {
        when {
            line.startsWith("info ") -> handleInfo(line)
            line.startsWith("bestmove") -> handleBestMove(line)
            line.startsWith("id name ") -> name = line.substring(8)
            line.startsWith("option name ") -> parseOption(line)?.let { options[it.name] = it }
            line == "uciok" -> ready.countDown()
        }
    }

    private fun handleInfo(line: String) {
        val t = line.split(' ')
        var i = 1
        var multiPv = 1
        var d = -1
        var selDepth = 0
        var cp: Int? = null
        var mate: Int? = null
        var bound = 0
        var pv: List<String>? = null
        var n = -1L
        var speed = -1L
        var time = -1L
        var hash = -1
        var tb = -1L
        while (i < t.size) {
            when (t[i]) {
                "depth" -> d = t.getOrNull(++i)?.toIntOrNull() ?: -1
                "seldepth" -> selDepth = t.getOrNull(++i)?.toIntOrNull() ?: 0
                "multipv" -> multiPv = t.getOrNull(++i)?.toIntOrNull() ?: 1
                "nodes" -> n = t.getOrNull(++i)?.toLongOrNull() ?: -1
                "nps" -> speed = t.getOrNull(++i)?.toLongOrNull() ?: -1
                "time" -> time = t.getOrNull(++i)?.toLongOrNull() ?: -1
                "hashfull" -> hash = t.getOrNull(++i)?.toIntOrNull() ?: -1
                "tbhits" -> tb = t.getOrNull(++i)?.toLongOrNull() ?: -1
                "score" -> {
                    val kind = t.getOrNull(++i)
                    val v = t.getOrNull(++i)?.toIntOrNull()
                    if (kind == "cp") cp = v else if (kind == "mate") mate = v
                    when (t.getOrNull(i + 1)) {
                        "lowerbound" -> { bound = 1; i++ }
                        "upperbound" -> { bound = -1; i++ }
                    }
                }
                "pv" -> { pv = t.subList(i + 1, t.size); i = t.size }
                "string" -> return
            }
            i++
        }
        var deliver: SearchInfo? = null
        var callback: ((SearchInfo) -> Unit)? = null
        synchronized(lock) {
            val r = running ?: return
            if (cancelled) return
            if (n >= 0) nodes = n
            if (speed >= 0) nps = speed
            if (time >= 0) timeMs = time
            if (hash >= 0) hashFull = hash
            if (tb >= 0) tbHits = tb
            val moves = pv
            if (moves == null || moves.isEmpty() || d < 0 || (cp == null && mate == null)) return
            // Bounds of the first line are shown only until an exact score arrives (they jump around).
            if (bound != 0 && lines[multiPv]?.let { it.depth >= d - 1 } == true) return
            lines[multiPv] = PvLine(multiPv, d, selDepth, cp, mate, bound, moves)
            // Rodent IV re-orders its lines from depth to depth: the same move could stand twice
            // (new rank, new depth, and its old rank from the depth before). The older one goes.
            lines.values.removeIf { it.multiPv != multiPv && it.depth < d && it.moves[0] == moves[0] }
            if (multiPv == 1 || d > depth) depth = maxOf(depth, d)
            // Lines of a lower depth than the first one stay until they are replaced; that is what
            // every chess GUI shows. Ranks above the requested number cannot occur.
            val now = System.nanoTime() / 1_000_000
            if (r.onInfo != null && now - lastInfoAt >= INFO_INTERVAL_MS) {
                lastInfoAt = now
                deliver = snapshot(r.id)
                callback = r.onInfo
            }
        }
        // Handed out under deliveryLock, and only if the search is still the current one: search() and
        // cancel() take the same lock, so an info of a replaced search can no longer slip through
        // between taking the snapshot and calling the listener (seen twice in UciEngineTest, 20.11.2026).
        val info = deliver ?: return
        synchronized(deliveryLock) {
            val current = synchronized(lock) { running?.id == info.requestId && !cancelled && pending == null }
            if (current) callback?.invoke(info)
        }
    }

    private fun handleBestMove(line: String) {
        val words = line.split(' ')
        val move = words.getOrNull(1)?.takeIf { it != "(none)" && it != "0000" }
        val ponder = words.getOrNull(3)?.takeIf { words.getOrNull(2) == "ponder" && it != "(none)" }
        val finished: SearchRequest
        val wasCancelled: Boolean
        val info: SearchInfo
        synchronized(lock) {
            finished = running ?: return
            wasCancelled = cancelled
            info = snapshot(finished.id).copy(ponder = ponder)
            running = null
            stopSent = false
            cancelled = false
            if (!quitting) { if (pending != null) startPending() else flushOptions() }
        }
        if (wasCancelled) {
            finished.onDone?.invoke(null, SearchInfo(finished.id, emptyList(), 0, 0, 0, 0))
        } else {
            finished.onInfo?.invoke(info)
            finished.onDone?.invoke(move, info)
        }
    }

    companion object {
        private const val INFO_INTERVAL_MS = 160L

        /** Parses "option name <name> type <type> [default <v>] [min <n>] [max <n>] [var <v>]*". */
        fun parseOption(line: String): UciOption? {
            val t = line.split(' ').filter { it.isNotEmpty() }
            val typeAt = t.indexOf("type")
            if (t.size < 5 || t[0] != "option" || t[1] != "name" || typeAt < 3) return null
            val name = t.subList(2, typeAt).joinToString(" ")
            val type = t.getOrNull(typeAt + 1) ?: return null
            var default = ""
            var min: Long? = null
            var max: Long? = null
            val vars = ArrayList<String>()
            var i = typeAt + 2
            val keys = setOf("default", "min", "max", "var")
            while (i < t.size) {
                val key = t[i]
                var j = i + 1
                while (j < t.size && t[j] !in keys) j++
                val value = t.subList(i + 1, j).joinToString(" ")
                when (key) {
                    "default" -> default = if (value == "<empty>") "" else value
                    "min" -> min = value.toLongOrNull()
                    "max" -> max = value.toLongOrNull()
                    "var" -> vars.add(value)
                }
                i = j
            }
            return UciOption(name, type, default, min, max, vars)
        }
    }
}
