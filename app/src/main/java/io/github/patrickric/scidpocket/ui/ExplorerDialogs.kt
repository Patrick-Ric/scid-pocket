package io.github.patrickric.scidpocket.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.MastersExplorer
import io.github.patrickric.scidpocket.R

/**
 * The personal Lichess access token, as the token dialog of Scid vs PC (cloud.tcl, ::cloud::tokenDialog):
 * an explanation, "Create token…" opens the page of Lichess, the user pastes the token ("lip_…") here.
 * The token is shown as dots (it is a password of the user's Lichess account for reading).
 */
@Composable
internal fun LichessTokenDialog(vm: AppViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(vm.masters.token) }
    AlertDialog(
        onDismissRequest = onClose,
        // short title: "Lichess-Zugangsschlüssel" broke inside the word on the Moto G30
        title = { Text(stringResource(R.string.explorer_token_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.explorer_token_help), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = {
                    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MastersExplorer.TOKEN_URL))) } catch (e: Exception) { }
                }) { Text(stringResource(R.string.explorer_token_create)) }
                OutlinedTextField(
                    text, { text = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("lip_…") }, visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.masters.changeToken(text); vm.refreshExplorer(); onClose() }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Filter of Lichess Games: time controls and average rating, chips as in the Lichess app (one stored value). */
@Composable
internal fun LichessGamesFilter(vm: AppViewModel) {
    val m = vm.masters
    Text(stringResource(R.string.explorer_speeds), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (sp in MastersExplorer.SPEEDS) {
            val on = sp in m.speeds
            FilterChip(selected = on, onClick = {
                m.changeFilter(if (on) m.speeds - sp else m.speeds + sp, m.ratings); vm.refreshExplorer()
            }, label = { Text(stringResource(speedName(sp))) })
        }
    }
    Text(stringResource(R.string.explorer_ratings), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (r in MastersExplorer.RATINGS) {
            val on = r in m.ratings
            FilterChip(selected = on, onClick = {
                m.changeFilter(m.speeds, if (on) m.ratings - r else m.ratings + r); vm.refreshExplorer()
            }, label = { Text(if (r == 0) "<1000" else r.toString()) })
        }
    }
}

/** Filter and token of Lichess Games in one dialog (the ⚙ of the tree panel). */
@Composable
internal fun LichessGamesDialog(vm: AppViewModel, onClose: () -> Unit) {
    var token by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.tree_lichess_games)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                LichessGamesFilter(vm)
                TokenRow(vm) { token = true }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.ok)) } },
    )
    if (token) LichessTokenDialog(vm) { token = false }
}

/** "Lichess access token: entered / missing" with a button to change it. */
@Composable
internal fun TokenRow(vm: AppViewModel, onEdit: () -> Unit) {
    val has = vm.masters.token.isNotEmpty()
    Text(
        stringResource(R.string.explorer_token) + ": " + stringResource(if (has) R.string.explorer_token_set else R.string.explorer_token_none),
        style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp),
    )
    OutlinedButton(onClick = onEdit) { Text(stringResource(R.string.explorer_token_edit)) }
}

internal fun speedName(sp: String): Int = when (sp) {
    "ultraBullet" -> R.string.speed_ultrabullet
    "bullet" -> R.string.speed_bullet
    "blitz" -> R.string.speed_blitz
    "rapid" -> R.string.speed_rapid
    "classical" -> R.string.speed_classical
    else -> R.string.speed_correspondence
}
