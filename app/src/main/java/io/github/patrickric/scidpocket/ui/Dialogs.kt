package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import org.petero.droidfish.gamelogic.MoveGen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import io.github.patrickric.scidpocket.PlayState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.Dialog
import io.github.patrickric.scidpocket.R
import org.petero.droidfish.gamelogic.Piece

/** Shows the dialog the view model asks for (AppViewModel.dialog). */
@Composable
fun Dialogs(vm: AppViewModel) {
    // Android 13+: the analysis notification (progress, cancel) needs the permission; the analysis
    // runs without it as well, only the notification stays hidden.
    val context = androidx.compose.ui.platform.LocalContext.current
    val notifications = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) {}
    fun askNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    when (val d = vm.dialog) {
        null -> {}
        is Dialog.Discard -> Question(
            vm, R.string.discard_title, stringResource(R.string.discard_text), R.string.discard_yes,
        ) { d.action() }
        is Dialog.MakeWritable -> Question(
            vm, R.string.writable_title, stringResource(R.string.writable_text, baseLabel(vm.dbPath)), R.string.writable_yes,
        ) { d.action() }
        is Dialog.ImportPgn -> Question(
            vm, R.string.import_title,
            stringResource(R.string.import_text, d.file.name, vm.importTarget(d.file).let { "${it.parentFile?.name}/${it.name}" }),
            R.string.import_yes,
        ) { vm.importPgn(d.file) }
        is Dialog.Promotion -> PromotionDialog(vm, d)
        is Dialog.Headers -> HeadersDialog(vm, d)
        Dialog.NewDatabase -> TextInput(vm, R.string.new_db_title, R.string.new_db_label, "", number = false, R.string.new_db_create) { vm.createDatabase(it) }
        Dialog.GoToGame -> TextInput(vm, R.string.goto_game_title, R.string.goto_game_label, "", number = true, R.string.goto_ok, stringResource(R.string.goto_game_range, vm.gameCount)) {
            it.toIntOrNull()?.let { n -> vm.jumpInList(vm.rowOf(n - 1)) }
        }
        Dialog.Play -> PlayDialog(vm)
        Dialog.Syzygy -> SyzygyDialog(vm)
        Dialog.Annotate -> AnnotateDialog(vm) { askNotifications() }
        Dialog.Replay -> ReplayDialog(vm)
        Dialog.EngineOptions -> EngineOptionsDialog(vm)
        is Dialog.EditMove -> EditMoveDialog(vm, d)
        is Dialog.MoveMenu -> MoveMenuDialog(vm, d)
        Dialog.GoToMove -> TextInput(vm, R.string.goto_move_title, R.string.goto_move_label, "", number = true, R.string.goto_ok) {
            it.toIntOrNull()?.let { n -> vm.goToMoveNumber(n) }
        }
    }
}

