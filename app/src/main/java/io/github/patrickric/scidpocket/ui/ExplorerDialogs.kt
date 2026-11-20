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
import androidx.compose.material3.RangeSlider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.roundToInt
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
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.MastersExplorer
import io.github.patrickric.scidpocket.R

/**
 * The personal Lichess access token, as the token dialog of Scid vs PC (cloud.tcl, ::cloud::tokenDialog):
 * an explanation, "Create token…" opens the page of Lichess, the user pastes the token ("lip_…") here.
 * The token stays readable while it is entered (Patrick 20.11.: to see typing errors).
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
                    label = { Text("lip_…") },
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
    // average rating as a bar with two handles, as decided for Scid vs PC (cloud.tcl ::cloud::sliderDraw):
    // the handles mark the LIMITS of the Lichess groups 0, 1000, 1200 … 2200, 2500, ∞ (mostly 200 apart),
    // at least one group between them; the range stands beside it as text ("1800-2000", "2000+")
    val bounds = MastersExplorer.RATINGS.size          // 9 groups -> 10 limits, index 9 = open end
    val lo0 = MastersExplorer.RATINGS.indexOf(m.ratings.minOrNull() ?: 2000).coerceAtLeast(0)
    val hi0 = MastersExplorer.RATINGS.indexOf(m.ratings.maxOrNull() ?: 2500).coerceAtLeast(lo0) + 1
    var range by remember(lo0, hi0) { mutableStateOf(lo0.toFloat()..hi0.toFloat()) }
    val lo = range.start.roundToInt()
    val hi = range.endInclusive.roundToInt()
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.explorer_ratings), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text(ratingText(lo, hi), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
    RangeSlider(
        value = range, steps = bounds - 1, valueRange = 0f..bounds.toFloat(),
        onValueChange = { r ->
            var a = r.start.roundToInt()
            var b = r.endInclusive.roundToInt()
            if (b <= a) { if (a == lo) b = a + 1 else a = b - 1 }       // at least one group
            range = a.coerceIn(0, bounds - 1).toFloat()..b.coerceIn(1, bounds).toFloat()
        },
        onValueChangeFinished = {
            val set = MastersExplorer.RATINGS.subList(range.start.roundToInt(), range.endInclusive.roundToInt()).toSet()
            if (set != m.ratings) { m.changeFilter(m.speeds, set); vm.refreshExplorer() }
        },
    )
    // the limits under the bar, each under its place; in two staggered rows, 10 numbers side by side
    // overlapped on the Moto G30 ("1000120014001600")
    BoxWithConstraints(Modifier.fillMaxWidth().height(32.dp)) {
        val inset = 10.dp                               // the track of RangeSlider starts a thumb radius in
        val step = (maxWidth - inset * 2) / bounds
        for (i in 0..bounds) {
            val label = if (i == bounds) "∞" else MastersExplorer.RATINGS[i].toString()
            Text(
                label, Modifier.offset(x = inset + step * i - 20.dp, y = if (i % 2 == 0) 0.dp else 15.dp).width(40.dp),
                style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1,
                color = if (i in lo..hi) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "1800-2000" for the groups between the limits [lo] and [hi]; "2000+" when the range is open at the top. */
internal fun ratingText(lo: Int, hi: Int): String {
    val r = MastersExplorer.RATINGS
    return if (hi >= r.size) "${r[lo]}+" else "${r[lo]}-${r[hi]}"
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
