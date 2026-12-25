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

    /** Search at Lichess (Scid vs Qt "Suchen"): the query and its tournaments; null = the normal list. */
    var searchQuery: String? by mutableStateOf(null)
        private set
    var found: List<BcEntry> by mutableStateOf(emptyList())
        private set
    private var foundNext: Int? = null
    val hasMoreFound: Boolean get() = foundNext != null

    /** What the open tournament shows: the games of a round, or the players (Scid vs Qt "Spieler"). */
    var showPlayers by mutableStateOf(false)
        private set
    /** Player list of the open tournament, by rank; null = not loaded. */
    var players: List<BcStanding>? by mutableStateOf(null)
        private set
    /** The player whose games are shown in the player view, with his games; null = the list. */
    var player: Pair<BcStanding, List<BcPlayerGame>>? by mutableStateOf(null)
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

    fun search(query: String) {
        val q = query.trim()
        if (q.isEmpty()) { clearSearch(); return }
        searchQuery = q
        found = emptyList()
        foundNext = null
        run({ BroadcastClient.search(q, 1) }) { t ->
            if (searchQuery != q) return@run
            found = t.past
            foundNext = t.nextPage
        }
    }

    fun loadMoreFound() {
        val q = searchQuery ?: return
        val page = foundNext ?: return
        run({ BroadcastClient.search(q, page) }) { t ->
            if (searchQuery != q) return@run
            found = found + t.past
            foundNext = t.nextPage
        }
    }

    fun clearSearch() { searchQuery = null; found = emptyList(); foundNext = null }

    /** The search covers the program window (not the status bar) while open (Patrick 25.12.). */
    var searchOpen by mutableStateOf(false)
        private set

    fun openSearch() { searchOpen = true }
    fun closeSearch() { searchOpen = false }

    /**
     * Which tournaments the list shows (tabs "Current" / "Past", Patrick 25.12.): each can be switched on and off,
     * both on = everything (the start). The last one that is on cannot be switched off (Patrick: an empty list
     * would puzzle beginners); [toggleCurrent]/[togglePast] then answer false and the screen says why.
     */
    var showCurrent by mutableStateOf(true)
        private set
    var showPast by mutableStateOf(true)
        private set

    fun toggleCurrent(): Boolean {
        if (showCurrent && !showPast) return false
        showCurrent = !showCurrent
        return true
    }

    fun togglePast(): Boolean {
        if (showPast && !showCurrent) return false
        showPast = !showPast
        return true
    }

    /**
     * Results while typing: Lichess finds only whole words ("Carlsen" yes, "Carlse" no; tried 25.12.), so the
     * tournaments already loaded that contain [query] anywhere (name, players, place) come first, at once,
     * then those Lichess found for the whole query (without repeats).
     */
    fun searchResults(query: String): List<BcEntry> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val local = ((top?.active ?: emptyList()) + past).filter { e ->
            e.tour.name.contains(q, true) || e.tour.players.contains(q, true) || e.tour.location.contains(q, true)
        }
        val server = if (searchQuery.equals(q, true)) found else emptyList()
        return (local + server).distinctBy { it.tour.id }
    }

    fun openTour(entry: BcEntry) = openTour(entry.tour, entry.round?.id)

    /** Another part of the same tournament group ("Open B"). */
    fun openGroupTour(id: String) {
        val t = tour?.tour ?: return
        openTour(t.copy(id = id, name = tour?.group?.firstOrNull { it.id == id }?.name ?: t.name), null)
    }

    private fun openTour(t0: BcTour, roundId: String?) {
        tour = BcTourData(t0, emptyList(), roundId)
        round = null
        players = null
        player = null
        run({
            val t = BroadcastClient.tour(t0.id)
            val id = roundId ?: t.defaultRoundId ?: t.rounds.lastOrNull { it.ongoing || it.finished }?.id ?: t.rounds.firstOrNull()?.id
            t to id?.let { BroadcastClient.round(it) }
        }) { (t, r) ->
            if (tour?.tour?.id != t0.id) return@run
            tour = t
            round = r
            if (showPlayers) loadPlayers()
        }
    }

    /** Games of the round or player list (Scid vs Qt). */
    fun changeShowPlayers(on: Boolean) {
        showPlayers = on
        if (on && players == null) loadPlayers()
    }

    fun loadPlayers() {
        val id = tour?.tour?.id ?: return
        run({ BroadcastClient.players(id) }) { if (tour?.tour?.id == id) players = it }
    }

    fun openPlayer(p: BcStanding) {
        val id = tour?.tour?.id ?: return
        run({ BroadcastClient.playerGames(id, p.playerId) }) { (who, games) ->
            if (tour?.tour?.id != id) return@run
            // the answer may lack the rank, performance or rating change (seen 25.12.: TCEC): keep what the list knew
            player = (
                if (who.name.isEmpty()) p
                else who.copy(
                    rank = if (who.rank > 0) who.rank else p.rank,
                    performance = if (who.performance != Int.MIN_VALUE) who.performance else p.performance,
                    ratingDiff = if (who.ratingDiff != Int.MIN_VALUE) who.ratingDiff else p.ratingDiff,
                )
                ) to games
        }
    }

    fun closePlayer() { player = null }

    fun selectRound(id: String) = run({ BroadcastClient.round(id) }) { round = it }

    fun closeTour() { tour = null; round = null; players = null; player = null }

    /** Back one step: player -> player list, tournament -> list, search -> list. False = nothing to go back to. */
    fun back(): Boolean = when {
        player != null -> { player = null; true }
        tour != null -> { closeTour(); true }
        searchQuery != null -> { clearSearch(); true }
        else -> false
    }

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
        openGame(r.round.id, game.id)
    }

    /** Loads a game by its round (study) and game (chapter) id, as from the games of a player (Scid vs Qt). */
    fun openGame(roundId: String, gameId: String) {
        run({ PgnReader.read(BroadcastClient.gamePgn(roundId, gameId)) }) { tree ->
            vm.showBroadcastGame(tree) {
                liveGame = roundId to gameId
                follow(roundId, gameId)
            }
        }
    }

    /** For the picture tests: shows answers read from files, without the network. */
    internal fun showForTest(top: BcTop?, tour: BcTourData?, round: BcRoundData?, players: List<BcStanding>? = null, player: Pair<BcStanding, List<BcPlayerGame>>? = null, showPlayers: Boolean = false) {
        this.top = top; this.past = top?.past ?: emptyList(); nextPage = top?.nextPage
        this.tour = tour; this.round = round; this.players = players; this.player = player; this.showPlayers = showPlayers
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
    private var busyCount = 0

    private fun <T> run(fetch: () -> T, apply: (T) -> Unit) {
        busyCount++
        loading = true
        error = null
        scope.launch {
            try {
                apply(withContext(Dispatchers.IO) { fetch() })
            } catch (e: Exception) {
                Log.w(TAG, "broadcast", e)
                error = e.message ?: e.toString()
            } finally {
                // one request may start the next (tournament, then its players): busy until the last ends
                loading = --busyCount > 0
            }
        }
    }

    companion object {
        private const val TAG = "Broadcast"
        const val LIVE_INTERVAL_MS = 10_000L
    }
}
