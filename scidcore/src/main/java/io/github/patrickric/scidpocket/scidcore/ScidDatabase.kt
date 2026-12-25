package io.github.patrickric.scidpocket.scidcore

import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Error from the Scid core. [code] is Scid's errorT (101 = file open, 152 = corrupt data, ...). */
class ScidException(val code: Int, message: String) : Exception("$message (Scid error $code)")

/** Result of [ScidDatabase.saveGame]: number of the saved game and messages of the PGN parser ("" = none). */
data class SaveResult(val gameIndex: Int, val warnings: String)

/**
 * One move of the opening tree. [san] is "[end]" for games that end in the position. The counts are Long:
 * Lichess Games has billions of games in the first positions (review 25.12.2026, F10).
 */
data class TreeMove(
    val san: String, val total: Long, val whiteWins: Long, val blackWins: Long, val draws: Long, val noResult: Long,
    val eloSum: Long, val eloCount: Long, val oppEloSum: Long, val oppEloCount: Int, val yearSum: Long, val yearCount: Int,
) {
    /** Score for White in percent, as Scid computes it (games without result count as half). */
    val whiteScore: Double get() = if (total == 0L) 0.0 else (whiteWins * 2 + draws + noResult) * 50.0 / total
    val drawPercent: Double get() = if (total == 0L) 0.0 else draws * 100.0 / total
    /** Mean Elo of the players who played the move (0 if fewer than 10 games have one, as in Scid). */
    val averageElo: Int get() = if (eloCount >= 10) (eloSum / eloCount).toInt() else 0
    val averageYear: Int get() = if (yearCount > 0) ((yearSum + yearCount / 2) / yearCount).toInt() else 0
}

/** Result of [ScidDatabase.tree]: moves sorted by frequency, and the strongest games that reach the position. */
class TreeResult(val fen: String, val total: Long, val moves: List<TreeMove>, val bestGames: IntArray)

/** Header data of one game, as stored in the index file. */
data class GameHeader(
    val index: Int,
    val year: Int, val month: Int, val day: Int,     // 0 = unknown
    val white: String, val black: String,
    val event: String, val site: String, val round: String,
    val whiteElo: Int, val blackElo: Int,
    val result: Int,                                  // 0 none, 1 white wins, 2 black wins, 3 draw
    val plies: Int,
    val eco: String,                                  // "B12" or ""
    val flags: Int,
    val variationCount: Int, val commentCount: Int,
) {
    val deleted: Boolean get() = flags and FLAG_DELETED != 0
    /** The user flag of Scid, shown in the app as "favourite". */
    val favorite: Boolean get() = flags and (1 shl FLAG_USER_BIT) != 0
    val hasStartPosition: Boolean get() = flags and FLAG_START != 0
    val resultText: String get() = RESULT_TEXT[result and 3]
    val dateText: String
        get() = if (year == 0) "" else buildString {
            append(year)
            if (month != 0) { append('.'); append(month.toString().padStart(2, '0')) }
            if (month != 0 && day != 0) { append('.'); append(day.toString().padStart(2, '0')) }
        }

    companion object {
        const val FLAG_START = 1 shl 0
        const val FLAG_DELETED = 1 shl 3
        /** Flag numbers for [ScidDatabase.setFlag] (Scid IDX_FLAG_*). */
        const val FLAG_DELETED_BIT = 3
        const val FLAG_USER_BIT = 15
        private val RESULT_TEXT = arrayOf("*", "1-0", "0-1", "½-½")
    }
}

/**
 * One open Scid database (.si4 + .sg4 + .sn4). Several can be open at the same time.
 * All methods may be called from any thread; calls on one database run one after the other.
 * Call from a background dispatcher, not from the main thread.
 */
class ScidDatabase private constructor(private var handle: Long, val basePath: String, val readOnly: Boolean) : Closeable {

    val gameCount: Int get() = synchronized(this) { ScidNative.gameCount(handle) }

    val description: String get() = synchronized(this) { decodeText(ScidNative.description(handle)) }

    /** Header data of the games [first, first+count). Fewer are returned at the end of the database. */
    fun headers(first: Int, count: Int): List<GameHeader> {
        val raw = synchronized(this) { ScidNative.headers(handle, first, count) }
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val list = ArrayList<GameHeader>(count)
        while (buf.hasRemaining()) {
            val index = buf.int
            val date = buf.int
            val whiteElo = buf.short.toInt() and 0xFFFF
            val blackElo = buf.short.toInt() and 0xFFFF
            val result = buf.get().toInt() and 0xFF
            val vars = buf.get().toInt() and 0xFF
            val comments = buf.get().toInt() and 0xFF
            buf.get()
            val plies = buf.short.toInt() and 0xFFFF
            buf.short                                   // raw eco code, not needed (text follows)
            val flags = buf.int
            val white = readString(buf); val black = readString(buf)
            val event = readString(buf); val site = readString(buf); val round = readString(buf)
            val eco = readString(buf)
            list.add(
                GameHeader(
                    index, date ushr 9, (date ushr 5) and 15, date and 31,
                    white, black, event, site, round, whiteElo, blackElo, result, plies, eco, flags, vars, comments,
                )
            )
        }
        return list
    }

