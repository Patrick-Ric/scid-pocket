package io.github.patrickric.scidpocket.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.BcEntry
import io.github.patrickric.scidpocket.BcGame
import io.github.patrickric.scidpocket.BcPlayer
import io.github.patrickric.scidpocket.BroadcastFeatures
import io.github.patrickric.scidpocket.R
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

private val LiveRed = Color(0xFFE53935)

/**
 * Lichess Broadcast (E24 point 3), laid out as in the Lichess app: the list of tournaments (live first,
 * then past ones), a tournament with its rounds and the games as small boards with clocks. A tap on a
 * game puts it on the board, where it is followed live. The menu ⋮ saves a round or the whole
 * tournament into a Scid database, as Scid vs PC imports PGN.
 */
@Composable
fun BroadcastScreen(vm: AppViewModel, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val b = vm.broadcast
    LaunchedEffect(Unit) { if (b.top == null) b.loadTop() }
    BackHandler(enabled = b.tour != null) { b.closeTour() }
    Column(modifier.fillMaxSize()) {
        val t = b.tour
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (t == null) MenuButton(onMenu)
            else IconButton(onClick = b::closeTour) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.bc_back)) }
            Text(
                t?.tour?.name ?: stringResource(R.string.tab_broadcast), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { if (t == null) b.loadTop() else b.round?.round?.id?.let(b::selectRound) }, enabled = !b.loading) {
                Icon(Icons.Filled.Refresh, stringResource(R.string.bc_refresh))
            }
            if (t != null) SaveMenu(vm)
        }
        if (b.loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
        b.error?.let { err ->
            Text(
                stringResource(R.string.bc_error, err), Modifier.fillMaxWidth().padding(16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
            )
        }
        if (t == null) TourList(vm) else RoundView(vm)
    }
}

// ---------------------------------------------------------------------------- list of tournaments

@Composable
private fun TourList(vm: AppViewModel) {
    val b = vm.broadcast
    val top = b.top ?: return
    // live rounds first, then the bigger events (tier), as the Lichess app sorts them
    val active = remember(top) { top.active.sortedWith(compareByDescending<BcEntry> { it.round?.ongoing == true }.thenByDescending { it.tour.tier }) }
    LazyColumn(Modifier.fillMaxSize()) {
        if (active.isNotEmpty()) item(key = "h-active") { SectionTitle(stringResource(R.string.bc_current)) }
        items(active, key = { "a:" + it.tour.id }) { e -> TourRow(e) { b.openTour(e) } }
        if (b.past.isNotEmpty()) item(key = "h-past") { SectionTitle(stringResource(R.string.bc_past)) }
        items(b.past, key = { "p:" + it.tour.id }) { e -> TourRow(e) { b.openTour(e) } }
        if (b.hasMore) item(key = "more") {
            OutlinedButton(onClick = b::loadMorePast, enabled = !b.loading, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.bc_more))
            }
        }
    }
}

