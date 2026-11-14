package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.chess.GameTree
import io.github.patrickric.scidpocket.chess.Node

@Composable
fun GameScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        GameHeaderBar(vm)
        BoardView(
            position = vm.position,
            flipped = vm.flipped,
            selected = vm.selectedSquare,
            lastMove = vm.node.move,
            onSquare = vm::onSquareTapped,
            targets = vm.targets,
            checkSquare = vm.checkSquare,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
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
        val text = remember(vm.game, vm.treeVersion, vm.node) {
            buildMoveText(vm.game, vm.node, linkColor, variationColor, commentColor, currentBackground, vm::goTo)
        }
        if (text.isEmpty()) {
            Text(
                stringResource(R.string.no_game_info),
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text,
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
            )
        }
    }
}

@Composable
private fun GameHeaderBar(vm: AppViewModel) {
    val g = vm.game
    val white = g.header("White")
    val black = g.header("Black")
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val title = if (white.isEmpty() && black.isEmpty()) {
                stringResource(R.string.new_game)
            } else {
                player(white, g.header("WhiteElo")) + " – " + player(black, g.header("BlackElo"))
            }
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOf(g.header("Result"), g.header("Event").trim(), g.header("Date").replace(".??", "").replace("????", ""))
                .filter { it.isNotEmpty() && it != "?" && it != "*" }.joinToString("  ·  ")
            val number = if (vm.gameIndex >= 0) stringResource(R.string.game_number, vm.gameIndex + 1, vm.gameCount) else ""
            val line2 = listOf(number, details).filter { it.isNotEmpty() }.joinToString("  ·  ")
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
        } else {
            Spacer(Modifier.width(8.dp))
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

// ---------------------------------------------------------------------------- move list

private val NAG_TEXT = mapOf(
    1 to "!", 2 to "?", 3 to "!!", 4 to "??", 5 to "!?", 6 to "?!", 7 to "□",
    10 to "=", 13 to "∞", 14 to "⩲", 15 to "⩱", 16 to "±", 17 to "∓", 18 to "+−", 19 to "−+",
    22 to "⨀", 23 to "⨀", 32 to "⟳", 33 to "⟳", 36 to "→", 37 to "→", 40 to "↑", 41 to "↑",
    132 to "⇆", 133 to "⇆", 146 to "N",
)

/** The whole game as one text; every move can be tapped. Variations are in round brackets. */
private fun buildMoveText(
    game: GameTree, current: Node,
    moveColor: Color, variationColor: Color, commentColor: Color, currentBackground: Color,
    onMove: (Node) -> Unit,
): AnnotatedString = buildAnnotatedString {
    val commentStyle = SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)
    // Moves are links, but should not look like web links (no underline).
    val plainLink = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.None))

    fun comment(text: String) {
        if (text.isEmpty()) return
        withStyle(commentStyle) { append(text) }
        append(' ')
    }

    fun move(n: Node, forceNumber: Boolean, depth: Int) {
        comment(n.commentBefore)
        val number = game.moveNumber(n)
        val white = !number.endsWith("...")
        val style = SpanStyle(
            color = if (depth == 0) moveColor else variationColor,
            fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal,
            background = if (n === current) currentBackground else Color.Unspecified,
        )
        withLink(LinkAnnotation.Clickable("move", styles = plainLink, linkInteractionListener = { onMove(n) })) {
            withStyle(style) {
                if (white || forceNumber) append(number)
                append(n.san)
                for (nag in n.nags) {
                    val t = NAG_TEXT[nag] ?: "$$nag"
                    if (t.length > 1 && t[0] == '$') append(' ')
                    append(t)
                }
            }
        }
        append(' ')
        comment(n.commentAfter)
    }

    fun line(start: Node, depth: Int) {
        var parent = start
        var force = true
        while (true) {
            val main = parent.mainChild ?: break
            move(main, force, depth)
            force = main.commentAfter.isNotEmpty()
            for (i in 1 until parent.children.size) {
                val v = parent.children[i]
                withStyle(SpanStyle(color = variationColor)) { append("(") }
                move(v, true, depth + 1)
                line(v, depth + 1)
                // remove the blank before the closing bracket
                withStyle(SpanStyle(color = variationColor)) { append(") ") }
                force = true
            }
            parent = main
        }
    }

    comment(game.root.commentAfter)
    line(game.root, 0)
}
