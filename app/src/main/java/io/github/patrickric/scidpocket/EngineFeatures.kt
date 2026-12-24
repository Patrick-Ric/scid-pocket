package io.github.patrickric.scidpocket

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.patrickric.scidpocket.chess.CommentData
import io.github.patrickric.scidpocket.chess.Eval
import io.github.patrickric.scidpocket.chess.Lines
import io.github.patrickric.scidpocket.chess.Node
import io.github.patrickric.scidpocket.chess.analysis.Analysis
import io.github.patrickric.scidpocket.chess.analysis.Score
import io.github.patrickric.scidpocket.chess.analysis.TrafficLight
import io.github.patrickric.scidpocket.uci.PvLine
import io.github.patrickric.scidpocket.uci.SearchInfo
import io.github.patrickric.scidpocket.uci.SearchRequest
import io.github.patrickric.scidpocket.uci.UciEngine
import io.github.patrickric.scidpocket.uci.UciOption
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import kotlin.math.abs

/** How engine arrows are coloured (as in Scid vs PC). */
/** [Mono]: the best move black, the others grey, as Scid vs PC can show them (Patrick 23.11.). */
enum class ArrowMode { Off, Relative, Absolute, Mono }

/** Numbers on the engine arrows (Patrick, 15.11.): difference to the best line, rank of the line, score, none. */
enum class ArrowLabel { Difference, Rank, Absolute, Off }

/** An engine arrow on the board. [color] is 0xRRGGBB, [label] may be empty. */
/**
 * The engines that come with the app (Patrick 19.11.: Rodent IV as second engine, for its
 * personalities such as Tal or Morphy). [lib] is the program in the native library folder.
 */
enum class EngineKind(val id: String, val label: String, val lib: String) {
    Stockfish("stockfish", "Stockfish", "libstockfish.so"),
    Rodent("rodent", "Rodent IV", "librodent.so"),
}

class EngineArrow(val from: Int, val to: Int, val color: Int, val label: String, val rank: Int)

/** One line of the engine for the list below the board. */
class EngineLine(
    val rank: Int, val scoreText: String, val depth: Int, val san: String, val firstMove: Move?, val color: Int,
    val uci: List<String> = emptyList(),
    /** score from White's point of view (for the comment of an added variation) */
    val score: Score? = null,
)

/** A game against the engine. Times in milliseconds. [moveTimeMs] > 0: fixed time per engine move, no clocks. */
/**
 * [bookMoves]: the engine plays moves of the opening book up to this move number (0 = no book;
 * Patrick 20.11.: the depth can be set). Stockfish uses the book of the app, Rodent IV its own
 * books (those of the personality, shortened by tools/build-engines.sh).
 */
class PlayState(
    val userWhite: Boolean, val baseMs: Long, val incMs: Long, val moveTimeMs: Long, val elo: Int, val bookMoves: Int = 0,
    /** The engine thinks while the user thinks (UCI "go ponder"), Patrick 16.11. */
    val ponder: Boolean = false,
    /** The engine's own time (Patrick 15.11.: "human much time, computer little"); -1 = same as the user's. */
    engineBaseMs: Long = -1, engineIncMs: Long = -1,
) {
    val engineBaseMs = if (engineBaseMs < 0) baseMs else engineBaseMs
    val engineIncMs = if (engineIncMs < 0) incMs else engineIncMs
    fun base(white: Boolean) = if (white == userWhite) baseMs else engineBaseMs
    fun inc(white: Boolean) = if (white == userWhite) incMs else engineIncMs
}

/**
 * Everything that needs the chess engine: analysis of the current position (arrows, lines),
 * playing against the engine, and annotating a whole game.
 * All state is read and written on the main thread; engine callbacks are posted there.
 */
