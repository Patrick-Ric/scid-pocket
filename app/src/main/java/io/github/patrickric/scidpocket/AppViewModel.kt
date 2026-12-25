package io.github.patrickric.scidpocket

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.patrickric.scidpocket.chess.GameTree
import io.github.patrickric.scidpocket.chess.CommentData
import io.github.patrickric.scidpocket.chess.Node
import io.github.patrickric.scidpocket.chess.PgnReader
import io.github.patrickric.scidpocket.chess.PgnWriter
import io.github.patrickric.scidpocket.chess.San
import io.github.patrickric.scidpocket.scidcore.GameHeader
import io.github.patrickric.scidpocket.scidcore.ScidDatabase
import io.github.patrickric.scidpocket.scidcore.TreeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import java.io.File

enum class Tab { Board, Database, Analysis, Puzzles, Bookmarks, Broadcast, Settings, Setup }

/** "Bases" of the tree panel that stand for the Lichess opening explorer (not files). */
const val TREE_MASTERS = "lichess:masters"
const val TREE_GAMES = "lichess:games"

/** The panels below the board. The user switches by swiping or with the panel button. */
// Broadcast right below Cloud (Patrick 25.12.)
enum class Panel { Moves, Engine, Tree, Book, Cloud, Broadcast, Tablebase, Games, Graph, Pgn }

enum class FileKind { Dir, Database, Pgn }

/** Tool of the board editor: move pieces (hand), put a piece, remove pieces. */
enum class SetupTool { Hand, Put, Remove }

/** State of the board editor; [position] is changed in place, [AppViewModel.setupVersion] counts the changes. */
class SetupState(var position: org.petero.droidfish.gamelogic.Position, var tool: SetupTool = SetupTool.Put, var piece: Int = org.petero.droidfish.gamelogic.Piece.WPAWN, var flipped: Boolean = false)

/** Design of the app: as the system, always light or always dark. */
enum class ThemeMode { System, Light, Dark }

/** What the graph panel shows (Patrick 16.11.): score, time per move, or both together. */
enum class GraphView { Score, Time, TimeScore }

/** Areas with their own font size (Patrick 16.11.), default size in sp. */
enum class FontArea(val key: String, val default: Float) { Moves("fontMoves", 16f), Pgn("fontPgn", 12f), Engine("fontEngine", 14f) }

/** Functions for the two quick buttons in the engine line (Patrick, 15.11.); long press assigns them. */
enum class QuickAction { Arrows, ArrowLabels, ArrowColors, Autoplay, Flip, Figurines, QuickMoves, Annotate, Play, Bookmark, EngineLock, Threat }

/** One line of the file browser. */
class FileEntry(val file: File, val kind: FileKind, val complete: Boolean)

/** Text for the user. Either a string resource with arguments or (for core errors) plain text. */
class UiMessage(val resId: Int, vararg val args: Any)

private val FIGURINES = mapOf('K' to '♔', 'Q' to '♕', 'R' to '♖', 'B' to '♗', 'N' to '♘')

/** A piece that slides to its square: it stands on [square] now and came from [from]. */
class Slide(val square: Int, val from: Int, val serial: Int)

/** A remembered place: a game of a database. */
data class Bookmark(val path: String, val game: Int, val ply: Int, val label: String)

/** Questions to the user that the screen shows as dialogs. */
sealed class Dialog {
    /** The game has changes that are not saved; [action] runs if the user discards them. */
    class Discard(val action: () -> Unit) : Dialog()
    /** Open the database for writing? Asked once per database. [action] runs afterwards. */
    class MakeWritable(val action: () -> Unit) : Dialog()
    /** Choose the piece for a pawn promotion; [moves] are the possible moves. */
    class Promotion(val moves: List<Move>, val animate: Boolean) : Dialog()
    /** Edit the header data; [thenSaveAsNew] = save as a new game afterwards. */
    class Headers(val thenSaveAsNew: Boolean) : Dialog()
    object NewDatabase : Dialog()
    object GoToGame : Dialog()
    object GoToMove : Dialog()
    class ImportPgn(val file: File) : Dialog()
    /** Start a game against the engine from the current position. */
    object Play : Dialog()
    object Syzygy : Dialog()
    /** Analyse and annotate the whole game. */
    object Annotate : Dialog()
    object EngineOptions : Dialog()
    /** Play the game automatically: seconds per move. */
    object Replay : Dialog()
    /** Comment, assessment and variation commands for one move (long press in the move list). */
    class EditMove(val node: Node) : Dialog()
    /** DroidFish "Edit game" menu for a move (long press in the PGN panel). */
    class MoveMenu(val node: Node) : Dialog()
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("scidpocket", Context.MODE_PRIVATE)

    var tab by mutableStateOf(Tab.Board)

    /** The panel shown below the board. */
    // stored by name: a new panel must not change the panel the user had chosen
    var panel by mutableStateOf(Panel.entries.firstOrNull { it.name == prefs.getString("panelName", null) } ?: Panel.Moves)
        private set

    fun showPanel(p: Panel) {
        // choosing the engine panel starts the analysis at once (Patrick 16.11.)
        if (p == Panel.Engine && panel != Panel.Engine && !engine.analysing && engine.play == null && !engine.annotating) engine.toggleAnalysis()
        panel = p
        prefs.edit().putString("panelName", p.name).apply()
        updateTree()
        updateBook()
    }

    // the quick buttons next to the step buttons (long press: choose the function)
    var quick1 by mutableStateOf(QuickAction.entries.firstOrNull { it.name == prefs.getString("navQuick1", null) } ?: QuickAction.Flip)
        private set
    var quick2 by mutableStateOf(QuickAction.entries.firstOrNull { it.name == prefs.getString("navQuick2", null) } ?: QuickAction.Autoplay)
        private set

    fun setQuick(slot: Int, a: QuickAction) {
        if (slot == 1) quick1 = a else quick2 = a
        prefs.edit().putString("navQuick$slot", a.name).apply()
    }

    fun runQuick(a: QuickAction) {
        when (a) {
            QuickAction.Arrows -> engine.toggleArrows()
            QuickAction.ArrowLabels -> engine.cycleArrowLabel()
            QuickAction.ArrowColors -> engine.changeArrowMode(when (engine.arrowMode) { ArrowMode.Relative -> ArrowMode.Absolute; ArrowMode.Absolute -> ArrowMode.Mono; else -> ArrowMode.Relative })
            QuickAction.Autoplay -> if (autoplay || node.mainChild != null) toggleAutoplay()
            QuickAction.Flip -> flipped = !flipped
            QuickAction.Figurines -> toggleFigurines()
            QuickAction.QuickMoves -> toggleQuickMoves()
            QuickAction.Annotate -> if (game.root.children.isNotEmpty()) dialog = Dialog.Annotate
            QuickAction.Play -> dialog = Dialog.Play
            QuickAction.Bookmark -> toggleBookmark()
            QuickAction.EngineLock -> engine.toggleLock()
            QuickAction.Threat -> engine.toggleThreat()
        }
    }

    /** Opening books (Polyglot) of the panel "Book" and for the engine when it plays. */
    val books = OpeningBooks(app, prefs, viewModelScope).also { b ->
        // Rodent's books for its personality (the same stored value as in the settings)
        b.rodent = {
            try { RodentBooks.of(rodentHome(), prefs.getString("uci.rodent.Personality", null) ?: "---") }
            catch (e: Exception) { null }
        }
        b.rodentFor = { p -> try { RodentBooks.of(rodentHome(), p) } catch (e: Exception) { null } }
        b.rodentPersonalities = {
            try {
                File(rodentHome(), "personalities").listFiles { f -> f.name.endsWith(".txt") && f.name != "default.txt" }
                    ?.map { it.name.removeSuffix(".txt").replaceFirstChar { c -> c.uppercase() } }?.sorted() ?: emptyList()
            } catch (e: Exception) { emptyList() }
        }
    }

    fun updateBook() {
        if (tab != Tab.Board) return
        if (panel == Panel.Book) books.update(position)
        // not while playing against the engine: the cloud would tell the best moves (Patrick 16.11.)
        if (panel == Panel.Cloud && engine.play == null) { if (cloudExplorer != null) updateCloudExplorer() else cloud.refresh(position) }
        // the tables are also needed for the hints on the board, so not only for the panel
        tablebase.refresh(position, engine.syzygyPath)
    }

    /** Syzygy tablebases: win/draw/loss per move (panel "Endgame" and hints on the board). */
    val tablebase = TablebaseFeatures(prefs, viewModelScope)

    /** For the board: results of the moves of the picked-up piece, by target square (best per square). */
    val tbTargets: Map<Int, TbResult>
        get() {
            val sel = selectedSquare
            val info = tablebase.info
            if (sel < 0 || !tablebase.boardHints || info == null || info.status != TbInfo.Status.Ok) return emptyMap()
            if (engine.play != null) return emptyMap()          // no help while playing against the engine
            if (info.fen != TextIO.toFEN(position)) return emptyMap()
            // moves are sorted best first: the first per square wins (a promotion to a queen, say)
            val map = LinkedHashMap<Int, TbResult>()
            for (m in info.moves) if (m.move.from == sel) map.putIfAbsent(m.move.to, m.result)
            return map
        }

    /** Cloud evaluations (chessdb.cn, Lichess) of the panel "Cloud". */
    val cloud = CloudFeatures(app, prefs, viewModelScope)

    /** Masters or Games in the cloud panel, or null for the evaluations (Chessdb.cn / Lichess). */
    var cloudExplorer: ExplorerSource? by mutableStateOf(ExplorerSource.entries.firstOrNull { it.name == prefs.getString("cloudExplorer", null) })
        private set
    var cloudExpTree: TreeResult? by mutableStateOf(null)
        private set
    var cloudExpGames: List<MastersGame> by mutableStateOf(emptyList())
        private set
    var cloudExpProblem: ExplorerProblem? by mutableStateOf(null)
        private set
    var cloudExpBusy by mutableStateOf(false)
        private set

    fun selectBook(book: String) { books.select(book); updateBook() }

    /** Set by the activity: opens the system's file picker for a Polyglot book. */
    var pickBook: (() -> Unit)? = null

    fun importBook(uri: android.net.Uri) {
        viewModelScope.launch {
            val ok = try { books.import(uri) } catch (e: Exception) { false }
            message = UiMessage(if (ok) R.string.book_imported else R.string.book_not_polyglot)
            if (ok) updateBook()
        }
    }

    /** Opens the system's file picker for Syzygy files (several at once), set by the activity. */
    var pickSyzygy: (() -> Unit)? = null

    /** Syzygy files being copied (the dialog shows it). */
    var syzygyImporting by mutableStateOf(false)
        private set

