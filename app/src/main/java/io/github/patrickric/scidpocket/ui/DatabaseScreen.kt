package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.FileEntry
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.scidcore.GameHeader

@Composable
fun DatabaseScreen(vm: AppViewModel, onRequestFileAccess: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (vm.dbName == null) FileBrowser(vm, onRequestFileAccess) else GameList(vm)
    }
}

// ---------------------------------------------------------------------------- file browser

@Composable
private fun ColumnScope.FileBrowser(vm: AppViewModel, onRequestFileAccess: () -> Unit) {
    val dir = vm.dir
    Text(stringResource(R.string.files_title), Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), style = MaterialTheme.typography.titleLarge)
    Text(
        dir?.path ?: "", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
            if (e.isDir) {
                FileRow("▸", e.file.name, null, enabled = true) { vm.browse(e.file) }
            } else {
                val sizeMb = e.file.length() / 1048576.0
                val games = ((e.file.length() - 182) / 47).coerceAtLeast(0)      // index: 182 bytes header, 47 per game
                val info = if (e.complete) {
                    stringResource(R.string.files_games, games.toInt()) + "  ·  " + String.format("%.1f MB", sizeMb)
                } else {
                    stringResource(R.string.files_incomplete)
                }
                FileRow("♟", e.file.name.dropLast(4), info, enabled = e.complete) { vm.openDatabase(e.file) }
            }
        }
    }
}

@Composable
private fun FileRow(symbol: String, name: String, info: String?, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(symbol, Modifier.width(32.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(
                name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (info != null) Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    HorizontalDivider()
}

// ---------------------------------------------------------------------------- game list

@Composable
private fun ColumnScope.GameList(vm: AppViewModel) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(vm.dbName ?: "", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.db_games, vm.gameCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = vm::closeDatabase) { Text(stringResource(R.string.close_database)) }
    }
    HorizontalDivider()
    if (vm.gameCount == 0) {
        Text(stringResource(R.string.db_empty), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    // Start the list at the loaded game, so that coming back from the board keeps the place.
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (vm.gameIndex - 2).coerceAtLeast(0))
    // Width of the number column: enough for the largest game number of this database.
    val numberWidth = (16 + 9 * vm.gameCount.toString().length).dp
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state) {
        items(count = vm.gameCount, key = { it }) { index ->
            val h = vm.header(index)
            if (h == null) LaunchedEffect(index / AppViewModel.PAGE) { vm.requestPage(index) }
            GameRow(index, h, numberWidth, selected = index == vm.gameIndex) { vm.loadGame(index) }
        }
    }
}

@Composable
private fun GameRow(index: Int, h: GameHeader?, numberWidth: Dp, selected: Boolean, onClick: () -> Unit) {
    val background = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
    Row(
        Modifier.fillMaxWidth().background(background).clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp),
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
                    playerText(h.white, h.whiteElo) + " – " + playerText(h.black, h.blackElo),
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val parts = ArrayList<String>(4)
                if (h.event.isNotBlank() && h.event != "?") parts.add(h.event.trim())
                if (h.dateText.isNotEmpty()) parts.add(h.dateText)
                if (h.eco.isNotEmpty()) parts.add(h.eco)
                parts.add("${(h.plies + 1) / 2}")
                if (h.deleted) parts.add(stringResource(R.string.deleted_mark))
                Text(
                    parts.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(h.resultText, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
    HorizontalDivider()
}

private fun playerText(name: String, elo: Int): String = if (elo > 0) "$name ($elo)" else name
