package io.github.patrickric.scidpocket.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.BcEntry
import io.github.patrickric.scidpocket.BcGame
import io.github.patrickric.scidpocket.BcPlayer
import io.github.patrickric.scidpocket.BroadcastFeatures
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.UiMessage
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

private val LiveRed = Color(0xFFE53935)
private val TitleGold = Color(0xFFE6A23C)

/**
 * Lichess Broadcast (E24 point 3), laid out as in the Lichess app: the list of tournaments (live first,
 * then past ones), a tournament with its rounds and the games as small boards with clocks. A tap on a
 * game puts it on the board, where it is followed live. The menu ⋮ saves a round or the whole
 * tournament into a Scid database, as Scid vs PC imports PGN. From Scid vs Qt (cloudbroadcast.cpp):
 * search at Lichess, the parts of a tournament group, the players with the standings and the games
 * of a player. The same views are the panel "Broadcast" below the board ([BroadcastPanel]).
 */
@Composable
fun BroadcastScreen(vm: AppViewModel, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val b = vm.broadcast
    LaunchedEffect(Unit) { if (b.top == null) b.loadTop() }
    BackHandler(enabled = b.tour != null || b.searchQuery != null) { b.back() }
    Column(modifier.fillMaxSize()) {
        BroadcastHead(vm, compact = false, onMenu = onMenu)
        BroadcastBody(vm, compact = false)
    }
}

/**
 * The panel "Broadcast" below the board, right below "Cloud" (Patrick 25.12.; Scid vs Qt has the
 * broadcasts in the menu Cloud): the same list, rounds, players and games as the side menu
 * "Broadcasts", only tighter, so that the board above shows the game that is followed live.
 */
@Composable
fun BroadcastPanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    val b = vm.broadcast
    LaunchedEffect(Unit) { if (b.top == null && !b.loading) b.loadTop() }
    Column(modifier.fillMaxSize()) {
        BroadcastHead(vm, compact = true, onMenu = null)
        BroadcastBody(vm, compact = true)
    }
}

@Composable
private fun BroadcastHead(vm: AppViewModel, compact: Boolean, onMenu: (() -> Unit)?) {
    val b = vm.broadcast
    val t = b.tour
    val who = b.player?.first
    val btn = if (compact) Modifier.size(36.dp) else Modifier
    val list = who == null && t == null && b.searchQuery == null
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!list) {
            IconButton(onClick = { b.back() }, btn) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.bc_back)) }
        } else if (onMenu != null) MenuButton(onMenu)
        else Spacer(Modifier.width(12.dp))
        Text(
            when {
                who != null -> who.name
                t != null -> t.tour.name
                b.searchQuery != null -> stringResource(R.string.bc_found, b.searchQuery ?: "")
                else -> stringResource(R.string.tab_broadcast)
            },
            // in the panel the tabs stand next to the title (Patrick 25.12.: the free space there)
            if (list && compact) Modifier else Modifier.weight(1f),
            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis,
        )
        if (list && compact) {
            Spacer(Modifier.width(8.dp))
            ListTabs(vm, Modifier.weight(1f))
        }
        if (t == null) {
            IconButton(onClick = { b.openSearch() }, btn) { Icon(Icons.Filled.Search, stringResource(R.string.bc_search)) }
        }
        IconButton(
            onClick = {
                when {
                    who != null -> b.openPlayer(who)
                    t != null && b.showPlayers -> b.loadPlayers()
                    t != null -> b.round?.round?.id?.let(b::selectRound)
                    b.searchQuery != null -> b.search(b.searchQuery ?: "")
                    else -> b.loadTop()
                }
            },
            btn, enabled = !b.loading,
        ) { Icon(Icons.Filled.Refresh, stringResource(R.string.bc_refresh)) }
        if (t != null) SaveMenu(vm, btn)
    }
    // the side menu screen has no room next to the title: the tabs get their own line
    if (list && !compact) ListTabs(vm, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 4.dp))
    if (b.loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
    b.error?.let { err ->
        Text(
            stringResource(R.string.bc_error, err), Modifier.fillMaxWidth().padding(if (compact) 8.dp else 16.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
        )
    }
}

/** Tabs "Current" / "Past": which tournaments the list shows, both on = all; one always stays on (Patrick 25.12.). */
@Composable
private fun ListTabs(vm: AppViewModel, modifier: Modifier = Modifier) {
    val b = vm.broadcast
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((past, name) in listOf(false to R.string.bc_tab_current, true to R.string.bc_tab_past)) {
            val on = if (past) b.showPast else b.showCurrent
            Text(
                stringResource(name),
                Modifier.background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(50))
                    .clickable {
                        val ok = if (past) b.togglePast() else b.toggleCurrent()
                        if (!ok) vm.message = UiMessage(R.string.bc_tab_last)
                    }
                    .semantics { selected = on }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelLarge,
                color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
        }
    }
}

