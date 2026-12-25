package io.github.patrickric.scidpocket.puzzle

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.Slide
import io.github.patrickric.scidpocket.chess.GameTree
import io.github.patrickric.scidpocket.chess.Node
import io.github.patrickric.scidpocket.chess.PgnReader
import io.github.patrickric.scidpocket.scidcore.ScidDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.BitSet
import kotlin.random.Random

/** What the feedback area under the board says (texts as in the Lichess app). */
enum class Feedback { Loading, YourTurn, BestMove, NotTheMove, Success, Complete }

/** One puzzle of this session: tapping it opens the puzzle again (then without rating). */
data class SessionItem(val index: Int, val won: Boolean)

/**
 * One line of the puzzle history, as the table of Scid vs PC (Patrick 16.11.: without "#"):
 * the theme chosen then, the puzzle's rating, the time needed, the date, the tries.
 */
data class HistoryEntry(val index: Int, val theme: Int, val rating: Int, val timeMs: Long, val date: Long, val tries: Int, val won: Boolean)

/** Difficulty as in the Lichess app: offset of the puzzle rating to the user's rating. */
enum class Difficulty(val offset: Int, val label: Int) {
    Easiest(-600, R.string.puzzle_easiest), Easier(-300, R.string.puzzle_easier), Normal(0, R.string.puzzle_normal),
    Harder(300, R.string.puzzle_harder), Hardest(600, R.string.puzzle_hardest),
}

/**
 * The puzzle trainer: 150000 Lichess puzzles in a Scid base (assets/puzzles, made by
 * tools/make-puzzles.sh). Format of a puzzle (Scid vs PC, tactics.tcl): Event = themes with blanks
 * around them, WhiteElo = puzzle rating, FEN = position BEFORE the opponent's move; the first move
 * of the game is the opponent's, then solution and forced replies alternate.
 *
 * The flow follows the Lichess app (lichess-mobile, lib/src/model/puzzle/puzzle_controller.dart):
 * the opponent's move is shown, the user finds the moves of the solution, any mate is accepted,
 * a wrong move is taken back and the puzzle counts as failed, the solution as well. A hint makes
 * the puzzle unrated (puzzle_controller.dart: rated = !hintShown). The result counts when the
 * puzzle is over.
 * Rating: Glicko-2 like Lichess, against the puzzle's rating (puzzles have no deviation in the
 * data, [PUZZLE_DEVIATION] is assumed).
 *
 * All state is read and written on the main thread.
 */
class PuzzleTrainer(private val context: Context, private val scope: CoroutineScope, private val overrideBase: File? = null) {
    private val prefs = context.getSharedPreferences("scidpocket", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "puzzles")

    /** Theme keys in the order of the resources (index 0 = "mix" = all puzzles). */
    val themeKeys: List<String> = context.resources.getStringArray(R.array.puzzle_theme_keys).toList()

    private var db: ScidDatabase? = null
    private var ratings = ShortArray(0)
    private var themeBits = LongArray(0)          // two longs per puzzle, bit i = themeKeys[i]
    private var played = BitSet()

    // ---------------------------------------------------------------- state for the screen

    /** 0..1 while the files are copied and the index is built; -1 when ready. */
    var preparing by mutableFloatStateOf(0f)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var count by mutableIntStateOf(0)
        private set
    /** Number of puzzles per theme (same order as [themeKeys]). */
    var themeCounts: IntArray by mutableStateOf(IntArray(0))
        private set

    var rating by mutableStateOf(loadRating())
        private set
    /** Change of the rating by the last puzzle (shown after it), 0 = none. */
    var ratingDiff by mutableIntStateOf(0)
        private set

    var theme by mutableIntStateOf(prefs.getInt("puzzleTheme", 0).coerceAtLeast(0))
        private set
    var difficulty by mutableStateOf(Difficulty.entries.getOrElse(prefs.getInt("puzzleDifficulty", 2)) { Difficulty.Normal })
        private set
    var jumpNext by mutableStateOf(prefs.getBoolean("puzzleJumpNext", false))
        private set

