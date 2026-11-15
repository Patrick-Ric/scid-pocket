package io.github.patrickric.scidpocket.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.Dialog
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.UiMessage
import io.github.patrickric.scidpocket.chess.CommentData
import io.github.patrickric.scidpocket.chess.Eval
import io.github.patrickric.scidpocket.chess.GameTree
import io.github.patrickric.scidpocket.chess.Node
import io.github.patrickric.scidpocket.chess.annotation
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position

@Composable
fun GameScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        GameHeaderBar(vm)
        val note = remember(vm.node, vm.treeVersion) { vm.node.annotation }
        BoardView(
            position = vm.position,
            flipped = vm.flipped,
            selected = vm.selectedSquare,
            lastMove = vm.node.move,
            onSquare = vm::onSquareTapped,
            targets = vm.targets,
            checkSquare = vm.checkSquare,
            arrows = note.arrows,
            marks = note.marks,
            slide = vm.slide,
            onDragStart = vm::onDragStart,
            onDrop = vm::onDrop,
            modifier = Modifier.fillMaxWidth(),
        )
        InfoBar(vm.position, note)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavButton("⏮", stringResource(R.string.go_start), Modifier.weight(1f), vm::goStart)
            NavButton("◀", stringResource(R.string.go_back), Modifier.weight(1.4f), vm::goBack)
            NavButton("▶", stringResource(R.string.go_forward), Modifier.weight(1.4f), vm::goForward)
            NavButton("⏭", stringResource(R.string.go_end), Modifier.weight(1f), vm::goEnd)
            NavButton("⇅", stringResource(R.string.flip_board), Modifier.weight(1f)) { vm.flipped = !vm.flipped }
        }
        val linkColor = MaterialTheme.colorScheme.onSurface
        val variationColor = MaterialTheme.colorScheme.onSurfaceVariant
        val commentColor = MaterialTheme.colorScheme.tertiary
        val currentBackground = MaterialTheme.colorScheme.primaryContainer
        // treeVersion and node are read here so that the text is rebuilt when they change.
        val moveText = remember(vm.game, vm.treeVersion, vm.node, vm.collapsed, vm.figurines) {
            buildMoveText(
                vm.game, vm.node, vm.collapsed, vm.figurines,
                linkColor, variationColor, commentColor, currentBackground, vm::goTo, vm::toggleCollapsed,
            )
        }
        if (moveText.text.isEmpty()) {
            Text(
                stringResource(R.string.no_game_info),
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val scroll = rememberScrollState()
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            // Keep the current move in view (when stepping through the game or during autoplay).
            LaunchedEffect(moveText.currentOffset, layout) {
                val l = layout ?: return@LaunchedEffect
                if (moveText.currentOffset < 0 || moveText.currentOffset > l.layoutInput.text.length) return@LaunchedEffect
                val line = l.getLineForOffset(moveText.currentOffset)
                val top = l.getLineTop(line)
                val bottom = l.getLineBottom(line)
                val view = scroll.viewportSize
                if (view > 0 && (top < scroll.value || bottom > scroll.value + view)) {
                    scroll.animateScrollTo((top - view / 3f).toInt().coerceAtLeast(0))
                }
            }
            Text(
                moveText.text,
                Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                onTextLayout = { layout = it },
            )
        }
    }
}

