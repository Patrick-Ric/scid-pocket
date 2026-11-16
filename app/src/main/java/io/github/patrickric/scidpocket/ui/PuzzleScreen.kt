package io.github.patrickric.scidpocket.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.chess.SquareMark
import io.github.patrickric.scidpocket.puzzle.Difficulty
import io.github.patrickric.scidpocket.puzzle.Feedback
import io.github.patrickric.scidpocket.puzzle.PuzzleTrainer
import org.petero.droidfish.gamelogic.MoveGen
import org.petero.droidfish.gamelogic.Piece

private val Good = Color(0xFF629924)        // Lichess green
private val Bad = Color(0xFFCC3333)         // Lichess red

/**
 * The puzzle trainer, built after the puzzle screen of the Lichess app: board at the top (in the same
 * place as on the main screen), below it the feedback ("Your turn", "Best move!", "That's not the
 * move!"), the puzzles of this session as small squares, and the buttons.
 */
@Composable
fun PuzzleScreen(vm: AppViewModel, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val p = vm.puzzles
    LaunchedEffect(Unit) { vm.openPuzzles() }
    if (p.showHistory) {
        BackHandler { p.showHistory = false }
        HistoryList(p, modifier, onClose = { p.showHistory = false })
        return
    }
    if (p.showThemes) {
        BackHandler { p.showThemes = false }
        ThemeList(p, modifier, onClose = { p.showThemes = false })
        return
    }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize()) {
    if (isLandscape(maxWidth, maxHeight) && p.error == null && p.preparing < 0f) {
        // landscape: board on the left, header and controls on the right
        Row(Modifier.fillMaxSize()) {
            PuzzleBoard(p, Modifier.fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight()) {
                PuzzleHeader(p, onMenu, onThemes = { p.showThemes = true })
                PuzzleControls(vm, p)
            }
        }
        return@BoxWithConstraints
    }
    Column(Modifier.fillMaxSize()) {
        PuzzleHeader(p, onMenu, onThemes = { p.showThemes = true })
        val err = p.error
        when {
            err != null -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(err, color = MaterialTheme.colorScheme.error)
                Button(onClick = p::start) { Text(stringResource(R.string.puzzle_retry)) }
            }
            p.preparing >= 0f -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.puzzle_preparing, (p.preparing * 100).toInt()), style = MaterialTheme.typography.bodyLarge)
                LinearProgressIndicator(progress = { p.preparing }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.puzzle_preparing_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> { PuzzleBoard(p, Modifier.fillMaxWidth()); PuzzleControls(vm, p) }
        }
    }
    }
}

@Composable
private fun PuzzleHeader(p: PuzzleTrainer, onMenu: () -> Unit, onThemes: () -> Unit) {
    val names = stringArrayResource(R.array.puzzle_theme_names)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MenuButton(onMenu)
        Column(Modifier.weight(1f).clickable(onClick = onThemes).padding(vertical = 4.dp)) {
            Text(stringResource(R.string.tab_puzzles), style = MaterialTheme.typography.titleSmall)
            Text(
                names.getOrElse(p.theme) { "" } + " ▾",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // the user's puzzle rating, with "?" while it is provisional (as on Lichess)
        Column(horizontalAlignment = Alignment.End) {
            Text(
                Math.round(p.rating.rating).toString() + if (p.rating.provisional) "?" else "",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            )
            if (p.ratingDiff != 0) {
                Text(
                    (if (p.ratingDiff > 0) "+" else "") + p.ratingDiff,
                    style = MaterialTheme.typography.labelMedium, color = if (p.ratingDiff > 0) Good else Bad,
                )
            }
        }
        // the history always one tap away (Patrick 16.11.: it must be easy to reach)
        val historyText = stringResource(R.string.puzzle_history)
        IconButton(onClick = { p.showHistory = true }) {
            // in the colour of the other controls (Patrick 16.11.: fitting the whole design)
            Icon(AppIcons.History, historyText, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
        }
        PuzzleMenu(p)
    }
}

@Composable
private fun PuzzleMenu(p: PuzzleTrainer) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.puzzle_menu)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                stringResource(R.string.puzzle_difficulty), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
            for (d in Difficulty.entries) {
                DropdownMenuItem(
                    text = { Text((if (d == p.difficulty) "● " else "○ ") + stringResource(d.label)) },
                    onClick = { open = false; p.changeDifficulty(d) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text((if (p.jumpNext) "☑ " else "☐ ") + stringResource(R.string.puzzle_jump_next)) },
                onClick = { open = false; p.toggleJumpNext() },
            )
            DropdownMenuItem(text = { Text(stringResource(R.string.flip_board)) }, onClick = { open = false; p.flipped = !p.flipped })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.puzzle_history)) }, onClick = { open = false; p.showHistory = true })
        }
    }
}

