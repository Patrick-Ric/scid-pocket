package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.Bookmark
import io.github.patrickric.scidpocket.R

/**
 * All bookmarks in a window of their own, like the database list (Patrick 16.11.: 100-200 do not fit
 * into the menu): filter by text, tap opens the game, ✕ deletes (after asking).
 */
@Composable
fun BookmarksScreen(vm: AppViewModel, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    var filter by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf<Bookmark?>(null) }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MenuButton(onMenu)
            Text(stringResource(R.string.bookmarks_title) + "  (" + vm.bookmarks.size + ")", style = MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider()
        if (vm.bookmarks.isEmpty()) {
            Text(stringResource(R.string.bookmarks_none), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        if (vm.bookmarks.size > 8) {
            OutlinedTextField(
                filter, { filter = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                label = { Text(stringResource(R.string.bookmarks_filter)) }, singleLine = true,
            )
        }
        val shown = remember(vm.bookmarks, filter) {
            if (filter.isBlank()) vm.bookmarks
            else vm.bookmarks.filter { it.label.contains(filter.trim(), ignoreCase = true) || java.io.File(it.path).name.contains(filter.trim(), ignoreCase = true) }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { "${it.path}:${it.game}" }) { b ->
                FileRow("🔖", b.label, stringResource(R.string.bookmark_info, baseLabel(b.path), b.game + 1), enabled = true, onRemove = { ask = b }) {
                    vm.openBookmark(b)
                }
            }
        }
    }
    ask?.let { b ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(stringResource(R.string.bookmark_delete_title)) },
            text = { Text(b.label) },
            confirmButton = { TextButton(onClick = { vm.removeBookmark(b); ask = null }) { Text(stringResource(R.string.bookmark_delete_yes)) } },
            dismissButton = { TextButton(onClick = { ask = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
