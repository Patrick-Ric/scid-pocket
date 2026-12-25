package io.github.patrickric.scidpocket.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.github.patrickric.scidpocket.EngineFeatures
import io.github.patrickric.scidpocket.Panel
import io.github.patrickric.scidpocket.chess.analysis.Analysis
import io.github.patrickric.scidpocket.chess.analysis.Score
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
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
fun GameScreen(vm: AppViewModel, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    // landscape: the board on the left in full height, everything else on the right
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize()) {
        val landscape = isLandscape(maxWidth, maxHeight)
        val note = remember(vm.node, vm.treeVersion) { vm.node.annotation }
        // Score of the position: from the running engine, else from the comment of the move.
        val score = vm.engine.score?.takeIf { vm.engine.showsBoardPosition } ?: note.eval?.let { e -> if (e.mate != null) Score(0.0, e.mate!!) else Score(e.pawns ?: 0.0) }
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                GameBoard(vm, note, Modifier.fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    GameHeaderBar(vm, onMenu)
                    EvalBar(score)
                    InfoBar(vm, note, score)
                    ControlRow(vm)
                    HorizontalDivider()
                    PanelPager(vm, Modifier.weight(1f))
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                GameHeaderBar(vm, onMenu)
                GameBoard(vm, note, Modifier.fillMaxWidth())
                EvalBar(score)
                InfoBar(vm, note, score)
                ControlRow(vm)
                HorizontalDivider()
                PanelPager(vm, Modifier.weight(1f))
            }
        }
    }
}

/** Landscape when the screen is clearly wider than high (a square-ish tablet stays portrait). */
internal fun isLandscape(w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp): Boolean = w > h * 1.3f

@Composable
private fun GameBoard(vm: AppViewModel, note: io.github.patrickric.scidpocket.chess.CommentData, modifier: Modifier) {
    // a preview of an engine line is drawn instead of the game position (the engine stays with the game)
    val pv = vm.preview
    BoardView(
        position = pv?.position ?: vm.position,
        flipped = vm.flipped,
        selected = if (pv != null) -1 else vm.selectedSquare,
        lastMove = if (pv != null) pv.move else vm.node.move,
        onSquare = { sq -> if (pv != null) vm.stopPreview() else vm.onSquareTapped(sq) },
        targets = if (pv != null) emptySet() else vm.targets,
        tbTargets = if (pv != null) emptyMap() else vm.tbTargets,
        checkSquare = if (pv != null) -1 else vm.checkSquare,
        arrows = if (pv != null) emptyList() else note.arrows,
        marks = if (pv != null) emptyList() else note.marks,
        slide = if (pv != null) pv.slide else vm.slide,
        // locked engine: its arrows only at the locked position; threats: red arrows of the other side
        engineArrows = if (pv != null || !(vm.engine.showsBoardPosition || vm.engine.threat)) emptyList() else vm.engine.arrows,
        onDragStart = vm::onDragStart,
        onDrop = vm::onDrop,
        // the assessment of the move as a badge on its square (Lichess app, Patrick 21.11.)
        moveGlyph = if (pv != null || !vm.moveBadges) 0 else moveGlyph(vm, vm.node),
        // held line of the tree, book or cloud (Scid vs Qt's hover arrow, Patrick 25.12.)
        previewArrow = if (pv != null) null else vm.movePreview,
        modifier = modifier,
    )
}

/** Thin bar below the board: White's winning chances from the left (as the gauge of Lichess, lying down). */
@Composable
private fun EvalBar(score: Score?) {
    val share = if (score == null) 0.5f else (Analysis.winPercent(score) / 100.0).toFloat()
    val animated by animateFloatAsState(share, label = "eval")
    Canvas(Modifier.fillMaxWidth().height(5.dp)) {
        drawRect(Color(0xFF404040))
        if (score != null) drawRect(Color(0xFFF2F2F2), size = Size(size.width * animated, size.height))
        drawLine(Color(0xFFFF9800), Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx())
    }
}