    var index by mutableIntStateOf(-1)
        private set
    var tree by mutableStateOf(GameTree())
        private set
    var node: Node by mutableStateOf(tree.root)
        private set
    var position: Position by mutableStateOf(tree.startPosition)
        private set
    var userWhite by mutableStateOf(true)
        private set
    var flipped by mutableStateOf(false)
    /** The list of themes is shown instead of the board. */
    var showThemes by mutableStateOf(false)
    var feedback by mutableStateOf(Feedback.Loading)
        private set
    /** The puzzle is over (solved, or the solution was shown): the user may step through it. */
    var done by mutableStateOf(false)
        private set
    /** A mistake or the solution: the puzzle counts as failed. */
    var failed by mutableStateOf(false)
        private set
    /** A hint was used: as in the Lichess app the puzzle is then not rated (but still won or lost). */
    var hintUsed by mutableStateOf(false)
        private set
    /** This puzzle changes the rating (false when a puzzle is played again). */
    var rated by mutableStateOf(true)
        private set
    var hintSquare by mutableIntStateOf(-1)
        private set
    var selected by mutableIntStateOf(-1)
        private set
    var targets: Set<Int> by mutableStateOf(emptySet())
        private set
    var slide: Slide? by mutableStateOf(null)
        private set
    private var slideSerial = 0
    /** Moves to choose from when a pawn promotes. */
    var promotion: List<Move>? by mutableStateOf(null)
        private set
    var session: List<SessionItem> by mutableStateOf(emptyList())
        private set
    /** All solved or failed puzzles, newest first (files/puzzles/history.txt). */
    var history: List<HistoryEntry> by mutableStateOf(emptyList())
        private set
    var showHistory by mutableStateOf(false)
    private var startedAt = 0L
    private var wrongMoves = 0

    /** The puzzle's own data, shown when it is over. */
    val puzzleRating: Int get() = tree.header("WhiteElo").toIntOrNull() ?: 0
    val puzzleId: String get() = tree.header("PuzzleId")
    val puzzleThemes: List<Int> get() = tree.header("Event").split(' ').filter { it.isNotEmpty() }.mapNotNull { k -> themeKeys.indexOf(k).takeIf { it > 0 } }

    private var solution: List<Node> = emptyList()   // main line: opponent, user, opponent, ...
    private var job: Job? = null

    // ---------------------------------------------------------------- start

    /** Copies the puzzle files (first time), builds or loads the index and shows the first puzzle. */
    private var started = false

    fun start() {
        if (started) return
        started = true
        error = null
        scope.launch {
            try {
                val base = withContext(Dispatchers.IO) { prepare() }
                count = ratings.size
                themeCounts = IntArray(themeKeys.size) { t -> if (t == 0) count else (0 until count).count { hasTheme(it, t) } }
                preparing = -1f
                Log.i(TAG, "puzzles ready: $count from $base")
                next()
            } catch (e: Exception) {
                Log.w(TAG, "puzzles", e)
                error = e.message ?: e.toString()
                started = false
            }
        }
    }

    private fun prepare(): String {
        val base = overrideBase?.path ?: copyAssets()
        val d = ScidDatabase.open("$base.si4", readOnly = true)
        db = d
        val n = d.gameCount
        val cache = File(dir, "index-v1.bin")
        if (!readIndex(cache, n)) {
            val r = ShortArray(n)
            val t = LongArray(2 * n)
            var first = 0
            while (first < n) {
                val page = d.headers(first, minOf(PAGE, n - first))
                for (h in page) {
                    r[h.index] = h.whiteElo.toShort()
                    for (k in h.event.split(' ')) {
                        if (k.isEmpty()) continue
                        val i = themeKeys.indexOf(k)
                        if (i > 0) t[2 * h.index + i / 64] = t[2 * h.index + i / 64] or (1L shl (i % 64))
                    }
                }
                first += PAGE
                preparing = 0.3f + 0.7f * first / n
            }
            ratings = r
            themeBits = t
            writeIndex(cache)
        }
        played = readPlayed()
        history = readHistory()
        return base
    }

