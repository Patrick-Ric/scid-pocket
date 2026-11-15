package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
    when (val d = vm.dialog) {
        null -> {}
        is Dialog.Discard -> Question(
            vm, R.string.discard_title, stringResource(R.string.discard_text), R.string.discard_yes,
        ) { d.action() }
        is Dialog.MakeWritable -> Question(
            vm, R.string.writable_title, stringResource(R.string.writable_text, vm.dbName ?: ""), R.string.writable_yes,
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
            it.toIntOrNull()?.let { n -> vm.jumpInList(n - 1) }
        }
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
    AlertDialog(
        onDismissRequest = { vm.dialog = null },
        title = { Text(stringResource(R.string.promotion_title)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                pieces.forEachIndexed { i, piece ->
                    val name = stringResource(names[i])
                    Canvas(Modifier.size(60.dp).clickable { vm.choosePromotion(d, piece) }.semantics { contentDescription = name }) {
                        drawPiece(piece, Offset.Zero, size.width)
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