/** One row: step through the game, engine on/off, and the button that names and switches the panel below. */
@Composable
private fun ControlRow(vm: AppViewModel) {
    // Quick buttons in the free space (Patrick 15.11.): two on phones of normal width, one on small ones.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val quickButtons = if (maxWidth >= 400.dp) 2 else 1
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NavButton("⏮", stringResource(R.string.go_start), vm::goStart)
        NavButton("◀", stringResource(R.string.go_back), vm::goBack)
        // During automatic replay the forward button becomes the pause button.
        if (vm.autoplay) NavButton("⏸", stringResource(R.string.menu_autoplay_stop), vm::toggleAutoplay)
        else NavButton("▶", stringResource(R.string.go_forward), vm::goForward)
        NavButton("⏭", stringResource(R.string.go_end), vm::goEnd)
        val engineText = stringResource(R.string.engine_analysis)
        FilledIconToggleButton(
            checked = vm.engine.analysing, onCheckedChange = { vm.engine.toggleAnalysis() }, enabled = !vm.engine.annotating,
            modifier = Modifier.semantics { contentDescription = engineText },
        ) { Text("⚙", fontSize = 18.sp) }
        QuickButton(vm, 1)
        if (quickButtons >= 2) QuickButton(vm, 2)
        Spacer(Modifier.weight(1f))
        var open by remember { mutableStateOf(false) }
        Box {
            val switchText = stringResource(R.string.panel_switch)
            // little inner space: longer panel names ("Endspiel") must fit next to the quick buttons
            TextButton(
                onClick = { open = true }, modifier = Modifier.semantics { contentDescription = switchText },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 8.dp),
            ) {
                // long names ("Übertragung", 25.12.) get a smaller font instead of being cut off
                val label = MaterialTheme.typography.labelLarge
                androidx.compose.foundation.text.BasicText(
                    stringResource(panelName(vm.panel)) + " ▾",
                    style = label.copy(color = MaterialTheme.colorScheme.primary), maxLines = 1,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = label.fontSize, stepSize = 0.5.sp),
                )
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (p in Panel.entries) {
                    DropdownMenuItem(
                        text = { Text((if (p == vm.panel) "● " else "○ ") + stringResource(panelName(p))) },
                        onClick = { open = false; vm.showPanel(p) },
                    )
                }
            }
        }
    }
    }
}

internal fun panelName(p: Panel): Int = when (p) {
    Panel.Moves -> R.string.panel_moves
    Panel.Engine -> R.string.panel_engine
    Panel.Tree -> R.string.panel_tree
    Panel.Book -> R.string.panel_book
    Panel.Cloud -> R.string.panel_cloud
    Panel.Broadcast -> R.string.panel_broadcast
    Panel.Tablebase -> R.string.panel_tablebase
    Panel.Games -> R.string.panel_games
    Panel.Graph -> R.string.panel_graph
    Panel.Pgn -> R.string.panel_pgn
}

/** The panels below the board; swipe sideways to change. */
@Composable
private fun PanelPager(vm: AppViewModel, modifier: Modifier) {
    val pager = rememberPagerState(initialPage = vm.panel.ordinal) { Panel.entries.size }
    LaunchedEffect(vm.panel) { if (pager.currentPage != vm.panel.ordinal) pager.animateScrollToPage(vm.panel.ordinal) }
    LaunchedEffect(pager.settledPage) { if (pager.settledPage != vm.panel.ordinal && !pager.isScrollInProgress) vm.showPanel(Panel.entries[pager.settledPage]) }
    HorizontalPager(pager, modifier.fillMaxWidth(), beyondViewportPageCount = 0) { page ->
        when (Panel.entries[page]) {
            Panel.Moves -> MovesPanel(vm)
            Panel.Engine -> EnginePanel(vm)
            Panel.Tree -> TreePanel(vm)
            Panel.Book -> BookPanel(vm)
            Panel.Cloud -> CloudPanel(vm)
            Panel.Broadcast -> BroadcastPanel(vm)
            Panel.Tablebase -> TablebasePanel(vm)
            Panel.Games -> GamesPanel(vm)
            Panel.Graph -> GraphPanel(vm)
            Panel.Pgn -> PgnPanel(vm)
        }
    }
}