/**
 * Search over the whole program window (Patrick 25.12.: in the panel the keyboard covered the results; the
 * status bar with the time stays visible): field on top, results below, the keyboard pushes the list up.
 * Results come while typing: the loaded tournaments at once, Lichess (whole words only) after a short pause.
 * A tap opens the tournament and closes the search. Drawn by AppRoot above the screen when open.
 */
@Composable
fun BroadcastSearch(vm: AppViewModel, padding: PaddingValues) {
    val b = vm.broadcast
    var text by remember { mutableStateOf(b.searchQuery ?: "") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // ask Lichess only when the typing pauses (429 otherwise); the loaded list is searched at once
    LaunchedEffect(text) {
        delay(400)
        if (text.trim().length >= 2) b.search(text) else b.clearSearch()
    }
    val close = {
        if (text.isBlank()) b.clearSearch()
        b.closeSearch()
    }
    BackHandler(onBack = close)
    Surface(Modifier.fillMaxSize().padding(padding)) {
        Column(Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.bc_close_search)) }
                OutlinedTextField(
                    text, { text = it },
                    Modifier.weight(1f).padding(vertical = 4.dp).focusRequester(focus),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.bc_search_hint)) },
                    trailingIcon = {
                        if (text.isNotEmpty()) IconButton(onClick = { text = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.bc_close_search)) }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (text.isNotBlank()) b.search(text) }),
                )
                Spacer(Modifier.width(8.dp))
            }
            if (b.loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
            val results = b.searchResults(text)
            LazyColumn(Modifier.fillMaxSize()) {
                // the hint first: as the top item it keeps the list at the top when Lichess's results come in
                item(key = "hint") {
                    Text(
                        if (results.isEmpty() && text.trim().length >= 2 && !b.loading) stringResource(R.string.bc_nothing_found) + " " + stringResource(R.string.bc_search_words)
                        else stringResource(R.string.bc_search_words),
                        Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider()
                }
                items(results, key = { "s:" + it.tour.id }) { e -> TourRow(e, compact = true) { b.closeSearch(); b.openTour(e) } }
                if (text.trim().length >= 2 && b.hasMoreFound && b.searchQuery.equals(text.trim(), true)) item(key = "more") {
                    OutlinedButton(onClick = b::loadMoreFound, enabled = !b.loading, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(stringResource(R.string.bc_more))
                    }
                }
            }
        }
    }
}

@Composable
private fun BroadcastBody(vm: AppViewModel, compact: Boolean) {
    val b = vm.broadcast
    when {
        b.tour != null -> RoundView(vm, compact)
        b.searchQuery != null -> FoundList(vm, compact)
        else -> TourList(vm, compact)
    }
}

// ---------------------------------------------------------------------------- list of tournaments

