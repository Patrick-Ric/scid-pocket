package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.ArrowMode
import io.github.patrickric.scidpocket.BuildConfig
import io.github.patrickric.scidpocket.Dialog
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.scidcore.ScidDatabase

@Composable
fun SettingsScreen(vm: AppViewModel, onMenu: () -> Unit, onLanguage: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MenuButton(onMenu)
            Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Section(R.string.settings_language)
            Chips(
                listOf("" to stringResource(R.string.language_system), "de" to "Deutsch", "en" to "English"),
                vm.language,
            ) { if (it != vm.language) onLanguage(it) }

            Section(R.string.settings_moves)
            SwitchRow(R.string.settings_quick_moves, R.string.settings_quick_moves_text, vm.quickMoves) { vm.toggleQuickMoves() }
            SwitchRow(R.string.menu_figurines, null, vm.figurines) { vm.toggleFigurines() }

            Section(R.string.settings_replay)
            Chips(listOf(0.5f, 1f, 1.5f, 2f, 3f, 5f, 10f).map { it to stringResource(R.string.seconds_short, it) }, vm.autoplaySeconds) { vm.changeAutoplaySeconds(it) }

            Section(R.string.panel_engine)
            val e = vm.engine
            Text(stringResource(R.string.settings_arrows), style = MaterialTheme.typography.bodyMedium)
            Chips(
                listOf(
                    ArrowMode.Relative to stringResource(R.string.arrows_relative_short),
                    ArrowMode.Absolute to stringResource(R.string.arrows_absolute_short),
                    ArrowMode.Off to stringResource(R.string.arrows_off),
                ),
                e.arrowMode,
            ) { e.changeArrowMode(it) }
            SwitchRow(R.string.arrow_labels, null, e.arrowLabels) { e.toggleArrowLabels() }
            Text(stringResource(R.string.settings_lines), style = MaterialTheme.typography.bodyMedium)
            Chips((1..5).map { it to it.toString() }, e.multiPv) { e.changeMultiPv(it) }
            OutlinedButton(onClick = { e.loadEngineInfo(); vm.dialog = Dialog.EngineOptions }) { Text(stringResource(R.string.menu_engine_options)) }

            Section(R.string.settings_about)
            val core = remember { try { ScidDatabase.coreVersion } catch (t: Throwable) { t.toString() } }
            Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.scid_core, core), style = MaterialTheme.typography.bodyMedium)
            if (e.engineName.isNotEmpty()) Text(e.engineName, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.settings_license), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))
        }
    }
}

@Composable
private fun Section(title: Int) {
    HorizontalDivider(Modifier.padding(top = 10.dp))
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun SwitchRow(title: Int, text: Int?, checked: Boolean, onChange: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = { onChange() }).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            if (text != null) Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun <T> Chips(choices: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((value, label) in choices) FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
    }
}