class EngineFeatures(
    private val vm: AppViewModel,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
    /** Program of an engine (the native library, or a PC program in the tests). */
    private val enginePath: (EngineKind) -> String,
    /** Extra environment of an engine process (Rodent IV: folder with its personalities). */
    private val engineEnv: (EngineKind) -> Map<String, String> = { emptyMap() },
) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: UciEngine? = null
    private var requestId = 0

    var engineName by mutableStateOf("")
        private set

    /** The engine in use for analysis, games and annotation; one stored value ("engine"). */
    var kind by mutableStateOf(EngineKind.entries.firstOrNull { it.id == prefs.getString("engine", null) } ?: EngineKind.Stockfish)
        private set

    /**
     * Changes the engine: the old process ends, a running analysis goes on with the new one.
     * Not during a game or an annotation (the dialogs offer the choice only before they start).
     */
    fun changeEngine(k: EngineKind) {
        if (k == kind || play != null || annotating) return
        val was = analysing
        if (was) { analysing = false; clearResult() }
        shutdown()
        kind = k
        prefs.edit().putString("engine", k.id).apply()
        engineName = ""
        options = emptyList()
        rawOptions = emptyMap()
        error = null
        optionsVersion++
        if (was) toggleAnalysis()
    }

    /** All options of the running engine, also those the app sets itself (UCI_Elo range, Personality). */
    private var rawOptions: Map<String, UciOption> by mutableStateOf(emptyMap())

    /** Range of UCI_Elo of the engine (Stockfish 1320-3190, Rodent IV 800-2800); null = unknown yet. */
    val eloRange: IntRange? get() = rawOptions["UCI_Elo"]?.let { o -> if (o.min != null && o.max != null) o.min!!.toInt()..o.max!!.toInt() else null }

    /** The personalities of Rodent IV (UCI option "Personality"; "---" = none), empty for other engines. */
    val personalityOption: UciOption? get() = options.firstOrNull { it.name == "Personality" && it.type == "combo" }

    /** Stored values of an engine's options: "uci.Hash" for Stockfish (as before 20.11.), "uci.rodent.Hash" … */
    private fun key(name: String) = if (kind == EngineKind.Stockfish) "uci.$name" else "uci.${kind.id}.$name"
    var options: List<UciOption> by mutableStateOf(emptyList())
        private set

    /** Problem with the engine (cannot start, crashed), for the engine panel. */
    var error: String? by mutableStateOf(null)
        private set

    // ------------------------------------------------------------------ settings

    var analysing by mutableStateOf(false)
        private set
    var multiPv by mutableIntStateOf(prefs.getInt("multipv", 3))
        private set
    var arrowMode by mutableStateOf(ArrowMode.entries[prefs.getInt("arrowMode", ArrowMode.Relative.ordinal).coerceIn(0, ArrowMode.entries.lastIndex)])
        private set
    var arrowLabel by mutableStateOf(
        ArrowLabel.entries.firstOrNull { it.name == prefs.getString("arrowLabel", null) }
            // before 15.11. the numbers were on/off and followed the colour mode
            ?: if (!prefs.getBoolean("arrowLabels", true)) ArrowLabel.Off
            else if (arrowMode == ArrowMode.Absolute) ArrowLabel.Absolute else ArrowLabel.Difference
    )
        private set

    fun changeMultiPv(n: Int) {
        multiPv = n.coerceIn(1, MAX_LINES)
        prefs.edit().putInt("multipv", multiPv).apply()
        restartAnalysis()
    }

    fun changeArrowMode(mode: ArrowMode) {
        arrowMode = mode
        prefs.edit().putInt("arrowMode", mode.ordinal).apply { if (mode != ArrowMode.Off) putInt("arrowModeOn", mode.ordinal) }.apply()
        rebuild()
    }

    /** Arrows on/off; "on" brings back the colour mode used last. */
    fun toggleArrows() {
        changeArrowMode(
            if (arrowMode != ArrowMode.Off) ArrowMode.Off
            else ArrowMode.entries.getOrElse(prefs.getInt("arrowModeOn", ArrowMode.Relative.ordinal)) { ArrowMode.Relative }.takeIf { it != ArrowMode.Off } ?: ArrowMode.Relative
        )
    }

    /**
     * Folder of the Syzygy tablebases, given to the engine as SyzygyPath (as DroidFish does).
     * Not chosen yet: the first usual folder that has Syzygy files is taken (Patrick 16.11.:
     * as easy to use as possible); "-" = switched off by the user.
     */
    var syzygyPath by mutableStateOf(prefs.getString("syzygyPath", null) ?: autoSyzygy())
        private set

    private fun autoSyzygy(): String {
        @Suppress("DEPRECATION")
        val root = android.os.Environment.getExternalStorageDirectory()
        return syzygyCandidates(root).firstOrNull { syzygyInfo(it).first > 0 }?.path ?: ""
    }

    /** Files and most pieces of the current Syzygy folder (0, 0 = none). */
    val syzygyStatus: Pair<Int, Int> get() = if (syzygyPath.isEmpty() || syzygyPath == "-") 0 to 0 else syzygyInfo(java.io.File(syzygyPath))

    fun changeSyzygyPath(path: String) {
        syzygyPath = path.trim()
        prefs.edit().putString("syzygyPath", syzygyPath).apply()
        engine?.setOption("SyzygyPath", syzygyPath.takeIf { it.isNotEmpty() && it != "-" } ?: "<empty>")
        vm.updateBook()             // the tablebase panel and board hints use the same folder
        restartAnalysis()
    }

    /** Engine plays from the opening book up to this move (0 = off); also in the dialog "Play". */
    var bookMoves by mutableIntStateOf(prefs.getInt("play.bookMoves", if (prefs.getBoolean("play.book", true)) 12 else 0))
        private set

    fun changeBookMoves(n: Int) {
        bookMoves = n.coerceIn(0, MAX_BOOK_MOVES)
        prefs.edit().putInt("play.bookMoves", bookMoves).apply()
    }

    /** Engine lines over several lines (false = one line, cut off at the edge; Patrick 15.11.). */
    var wrapLines by mutableStateOf(prefs.getBoolean("wrapLines", false))
        private set

    fun toggleWrapLines() {
        wrapLines = !wrapLines
        prefs.edit().putBoolean("wrapLines", wrapLines).apply()
    }

    /** The engine's best line with its depth in the line below the board (Patrick 19.11.), on by default. */
    var lineUnderBoard by mutableStateOf(prefs.getBoolean("lineUnderBoard", true))
        private set

    fun toggleLineUnderBoard() {
        lineUnderBoard = !lineUnderBoard
        prefs.edit().putBoolean("lineUnderBoard", lineUnderBoard).apply()
    }

    fun changeArrowLabel(label: ArrowLabel) {
        arrowLabel = label
        prefs.edit().putString("arrowLabel", label.name).apply()
        rebuild()
    }

    /** Difference -> rank -> absolute -> off -> difference. */
    fun cycleArrowLabel() = changeArrowLabel(ArrowLabel.entries[(arrowLabel.ordinal + 1) % ArrowLabel.entries.size])

    /** Value of a UCI option as set by the user, or the engine's default. */
    fun optionValue(o: UciOption): String = prefs.getString(key(o.name), null) ?: defaultFor(o)

    private fun defaultFor(o: UciOption): String = when (o.name) {
        // Half of the cores, at most 4; 64 MB hash (ARCHITEKTUR.md 4.3). Rodent IV: one thread, it is
        // about the personality more than the strength (Patrick 20.11.)
        "Threads" -> if (kind == EngineKind.Rodent) "1" else (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4).toString()
        "Hash" -> "64"
        else -> o.default
    }

    /**
     * Largest hash in MB: half of the phone's memory (Patrick 16.11.); the engine itself would offer
     * up to 32 TB. Android gives a process what it asks for or ends it, so a smaller value is safer.
     */
    val maxHashMb: Long by lazy {
        val am = vm.getApplication<android.app.Application>().getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        (mi.totalMem / 2 / (1024 * 1024)).coerceAtLeast(16)
    }

    /** The hash size in use (MB). */
    val hashMb: Long get() = options.firstOrNull { it.name == "Hash" }?.let { optionValue(it).toLongOrNull() } ?: 64L

    fun setOption(o: UciOption, value0: String) {
        val value = if (o.name == "Hash") (value0.toLongOrNull() ?: 64L).coerceIn(1, maxHashMb).toString() else value0
        val e = prefs.edit()
        if (value == o.default && o.name != "Threads" && o.name != "Hash") e.remove(key(o.name)) else e.putString(key(o.name), value)
        e.apply()
        engine?.setOption(o.name, value)
        // a new personality evaluates differently: no old scores from the hash table
        if (o.name == "Personality") { engine?.clearHash(); vm.updateBook() }     // the Rodent book follows the personality
        optionsVersion++
        restartAnalysis()
    }

    var optionsVersion by mutableIntStateOf(0)
        private set

    /**
     * Rodent IV gives only one or two of the requested lines when it searches with several threads
     * (lazy SMP; PC and Moto G30, 20.11.2026): with more than one line it searches with one thread.
     */
    private fun fitThreads(e: UciEngine, lines: Int) {
        if (kind != EngineKind.Rodent) return
        val o = rawOptions["Threads"] ?: return
        e.setOption("Threads", if (lines > 1) "1" else optionValue(o))
    }

    /** Options the app sets itself; they are not offered in the options dialog. */
    private val hiddenOptions = setOf("SyzygyPath", "MultiPV", "UCI_Chess960", "Ponder", "UCI_ShowWDL", "Debug Log File", "EvalFile", "NumaPolicy", "nodestime", "UCI_LimitStrength", "UCI_Elo", "Clear Hash",
        // Rodent IV: the app brings no Rodent books (they would add 36 MB), the log and the file name of
        // a personality are not for the user (the personality is chosen by name)
        "UseBook", "VerboseBook", "LogFile", "PersonalityFile", "GuideBookFile", "MainBookFile", "BookFilter",
        // Rodent IV, without an effect in the app (Patrick 20.11. asked what they mean): Verbose and Taunting
        // only write "info string" lines, which the app does not show; without PrintPv the engine panel
        // stays empty; PersonalityB is a second personality for Black (games engine against engine)
        "Verbose", "Taunting", "PrintPv", "PersonalityB")

    // ------------------------------------------------------------------ engine process

    private fun ensureEngine(): UciEngine? {
        engine?.let { if (it.isAlive) return it }
        return try {
            val e = UciEngine(listOf(enginePath(kind)), env = engineEnv(kind))
            e.start()
            rawOptions = LinkedHashMap(e.options)
            e.onDied = { main.post { if (engine === e) { engine = null; error = "engine stopped"; analysing = false; info = null; rebuild() } } }
            engine = e
            engineName = e.name
            options = e.options.values.filter { it.name !in hiddenOptions && it.type != "button" }
                .map { if (it.name == "Hash") it.copy(max = minOf(it.max ?: maxHashMb, maxHashMb)) else it }
            // Syzygy tablebases (Patrick 15.11.: only this format), folder chosen in the drawer
            if (e.options.keys.any { it.equals("SyzygyPath", ignoreCase = true) } && syzygyPath.isNotEmpty() && syzygyPath != "-") e.setOption("SyzygyPath", syzygyPath)
            for (o in e.options.values) {
                if (o.name in hiddenOptions) continue
                var v = prefs.getString(key(o.name), null) ?: if (o.name == "Threads" || o.name == "Hash") defaultFor(o) else null
                if (o.name == "Hash" && v != null) v = (v.toLongOrNull() ?: 64L).coerceIn(1, maxHashMb).toString()
                if (v != null) e.setOption(o.name, v)
            }
            // Rodent IV starts with UCI_LimitStrength on (Elo 2800): analysis always at full strength
            if (e.options.containsKey("UCI_LimitStrength")) e.setOption("UCI_LimitStrength", "false")
            if (e.options.containsKey("UseBook")) e.setOption("UseBook", "false")
            error = null
            e
        } catch (ex: Exception) {
            Log.w(TAG, "engine start ${enginePath(kind)}", ex)
            error = ex.message ?: ex.toString()
            null
        }
    }

    /** Loads the engine's name and options without searching (for the options dialog). */
    fun loadEngineInfo() { if (options.isEmpty()) ensureEngine() }

    fun shutdown() {
        engine?.quit()
        engine = null
    }

    // ------------------------------------------------------------------ analysis of the current position

    /** Newest result for the current position (null while there is none yet). */
    var info: SearchInfo? by mutableStateOf(null)
        private set
    var lines: List<EngineLine> by mutableStateOf(emptyList())
        private set
    var arrows: List<EngineArrow> by mutableStateOf(emptyList())
        private set

    /** Score of the best line from White's view, for the bar next to the board; null = unknown. */
    var score: Score? by mutableStateOf(null)
        private set

    private var infoPosition: Position? = null

    fun toggleAnalysis() {
        if (analysing) {
            analysing = false
            locked = false
            lockedFen = null
            engine?.cancel()
            clearResult()
        } else {
            if (play != null) stopPlay()
            if (ensureEngine() == null) return
            analysing = true
            onPositionChanged()
        }
    }

    private fun restartAnalysis() { if (analysing) onPositionChanged() }

    private fun clearResult() {
        info = null
        infoPosition = null
        lines = emptyList()
        arrows = emptyList()
        score = null
    }

    /** "position" text for the engine: start position plus the moves, so that it sees repetitions. */
    private fun positionCommand(node: Node): String {
        val moves = vm.game.uciMovesTo(node)
        val startFen = TextIO.toFEN(vm.game.startPosition)
        return if (moves == null) "fen " + TextIO.toFEN(vm.game.positionAt(node))
        else (if (startFen == TextIO.startPosFEN) "startpos" else "fen $startFen") + (if (moves.isEmpty()) "" else " moves " + moves.joinToString(" "))
    }

    // ---- engine lock and threat (Scid vs PC: "Lock" and "Show threat"; Patrick 16.11.)

    /** The engine stays at one position while the user steps through the game. */
    var locked by mutableStateOf(false)
        private set
    /** FEN of the locked position; the board shows the engine's arrows only there. */
    var lockedFen: String? by mutableStateOf(null)
        private set
    /** Move text of the locked position ("23...Nf6"), for the engine panel. */
    var lockedLabel by mutableStateOf("")
        private set

    fun toggleLock() {
        if (locked) {
            locked = false
            lockedFen = null
            restartAnalysis()
        } else {
            if (!analysing) toggleAnalysis()
            if (!analysing) return
            locked = true
            lockedFen = TextIO.toFEN(vm.position)
            lockedLabel = vm.node.move?.let { vm.game.moveNumber(vm.node) + vm.node.san } ?: ""
        }
    }

    /** Show what the opponent threatens: the engine looks at the position with the other side to move (null move). */
    var threat by mutableStateOf(false)
        private set

    fun toggleThreat() {
        if (!threat && MoveGen.inCheck(vm.position)) { vm.message = UiMessage(R.string.engine_threat_check); return }
        threat = !threat
        if (threat && !analysing) toggleAnalysis() else restartAnalysis()
    }

    /** True if the engine's lines belong to the position on the board (not locked elsewhere, no threat search). */
    val showsBoardPosition: Boolean get() = !threat && (!locked || lockedFen == TextIO.toFEN(vm.position))

    /** Called by the view model after every change of the position. */
    fun onPositionChanged() {
        if (annotating) return
        if (play != null) { playTurn(); return }
        if (!analysing) return
        if (locked && lockedFen != null && infoPosition != null) return       // stays where it was locked
        clearResult()
        val e = ensureEngine() ?: run { analysing = false; return }
        var pos = Position(vm.position)
        var command = positionCommand(vm.node)
        if (threat) {
            if (MoveGen.inCheck(pos)) { threat = false }
            else {
                // null move: the same position with the other side to move, no en passant
                pos.setWhiteMove(!pos.whiteMove)
                pos.setEpSquare(-1)
                command = "fen " + TextIO.toFEN(pos)
            }
        }
        if (MoveGen.instance.legalMoves(Position(pos)).isEmpty()) { e.cancel(); return }
        val id = ++requestId
        e.setOption("UCI_LimitStrength", "false")
        fitThreads(e, multiPv)
        e.search(SearchRequest(id, command, "infinite", multiPv, onInfo = { si ->
            main.post { if (si.requestId == requestId && analysing) { info = si; infoPosition = pos; rebuild() } }
        }))
    }

    private fun rebuild() {
        val si = info
        val pos = infoPosition
        if (si == null || pos == null || si.lines.isEmpty()) { lines = emptyList(); arrows = emptyList(); score = null; return }
        val white = pos.whiteMove
        val best = si.lines[0]
        // a threat search is not the score of the position on the board
        score = if (threat) null else toScore(best, white)
        val newLines = ArrayList<EngineLine>()
        val newArrows = ArrayList<EngineArrow>()
        val seen = HashSet<String>()
        for (l in si.lines) {
            val first = l.moves.firstOrNull() ?: continue
            val move = Lines.legalMove(pos, first)
            val moverMate = l.mate ?: 0
            val drop = if (best.mate != null || l.mate != null) 0.0 else ((best.cp ?: 0) - (l.cp ?: 0)) / 100.0
            val color = when (arrowMode) {
                ArrowMode.Absolute -> TrafficLight.absoluteColor((l.cp ?: 0) / 100.0, moverMate)
                else -> if (l.mate == null && best.mate != null && best.mate!! > 0) TrafficLight.evalColor(-5.0)   // misses a mate
                        else TrafficLight.dropColor(drop.coerceAtLeast(0.0), moverMate)
            }
            val sc = toScore(l, white)
            if (threat) {
                newLines.add(EngineLine(l.multiPv, scoreText(sc), l.depth, Lines.toSan(pos, l.moves, LINE_MOVES), null, THREAT_COLOR, emptyList(), null))
                if (arrowMode != ArrowMode.Off && move != null && seen.add(first)) newArrows.add(EngineArrow(move.from, move.to, THREAT_COLOR, l.multiPv.toString(), l.multiPv))
                continue
            }
            newLines.add(EngineLine(l.multiPv, scoreText(sc), l.depth, Lines.toSan(pos, l.moves, LINE_MOVES), move, color, l.moves, sc))
            if (arrowMode != ArrowMode.Off && move != null && seen.add(first)) {
                val label = when (arrowLabel) {
                    ArrowLabel.Off -> ""
                    ArrowLabel.Rank -> l.multiPv.toString()
                    ArrowLabel.Absolute -> if (l.mate != null) TrafficLight.mateLabel(l.mate!!) else TrafficLight.tenth((l.cp ?: 0) / 100.0)
                    ArrowLabel.Difference -> when {
                        l.mate != null -> TrafficLight.mateLabel(l.mate!!)
                        si.lines.size < 2 -> ""
                        else -> TrafficLight.diffLabel(l === best, drop)
                    }
                }
                // black and grey only on the board; the dots of the lines keep their colours
                val arrowColor = if (arrowMode == ArrowMode.Mono) (if (l === best) MONO_BEST else MONO_OTHER) else color
                newArrows.add(EngineArrow(move.from, move.to, arrowColor, label, l.multiPv))
            }
        }
        lines = newLines
        arrows = newArrows
    }

    /** Plays the first move of an engine line on the board. */
    fun playLine(line: EngineLine) { if (showsBoardPosition) line.firstMove?.let { vm.playMoveFromEngine(it, userChoice = true) } }

    // ------------------------------------------------------------------ playing against the engine

    var play: PlayState? by mutableStateOf(null)
        private set
    var whiteClockMs by mutableLongStateOf(0)
        private set
    var blackClockMs by mutableLongStateOf(0)
        private set
    var thinking by mutableStateOf(false)
        private set
    private var clockJob: Job? = null
    private var turnStartedAt = 0L

    /** Starts a game against the engine from the current position. */
    fun startPlay(state: PlayState) {
        if (ensureEngine() == null) { vm.message = UiMessage(R.string.engine_error, error ?: ""); return }
        if (analysing) { analysing = false; clearResult() }
        engine?.cancel()
        engine?.newGame()
        play = state
        playStart = vm.node
        whiteClockMs = state.base(true)
        blackClockMs = state.base(false)
        vm.flipped = !state.userWhite
        startClock()
        playTurn()
    }

    /** The position the game against the engine started from: no take-back before it. */
    private var playStart: Node? = null

    /** True if there is an own move of the user to take back. */
    val canTakeBack: Boolean get() = play != null && lastUserMove() != null

    private fun lastUserMove(): Node? {
        val p = play ?: return null
        var n: Node? = vm.node
        while (n != null && n !== playStart) {
            val parent = n.parent ?: return null
            if (vm.game.positionAt(parent).whiteMove == p.userWhite) return n
            n = parent
        }
        return null
    }

    /**
     * Takes back the user's last move and the engine's answer (DroidFish, Lichess app): the moves are
     * removed from the game, the user is to move again, the clocks go on.
     */
    fun takeBack() {
        val n = lastUserMove() ?: return
        requestId++
        engine?.cancel()
        thinking = false
        pondering = false
        ponderHitDone = false
        ponderTarget = null
        vm.deleteFromHere(n)
        turnStartedAt = System.currentTimeMillis()
    }

    fun stopPlay() {
        // after a game with less strength the analysis is at full strength again (and without book)
        if (play?.elo?.let { it > 0 } == true) engine?.setOption("UCI_LimitStrength", "false")
        if (play != null && kind == EngineKind.Rodent) engine?.setOption("UseBook", "false")
        play = null
        thinking = false
        pondering = false
        ponderHitDone = false
        ponderTarget = null
        clockJob?.cancel()
        clockJob = null
        engine?.cancel()
    }

    private fun startClock() {
        clockJob?.cancel()
        val p = play ?: return
        if (p.moveTimeMs > 0) return
        turnStartedAt = System.currentTimeMillis()
        clockJob = scope.launch {
            var last = System.currentTimeMillis()
            while (isActive && play != null) {
                delay(100)
                val now = System.currentTimeMillis()
                val spent = now - last
                last = now
                if (gameOverText(vm.position) != null || vm.node.children.isNotEmpty()) continue     // clocks stand still
                if (vm.position.whiteMove) whiteClockMs -= spent else blackClockMs -= spent
                if (whiteClockMs <= 0 || blackClockMs <= 0) {
                    val whiteLost = whiteClockMs <= 0
                    if (whiteLost) whiteClockMs = 0 else blackClockMs = 0
                    vm.finishGame(if (whiteLost) "0-1" else "1-0", UiMessage(if (whiteLost == p.userWhite) R.string.play_you_lost_time else R.string.play_engine_lost_time))
                    stopPlay()
                }
            }
        }
    }

    /** Returns the result ("1-0", "0-1", "1/2-1/2") if the game is over in [pos], else null. */
    fun gameOverText(pos: Position): String? {
        if (MoveGen.instance.legalMoves(Position(pos)).isNotEmpty()) return if (pos.halfMoveClock >= 100) "1/2-1/2" else null
        return if (MoveGen.inCheck(pos)) (if (pos.whiteMove) "0-1" else "1-0") else "1/2-1/2"
    }

    /** Called after every move in play mode: lets the engine move if it is its turn. */
    private fun playTurn() {
        val p = play ?: return
        val pos = Position(vm.position)
        val over = gameOverText(pos)
        if (over != null) {
            if (vm.node.children.isEmpty()) {
                val msg = when {
                    over == "1/2-1/2" -> R.string.play_draw
                    (over == "1-0") == p.userWhite -> R.string.play_you_won
                    else -> R.string.play_you_lost
                }
                vm.finishGame(over, UiMessage(msg))
                stopPlay()
            }
            return
        }
        // The engine only moves at the end of the line (the user may step back and look).
        if (pos.whiteMove == p.userWhite || vm.node.children.isNotEmpty()) { thinking = false; if (!pondering) engine?.cancel(); return }
        val node = vm.node
        val inBook = p.bookMoves > 0 && pos.fullMoveCounter <= p.bookMoves
        if (inBook && kind != EngineKind.Rodent) {
            val bookMove = vm.books.pick(pos)
            if (bookMove != null) {
                val id = ++requestId
                thinking = true
                // a short pause, so that the move is seen as an answer
                scope.launch {
                    delay(BOOK_MOVE_DELAY)
                    if (id != requestId || play !== p || vm.node !== node) return@launch
                    thinking = false
                    if (p.moveTimeMs <= 0) { if (pos.whiteMove) whiteClockMs += p.inc(true) else blackClockMs += p.inc(false) }
                    vm.playMoveFromEngine(bookMove, userChoice = false)
                }
                return
            }
        }
        val e = ensureEngine() ?: run { stopPlay(); return }
        // Pondering on the move the user has just played: the search goes on as a normal one.
        val pb = ponderBase
        if (pondering && pb != null && node.parent === pb && node.move?.let { TextIO.moveToUCIString(it) } == ponderMove) {
            pondering = false
            ponderHitDone = true
            thinking = true
            ponderTarget = node
            e.ponderHit()
            return
        }
        pondering = false
        val id = ++requestId
        setStrength(e, p)
        if (kind == EngineKind.Rodent) e.setOption("UseBook", inBook.toString())
        thinking = true
        fitThreads(e, 1)
        e.search(SearchRequest(id, positionCommand(node), goCommand(p, pos.whiteMove), 1, onDone = { best, info ->
            main.post { engineMoved(p, id, node, best, info) }
        }))
    }

    private fun setStrength(e: UciEngine, p: PlayState) {
        if (p.elo > 0) { e.setOption("UCI_LimitStrength", "true"); e.setOption("UCI_Elo", p.elo.toString()) }
        else e.setOption("UCI_LimitStrength", "false")
        e.setOption("Ponder", if (p.ponder) "true" else "false")
    }

    /** The "go" parameters for the engine playing [engineWhite]. */
    private fun goCommand(p: PlayState, engineWhite: Boolean): String {
        val own = if (engineWhite) whiteClockMs else blackClockMs
        return when {
            p.moveTimeMs > 0 -> "movetime ${p.moveTimeMs}"
            // With UCI_LimitStrength, Stockfish searches several lines but plans its time as at full
            // strength: at 5+3 it took 42 s for the first move (PC, 15.11.2026). So the app sets the time.
            p.elo > 0 -> "movetime ${limitedMoveTime(own, p.inc(engineWhite))}"
            else -> "wtime ${whiteClockMs.coerceAtLeast(50)} btime ${blackClockMs.coerceAtLeast(50)} winc ${p.inc(true)} binc ${p.inc(false)}"
        }
    }

    // pondering: the engine thinks on [ponderMove] after its own move ([ponderBase] = position after it)
    /** The engine thinks in the user's time now (shown in the engine panel). */
    val isPondering: Boolean get() = pondering && play != null
    private var pondering by mutableStateOf(false)
    private var ponderHitDone = false
    private var ponderBase: Node? = null
    private var ponderMove: String? = null
    private var ponderTarget: Node? = null

    /** The engine's search ended in position [node] (its turn): play the move, then maybe ponder. */
    private fun engineMoved(p: PlayState, id: Int, node: Node, best: String?, info: SearchInfo) {
        if (id != requestId || play !== p || vm.node !== node) return
        thinking = false
        val pos = vm.position
        // Rodent IV, much weakened, once answered "bestmove 0000" (Moto G30, 20.11.2026): then the
        // first move of its last line, or one new search; without this the game stood still.
        val move = best?.let { Lines.legalMove(pos, it) }
            ?: info.lines.firstOrNull()?.moves?.firstOrNull()?.let { Lines.legalMove(pos, it) }
        if (move == null) {
            if (retriedAt !== node) { retriedAt = node; playTurn() }
            else vm.message = UiMessage(R.string.engine_error, "bestmove ${best ?: "–"}")
            return
        }
        if (p.moveTimeMs <= 0) { if (pos.whiteMove) whiteClockMs += p.inc(true) else blackClockMs += p.inc(false) }
        vm.playMoveFromEngine(move, userChoice = false)
        val reply = info.ponder
        if (p.ponder && reply != null && play === p && vm.node.children.isEmpty()) startPonder(p, reply)
    }

    /** Position in which the engine gave no move and was asked once more. */
    private var retriedAt: Node? = null

    /** Thinks in the user's time on the reply the engine expects (UCI "go ponder"). */
    private fun startPonder(p: PlayState, reply: String) {
        val e = engine ?: return
        val base = vm.node
        val replyMove = Lines.legalMove(vm.position, reply)
        if (replyMove == null || gameOverText(vm.position) != null) return
        // Rodent takes a book move at once and would not think in the user's time: no pondering
        // while the position after the reply is still in the book
        val after = Position(vm.position).also { it.makeMove(replyMove, org.petero.droidfish.gamelogic.UndoInfo()) }
        if (kind == EngineKind.Rodent && p.bookMoves > 0 && after.fullMoveCounter <= p.bookMoves) return
        if (kind == EngineKind.Rodent) e.setOption("UseBook", "false")
        val id = ++requestId
        pondering = true
        ponderHitDone = false
        ponderBase = base
        ponderMove = reply
        val cmd = positionCommand(base).let { if (it.contains(" moves ")) "$it $reply" else "$it moves $reply" }
        fitThreads(e, 1)
        e.search(SearchRequest(id, cmd, "ponder " + goCommand(p, !vm.position.whiteMove), 1, onDone = { best, info ->
            main.post {
                // only a search that became normal by "ponderhit" plays its move
                val target = ponderTarget
                if (!ponderHitDone || target == null) return@post
                ponderHitDone = false
                ponderTarget = null
                if (id != requestId) return@post
                engineMoved(p, id, target, best, info)
            }
        }))
    }

    /** Time per move for an engine with limited strength: about what a club player spends at this time control. */
    private fun limitedMoveTime(remainingMs: Long, incMs: Long): Long =
        (remainingMs / 60 + incMs / 2).coerceAtMost(remainingMs / 8).coerceAtLeast(50)

    /** The user has moved in play mode: add the increment to the user's clock. */
    fun onUserMoved(whiteMoved: Boolean) {
        val p = play ?: return
        if (p.moveTimeMs <= 0) { if (whiteMoved) whiteClockMs += p.inc(true) else blackClockMs += p.inc(false) }
    }

    // ------------------------------------------------------------------ annotating the whole game

    var annotating by mutableStateOf(false)
        private set

    /** Progress of the annotation, 0..1. */
    var annotateProgress by mutableStateOf(0f)
        private set
    private var annotateJob: Job? = null

    /**
     * Scores (White's view) of the positions the running analysis has finished so far, by node.
     * The graph shows these while the analysis runs (Patrick 16.11.: in the second run the graph of
     * the first one stood still); null when no analysis runs.
     */
    var annotateScores by mutableStateOf<Map<Node, Score>?>(null)
        private set

    fun cancelAnnotate() { annotateJob?.cancel() }

    /**
     * Analyses the main line (from the last position to the first, so that the hash table helps),
     * writes [%eval] to every move, marks inaccuracies, mistakes and blunders with ?!, ?, ?? as
     * Lichess does, and adds the engine's better line as a variation for mistakes and blunders.
     */
    fun annotate(moveTimeMs: Long, forward: Boolean = false, watch: Boolean = false) {
        if (annotating) return
        val e = ensureEngine() ?: run { vm.message = UiMessage(R.string.engine_error, error ?: ""); return }
        val game = vm.game
        val nodes = game.mainLine()
        if (nodes.isEmpty()) return
        if (play != null) stopPlay()
        val wasAnalysing = analysing
        analysing = false
        clearResult()
        annotating = true
        annotateProgress = 0f
        annotateScores = emptyMap()
        // foreground service + wake lock: the analysis goes on with the screen off
        val context = vm.getApplication<android.app.Application>()
        AnalysisService.start(context) { cancelAnnotate() }
        val startNode = vm.node
        annotateJob = scope.launch {
            // positions[i] = position before move i; positions[n] = final position
            val all = listOf(game.root) + nodes
            val results = arrayOfNulls<PvLine>(all.size)
            val whiteToMove = BooleanArray(all.size)
            var done = false
            try {
                e.cancel()
                e.newGame()
                e.setOption("UCI_LimitStrength", "false")
                // backwards (default, the hash table helps) or forwards (Scid vs PC offers both)
                val order = if (forward) all.indices.toList() else all.indices.reversed()
                for ((k, i) in order.withIndex()) {
                    val pos = game.positionAt(all[i])
                    whiteToMove[i] = pos.whiteMove
                    // watching: the board goes along and the engine panel shows the search
                    if (watch && vm.game === game) vm.goTo(all[i], animate = false)
                    if (MoveGen.instance.legalMoves(Position(pos)).isNotEmpty()) {
                        val id = ++requestId
                        val answer = CompletableDeferred<SearchInfo>()
                        val shown = Position(pos)
                        fitThreads(e, if (watch) multiPv.coerceAtMost(2) else 1)
                        e.search(SearchRequest(id, positionCommand(all[i]), "movetime $moveTimeMs", if (watch) multiPv.coerceAtMost(2) else 1,
                            onInfo = if (!watch) null else { si -> main.post { if (si.requestId == requestId && annotating) { info = si; infoPosition = shown; rebuild() } } },
                            onDone = { _, si -> answer.complete(si) }))
                        results[i] = answer.await().best ?: throw IllegalStateException("engine gave no result")
                    }
                    annotateScores = (annotateScores ?: emptyMap()) + (all[i] to scoreOf(game, all[i], results[i], whiteToMove[i]))
                    annotateProgress = (k + 1).toFloat() / all.size
                    AnalysisService.progress(context, (annotateProgress * 100).toInt())
                }
                done = true
            } catch (ex: Exception) {
                e.cancel()
                if (ex !is kotlinx.coroutines.CancellationException) { Log.w(TAG, "annotate", ex); vm.message = UiMessage(R.string.engine_error, ex.message ?: "") }
            } finally {
                annotating = false
                AnalysisService.stop(context)
                if (watch) { clearResult(); if (vm.game === game) vm.goTo(startNode, animate = false) }
                if (done && vm.game === game) applyAnnotation(all, results, whiteToMove)
                annotateScores = null
                if (wasAnalysing && play == null) { analysing = true; onPositionChanged() }
            }
        }
    }

    private fun applyAnnotation(all: List<Node>, results: Array<PvLine?>, whiteToMove: BooleanArray) {
        val game = vm.game
        // a new analysis replaces the old one (Patrick 16.11.): the variations an earlier analysis put
        // in (first move with only a score as comment) go; scores and marks are written again below
        for (n in all) {
            n.children.removeAll { c -> c !== n.children.firstOrNull() && CommentData.parse(c.commentAfter).let { it.eval != null && it.text.isEmpty() } }
        }
        // score of every position from White's view; positions without moves: mate or stalemate
        val scores = Array(all.size) { i -> scoreOf(game, all[i], results[i], whiteToMove[i]) }
        var marks = 0
        for (i in 1 until all.size) {
            val node = all[i]
            val s = scores[i]
            val eval = if (s.mate != 0) Eval(null, mateForComment(s, results[i] == null), results[i]?.depth) else Eval(s.pawns, null, results[i]?.depth)
            node.commentAfter = CommentData.parse(node.commentAfter).copy(eval = eval).format()
            val whiteMoved = whiteToMove[i - 1]
            val judgement = Analysis.judge(scores[i - 1], s, whiteMoved)
            node.nags.removeAll { it in 1..6 }
            if (judgement != null) {
                node.nags.add(0, judgement.nag)
                marks++
                // The engine's line from the position before the move, if it starts with another move.
                val better = results[i - 1]
                val parent = node.parent
                if (better != null && parent != null && judgement.nag != 6) {
                    val pos = game.positionAt(parent)
                    val firstMove = better.moves.firstOrNull()?.let { Lines.legalMove(pos, it) }
                    if (firstMove != null && firstMove != node.move && parent.children.none { it.move == firstMove }) {
                        var at: Node = parent
                        val p = Position(pos)
                        val ui = org.petero.droidfish.gamelogic.UndoInfo()
                        for ((k, u) in better.moves.take(6).withIndex()) {
                            val m = Lines.legalMove(p, u) ?: break
                            val child = at.addChild(Move(m), io.github.patrickric.scidpocket.chess.San.of(p, m))
                            if (k == 0) child.commentAfter = CommentData(eval = scores[i - 1].let { b -> if (b.mate != 0) Eval(null, b.mate, null) else Eval(b.pawns, null, null) }).format()
                            p.makeMove(m, ui)
                            at = child
                        }
                    }
                }
            }
        }
        val pawns = scores.map<Score, Double?> { it.asPawns.coerceIn(-10.0, 10.0) }
        val (wa, ba) = Analysis.gameAccuracy(pawns, game.startPosition.whiteMove)
        if (wa != null) game.headers["WhiteAccuracy"] = String.format(java.util.Locale.ROOT, "%.1f", wa)
        if (ba != null) game.headers["BlackAccuracy"] = String.format(java.util.Locale.ROOT, "%.1f", ba)
        game.headers["Annotator"] = "Scid Pocket, $engineName"
        vm.treeChanged()
        vm.message = UiMessage(R.string.annotate_done, marks)
    }

    /** Score of a position from White's view; without a result (no legal move) mate or stalemate. */
    private fun scoreOf(game: io.github.patrickric.scidpocket.chess.GameTree, n: Node, r: PvLine?, whiteToMove: Boolean): Score {
        if (r != null) return toScore(r, whiteToMove)
        val pos = game.positionAt(n)
        return if (MoveGen.inCheck(pos)) Score(0.0, if (pos.whiteMove) -1 else 1) else Score(0.0)
    }

    /** Mate distance for "[%eval #n]": Lichess writes #-0 never; a mated side on the board gets #0-like extreme. */
    private fun mateForComment(s: Score, onBoard: Boolean): Int = if (onBoard) (if (s.mate > 0) 1 else -1) else s.mate

    // ------------------------------------------------------------------ helpers

    /** Engine score (side to move) -> White's view. */
    private fun toScore(l: PvLine, whiteToMove: Boolean): Score {
        val sign = if (whiteToMove) 1 else -1
        return if (l.mate != null) Score(0.0, (if (l.mate == 0) -1 else l.mate!!) * sign) else Score((l.cp ?: 0) / 100.0 * sign)
    }

    companion object {
        /** Moves of an engine line that are shown; the preview plays exactly these (Patrick 16.11.: the line grew). */
        const val LINE_MOVES = 12
        /** Most engine lines the user can choose (Scid vs PC allows more, but on a phone screen ten is plenty). */
        /** Colour of threat arrows and dots (red). */
        const val THREAT_COLOR = 0xD83030
        /** Arrows in black and grey (ArrowMode.Mono): the best move and the others. */
        const val MONO_BEST = 0x101010
        const val MONO_OTHER = 0x8C8C8C
        const val MAX_LINES = 10
        const val MAX_BOOK_MOVES = 30
        const val BOOK_MOVE_DELAY = 400L
        /** Scores at or above this many pawns are tablebase wins (Stockfish: 20000 cp minus plies). */
        const val TB_WIN_PAWNS = 190.0

        /** Folders where Syzygy files usually are (also those of DroidFish), searched automatically. */
        fun syzygyCandidates(root: java.io.File): List<java.io.File> =
            listOf("syzygy", "Syzygy", "scid/syzygy", "DroidFish/rtb", "Download/syzygy", "Download/Syzygy", "Documents/syzygy")
                .map { java.io.File(root, it) }

        /** Number of Syzygy files in [dir] and the most pieces they cover ("KQvKR.rtbw" = 4). */
        fun syzygyInfo(dir: java.io.File): Pair<Int, Int> {
            val files = dir.listFiles { f -> f.name.endsWith(".rtbw") || f.name.endsWith(".rtbz") } ?: return 0 to 0
            val pieces = files.maxOfOrNull { f -> f.name.substringBefore('.').count { it.isLetter() && it != 'v' } } ?: 0
            return files.size to pieces
        }
        private const val TAG = "ScidPocket"

        /** "+0.35", "-1.20", "#5", "#-3" (White's view). */
        fun scoreText(s: Score): String = when {
            s.mate != 0 -> "#" + s.mate
            // Stockfish reports a tablebase win as 20000 minus the distance in plies (UCIEngine::to_cp)
            s.pawns >= TB_WIN_PAWNS -> "TB+"
            s.pawns <= -TB_WIN_PAWNS -> "TB−"
            else -> (if (s.pawns > 0) "+" else if (s.pawns < 0) "−" else "") + String.format(java.util.Locale.ROOT, "%.2f", abs(s.pawns))
        }

        fun clockText(ms: Long): String {
            val total = (ms.coerceAtLeast(0) + 999) / 1000
            return if (ms < 10_000) String.format(java.util.Locale.ROOT, "0:%04.1f", ms.coerceAtLeast(0) / 1000.0)
            else if (total >= 3600) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", total / 3600, total / 60 % 60, total % 60)
            else String.format(java.util.Locale.ROOT, "%d:%02d", total / 60, total % 60)
        }
    }
}
