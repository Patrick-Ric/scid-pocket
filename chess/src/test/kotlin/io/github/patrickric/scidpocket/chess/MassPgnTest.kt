package io.github.patrickric.scidpocket.chess

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Reads every game of the dump files in build/masstest/ (made by tools/masstest.sh from real
 * Scid databases) and checks: no warnings, and the main line has exactly as many half moves
 * as the Scid index says. Skipped when there are no dump files.
 */
class MassPgnTest {
    @Test fun allGamesOfTheDumps() {
        val files = File("build/masstest").listFiles { f -> f.name.endsWith(".txt") }?.sortedBy { it.name } ?: emptyList()
        assumeTrue("no dump files, run tools/masstest.sh", files.isNotEmpty())
        var games = 0
        val problems = ArrayList<String>()
        for (file in files) {
            var index = -1
            var plies = -1
            val pgn = StringBuilder()
            file.bufferedReader(Charsets.ISO_8859_1).useLines { lines ->
                for (line in lines) {
                    when {
                        index < 0 && line.startsWith("#") -> {
                            val parts = line.substring(1).split(' ')
                            index = parts[0].toInt(); plies = parts[1].toInt()
                        }
                        line == "=====" -> {
                            val g = PgnReader.read(pgn.toString())
                            games++
                            if (g.warnings.isNotEmpty()) problems.add("${file.name} #$index: ${g.warnings.first()}")
                            else if (g.mainLine().size != plies) problems.add("${file.name} #$index: ${g.mainLine().size} half moves read, index says $plies")
                            index = -1; pgn.setLength(0)
                        }
                        else -> pgn.append(line).append('\n')
                    }
                }
            }
        }
        println("MassPgnTest: $games games read from ${files.size} files, ${problems.size} problems")
        problems.take(20).forEach { println("  $it") }
        assertEquals("games with problems (first: ${problems.firstOrNull()})", 0, problems.size)
    }
}
