package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.BuildConfig
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.scidcore.ScidDatabase

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun SettingsScreen(vm: AppViewModel, onMenu: () -> Unit, onLanguage: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MenuButton(onMenu)
            Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.titleLarge)
        }
        // search (Patrick 23.11.): shows only the options whose name, explanation, choices or section contain the text
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val query = vm.settingsQuery
        val q = query.trim()
        var sec = ""
        fun s(id: Int) = ctx.getString(id)
        fun hit(vararg t: String) = q.isEmpty() || sec.contains(q, true) || t.any { it.contains(q, true) }
        fun section(id: Int): Boolean { sec = s(id); return q.isEmpty() || sec.contains(q, true) }
        androidx.compose.material3.OutlinedTextField(
            query, { vm.settingsQuery = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            placeholder = { Text(stringResource(R.string.settings_search)) },
            leadingIcon = { Text("🔍") },
            trailingIcon = if (query.isEmpty()) null else ({ androidx.compose.material3.TextButton(onClick = { vm.settingsQuery = "" }) { Text("✕") } }),
            singleLine = true,
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // a list, not chips: there will be about 20 languages (Patrick 16.11.)
            if (hit(s(R.string.settings_language))) ChoiceRow(
                stringResource(R.string.settings_language),
                listOf("" to stringResource(R.string.language_system)) + LANGUAGES,
                vm.language,
            ) { if (it != vm.language) onLanguage(it) }

            // Patrick 16.11.: every option is here again, also those that can be changed where they
            // are used (the same stored value; e.g. replay time also in the dialog "Play automatically").
            if (section(R.string.settings_board)) Section(R.string.settings_board)
            // board colours as small boards to tap (no words to translate)
            if (hit()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (t in BoardTheme.entries) {
                    val name = stringResource(t.label)
                    androidx.compose.foundation.Canvas(
                        Modifier.size(44.dp)
                            .border(if (t == vm.boardTheme) 3.dp else 1.dp, if (t == vm.boardTheme) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                            .clickable { vm.changeBoardTheme(t) }
                            .semantics { contentDescription = name },
                    ) {
                        val q = size.width / 4
                        for (i in 0 until 4) for (j in 0 until 4) drawRect(if ((i + j) % 2 == 0) t.light else t.dark, androidx.compose.ui.geometry.Offset(i * q, j * q), androidx.compose.ui.geometry.Size(q, q))
                    }
                }
            }
            // piece sets of DroidFish: a white and a black knight of each set to tap; the name of the set
            // by a long press (the names are names, they are not translated)
            if (hit(s(R.string.settings_piece_set))) Label(stringResource(R.string.settings_piece_set))
            if (hit(s(R.string.settings_piece_set))) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (name in PieceSets.NAMES) {
                    val selected = name == vm.pieceSet
                    androidx.compose.foundation.Canvas(
                        Modifier.size(width = 76.dp, height = 40.dp)
                            .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                            .combinedClickable(onClick = { vm.changePieceSet(name) }, onLongClick = { vm.message = io.github.patrickric.scidpocket.UiMessage(R.string.plain_text, name) })
                            .semantics { contentDescription = name },
                    ) {
                        val q = size.height
                        drawRect(vm.boardTheme.light, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Size(size.width / 2, q))
                        drawRect(vm.boardTheme.dark, androidx.compose.ui.geometry.Offset(size.width / 2, 0f), androidx.compose.ui.geometry.Size(size.width / 2, q))
                        val x0 = (size.width / 2 - q) / 2
                        drawPiece(org.petero.droidfish.gamelogic.Piece.WKNIGHT, androidx.compose.ui.geometry.Offset(x0, 0f), q, name)
                        drawPiece(org.petero.droidfish.gamelogic.Piece.BKNIGHT, androidx.compose.ui.geometry.Offset(size.width / 2 + x0, 0f), q, name)
                    }
                }
            }
            if (hit(s(R.string.settings_coordinates))) SwitchRow(R.string.settings_coordinates, null, vm.coordinates) { vm.toggleCoordinates() }
            if (hit(s(R.string.settings_move_badges), s(R.string.settings_move_badges_text))) SwitchRow(R.string.settings_move_badges, R.string.settings_move_badges_text, vm.moveBadges) { vm.toggleMoveBadges() }
            if (hit(s(R.string.settings_move_animation))) ChoiceRow(
                stringResource(R.string.settings_move_animation),
                listOf(0 to stringResource(R.string.animation_off), 80 to stringResource(R.string.animation_fast),
                    150 to stringResource(R.string.animation_normal), 300 to stringResource(R.string.animation_slow)),
                vm.moveAnimationMs,
            ) { vm.changeMoveAnimation(it) }
            if (hit(s(R.string.settings_design))) ChoiceRow(
                stringResource(R.string.settings_design),
                listOf(
                    io.github.patrickric.scidpocket.ThemeMode.System to stringResource(R.string.design_system),
                    io.github.patrickric.scidpocket.ThemeMode.Light to stringResource(R.string.design_light),
                    io.github.patrickric.scidpocket.ThemeMode.Dark to stringResource(R.string.design_dark),
                ),
                vm.themeMode,
            ) { vm.changeThemeMode(it) }

            if (section(R.string.settings_moves)) Section(R.string.settings_moves)
            if (hit(s(R.string.settings_quick_moves), s(R.string.settings_quick_moves_text))) SwitchRow(R.string.settings_quick_moves, R.string.settings_quick_moves_text, vm.quickMoves) { vm.toggleQuickMoves() }
            if (hit(s(R.string.menu_figurines))) SwitchRow(R.string.menu_figurines, null, vm.figurines) { vm.toggleFigurines() }
            if (hit(s(R.string.settings_discard_variations), s(R.string.settings_discard_variations_text))) SwitchRow(R.string.settings_discard_variations, R.string.settings_discard_variations_text, vm.discardVariations) { vm.toggleDiscardVariations() }
            if (hit(s(R.string.settings_sound), s(R.string.settings_sound_text))) SwitchRow(R.string.settings_sound, R.string.settings_sound_text, vm.sound) { vm.toggleSound() }
            if (hit(s(R.string.settings_sound_style), s(R.string.sound_style_qt), s(R.string.sound_style_click))) ChoiceRow(
                stringResource(R.string.settings_sound_style),
                listOf(
                    io.github.patrickric.scidpocket.SoundStyle.ScidVsQt to stringResource(R.string.sound_style_qt),
                    io.github.patrickric.scidpocket.SoundStyle.Click to stringResource(R.string.sound_style_click),
                ),
                vm.soundStyle,
            ) { vm.changeSoundStyle(it) }

            if (hit(s(R.string.settings_keep_screen), s(R.string.settings_keep_screen_text))) SwitchRow(R.string.settings_keep_screen, R.string.settings_keep_screen_text, vm.keepScreenOn) { vm.toggleKeepScreenOn() }

            // one size for move list, PGN and engine lines together (Patrick 16.11.); each can still be
            // changed on its own where it is shown (A−/A+ in the PGN panel and the engine menu)
            if (hit(s(R.string.settings_font_all))) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_font_all), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                androidx.compose.material3.TextButton(onClick = { for (a in io.github.patrickric.scidpocket.FontArea.entries) vm.changeFont(a, -1) }) { Text("A−") }
                Text("${(vm.fontSize(io.github.patrickric.scidpocket.FontArea.Moves) / io.github.patrickric.scidpocket.FontArea.Moves.default * 100).toInt()} %", style = MaterialTheme.typography.bodyLarge)
                androidx.compose.material3.TextButton(onClick = { for (a in io.github.patrickric.scidpocket.FontArea.entries) vm.changeFont(a, 1) }) { Text("A+") }
            }
            // what the PGN window shows: the same symbol switches as in the panel, in one line
            if (hit(s(R.string.settings_pgn))) {
                Label(stringResource(R.string.settings_pgn))
                Row(Modifier.horizontalScroll(rememberScrollState())) { PgnSwitches(vm) }
            }

            if (section(R.string.panel_graph)) Section(R.string.panel_graph)
            if (hit(s(R.string.settings_graph_view))) ChoiceRow(
                stringResource(R.string.settings_graph_view),
                listOf(
                    io.github.patrickric.scidpocket.GraphView.Score to stringResource(R.string.graph_view_score),
                    io.github.patrickric.scidpocket.GraphView.Time to stringResource(R.string.graph_view_time),
                    io.github.patrickric.scidpocket.GraphView.TimeScore to stringResource(R.string.graph_view_time_score),
                ),
                vm.graphView,
            ) { vm.changeGraphView(it) }
            if (hit(s(R.string.graph_stats), s(R.string.graph_stats_text))) SwitchRow(R.string.graph_stats, R.string.graph_stats_text, vm.graphStats) { vm.toggleGraphStats() }

            if (section(R.string.settings_replay)) Section(R.string.settings_replay)
            if (hit()) SecondsChooser(REPLAY_SECONDS, vm.autoplaySeconds, 0.1f) { vm.changeAutoplaySeconds(it) }

            if (section(R.string.settings_quick_buttons)) Section(R.string.settings_quick_buttons)
            for (slot in 1..2) {
                if (hit(s(R.string.settings_quick_button))) ChoiceRow(
                    stringResource(R.string.settings_quick_button, slot),
                    io.github.patrickric.scidpocket.QuickAction.entries.map { it to stringResource(quickName(it)) },
                    if (slot == 1) vm.quick1 else vm.quick2,
                ) { vm.setQuick(slot, it) }
            }

            val e = vm.engine
            if (section(R.string.panel_engine)) Section(R.string.panel_engine)
            // the same stored value as the engine name in the engine panel and the choice in "Play"
            if (hit(s(R.string.engine_choose))) ChoiceRow(stringResource(R.string.engine_choose), io.github.patrickric.scidpocket.EngineKind.entries.map { it to it.label }, e.kind) {
                if (e.play != null || e.annotating) vm.message = io.github.patrickric.scidpocket.UiMessage(R.string.engine_choose_busy) else e.changeEngine(it)
            }
            if (hit("Rodent", "Tal", "Morphy")) PersonalityRow(vm)
            if (hit(s(R.string.settings_lines))) Label(stringResource(R.string.settings_lines))
            if (hit(s(R.string.settings_lines))) Chips((1..io.github.patrickric.scidpocket.EngineFeatures.MAX_LINES).map { it to it.toString() }, e.multiPv) { e.changeMultiPv(it) }
            val arrowWords = arrayOf(s(R.string.settings_arrows), s(R.string.arrows_off), s(R.string.arrows_relative), s(R.string.arrows_absolute), s(R.string.arrows_mono))
            if (hit(*arrowWords)) Label(stringResource(R.string.settings_arrows))
            if (hit(*arrowWords)) Chips(
                listOf(
                    io.github.patrickric.scidpocket.ArrowMode.Off to stringResource(R.string.arrows_off),
                    io.github.patrickric.scidpocket.ArrowMode.Relative to stringResource(R.string.arrows_relative),
                    io.github.patrickric.scidpocket.ArrowMode.Absolute to stringResource(R.string.arrows_absolute),
                    io.github.patrickric.scidpocket.ArrowMode.Mono to stringResource(R.string.arrows_mono),
                ),
                e.arrowMode,
            ) { e.changeArrowMode(it) }
            if (hit(s(R.string.arrow_labels))) Label(stringResource(R.string.arrow_labels))
            if (hit(s(R.string.arrow_labels))) Chips(io.github.patrickric.scidpocket.ArrowLabel.entries.map { it to stringResource(arrowLabelName(it)) }, e.arrowLabel) { e.changeArrowLabel(it) }
            if (hit(s(R.string.engine_wrap_lines))) SwitchRow(R.string.engine_wrap_lines, null, e.wrapLines) { e.toggleWrapLines() }
            if (hit(s(R.string.engine_line_under_board), s(R.string.engine_line_under_board_text))) SwitchRow(R.string.engine_line_under_board, R.string.engine_line_under_board_text, e.lineUnderBoard) { e.toggleLineUnderBoard() }
            if (hit(s(R.string.settings_annotate))) Label(stringResource(R.string.settings_annotate))
            if (hit(s(R.string.settings_annotate))) SecondsChooser(ANNOTATE_SECONDS, vm.annotateSeconds, 0.01f) { vm.changeAnnotateSeconds(it) }
            if (hit(s(R.string.menu_engine_options), "UCI", "Hash", "Threads")) androidx.compose.material3.OutlinedButton(onClick = { e.loadEngineInfo(); vm.dialog = io.github.patrickric.scidpocket.Dialog.EngineOptions }) {
                Text(stringResource(R.string.menu_engine_options))
            }

            if (section(R.string.panel_tablebase)) Section(R.string.panel_tablebase)
            val (tbFiles, tbPieces) = e.syzygyStatus
            if (hit(s(R.string.syzygy_title), "Syzygy")) androidx.compose.material3.OutlinedButton(onClick = { vm.dialog = io.github.patrickric.scidpocket.Dialog.Syzygy }) {
                Text(if (tbFiles > 0) stringResource(R.string.drawer_syzygy, tbPieces) else stringResource(R.string.drawer_syzygy_none))
            }
            if (hit(s(R.string.settings_tb_board), s(R.string.settings_tb_board_text))) SwitchRow(R.string.settings_tb_board, R.string.settings_tb_board_text, vm.tablebase.boardHints) { vm.tablebase.toggleBoardHints() }

            if (section(R.string.book_choose)) Section(R.string.book_choose)
            if (hit(s(R.string.book_choose))) BookMovesRow(vm)
            val books = remember(vm.books.selected) { vm.books.available(listOf(vm.dbPath?.let { java.io.File(it).parentFile })) }
            if (hit(s(R.string.book_choose), *books.map { vm.books.label(it) }.toTypedArray())) Chips(books.map { it to vm.books.label(it) }, vm.books.selected) { vm.selectBook(it) }
            if (hit(s(R.string.book_import))) androidx.compose.material3.TextButton(onClick = { vm.pickBook?.invoke() }) { Text(stringResource(R.string.book_import)) }

            val c = vm.cloud
            if (section(R.string.panel_cloud)) Section(R.string.panel_cloud)
            // the four sources of the cloud panel (as the cloud window of Scid vs PC): one stored value with it
            val sources: List<Pair<Any, String>> = io.github.patrickric.scidpocket.CloudSource.entries.map { it to it.label } +
                io.github.patrickric.scidpocket.ExplorerSource.entries.map { it to stringResource(explorerName(it)) }
            if (hit(*sources.map { it.second }.toTypedArray())) Chips(sources, vm.cloudExplorer ?: c.source) { s ->
                if (s is io.github.patrickric.scidpocket.ExplorerSource) vm.changeCloudExplorer(s)
                else if (s is io.github.patrickric.scidpocket.CloudSource) { vm.changeCloudExplorer(null); c.changeSource(s) }
            }
            if (hit(s(R.string.cloud_online))) SwitchRow(R.string.cloud_online, null, c.online) { c.toggleOnline() }
            // tree, book and cloud: holding a line shows its move as an arrow (the same value as in their ▾ menus)
            if (hit(s(R.string.hold_arrow), s(R.string.hold_arrow_text), s(R.string.panel_tree))) SwitchRow(R.string.hold_arrow, R.string.hold_arrow_text, vm.holdArrow) { vm.toggleHoldArrow() }
            // Lichess Games of the tree panel: filter and access token (the same values as its ⚙)
            val lichessGames = hit(s(R.string.tree_lichess_games), "Lichess", "Elo", "Token")
            if (lichessGames) Label(stringResource(R.string.tree_lichess_games))
            if (lichessGames) LichessGamesFilter(vm)
            var tokenDialog by remember { androidx.compose.runtime.mutableStateOf(false) }
            if (lichessGames) TokenRow(vm) { tokenDialog = true }
            if (tokenDialog) LichessTokenDialog(vm) { tokenDialog = false }
            if (hit(s(R.string.cloud_max_age))) Label(stringResource(R.string.cloud_max_age))
            if (hit(s(R.string.cloud_max_age))) Chips(listOf(1, 30, 365).map { it to pluralStringResource(R.plurals.cloud_days, it, it) }, c.maxAgeDays) { c.changeMaxAge(it) }

            // the caches in one place (Patrick 16.11.)
            if (hit(s(R.string.settings_caches), "Cache")) {
                Label(stringResource(R.string.settings_caches))
                // the tree of a Scid base (the Lichess explorer has its own line below, not twice)
                val treeBase = vm.treeRefPath?.takeIf { !vm.treeIsExplorer } ?: vm.dbPath
                if (treeBase != null) Text(
                    stringResource(R.string.settings_cache_tree, baseLabel(treeBase), if (vm.treeIsExplorer) 0 else vm.treeCacheCount, if (vm.treeIsExplorer) 1000 else vm.treeCacheMax),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.settings_cache_masters, vm.masters.cacheCount, io.github.patrickric.scidpocket.MastersExplorer.CACHE_SIZE),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (vm.masters.prefillLeft > 0) Text(
                    stringResource(R.string.explorer_prefill, vm.masters.prefillLeft),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                )
                for (src in io.github.patrickric.scidpocket.CloudSource.entries) {
                    Text(
                        stringResource(R.string.settings_cache_cloud, src.label, c.countFor(src), io.github.patrickric.scidpocket.CloudFeatures.CACHE_SIZE),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val p = vm.puzzles
            if (section(R.string.tab_puzzles)) Section(R.string.tab_puzzles)
            if (hit(s(R.string.puzzle_difficulty))) Label(stringResource(R.string.puzzle_difficulty))
            if (hit(s(R.string.puzzle_difficulty))) Chips(io.github.patrickric.scidpocket.puzzle.Difficulty.entries.map { it to stringResource(it.label) }, p.difficulty) { p.changeDifficulty(it) }
            if (hit(s(R.string.puzzle_jump_next))) SwitchRow(R.string.puzzle_jump_next, null, p.jumpNext) { p.toggleJumpNext() }

            if (section(R.string.settings_about)) Section(R.string.settings_about)
            if (hit()) {
                val core = remember { try { ScidDatabase.coreVersion } catch (t: Throwable) { t.toString() } }
                Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.scid_core, core), style = MaterialTheme.typography.bodyMedium)
                if (e.engineName.isNotEmpty()) Text(e.engineName, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.settings_license), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp))
            }
        }
    }
}

