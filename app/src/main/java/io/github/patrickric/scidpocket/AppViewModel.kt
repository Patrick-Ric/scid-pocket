package io.github.patrickric.scidpocket

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.patrickric.scidpocket.chess.GameTree
import io.github.patrickric.scidpocket.chess.Node
import io.github.patrickric.scidpocket.chess.PgnReader
import io.github.patrickric.scidpocket.scidcore.GameHeader
import io.github.patrickric.scidpocket.scidcore.ScidDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import java.io.File

enum class Tab { Board, Database, Analysis, Puzzles, Settings }

/** One line of the file browser. */
class FileEntry(val file: File, val isDir: Boolean, val complete: Boolean)

/** Text for the user. Either a string resource with arguments or (for core errors) plain text. */
class UiMessage(val resId: Int, vararg val args: Any)

class AppViewModel(app: Application) : AndroidViewModel(app) {

    var tab by mutableStateOf(Tab.Board)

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
    var flipped by mutableStateOf(false)
    var selectedSquare by mutableIntStateOf(-1)
        private set

    /** Squares the selected piece can move to (shown as dots on the board). */
    var targets: Set<Int> by mutableStateOf(emptySet())
        private set

    /** Square of the king that is in check in the current position, or -1. */
    var checkSquare by mutableIntStateOf(-1)
        private set

    private fun select(sq: Int) {
        selectedSquare = sq
        targets = if (sq < 0) emptySet()
        else MoveGen.instance.legalMoves(Position(position)).filter { it.from == sq }.map { it.to }.toSet()
    }

    /** Number of the loaded game in the open database, or -1. */
    var gameIndex by mutableIntStateOf(-1)
        private set

    private fun show(newGame: GameTree, index: Int) {
        game = newGame
        gameIndex = index
        treeVersion++
        goTo(newGame.root)
    }

    fun newGame() = show(GameTree(), -1)

    fun goTo(n: Node) {
        node = n
        val pos = game.positionAt(n)
        position = pos
        checkSquare = if (MoveGen.inCheck(pos)) pos.getKingSq(pos.whiteMove) else -1
        select(-1)
    }

    fun goBack() { node.parent?.let { goTo(it) } }
    fun goForward() { node.mainChild?.let { goTo(it) } }
    fun goStart() = goTo(game.root)
    fun goEnd() {
        var n = node
        while (true) n = n.mainChild ?: break
        goTo(n)
    }

    /** Tap on a square: first tap selects a piece, second tap plays the move. */
    fun onSquareTapped(sq: Int) {
        val pos = position
        val piece = pos.getPiece(sq)
        val own = piece != Piece.EMPTY && Piece.isWhite(piece) == pos.whiteMove
        if (selectedSquare < 0) {
            if (own) select(sq)
            return
        }
        if (sq == selectedSquare) { select(-1); return }
        val from = selectedSquare
        val candidates = MoveGen.instance.legalMoves(Position(pos)).filter { it.from == from && it.to == sq }
        if (candidates.isEmpty()) {
            select(if (own) sq else -1)
            return
        }
        // Promotion: queen for now (a choice dialog comes with the editing features).
        val queen = if (pos.whiteMove) Piece.WQUEEN else Piece.BQUEEN
        val move = candidates.firstOrNull { it.promoteTo == Piece.EMPTY }
            ?: candidates.firstOrNull { it.promoteTo == queen } ?: candidates[0]
        playMove(move)
    }

    private fun playMove(move: Move) {
        val existing = node.children.firstOrNull { it.move == move }
        if (existing != null) { goTo(existing); return }
        val san = TextIO.moveToString(Position(position), move, false, false)
        val child = node.addChild(Move(move), san)
        treeVersion++
        goTo(child)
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
                    .sortedBy { it.name.lowercase() }.map { FileEntry(it, true, true) }
                val bases = files.filter { it.isFile && it.name.endsWith(".si4", ignoreCase = true) }
                    .sortedBy { it.name.lowercase() }.map {
                        val base = it.path.dropLast(4)
                        FileEntry(it, false, File("$base.sg4").exists() && File("$base.sn4").exists())
                    }
                dirs + bases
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

    // ------------------------------------------------------------------ database

    private var db: ScidDatabase? = null
    var dbName: String? by mutableStateOf(null)
        private set
    var dbPath: String? by mutableStateOf(null)
        private set
    var gameCount by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var message: UiMessage? by mutableStateOf(null)

    /** Header pages already loaded: page number -> headers. */
    val pages = mutableStateMapOf<Int, List<GameHeader>>()
    private val pagesLoading = HashSet<Int>()

    fun openDatabase(file: File, thenGame: Int = -1) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val (opened, count) = withContext(Dispatchers.IO) {
                    val d = ScidDatabase.open(file.path, readOnly = true)
                    d to d.gameCount
                }
                closeDatabase()
                db = opened
                dbName = file.name.removeSuffix(".si4")
                dbPath = file.path
                gameCount = count
                if (thenGame in 0 until count) loadGame(thenGame)
            } catch (e: Exception) {
                message = UiMessage(R.string.error_open, e.message ?: e.toString())
            } finally {
                busy = false
            }
        }
    }

    fun closeDatabase() {
        val old = db
        db = null
        dbName = null
        dbPath = null
        gameCount = 0
        pages.clear()
        pagesLoading.clear()
        if (gameIndex >= 0) gameIndex = -1
        if (old != null) viewModelScope.launch(Dispatchers.IO) { old.close() }
    }

    fun header(index: Int): GameHeader? = pages[index / PAGE]?.getOrNull(index % PAGE)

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

    fun loadGame(index: Int) {
        val d = db ?: return
        if (index !in 0 until gameCount) return
        viewModelScope.launch {
            try {
                val tree = withContext(Dispatchers.Default) { PgnReader.read(d.gamePgn(index)) }
                if (db !== d) return@launch
                show(tree, index)
                // Positions with Black to move (puzzles) are shown from Black's side.
                flipped = !tree.startPosition.whiteMove && tree.headers.containsKey("FEN")
                tab = Tab.Board
                if (tree.warnings.isNotEmpty()) message = UiMessage(R.string.warnings_in_game, tree.warnings.size)
            } catch (e: Exception) {
                message = UiMessage(R.string.error_game, e.message ?: e.toString())
            }
        }
    }

    override fun onCleared() {
        db?.close()
        db = null
    }

    companion object {
        const val PAGE = 200
    }
}