    /** The whole game as PGN text (tags, comments, variations). */
    fun gamePgn(index: Int): String = decodeText(synchronized(this) { ScidNative.gamePgn(handle, index) })

    /**
     * Saves a game given as PGN text. [index] < 0 appends a new game, otherwise that game is
     * replaced (its flags are kept). All files are up to date on disk when this returns.
     * The database must have been opened with readOnly = false.
     */
    fun saveGame(index: Int, pgn: String): SaveResult {
        val warnings = arrayOfNulls<ByteArray>(1)
        val number = synchronized(this) { ScidNative.saveGame(handle, index, pgn.toByteArray(Charsets.UTF_8), warnings) }
        return SaveResult(number, warnings[0]?.let { decodeText(it) } ?: "")
    }

    /**
     * Appends all games of a PGN file (as "import PGN file" of Scid vs PC does). Returns the number
     * of games added. May run long; [importProgress] and [cancelImport] work from other threads.
     */
    fun importPgn(pgnPath: String): SaveResult {
        val warnings = arrayOfNulls<ByteArray>(1)
        val h = synchronized(this) { handle }
        importing = true
        try {
            val n = synchronized(importLock) { ScidNative.importPgn(h, pgnPath.toByteArray(Charsets.UTF_8), warnings) }
            return SaveResult(n, warnings[0]?.let { decodeText(it) } ?: "")
        } finally {
            importing = false
        }
    }

    /** Progress of a running [importPgn], 0..1. */
    val importProgress: Double get() = if (importing) ScidNative.importProgress(handle) else 0.0
    fun cancelImport() { if (importing) ScidNative.cancelImport(handle) }

    @Volatile private var importing = false
    private val importLock = Any()

    /**
     * Opening tree: the moves played in the position [fen] in this database. Returns null if
     * [cancelTree] was called meanwhile. May take seconds in a large database (the first call
     * also loads the whole index into memory); results are cached by the core.
     */
    /**
     * Header search as "General search" of Scid vs PC (see Db::search in scid_api.h); [params] are
     * "key=value" lines. Only the games in [filter] are looked at (null = all): AND with the filter.
     */
    fun search(params: Map<String, String>, filter: IntArray?): IntArray {
        val text = params.filterValues { it.isNotEmpty() }.entries.joinToString("\n") { "${it.key}=${it.value}" }
        return synchronized(this) { ScidNative.search(handle, text.toByteArray(Charsets.UTF_8), filter) } ?: IntArray(0)
    }

    /** A name of the base for suggestions: how often it occurs and the player's highest Elo. */
    data class NameMatch(val name: String, val count: Int, val elo: Int)