/** Times per move for "Analyse game" (Patrick 16.11.). */
internal val ANNOTATE_SECONDS = listOf(0.01f, 0.1f, 0.2f, 0.5f, 1f, 2f, 5f)

/** Times per move for automatic replay (Patrick 16.11.: the same as for the analysis, from 0.1 s). */
internal val REPLAY_SECONDS = listOf(0.1f, 0.2f, 0.5f, 1f, 2f, 5f)

/**
 * The fixed times as chips, and "✎" for an own time ("user time", Patrick 16.11.), typed in seconds.
 * An own value that is not one of the chips keeps the ✎ chip selected and shows the field.
 */
@Composable
internal fun SecondsChooser(choices: List<Float>, value: Float, min: Float, onChange: (Float) -> Unit) {
    var own by remember { androidx.compose.runtime.mutableStateOf(value !in choices) }
    val initialText = if (value !in choices) secondsNumber(value) else ""
    var text by remember { androidx.compose.runtime.mutableStateOf(initialText) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in choices) FilterChip(selected = !own && value == c, onClick = { own = false; onChange(c) }, label = { Text(secondsText(c)) })
        val ownName = stringResource(R.string.time_own)
        FilterChip(
            selected = own, onClick = { own = true },
            label = { Text("✎" + if (own && text.isNotEmpty()) " " + text + " s" else "") },
            modifier = Modifier.semantics { contentDescription = ownName },
        )
    }
    if (own) {
        androidx.compose.material3.OutlinedTextField(
            text,
            { t ->
                text = t.filter { it.isDigit() || it == ',' || it == '.' }.take(6)
                text.replace(',', '.').toFloatOrNull()?.takeIf { it >= min }?.let { onChange(it.coerceAtMost(600f)) }
            },
            Modifier.fillMaxWidth().padding(top = 4.dp),
            label = { Text(stringResource(R.string.time_own_label, secondsNumber(min))) }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
        )
    }
}

