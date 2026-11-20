package io.github.patrickric.scidpocket

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.patrickric.scidpocket.chess.PgnReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lichess Broadcast (E24 point 3) as in the Lichess app: list of tournaments, rounds, games with
 * their positions and clocks, a game followed live on the board, and saving a round or a whole
 * tournament into a Scid database (the open one, or a new one) as Scid vs PC imports PGN.
 */
class BroadcastFeatures(private val vm: AppViewModel, private val scope: CoroutineScope) {
    var top: BcTop? by mutableStateOf(null)
        private set
    var past: List<BcEntry> by mutableStateOf(emptyList())
        private set
    private var nextPage: Int? = null
    val hasMore: Boolean get() = nextPage != null

    var loading by mutableStateOf(false)
        private set

    /** Problem with the connection, for the screen. */
    var error: String? by mutableStateOf(null)
        private set

    var tour: BcTourData? by mutableStateOf(null)
        private set
    var round: BcRoundData? by mutableStateOf(null)
        private set

    /** The game followed on the board: round id and game id, or null. */
    var liveGame: Pair<String, String>? by mutableStateOf(null)
        private set

    // ------------------------------------------------------------------ list, tournament, round

    fun loadTop() {
        if (loading) return
        run({ BroadcastClient.top(1) }) { t ->
            top = t
            past = t.past
            nextPage = t.nextPage
        }
    }

    fun loadMorePast() {
        val page = nextPage ?: return
        run({ BroadcastClient.top(page) }) { t ->
            past = past + t.past
            nextPage = t.nextPage
        }
    }

    fun openTour(entry: BcEntry) {
        tour = BcTourData(entry.tour, emptyList(), entry.round?.id)
        round = null
        run({
            val t = BroadcastClient.tour(entry.tour.id)
            val id = entry.round?.id ?: t.defaultRoundId ?: t.rounds.lastOrNull { it.ongoing || it.finished }?.id ?: t.rounds.firstOrNull()?.id
            t to id?.let { BroadcastClient.round(it) }
        }) { (t, r) ->
            if (tour?.tour?.id != t.tour.id) return@run
            tour = t
            round = r
        }
    }

    fun selectRound(id: String) = run({ BroadcastClient.round(id) }) { round = it }

    fun closeTour() { tour = null; round = null }

    /** Reloads the games of the shown round (positions, clocks); quietly, without the busy mark. */
    suspend fun refreshRound() {
        val id = round?.round?.id ?: return
        try {
            val r = withContext(Dispatchers.IO) { BroadcastClient.round(id) }
            if (round?.round?.id == id) round = r
        } catch (e: Exception) {
            Log.i(TAG, "broadcast refresh: $e")
        }
    }

    /** True while the shown round has games that are still being played. */
    val roundLive: Boolean get() = round?.let { r -> r.round.ongoing || r.games.any { it.running } && !r.round.finished } ?: false

    // ------------------------------------------------------------------ a game on the board

    private var liveJob: Job? = null

    /** Loads [game] of the shown round onto the board; while it runs, it is followed live. */
    fun openGame(game: BcGame) {
        val r = round ?: return
        val roundId = r.round.id
        run({ PgnReader.read(BroadcastClient.gamePgn(roundId, game.id)) }) { tree ->
            vm.showBroadcastGame(tree) {
                liveGame = roundId to game.id
                follow(roundId, game.id)
            }
        }
    }

    /** Fetches the game every 10 s while it is on the board and not finished. */
    private fun follow(roundId: String, gameId: String) {
        liveJob?.cancel()
        liveJob = scope.launch {
            while (isActive && liveGame == (roundId to gameId)) {
                delay(LIVE_INTERVAL_MS)
                if (liveGame != (roundId to gameId)) break
                if (vm.game.header("Result").let { it.isNotEmpty() && it != "*" }) break
                try {
                    val pgn = withContext(Dispatchers.IO) { BroadcastClient.gamePgn(roundId, gameId) }
                    val tree = PgnReader.read(pgn)
                    if (liveGame == (roundId to gameId)) vm.updateBroadcastGame(tree)
                } catch (e: Exception) {
                    Log.i(TAG, "broadcast live: $e")
                }
            }
        }
    }

    /** Another game was loaded onto the board: stop following. */
    fun stopFollowing() {
        liveJob?.cancel()
        liveGame = null
    }

    // ------------------------------------------------------------------ saving

    /**
     * Saves the shown round ([wholeTour] = all rounds of the tournament) into the open database
     * ([intoOpen]) or into a new one named after the tournament.
     */
    fun save(wholeTour: Boolean, intoOpen: Boolean) {
        val t = tour ?: return
        val r = round
        val name = (t.tour.name + if (wholeTour || r == null) "" else " " + r.round.name)
            .replace(Regex("[^\\p{L}\\p{N} ._-]+"), " ").trim().replace(Regex("\\s+"), " ").take(80).trim().ifEmpty { "broadcast" }
            // blanks instead of "_" (20.11.): the name of the base reads like the tournament
        val file = File(vm.getApplication<Application>().cacheDir, "incoming").apply { mkdirs() }.let { File(it, "$name.pgn") }
        run({
            val pgn = if (wholeTour || r == null) BroadcastClient.tourPgn(t.tour.id) else BroadcastClient.roundPgn(r.round.id)
            file.writeText(pgn)
        }) { if (intoOpen) vm.appendPgnToOpen(file) else vm.importPgn(file) }
    }

    /** Runs [fetch] in the background with the busy mark, then [apply] on the main thread; problems go to [error]. */
    private fun <T> run(fetch: () -> T, apply: (T) -> Unit) {
        loading = true
        error = null
        scope.launch {
            try {
                apply(withContext(Dispatchers.IO) { fetch() })
            } catch (e: Exception) {
                Log.w(TAG, "broadcast", e)
                error = e.message ?: e.toString()
            } finally {
                loading = false
            }
        }
    }

    companion object {
        private const val TAG = "Broadcast"
        const val LIVE_INTERVAL_MS = 10_000L
    }
}