@Composable
private fun MovesPanel(vm: AppViewModel) {
    val linkColor = MaterialTheme.colorScheme.onSurface
    val variationColor = MaterialTheme.colorScheme.onSurfaceVariant
    val commentColor = MaterialTheme.colorScheme.tertiary
    val currentBackground = MaterialTheme.colorScheme.primaryContainer
    // treeVersion and node are read here so that the text is rebuilt when they change.
    val links = touchExploration()
    val moveText = remember(vm.game, vm.treeVersion, vm.node, vm.collapsed, vm.figurines, vm.pieceLetters, links) {
        buildMoveText(
            vm.game, vm.node, vm.collapsed, vm::showSan,
            linkColor, variationColor, commentColor, currentBackground, vm::goTo, vm::toggleCollapsed, links,
        )
    }
    Column(Modifier.fillMaxSize()) {
        // the opening of the position, as Scid vs PC names it (scid.eco)
        vm.eco?.let { e ->
            Text(
                e.code + "  " + e.name, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (moveText.text.isEmpty()) {
            Text(
                stringResource(R.string.no_game_info),
                Modifier.fillMaxWidth().weight(1f).padding(16.dp),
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
                Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 4.dp)
                    // long press on a move: comment, assessment, variations (a tap stays "go to the move")
                    // Watched in the Initial pass; the rest of a long press is swallowed.
                    .pointerInput(moveText) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var cancelled = false
                            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                if (waitForUpOrCancellation(PointerEventPass.Initial) == null) cancelled = true
                            }
                            if (cancelled) return@awaitEachGesture                       // scroll
                            if (ended != null) {                                         // tap
                                val sp = layout?.takeIf { !links && !down.isConsumed }?.let { moveText.spanAt(it, down.position) }
                                if (sp != null) { if (sp.fold) vm.toggleCollapsed(sp.node) else vm.goTo(sp.node) }
                                return@awaitEachGesture
                            }
                            val n = layout?.let { moveText.nodeAt(it, down.position) }
                            if (n == null || vm.engine.play != null) return@awaitEachGesture
                            vm.goTo(n, animate = false)
                            vm.dialog = Dialog.EditMove(n)
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = vm.fontSize(io.github.patrickric.scidpocket.FontArea.Moves).sp,
                    lineHeight = (vm.fontSize(io.github.patrickric.scidpocket.FontArea.Moves) * 1.6f).sp,
                ),
                onTextLayout = { layout = it },
            )
        }
    }
}