/** "0,25" / "2" in the language of the phone. */
@Composable
internal fun secondsNumber(s: Float): String {
    val nf = java.text.NumberFormat.getNumberInstance(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    nf.maximumFractionDigits = 2
    return nf.format(s.toDouble())
}

/** "0,01 s", "0,5 s", "2 s" (no trailing zeros). */
@Composable
internal fun secondsText(s: Float): String {
    val nf = java.text.NumberFormat.getNumberInstance(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    nf.maximumFractionDigits = 2
    return nf.format(s.toDouble()) + " s"
}

/** Plain name of a quick action (without its state), for choosing it. */
internal fun quickName(a: io.github.patrickric.scidpocket.QuickAction): Int = when (a) {
    io.github.patrickric.scidpocket.QuickAction.Arrows -> R.string.quick_arrows
    io.github.patrickric.scidpocket.QuickAction.ArrowLabels -> R.string.arrow_labels
    io.github.patrickric.scidpocket.QuickAction.ArrowColors -> R.string.quick_arrow_colors
    io.github.patrickric.scidpocket.QuickAction.Autoplay -> R.string.quick_autoplay
    io.github.patrickric.scidpocket.QuickAction.Flip -> R.string.flip_board
    io.github.patrickric.scidpocket.QuickAction.Figurines -> R.string.menu_figurines
    io.github.patrickric.scidpocket.QuickAction.QuickMoves -> R.string.settings_quick_moves
    io.github.patrickric.scidpocket.QuickAction.Annotate -> R.string.menu_annotate
    io.github.patrickric.scidpocket.QuickAction.Play -> R.string.menu_play
    io.github.patrickric.scidpocket.QuickAction.Bookmark -> R.string.menu_bookmark
    io.github.patrickric.scidpocket.QuickAction.EngineLock -> R.string.engine_lock
    io.github.patrickric.scidpocket.QuickAction.Threat -> R.string.engine_threat
}

/** "Label (?): value ▾" in one line; a tap opens the list of choices; [help]: text behind (?). */
@Composable
internal fun <T> ChoiceRow(label: String, choices: List<Pair<T, String>>, selected: T, help: Int? = null, onSelect: (T) -> Unit) {
    var open by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                if (help != null) HelpButton(label, help)
            }
            Text(
                (choices.firstOrNull { it.first == selected }?.second ?: "") + " ▾",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((value, text) in choices) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text((if (value == selected) "● " else "○ ") + text) },
                    onClick = { open = false; onSelect(value) },
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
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

/** Personality of Rodent IV (Tal, Morphy …), shown only while Rodent IV is the engine; also in "Play". */
@Composable
internal fun PersonalityRow(vm: AppViewModel) {
    val e = vm.engine
    if (e.kind != io.github.patrickric.scidpocket.EngineKind.Rodent) return
    androidx.compose.runtime.LaunchedEffect(e.kind) { e.loadEngineInfo() }
    e.optionsVersion      // read: drawn again after a change
    val o = e.personalityOption ?: return
    val none = stringResource(R.string.engine_personality_none)
    ChoiceRow(stringResource(R.string.engine_personality), o.choices.map { it to if (it == o.default) none else it }, e.optionValue(o), help = R.string.help_opt_Personality) { e.setOption(o, it) }
}

/**
 * Up to which move the engine plays from the opening book, 0 = off (Patrick 20.11.); the same stored
 * value in the settings and in "Play". The book: Rodent IV its own (that of the personality), Stockfish
 * the book chosen in the app.
 */
@Composable
internal fun BookMovesRow(vm: AppViewModel) {
    val e = vm.engine
    val rodent = e.kind == io.github.patrickric.scidpocket.EngineKind.Rodent
    // Stockfish: not the book that follows Rodent's personality (Patrick 21.11./24.11.: "both?")
    val name = if (rodent) e.personalityOption?.let { o -> e.optionValue(o).takeIf { it != o.default } } ?: "Rodent" else vm.books.label(vm.books.playBook)
    e.optionsVersion      // read: the name follows the personality
    Text(
        if (e.bookMoves == 0) stringResource(R.string.play_book_off) else stringResource(R.string.play_book_moves, name, e.bookMoves),
        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp),
    )
    androidx.compose.material3.Slider(
        // whole moves, without 29 tick marks on the bar (they looked restless on the Moto G30)
        e.bookMoves.toFloat(), { e.changeBookMoves(kotlin.math.round(it).toInt()) },
        valueRange = 0f..io.github.patrickric.scidpocket.EngineFeatures.MAX_BOOK_MOVES.toFloat(),
    )
}

/**
 * A small (?) after a name: a tap shows a short explanation (Patrick 20.11.: "where it makes
 * sense", e.g. the options of the engines and the personalities of Rodent IV).
 */
@Composable
internal fun HelpButton(title: String, text: Int) {
    var open by remember { androidx.compose.runtime.mutableStateOf(false) }
    val description = stringResource(R.string.help)
    androidx.compose.foundation.layout.Box(
        Modifier.padding(start = 6.dp).size(28.dp).clickable { open = true }.semantics { contentDescription = "$description: $title" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(20.dp).border(1.5.dp, MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
    if (open) androidx.compose.material3.AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { Text(stringResource(text), Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { open = false }) { Text(stringResource(R.string.ok)) } },
    )
}

/** Explanation of an engine option for its (?), or null where the name says enough. */
internal fun optionHelp(name: String): Int? = when (name) {
    "Threads" -> R.string.help_opt_Threads
    "Hash" -> R.string.help_opt_Hash
    "Skill Level" -> R.string.help_opt_Skill_Level
    "Move Overhead" -> R.string.help_opt_Move_Overhead
    "TimeBuffer" -> R.string.help_opt_TimeBuffer
    "SyzygyProbeDepth" -> R.string.help_opt_SyzygyProbeDepth
    "Syzygy50MoveRule" -> R.string.help_opt_Syzygy50MoveRule
    "SyzygyProbeLimit" -> R.string.help_opt_SyzygyProbeLimit
    "MobilityRebalancing" -> R.string.help_opt_MobilityRebalancing
    "Personality" -> R.string.help_opt_Personality
    else -> null
}

/** The languages of Scid vs Qt, each under its own name (code for the locale, as stored in the settings). */
private val LANGUAGES = listOf(
    "cs" to "Čeština", "de" to "Deutsch", "el" to "Ελληνικά", "en" to "English", "es" to "Español",
    "fr" to "Français", "it" to "Italiano", "hu" to "Magyar", "nl" to "Nederlands", "nb" to "Norsk",
    "pl" to "Polski", "pt" to "Português", "pt-BR" to "Português (Brasil)", "ru" to "Русский",
    "sr-Latn" to "Srpski", "fi" to "Suomi", "sv" to "Svenska", "tr" to "Türkçe", "zh-CN" to "中文",
)
