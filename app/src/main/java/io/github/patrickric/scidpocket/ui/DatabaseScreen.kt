package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.Dialog
import io.github.patrickric.scidpocket.FileEntry
import io.github.patrickric.scidpocket.FileKind
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.scidcore.GameHeader
import java.io.File

@Composable
fun DatabaseScreen(vm: AppViewModel, onRequestFileAccess: () -> Unit, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        if (vm.importProgress >= 0f) {
            LinearProgressIndicator(progress = { vm.importProgress }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.import_running, (vm.importProgress * 100).toInt()), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::cancelImport) { Text(stringResource(R.string.cancel)) }
            }
        } else if (vm.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        when {
            vm.dbName == null || vm.browsingFiles -> FileBrowser(vm, onRequestFileAccess, onMenu)
            vm.searchOpen -> SearchScreen(vm, Modifier.weight(1f))
            else -> GameList(vm, compact = false, onMenu = onMenu)
        }
    }
}

/** The button that opens the main menu (drawer). */
@Composable
internal fun MenuButton(onMenu: () -> Unit) {
    IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, stringResource(R.string.menu_main)) }
}

// ---------------------------------------------------------------------------- file browser

@Composable
private fun ColumnScope.FileBrowser(vm: AppViewModel, onRequestFileAccess: () -> Unit, onMenu: () -> Unit) {
    val dir = vm.dir
    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        MenuButton(onMenu)
        Text(stringResource(R.string.files_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = { vm.dialog = Dialog.NewDatabase }) { Text(stringResource(R.string.new_db_button)) }
    }
    // A database is still open: one tap leads back to its game list.
    val open = vm.dbName
    if (open != null) {
        TextButton(onClick = { vm.browsingFiles = false }, modifier = Modifier.padding(start = 8.dp)) {
            Text(stringResource(R.string.back_to_games, open), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    if (!vm.hasFileAccess) {
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Column(Modifier.padding(14.dp)) {
                Text(stringResource(R.string.files_permission_text), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.padding(4.dp))
                Button(onClick = onRequestFileAccess) { Text(stringResource(R.string.files_permission_button)) }
            }
        }
    }
    // weight(1f): the list gets the height that is left below the header, not the whole screen.
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        if (vm.bundledBases.isNotEmpty()) {
            item(key = "h-bundled") { SectionTitle(stringResource(R.string.bundled_title)) }
            items(vm.bundledBases, key = { "x:$it" }) { name ->
                val (label, info) = when (name) {
                    "WorldChampionships" -> stringResource(R.string.bundled_wcc) to stringResource(R.string.bundled_wcc_info)
                    "Candidates" -> stringResource(R.string.bundled_candidates) to stringResource(R.string.bundled_candidates_info)
                    "TopTournaments" -> stringResource(R.string.bundled_top) to stringResource(R.string.bundled_top_info)
                    else -> name to ""
                }
                FileRow(if (name == "WorldChampionships") "🏆" else "♛", label, info, enabled = true, onTree = { vm.openBundledAsTree(name) }, vm = vm) { vm.openBundledBase(name) }
            }
        }
        if (vm.recent.isNotEmpty()) {
            item(key = "h-recent") { SectionTitle(stringResource(R.string.recent_title)) }
            items(vm.recent, key = { "r:$it" }) { path ->
                val file = File(path)
                FileRow("♟", baseLabel(path), file.parent ?: "", enabled = true, onRemove = { vm.removeRecent(path) }, onTree = { vm.openAsTree(path) }, vm = vm) { vm.openDatabase(file) }
            }
        }
        if (vm.bookmarks.isNotEmpty()) {
            item(key = "h-bookmarks") { SectionTitle(stringResource(R.string.bookmarks_title)) }
            items(vm.bookmarks, key = { "b:${it.path}:${it.game}" }) { b ->
                val info = stringResource(R.string.bookmark_info, baseLabel(b.path), b.game + 1)
                FileRow("🔖", b.label, info, enabled = true, onRemove = { vm.removeBookmark(b) }) { vm.openBookmark(b) }
            }
        }
        item(key = "h-dir") { SectionTitle(dir?.path ?: "") }
        if (dir != null && vm.canGoUp(dir)) {
            item(key = "..") {
                FileRow("↑", stringResource(R.string.files_parent), null, enabled = true) { dir.parentFile?.let { vm.browse(it) } }
            }
        }
        if (vm.entries.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.files_empty), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(vm.entries, key = { it.file.path }) { e: FileEntry ->
            val sizeText = String.format("%.1f MB", e.file.length() / 1048576.0)
            when (e.kind) {
                FileKind.Dir -> FileRow("▸", e.file.name, null, enabled = true) { vm.browse(e.file) }
                FileKind.Database -> {
                    val games = ((e.file.length() - 182) / 47).coerceAtLeast(0)      // index: 182 bytes header, 47 per game
                    val info = if (e.complete) stringResource(R.string.files_games, games.toInt()) + "  ·  " + sizeText
                    else stringResource(R.string.files_incomplete)
                    FileRow("♟", e.file.name.dropLast(4), info, enabled = e.complete, onTree = { vm.openAsTree(e.file.path) }, vm = vm) { vm.openDatabase(e.file) }
                }
                FileKind.Pgn -> FileRow("≡", e.file.name, stringResource(R.string.files_pgn) + "  ·  " + sizeText, enabled = !vm.busy) {
                    vm.dialog = Dialog.ImportPgn(e.file)
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun FileRow(
    symbol: String, name: String, info: String?, enabled: Boolean, onRemove: (() -> Unit)? = null,
    onTree: (() -> Unit)? = null, vm: AppViewModel? = null, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = 52.dp).padding(start = 16.dp, end = if (onRemove == null) 16.dp else 0.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(symbol, Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(
                name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info != null) Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // open only as the tree's base, as Scid vs PC (Patrick 23.11.); the name by a long press
        if (onTree != null && vm != null && enabled) IconLikeButton(vm, "🌳", stringResource(R.string.open_as_tree), 44, onTree)
        if (onRemove != null) {
            val remove = stringResource(R.string.remove_from_list)
            TextButton(onClick = onRemove, modifier = Modifier.semantics { contentDescription = remove }) { Text("✕") }
        }
    }
    HorizontalDivider()
}

// ---------------------------------------------------------------------------- game list

/** The games of the open database. [compact]: as a panel below the board (one header line). */
@Composable
internal fun ColumnScope.GameList(vm: AppViewModel, compact: Boolean, onMenu: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = if (onMenu == null) 16.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onMenu != null) MenuButton(onMenu)
        val state = stringResource(if (vm.dbWritable) R.string.db_writable else R.string.db_read_only)
        val f = vm.filter
        val counts = (if (f != null) stringResource(R.string.filter_info, f.size, vm.gameCount) else stringResource(R.string.db_games, vm.gameCount)) + "  ·  " + state
        if (compact) {
            Text(
                baseLabel(vm.dbPath) + "  ·  " + counts, Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        } else {
            Column(Modifier.weight(1f)) {
                Text(baseLabel(vm.dbPath), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(counts, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // search (as "General search" of Scid vs PC); while a filter is set, ✕ resets it
        if (f != null) {
            val reset = stringResource(R.string.filter_reset)
            IconButton(onClick = vm::resetFilter, modifier = Modifier.size(40.dp).semantics { contentDescription = reset }) {
                Text("✕", color = MaterialTheme.colorScheme.primary)
            }
        }
        val searchText = stringResource(R.string.menu_search)
        IconButton(onClick = { vm.searchOpen = true; vm.tab = io.github.patrickric.scidpocket.Tab.Database }, enabled = vm.gameCount > 0,
            modifier = Modifier.size(40.dp).semantics { contentDescription = searchText }) {
            Text("🔍", fontSize = 18.sp)
        }
        var open by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.menu_database)) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                @Composable
                fun item(text: Int, enabled: Boolean = true, action: () -> Unit) {
                    DropdownMenuItem(text = { Text(stringResource(text)) }, enabled = enabled, onClick = { open = false; action() })
                }
                item(R.string.menu_files_bookmarks) { vm.browsingFiles = true }
                item(R.string.menu_search, enabled = vm.gameCount > 0) { vm.searchOpen = true; vm.tab = io.github.patrickric.scidpocket.Tab.Database }
                if (f != null) item(R.string.filter_reset) { vm.resetFilter() }
                item(R.string.menu_goto_game, enabled = vm.gameCount > 0) { vm.dialog = Dialog.GoToGame }
                item(R.string.menu_random_game, enabled = vm.gameCount > 0) { vm.loadRandomGame() }
                if (vm.dbWritable) item(R.string.menu_make_read_only) { vm.makeReadOnly() }
                else item(R.string.menu_make_writable) { vm.withWritable { } }
                item(R.string.close_database) { vm.closeDatabase() }
            }
        }
    }
    HorizontalDivider()
    if (vm.gameCount == 0) {
        Text(stringResource(R.string.db_empty), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // Start the list at the loaded game, so that coming back from the board keeps the place.
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (vm.rowOf(vm.gameIndex.coerceAtLeast(0)) - 2).coerceAtLeast(0))
    LaunchedEffect(vm.listJumpSerial) { vm.takeListJump()?.let { state.scrollToItem(it) } }
    // Width of the number column: enough for the largest game number of this database.
    val numberWidth = (16 + 9 * vm.gameCount.toString().length).dp
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state) {
        items(count = vm.listCount, key = { vm.gameAt(it) }) { row ->
            val index = vm.gameAt(row)
            val h = vm.header(index)
            if (h == null) LaunchedEffect(index / AppViewModel.PAGE) { vm.requestPage(index) }
            GameRow(vm, index, h, numberWidth, selected = index == vm.gameIndex, compact = compact)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GameRow(vm: AppViewModel, index: Int, h: GameHeader?, numberWidth: Dp, selected: Boolean, compact: Boolean) {
    val background = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(background)
            .combinedClickable(onClick = { vm.loadGame(index) }, onLongClick = { if (h != null) menu = true })
            .heightIn(min = if (compact) 44.dp else 56.dp).padding(horizontal = 12.dp, vertical = if (compact) 3.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            (index + 1).toString(), Modifier.width(numberWidth),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (h == null) {
            Box(Modifier.weight(1f)) { Text("…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            Column(Modifier.weight(1f)) {
                Text(
                    (if (h.favorite) "★ " else "") + playerText(h.white, h.whiteElo) + " – " + playerText(h.black, h.blackElo),
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (h.deleted) TextDecoration.LineThrough else null,
                    color = if (h.deleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val parts = ArrayList<String>(4)
                if (h.deleted) parts.add(stringResource(R.string.deleted_mark))
                if (h.event.isNotBlank() && h.event != "?") parts.add(h.event.trim())
                if (h.dateText.isNotEmpty()) parts.add(h.dateText)
                if (h.eco.isNotEmpty()) parts.add(h.eco)
                parts.add("${(h.plies + 1) / 2}")
                Text(
                    parts.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(h.resultText, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(if (h.favorite) R.string.menu_unfavorite else R.string.menu_favorite)) },
                    onClick = { menu = false; vm.toggleFlag(index, GameHeader.FLAG_USER_BIT) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(if (h.deleted) R.string.menu_undelete else R.string.menu_delete)) },
                    onClick = { menu = false; vm.toggleFlag(index, GameHeader.FLAG_DELETED_BIT) },
                )
            }
        }
    }
    HorizontalDivider()
}

private fun playerText(name: String, elo: Int): String = if (elo > 0) "$name ($elo)" else name

/**
 * The name shown for the database at [path]: the file name without ".si4", or for the bases that come
 * with the app (copied to files/bases) their translated name ("WorldChampionships" -> "Weltmeisterschaften").
 */
@Composable
fun baseLabel(path: String?): String {
    if (path == null) return ""
    if (path == io.github.patrickric.scidpocket.TREE_MASTERS) return stringResource(R.string.tree_masters)
    if (path == io.github.patrickric.scidpocket.TREE_GAMES) return stringResource(R.string.tree_lichess_games)
    val f = File(path)
    val name = f.name.removeSuffix(".si4")
    if (f.parentFile?.name != "bases" || f.parentFile?.parentFile?.path != LocalContext.current.filesDir.path) return name
    return when (name) {
        "WorldChampionships" -> stringResource(R.string.bundled_wcc)
        "Candidates" -> stringResource(R.string.bundled_candidates)
        "TopTournaments" -> stringResource(R.string.bundled_top)
        else -> name
    }
}
