package io.github.patrickric.scidpocket.chess

import org.petero.droidfish.book.PolyglotHash
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO
import org.petero.droidfish.gamelogic.UndoInfo
import java.io.File
import java.nio.ByteBuffer

/**
 * Makes a Polyglot book smaller (Patrick 20.11.2026, for the books of Rodent IV): only moves with
 * a weight of at least [minWeight], and only in positions up to [maxPlies] half moves from the
 * start. The depth of a position is found by walking the book from the start position along all
 * its moves (also the weak ones), so that the replies stay when the opponent leaves the main
 * lines. The order of the file (keys rising, unsigned) stays as it is.
 */
object BookPrune {
    class Result(val entriesIn: Int, val entriesOut: Int, val positions: Int)

    fun prune(input: File, output: File, minWeight: Int, maxPlies: Int): Result {
        val data = input.readBytes()
        val n = data.size / 16
        val buf = ByteBuffer.wrap(data)
        // first entry of every key
        val first = HashMap<Long, Int>()
        for (i in n - 1 downTo 0) first[buf.getLong(i * 16)] = i
        val keep = BooleanArray(n)
        val seen = HashSet<Long>()
        var level = listOf(TextIO.readFEN(TextIO.startPosFEN))
        seen.add(PolyglotHash.getHashKey(level[0]))
        for (ply in 0 until maxPlies) {
            val next = ArrayList<Position>()
            for (pos in level) {
                val key = PolyglotHash.getHashKey(pos)
                var i = first[key] ?: continue
                val legal = MoveGen.instance.legalMoves(Position(pos))
                while (i < n && buf.getLong(i * 16) == key) {
                    val bits = buf.getShort(i * 16 + 8).toInt() and 0xffff
                    val weight = buf.getShort(i * 16 + 10).toInt() and 0xffff
                    val move = PolyglotBook.decodeMove(bits, pos)
                    if (legal.any { it == move }) {
                        if (weight >= minWeight) keep[i] = true
                        if (ply + 1 < maxPlies) {
                            val child = Position(pos)
                            child.makeMove(move, UndoInfo())
                            if (seen.add(PolyglotHash.getHashKey(child))) next.add(child)
                        }
                    }
                    i++
                }
            }
            level = next
        }
        output.outputStream().buffered().use { out -> for (i in 0 until n) if (keep[i]) out.write(data, i * 16, 16) }
        return Result(n, keep.count { it }, seen.size)
    }

    /** gradle :chess:pruneBooks --args="<min weight> <max plies> <in dir> <out dir>": every .bin below <in dir>. */
    @JvmStatic
    fun main(args: Array<String>) {
        val minWeight = args[0].toInt()
        val maxPlies = args[1].toInt()
        val inDir = File(args[2])
        val outDir = File(args[3])
        var before = 0L
        var after = 0L
        for (f in inDir.walkTopDown().filter { it.isFile && it.name.endsWith(".bin") }.sortedBy { it.path }) {
            val out = File(outDir, f.relativeTo(inDir).path).also { it.parentFile.mkdirs() }
            val r = prune(f, out, minWeight, maxPlies)
            before += f.length(); after += out.length()
            println("%-40s %9d -> %7d Eintraege".format(f.relativeTo(inDir).path, r.entriesIn, r.entriesOut))
        }
        println("zusammen %.1f MB -> %.2f MB".format(before / 1e6, after / 1e6))
    }
}