    /** The puzzle base is in the assets; Scid needs real files, so it is copied once (19 MB). */
    private fun copyAssets(): String {
        dir.mkdirs()
        val assets = context.assets
        val names = listOf("puzzles.si4", "puzzles.sg4", "puzzles.sn4")
        // openFd works only for uncompressed assets; available() of an asset stream is its full (unpacked) length.
        val sizes = names.map { n -> assets.open("puzzles/$n").use { it.available().toLong() } }
        val total = sizes.sum().toFloat()
        var copied = 0L
        for ((i, n) in names.withIndex()) {
            val f = File(dir, n)
            if (f.length() == sizes[i]) { copied += sizes[i]; continue }
            val tmp = File(dir, "$n.tmp")
            assets.open("puzzles/$n").use { inp ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    while (true) {
                        val k = inp.read(buf)
                        if (k < 0) break
                        out.write(buf, 0, k)
                        copied += k
                        preparing = 0.3f * copied / total
                    }
                }
            }
            if (!tmp.renameTo(f)) throw java.io.IOException("cannot write $f")
            File(dir, "index-v1.bin").delete()
        }
        return File(dir, "puzzles").path
    }

    private fun readIndex(f: File, n: Int): Boolean = try {
        DataInputStream(f.inputStream().buffered()).use { inp ->
            if (inp.readInt() != n || inp.readInt() != themeKeys.size) return false
            ratings = ShortArray(n) { inp.readShort() }
            themeBits = LongArray(2 * n) { inp.readLong() }
            true
        }
    } catch (e: Exception) { false }

    private fun writeIndex(f: File) {
        try {
            DataOutputStream(f.outputStream().buffered()).use { out ->
                out.writeInt(ratings.size)
                out.writeInt(themeKeys.size)
                for (r in ratings) out.writeShort(r.toInt())
                for (b in themeBits) out.writeLong(b)
            }
        } catch (e: Exception) { Log.w(TAG, "index", e) }
    }

    private fun readHistory(): List<HistoryEntry> = try {
        // a damaged line costs only itself, not the whole history (review 25.12.2026, F13)
        File(dir, "history.txt").readLines().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 7) null else HistoryEntry(
                f[0].toIntOrNull() ?: return@mapNotNull null, f[1].toIntOrNull() ?: return@mapNotNull null,
                f[2].toIntOrNull() ?: return@mapNotNull null, f[3].toLongOrNull() ?: return@mapNotNull null,
                f[4].toLongOrNull() ?: return@mapNotNull null, f[5].toIntOrNull() ?: return@mapNotNull null, f[6] == "1",
            )
        }
    } catch (e: Exception) { emptyList() }

    /** Writes the history one write after the other, each into a new file that then replaces the old one. */
    private val historyWriter = Dispatchers.IO.limitedParallelism(1)

    private fun writeHistory() {
        val text = history.joinToString("\n") { h -> listOf(h.index, h.theme, h.rating, h.timeMs, h.date, h.tries, if (h.won) 1 else 0).joinToString("\t") }
        scope.launch(historyWriter) { try { writeReplacing(File(dir, "history.txt")) { it.writeText(text) } } catch (e: Exception) { Log.w(TAG, "history", e) } }
    }

    private fun readPlayed(): BitSet = try { BitSet.valueOf(File(dir, "played.bin").readBytes()) } catch (e: Exception) { BitSet() }
    private fun writePlayed() { try { writeReplacing(File(dir, "played.bin")) { it.writeBytes(played.toByteArray()) } } catch (e: Exception) { Log.w(TAG, "played", e) } }

    /**
     * Writes [target] through a new file that then takes its place: when Android ends the app in the middle,
     * the old file stays whole (F13: written in place, the solved puzzles could be cut off).
     */
    private fun writeReplacing(target: File, write: (File) -> Unit) {
        val tmp = File(target.path + ".tmp")
        write(tmp)
        if (!tmp.renameTo(target)) { tmp.delete(); throw java.io.IOException("cannot write $target") }
    }

    private fun hasTheme(i: Int, t: Int) = t == 0 || themeBits[2 * i + t / 64] and (1L shl (t % 64)) != 0L

    // ---------------------------------------------------------------- settings

    fun changeTheme(t: Int) {
        theme = t
        prefs.edit().putInt("puzzleTheme", t).apply()
        if (db != null) next()
    }

    fun changeDifficulty(d: Difficulty) {
        difficulty = d
        prefs.edit().putInt("puzzleDifficulty", d.ordinal).apply()
    }

    fun toggleJumpNext() {
        jumpNext = !jumpNext
        prefs.edit().putBoolean("puzzleJumpNext", jumpNext).apply()
    }

    private fun loadRating() = Glicko(
        prefs.getFloat("puzzleRating", Glicko2.START.rating.toFloat()).toDouble(),
        prefs.getFloat("puzzleDeviation", Glicko2.START.deviation.toFloat()).toDouble(),
        prefs.getFloat("puzzleVolatility", Glicko2.START.volatility.toFloat()).toDouble(),
    )

    private fun saveRating(g: Glicko) {
        rating = g
        prefs.edit().putFloat("puzzleRating", g.rating.toFloat()).putFloat("puzzleDeviation", g.deviation.toFloat())
            .putFloat("puzzleVolatility", g.volatility.toFloat()).apply()
    }

    // ---------------------------------------------------------------- choosing and showing a puzzle

    /** Picks a puzzle of the chosen theme near the wanted rating that was not played yet. */
    fun pick(random: Random = Random.Default): Int {
        val target = rating.rating.toInt() + difficulty.offset
        for (width in intArrayOf(100, 200, 400, 800, 4000)) {
            for (allowPlayed in booleanArrayOf(false, true)) {
                val found = ArrayList<Int>()
                for (i in 0 until count) {
                    if (!hasTheme(i, theme) || (!allowPlayed && played[i])) continue
                    if (kotlin.math.abs(ratings[i] - target) <= width) found.add(i)
                }
                if (found.isNotEmpty()) return found[random.nextInt(found.size)]
            }
        }
        return if (count > 0) random.nextInt(count) else -1
    }

    fun next() {
        val i = pick()
        if (i >= 0) open(i, rated = !played[i])
    }

    /** Opens puzzle [i]; [rated] = false for a puzzle played again from the session list. */
    fun open(i: Int, rated: Boolean = false) {
        val d = db ?: return
        job?.cancel()
        val t = try { PgnReader.read(d.gamePgn(i)) } catch (e: Exception) { error = e.message; return }
        index = i
        tree = t
        solution = t.mainLine()
        this.rated = rated
        failed = false
        hintUsed = false
        wrongMoves = 0
        startedAt = System.currentTimeMillis()
        done = false
        ratingDiff = 0
        hintSquare = -1
        promotion = null
        // The side to move in the FEN is the opponent; the user plays the other colour.
        userWhite = !t.startPosition.whiteMove
        flipped = !userWhite
        node = t.root
        position = t.positionAt(t.root)
        select(-1)
        slide = null
        feedback = Feedback.YourTurn
        // As in the Lichess app: the opponent's move follows after a short moment.
        job = scope.launch {
            delay(OPPONENT_DELAY)
            solution.firstOrNull()?.let { advance(it) }
        }
    }

    private fun advance(n: Node) {
        val m = n.move
        node = n
        position = tree.positionAt(n)
        slide = if (m != null) Slide(m.to, m.from, ++slideSerial) else null
    }

    // ---------------------------------------------------------------- moves of the user

    private val userToMove: Boolean get() = !done && node.mainChild != null && position.whiteMove == userWhite && feedback != Feedback.Loading

    fun onSquare(sq: Int) {
        if (done) { select(-1); return }
        if (!userToMove) return
        val piece = position.getPiece(sq)
        val own = piece != Piece.EMPTY && Piece.isWhite(piece) == position.whiteMove
        if (selected < 0) { if (own) select(sq); return }
        if (sq == selected) { select(-1); return }
        if (!tryMove(selected, sq)) select(if (own) sq else -1)
    }

    fun onDragStart(sq: Int) {
        val piece = position.getPiece(sq)
        if (userToMove && piece != Piece.EMPTY && Piece.isWhite(piece) == position.whiteMove) select(sq) else select(-1)
    }

    fun onDrop(from: Int, to: Int) {
        if (to == from) return
        if (to < 0 || !tryMove(from, to, animate = false)) select(-1)
    }

    private fun select(sq: Int) {
        selected = sq
        targets = if (sq < 0) emptySet() else MoveGen.instance.legalMoves(Position(position)).filter { it.from == sq }.map { it.to }.toSet()
    }

    private fun tryMove(from: Int, to: Int, animate: Boolean = true): Boolean {
        val candidates = MoveGen.instance.legalMoves(Position(position)).filter { it.from == from && it.to == to }
        if (candidates.isEmpty()) return false
        select(-1)
        if (candidates.size > 1) promotion = candidates else userMove(candidates[0], animate)
        return true
    }

    fun choosePromotion(move: Move?) {
        promotion = null
        if (move != null) userMove(move, animate = true)
    }

    private fun userMove(move: Move, animate: Boolean) {
        hintSquare = -1
        val expected = node.mainChild ?: return
        val after = Position(position).also { it.makeMove(move, org.petero.droidfish.gamelogic.UndoInfo()) }
        val mate = MoveGen.instance.legalMoves(Position(after)).isEmpty() && MoveGen.inCheck(after)
        when {
            expected.move == move -> {
                advance(expected)
                if (!animate) slide = null
                if (expected.mainChild == null) finish() else {
                    feedback = Feedback.BestMove
                    job = scope.launch {
                        delay(OPPONENT_DELAY)
                        expected.mainChild?.let { advance(it) }
                        if (node.mainChild == null) finish()
                    }
                }
            }
            mate -> {
                // Lichess accepts every mate, also one that is not in the solution.
                val n = node.children.firstOrNull { it.move == move } ?: node.addChild(move, io.github.patrickric.scidpocket.chess.San.of(position, move))
                advance(n)
                if (!animate) slide = null
                finish()
            }
            else -> {
                // Show the wrong move for a moment, then take it back (as Lichess does).
                fail()
                wrongMoves++
                feedback = Feedback.NotTheMove
                val back = node
                position = after
                slide = if (animate) Slide(move.to, move.from, ++slideSerial) else null
                job = scope.launch {
                    delay(WRONG_DELAY)
                    node = back
                    position = tree.positionAt(back)
                    slide = Slide(move.from, move.to, ++slideSerial)
                }
            }
        }
    }

    private fun fail() { failed = true }

    private fun finish() {
        done = true
        feedback = if (failed) Feedback.Complete else Feedback.Success
        record(won = !failed)
        if (jumpNext && !failed) job = scope.launch { delay(OPPONENT_DELAY * 2); next() }
    }

    private fun record(won: Boolean) {
        if (index < 0) return
        // the history keeps every puzzle played to the end, also one played again
        val entry = HistoryEntry(index, theme, puzzleRating, System.currentTimeMillis() - startedAt, System.currentTimeMillis(), wrongMoves + 1, won)
        history = (listOf(entry) + history).take(HISTORY_SIZE)
        writeHistory()
        if (session.none { it.index == index }) session = (session + SessionItem(index, won)).takeLast(SESSION_SIZE)
        if (!rated) return
        rated = false
        played.set(index)
        writePlayed()
        if (hintUsed) return
        val old = rating
        val new = Glicko2.update(old, listOf(Glicko2.Result(puzzleRating.toDouble(), PUZZLE_DEVIATION, if (won) 1.0 else 0.0)))
        saveRating(new)
        ratingDiff = Math.round(new.rating).toInt() - Math.round(old.rating).toInt()
    }

    // ---------------------------------------------------------------- help

    /** Marks the piece that moves next. The puzzle is then not rated (as in the Lichess app). */
    fun hint() {
        if (!userToMove) return
        val m = node.mainChild?.move ?: return
        hintUsed = true
        hintSquare = m.from
    }

    /** Plays the rest of the solution move by move. */
    fun showSolution() {
        if (done) return
        fail()
        job?.cancel()
        hintSquare = -1
        select(-1)
        job = scope.launch {
            // a wrong move may still be on the board
            position = tree.positionAt(node)
            while (true) {
                val n = node.mainChild ?: break
                delay(SOLUTION_DELAY)
                advance(n)
            }
            finish()
        }
    }

    /** After the puzzle: step through it. */
    fun stepBack() {
        if (!done) return
        val m = node.move ?: return
        val p = node.parent ?: return
        node = p
        position = tree.positionAt(p)
        slide = Slide(m.from, m.to, ++slideSerial)
    }
    fun stepForward() { if (done) node.mainChild?.let { advance(it) } }
    val canStepBack: Boolean get() = done && node.parent != null
    val canStepForward: Boolean get() = done && node.mainChild != null

    /** PGN of the puzzle and the ply shown now, for the analysis board. */
    fun analysisData(): Pair<String, Int>? {
        val d = db ?: return null
        if (index < 0) return null
        return d.gamePgn(index) to node.ply
    }

    fun close() {
        job?.cancel()
        db?.close()
        db = null
    }

    companion object {
        private const val TAG = "ScidPocket"
        private const val PAGE = 2000
        const val PUZZLE_DEVIATION = 80.0
        const val OPPONENT_DELAY = 500L
        const val WRONG_DELAY = 700L
        const val SOLUTION_DELAY = 800L
        const val SESSION_SIZE = 40
        const val HISTORY_SIZE = 5000
    }
}
