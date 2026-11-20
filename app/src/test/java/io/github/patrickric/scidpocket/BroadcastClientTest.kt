package io.github.patrickric.scidpocket

import io.github.patrickric.scidpocket.chess.PgnReader
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Answers of the Lichess Broadcast API as they came on 20.11.2026 (src/test/resources/broadcast):
 * the list, the round "Game 13 | Rapid" of the Total Chess finals, and the game Nepomniachtchi – Le.
 */
@RunWith(RobolectricTestRunner::class)
class BroadcastClientTest {
    private fun res(name: String) = javaClass.getResource("/broadcast/$name")!!.readText()

    @Test fun listRoundAndGame() {
        val top = JSONObject(res("top.json"))
        val active = top.getJSONArray("active")
        val entries = (0 until active.length()).map { BroadcastClient.entry(active.getJSONObject(it)) }
        val total = entries.first { it.tour.name.startsWith("Total Chess") }
        assertEquals("Game 13 | Rapid", total.round!!.name)
        assertEquals("uPzgotMQ", total.round!!.id)
        assertTrue(total.tour.location, total.tour.location.contains("Budapest"))

        val o = JSONObject(res("round.json"))
        val games = (0 until o.getJSONArray("games").length()).map { BroadcastClient.game(o.getJSONArray("games").getJSONObject(it)) }
        val g = games.first { it.id == "BWpspu3g" }
        assertEquals("Nepomniachtchi, Ian", g.white.name)
        assertEquals("Le, Quang Liem", g.black.name)
        assertEquals("GM", g.white.title)
        assertEquals(2748, g.white.rating)
        assertEquals("f8f6", g.lastMove)
        // clocks come in centiseconds
        assertTrue(g.white.clockMs > 0 && g.white.clockMs % 10 == 0L)
        assertEquals(BroadcastClient.round(o.getJSONObject("round")).id, "uPzgotMQ")

        val tree = PgnReader.read(res("game.pgn"))
        assertEquals("0-1", tree.header("Result"))
        assertEquals("Nepomniachtchi, Ian", tree.header("White"))
        // 47...Rf6 is the last move of the game in the PGN
        var n = tree.root
        while (true) n = n.mainChild ?: break
        assertEquals("Rf6", n.san)
    }
}