@Composable
private fun GameHeaderBar(vm: AppViewModel, onMenu: () -> Unit) {
    val g = vm.game
    val white = g.header("White")
    val black = g.header("Black")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MenuButton(onMenu)
        if (vm.analysingPuzzle) {
            // A puzzle on the analysis board: instead of the title two clear buttons (Patrick 16.11.):
            // back to the puzzle trainer, or straight on to the next puzzle.
            val small = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
            androidx.compose.material3.FilledTonalButton(onClick = vm::backToPuzzles, contentPadding = small, modifier = Modifier.weight(1f)) {
                Text("← " + stringResource(R.string.tab_puzzles), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val nextText = stringResource(R.string.next_puzzle)
            androidx.compose.material3.FilledTonalButton(
                onClick = vm::nextPuzzle, contentPadding = small,
                modifier = Modifier.weight(1f).padding(start = 6.dp, end = 4.dp).semantics { contentDescription = nextText },
            ) {
                Text(stringResource(R.string.next_puzzle_short) + " →", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GameMenu(vm)
            return@Row
        }
        vm.treeVersion          // read, so that edited header data is drawn again
        Column(Modifier.weight(1f)) {
            val event = g.header("Event").trim()
            val noNames = white.isBlankName() && black.isBlankName()
            // A game from a base without player names (e.g. a Lichess puzzle) is not a "new game":
            // its event (the puzzle themes) or its number names it instead.
            val eventAsTitle = noNames && vm.gameIndex >= 0 && !event.isBlankName()
            val names = when {
                !noNames -> player(white, g.header("WhiteElo")) + " – " + player(black, g.header("BlackElo"))
                eventAsTitle -> event
                vm.gameIndex >= 0 -> stringResource(R.string.game_number_title, vm.gameIndex + 1)
                else -> stringResource(R.string.new_game)
            }
            val title = if (vm.modified) "● $names" else names
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOf(g.header("Result"), if (eventAsTitle) "" else event, g.header("Date").replace(".??", "").replace("????", ""))
                .filter { it.isNotEmpty() && it != "?" && it != "*" }.joinToString("  ·  ")
            val number = if (vm.gameIndex >= 0) stringResource(R.string.game_number_short, vm.gameIndex + 1, vm.gameCount) else ""
            val changed = if (vm.modified) stringResource(R.string.not_saved) else ""
            // a broadcast game followed live (updated every 10 s)
            // finished games (as from the games of a player) are not live (25.12.)
            val live = if (vm.broadcast.liveGame != null && !vm.modified && vm.game.header("Result").let { it.isEmpty() || it == "*" }) "● " + stringResource(R.string.bc_live) else ""
            val line2 = listOf(live, changed, number, details).filter { it.isNotEmpty() }.joinToString("  ·  ")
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
            // previous / next game of the list (within the filter of a search)
            val before = vm.neighbourGame(-1)
            val after = vm.neighbourGame(1)
            IconButton(onClick = { before?.let(vm::loadGame) }, enabled = before != null, modifier = Modifier.width(36.dp).semantics { contentDescription = prev }) { Text("‹", fontSize = 24.sp) }
            IconButton(onClick = { after?.let(vm::loadGame) }, enabled = after != null, modifier = Modifier.width(36.dp).semantics { contentDescription = next }) { Text("›", fontSize = 24.sp) }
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
            // the current move (at the start: the comment before the first move)
            item(R.string.menu_edit_move, enabled = vm.engine.play == null) { vm.dialog = Dialog.EditMove(vm.node) }
            // "New game", "Set up position" and "Play against the engine" stand in the side menu (Patrick 21.11.: not twice)
            HorizontalDivider()
            item(R.string.flip_board) { vm.flipped = !vm.flipped }
            item(R.string.menu_goto_move, enabled = vm.game.root.children.isNotEmpty()) { vm.dialog = Dialog.GoToMove }
            if (vm.autoplay) item(R.string.menu_autoplay_stop) { vm.toggleAutoplay() }
            else item(R.string.menu_autoplay, enabled = vm.node.mainChild != null) { vm.dialog = Dialog.Replay }
            if (vm.gameIndex >= 0) item(if (vm.isBookmarked) R.string.menu_bookmark_remove else R.string.menu_bookmark) { vm.toggleBookmark() }
            HorizontalDivider()
            if (vm.engine.play != null) item(R.string.play_stop) { vm.engine.stopPlay() }
            item(R.string.menu_annotate, enabled = !vm.engine.annotating && vm.game.root.children.isNotEmpty()) { vm.dialog = Dialog.Annotate }
            HorizontalDivider()
            item(if (vm.figurines) R.string.menu_letters else R.string.menu_figurines) { vm.toggleFigurines() }
            if (remember(vm.game, vm.treeVersion) { vm.hasVariations }) {
                item(if (vm.collapsed.isEmpty()) R.string.menu_fold_all else R.string.menu_unfold_all) { vm.collapseAll(vm.collapsed.isEmpty()) }
            }
            item(R.string.menu_share) { sharePgn(context, vm, shareTitle) }
            // Scid vs PC: copy / paste the position as FEN (paste also takes a whole PGN)
            item(R.string.menu_copy_fen) {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("FEN", vm.currentFen()))
                vm.message = io.github.patrickric.scidpocket.UiMessage(R.string.fen_copied)
            }
            item(R.string.menu_paste_fen) {
                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                if (!vm.loadFen(text)) {
                    if (text.isBlank()) vm.message = io.github.patrickric.scidpocket.UiMessage(R.string.no_fen_found) else vm.receivePgn("clipboard", text)
                }
            }
        }
    }
}

private fun player(name: String, elo: String): String =
    if (elo.isEmpty() || elo == "0" || elo == "?") name else "$name ($elo)"

@Composable
private fun NavButton(symbol: String, description: String, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.width(50.dp).semantics { contentDescription = description }) {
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

/** One line below the board: material difference on the left; clocks or score and move times on the right. */
@Composable
private fun InfoBar(vm: AppViewModel, note: CommentData, score: Score?) {
    val pos = vm.position
    val (white, black) = remember(pos) { materialDifference(pos) }
    val whiteLabel = stringResource(R.string.white_short)
    val blackLabel = stringResource(R.string.black_short)
    val e = vm.engine
    val play = e.play
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        val material = listOfNotNull(
            white.takeIf { it.isNotEmpty() }?.let { "$whiteLabel $it" },
            black.takeIf { it.isNotEmpty() }?.let { "$blackLabel $it" },
        ).joinToString("   ")
        // the engine's best line with depth, as far as there is room (Patrick 19.11.; can be switched off);
        // not while the engine area below shows the lines anyway: then the move list is here (Patrick 25.12.)
        val enginePanel = vm.panel == Panel.Engine
        val best = e.lines.firstOrNull()?.takeIf { e.lineUnderBoard && e.analysing && e.showsBoardPosition && play == null && it.san.isNotEmpty() && !enginePanel }
        val pv = vm.preview
        if (pv != null) {
            Text(
                "▶ " + stringResource(R.string.preview_step, pv.step, pv.total), Modifier.weight(1f).clickable { vm.stopPreview() },
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
            )
        } else if (best != null) {
            if (material.isNotEmpty()) Text(material, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val moves = vm.showSan(best.san)
            Text(
                "[${best.depth}] $moves", Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            // engine off or its lines below: the move list around the current move, the current move in bold (Patrick 24.12.):
            // four half moves before and after it, or three or two when the line is too narrow for that
            val hasMoves = play == null && (!e.analysing || enginePanel || !e.lineUnderBoard) && vm.game.root.children.isNotEmpty()
            if (!hasMoves) Text(material, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                if (material.isNotEmpty()) Text(material, Modifier.padding(end = 10.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).padding(end = 8.dp)) {
                    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                    val style = MaterialTheme.typography.bodyMedium
                    val strong = MaterialTheme.colorScheme.onSurface
                    val room = constraints.maxWidth
                    val text = remember(vm.node, vm.treeVersion, vm.figurines, room, style, strong) {
                        fun build(k: Int): androidx.compose.ui.text.AnnotatedString {
                            val (t, bold) = vm.moveWindow(k)
                            return androidx.compose.ui.text.buildAnnotatedString {
                                append(t)
                                if (bold != null) addStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold, color = strong), bold.first, bold.last + 1)
                            }
                        }
                        (4 downTo 2).map { build(it) }.firstOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width <= room } ?: build(2)
                    }
                    Text(
                        text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        // only the score (from the PGN, or from the running engine); no clock: it was always one side only (Patrick 19.11.)
        val right = if (play != null && play.moveTimeMs <= 0) {
            sideKing(true) + " " + EngineFeatures.clockText(e.whiteClockMs) + "   " + sideKing(false) + " " + EngineFeatures.clockText(e.blackClockMs)
        } else score?.takeIf { play == null }?.let { EngineFeatures.scoreText(it) } ?: ""
        Text(right, style = MaterialTheme.typography.bodyMedium, maxLines = 1, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ---------------------------------------------------------------------------- move list

/** Colours of the move assessments as on Lichess: !! teal, ! green, !? pink, ?! blue, ? orange, ?? red. */
internal val NAG_BADGE = mapOf(
    3 to Color(0xFF168226), 1 to Color(0xFF22AC38), 5 to Color(0xFFC54AB8),
    6 to Color(0xFF3D9AD1), 2 to Color(0xFFE69F00), 4 to Color(0xFFDB3031),
)

internal val NAG_TEXT = mapOf(
    1 to "!", 2 to "?", 3 to "!!", 4 to "??", 5 to "!?", 6 to "?!", 7 to "□",
    10 to "=", 13 to "∞", 14 to "⩲", 15 to "⩱", 16 to "±", 17 to "∓", 18 to "+−", 19 to "−+",
    22 to "⨀", 23 to "⨀", 32 to "⟳", 33 to "⟳", 36 to "→", 37 to "→", 40 to "↑", 41 to "↑",
    132 to "⇆", 133 to "⇆", 146 to "N",
)

private val FIGURINE = mapOf('K' to '♔', 'Q' to '♕', 'R' to '♖', 'B' to '♗', 'N' to '♘')

internal fun figurine(san: String): String =
    if (san.startsWith("O-")) san else buildString { for (c in san) append(FIGURINE[c] ?: c) }

internal class MoveText(val text: AnnotatedString, val currentOffset: Int, val spans: List<MoveSpanNode> = emptyList()) {
    /** The move written at text offset [offset], or null. */
    fun nodeAt(offset: Int): Node? = spans.firstOrNull { !it.fold && offset >= it.start && offset < it.end }?.node

    /**
     * The move under the finger at [at]: the move whose drawn box contains the point (a little wider
     * than the letters), so that a press just beside a short move like "e5" still finds it.
     */
    fun nodeAt(layout: TextLayoutResult, at: androidx.compose.ui.geometry.Offset): Node? =
        spanAt(layout, at, folds = false)?.node ?: nodeAt(layout.getOffsetForPosition(at))

    /**
     * The move or the bracket of a variation ([folds]) whose drawn box contains [at], or null beside
     * the text. What stands exactly there comes before a neighbour that is only close.
     */
    fun spanAt(layout: TextLayoutResult, at: androidx.compose.ui.geometry.Offset, folds: Boolean = true): MoveSpanNode? =
        spanAt(layout, at, folds, 0f) ?: spanAt(layout, at, folds, 6f * layout.layoutInput.density.density)

    private fun spanAt(layout: TextLayoutResult, at: androidx.compose.ui.geometry.Offset, folds: Boolean, slop: Float): MoveSpanNode? {
        for (sp in spans) {
            if (sp.end <= sp.start || (sp.fold && !folds)) continue
            val a = layout.getBoundingBox(sp.start)
            val b = layout.getBoundingBox(sp.end - 1)
            if (layout.getLineForOffset(sp.start) != layout.getLineForOffset(sp.end - 1)) {
                if (a.inflate(slop).contains(at) || b.inflate(slop).contains(at)) return sp
            } else if (androidx.compose.ui.geometry.Rect(a.left, a.top, b.right, b.bottom).inflate(slop).contains(at)) return sp
        }
        return null
    }
}

/** Where a move stands in the move text; [fold]: the bracket that folds or unfolds the variation [node]. */
internal class MoveSpanNode(val start: Int, val end: Int, val node: Node, val fold: Boolean = false)

/**
 * True while TalkBack is on. Only then the moves are links that it can visit one by one: Compose
 * makes an element of its own for every link, and with some hundred of them the screen stands still
 * for many seconds (25.12.2026: 256 variations, 31 s on the Moto G30). Without links the taps are
 * found by the place of the letters ([MoveText.spanAt]).
 */
@Composable
internal fun touchExploration(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val manager = remember(context) { context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager }
    var on by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    androidx.compose.runtime.DisposableEffect(manager) {
        val listener = android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
}

/**
 * The whole game as one text; every move can be tapped. Variations are in round brackets;
 * a tap on the opening bracket folds the variation to "(…)", a tap on that unfolds it.
 * Of the comments only the free text is shown (commands like [%eval] appear on the board and below it).
 */
private fun buildMoveText(
    game: GameTree, current: Node, collapsed: Set<Node>, showSan: (String) -> String,
    moveColor: Color, variationColor: Color, commentColor: Color, currentBackground: Color,
    onMove: (Node) -> Unit, onFold: (Node) -> Unit, links: Boolean,
): MoveText {
    var currentOffset = -1
    val spans = ArrayList<MoveSpanNode>()
    val text = buildAnnotatedString {
        val commentStyle = SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)
        // Links (see touchExploration) should not look like web links (no underline).
        val bracketStyle = SpanStyle(color = variationColor, fontWeight = FontWeight.Bold)
        val plainLink = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.None))
        fun link(action: () -> Unit, block: () -> Unit) {
            if (links) withLink(LinkAnnotation.Clickable("move", styles = plainLink, linkInteractionListener = { action() })) { block() }
            else block()
        }
        fun bracket(v: Node, sign: String) {
            val start = length
            link({ onFold(v) }) { withStyle(bracketStyle) { append(sign) } }
            spans.add(MoveSpanNode(start, length, v, fold = true))
        }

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
            val spanStart = length
            link({ onMove(n) }) {
                withStyle(style) {
                    if (white || forceNumber) append(number)
                    append(showSan(n.san))
                }
                for (nag in n.nags) {
                    val t = NAG_TEXT[nag] ?: "$$nag"
                    val badge = NAG_BADGE[nag]
                    if (badge != null) {
                        // move assessments as small coloured plates (Patrick 16.11.: "??" alone looked poor)
                        withStyle(SpanStyle(color = Color.White, background = badge, fontWeight = FontWeight.Bold)) { append("\u2009" + t + "\u2009") }
                    } else withStyle(style) {
                        if (t.length > 1 && t[0] == '$') append(' ')
                        append(t)
                    }
                }
            }
            spans.add(MoveSpanNode(spanStart, length, n))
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
                        bracket(v, "(…)")
                        append(' ')
                    } else {
                        bracket(v, "( ")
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
    return MoveText(text, currentOffset, spans)
}

/**
 * The assessment of [n] for its badge on the board: a sign of the PGN ($1-$6) first, else the judgement the
 * graph shows from the evaluations before and after the move (Lichess shows its own analysis this way).
 */
internal fun moveGlyph(vm: AppViewModel, n: io.github.patrickric.scidpocket.chess.Node): Int {
    n.nags.firstOrNull { it in 1..6 }?.let { return it }
    val parent = n.parent ?: return 0
    fun score(x: io.github.patrickric.scidpocket.chess.Node): io.github.patrickric.scidpocket.chess.analysis.Score? =
        x.annotation.eval?.let { e -> if (e.mate != null) io.github.patrickric.scidpocket.chess.analysis.Score(0.0, if (e.mate == 0) 0 else e.mate!!) else io.github.patrickric.scidpocket.chess.analysis.Score(e.pawns ?: 0.0) }
    val after = score(n) ?: return 0
    // the first move is measured from the usual start score, as in the graph
    val before = if (parent.parent == null) io.github.patrickric.scidpocket.chess.analysis.Score(0.15) else score(parent) ?: return 0
    val whiteMoved = vm.game.positionAt(parent).whiteMove
    return io.github.patrickric.scidpocket.chess.analysis.Analysis.judge(before, after, whiteMoved)?.nag ?: 0
}