    /** Names starting with [prefix] (case ignored), most frequent first. [type]: 0 player, 1 event, 2 site. */
    fun nameMatches(type: Int, prefix: String, max: Int = 12): List<NameMatch> {
        val raw = synchronized(this) { ScidNative.nameMatches(handle, type, prefix.toByteArray(Charsets.UTF_8), max) } ?: return emptyList()
        return decodeText(raw).lineSequence().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 3) null else NameMatch(f[1], f[0].toIntOrNull() ?: 0, f[2].toIntOrNull() ?: 0)
        }.toList()
    }

    fun tree(fen: String): TreeResult? {
        val h = synchronized(this) { handle }
        if (h == 0L) return null
        val raw = synchronized(importLock) {
            if (handle == 0L) return null
            treeRunning = true
            try { ScidNative.tree(h, fen.toByteArray(Charsets.UTF_8)) } finally { treeRunning = false }
        } ?: return null
        var total = 0L
        val moves = ArrayList<TreeMove>()
        var best = IntArray(0)
        for (line in String(raw, Charsets.US_ASCII).lineSequence()) {
            val p = line.split(' ')
            when (p[0]) {
                "T" -> total = p[1].toLong()
                "M" -> moves.add(TreeMove(p[1], p[2].toLong(), p[3].toLong(), p[4].toLong(), p[5].toLong(), p[6].toLong(),
                    p[7].toLong(), p[8].toLong(), p[9].toLong(), p[10].toInt(), p[11].toLong(), p[12].toInt()))
                "G" -> best = IntArray(p.size - 1) { p[it + 1].toInt() }
            }
        }
        return TreeResult(fen, total, moves, best)
    }

    val treeProgress: Double get() = if (treeRunning) ScidNative.treeProgress(handle) else 0.0

    /** Positions in the core's tree cache and its size (Scid vs PC: "Cache used: n / size"). */
    val treeCacheSize: Int get() = synchronized(importLock) { if (handle == 0L) 0 else ScidNative.treeCacheSize(handle) }
    val treeCacheMax: Int get() = 1000
    fun cancelTree() { if (treeRunning) ScidNative.cancelTree(handle) }
    @Volatile private var treeRunning = false

    /** Sets or clears a flag of a game, for example [GameHeader.FLAG_DELETED_BIT]. */
    fun setFlag(index: Int, flagBit: Int, on: Boolean) = synchronized(this) { ScidNative.setFlag(handle, index, flagBit, on) }

    override fun close() = synchronized(importLock) { synchronized(this) {
        if (handle != 0L) {
            val h = handle
            handle = 0
            ScidNative.close(h)
        }
    } }

    companion object {
        /** Creates a new empty database (three files). Fails if it already exists. */
        fun create(path: String) = ScidNative.create(path.toByteArray(Charsets.UTF_8))

        /** Opens a database. [path] may end in ".si4" or be the name without ending. */
        fun open(path: String, readOnly: Boolean = true): ScidDatabase {
            val base = path.removeSuffix(".si4").removeSuffix(".sg4").removeSuffix(".sn4")
            val handle = ScidNative.open(path.toByteArray(Charsets.UTF_8), readOnly)
            return ScidDatabase(handle, base, readOnly)
        }

        val coreVersion: String get() = ScidNative.coreVersion()

        /** Bytes of a text file -> text: UTF-8 if it is valid UTF-8, otherwise Latin-1/CP1252. */
        fun decode(bytes: ByteArray): String = decodeText(bytes)

        private val cp1252: Charset = Charset.forName("windows-1252")

        /** Texts in old databases are Latin-1/CP1252, in newer ones UTF-8. */
        internal fun decodeText(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): String {
            var ascii = true
            for (i in offset until offset + length) if (bytes[i] < 0) { ascii = false; break }
            if (ascii) return String(bytes, offset, length, Charsets.US_ASCII)
            return try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes, offset, length)).toString()
            } catch (e: CharacterCodingException) {
                String(bytes, offset, length, cp1252)
            }
        }

        private fun readString(buf: ByteBuffer): String {
            val n = buf.short.toInt() and 0xFFFF
            val s = decodeText(buf.array(), buf.arrayOffset() + buf.position(), n)
            buf.position(buf.position() + n)
            return s
        }
    }
}

/** The native functions (libscidjni.so). Use [ScidDatabase] instead of calling these directly. */
internal object ScidNative {
    init { System.loadLibrary("scidjni") }

    @JvmStatic external fun open(path: ByteArray, readOnly: Boolean): Long
    @JvmStatic external fun close(handle: Long)
    @JvmStatic external fun gameCount(handle: Long): Int
    @JvmStatic external fun description(handle: Long): ByteArray
    @JvmStatic external fun headers(handle: Long, first: Int, count: Int): ByteArray
    @JvmStatic external fun gamePgn(handle: Long, index: Int): ByteArray
    @JvmStatic external fun create(path: ByteArray)
    @JvmStatic external fun saveGame(handle: Long, index: Int, pgn: ByteArray, warningsOut: Array<ByteArray?>): Int
    @JvmStatic external fun importPgn(handle: Long, path: ByteArray, warningsOut: Array<ByteArray?>): Int
    @JvmStatic external fun importProgress(handle: Long): Double
    @JvmStatic external fun cancelImport(handle: Long)
    @JvmStatic external fun tree(handle: Long, fen: ByteArray): ByteArray?
    @JvmStatic external fun treeProgress(handle: Long): Double
    @JvmStatic external fun treeCacheSize(handle: Long): Int
    @JvmStatic external fun cancelTree(handle: Long)
    @JvmStatic external fun setFlag(handle: Long, index: Int, flag: Int, on: Boolean)
    @JvmStatic external fun search(handle: Long, params: ByteArray, filter: IntArray?): IntArray?
    @JvmStatic external fun nameMatches(handle: Long, type: Int, prefix: ByteArray, max: Int): ByteArray?
    @JvmStatic external fun coreVersion(): String
}
