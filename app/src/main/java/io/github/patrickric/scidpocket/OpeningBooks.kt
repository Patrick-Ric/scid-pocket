package io.github.patrickric.scidpocket

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.patrickric.scidpocket.chess.BookMove
import io.github.patrickric.scidpocket.chess.PolyglotBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import java.io.File

/**
 * Polyglot opening books, as in the book window of Scid vs PC and the book of DroidFish: gm2600 of
 * Scid vs PC comes with the app (assets/books, see tools/make-puzzles.sh; Patrick 16.11.: only this
 * one); the user imports further .bin files (copied to files/books/imported), and .bin files in the
 * folder /sdcard/scid and in the folder of the open base are offered too.
 * A book is named by its file name (bundled) or its full path (other files).
 */
class OpeningBooks(private val context: Context, private val prefs: SharedPreferences, private val scope: CoroutineScope) {
    private val dir = File(context.filesDir, "books")

    var selected by mutableStateOf((prefs.getString("book", DEFAULT) ?: DEFAULT).let { b ->
        // books that no longer come with the app (Elo2400, Performance, varied until 16.11.)
        if (!b.contains('/') && b !in BUNDLED) DEFAULT else b
    })
        private set
    private val importDir = File(dir, "imported")
    /** Moves of the selected book for the position of [movesFen]. */
    var moves: List<BookMove> by mutableStateOf(emptyList())
        private set
    var movesFen by mutableStateOf("")
        private set
    var error: String? by mutableStateOf(null)
        private set
    private var job: Job? = null

    /** Name shown to the user: the file name without ".bin". */
    fun label(book: String) = File(book).name.removeSuffix(".bin")

    /** All books to choose from. [extraDirs]: e.g. the folder of the open base. */
    fun available(extraDirs: List<File?>): List<String> {
        val found = LinkedHashSet<String>(BUNDLED)
        @Suppress("DEPRECATION")
        val dirs = listOf(importDir, File(android.os.Environment.getExternalStorageDirectory(), "scid")) + extraDirs.filterNotNull()
        for (d in dirs) {
            d.listFiles { f -> f.isFile && f.name.endsWith(".bin", ignoreCase = true) && f.length() % 16 == 0L }
                ?.sortedBy { it.name.lowercase() }?.forEach { found.add(it.path) }
        }
        if (selected !in found) found.add(selected)
        return found.toList()
    }

    fun select(book: String) {
        selected = book
        prefs.edit().putString("book", book).apply()
        movesFen = ""
    }

    /** The file of [book]; a bundled book is copied out of the assets the first time. */
    private fun file(book: String): File {
        if (book.contains('/')) return File(book)
        System.getProperty("scidpocket.books")?.let { return File(it, book) }
        val f = File(dir, book)
        if (!f.exists()) {
            dir.mkdirs()
            val tmp = File(dir, "$book.tmp")
            context.assets.open("books/$book").use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
            tmp.renameTo(f)
        }
        return f
    }

    /** Looks up the moves for [pos] in the background (the first lookup of a bundled book copies it). */
    fun update(pos: Position) {
        val fen = TextIO.toFEN(pos)
        if (fen == movesFen) return
        val book = selected
        val p = Position(pos)
        job?.cancel()
        job = scope.launch {
            try {
                val list = withContext(Dispatchers.IO) { PolyglotBook(file(book)).moves(p) }
                moves = list
                movesFen = fen
                error = null
            } catch (e: Exception) {
                Log.w("ScidPocket", "book $book", e)
                moves = emptyList()
                movesFen = fen
                error = e.message ?: e.toString()
            }
        }
    }

    /**
     * Imports a Polyglot book chosen by the user (Storage Access Framework): copies it to
     * files/books/imported and selects it. Returns false if it is not a Polyglot book.
     */
    suspend fun import(uri: android.net.Uri): Boolean = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = "book.bin"
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { name = it }
        }
        if (!name.endsWith(".bin", ignoreCase = true)) name += ".bin"
        importDir.mkdirs()
        val target = File(importDir, name.replace('/', '_'))
        val tmp = File(importDir, "$name.tmp")
        resolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } } ?: return@withContext false
        // a Polyglot book is a list of 16-byte entries
        if (tmp.length() == 0L || tmp.length() % 16 != 0L) { tmp.delete(); return@withContext false }
        tmp.renameTo(target)
        withContext(Dispatchers.Main) { select(target.path) }
        true
    }

    /** A book move for the engine when it plays (chosen by weight), or null. Runs on the calling thread. */
    fun pick(pos: Position): Move? = try { PolyglotBook(file(selected)).pick(Position(pos)) } catch (e: Exception) { null }

    companion object {
        const val DEFAULT = "gm2600.bin"
        val BUNDLED = listOf("gm2600.bin")
    }
}
