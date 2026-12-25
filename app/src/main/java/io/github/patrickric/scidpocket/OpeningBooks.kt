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
        if (!b.contains('/') && b !in BUNDLED && b != RODENT) DEFAULT else b
    })
        private set
    private val importDir = File(dir, "imported")
    /** Moves of the selected book for the position of [movesFen]. */
    var moves: List<BookMove> by mutableStateOf(emptyList())
        private set
    var movesFen by mutableStateOf("")
        private set
    private var movesKey = ""
    var error: String? by mutableStateOf(null)
        private set
    private var job: Job? = null

    /**
     * The books of Rodent IV for its current personality (Patrick 20.11.: "in the book panel I see
     * nothing of a Rodent book"): set by the view model; null while Rodent's files are not there.
     */
    var rodent: (() -> RodentBooks?)? = null

    /** The books of one personality of Rodent IV, and all personalities (Patrick 21.11.: more than one Rodent book). */
    var rodentFor: ((String) -> RodentBooks?)? = null
    var rodentPersonalities: (() -> List<String>)? = null

    /**
     * Name shown to the user: the file name without ".bin"; "Rodent (Tal)" for the books of one
     * personality; the entry that follows Rodent's personality says so.
     */
    fun label(book: String) = when {
        book == RODENT -> context.getString(R.string.book_rodent_current, rodent?.invoke()?.label ?: "Rodent")
        book.startsWith(RODENT) -> "Rodent (" + book.removePrefix(RODENT) + ")"
        else -> File(book).name.removeSuffix(".bin")
    }

    /** The book Stockfish plays from: not the one that follows Rodent's personality (then the app's book). */
    val playBook: String get() = if (selected == RODENT) DEFAULT else selected

    /** All books to choose from. [extraDirs]: e.g. the folder of the open base. */
    fun available(extraDirs: List<File?>): List<String> {
        val found = LinkedHashSet<String>(BUNDLED)
        val current = rodent?.invoke()
        if (current != null) {
            found.add(RODENT)
            // every personality with books of its own, once per pair of books
            val pairs = hashSetOf(current.guide?.path to current.main?.path)
            for (p in rodentPersonalities?.invoke().orEmpty()) {
                val r = rodentFor?.invoke(p) ?: continue
                if (r.guide?.isFile != true && r.main?.isFile != true) continue
                if (pairs.add(r.guide?.path to r.main?.path)) found.add(RODENT + p)
            }
        }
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
        movesKey = ""
    }

    /**
     * Moves of [book] for [pos]. Rodent's books as Rodent itself looks them up: the guide book of the
     * personality first, its main book only when the guide book has no move here.
     */
    private fun lookup(book: String, pos: Position): List<BookMove> {
        if (book.startsWith(RODENT)) {
            val r = (if (book == RODENT) rodent?.invoke() else rodentFor?.invoke(book.removePrefix(RODENT))) ?: return emptyList()
            return r.guide?.takeIf { it.isFile && it.length() > 0 }?.let { PolyglotBook(it).moves(pos) }?.takeIf { it.isNotEmpty() }
                ?: r.main?.takeIf { it.isFile && it.length() > 0 }?.let { PolyglotBook(it).moves(pos) } ?: emptyList()
        }
        return PolyglotBook(file(book)).moves(pos)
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
        val book = selected
        // the Rodent book changes with the personality: its label is part of the key
        val fen = TextIO.toFEN(pos)
        val key = fen + "|" + book + "|" + (if (book == RODENT) label(book) else "")
        if (key == movesKey) return
        val p = Position(pos)
        job?.cancel()
        job = scope.launch {
            try {
                val list = withContext(Dispatchers.IO) { lookup(book, p) }
                moves = list
                movesFen = fen
                movesKey = key
                error = null
            } catch (e: Exception) {
                Log.w("ScidPocket", "book $book", e)
                moves = emptyList()
                movesFen = fen
                movesKey = key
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
        // the name comes from the other app: no folders in it (review 25.12.2026, F8: "../x" wrote outside)
        name = name.replace('/', '_').replace('\\', '_').let { if (it.startsWith(".")) "_$it" else it }
        importDir.mkdirs()
        val target = File(importDir, name)
        val tmp = File(importDir, "$name.tmp")
        resolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } } ?: return@withContext false
        // a Polyglot book is a list of 16-byte entries
        if (tmp.length() == 0L || tmp.length() % 16 != 0L) { tmp.delete(); return@withContext false }
        tmp.renameTo(target)
        withContext(Dispatchers.Main) { select(target.path) }
        true
    }

    /** A book move for the engine when it plays (chosen by weight), or null. Runs on the calling thread. */
    fun pick(pos: Position): Move? = try {
        val moves = lookup(playBook, Position(pos)).filter { it.weight > 0 }
        val total = moves.sumOf { it.weight }
        if (total <= 0) null else {
            var r = kotlin.random.Random.nextInt(total)
            moves.firstOrNull { r -= it.weight; r < 0 }?.move ?: moves.last().move
        }
    } catch (e: Exception) { null }

    companion object {
        const val DEFAULT = "gm2600.bin"
        /** Name of the entry for the books of Rodent IV (no file name). */
        const val RODENT = "rodent:"
        val BUNDLED = listOf("gm2600.bin")
    }
}

/** The two books Rodent IV uses for a personality (files in its folder) and the name for the book panel. */
class RodentBooks(val label: String, val guide: File?, val main: File?) {
    companion object {
        /**
         * Books of [personality] ("---" = none) in Rodent's folder [home]: the lines "GuideBookFile" and
         * "MainBookFile" of its file (e.g. players/ph-tal2.bin, hist/_31to80.bin); without personality the
         * defaults of Rodent (guide.bin, rodent.bin).
         */
        fun of(home: File, personality: String): RodentBooks {
            var guide = "guide.bin"
            var main = "rodent.bin"
            if (personality != "---") {
                val f = File(home, "personalities/" + personality.lowercase() + ".txt")
                if (f.isFile) for (line in f.readLines()) {
                    val w = line.trim().split(Regex("\\s+"))
                    if (w.size >= 5 && w[0] == "setoption" && w[2] == "GuideBookFile") guide = w[4]
                    if (w.size >= 5 && w[0] == "setoption" && w[2] == "MainBookFile") main = w[4]
                }
            }
            val books = File(home, "books")
            return RodentBooks(if (personality == "---") "Rodent" else "Rodent ($personality)", File(books, guide), File(books, main))
        }
    }
}