@Composable
private fun GameHeaderBar(vm: AppViewModel) {
    val g = vm.game
    val white = g.header("White")
    val black = g.header("Black")
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        vm.treeVersion          // read, so that edited header data is drawn again
        Column(Modifier.weight(1f)) {
            val names = if (white.isBlankName() && black.isBlankName()) {
                stringResource(R.string.new_game)
            } else {
                player(white, g.header("WhiteElo")) + " – " + player(black, g.header("BlackElo"))
            }
            val title = if (vm.modified) "● $names" else names
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOf(g.header("Result"), g.header("Event").trim(), g.header("Date").replace(".??", "").replace("????", ""))
                .filter { it.isNotEmpty() && it != "?" && it != "*" }.joinToString("  ·  ")
            val number = if (vm.gameIndex >= 0) stringResource(R.string.game_number, vm.gameIndex + 1, vm.gameCount) else ""
            val changed = if (vm.modified) stringResource(R.string.not_saved) else ""
            val line2 = listOf(changed, number, details).filter { it.isNotEmpty() }.joinToString("  ·  ")
            if (line2.isNotEmpty()) {
                Text(
                    line2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (vm.gameIndex >= 0) {
            val prev = stringResource(R.string.previous_game)
            val next = stringResource(R.string.next_game)
            TextButton(onClick = { vm.loadGame(vm.gameIndex - 1) }, enabled = vm.gameIndex > 0, modifier = Modifier.semantics { contentDescription = prev }) { Text("‹", fontSize = 22.sp) }
            TextButton(onClick = { vm.loadGame(vm.gameIndex + 1) }, enabled = vm.gameIndex < vm.gameCount - 1, modifier = Modifier.semantics { contentDescription = next }) { Text("›", fontSize = 22.sp) }
        }
        GameMenu(vm)
    }
}

private fun String.isBlankName() = isEmpty() || this == "?"

@Composable
private fun GameMenu(vm: AppViewModel) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.menu_share)
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.menu_game)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(text: Int, enabled: Boolean = true, action: () -> Unit) {
                DropdownMenuItem(text = { Text(stringResource(text)) }, enabled = enabled, onClick = { open = false; action() })
            }
            val headersMissing = vm.game.header("White").isBlankName() && vm.game.header("Black").isBlankName()
            if (vm.gameIndex >= 0) item(R.string.menu_save, enabled = vm.modified) { vm.save(asNew = false) }
            item(R.string.menu_save_new) {
                if (vm.dbName == null) vm.save(asNew = true)            // explains that a database is needed
                else if (headersMissing) vm.dialog = Dialog.Headers(thenSaveAsNew = true)
                else vm.save(asNew = true)
            }
            item(R.string.menu_headers) { vm.dialog = Dialog.Headers(thenSaveAsNew = false) }
            item(R.string.menu_new_game) { vm.newGame() }
            HorizontalDivider()
            item(R.string.menu_goto_move, enabled = vm.game.root.children.isNotEmpty()) { vm.dialog = Dialog.GoToMove }
            item(if (vm.autoplay) R.string.menu_autoplay_stop else R.string.menu_autoplay, enabled = vm.autoplay || vm.node.mainChild != null) { vm.toggleAutoplay() }
            if (vm.gameIndex >= 0) item(if (vm.isBookmarked) R.string.menu_bookmark_remove else R.string.menu_bookmark) { vm.toggleBookmark() }
            HorizontalDivider()
            item(if (vm.figurines) R.string.menu_letters else R.string.menu_figurines) { vm.toggleFigurines() }
            if (remember(vm.game, vm.treeVersion) { vm.hasVariations }) {
                item(if (vm.collapsed.isEmpty()) R.string.menu_fold_all else R.string.menu_unfold_all) { vm.collapseAll(vm.collapsed.isEmpty()) }
            }
            HorizontalDivider()
            item(R.string.menu_copy_pgn) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("PGN", vm.currentPgn()))
                vm.message = UiMessage(R.string.pgn_copied)
            }
            item(R.string.menu_paste_pgn) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                if (text.isBlank()) vm.message = UiMessage(R.string.no_pgn_found) else vm.receivePgn("clipboard", text)
            }
            item(R.string.menu_share) {
                val send = Intent(Intent.ACTION_SEND).setType("application/x-chess-pgn")
                    .putExtra(Intent.EXTRA_TEXT, vm.currentPgn())
                    .putExtra(Intent.EXTRA_SUBJECT, vm.game.header("White") + " - " + vm.game.header("Black"))
                context.startActivity(Intent.createChooser(send, shareTitle))
            }
        }
    }
}

private fun player(name: String, elo: String): String =
    if (elo.isEmpty() || elo == "0" || elo == "?") name else "$name ($elo)"

@Composable
private fun NavButton(symbol: String, description: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier.semantics { contentDescription = description }) {
        Text(symbol, fontSize = 18.sp)
    }
}

// ---------------------------------------------------------------------------- material, score, clock

private val MATERIAL_ORDER = intArrayOf(Piece.WQUEEN, Piece.WROOK, Piece.WBISHOP, Piece.WKNIGHT, Piece.WPAWN)
private val MATERIAL_VALUE = intArrayOf(9, 5, 3, 3, 1)
private const val MATERIAL_SYMBOLS = "♛♜♝♞♟"

/** Pieces one side has more than the other, for example "♝♟ +4" (White) and "♜" (Black). */
internal fun materialDifference(pos: Position): Pair<String, String> {
    val white = StringBuilder()
    val black = StringBuilder()
    var points = 0
    for (i in MATERIAL_ORDER.indices) {
        var w = 0
        var b = 0
        val wp = MATERIAL_ORDER[i]
        val bp = wp + (Piece.BKING - Piece.WKING)
        for (sq in 0 until 64) { val p = pos.getPiece(sq); if (p == wp) w++ else if (p == bp) b++ }
        repeat(w - b) { white.append(MATERIAL_SYMBOLS[i]) }
        repeat(b - w) { black.append(MATERIAL_SYMBOLS[i]) }
        points += (w - b) * MATERIAL_VALUE[i]
    }
    if (points > 0) white.append(" +").append(points)
    if (points < 0) black.append(" +").append(-points)
    return white.toString() to black.toString()
}

internal fun evalText(e: Eval): String = when {
    e.mate != null -> "#${e.mate}"
    else -> { val p = e.pawns ?: 0.0; (if (p > 0) "+" else "") + Eval.formatPawns(p) }
}