    /**
     * Loads Syzygy files chosen by the user (Patrick 21.11.: "own tablebases as DroidFish offers"): they are
     * copied into the folder in use when the app may write there, else into the app's own folder, which
     * then becomes the Syzygy folder. Files that are not .rtbw/.rtbz are left out.
     */
    fun importSyzygy(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        val current = engine.syzygyPath.takeIf { it.isNotEmpty() && it != "-" }?.let { File(it) }
        val target = current?.takeIf { it.isDirectory && it.canWrite() } ?: File(app.getExternalFilesDir(null) ?: app.filesDir, "syzygy")
        syzygyImporting = true
        viewModelScope.launch {
            var copied = 0
            var skipped = 0
            try {
                withContext(Dispatchers.IO) {
                    target.mkdirs()
                    for (uri in uris) {
                        var name = ""
                        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) name = c.getString(0) ?: ""
                        }
                        if (!name.endsWith(".rtbw") && !name.endsWith(".rtbz")) { skipped++; continue }
                        // the name comes from the other app: no folders in it (review 25.12.2026, F8)
                        name = name.replace('/', '_').replace('\\', '_').let { if (it.startsWith(".")) "_$it" else it }
                        val file = File(target, name)
                        val tmp = File(target, "$name.tmp")
                        app.contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } } ?: run { skipped++; null } ?: continue
                        if (!tmp.renameTo(file)) { tmp.delete(); skipped++; continue }
                        copied++
                    }
                }
                if (copied > 0) engine.changeSyzygyPath(target.path)
                message = UiMessage(R.string.syzygy_imported, copied, target.path, skipped)
            } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString())
            } finally {
                syzygyImporting = false
            }
        }
    }

    /** Analysis, play against the engine, annotation. */
    /** The puzzle trainer (built when the puzzle area is opened the first time). */
    val puzzles by lazy {
        io.github.patrickric.scidpocket.puzzle.PuzzleTrainer(app, viewModelScope, System.getProperty("scidpocket.puzzles")?.let { File(it) })
    }
    private var puzzlesUsed = false

    fun openPuzzles() {
        puzzlesUsed = true
        puzzles.start()
    }

    // ---- bases that come with the app (assets/bases, tools/make-wcc.sh)

    /** Base names (without .si4) in the assets. */
    val bundledBases: List<String> = try {
        app.assets.list("bases")?.filter { it.endsWith(".si4") }?.map { it.removeSuffix(".si4") }?.sortedBy { if (it == "WorldChampionships") "" else it } ?: emptyList()
    } catch (e: Exception) { emptyList() }

    /**
     * Copies a base that comes with the app into the app's folder and returns its index file. It is copied
     * again when the app brings a different version (other file sizes), but never once it was opened for
     * writing: the user may have saved games into it (review 25.12.2026, F7: they were overwritten).
     */
    private suspend fun bundledBase(name: String): File {
        val dir = File(getApplication<Application>().filesDir, "bases").apply { mkdirs() }
        val index = File(dir, "$name.si4")
        if (index.exists() && (index.path in writableBases() || index.path in touchedBundledBases())) return index
        withContext(Dispatchers.IO) {
            val exts = listOf(".si4", ".sg4", ".sn4")
            val assets = getApplication<Application>().assets
            val stale = exts.filter { ext -> File(dir, name + ext).length() != assets.open("bases/$name$ext").use { it.available().toLong() } }
            if (stale.isEmpty()) return@withContext
            // all three new files first, then the renames: an end in between leaves no mixed base
            for (ext in stale) assets.open("bases/$name$ext").use { inp -> File(dir, "$name$ext.tmp").outputStream().use { inp.copyTo(it) } }
            for (ext in stale) File(dir, "$name$ext.tmp").renameTo(File(dir, name + ext))
        }
        return index
    }

    /** Bases that come with the app and were opened for writing once (they are kept as the user changed them). */
    private fun touchedBundledBases(): Set<String> = prefs.getStringSet("bundledWritten", emptySet())!!

    /** Opens a base that comes with the app; it is copied to the app's folder the first time. */
    fun openBundledBase(name: String) {
        viewModelScope.launch {
            try {
                openDatabase(bundledBase(name))
            } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString())
            }
        }
    }

    /** A base that comes with the app as the tree's base (Patrick 23.11.: "open a base as tree"). */
    fun openBundledAsTree(name: String) {
        viewModelScope.launch {
            try {
                openAsTree(bundledBase(name).path)
            } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString())
            }
        }
    }

    /**
     * Opens a base only as the tree's base, as Scid vs PC's "Open base as tree" (Patrick 23.11.): the
     * game on the board and the open base stay as they are; the board with the tree panel is shown.
     */
    fun openAsTree(path: String) {
        setTreeBase(path)
        tab = Tab.Board
        showPanel(Panel.Tree)
    }

    /** The board shows a puzzle for analysis: one tap leads back to the puzzles (Patrick 15.11.). */
    var analysingPuzzle by mutableStateOf(false)

    /** Shows the current puzzle on the main board, at the position the trainer shows, for analysis. */
    fun analysePuzzle() {
        val (pgn, _) = puzzles.analysisData() ?: return
        val tree = try { PgnReader.read(pgn) } catch (e: Exception) { return }
        // Always from the start of the puzzle (Patrick 16.11.): the position after the opponent's
        // move, where the user has to find the solution; the engine runs at once.
        val ply = if (tree.root.mainChild != null) 1 else 0
        // No question "discard changes?" in the training (Patrick 23.11.: unnecessary): a changed game on
        // the board is kept aside and comes back with "back to the training".
        val keep = if (modified && !analysingPuzzle) BoardStash(game, gameIndex, node, flipped) else puzzleStash
        show(tree, -1, ply)
        puzzleStash = keep
        flipped = puzzles.flipped
        analysingPuzzle = true
        tab = Tab.Board
        // the engine starts at once with two lines (Patrick 16.11.); the user's number comes back afterwards
        if (linesBeforePuzzle < 0) linesBeforePuzzle = engine.multiPv
        engine.changeMultiPv(2)
        showPanel(Panel.Engine)
        if (!engine.analysing) engine.toggleAnalysis()
    }

    /** The game that was on the board before a puzzle was analysed (it had unsaved changes). */
    private class BoardStash(val game: GameTree, val index: Int, val node: Node, val flipped: Boolean)
    private var puzzleStash: BoardStash? = null

    private var linesBeforePuzzle = -1

    /** From the analysis board straight to the next puzzle. */
    fun nextPuzzle() {
        backToPuzzles()
        puzzles.next()
    }

    fun backToPuzzles() {
        analysingPuzzle = false
        if (engine.analysing) engine.toggleAnalysis()
        if (linesBeforePuzzle > 0) engine.changeMultiPv(linesBeforePuzzle)
        linesBeforePuzzle = -1
        // the changed game from before comes back onto the board, still marked as changed
        puzzleStash?.let { b ->
            show(b.game, b.index)
            modified = true
            flipped = b.flipped
            goTo(b.node, animate = false)
        }
        puzzleStash = null
        tab = Tab.Puzzles
    }

    val engine = EngineFeatures(
        this, prefs, viewModelScope,
        enginePath = { k ->
            System.getProperty("scidpocket.${if (k == EngineKind.Stockfish) "engine" else k.id}")
                ?: (app.applicationInfo.nativeLibraryDir + "/" + k.lib)
        },
        engineEnv = { k -> if (k == EngineKind.Rodent) mapOf("RODENT4HOME" to rodentHome().path + "/") else emptyMap() },
    )

    /**
     * Folder with the personalities of Rodent IV (the engine reads them as files): unpacked from the
     * assets once for each version of the app (System property in the tests on the PC).
     */
    private fun rodentHome(): File {
        System.getProperty("scidpocket.rodentHome")?.let { return File(it) }
        val app = getApplication<Application>()
        val dir = File(app.filesDir, "rodent")
        val stamp = File(dir, "version")
        val version = BuildConfig.VERSION_CODE.toString() + "/" + app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
        if (stamp.isFile && stamp.readText() == version) return dir
        // personalities and books (books/players/ph-tal2.bin …, 0.7 MB, shortened by tools/build-engines.sh)
        fun copy(asset: String, to: File) {
            val children = app.assets.list(asset).orEmpty()
            if (children.isEmpty()) { app.assets.open(asset).use { inp -> to.outputStream().use { inp.copyTo(it) } }; return }
            to.mkdirs()
            for (c in children) copy("$asset/$c", File(to, c))
        }
        for (sub in listOf("personalities", "books")) {
            File(dir, sub).deleteRecursively()
            copy("rodent/$sub", File(dir, sub))
        }
        stamp.writeText(version)
        return dir
    }
    var dialog: Dialog? by mutableStateOf(null)

    // ------------------------------------------------------------------ current game

    var game by mutableStateOf(GameTree())
        private set
    var node: Node by mutableStateOf(game.root)
        private set
    var position: Position by mutableStateOf(game.positionAt(game.root))
        private set

    /** Counts changes of the tree (moves added), so that the move list is drawn again. */
    var treeVersion by mutableIntStateOf(0)
        private set

    /** True if the game was changed since it was loaded or saved. */
    /**
     * True if the game was changed since it was loaded or saved. Every change counts in [changeCount], so that
     * a save can tell whether the game was changed again while it ran (review 25.12.2026, F1).
     */
    var modified: Boolean
        get() = modifiedState
        private set(v) {
            if (v) changeCount++
            modifiedState = v
        }
    private var modifiedState by mutableStateOf(false)
    private var changeCount = 0
    var flipped by mutableStateOf(false)
    var selectedSquare by mutableIntStateOf(-1)
        private set

    /** Squares the selected piece can move to (shown as dots on the board). */
    var targets: Set<Int> by mutableStateOf(emptySet())
        private set

    /** Square of the king that is in check in the current position, or -1. */
    var checkSquare by mutableIntStateOf(-1)
        private set
    var slide: Slide? by mutableStateOf(null)
        private set
    private var slideSerial = 0

    /** Variations that are folded in the move list (their first nodes). */
    var collapsed: Set<Node> by mutableStateOf(emptySet())
        private set

    /** Show ♘f3 instead of Nf3 in the move list. */
    var figurines by mutableStateOf(prefs.getBoolean("figurines", false))
        private set

    /**
     * Quick move entry as in DroidFish: a tap plays the move at once if it is the only legal move
     * of the tapped piece, or the only legal move to the tapped square.
     */
    var quickMoves by mutableStateOf(prefs.getBoolean("quickMoves", false))
        private set

    fun toggleQuickMoves() {
        quickMoves = !quickMoves
        prefs.edit().putBoolean("quickMoves", quickMoves).apply()
    }

    /**
     * DroidFish "Discard variations": a move played on the board removes the other moves at that
     * place, so the game stays one line. Off by default.
     */
    var discardVariations by mutableStateOf(prefs.getBoolean("discardVariations", false))
        private set

    fun toggleDiscardVariations() {
        discardVariations = !discardVariations
        prefs.edit().putBoolean("discardVariations", discardVariations).apply()
    }

    /** View of the graph panel; remembered. */
    var graphView by mutableStateOf(GraphView.entries.firstOrNull { it.name == prefs.getString("graphView", null) } ?: GraphView.Score)
        private set

    fun changeGraphView(v: GraphView) {
        graphView = v
        prefs.edit().putString("graphView", v.name).apply()
    }

    /** Accuracy and average centipawn loss per side in the graph, as Lichess shows them (Patrick 21.11.). */
    var graphStats by mutableStateOf(prefs.getBoolean("graphStats", false))
        private set

    fun toggleGraphStats() {
        graphStats = !graphStats
        prefs.edit().putBoolean("graphStats", graphStats).apply()
    }

    /** Language of the app: "" = as the system, else "de" or "en". Takes effect when the screen is built again. */
    var language by mutableStateOf(prefs.getString("language", "")!!)
        private set

    fun changeLanguage(code: String) {
        language = code
        prefs.edit().putString("language", code).commit()
    }

    /**
     * Piece letters of the language of the app (Scid vs PC "translate pieces"; Patrick 20.11.: "in Germany
     * S for Springer"); empty for English and languages without own letters.
     */
    val pieceLetters: Map<Char, Char>
        get() = io.github.patrickric.scidpocket.chess.PieceLetters.of(language.ifEmpty { java.util.Locale.getDefault().language })

    /** Moves as shown on the screen: ♘f3 with figurines, else with the letters of the language ("Sf3"). */
    fun showSan(text: String): String =
        if (figurines) buildString(text.length) { for (c in text) append(FIGURINES[c] ?: c) }
        else io.github.patrickric.scidpocket.chess.PieceLetters.apply(text, pieceLetters)

    fun toggleFigurines() {
        figurines = !figurines
        prefs.edit().putBoolean("figurines", figurines).apply()
    }

    private fun select(sq: Int) {
        selectedSquare = sq
        targets = if (sq < 0) emptySet()
        else MoveGen.instance.legalMoves(Position(position)).filter { it.from == sq }.map { it.to }.toSet()
    }

    /** Number of the loaded game in the open database, or -1. */
    var gameIndex by mutableIntStateOf(-1)
        private set

    private fun show(newGame: GameTree, index: Int, ply: Int = 0) {
        puzzleStash = null
        broadcast.stopFollowing()
        analysingPuzzle = false
        stopAutoplay()
        if (engine.play != null) engine.stopPlay()
        engine.cancelAnnotate()
        game = newGame
        gameIndex = index
        modified = false
        collapsed = emptySet()
        treeVersion++
        var n = newGame.root
        repeat(ply) { n = n.mainChild ?: return@repeat }
        goTo(n)
    }

    // ---- Lichess Broadcast

    /** Lichess Broadcast: tournaments, rounds, games, a game followed live. */
    val broadcast = BroadcastFeatures(this, viewModelScope)

    /** A broadcast game onto the board (at its last move, as the Lichess app); [then] starts following it. */
    fun showBroadcastGame(tree: GameTree, then: () -> Unit) = guarded {
        show(tree, -1)
        goEnd()
        tab = Tab.Board
        then()
    }

    /**
     * New state of the followed broadcast game. Who stands at the last move goes with the game;
     * who looks at an earlier move stays there. Own moves or comments (changed game) stop the updates.
     */
    fun updateBroadcastGame(tree: GameTree) {
        if (modified || autoplay || engine.play != null) return
        if (PgnWriter.write(tree, 0) == PgnWriter.write(game, 0)) return
        val atEnd = node.mainChild == null && node.isMainLine
        val path = game.pathTo(node).map { it.san }
        val old = node
        game = tree
        treeVersion++
        collapsed = emptySet()
        var n = tree.root
        if (atEnd) while (true) n = n.mainChild ?: break
        else for (san in path) n = n.children.firstOrNull { it.san == san } ?: break
        // one new move while following: let it slide like a normal step forward
        val oneMore = atEnd && game.pathTo(n).map { it.san }.dropLast(1) == path
        goTo(n, animate = false)
        val m = n.move
        if (oneMore && m != null && m.from != m.to && old !== n) slide = Slide(m.to, m.from, ++slideSerial)
    }

    /** Adds the games of a PGN file to the open database (Scid vs PC: import into the current base). */
    fun appendPgnToOpen(pgn: File) {
        if (db == null) { message = UiMessage(R.string.save_needs_database); tab = Tab.Database; return }
        withWritable {
            val d = db ?: return@withWritable
            busy = true
            viewModelScope.launch {
                try {
                    val before = d.gameCount
                    val result = withContext(Dispatchers.IO) { d.importPgn(pgn.path) }
                    if (db !== d) return@launch
                    gameCount = d.gameCount
                    pages.clear()
                    this@AppViewModel.tree = null
                    updateTree()
                    val added = d.gameCount - before
                    message = if (result.warnings.isEmpty()) UiMessage(R.string.import_done, added, dbName ?: "")
                    else UiMessage(R.string.import_done_warnings, added, dbName ?: "", result.warnings.lines().size)
                } catch (e: Exception) {
                    Log.w(TAG, "appendPgn", e)
                    message = UiMessage(R.string.error_import, e.message ?: e.toString())
                } finally {
                    busy = false
                }
            }
        }
    }

    /** Runs [action] at once, or after the user agreed to lose the changes of the current game. */
    fun guarded(action: () -> Unit) {
        // on a puzzle of the training only the game kept aside counts, not moves tried on the puzzle
        val changed = if (analysingPuzzle) puzzleStash != null else modified
        if (changed) dialog = Dialog.Discard(action) else action()
    }

    fun newGame() = guarded { show(GameTree(), -1) }

    fun goTo(n: Node, animate: Boolean = true) {
        if (preview != null) stopPreview()
        val old = node
        node = n
        val pos = game.positionAt(n)
        position = pos
        checkSquare = if (MoveGen.inCheck(pos)) pos.getKingSq(pos.whiteMove) else -1
        select(-1)
        // One move forward or back: the piece slides. Any other jump: no animation.
        val m = n.move
        val om = old.move
        // a click for one move forward (Patrick 16.11.: sound as in DroidFish)
        if (n.parent === old && m != null && m.from != m.to) playMoveSound(game.positionAt(old), m)
        slide = when {
            !animate -> null
            n.parent === old && m != null && m.from != m.to -> Slide(m.to, m.from, ++slideSerial)
            old.parent === n && om != null && om.from != om.to -> Slide(om.from, om.to, ++slideSerial)
            else -> null
        }
        engine.onPositionChanged()
        updateTree()
        updateBook()
        updateEco()
    }

    /** The tree was changed from outside this class (annotation): mark as changed and draw again. */
    fun treeChanged() {
        modified = true
        treeVersion++
        goTo(node, animate = false)
    }

    // ---- editing moves (comment, assessment, variations), Scid vs PC / Lichess

    /** Sets the free text of the comment after [n] (engine commands like [%eval] stay) and its assessments. */
    fun editMove(n: Node, nags: List<Int>, text: String) {
        val newComment = CommentData.parse(n.commentAfter).copy(text = text.trim()).format()
        if (newComment == n.commentAfter && nags == n.nags) return
        n.commentAfter = newComment
        n.nags.clear()
        n.nags.addAll(nags)
        treeChanged()
    }

    /** Makes the variation of [n] the main continuation at its branch point; [all] = up to the main line. */
    fun promoteVariation(n: Node, all: Boolean) {
        if (if (all) n.makeMainLine() else n.promoteVariation()) treeChanged()
    }

    /** DroidFish "Move variation up/down" (−1 / +1) for the line through [n]. */
    fun moveVariation(n: Node, delta: Int) {
        if (n.moveVariation(delta)) treeChanged()
    }

    /** DroidFish "Add null move": "--" after the current move (not in check, not while playing). */
    fun addNullMove() {
        if (MoveGen.inCheck(position) || engine.play != null) return
        val nm = Move(0, 0, 0)
        val existing = node.children.firstOrNull { it.move == nm }
        val child = existing ?: node.addChild(nm, "--").also { modified = true; treeVersion++ }
        goTo(child, animate = false)
    }

    /** DroidFish "Add opening name": ECO, Opening and Variation tags from the main line (Scid vs PC scid.eco). */
    fun addOpeningName() {
        val t = ecoTable ?: run { loadEco(); message = UiMessage(R.string.eco_loading); return }
        val last = game.mainLine().lastOrNull() ?: game.root
        val e = io.github.patrickric.scidpocket.chess.Eco.lookup(t, game, last)
        if (e == null) { message = UiMessage(R.string.eco_none); return }
        game.headers["ECO"] = e.code.take(3)
        val name = e.name.substringBefore(':').trim()
        val variation = e.name.substringAfter(':', "").trim()
        game.headers["Opening"] = name
        if (variation.isNotEmpty()) game.headers["Variation"] = variation else game.headers.remove("Variation")
        treeChanged()
        message = UiMessage(R.string.eco_added, e.code + " " + e.name)
    }

    fun deleteVariation(n: Node) {
        val start = n.variationStart ?: return
        val at = n.deleteVariation() ?: return
        afterDelete(start, at)
    }

    fun deleteFromHere(n: Node) {
        val at = n.deleteFromHere() ?: return
        afterDelete(n, at)
    }

    /** After [removed] left the tree: if the board stood in the removed part, go to [at]. */
    private fun afterDelete(removed: Node, at: Node) {
        var x: Node? = node
        while (x != null && x !== removed) x = x.parent
        collapsed = collapsed.filter { it.parent != null && it.parent!!.children.contains(it) }.toSet()
        modified = true
        treeVersion++
        goTo(if (x === removed) at else node, animate = false)
    }

    /** Sets the result of the game on the board (end of a game against the engine). */
    fun finishGame(result: String, text: UiMessage) {
        game.headers["Result"] = result
        modified = true
        treeVersion++
        message = text
    }

    /** A move chosen in the engine panel ([userChoice]) or played by the engine as the opponent. */
    fun playMoveFromEngine(move: Move, userChoice: Boolean) = playMove(move, animate = true, byUser = userChoice)

    fun goBack() { stopAutoplay(); node.parent?.let { goTo(it) } }
    fun goForward() { node.mainChild?.let { goTo(it) } }
    fun goStart() { stopAutoplay(); goTo(game.root, animate = false) }
    fun goEnd() {
        stopAutoplay()
        var n = node
        while (true) n = n.mainChild ?: break
        goTo(n, animate = false)
    }

    /** Jumps to White's move number [number] of the main line (or the nearest move there is). */
    fun goToMoveNumber(number: Int) {
        val line = game.mainLine()
        if (line.isEmpty()) return
        val target = line.firstOrNull { game.moveNumber(it) == "$number." }
            ?: line.firstOrNull { game.moveNumber(it) == "$number..." }
            ?: if (number <= game.startPosition.fullMoveCounter) line.first() else line.last()
        goTo(target, animate = false)
    }

    // ---- autoplay

    var autoplay by mutableStateOf(false)
        private set

    /** Seconds per move when the game is played automatically. */
    var autoplaySeconds by mutableStateOf(prefs.getFloat("autoplaySeconds", 1.5f))
        private set

    fun startAutoplay(seconds: Float) {
        changeAutoplaySeconds(seconds)
        if (!autoplay) toggleAutoplay()
    }

    // ---- what the PGN panel shows, font sizes (Patrick 16.11.)

    var pgnStyle by mutableStateOf(
        io.github.patrickric.scidpocket.chess.PgnStyle(
            variations = prefs.getBoolean("pgnVariations", true), comments = prefs.getBoolean("pgnComments", true),
            // first start like DroidFish: moves, variations, comments and !? symbols; no engine
            // values, clock times or arrow commands (Patrick 25.12.)
            evals = prefs.getBoolean("pgnEvals", false), times = prefs.getBoolean("pgnTimes", false),
            marks = prefs.getBoolean("pgnMarks", false), symbols = prefs.getBoolean("pgnSymbols", true),
        )
    )
        private set

    /** Short header of three lines instead of the tags (Scid vs PC: "Short header"). */
    var pgnShortHeader by mutableStateOf(prefs.getBoolean("pgnShortHeader", true))
        private set

    fun changePgnStyle(st: io.github.patrickric.scidpocket.chess.PgnStyle) {
        pgnStyle = st
        prefs.edit().putBoolean("pgnVariations", st.variations).putBoolean("pgnComments", st.comments)
            .putBoolean("pgnEvals", st.evals).putBoolean("pgnTimes", st.times).putBoolean("pgnMarks", st.marks)
            .putBoolean("pgnSymbols", st.symbols).apply()
    }

    fun toggleShortHeader() {
        pgnShortHeader = !pgnShortHeader
        prefs.edit().putBoolean("pgnShortHeader", pgnShortHeader).apply()
    }

    private val fonts = androidx.compose.runtime.mutableStateMapOf<FontArea, Float>().apply {
        for (a in FontArea.entries) put(a, prefs.getFloat(a.key, a.default))
    }

    fun fontSize(a: FontArea): Float = fonts[a] ?: a.default

    /** One step bigger (+1) or smaller (−1), from 8 to 28 sp. */
    fun changeFont(a: FontArea, step: Int) {
        val v = (fontSize(a) + step).coerceIn(8f, 28f)
        fonts[a] = v
        prefs.edit().putFloat(a.key, v).apply()
    }

    /** Time per move for "Analyse game" (Patrick 16.11.: 0.01 to 5 s), remembered for the next time. */
    var annotateSeconds by mutableStateOf(prefs.getFloat("annotateSeconds", 1f))
        private set

    /** Analysis direction and watching (Patrick 16.11., Scid vs PC: forwards or backwards). */
    var annotateForward by mutableStateOf(prefs.getBoolean("annotateForward", false))
        private set
    var annotateWatch by mutableStateOf(prefs.getBoolean("annotateWatch", true))
        private set

    fun changeAnnotateMode(forward: Boolean, watch: Boolean) {
        annotateForward = forward
        annotateWatch = watch
        prefs.edit().putBoolean("annotateForward", forward).putBoolean("annotateWatch", watch).apply()
    }

    /** True if the main line already carries an engine analysis (scores in the comments). */
    val hasAnalysis: Boolean get() = game.headers.containsKey("WhiteAccuracy") || game.mainLine().any { CommentData.parse(it.commentAfter).eval != null }

    fun changeAnnotateSeconds(seconds: Float) {
        annotateSeconds = seconds
        prefs.edit().putFloat("annotateSeconds", seconds).apply()
    }

    /** Time per move for automatic replay (dialog "Play automatically" and the settings: one value). */
    fun changeAutoplaySeconds(seconds: Float) {
        autoplaySeconds = seconds.coerceIn(0.1f, 600f)
        prefs.edit().putFloat("autoplaySeconds", autoplaySeconds).apply()
    }
    private var autoplayJob: Job? = null

    fun toggleAutoplay() {
        if (autoplay) { stopAutoplay(); return }
        if (node.mainChild == null) return
        autoplay = true
        autoplayJob = viewModelScope.launch {
            while (isActive) {
                delay((autoplaySeconds * 1000).toLong())
                val next = node.mainChild ?: break
                goTo(next)
            }
            autoplay = false
        }
    }

    /**
     * Puts the moves [uci] (an engine line) into the game from the current position; moves that are
     * already there are taken, the others become a variation. Returns the nodes of the line.
     */
    private fun insertLine(uci: List<String>, max: Int = 20): List<Node> {
        val path = ArrayList<Node>()
        var at = node
        val pos = Position(position)
        val ui = org.petero.droidfish.gamelogic.UndoInfo()
        for (u in uci.take(max)) {
            val m = io.github.patrickric.scidpocket.chess.Lines.legalMove(pos, u) ?: break
            val child = at.children.firstOrNull { it.move == m } ?: at.addChild(Move(m), San.of(pos, m)).also { modified = true }
            pos.makeMove(m, ui)
            path.add(child)
            at = child
        }
        return path
    }

    /**
     * Engine line into the game as a variation (Scid vs PC: "Add variation"); the board stays. The first
     * new move gets the score and depth as a comment: "[%eval 0.35,21] +0.35/21" (Patrick 16.11.).
     */
    fun addEngineLine(line: EngineLine) {
        if (engine.play != null) return
        val known = node.children.toSet()
        val path = insertLine(line.uci)
        if (path.isEmpty()) return
        // the comment goes to the first move of the line (the score is that of the position before it)
        val first = path.first()
        val sc = line.score
        if (sc != null && (first !in known || CommentData.parse(first.commentAfter).eval == null)) {
            val old = CommentData.parse(first.commentAfter)
            val eval = if (sc.mate != 0) io.github.patrickric.scidpocket.chess.Eval(null, sc.mate, line.depth)
                else io.github.patrickric.scidpocket.chess.Eval(sc.pawns, null, line.depth)
            first.commentAfter = old.copy(eval = eval, text = if (old.text.isEmpty()) line.scoreText + "/" + line.depth else old.text).format()
        }
        modified = true
        treeVersion++
        message = UiMessage(R.string.engine_line_added)
    }

    // ---- preview of an engine line (Patrick 16.11.): only shown on the board, the game stays as it is,
    // the engine goes on with the position of the game, at the end the board is back at the start.

    /** [rank]: the engine line shown; [moves]: its moves as written ("5.Re1", "Nd6", ...), [step] of them are on the board. */
    class Preview(val position: Position, val move: Move?, val step: Int, val total: Int, val slide: Slide?, val rank: Int = 0, val moves: List<String> = emptyList(), val score: String = "")

    var preview: Preview? by mutableStateOf(null)
        private set
    private var previewJob: Job? = null

    fun previewLine(uci: List<String>, rank: Int = 0, score: String = "") {
        stopPreview()
        stopAutoplay()
        val pos = Position(position)
        val ui = org.petero.droidfish.gamelogic.UndoInfo()
        val moves = ArrayList<Pair<Move, Position>>()
        for (u in uci.take(EngineFeatures.LINE_MOVES)) {
            val m = io.github.patrickric.scidpocket.chess.Lines.legalMove(pos, u) ?: break
            pos.makeMove(m, ui)
            moves.add(Move(m) to Position(pos))
        }
        if (moves.isEmpty()) return
        // the line as text, one token per move, frozen for the time of the preview (the engine goes on)
        val words = io.github.patrickric.scidpocket.chess.Lines.toSan(Position(position), uci, moves.size).split(' ')
        val step = (autoplaySeconds.coerceIn(0.5f, 1.2f) * 1000).toLong()
        previewJob = viewModelScope.launch {
            preview = Preview(Position(position), null, 0, moves.size, null, rank, words, score)
            delay(300)
            for ((i, mp) in moves.withIndex()) {
                val (m, p) = mp
                playMoveSound(preview?.position ?: Position(position), m)
                preview = Preview(p, m, i + 1, moves.size, Slide(m.to, m.from, ++slideSerial), rank, words, score)
                delay(step)
            }
            delay(step)
            preview = null
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        preview = null
    }

    private fun stopAutoplay() {
        autoplayJob?.cancel()
        autoplayJob = null
        autoplay = false
    }

    // ---- entering moves

    /** Tap on a square: first tap selects a piece, second tap plays the move. */
    fun onSquareTapped(sq: Int) {
        val pos = position
        val piece = pos.getPiece(sq)
        val own = piece != Piece.EMPTY && Piece.isWhite(piece) == pos.whiteMove
        if (selectedSquare < 0) {
            if (quickMoves) {
                val legal = MoveGen.instance.legalMoves(Position(pos))
                val candidates = if (own) legal.filter { it.from == sq } else legal.filter { it.to == sq }
                val distinct = if (own) candidates.map { it.to }.distinct() else candidates.map { it.from }.distinct()
                if (distinct.size == 1) {
                    val m = candidates[0]
                    if (tryMove(m.from, m.to, animate = true)) return
                }
            }
            if (own) select(sq)
            return
        }
        if (sq == selectedSquare) { select(-1); return }
        if (!tryMove(selectedSquare, sq, animate = true)) select(if (own) sq else -1)
    }

    /** The user starts to drag the piece on [sq]. */
    fun onDragStart(sq: Int) {
        val piece = position.getPiece(sq)
        if (piece != Piece.EMPTY && Piece.isWhite(piece) == position.whiteMove) select(sq) else select(-1)
    }

    /** The dragged piece from [from] was dropped on [to] (-1 = outside the board). */
    fun onDrop(from: Int, to: Int) {
        if (to == from) return                      // put back: the piece stays selected, like a tap
        if (to < 0 || !tryMove(from, to, animate = false)) select(-1)
    }

    private fun tryMove(from: Int, to: Int, animate: Boolean): Boolean {
        val candidates = MoveGen.instance.legalMoves(Position(position)).filter { it.from == from && it.to == to }
        if (candidates.isEmpty()) return false
        if (candidates.size > 1) {                  // promotion: the user chooses the piece
            select(-1)
            dialog = Dialog.Promotion(candidates, animate)
        } else {
            playMove(candidates[0], animate)
        }
        return true
    }

    /** [piece] is Piece.WQUEEN and so on, in the colour of the side to move. */
    fun choosePromotion(d: Dialog.Promotion, piece: Int) {
        dialog = null
        d.moves.firstOrNull { it.promoteTo == piece }?.let { playMove(it, d.animate) }
    }

    private fun playMove(move: Move, animate: Boolean, byUser: Boolean = true) {
        stopAutoplay()
        if (byUser && engine.play != null) engine.onUserMoved(position.whiteMove)
        // as in DroidFish (Game.addToGameTree, Patrick 16.11.): "discard variations" keeps only the
        // new move; while playing, the move becomes the main continuation; otherwise a new move is
        // added as the last variation and a known one is simply followed
        var changed = false
        if (discardVariations && node.children.removeAll { it.move != move }) changed = true
        val child = node.children.firstOrNull { it.move == move }
            ?: node.addChild(Move(move), San.of(Position(position), move)).also { changed = true }
        if (engine.play != null && node.children[0] !== child) {
            node.children.remove(child)
            node.children.add(0, child)
            changed = true
        }
        if (changed) { modified = true; treeVersion++ }
        goTo(child, animate)
    }

    // ---- move list

    fun toggleCollapsed(variation: Node) {
        collapsed = if (variation in collapsed) collapsed - variation else collapsed + variation
        // The current move must stay visible: leave a folded variation.
        var n: Node? = node
        while (n != null) {
            if (n in collapsed) { n.parent?.let { goTo(it, animate = false) }; break }
            n = n.parent
        }
    }

    val hasVariations: Boolean
        get() {
            var found = false
            fun walk(n: Node) { if (n.children.size > 1) found = true else n.children.forEach { if (!found) walk(it) } }
            walk(game.root)
            return found
        }

    fun collapseAll(fold: Boolean) {
        if (!fold) { collapsed = emptySet(); return }
        val all = HashSet<Node>()
        val stack = ArrayDeque<Node>()
        stack.add(game.root)
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            for (i in 1 until n.children.size) all.add(n.children[i])
            stack.addAll(n.children)
        }
        collapsed = all
        var n: Node = node
        while (!n.isMainLine) n = n.parent ?: break
        if (n !== node) goTo(n, animate = false)
    }

    // ---- PGN text, header data

    fun currentPgn(wrap: Int = 80): String = PgnWriter.write(game, wrap)

    /** Shows a game given as PGN text (clipboard, shared text). Returns false if there is no game in it. */
    fun loadPgnText(text: String): Boolean {
        val tree = try { PgnReader.read(text) } catch (e: Exception) { return false }
        if (tree.root.children.isEmpty() && tree.headers.isEmpty()) return false
        guarded {
            show(tree, -1)
            tab = Tab.Board
            reportWarnings(tree)
        }
        return true
    }

    private fun reportWarnings(tree: GameTree) {
        if (tree.warnings.isEmpty()) return
        val variant = tree.warnings.firstOrNull { it.startsWith("Variant not supported") }
        message = if (variant != null) UiMessage(R.string.variant_not_supported, tree.header("Variant"))
        else UiMessage(R.string.warnings_in_game, tree.warnings.size)
    }

    fun setHeaders(values: Map<String, String>) {
        var changed = false
        for ((k, v) in values) {
            val value = v.trim()
            if (value.isEmpty()) {
                if (game.headers.remove(k) != null) changed = true
            } else if (game.header(k) != value) {
                game.headers[k] = value
                changed = true
            }
        }
        if (changed) { modified = true; treeVersion++ }
    }

    // ------------------------------------------------------------------ files

    var hasFileAccess by mutableStateOf(false)
        private set
    var dir: File? by mutableStateOf(null)
        private set
    var entries: List<FileEntry> by mutableStateOf(emptyList())
        private set

    val appDir: File get() = getApplication<Application>().getExternalFilesDir(null) ?: getApplication<Application>().filesDir

    /** Called when the app comes to the front: the permission may have changed in the system settings. */
    fun refreshFileAccess() {
        val ctx = getApplication<Application>()
        val now = if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            ctx.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        val changed = now != hasFileAccess
        hasFileAccess = now
        if (dir == null || changed) {
            @Suppress("DEPRECATION")
            browse(if (now) Environment.getExternalStorageDirectory() else appDir)
        }
    }

    fun browse(target: File) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                val files = target.listFiles() ?: emptyArray()
                val dirs = files.filter { it.isDirectory && !it.name.startsWith(".") }
                    .sortedBy { it.name.lowercase() }.map { FileEntry(it, FileKind.Dir, true) }
                val bases = files.filter { it.isFile && it.name.endsWith(".si4", ignoreCase = true) }
                    .sortedBy { it.name.lowercase() }.map {
                        val base = it.path.dropLast(4)
                        FileEntry(it, FileKind.Database, File("$base.sg4").exists() && File("$base.sn4").exists())
                    }
                val pgns = files.filter { it.isFile && it.name.endsWith(".pgn", ignoreCase = true) }
                    .sortedBy { it.name.lowercase() }.map { FileEntry(it, FileKind.Pgn, true) }
                dirs + bases + pgns
            }
            dir = target
            entries = list
        }
    }

    /** True if the browser may go above [d] (not above the root the app can read). */
    fun canGoUp(d: File): Boolean {
        val parent = d.parentFile ?: return false
        return parent.canRead() && parent.listFiles() != null
    }

    // ---- recently opened, bookmarks

    var recent: List<String> by mutableStateOf(prefs.getString("recent", "")!!.split('\n').filter { it.isNotEmpty() })
        private set
    var bookmarks: List<Bookmark> by mutableStateOf(readBookmarks())
        private set

    private fun addRecent(path: String) {
        recent = (listOf(path) + recent.filter { it != path }).take(8)
        prefs.edit().putString("recent", recent.joinToString("\n")).apply()
    }

    fun removeRecent(path: String) {
        recent = recent.filter { it != path }
        prefs.edit().putString("recent", recent.joinToString("\n")).apply()
    }

    private fun readBookmarks(): List<Bookmark> = prefs.getString("bookmarks", "")!!.split('\n').mapNotNull { line ->
        val p = line.split('\t')
        if (p.size < 4) null else Bookmark(p[0], p[1].toIntOrNull() ?: return@mapNotNull null, p[2].toIntOrNull() ?: 0, p[3])
    }

    private fun storeBookmarks(list: List<Bookmark>) {
        bookmarks = list
        prefs.edit().putString("bookmarks", list.joinToString("\n") { "${it.path}\t${it.game}\t${it.ply}\t${it.label.replace('\t', ' ').replace('\n', ' ')}" }).apply()
    }

    val isBookmarked: Boolean get() = dbPath != null && bookmarks.any { it.path == dbPath && it.game == gameIndex }

    /** Sets or removes the bookmark for the loaded game (with the current move). */
    fun toggleBookmark() {
        val path = dbPath ?: return
        if (gameIndex < 0) return
        if (isBookmarked) {
            storeBookmarks(bookmarks.filter { !(it.path == path && it.game == gameIndex) })
            message = UiMessage(R.string.bookmark_removed)
        } else {
            val white = game.header("White").ifEmpty { "?" }
            val black = game.header("Black").ifEmpty { "?" }
            val mainPly = generateSequence(node) { it.parent }.firstOrNull { it.isMainLine }?.ply ?: 0
            storeBookmarks((listOf(Bookmark(path, gameIndex, mainPly, "$white – $black")) + bookmarks).take(50))
            message = UiMessage(R.string.bookmark_set)
        }
    }

    fun removeBookmark(b: Bookmark) = storeBookmarks(bookmarks - b)

    /** The database tab shows the file list (recent databases, bookmarks) although a database is open. */
    var browsingFiles by mutableStateOf(false)

    fun openBookmark(b: Bookmark) = guarded {
        browsingFiles = false
        if (dbPath == b.path && db != null) loadGameNow(b.game, b.ply) else openDatabaseNow(File(b.path), b.game, b.ply)
    }

    // ------------------------------------------------------------------ database

    private var db: ScidDatabase? = null
    var dbName: String? by mutableStateOf(null)
        private set
    var dbPath: String? by mutableStateOf(null)
        private set
    var dbWritable by mutableStateOf(false)
        private set
    var gameCount by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Progress of a running PGN import (0..1), or -1 if none runs. */
    var importProgress by mutableStateOf(-1f)
        private set
    var message: UiMessage? by mutableStateOf(null)

    /** Header pages already loaded: page number -> headers. */
    val pages = mutableStateMapOf<Int, List<GameHeader>>()
    private val pagesLoading = HashSet<Int>()

    /** The game list scrolls to this game when [listJumpSerial] changes. */
    var listJump by mutableIntStateOf(-1)
        private set
    var listJumpSerial by mutableIntStateOf(0)
        private set

    /** Like [guarded], but only a changed game of the open database is in danger (a new game stays on the board). */
    private fun guardedDbGame(action: () -> Unit) {
        val stash = puzzleStash?.takeIf { analysingPuzzle }
        val inDanger = if (stash != null) stash.index >= 0 else modified && gameIndex >= 0
        if (inDanger) dialog = Dialog.Discard(action) else action()
    }

    fun openDatabase(file: File, thenGame: Int = -1) =
        if (thenGame >= 0) guarded { openDatabaseNow(file, thenGame, 0) } else guardedDbGame { openDatabaseNow(file, -1, 0) }

    private fun openDatabaseNow(file: File, thenGame: Int, ply: Int, writable: Boolean = false, then: (() -> Unit)? = null) {
        if (busy) return
        browsingFiles = false
        busy = true
        viewModelScope.launch {
            try {
                // A database the user has once opened for writing is opened that way again.
                val wantWrite = writable || file.path in writableBases()
                val (opened, count) = withContext(Dispatchers.IO) {
                    val current = db
                    if (current != null && File(current.basePath + ".si4").canonicalPath == file.canonicalPath) {
                        // The core must not have the same files open twice.
                        db = null
                        current.close()
                    }
                    val d = try {
                        ScidDatabase.open(file.path, readOnly = !wantWrite)
                    } catch (e: Exception) {
                        if (!wantWrite || writable) throw e
                        ScidDatabase.open(file.path, readOnly = true)      // remembered as writable, but no longer is
                    }
                    d to d.gameCount
                }
                val keepGame = then != null
                closeDatabase(keepGame)
                db = opened
                dbName = file.name.removeSuffix(".si4")
                dbPath = file.path
                dbWritable = !opened.readOnly
                filter = null
                gameCount = count
                addRecent(file.path)
                updateTree()
                if (then != null) then()
                else if (thenGame in 0 until count) loadGameNow(thenGame, ply)
            } catch (e: Exception) {
                Log.w(TAG, "openDatabase ${file.path}", e)
                message = UiMessage(if (writable) R.string.error_open_write else R.string.error_open, e.message ?: e.toString())
                if (db == null) closeDatabase()
            } finally {
                busy = false
            }
        }
    }

    fun closeDatabase() = guardedDbGame { closeDatabase(false) }

    private fun closeDatabase(keepGame: Boolean) {
        val old = db
        db = null
        dbName = null
        dbPath = null
        dbWritable = false
        gameCount = 0
        filter = null
        pages.clear()
        pagesLoading.clear()
        if (refDb == null) {
            treeJob?.cancel()
            old?.cancelTree()
            tree = null
            treeBestGames = emptyList()
            treeBusy = false
            treeLoadingIndex = false
        }
        old?.let { warmTrees.remove(it) }
        if (!keepGame && gameIndex >= 0) { gameIndex = -1; modified = false }
        if (old != null) viewModelScope.launch(Dispatchers.IO) { old.close() }
    }

    // ---- opening tree of the open database

    var tree: TreeResult? by mutableStateOf(null)
        private set
    var treeBestGames: List<GameHeader> by mutableStateOf(emptyList())
        private set
    var treeBusy by mutableStateOf(false)
        private set
    var treeProgress by mutableStateOf(0f)
        private set
    private var treeJob: Job? = null

    /**
     * Reference base for the tree: the tree comes from this base while the games come from another
     * (as "Open base as tree" in Scid vs PC). null = the tree of the open base.
     */
    var treeRefPath: String? by mutableStateOf(prefs.getString("treeRef", null)?.takeIf { it == TREE_MASTERS || it == TREE_GAMES || File(it).exists() })
        private set
    private var refDb: ScidDatabase? = null
    /** Bases whose index the core has loaded once (the first tree search of a big base takes long). */
    private val warmTrees = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<ScidDatabase, Boolean>())
    /** The tree search runs for the first time in this base: the core loads the whole index. */
    var treeLoadingIndex by mutableStateOf(false)
        private set

    /** Name of the base the tree comes from. */

    /** [path] = null: tree of the open base; else the tree comes from this base. */
    fun setTreeBase(path: String?) {
        val p = path?.takeIf { it != dbPath }
        if (p == treeRefPath && (p == null || refDb != null)) return
        treeJob?.cancel()
        refDb?.let { old -> old.cancelTree(); warmTrees.remove(old); viewModelScope.launch(Dispatchers.IO) { old.close() } }
        refDb = null
        treeRefPath = p
        prefs.edit().apply { if (p == null) remove("treeRef") else putString("treeRef", p) }.apply()
        tree = null
        treeBestGames = emptyList()
        mastersGames = emptyList()
        explorerProblem = null
        treeBusy = false
        updateTree()
    }

    /** The tree shows the Lichess opening explorer (Masters or Games). */
    val treeIsExplorer: Boolean get() = treeRefPath == TREE_MASTERS || treeRefPath == TREE_GAMES
    private val explorerSource: ExplorerSource get() = if (treeRefPath == TREE_GAMES) ExplorerSource.Games else ExplorerSource.Masters

    /** After a new token or filter: ask again for the position on the board. */
    fun refreshExplorer() {
        tree = null
        mastersGames = emptyList()
        explorerProblem = null
        updateTree()
        refreshCloudExplorer()
        masters.prefillGames(cloud.online)       // new token or filter: the positions that come with the app
    }

    // ---- Lichess masters database as a base of the tree (Patrick 20.11.)

    val masters = MastersExplorer(app, prefs, viewModelScope).also { it.prefillGames(cloud.online) }

    /** Best games of the masters database for the position (the tree panel lists them). */
    var mastersGames: List<MastersGame> by mutableStateOf(emptyList())
        private set

    /** Why the explorer shows nothing (no connection, no token, token not accepted), or null. */
    var explorerProblem: ExplorerProblem? by mutableStateOf(null)
        private set
    private var mastersJob: Job? = null

    private fun updateMasters() {
        val fen = TextIO.toFEN(position)
        if (tree?.fen == fen && !treeBusy) return
        mastersJob?.cancel()
        treeBusy = true
        treeProgress = 0f
        treeLoadingIndex = false
        mastersJob = viewModelScope.launch {
            delay(MASTERS_DELAY)        // stepping quickly through a game asks only where the user stops
            val a = try { masters.lookup(explorerSource, fen, cloud.online) } catch (e: Exception) {
                Log.w(TAG, "explorer", e); ExplorerAnswer(null, ExplorerProblem.Missing)
            }
            treeBusy = false
            treeCacheCount = masters.cacheCount
            explorerProblem = a.problem
            val r = a.result
            tree = r?.tree
            mastersGames = r?.games ?: emptyList()
            treeBestGames = emptyList()
        }
    }

    /** A game of the masters database onto the board, at the position of the tree. */
    fun openMastersGame(g: MastersGame, source: ExplorerSource = explorerSource) {
        val key = MastersExplorer.key(TextIO.toFEN(position))
        viewModelScope.launch {
            val pgn = try { masters.gamePgn(source, g.id) } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString()); return@launch
            }
            val t = try { PgnReader.read(pgn) } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString()); return@launch
            }
            guarded {
                show(t, -1)
                var n = t.root
                while (MastersExplorer.key(TextIO.toFEN(t.positionAt(n))) != key) n = n.mainChild ?: break
                if (MastersExplorer.key(TextIO.toFEN(t.positionAt(n))) == key) goTo(n)
            }
        }
    }

    // ---- the Lichess explorer as sources of the cloud panel, as in the cloud window of Scid vs PC
    // (Chessdb.cn, Lichess, Lichess Masters, Lichess Games; Patrick 20.11.). Its own state: the tree may
    // show another base at the same time.

    private var cloudExpJob: Job? = null
    private var cloudExpKey = ""

    /** [s] = null: the evaluations of Chessdb.cn / Lichess again. */
    fun changeCloudExplorer(s: ExplorerSource?) {
        cloudExplorer = s
        prefs.edit().apply { if (s == null) remove("cloudExplorer") else putString("cloudExplorer", s.name) }.apply()
        cloudExpTree = null
        cloudExpGames = emptyList()
        cloudExpProblem = null
        cloudExpKey = ""
        updateBook()
    }

    private fun updateCloudExplorer() {
        val src = cloudExplorer ?: return
        val fen = TextIO.toFEN(position)
        val k = src.name + fen
        if (k == cloudExpKey && !cloudExpBusy) return
        cloudExpKey = k
        cloudExpJob?.cancel()
        cloudExpBusy = true
        cloudExpJob = viewModelScope.launch {
            delay(MASTERS_DELAY)
            val a = try { masters.lookup(src, fen, cloud.online) } catch (e: Exception) {
                Log.w(TAG, "explorer", e); ExplorerAnswer(null, ExplorerProblem.Missing)
            }
            cloudExpBusy = false
            cloudExpProblem = a.problem
            cloudExpTree = a.result?.tree
            cloudExpGames = a.result?.games ?: emptyList()
        }
    }

    /** After a new token or filter, for the cloud panel too. */
    fun refreshCloudExplorer() {
        cloudExpKey = ""
        cloudExpTree = null
        updateBook()
    }

    private suspend fun treeDb(): ScidDatabase? {
        val ref = treeRefPath?.takeIf { it != TREE_MASTERS && it != TREE_GAMES } ?: return db
        refDb?.let { return it }
        return try {
            withContext(Dispatchers.IO) { ScidDatabase.open(ref, readOnly = true) }.also { refDb = it }
        } catch (e: Exception) {
            Log.w(TAG, "tree base $ref", e)
            message = UiMessage(R.string.error_open, e.message ?: e.toString())
            treeRefPath = null
            prefs.edit().remove("treeRef").apply()
            db
        }
    }

    /** Opens a game of the tree's "best games": from the open base, or from the reference base. */
    fun openTreeGame(index: Int) {
        val ref = treeRefPath
        if (ref == null) loadGame(index) else guarded { openDatabaseNow(File(ref), index, 0) }
    }

    /** Searches the tree for the current position, if the tree panel is shown and a database is open. */
    fun updateTree() {
        if (panel != Panel.Tree || tab != Tab.Board) return
        if (treeIsExplorer) { updateMasters(); return }
        if (db == null && treeRefPath == null) return
        if (treeRefPath != null && refDb == null) {
            viewModelScope.launch { if (treeDb() != null) updateTreeWith(treeDb()!!) }
            return
        }
        updateTreeWith((refDb ?: db) ?: return)
    }

    /** Positions in the tree cache of the tree's base (Scid vs PC: "Cache used: n / size"). */
    var treeCacheCount by mutableIntStateOf(0)
        private set
    val treeCacheMax: Int get() = if (treeIsExplorer) MastersExplorer.CACHE_SIZE else (refDb ?: db)?.treeCacheMax ?: 1000

    private fun updateTreeWith(d: ScidDatabase) {
        val fen = TextIO.toFEN(position)
        if (tree?.fen == fen && !treeBusy) return
        treeJob?.cancel()
        d.cancelTree()
        treeBusy = true
        treeProgress = 0f
        treeLoadingIndex = d !in warmTrees
        treeJob = viewModelScope.launch {
            val progress = launch { while (isActive) { delay(150); treeProgress = d.treeProgress.toFloat() } }
            try {
                val result = withContext(Dispatchers.IO) {
                    val t0 = System.nanoTime()
                    val r = d.tree(fen) ?: return@withContext null
                    Log.i(TAG, "tree: ${r.total} games, ${r.moves.size} moves, ${(System.nanoTime() - t0) / 1_000_000} ms")
                    treeCacheCount = d.treeCacheSize
                    r to r.bestGames.take(25).mapNotNull { g -> d.headers(g, 1).firstOrNull() }
                }
                if (result != null && (refDb ?: db) === d) {
                    tree = result.first
                    treeBestGames = result.second
                    warmTrees.add(d)
                }
                treeBusy = false
                treeLoadingIndex = false
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "tree", e)
                treeBusy = false
                treeLoadingIndex = false
                message = UiMessage(R.string.error_open, e.message ?: e.toString())
            } finally {
                progress.cancel()
            }
        }
    }

    /** Plays a move of the tree (SAN) on the board. */
    fun playSan(san: String) {
        val move = try { TextIO.stringToMove(Position(position), san) } catch (e: RuntimeException) { null } ?: return
        if (MoveGen.instance.legalMoves(Position(position)).any { it == move }) playMove(move, animate = true)
    }

    fun header(index: Int): GameHeader? = pages[index / PAGE]?.getOrNull(index % PAGE)

    // ---- filter (header search, as "General search" of Scid vs PC, always AND)

    /** Game numbers (sorted) that the search left in the filter; null = all games. */
    var filter: IntArray? by mutableStateOf(null)
        private set
    /** Number of rows of the game list (the filter, or all games). */
    val listCount: Int get() = filter?.size ?: gameCount
    /** Game number shown in row [row] of the list. */
    fun gameAt(row: Int): Int = filter?.getOrNull(row) ?: row
    /** Row of game [game] in the list (the nearest one if it is not in the filter). */
    fun rowOf(game: Int): Int = filter?.let { f -> java.util.Arrays.binarySearch(f, game).let { if (it >= 0) it else (-it - 1).coerceAtMost(f.size - 1) } } ?: game

    /** The fields of the search screen (kept while the app runs). */
    var searchForm by mutableStateOf(SearchForm())
    var searchOpen by mutableStateOf(false)
    var searching by mutableStateOf(false)
        private set

    /** Searches within the current filter (AND). With no match the filter stays as it was. */
    fun runSearch() {
        val d = db ?: return
        val params = searchForm.params()
        val old = filter
        searching = true
        viewModelScope.launch {
            try {
                val t0 = System.nanoTime()
                val found = withContext(Dispatchers.IO) { d.search(params, old) }
                Log.i(TAG, "search: ${found.size} of ${old?.size ?: gameCount}, ${(System.nanoTime() - t0) / 1_000_000} ms")
                if (db !== d) return@launch
                if (found.isEmpty()) { message = UiMessage(R.string.search_none); return@launch }
                filter = if (found.size == gameCount) null else found
                message = UiMessage(R.string.search_found, found.size)
                searchOpen = false
                jumpInList(0)
            } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString())
            } finally {
                searching = false
            }
        }
    }

    fun resetFilter() { filter = null; jumpInList(rowOf(gameIndex.coerceAtLeast(0))) }

    /** Name suggestions for the search fields ([type]: 0 player, 1 event). */
    suspend fun nameSuggestions(type: Int, prefix: String): List<io.github.patrickric.scidpocket.scidcore.ScidDatabase.NameMatch> {
        val d = db ?: return emptyList()
        if (prefix.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) { d.nameMatches(type, prefix, 12) }
    }

    /** Previous / next game of the list (within the filter). */
    fun neighbourGame(step: Int): Int? {
        if (gameIndex < 0) return null
        val f = filter ?: return (gameIndex + step).takeIf { it in 0 until gameCount }
        val i = java.util.Arrays.binarySearch(f, gameIndex)
        val row = if (i >= 0) i + step else (-i - 1) + (if (step > 0) 0 else -1)
        return f.getOrNull(row)
    }

    /** Loads the header page that contains game [index], if it is not there yet. */
    fun requestPage(index: Int) {
        val page = index / PAGE
        val d = db ?: return
        if (pages.containsKey(page) || !pagesLoading.add(page)) return
        viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) { d.headers(page * PAGE, PAGE) }
                if (db === d) {
                    pages[page] = list
                    // Keep memory small in huge databases: drop pages far away from this one.
                    if (pages.size > 60) pages.keys.filter { kotlin.math.abs(it - page) > 30 }.forEach { pages.remove(it) }
                }
            } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString())
            } finally {
                pagesLoading.remove(page)
            }
        }
    }

    fun loadGame(index: Int) = guarded { loadGameNow(index, 0) }

    private fun loadGameNow(index: Int, ply: Int) {
        val d = db ?: return
        if (index !in 0 until gameCount) return
        viewModelScope.launch {
            try {
                val tree = withContext(Dispatchers.Default) { PgnReader.read(d.gamePgn(index)) }
                if (db !== d) return@launch
                show(tree, index, ply)
                tab = Tab.Board
                reportWarnings(tree)
            } catch (e: Exception) {
                Log.w(TAG, "loadGame $index", e)
                message = UiMessage(R.string.error_game, e.message ?: e.toString())
            }
        }
    }

    /** Scrolls the game list to row [index]. */
    fun jumpInList(index: Int) {
        listJump = index.coerceIn(0, (listCount - 1).coerceAtLeast(0))
        listJumpSerial++
    }

    /** The game the list should scroll to now, or null. Each jump is handed out once. */
    fun takeListJump(): Int? = listJump.takeIf { it >= 0 }.also { listJump = -1 }

    fun loadRandomGame() {
        if (listCount > 0) loadGame(gameAt((0 until listCount).random()))
    }

    // ---- writing

    private fun writableBases(): Set<String> = prefs.getStringSet("writable", emptySet())!!

    /**
     * Runs [action] with the database open for writing. The first time for a database the user
     * is asked; the answer is remembered.
     */
    fun withWritable(action: () -> Unit) {
        val path = dbPath ?: return
        when {
            dbWritable -> action()
            path in writableBases() -> reopenWritable(action)
            else -> dialog = Dialog.MakeWritable { reopenWritable(action) }
        }
    }

    private fun reopenWritable(action: () -> Unit) {
        val path = dbPath ?: return
        openDatabaseNow(File(path), -1, 0, writable = true) {
            prefs.edit().putStringSet("writable", writableBases() + path).apply {
                // a base that comes with the app is never copied over again (F7)
                if (File(path).parentFile == File(getApplication<Application>().filesDir, "bases")) putStringSet("bundledWritten", touchedBundledBases() + path)
            }.apply()
            action()
        }
    }

    /** Back to read-only (the question comes again next time). */
    fun makeReadOnly() {
        val path = dbPath ?: return
        prefs.edit().putStringSet("writable", writableBases() - path).apply()
        if (dbWritable) openDatabaseNow(File(path), -1, 0) { }
    }

    /** True while [save] writes. */
    private var saving = false

    /** Saves the game: replaces the loaded one, or appends a new one ([asNew] or no game loaded). */
    fun save(asNew: Boolean) {
        if (db == null) { message = UiMessage(R.string.save_needs_database); tab = Tab.Database; return }
        withWritable {
            val d = db ?: return@withWritable
            // a second tap while saving would store the game twice (not [busy]: that is still set when the
            // base has just been opened for writing and this runs right after)
            if (saving) return@withWritable
            val index = if (asNew || gameIndex < 0) -1 else gameIndex
            val tree = game
            // The PGN text is written here, on the main thread, where the game is changed: written in the
            // background it could take a move the user is making just then halfway (review 25.12.2026, F1).
            val pgn = PgnWriter.write(tree, 0)
            val changesSaved = changeCount
            busy = true
            saving = true
            viewModelScope.launch {
                try {
                    val result = withContext(Dispatchers.IO) { d.saveGame(index, pgn) }
                    if (db !== d) return@launch
                    gameCount = d.gameCount
                    pages.clear()
                    this@AppViewModel.tree = null
                    updateTree()
                    if (game === tree) {
                        gameIndex = result.gameIndex
                        // changed again while saving: still unsaved, the question when leaving the game stays
                        if (changeCount == changesSaved) modified = false
                    }
                    message = when {
                        result.warnings.isNotEmpty() -> UiMessage(R.string.saved_with_warnings, result.warnings.lines().first())
                        index < 0 -> UiMessage(R.string.saved_new, result.gameIndex + 1)
                        else -> UiMessage(R.string.saved_replaced, result.gameIndex + 1)
                    }
                    if (result.warnings.isNotEmpty()) Log.w(TAG, "save warnings: ${result.warnings}")
                } catch (e: Exception) {
                    Log.w(TAG, "save", e)
                    message = UiMessage(R.string.error_save, e.message ?: e.toString())
                } finally {
                    busy = false
                    saving = false
                }
            }
        }
    }

    /** Switches the "deleted" mark or the favourite mark of a game. */
    fun toggleFlag(index: Int, flagBit: Int) {
        withWritable {
            val d = db ?: return@withWritable
            viewModelScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val h = d.headers(index, 1).firstOrNull() ?: return@withContext
                        d.setFlag(index, flagBit, h.flags and (1 shl flagBit) == 0)
                    }
                    if (db === d) { pages.remove(index / PAGE); requestPage(index) }
                } catch (e: Exception) {
                    message = UiMessage(R.string.error_save, e.message ?: e.toString())
                }
            }
        }
    }

    /** Creates a new empty database in the folder of the file browser and opens it for writing. */
    fun createDatabase(name: String) {
        val clean = name.trim().removeSuffix(".si4").replace(Regex("[/\\\\:*?\"<>|\\n]"), "_")
        val folder = dir ?: appDir
        if (clean.isEmpty()) return
        val file = File(folder, "$clean.si4")
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { ScidDatabase.create(file.path.removeSuffix(".si4")) }
                prefs.edit().putStringSet("writable", writableBases() + file.path).apply()
                browse(folder)
                // The game on the board stays: it can be saved into the new database right away.
                openDatabaseNow(file, -1, 0, writable = true) { if (gameIndex >= 0) { gameIndex = -1; modified = true } }
            } catch (e: Exception) {
                Log.w(TAG, "createDatabase", e)
                message = UiMessage(R.string.error_create, e.message ?: e.toString())
            }
        }
    }

    // ---- PGN files

    /** Name of the database a PGN file is imported into: same name, in the same folder if that can be written. */
    fun importTarget(pgn: File): File {
        val parent = pgn.parentFile
        val folder = if (parent != null && parent.canWrite() && !parent.path.startsWith(getApplication<Application>().cacheDir.path)) parent else appDir
        val name = pgn.name.replace(Regex("\\.pgn$", RegexOption.IGNORE_CASE), "")
        var target = File(folder, "$name.si4")
        var n = 2
        while (target.exists() || File(target.path.dropLast(4) + ".sg4").exists()) target = File(folder, "$name-${n++}.si4")
        return target
    }

    private var importing: ScidDatabase? = null

    /** Converts a PGN file into a new Scid database and opens it. */
    fun importPgn(pgn: File) = guarded {
        if (busy) return@guarded
        val target = importTarget(pgn)
        busy = true
        importProgress = 0f
        viewModelScope.launch {
            val progress = launch {
                while (isActive) { delay(200); importing?.let { importProgress = it.importProgress.toFloat() } }
            }
            try {
                val result = withContext(Dispatchers.IO) {
                    ScidDatabase.create(target.path.removeSuffix(".si4"))
                    val d = ScidDatabase.open(target.path, readOnly = false)
                    importing = d
                    try { d.importPgn(pgn.path) } finally { importing = null; d.close() }
                }
                progress.cancel()
                busy = false
                importProgress = -1f
                Log.i(TAG, "import ${pgn.path}: ${result.gameIndex} games, warnings: ${result.warnings.take(500)}")
                if (result.gameIndex == 0) {
                    withContext(Dispatchers.IO) { for (s in listOf(".si4", ".sg4", ".sn4")) File(target.path.dropLast(4) + s).delete() }
                    message = UiMessage(R.string.import_empty)
                } else {
                    prefs.edit().putStringSet("writable", writableBases() + target.path).apply()
                    message = if (result.warnings.isEmpty()) UiMessage(R.string.import_done, result.gameIndex, target.name)
                    else UiMessage(R.string.import_done_warnings, result.gameIndex, target.name, result.warnings.lines().size)
                    dir?.let { browse(it) }
                    openDatabaseNow(target, if (result.gameIndex == 1) 0 else -1, 0)
                    tab = if (result.gameIndex == 1) Tab.Board else Tab.Database
                }
            } catch (e: Exception) {
                Log.w(TAG, "importPgn", e)
                message = UiMessage(R.string.error_import, e.message ?: e.toString())
            } finally {
                progress.cancel()
                busy = false
                importProgress = -1f
            }
        }
    }

    fun cancelImport() { importing?.cancelImport() }

    /**
     * PGN text that came from outside (shared text, opened file). One game goes to the board,
     * several games become a database in the app folder.
     */
    /** The position on the board as FEN (Scid vs PC: "Copy FEN"). */
    fun currentFen(): String = TextIO.toFEN(position)

    /** A new game from the position [text], if it is a FEN; false if it is not one. */
    fun loadFen(text: String): Boolean {
        val fen = text.trim().lines().firstOrNull { it.isNotBlank() }?.trim() ?: return false
        if (fen.count { it == '/' } != 7 || fen.contains('[') || fen.length > 100) return false
        val pos = try { TextIO.readFEN(fen) } catch (e: Exception) { return false }
        guarded {
            val tree = GameTree(pos)
            tree.headers["SetUp"] = "1"
            tree.headers["FEN"] = TextIO.toFEN(pos)
            show(tree, -1)
            tab = Tab.Board
        }
        return true
    }

    // ---- opening name of the position (Scid vs PC scid.eco, Patrick 16.11.)

    private var ecoTable: Map<String, io.github.patrickric.scidpocket.chess.Eco.Entry>? = null
    private var ecoLoading = false

    /** ECO code and name of the deepest named position up to the current move, e.g. "B90 Sicilian: Najdorf". */
    var eco: io.github.patrickric.scidpocket.chess.Eco.Entry? by mutableStateOf(null)
        private set

    private fun updateEco() {
        val t = ecoTable
        if (t == null) { loadEco(); return }
        eco = io.github.patrickric.scidpocket.chess.Eco.lookup(t, game, node)
    }

    /**
     * Reads the table once in the background: the first time from assets/eco/scid.eco (some seconds on
     * a phone), then from a ready list in files/eco-v1.txt.
     */
    private fun loadEco() {
        if (ecoLoading) return
        ecoLoading = true
        viewModelScope.launch {
            val t = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val cache = File(app.filesDir, "eco-v1.txt")
                try {
                    if (cache.exists()) {
                        val m = HashMap<String, io.github.patrickric.scidpocket.chess.Eco.Entry>(16000)
                        cache.forEachLine { l -> val p = l.split('\t'); if (p.size == 3) m[p[0]] = io.github.patrickric.scidpocket.chess.Eco.Entry(p[1], p[2]) }
                        if (m.isNotEmpty()) return@withContext m
                    }
                    val t0 = System.nanoTime()
                    val m = io.github.patrickric.scidpocket.chess.Eco.parse(app.assets.open("eco/scid.eco").bufferedReader().use { it.readText() })
                    Log.i(TAG, "eco: ${m.size} positions, ${(System.nanoTime() - t0) / 1_000_000} ms")
                    val tmp = File(app.filesDir, "eco-v1.tmp")
                    tmp.bufferedWriter().use { w -> for ((k, e) in m) w.append(k).append('\t').append(e.code).append('\t').append(e.name).append('\n') }
                    tmp.renameTo(cache)
                    m
                } catch (e: Exception) {
                    Log.w(TAG, "eco", e)
                    null
                }
            }
            ecoTable = t
            if (t != null) eco = io.github.patrickric.scidpocket.chess.Eco.lookup(t, game, node)
        }
    }

    // ---- board look (Patrick 16.11.)

    var boardTheme by mutableStateOf(io.github.patrickric.scidpocket.ui.BoardTheme.entries.firstOrNull { it.name == prefs.getString("boardTheme", null) } ?: io.github.patrickric.scidpocket.ui.BoardTheme.Brown)
        private set
    var coordinates by mutableStateOf(prefs.getBoolean("coordinates", true))
        private set

    fun changeBoardTheme(t: io.github.patrickric.scidpocket.ui.BoardTheme) {
        boardTheme = t
        prefs.edit().putString("boardTheme", t.name).apply()
    }

    /** Piece set (DroidFish's sets, Patrick 16.11.); "cburnett" is the built-in Lichess look. */
    var pieceSet by mutableStateOf(prefs.getString("pieceSet", null)?.takeIf { it in io.github.patrickric.scidpocket.ui.PieceSets.NAMES } ?: io.github.patrickric.scidpocket.ui.PieceSets.DEFAULT)
        private set

    fun changePieceSet(name: String) {
        pieceSet = name
        prefs.edit().putString("pieceSet", name).apply()
    }

    // ---- board editor ("Stellung aufbauen", Lichess app / DroidFish EditBoard)

    var setup: SetupState? by mutableStateOf(null)
        private set
    var setupVersion by mutableIntStateOf(0)
        private set

    /** Opens the editor with the current position of the game (as "Edit board" in DroidFish and Lichess). */
    fun openSetup() {
        stopAutoplay()
        setup = SetupState(Position(position), flipped = flipped)
        setupVersion++
        tab = Tab.Setup
    }

    private fun setupChanged() {
        val p = setup?.position ?: return
        // an en passant square that is no longer possible goes
        if (p.getEpSquare() >= 0 && p.getEpSquare() !in io.github.patrickric.scidpocket.chess.BoardSetup.epOptions(p)) p.setEpSquare(-1)
        setupVersion++
    }

    fun setupChoose(tool: SetupTool, piece: Int) {
        val s = setup ?: return
        s.tool = tool
        if (tool == SetupTool.Put) s.piece = piece
        setupVersion++
    }

    /** Tap on a square: put the chosen piece (the same piece again takes it away) or remove. */
    fun setupTap(sq: Int) {
        val s = setup ?: return
        val p = s.position
        when (s.tool) {
            SetupTool.Put -> p.setPiece(sq, if (p.getPiece(sq) == s.piece) org.petero.droidfish.gamelogic.Piece.EMPTY else s.piece)
            SetupTool.Remove -> p.setPiece(sq, org.petero.droidfish.gamelogic.Piece.EMPTY)
            SetupTool.Hand -> return          // only dragging, from the board or from the rows of pieces
        }
        setupChanged()
    }

    /** A piece dragged from a row of pieces onto [sq]. */
    fun setupPut(sq: Int, piece: Int) {
        val p = setup?.position ?: return
        p.setPiece(sq, piece)
        setupChanged()
    }

    /** A piece dragged from [from] to [to]; outside the board (-1) it is removed. */
    fun setupMove(from: Int, to: Int) {
        val p = setup?.position ?: return
        val piece = p.getPiece(from)
        if (from == to || piece == org.petero.droidfish.gamelogic.Piece.EMPTY) return
        p.setPiece(from, org.petero.droidfish.gamelogic.Piece.EMPTY)
        if (to >= 0) p.setPiece(to, piece)
        setupChanged()
    }

    fun setupSideToMove(white: Boolean) {
        val p = setup?.position ?: return
        if (p.whiteMove == white) return
        p.setEpSquare(-1)
        p.setWhiteMove(white)
        setupChanged()
    }

    fun setupToggleCastle(flag: Int) {
        val p = setup?.position ?: return
        p.setCastleMask(p.getCastleMask() xor (1 shl flag))
        setupChanged()
    }

    fun setupEp(sq: Int) {
        val p = setup?.position ?: return
        p.setEpSquare(if (p.getEpSquare() == sq) -1 else sq)
        setupChanged()
    }

    fun setupClear() {
        val s = setup ?: return
        s.position = Position()
        setupChanged()
    }

    fun setupFlip() {
        val s = setup ?: return
        s.flipped = !s.flipped
        setupVersion++
    }

    /** Loads [fen] into the editor; false if it is no FEN. */
    fun setupLoad(fen: String): Boolean {
        val s = setup ?: return false
        if (fen.count { it == '/' } != 7) return false
        s.position = try { TextIO.readFEN(fen) } catch (e: Exception) { return false }
        setupChanged()
        return true
    }

    /** Done (the position becomes a new game, after asking about unsaved changes) or cancelled. */
    fun closeSetup(apply: Boolean) {
        val s = setup ?: run { tab = Tab.Board; return }
        if (!apply) { tab = Tab.Board; return }
        val problem = io.github.patrickric.scidpocket.chess.BoardSetup.problem(s.position)
        if (problem != null) { message = UiMessage(io.github.patrickric.scidpocket.ui.problemText(problem)); return }
        loadFen(io.github.patrickric.scidpocket.chess.BoardSetup.fen(s.position)!!)
    }

    /** Light or dark design, or as the system (Patrick 16.11.). */
    var themeMode by mutableStateOf(ThemeMode.entries.firstOrNull { it.name == prefs.getString("themeMode", null) } ?: ThemeMode.System)
        private set

    fun changeThemeMode(m: ThemeMode) {
        themeMode = m
        prefs.edit().putString("themeMode", m.name).apply()
    }

    /** Text of the search field in the settings (kept while the app runs). */
    var settingsQuery by mutableStateOf("")

    /** The assessment of the move as a badge on the board (?!, ?, ??…); can be switched off (Patrick 23.11.). */
    var moveBadges by mutableStateOf(prefs.getBoolean("moveBadges", true))
        private set

    fun toggleMoveBadges() {
        moveBadges = !moveBadges
        prefs.edit().putBoolean("moveBadges", moveBadges).apply()
    }

    /**
     * Holding a line of the tree, book or cloud shows its move as an arrow (the hover arrow of Scid vs Qt,
     * Patrick 25.12.); can be switched off.
     */
    var holdArrow by mutableStateOf(prefs.getBoolean("holdArrow", true))
        private set

    fun toggleHoldArrow() {
        holdArrow = !holdArrow
        prefs.edit().putBoolean("holdArrow", holdArrow).apply()
    }

    /** The move of the held line (arrow preview), or null. */
    var movePreview: Move? by mutableStateOf(null)
        private set

    /** Shows the move [san] of the current position as a preview arrow; null hides it. */
    fun showMovePreview(san: String?) {
        movePreview = san?.let { s -> try { TextIO.stringToMove(Position(position), s) } catch (e: RuntimeException) { null } }
    }

    /** How long a piece slides to its square, in ms; 0 = no animation (Patrick 23.11.). */
    var moveAnimationMs by mutableIntStateOf(prefs.getInt("moveAnimationMs", 150))
        private set

    fun changeMoveAnimation(ms: Int) {
        moveAnimationMs = ms
        prefs.edit().putInt("moveAnimationMs", ms).apply()
    }

    /**
     * A part of the move list around the current move for the line below the board while the engine is off
     * (Patrick 24.12.): [around] half moves before and after it, numbered as in the move list; the second
     * value is where the current move stands in the text (to show it in bold), null at the start.
     */
    fun moveWindow(around: Int): Pair<String, IntRange?> {
        val before = ArrayList<Node>()
        var p: Node? = node.takeIf { !it.isRoot }
        while (p != null && !p.isRoot && before.size <= around) { before.add(0, p); p = p.parent }
        val current = node.takeIf { !it.isRoot }
        // at the start of the game one more move after it instead of the current one
        val after = ArrayList<Node>()
        var n = node.mainChild
        while (n != null && after.size < around + (if (current == null) 1 else 0)) { after.add(n); n = n.mainChild }
        val list = before + after
        if (list.isEmpty()) return "" to null
        val start = game.startPosition
        val sb = StringBuilder()
        var bold: IntRange? = null
        list.forEachIndexed { i, m ->
            val done = m.ply - 1                              // half moves before this one
            val white = (done % 2 == 0) == start.whiteMove
            val no = start.fullMoveCounter + (done + (if (start.whiteMove) 0 else 1)) / 2
            if (i > 0) sb.append(' ')
            val from = sb.length
            if (white) sb.append(no).append('.') else if (i == 0) sb.append(no).append("...")
            sb.append(showSan(m.san))
            if (m === current) bold = from until sb.length
        }
        return sb.toString() to bold
    }

    fun toggleCoordinates() {
        coordinates = !coordinates
        prefs.edit().putBoolean("coordinates", coordinates).apply()
    }

    // ---- move sound

    var sound by mutableStateOf(prefs.getBoolean("sound", true))
        private set
    private val moveSound by lazy { MoveSound(getApplication()) }

    fun toggleSound() {
        sound = !sound
        prefs.edit().putBoolean("sound", sound).apply()
    }

    /** Which move sounds: Scid vs Qt (default since 25.12., Patrick: "I think it is better") or the earlier click. */
    var soundStyle by mutableStateOf(SoundStyle.entries.firstOrNull { it.name == prefs.getString("soundStyle", null) } ?: SoundStyle.ScidVsQt)
        private set

    /** Choosing plays the capture sound once, to hear the difference at once. */
    fun changeSoundStyle(s: SoundStyle) {
        soundStyle = s
        prefs.edit().putString("soundStyle", s.name).apply()
        moveSound.play(true, s)
    }

    /** [before] is the position before [m]: a capture sounds different (also en passant). */
    internal fun playMoveSound(before: Position, m: Move) {
        if (!sound) return
        val p = before.getPiece(m.from)
        val capture = before.getPiece(m.to) != org.petero.droidfish.gamelogic.Piece.EMPTY ||
            ((p == org.petero.droidfish.gamelogic.Piece.WPAWN || p == org.petero.droidfish.gamelogic.Piece.BPAWN) && m.to == before.epSquare)
        moveSound.play(capture, soundStyle)
    }

    /** Keep the screen on while the engine works or a game runs (DroidFish, Lichess app); switch in the settings. */
    var keepScreenOn by mutableStateOf(prefs.getBoolean("keepScreenOn", true))
        private set

    fun toggleKeepScreenOn() {
        keepScreenOn = !keepScreenOn
        prefs.edit().putBoolean("keepScreenOn", keepScreenOn).apply()
    }

    val screenShouldStayOn: Boolean
        get() = keepScreenOn && (engine.analysing || engine.play != null || engine.annotating || autoplay)

    fun receivePgn(name: String, text: String) {
        // a FEN (one line, eight ranks) starts a new game from that position
        if (loadFen(text)) return
        val games = Regex("^\\s*\\[Event\\s", RegexOption.MULTILINE).findAll(text).take(2).count()
        if (games <= 1) {
            if (!loadPgnText(text)) message = UiMessage(R.string.no_pgn_found)
            return
        }
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) {
                val folder = File(getApplication<Application>().cacheDir, "incoming").apply { mkdirs() }
                val clean = name.replace(Regex("[/\\\\:*?\"<>|\\n]"), "_").ifEmpty { "shared" }
                File(folder, if (clean.endsWith(".pgn", true)) clean else "$clean.pgn").apply { writeText(text) }
            }
            tab = Tab.Database
            dialog = Dialog.ImportPgn(file)
        }
    }

    /** A PGN file handed over by another app (file manager, browser download, share). */
    fun receiveUri(uri: android.net.Uri) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                var name = uri.lastPathSegment?.substringAfterLast('/') ?: "shared"
                if (uri.scheme == "file") {
                    val f = File(uri.path ?: "")
                    if (f.length() > SMALL_PGN) { tab = Tab.Database; dialog = Dialog.ImportPgn(f); return@launch }
                    name = f.name
                }
                // Small files are read as text (one game goes straight to the board); large ones are
                // copied into the app's cache and offered for conversion.
                val copy = withContext(Dispatchers.IO) {
                    val folder = File(app.cacheDir, "incoming").apply { mkdirs() }
                    val clean = name.replace(Regex("[/\\\\:*?\"<>|\\n]"), "_").ifEmpty { "shared" }
                    val target = File(folder, if (clean.endsWith(".pgn", true)) clean else "$clean.pgn")
                    (app.contentResolver.openInputStream(uri) ?: throw java.io.IOException("no data")).use { input ->
                        target.outputStream().use { input.copyTo(it) }
                    }
                    target
                }
                if (copy.length() > SMALL_PGN) { tab = Tab.Database; dialog = Dialog.ImportPgn(copy) }
                else receivePgn(copy.name, withContext(Dispatchers.IO) { ScidDatabase.decode(copy.readBytes()) })
            } catch (e: Exception) {
                Log.w(TAG, "receiveUri $uri", e)
                message = UiMessage(R.string.error_import, e.message ?: e.toString())
            }
        }
    }

    override fun onCleared() {
        moveSound.release()
        engine.shutdown()
        if (puzzlesUsed) puzzles.close()
        cloud.save()
        refDb?.close()
        refDb = null
        db?.close()
        db = null
    }

    companion object {
        const val PAGE = 200
        private const val SMALL_PGN = 512 * 1024L
        private const val TAG = "ScidPocket"
        /** Pause before the masters database is asked (ms). */
        const val MASTERS_DELAY = 300L
    }
}