@Composable
private fun PuzzleBoard(p: PuzzleTrainer, modifier: Modifier) {
    val pos = p.position
    BoardView(
        position = pos,
        flipped = p.flipped,
        selected = p.selected,
        lastMove = p.node.move,
        onSquare = p::onSquare,
        targets = p.targets,
        checkSquare = if (MoveGen.inCheck(pos)) pos.getKingSq(pos.whiteMove) else -1,
        marks = if (p.hintSquare >= 0) listOf(SquareMark('G', p.hintSquare)) else emptyList(),
        slide = p.slide,
        onDragStart = p::onDragStart,
        onDrop = p::onDrop,
        modifier = modifier,
    )
}

@Composable
private fun ColumnScope.PuzzleControls(vm: AppViewModel, p: PuzzleTrainer) {
    FeedbackRow(p)
    if (p.done) PuzzleInfo(p)
    SessionRow(p)
    Spacer(Modifier.weight(1f))
    HorizontalDivider()
    // Bottom bar as in the Lichess app: symbol above a short label.
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        // the themes (as the Lichess app and Scid vs PC) are always one tap away
        BarButton("☰", stringResource(R.string.puzzle_themes_short), weight = 0.8f, onClick = { p.showThemes = true })
        if (!p.done) {
            BarButton("💡", stringResource(R.string.puzzle_hint), enabled = p.hintSquare < 0 && p.feedback != Feedback.Loading, onClick = p::hint)
            BarButton("⚑", stringResource(R.string.puzzle_solution), onClick = p::showSolution)
        } else {
            BarButton("◀", stringResource(R.string.go_back), enabled = p.canStepBack, weight = 0.6f, showLabel = false, onClick = p::stepBack)
            BarButton("▶", stringResource(R.string.go_forward), enabled = p.canStepForward, weight = 0.6f, showLabel = false, onClick = p::stepForward)
            BarButton("🔬", stringResource(R.string.puzzle_analysis), onClick = vm::analysePuzzle)
            BarButton("→", stringResource(R.string.puzzle_continue), highlight = true, onClick = p::next)
        }
    }
    val choices = p.promotion
    if (choices != null) {
        val white = p.position.whiteMove
        val pieces = if (white) listOf(Piece.WQUEEN, Piece.WROOK, Piece.WBISHOP, Piece.WKNIGHT) else listOf(Piece.BQUEEN, Piece.BROOK, Piece.BBISHOP, Piece.BKNIGHT)
        val pieceSet = LocalBoardStyle.current.pieceSet
        AlertDialog(
            onDismissRequest = { p.choosePromotion(null) },
            title = { Text(stringResource(R.string.promotion_title)) },
            text = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    for (piece in pieces) {
                        Canvas(Modifier.size(60.dp).clickable { p.choosePromotion(choices.firstOrNull { it.promoteTo == piece }) }) {
                            drawPiece(piece, Offset.Zero, size.width, pieceSet)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { p.choosePromotion(null) }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BarButton(
    symbol: String, label: String, enabled: Boolean = true, weight: Float = 1f, highlight: Boolean = false, showLabel: Boolean = true, onClick: () -> Unit,
) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        highlight -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        Modifier.weight(weight).clickable(enabled = enabled, onClick = onClick).padding(vertical = 6.dp)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(symbol, fontSize = if (showLabel) 20.sp else 24.sp, color = color)
        if (showLabel) Text(
            label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Icon and two lines, as PuzzleFeedbackWidget of the Lichess app. */
@Composable
private fun FeedbackRow(p: PuzzleTrainer) {
    val (icon, color) = when (p.feedback) {
        Feedback.BestMove, Feedback.Success -> "✓" to Good
        Feedback.NotTheMove -> "✗" to Bad
        Feedback.Complete -> "✓" to MaterialTheme.colorScheme.outline
        else -> (if (p.userWhite) "♔" else "♚") to MaterialTheme.colorScheme.surfaceVariant
    }
    val (title, text) = when (p.feedback) {
        Feedback.Loading, Feedback.YourTurn -> stringResource(R.string.puzzle_your_turn) to
            stringResource(if (p.userWhite) R.string.puzzle_find_white else R.string.puzzle_find_black)
        Feedback.BestMove -> stringResource(R.string.puzzle_best_move) to stringResource(R.string.puzzle_keep_going)
        Feedback.NotTheMove -> stringResource(R.string.puzzle_not_the_move) to stringResource(R.string.puzzle_try_something_else)
        Feedback.Success -> stringResource(R.string.puzzle_success) to ratingText(p)
        Feedback.Complete -> stringResource(R.string.puzzle_complete) to ratingText(p)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            Text(icon, fontSize = 24.sp, color = if (color == MaterialTheme.colorScheme.surfaceVariant) MaterialTheme.colorScheme.onSurfaceVariant else Color.White)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ratingText(p: PuzzleTrainer): String =
    if (p.ratingDiff != 0) stringResource(R.string.puzzle_rating_x, Math.round(p.rating.rating).toString()) + "  (" + (if (p.ratingDiff > 0) "+" else "") + p.ratingDiff + ")"
    else stringResource(if (p.hintUsed) R.string.puzzle_hint_unrated else R.string.puzzle_not_rated)

/** After the puzzle: its rating and themes (Lichess shows them only then). */
@Composable
private fun PuzzleInfo(p: PuzzleTrainer) {
    val names = stringArrayResource(R.array.puzzle_theme_names)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            stringResource(R.string.puzzle_info, p.puzzleId, p.puzzleRating),
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
        )
        Text(
            p.puzzleThemes.joinToString(" · ") { names.getOrElse(it) { "" } },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The puzzles of this session as green and red squares (PuzzleSessionWidget of the Lichess app). */
@Composable
private fun SessionRow(p: PuzzleTrainer) {
    if (p.session.isEmpty()) return
    val state = rememberLazyListState()
    LaunchedEffect(p.session.size) { state.animateScrollToItem(p.session.size - 1) }
    LazyRow(
        Modifier.fillMaxWidth().padding(top = 10.dp), state = state,
        horizontalArrangement = Arrangement.spacedBy(5.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
    ) {
        items(p.session, key = { it.index }) { item ->
            val current = item.index == p.index
            Box(
                Modifier.size(30.dp).background(if (current) Color.Gray else if (item.won) Good else Bad, RoundedCornerShape(5.dp))
                    .clickable { if (!current) p.open(item.index) },
                contentAlignment = Alignment.Center,
            ) { Text(if (item.won) "✓" else "✗", color = Color.White, fontSize = 15.sp) }
        }
    }
}

/** All themes in the groups of the Lichess app, with the number of puzzles. */
@Composable
private fun ThemeList(p: PuzzleTrainer, modifier: Modifier, onClose: () -> Unit) {
    val names = stringArrayResource(R.array.puzzle_theme_names)
    val descriptions = stringArrayResource(R.array.puzzle_theme_descriptions)
    val categories = stringArrayResource(R.array.puzzle_categories)
    val sizes = stringArrayResource(R.array.puzzle_category_sizes).map { it.toInt() }
    val keys = stringArrayResource(R.array.puzzle_category_keys)
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) }
            Text(stringResource(R.string.puzzle_themes_title), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(Modifier.weight(1f)) {
            var k = 0
            for ((c, title) in categories.withIndex()) {
                val group = keys.drop(k).take(sizes[c])
                k += sizes[c]
                item(key = "c$c") {
                    Text(
                        title, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(group, key = { "c$c-$it" }) { key ->
                    val t = p.themeKeys.indexOf(key)
                    val selected = t == p.theme
                    Row(
                        Modifier.fillMaxWidth().clickable { p.changeTheme(t); onClose() }
                            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(names.getOrElse(t) { key }, style = MaterialTheme.typography.bodyLarge)
                            Text(descriptions.getOrElse(t) { "" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            p.themeCounts.getOrElse(t) { 0 }.toString(), Modifier.padding(start = 10.dp),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/**
 * The puzzle history as the table of Scid vs PC (Patrick 16.11., without the "#" column): theme,
 * rating, time, date, tries; solved green, failed red. A tap opens the puzzle again (not rated).
 */
@Composable
private fun HistoryList(p: PuzzleTrainer, modifier: Modifier, onClose: () -> Unit) {
    val names = stringArrayResource(R.array.puzzle_theme_names)
    val dateFormat = remember { java.text.SimpleDateFormat("yy-MM-dd", java.util.Locale.ROOT) }
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) }
            Text(stringResource(R.string.puzzle_history), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            val won = p.history.count { it.won }
            if (p.history.isNotEmpty()) {
                Text(
                    "$won/${p.history.size}  (${won * 100 / p.history.size} %)", Modifier.padding(end = 16.dp),
                    style = MaterialTheme.typography.labelLarge, color = dim,
                )
            }
        }
        @Composable
        fun cells(theme: String, rating: String, time: String, date: String, tries: String, style: androidx.compose.ui.text.TextStyle) {
            Text(theme, Modifier.weight(1f), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(rating, Modifier.width(52.dp), style = style, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text(time, Modifier.width(52.dp), style = style, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text(date, Modifier.width(76.dp), style = style, textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text(tries, Modifier.width(44.dp), style = style, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
            cells(
                stringResource(R.string.history_theme), stringResource(R.string.history_rating), stringResource(R.string.history_time),
                stringResource(R.string.history_date), stringResource(R.string.history_tries), MaterialTheme.typography.labelMedium.copy(color = dim),
            )
        }
        HorizontalDivider()
        if (p.history.isEmpty()) {
            Text(stringResource(R.string.history_empty), Modifier.padding(16.dp), color = dim)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(p.history.size) { i ->
                val h = p.history[i]
                val seconds = h.timeMs / 1000
                Row(
                    Modifier.fillMaxWidth().background((if (h.won) Good else Bad).copy(alpha = 0.22f))
                        .clickable { p.showHistory = false; p.open(h.index) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    cells(
                        names.getOrElse(h.theme) { "" }, h.rating.toString(), String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
                        dateFormat.format(java.util.Date(h.date)), h.tries.toString(), MaterialTheme.typography.bodyMedium,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surface)
            }
        }
    }
}