@Composable
private fun InfoBar(pos: Position, note: CommentData) {
    val (white, black) = remember(pos) { materialDifference(pos) }
    val whiteLabel = stringResource(R.string.white_short)
    val blackLabel = stringResource(R.string.black_short)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        val material = listOfNotNull(
            white.takeIf { it.isNotEmpty() }?.let { "$whiteLabel $it" },
            black.takeIf { it.isNotEmpty() }?.let { "$blackLabel $it" },
        ).joinToString("   ")
        Text(material, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val right = listOfNotNull(
            note.eval?.let { evalText(it) },
            note.clock?.let { "⏱ " + CommentData.formatTime(it) },
            note.moveTime?.let { "Δ " + CommentData.formatTime(it) },
        ).joinToString("   ")
        Text(right, style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------- move list

private val NAG_TEXT = mapOf(
    1 to "!", 2 to "?", 3 to "!!", 4 to "??", 5 to "!?", 6 to "?!", 7 to "□",
    10 to "=", 13 to "∞", 14 to "⩲", 15 to "⩱", 16 to "±", 17 to "∓", 18 to "+−", 19 to "−+",
    22 to "⨀", 23 to "⨀", 32 to "⟳", 33 to "⟳", 36 to "→", 37 to "→", 40 to "↑", 41 to "↑",
    132 to "⇆", 133 to "⇆", 146 to "N",
)

private val FIGURINE = mapOf('K' to '♔', 'Q' to '♕', 'R' to '♖', 'B' to '♗', 'N' to '♘')

internal fun figurine(san: String): String =
    if (san.startsWith("O-")) san else buildString { for (c in san) append(FIGURINE[c] ?: c) }

internal class MoveText(val text: AnnotatedString, val currentOffset: Int)

/**
 * The whole game as one text; every move can be tapped. Variations are in round brackets;
 * a tap on the opening bracket folds the variation to "(…)", a tap on that unfolds it.
 * Of the comments only the free text is shown (commands like [%eval] appear on the board and below it).
 */
private fun buildMoveText(
    game: GameTree, current: Node, collapsed: Set<Node>, figurines: Boolean,
    moveColor: Color, variationColor: Color, commentColor: Color, currentBackground: Color,
    onMove: (Node) -> Unit, onFold: (Node) -> Unit,
): MoveText {
    var currentOffset = -1
    val text = buildAnnotatedString {
        val commentStyle = SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)
        // Moves are links, but should not look like web links (no underline).
        val plainLink = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.None))
        val bracketStyle = SpanStyle(color = variationColor, fontWeight = FontWeight.Bold)

        /** Appends the visible part of a comment; returns false if there is nothing to show. */
        fun comment(raw: String): Boolean {
            if (raw.isEmpty()) return false
            val shown = if (raw.contains("[%")) CommentData.parse(raw).text else raw
            if (shown.isEmpty()) return false
            withStyle(commentStyle) { append(shown) }
            append(' ')
            return true
        }

        /** Returns true if a comment was shown after the move (then the next move needs its number). */
        fun move(n: Node, forceNumber: Boolean, depth: Int): Boolean {
            comment(n.commentBefore)
            val number = game.moveNumber(n)
            val white = !number.endsWith("...")
            val style = SpanStyle(
                color = if (depth == 0) moveColor else variationColor,
                fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                background = if (n === current) currentBackground else Color.Unspecified,
            )
            if (n === current) currentOffset = length
            withLink(LinkAnnotation.Clickable("move", styles = plainLink, linkInteractionListener = { onMove(n) })) {
                withStyle(style) {
                    if (white || forceNumber) append(number)
                    append(if (figurines) figurine(n.san) else n.san)
                    for (nag in n.nags) {
                        val t = NAG_TEXT[nag] ?: "$$nag"
                        if (t.length > 1 && t[0] == '$') append(' ')
                        append(t)
                    }
                }
            }
            append(' ')
            return comment(n.commentAfter)
        }

        fun line(start: Node, depth: Int, firstNeedsNumber: Boolean) {
            var parent = start
            var force = firstNeedsNumber
            while (true) {
                val main = parent.mainChild ?: break
                force = move(main, force, depth)
                for (i in 1 until parent.children.size) {
                    val v = parent.children[i]
                    if (v in collapsed) {
                        withLink(LinkAnnotation.Clickable("unfold", styles = plainLink, linkInteractionListener = { onFold(v) })) {
                            withStyle(bracketStyle) { append("(…)") }
                        }
                        append(' ')
                    } else {
                        withLink(LinkAnnotation.Clickable("fold", styles = plainLink, linkInteractionListener = { onFold(v) })) {
                            withStyle(bracketStyle) { append("( ") }
                        }
                        val commented = move(v, true, depth + 1)
                        line(v, depth + 1, commented)
                        withStyle(bracketStyle) { append(") ") }
                    }
                    force = true
                }
                parent = main
            }
        }

        comment(game.root.commentAfter)
        line(game.root, 0, true)
    }
    return MoveText(text, currentOffset)
}
