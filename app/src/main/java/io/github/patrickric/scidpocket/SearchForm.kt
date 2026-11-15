package io.github.patrickric.scidpocket

/**
 * The fields of the header search ("General search" of Scid vs PC, reduced; Patrick 15.11.):
 * players, ignore colours, Elo ranges, results, length in moves, date range, event.
 * Empty fields are not searched.
 */
data class SearchForm(
    val white: String = "", val black: String = "", val ignoreColors: Boolean = false,
    val wEloMin: String = "", val wEloMax: String = "", val bEloMin: String = "", val bEloMax: String = "",
    val whiteWins: Boolean = true, val draws: Boolean = true, val blackWins: Boolean = true, val noResult: Boolean = true,
    val movesMin: String = "", val movesMax: String = "",
    val dateMin: String = "", val dateMax: String = "",
    val event: String = "",
) {
    /** Parameters for ScidDatabase.search (keys of Db::search in scid_api.cpp). */
    fun params(): Map<String, String> {
        val p = LinkedHashMap<String, String>()
        p["white"] = white.trim()
        p["black"] = black.trim()
        if (ignoreColors) p["ignoreColors"] = "1"
        p["wEloMin"] = wEloMin.trim(); p["wEloMax"] = wEloMax.trim()
        p["bEloMin"] = bEloMin.trim(); p["bEloMax"] = bEloMax.trim()
        if (!(whiteWins && draws && blackWins && noResult)) {
            p["results"] = (if (whiteWins) "1" else "") + (if (draws) "=" else "") + (if (blackWins) "0" else "") + (if (noResult) "*" else "")
            if (p["results"]!!.isEmpty()) p["results"] = "-"          // nothing: no game matches
        }
        // moves -> half-moves: a game of n moves has 2n-1 or 2n half-moves
        movesMin.trim().toIntOrNull()?.let { p["hmMin"] = (2 * it - 1).coerceAtLeast(0).toString() }
        movesMax.trim().toIntOrNull()?.let { p["hmMax"] = (2 * it).toString() }
        // "1990" as start = 1990.00.00 (also games without month); as end = 1990.12.31
        p["dateMin"] = dateMin.trim()
        p["dateMax"] = dateMax.trim().let { if (it.isNotEmpty() && !it.contains('.')) "$it.12.31" else it }
        p["event"] = event.trim()
        return p
    }

    val isEmpty: Boolean get() = this == SearchForm()
}