@Composable
private fun TourList(vm: AppViewModel, compact: Boolean) {
    val b = vm.broadcast
    val top = b.top ?: return
    // live rounds first, then the bigger events (tier), as the Lichess app sorts them
    val active = remember(top) { top.active.sortedWith(compareByDescending<BcEntry> { it.round?.ongoing == true }.thenByDescending { it.tour.tier }) }
    val both = b.showCurrent && b.showPast
    // after switching a tab the list starts at the top: otherwise it kept its place and the part that came in
    // stood above the visible rows, as if the tap had done nothing (G30 25.12.)
    val state = rememberLazyListState()
    LaunchedEffect(b.showCurrent, b.showPast) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state) {
        if (b.showCurrent) {
            // with both tabs on, the parts get their titles again
            if (both) item(key = "h-active") { SectionTitle(stringResource(R.string.bc_current)) }
            if (active.isEmpty()) item(key = "none") {
                Text(stringResource(R.string.bc_none_current), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(active, key = { "a:" + it.tour.id }) { e -> TourRow(e, compact) { b.openTour(e) } }
        }
        if (b.showPast) {
            if (both && b.past.isNotEmpty()) item(key = "h-past") { SectionTitle(stringResource(R.string.bc_past)) }
            items(b.past, key = { "p:" + it.tour.id }) { e -> TourRow(e, compact) { b.openTour(e) } }
            if (b.hasMore) item(key = "more") {
                OutlinedButton(onClick = b::loadMorePast, enabled = !b.loading, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.bc_more))
                }
            }
        }
    }
}

/** Tournaments found at Lichess, with "Load more" for the next page. */
@Composable
private fun FoundList(vm: AppViewModel, compact: Boolean) {
    val b = vm.broadcast
    val results = b.searchResults(b.searchQuery ?: "")
    if (results.isEmpty()) {
        if (!b.loading && b.error == null) {
            Text(stringResource(R.string.bc_nothing_found), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(results, key = { "f:" + it.tour.id }) { e -> TourRow(e, compact) { b.openTour(e) } }
        if (b.hasMoreFound) item(key = "more") {
            OutlinedButton(onClick = b::loadMoreFound, enabled = !b.loading, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(R.string.bc_more))
            }
        }
    }
}

@Composable
private fun TourRow(e: BcEntry, compact: Boolean, onClick: () -> Unit) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 6.dp else 10.dp)) {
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
private fun RoundView(vm: AppViewModel, compact: Boolean) {
    val b = vm.broadcast
    val t = b.tour ?: return
    val r = b.round
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    // positions and clocks of a running round are fetched again every 10 s while the list is shown
    LaunchedEffect(r?.round?.id, b.roundLive) {
        while (b.roundLive) { delay(BroadcastFeatures.LIVE_INTERVAL_MS); b.refreshRound() }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = if (compact) 4.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
        var choose by remember { mutableStateOf(false) }
        Box {
            TextButton(onClick = { choose = true }, enabled = t.rounds.isNotEmpty() || t.group.size > 1) {
                if (r?.round?.ongoing == true) LiveMark()
                Text((r?.round?.name ?: stringResource(R.string.bc_rounds)) + " ▾", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                        onClick = { choose = false; b.changeShowPlayers(false); b.selectRound(round.id) },
                    )
                }
                // the other parts of the event ("Open A", "Open B"), as the groups of Scid vs Qt
                if (t.group.size > 1) {
                    HorizontalDivider()
                    Text(
                        stringResource(R.string.bc_parts), Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    for (part in t.group) {
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (part.live) LiveMark()
                                    Text((if (part.id == t.tour.id) "● " else "○ ") + part.name)
                                }
                            },
                            onClick = { choose = false; if (part.id != t.tour.id) b.openGroupTour(part.id) },
                        )
                    }
                }
            }
        }
        if (compact) Spacer(Modifier.weight(1f))
        else {
            val info = listOf(t.tour.format, t.tour.timeControl, t.tour.location).filter { it.isNotBlank() }.joinToString("  ·  ")
            Text(info, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        // games of the round or players with the standings (Scid vs Qt "Spieler"); symbols, name on a long press
        ToggleSymbol(vm, "♟", stringResource(R.string.bc_games), selected = !b.showPlayers) { b.changeShowPlayers(false) }
        ToggleSymbol(vm, "🏆", stringResource(R.string.bc_players), selected = b.showPlayers) { b.changeShowPlayers(true) }
    }
    HorizontalDivider()
    if (b.showPlayers) { PlayersView(vm, compact); return }
    val games = r?.games ?: return
    if (games.isEmpty()) {
        Text(stringResource(R.string.bc_no_games), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = dim)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(games, key = { it.id }) { g -> GameRow(g, compact, followed = b.liveGame?.second == g.id) { b.openGame(g) } }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToggleSymbol(vm: AppViewModel, symbol: String, description: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(horizontal = 2.dp).size(36.dp)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = { vm.message = UiMessage(R.string.plain_text, description) })
            .semantics { contentDescription = description; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, fontSize = 18.sp) }
}

