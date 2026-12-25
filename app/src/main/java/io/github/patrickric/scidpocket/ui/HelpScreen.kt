package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.patrickric.scidpocket.R

/** Help: one section per area, tap a title to open or close it (English and German; other languages show English). */
@Composable
fun HelpScreen(onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val titles = stringArrayResource(R.array.help_titles)
    val bodies = stringArrayResource(R.array.help_bodies)
    val open = remember { mutableStateListOf<Int>() }
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MenuButton(onMenu)
            Text(stringResource(R.string.help_title), style = MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider()
        LazyColumn(Modifier.weight(1f)) {
            items(titles.size) { i ->
                val shown = i in open
                Text(
                    (if (shown) "▾  " else "▸  ") + titles[i],
                    Modifier.fillMaxWidth().clickable { if (shown) open.remove(i) else open.add(i) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (shown) Text(
                    bodies.getOrElse(i) { "" },
                    Modifier.padding(start = 36.dp, end = 16.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider()
            }
        }
    }
}