@Composable
private fun Question(vm: AppViewModel, title: Int, text: String, yes: Int, action: () -> Unit) {
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(title)) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { vm.dialog = null; action() }) { Text(stringResource(yes)) } },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun TextInput(vm: AppViewModel, title: Int, label: Int, initial: String, number: Boolean, ok: Int, hint: String? = null, action: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value, { value = if (number) it.filter(Char::isDigit).take(9) else it },
                label = { Text(stringResource(label)) }, singleLine = true,
                supportingText = hint?.let { { Text(it) } },
                keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            )
        },
        confirmButton = { TextButton(enabled = value.isNotBlank(), onClick = { vm.dialog = null; action(value) }) { Text(stringResource(ok)) } },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PromotionDialog(vm: AppViewModel, d: Dialog.Promotion) {
    val white = vm.position.whiteMove
    val pieces = if (white) listOf(Piece.WQUEEN, Piece.WROOK, Piece.WBISHOP, Piece.WKNIGHT) else listOf(Piece.BQUEEN, Piece.BROOK, Piece.BBISHOP, Piece.BKNIGHT)
    val names = listOf(R.string.piece_queen, R.string.piece_rook, R.string.piece_bishop, R.string.piece_knight)
    val pieceSet = LocalBoardStyle.current.pieceSet
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.promotion_title)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                pieces.forEachIndexed { i, piece ->
                    val name = stringResource(names[i])
                    Canvas(Modifier.size(60.dp).clickable { vm.choosePromotion(d, piece) }.semantics { contentDescription = name }) {
                        drawPiece(piece, Offset.Zero, size.width, pieceSet)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

private val HEADER_FIELDS = listOf(
    "White" to R.string.header_white, "Black" to R.string.header_black, "Event" to R.string.header_event,
    "Site" to R.string.header_site, "Date" to R.string.header_date, "Round" to R.string.header_round,
    "WhiteElo" to R.string.header_white_elo, "BlackElo" to R.string.header_black_elo,
)

@Composable
private fun HeadersDialog(vm: AppViewModel, d: Dialog.Headers) {
    val values = remember { HashMap<String, String>() }
    val fields = HEADER_FIELDS.map { (tag, label) ->
        var v by remember { mutableStateOf(vm.game.header(tag).let { if (it == "?" || it == "????.??.??") "" else it }) }
        values[tag] = v
        Triple(label, v) { new: String -> v = new }
    }
    var result by remember { mutableStateOf(vm.game.header("Result").ifEmpty { "*" }) }
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.headers_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((label, value, set) in fields) {
                    OutlinedTextField(value, set, label = { Text(stringResource(label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Text(stringResource(R.string.header_result), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in listOf("1-0", "1/2-1/2", "0-1", "*")) {
                        FilterChip(selected = result == r, onClick = { result = r }, label = { Text(if (r == "1/2-1/2") "½-½" else r) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.dialog = null
                val all = HashMap(values)
                // Empty fields are stored the PGN way.
                for (tag in listOf("White", "Black", "Event", "Site", "Round")) if (all[tag].isNullOrBlank()) all[tag] = "?"
                if (all["Date"].isNullOrBlank()) all["Date"] = "????.??.??"
                all["Result"] = result
                vm.setHeaders(all)
                if (d.thenSaveAsNew) vm.save(asNew = true)
            }) { Text(stringResource(if (d.thenSaveAsNew) R.string.menu_save else R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * One move: assessment (!, ?, ±, ...), comment text, and the variation commands of Scid vs PC and
 * the Lichess app (promote, make main line, delete variation, delete from here). For the root:
 * the comment before the first move.
 */
@Composable
private fun EditMoveDialog(vm: AppViewModel, d: Dialog.EditMove) {
    val n = d.node
    val root = n.isRoot
    val nags = remember { androidx.compose.runtime.mutableStateListOf<Int>().apply { addAll(n.nags) } }
    var text by remember { mutableStateOf(io.github.patrickric.scidpocket.chess.CommentData.parse(n.commentAfter).text) }
    fun toggle(nag: Int) {
        val tmp = io.github.patrickric.scidpocket.chess.Node(null, null, "").apply { this.nags.addAll(nags) }
        io.github.patrickric.scidpocket.chess.Nags.toggle(tmp, nag)
        nags.clear(); nags.addAll(tmp.nags)
    }
    fun apply() = vm.editMove(n, nags.toList(), text)
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = {
            Text(
                if (root) stringResource(R.string.edit_game_comment)
                else stringResource(R.string.edit_move_title, vm.game.moveNumber(n) + vm.showSan(n.san)),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!root) {
                    Text(stringResource(R.string.edit_move_nag), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (nag in io.github.patrickric.scidpocket.chess.Nags.MOVE) {
                            FilterChip(selected = nag in nags, onClick = { toggle(nag) }, label = { Text(NAG_TEXT[nag] ?: "$$nag") })
                        }
                    }
                    NagMeaning(nags.filter { it in io.github.patrickric.scidpocket.chess.Nags.MOVE })
                    Text(stringResource(R.string.edit_position_nag), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (nag in io.github.patrickric.scidpocket.chess.Nags.POSITION) {
                            FilterChip(selected = nag in nags, onClick = { toggle(nag) }, label = { Text(NAG_TEXT[nag] ?: "$$nag") })
                        }
                    }
                    NagMeaning(nags.filter { it in io.github.patrickric.scidpocket.chess.Nags.POSITION })
                }
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().padding(top = 4.dp),
                    label = { Text(stringResource(R.string.edit_comment)) }, minLines = 2, maxLines = 6,
                )
                if (!root && vm.engine.play == null) {
                    val start = n.variationStart
                    @Composable
                    fun command(label: Int, danger: Boolean = false, action: () -> Unit) {
                        TextButton(onClick = { apply(); vm.dialog = null; action() }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                            Text(
                                stringResource(label), Modifier.fillMaxWidth(),
                                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    if (start != null) {
                        command(R.string.edit_promote) { vm.promoteVariation(n, all = false) }
                        // only when promoting once does not reach the main line yet
                        if (start.parent?.isMainLine == false) command(R.string.edit_main_line) { vm.promoteVariation(n, all = true) }
                        command(R.string.edit_delete_variation, danger = true) { vm.deleteVariation(n) }
                    }
                    command(R.string.edit_delete_from_here, danger = true) { vm.deleteFromHere(n) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.dialog = null; apply() }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * DroidFish's "Edit game" menu (DroidFish.moveListMenuDialog, Patrick 16.11.): long press on a move
 * in the PGN panel. The same entries in the same order; only those that can be done are shown.
 */
@Composable
private fun MoveMenuDialog(vm: AppViewModel, d: Dialog.MoveMenu) {
    val n = d.node
    val playing = vm.engine.play != null
    val inCheck = MoveGen.inCheck(vm.game.positionAt(n))
    val items = buildList<Pair<Int, () -> Unit>> {
        add(R.string.move_menu_headers to { vm.dialog = Dialog.Headers(thenSaveAsNew = false) })
        if (!playing) add(R.string.move_menu_comment to { vm.dialog = Dialog.EditMove(n) })
        add(R.string.move_menu_eco to { vm.addOpeningName() })
        if (!playing && !n.isRoot) add(R.string.move_menu_truncate to { vm.deleteFromHere(n) })
        if (!playing && n.canMoveVariation(-1)) add(R.string.move_menu_var_up to { vm.moveVariation(n, -1) })
        if (!playing && n.canMoveVariation(1)) add(R.string.move_menu_var_down to { vm.moveVariation(n, 1) })
        if (!playing && !inCheck) add(R.string.move_menu_null to { vm.goTo(n, animate = false); vm.addNullMove() })
    }
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = {
            Text(
                stringResource(
                    R.string.move_menu_title,
                    if (n.isRoot) stringResource(R.string.move_menu_start) else vm.game.moveNumber(n) + vm.showSan(n.san),
                ),
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((label, action) in items) {
                    Text(
                        stringResource(label),
                        Modifier.fillMaxWidth().clickable { vm.dialog = null; action() }.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (label == R.string.move_menu_truncate) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** What the chosen assessment means ("⩲ White is slightly better"), for players who do not know the signs. */
@Composable
private fun NagMeaning(chosen: List<Int>) {
    val nag = chosen.firstOrNull() ?: return
    val res = NAG_MEANING[nag] ?: return
    Text(
        (NAG_TEXT[nag] ?: "") + "  " + stringResource(res),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val NAG_MEANING = mapOf(
    1 to R.string.nag_1, 2 to R.string.nag_2, 3 to R.string.nag_3, 4 to R.string.nag_4, 5 to R.string.nag_5, 6 to R.string.nag_6,
    10 to R.string.nag_10, 13 to R.string.nag_13, 14 to R.string.nag_14, 15 to R.string.nag_15,
    16 to R.string.nag_16, 17 to R.string.nag_17, 18 to R.string.nag_18, 19 to R.string.nag_19,
)

/** Automatic replay: time per move from 0.1 s or an own time (Patrick 16.11.). */
@Composable
private fun ReplayDialog(vm: AppViewModel) {
    var t by remember { mutableStateOf(vm.autoplaySeconds) }
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.replay_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.replay_text))
                SecondsChooser(REPLAY_SECONDS, t, 0.1f) { t = it }
            }
        },
        confirmButton = { TextButton(onClick = { vm.dialog = null; vm.startAutoplay(t) }) { Text(stringResource(R.string.replay_start)) } },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Analyse the game (again): time per move (or an own time), backwards or forwards as in Scid vs PC,
 * and from 0.2 s on the board and the engine can be watched. Below 0.2 s it always runs backwards and
 * without the board. A new analysis replaces the old one (Patrick 16.11.).
 */
@Composable
private fun AnnotateDialog(vm: AppViewModel, before: () -> Unit) {
    var t by remember { mutableStateOf(vm.annotateSeconds) }
    var forward by remember { mutableStateOf(vm.annotateForward) }
    var watch by remember { mutableStateOf(vm.annotateWatch) }
    val slow = t >= 0.2f
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.annotate_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.annotate_text2), style = MaterialTheme.typography.bodyMedium)
                if (vm.hasAnalysis) Text(stringResource(R.string.annotate_replace), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.annotate_time), style = MaterialTheme.typography.labelLarge)
                SecondsChooser(ANNOTATE_SECONDS, t, 0.01f) { t = it }
                Text(stringResource(R.string.annotate_direction), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !forward || !slow, onClick = { forward = false }, label = { Text("◀ " + stringResource(R.string.annotate_backward)) })
                    FilterChip(selected = forward && slow, enabled = slow, onClick = { forward = true }, label = { Text(stringResource(R.string.annotate_forward) + " ▶") })
                }
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = slow) { watch = !watch },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = watch && slow, onCheckedChange = null, enabled = slow)
                    Text(stringResource(R.string.annotate_watch), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                }
                if (!slow) Text(stringResource(R.string.annotate_fast_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.dialog = null
                before()
                vm.changeAnnotateSeconds(t)
                vm.changeAnnotateMode(forward, watch)
                vm.engine.annotate((t * 1000).toLong().coerceAtLeast(10), forward = forward && slow, watch = watch && slow)
                vm.showPanel(io.github.patrickric.scidpocket.Panel.Graph)
            }) { Text(stringResource(R.string.annotate_start)) }
        },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A question with one value to choose from a few (chips). */
@Composable
private fun ChoiceDialog(
    vm: AppViewModel, title: Int, text: String, ok: Int, choices: List<Float>, initial: Float,
    label: @Composable (Float) -> String, action: (Float) -> Unit,
) {
    var value by remember { mutableStateOf(if (initial in choices) initial else choices[choices.size / 2]) }
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in choices) FilterChip(selected = value == c, onClick = { value = c }, label = { Text(label(c)) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.dialog = null; action(value) }) { Text(stringResource(ok)) } },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Game against the engine from the current position: colour, time, strength (as "Play from this position" of Scid vs PC). */
@Composable
private fun PlayDialog(vm: AppViewModel) {
    // the choices of the last game are offered again (Patrick 15.11.); the colour follows the position
    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("scidpocket", android.content.Context.MODE_PRIVATE)
    var userWhite by remember { mutableStateOf(vm.position.whiteMove) }
    var clock by remember { mutableStateOf(prefs.getBoolean("play.clock", true)) }
    var minutes by remember { mutableStateOf(prefs.getFloat("play.minutes", 5f)) }
    var increment by remember { mutableStateOf(prefs.getFloat("play.increment", 3f)) }
    var perMove by remember { mutableStateOf(prefs.getFloat("play.perMove", 2f)) }
    var limit by remember { mutableStateOf(prefs.getBoolean("play.limit", false)) }
    var elo by remember { mutableStateOf(prefs.getFloat("play.elo", 1600f)) }
    var ponder by remember { mutableStateOf(prefs.getBoolean("play.ponder", false)) }
    var ownEngineTime by remember { mutableStateOf(prefs.getBoolean("play.ownEngineTime", false)) }
    var engineMinutes by remember { mutableStateOf(prefs.getFloat("play.engineMinutes", 1f)) }
    var engineIncrement by remember { mutableStateOf(prefs.getFloat("play.engineIncrement", 0f)) }
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.play_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.play_text), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.play_color), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = userWhite, onClick = { userWhite = true }, label = { Text(stringResource(R.string.header_white)) })
                    FilterChip(selected = !userWhite, onClick = { userWhite = false }, label = { Text(stringResource(R.string.header_black)) })
                }
                Text(stringResource(R.string.play_time), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = clock, onClick = { clock = true }, label = { Text(stringResource(R.string.play_clock)) })
                    FilterChip(selected = !clock, onClick = { clock = false }, label = { Text(stringResource(R.string.play_per_move)) })
                }
                if (clock) {
                    Text(pluralStringResource(if (ownEngineTime) R.plurals.play_your_minutes else R.plurals.play_minutes, minutes.toInt(), minutes.toInt()))
                    Slider(minutes, { minutes = it.toInt().toFloat() }, valueRange = 1f..60f)
                    Text(pluralStringResource(R.plurals.play_increment, increment.toInt(), increment.toInt()))
                    Slider(increment, { increment = it.toInt().toFloat() }, valueRange = 0f..30f)
                    // different times: e.g. the human 30 minutes, the engine 1 minute
                    Row(Modifier.fillMaxWidth().clickable { ownEngineTime = !ownEngineTime }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = ownEngineTime, onCheckedChange = null)
                        Text(stringResource(R.string.play_own_engine_time), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (ownEngineTime) {
                        Text(pluralStringResource(R.plurals.play_engine_minutes, engineMinutes.toInt(), engineMinutes.toInt()))
                        Slider(engineMinutes, { engineMinutes = it.toInt().toFloat() }, valueRange = 1f..60f)
                        Text(pluralStringResource(R.plurals.play_engine_increment, engineIncrement.toInt(), engineIncrement.toInt()))
                        Slider(engineIncrement, { engineIncrement = it.toInt().toFloat() }, valueRange = 0f..30f)
                    }
                } else {
                    Text(stringResource(R.string.seconds_per_move, perMove))
                    Slider(perMove, { perMove = (it * 2).toInt() / 2f }, valueRange = 0.5f..30f)
                }
                // engine and its personality (Rodent IV: Tal, Morphy …), the same stored values as in the settings
                val e = vm.engine
                Text(stringResource(R.string.engine_choose), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in io.github.patrickric.scidpocket.EngineKind.entries)
                        FilterChip(selected = e.kind == k, onClick = { e.changeEngine(k) }, label = { Text(k.label) })
                }
                PersonalityRow(vm)
                androidx.compose.runtime.LaunchedEffect(e.kind) { e.loadEngineInfo() }
                // Elo range of the engine (Stockfish 1320-3190, Rodent IV 800-2800)
                val range = e.eloRange ?: if (e.kind == io.github.patrickric.scidpocket.EngineKind.Rodent) 800..2800 else 1320..3190
                val shownElo = elo.coerceIn(range.first.toFloat(), range.last.toFloat())
                Text(stringResource(R.string.play_strength), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = !limit, onClick = { limit = false }, label = { Text(stringResource(R.string.play_full)) })
                    FilterChip(selected = limit, onClick = { limit = true }, label = { Text(stringResource(R.string.play_elo, shownElo.toInt())) })
                }
                if (limit) Slider(shownElo, { elo = (it / 10).toInt() * 10f }, valueRange = range.first.toFloat()..range.last.toFloat())
                BookMovesRow(vm)
                Row(Modifier.fillMaxWidth().clickable { ponder = !ponder }.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = ponder, onCheckedChange = null)
                    Text(stringResource(R.string.play_ponder), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.dialog = null
                prefs.edit().putBoolean("play.clock", clock).putFloat("play.minutes", minutes).putFloat("play.increment", increment)
                    .putFloat("play.perMove", perMove).putBoolean("play.limit", limit).putFloat("play.elo", elo).putBoolean("play.ponder", ponder)
                    .putBoolean("play.ownEngineTime", ownEngineTime).putFloat("play.engineMinutes", engineMinutes)
                    .putFloat("play.engineIncrement", engineIncrement).apply()
                vm.engine.startPlay(
                    PlayState(
                        userWhite,
                        baseMs = if (clock) minutes.toLong() * 60_000 else 0,
                        incMs = if (clock) increment.toLong() * 1000 else 0,
                        moveTimeMs = if (clock) 0 else (perMove * 1000).toLong(),
                        elo = if (limit) elo.toInt().coerceIn(vm.engine.eloRange ?: 0..9999) else 0,
                        bookMoves = vm.engine.bookMoves,
                        ponder = ponder,
                        engineBaseMs = if (clock && ownEngineTime) engineMinutes.toLong() * 60_000 else -1,
                        engineIncMs = if (clock && ownEngineTime) engineIncrement.toLong() * 1000 else -1,
                    )
                )
            }) { Text(stringResource(R.string.play_start)) }
        },
        dismissButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** All options the engine offers (UCI "option" lines), each with the editor that fits its type. */
@Composable
private fun EngineOptionsDialog(vm: AppViewModel) {
    val e = vm.engine
    e.optionsVersion      // read: values are drawn again after a change
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.menu_engine_options)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.options.isEmpty()) Text(e.error ?: stringResource(R.string.engine_starting))
                Text(e.engineName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (o in e.options) {
                    val value = e.optionValue(o)
                    // (?) with a short explanation where the name says too little (Patrick 20.11.)
                    val help = optionHelp(o.name)
                    when (o.type) {
                        "check" -> Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Row(Modifier.weight(1f), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text(o.name)
                                if (help != null) HelpButton(o.name, help)
                            }
                            Switch(checked = value == "true", onCheckedChange = { e.setOption(o, it.toString()) })
                        }
                        "combo" -> Column {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text(o.name, style = MaterialTheme.typography.labelLarge)
                                if (help != null) HelpButton(o.name, help)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                // Rodent's "---" (no personality) in words, as in the settings
                                val none = stringResource(R.string.engine_personality_none)
                                for (c in o.choices) FilterChip(selected = value == c, onClick = { e.setOption(o, c) }, label = { Text(if (o.name == "Personality" && c == o.default) none else c) })
                            }
                        }
                        else -> {
                            var text by remember(o.name) { mutableStateOf(value) }
                            val number = o.type == "spin"
                            val range = if (number && o.min != null && o.max != null) "${o.min} – ${o.max}" else null
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            OutlinedTextField(
                                text,
                                { new ->
                                    text = if (number) new.filter { it.isDigit() || it == '-' }.take(12) else new
                                    if (number) {
                                        val n = text.toLongOrNull()
                                        if (n != null && (o.min == null || n >= o.min!!) && (o.max == null || n <= o.max!!)) e.setOption(o, n.toString())
                                    } else e.setOption(o, text)
                                },
                                label = { Text(o.name) }, singleLine = true, modifier = Modifier.weight(1f),
                                supportingText = range?.let { { Text(it) } },
                                keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
                            )
                            if (help != null) HelpButton(o.name, help)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.ok)) } },
    )
}

/**
 * Syzygy tablebases (Patrick 16.11.: only this format, as easy as possible): the folders found
 * automatically, a folder to click through, switch off, and where the files come from.
 */
@Composable
private fun SyzygyDialog(vm: AppViewModel) {
    val e = vm.engine
    @Suppress("DEPRECATION")
    val root = android.os.Environment.getExternalStorageDirectory()
    var dir by remember { mutableStateOf(e.syzygyPath.takeIf { it.isNotEmpty() && it != "-" }?.let { java.io.File(it) }?.takeIf { it.isDirectory } ?: root) }
    val found = remember { io.github.patrickric.scidpocket.EngineFeatures.syzygyCandidates(root).map { it to io.github.patrickric.scidpocket.EngineFeatures.syzygyInfo(it) }.filter { it.second.first > 0 } }
    val here = remember(dir) { io.github.patrickric.scidpocket.EngineFeatures.syzygyInfo(dir) }
    val subdirs = remember(dir) { dir.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }?.sortedBy { it.name.lowercase() } ?: emptyList() }
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.syzygy_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val (n, pieces) = e.syzygyStatus
                Text(
                    if (n > 0) stringResource(R.string.syzygy_in_use, e.syzygyPath, n, pieces) else stringResource(R.string.syzygy_none),
                    style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
                // own files from anywhere (download folder, cloud), copied for the engine (Patrick 21.11., as DroidFish);
                // at the top, the folder list below can be long
                androidx.compose.material3.OutlinedButton(onClick = { vm.pickSyzygy?.invoke() }, enabled = !vm.syzygyImporting, modifier = Modifier.padding(top = 6.dp)) {
                    Text(stringResource(if (vm.syzygyImporting) R.string.syzygy_importing else R.string.syzygy_import))
                }
                if (found.isNotEmpty()) {
                    Text(stringResource(R.string.syzygy_found), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                    for ((f, info) in found) {
                        Text(
                            (if (f.path == e.syzygyPath) "● " else "○ ") + f.path + "  (" + stringResource(R.string.syzygy_files, info.first, info.second) + ")",
                            Modifier.fillMaxWidth().clickable { e.changeSyzygyPath(f.path); vm.dialog = null }.padding(vertical = 6.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Text(stringResource(R.string.syzygy_choose), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                Text(dir.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                if (dir != root && dir.parentFile != null) {
                    Text("↑ ..", Modifier.fillMaxWidth().clickable { dir = dir.parentFile!! }.padding(vertical = 6.dp))
                }
                for (d in subdirs.take(60)) {
                    Text("▸ " + d.name, Modifier.fillMaxWidth().clickable { dir = d }.padding(vertical = 6.dp), maxLines = 1)
                }
                androidx.compose.material3.Button(onClick = { e.changeSyzygyPath(dir.path); vm.dialog = null }, enabled = here.first > 0) {
                    Text(
                        if (here.first > 0) stringResource(R.string.syzygy_use_here, here.first, here.second) else stringResource(R.string.syzygy_no_files_here),
                    )
                }
                Text(stringResource(R.string.syzygy_where), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { vm.dialog = null }) { Text(stringResource(R.string.goto_ok)) } },
        dismissButton = { TextButton(onClick = { e.changeSyzygyPath("-"); vm.dialog = null }) { Text(stringResource(R.string.syzygy_off)) } },
    )
}