// ---------------------------------------------------------------------------- players (Scid vs Qt)

/** "7½" for 7.5 points. */
private fun pointsText(d: Double): String {
    val whole = kotlin.math.floor(d).toInt()
    val half = d - whole >= 0.5
    return if (whole == 0 && half) "½" else whole.toString() + if (half) "½" else ""
}

private fun diffText(d: Int): String = when {
    d == Int.MIN_VALUE -> ""
    d > 0 -> "+$d"
    else -> d.toString()
}

/** The players of the tournament by rank (Scid vs Qt: "Pl. Ti Name Elo Ver Pkt. Lstg. +/-"); a tap shows his games. */
@Composable
private fun PlayersView(vm: AppViewModel, compact: Boolean) {
    val b = vm.broadcast
    if (b.player != null) { PlayerGamesView(vm, compact); return }
    val list = b.players ?: return
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    if (list.isEmpty()) {
        if (!b.loading) Text(stringResource(R.string.bc_no_players), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = dim)
        return
    }
    val pad = if (compact) 12.dp else 16.dp
    Row(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        val st = MaterialTheme.typography.labelSmall
        Text(stringResource(R.string.bc_col_rank), Modifier.width(30.dp), style = st, color = dim)
        Spacer(Modifier.weight(1f))
        Text("Elo", Modifier.width(40.dp), style = st, color = dim, textAlign = TextAlign.End)
        Text(stringResource(R.string.bc_col_points), Modifier.width(42.dp), style = st, color = dim, textAlign = TextAlign.End)
        Text(stringResource(R.string.bc_col_perf), Modifier.width(42.dp), style = st, color = dim, textAlign = TextAlign.End)
        Text("+/-", Modifier.width(42.dp), style = st, color = dim, textAlign = TextAlign.End)
    }
    HorizontalDivider()
    LazyColumn(Modifier.fillMaxSize()) {
        items(list, key = { it.playerId + "|" + it.name }) { p ->
            Row(
                Modifier.fillMaxWidth().clickable { b.openPlayer(p) }.padding(horizontal = pad, vertical = if (compact) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (p.rank > 0) p.rank.toString() else "", Modifier.width(30.dp), style = MaterialTheme.typography.bodySmall, color = dim)
                NameText(p.title, p.name, Modifier.weight(1f))
                Text(if (p.rating > 0) p.rating.toString() else "", Modifier.width(40.dp), style = MaterialTheme.typography.bodySmall, color = dim, textAlign = TextAlign.End)
                Text(pointsText(p.score) + "/" + p.played, Modifier.width(42.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                Text(if (p.performance != Int.MIN_VALUE) p.performance.toString() else "", Modifier.width(42.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Text(diffText(p.ratingDiff), Modifier.width(42.dp), style = MaterialTheme.typography.bodySmall, color = diffColor(p.ratingDiff), textAlign = TextAlign.End)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun diffColor(d: Int): Color = when {
    d == Int.MIN_VALUE || d == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
    d > 0 -> Color(0xFF43A047)
    else -> LiveRed
}

@Composable
private fun NameText(title: String, name: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (title.isNotEmpty()) Text(title + " ", style = MaterialTheme.typography.bodyMedium, color = TitleGold, fontWeight = FontWeight.Bold)
        Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One player (Scid vs Qt broadcastShowGames): rank, points, performance, Elo change, then his games
 * by round: colour, result, opponent. A tap loads the game onto the board (followed live while it runs).
 */
@Composable
private fun PlayerGamesView(vm: AppViewModel, compact: Boolean) {
    val b = vm.broadcast
    val (p, games) = b.player ?: return
    val rounds = b.tour?.rounds ?: emptyList()
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val pad = if (compact) 12.dp else 16.dp
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "all") {
            Text(
                "◀ " + stringResource(R.string.bc_all_players),
                Modifier.fillMaxWidth().clickable(onClick = b::closePlayer).padding(horizontal = pad, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
        }
        item(key = "info") {
            Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NameText(p.title, p.name, Modifier.weight(1f, fill = false))
                    val extra = listOf(if (p.rating > 0) p.rating.toString() else "", p.fed).filter { it.isNotEmpty() }.joinToString("  ")
                    if (extra.isNotEmpty()) Text("  $extra", style = MaterialTheme.typography.bodySmall, color = dim)
                }
                Text(
                    stringResource(
                        R.string.bc_player_info, if (p.rank > 0) p.rank.toString() else "–", pointsText(p.score), p.played,
                        if (p.performance != Int.MIN_VALUE) p.performance.toString() else "–", diffText(p.ratingDiff).ifEmpty { "–" },
                    ),
                    style = MaterialTheme.typography.bodySmall, color = dim,
                )
            }
            HorizontalDivider()
        }
        items(games, key = { it.roundId + "/" + it.gameId }) { g ->
            val followed = b.liveGame == (g.roundId to g.gameId)
            Row(
                Modifier.fillMaxWidth().clickable(enabled = g.gameId.isNotEmpty()) { b.openGame(g.roundId, g.gameId) }
                    .background(if (followed) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .padding(horizontal = pad, vertical = if (compact) 5.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val no = rounds.indexOfFirst { it.id == g.roundId }
                Text(if (no >= 0) (no + 1).toString() else "", Modifier.width(26.dp), style = MaterialTheme.typography.bodySmall, color = dim)
                // colour of the player in this game
                Box(
                    Modifier.size(12.dp).background(if (g.white) Color.White else Color.Black, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                )
                Text(
                    when (g.points) { "1/2" -> "½"; "*" -> "*"; else -> g.points },
                    Modifier.width(30.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                NameText(g.opponent.title, g.opponent.name, Modifier.weight(1f))
                Text(if (g.opponent.rating > 0) g.opponent.rating.toString() else "", Modifier.width(40.dp), style = MaterialTheme.typography.bodySmall, color = dim, textAlign = TextAlign.End)
                Text(diffText(g.ratingDiff), Modifier.width(36.dp), style = MaterialTheme.typography.bodySmall, color = diffColor(g.ratingDiff), textAlign = TextAlign.End)
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun GameRow(g: BcGame, compact: Boolean, followed: Boolean, onClick: () -> Unit) {
    val whiteToMove = g.fen.split(' ').getOrNull(1) != "b"
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .background(if (followed) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // smaller boards in the panel below the board: more games fit
        MiniBoard(g.fen, g.lastMove, Modifier.width(if (compact) 56.dp else 84.dp))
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
                Text(p.title + " ", style = MaterialTheme.typography.bodyMedium, color = TitleGold, fontWeight = FontWeight.Bold)
            }
            Text(p.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (p.rating > 0) Text(" " + p.rating, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        when {
            score != null -> Text(
                score, Modifier.padding(start = 8.dp).width(28.dp), style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.End,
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
private fun SaveMenu(vm: AppViewModel, btn: Modifier = Modifier) {
    val b = vm.broadcast
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, btn) { Icon(Icons.Filled.MoreVert, stringResource(R.string.bc_menu)) }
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
