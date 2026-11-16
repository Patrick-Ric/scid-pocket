package io.github.patrickric.scidpocket.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.SearchForm
import io.github.patrickric.scidpocket.scidcore.ScidDatabase
import kotlinx.coroutines.delay

/**
 * Header search, a reduced "General search" of Scid vs PC (Patrick 15.11.): players with name
 * suggestions after the first letter, ignore colours, Elo, result, length, date, event.
 * The search always works within the current filter (AND).
 */
@Composable
fun SearchScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    BackHandler { vm.searchOpen = false }
    val f = vm.searchForm
    fun set(change: SearchForm.() -> SearchForm) { vm.searchForm = vm.searchForm.change() }
    Column(modifier.fillMaxSize().imePadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.searchOpen = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) }
            Text(stringResource(R.string.search_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        }
        if (vm.searching) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            vm.filter?.let { filter ->
                Text(
                    stringResource(R.string.search_and_hint, filter.size, vm.gameCount),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                )
            }
            NameField(vm, 0, R.string.search_white, f.white) { v -> set { copy(white = v) } }
            NameField(vm, 0, R.string.search_black, f.black) { v -> set { copy(black = v) } }
            Row(Modifier.clickable { set { copy(ignoreColors = !ignoreColors) } }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = f.ignoreColors, onCheckedChange = null)
                Text(stringResource(R.string.search_ignore_colors), Modifier.padding(start = 8.dp))
            }
            Range(R.string.search_elo_white, f.wEloMin, f.wEloMax, number = true, { v -> set { copy(wEloMin = v) } }) { v -> set { copy(wEloMax = v) } }
            Range(R.string.search_elo_black, f.bEloMin, f.bEloMax, number = true, { v -> set { copy(bEloMin = v) } }) { v -> set { copy(bEloMax = v) } }
            Text(stringResource(R.string.search_result), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = f.whiteWins, onClick = { set { copy(whiteWins = !whiteWins) } }, label = { Text("1-0") })
                FilterChip(selected = f.draws, onClick = { set { copy(draws = !draws) } }, label = { Text("½-½") })
                FilterChip(selected = f.blackWins, onClick = { set { copy(blackWins = !blackWins) } }, label = { Text("0-1") })
                FilterChip(selected = f.noResult, onClick = { set { copy(noResult = !noResult) } }, label = { Text("*") })
            }
            Range(R.string.search_moves, f.movesMin, f.movesMax, number = true, { v -> set { copy(movesMin = v) } }) { v -> set { copy(movesMax = v) } }
            Range(R.string.search_date, f.dateMin, f.dateMax, number = false, { v -> set { copy(dateMin = v) } }) { v -> set { copy(dateMax = v) } }
            // the last field: the keyboard key starts the search instead of "next"
            NameField(vm, 1, R.string.search_event, f.event, onSearch = vm::runSearch) { v -> set { copy(event = v) } }
            Text(
                stringResource(R.string.search_names_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { vm.searchForm = SearchForm() }, enabled = !f.isEmpty, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.search_clear), maxLines = 1)
            }
            Button(onClick = vm::runSearch, enabled = !vm.searching, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.search_start), maxLines = 1) }
        }
    }
}

/** "label: from [ ] to [ ]" in one row. */
@Composable
private fun Range(label: Int, from: String, to: String, number: Boolean, onFrom: (String) -> Unit, onTo: (String) -> Unit) {
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val keyboard = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Decimal, imeAction = ImeAction.Next)
        OutlinedTextField(from, onFrom, Modifier.weight(1f), label = { Text(stringResource(R.string.search_from)) }, singleLine = true, keyboardOptions = keyboard)
        OutlinedTextField(to, onTo, Modifier.weight(1f), label = { Text(stringResource(R.string.search_to)) }, singleLine = true, keyboardOptions = keyboard)
    }
}

/** A name field; after the first letter the most frequent names of the base that start so are offered. */
@Composable
private fun NameField(vm: AppViewModel, type: Int, label: Int, value: String, onSearch: (() -> Unit)? = null, onChange: (String) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf(emptyList<ScidDatabase.NameMatch>()) }
    var chosen by remember { mutableStateOf("") }
    LaunchedEffect(value, focused) {
        if (!focused || value.isEmpty() || value == chosen || value.startsWith("\"")) { suggestions = emptyList(); return@LaunchedEffect }
        delay(150)          // the user may type on
        suggestions = vm.nameSuggestions(type, value)
    }
    Column {
        OutlinedTextField(
            value, onChange, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
            label = { Text(stringResource(label)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Next),
            keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        )
        if (suggestions.isNotEmpty()) {
            Card(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                for (s in suggestions.take(8)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { chosen = s.name; onChange(s.name); suggestions = emptyList() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // labelled (Patrick 16.11.: two bare numbers were hard to read): highest Elo, number of games
                        if (s.elo > 0) Text(stringResource(R.string.search_name_elo, s.elo), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            pluralStringResource(R.plurals.search_name_games, s.count, s.count), Modifier.padding(start = 10.dp),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