@Composable
private fun TourRow(e: BcEntry, onClick: () -> Unit) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(e.tour.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val r = e.round
            if (r?.ongoing == true) LiveMark()
            val line = listOfNotNull(
                r?.name,
                r?.startsAt?.takeIf { it > 0 && r.ongoing != true }?.let { dateText(it) },
            ).joinToString("  ·  ")
            Text(line, style = MaterialTheme.typography.bodySmall, color = if (r?.ongoing == true) LiveRed else dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val info = listOf(e.tour.location, e.tour.timeControl, e.tour.players).filter { it.isNotBlank() }.joinToString("  ·  ")
        if (info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider()
}

@Composable
private fun LiveMark() {
    Box(Modifier.padding(end = 6.dp).size(8.dp).background(LiveRed, CircleShape))
}

private fun dateText(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

// ---------------------------------------------------------------------------- a tournament: rounds and games

@Composable
private fun RoundView(vm: AppViewModel) {
    val b = vm.broadcast
    val t = b.tour ?: return
    val r = b.round
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    // positions and clocks of a running round are fetched again every 10 s while the list is shown
    LaunchedEffect(r?.round?.id, b.roundLive) {
        while (b.roundLive) { delay(BroadcastFeatures.LIVE_INTERVAL_MS); b.refreshRound() }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        var choose by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { choose = true }, enabled = t.rounds.isNotEmpty()) {
                if (r?.round?.ongoing == true) LiveMark()
                Text((r?.round?.name ?: stringResource(R.string.bc_rounds)) + " ▾", style = MaterialTheme.typography.labelLarge)
            }
            DropdownMenu(expanded = choose, onDismissRequest = { choose = false }) {
                for (round in t.rounds) {
                    DropdownMenuItem(
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (round.ongoing) LiveMark()
                                Text((if (round.id == r?.round?.id) "● " else "○ ") + round.name)
                                if (round.startsAt > 0) Text("  " + dateText(round.startsAt), style = MaterialTheme.typography.bodySmall, color = dim)
                            }
                        },
                        onClick = { choose = false; b.selectRound(round.id) },
                    )
                }
            }
        }
        val info = listOf(t.tour.format, t.tour.timeControl, t.tour.location).filter { it.isNotBlank() }.joinToString("  ·  ")
        Text(info, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider()
    val games = r?.games ?: return
    if (games.isEmpty()) {
        Text(stringResource(R.string.bc_no_games), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = dim)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(games, key = { it.id }) { g -> GameRow(g, followed = b.liveGame?.second == g.id) { b.openGame(g) } }
    }
}

@Composable
private fun GameRow(g: BcGame, followed: Boolean, onClick: () -> Unit) {
    val whiteToMove = g.fen.split(' ').getOrNull(1) != "b"
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .background(if (followed) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniBoard(g.fen, g.lastMove, Modifier.width(84.dp))
        Column(Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Black on top, as on the small board
            PlayerLine(g.black, toMove = g.running && !whiteToMove, score = resultFor(g.status, white = false))
            PlayerLine(g.white, toMove = g.running && whiteToMove, score = resultFor(g.status, white = true))
            if (g.running) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveMark()
                    Text(stringResource(R.string.bc_running), style = MaterialTheme.typography.labelSmall, color = LiveRed)
                }
            }
        }
    }
    HorizontalDivider()
}

/** "1", "0", "½" for a finished game, from the side of one player. */
private fun resultFor(status: String, white: Boolean): String? = when (status) {
    "1-0" -> if (white) "1" else "0"
    "0-1" -> if (white) "0" else "1"
    "½-½", "1/2-1/2" -> "½"
    else -> null
}

@Composable
private fun PlayerLine(p: BcPlayer, toMove: Boolean, score: String?) {
    // name and rating on the left, result or clock on the right edge (as the Lichess app); before
    // 20.11. the result stood right after the rating ("2704" + "1" read as "27041")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (p.title.isNotEmpty()) {
                Text(p.title + " ", style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE6A23C), fontWeight = FontWeight.Bold)
            }
            Text(p.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.rating > 0) Text(" " + p.rating, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        when {
            score != null -> Text(
                score, Modifier.padding(start = 8.dp).width(28.dp), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
            p.clockMs >= 0 -> Text(
                clockText(p.clockMs), Modifier.padding(start = 8.dp)
                    .background(if (toMove) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = 4.dp),
                style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace,
                fontWeight = if (toMove) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

private fun clockText(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format("%d:%02d", s / 60, s % 60)
}

// ---------------------------------------------------------------------------- saving

/** Menu ⋮: the round or the whole tournament into the open database or into a new one. */
@Composable
private fun SaveMenu(vm: AppViewModel) {
    val b = vm.broadcast
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.bc_menu)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val base = vm.dbPath?.let { baseLabel(it) }
            @Composable
            fun item(text: String, enabled: Boolean = true, action: () -> Unit) =
                DropdownMenuItem(text = { Text(text) }, enabled = enabled && !b.loading && !vm.busy, onClick = { open = false; action() })
            val roundName = b.round?.round?.name ?: ""
            if (base != null) item(stringResource(R.string.bc_round_into, roundName, base), enabled = b.round != null) { b.save(wholeTour = false, intoOpen = true) }
            item(stringResource(R.string.bc_round_new, roundName), enabled = b.round != null) { b.save(wholeTour = false, intoOpen = false) }
            HorizontalDivider()
            if (base != null) item(stringResource(R.string.bc_tour_into, base)) { b.save(wholeTour = true, intoOpen = true) }
            item(stringResource(R.string.bc_tour_new)) { b.save(wholeTour = true, intoOpen = false) }
            Text(
                stringResource(R.string.bc_save_hint), Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(260.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
