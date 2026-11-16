package io.github.patrickric.scidpocket.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.SetupTool
import io.github.patrickric.scidpocket.UiMessage
import io.github.patrickric.scidpocket.chess.BoardSetup
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.TextIO

/**
 * Board editor ("Stellung aufbauen"), as in the Lichess app: a row of pieces above and below the
 * board (the colour at the bottom is the one at the bottom of the board), with a hand for moving
 * pieces and a bin for removing them; side to move, castling and en passant below. A tap puts the
 * chosen piece on a square (the same piece again takes it away); pieces can be dragged, dragged off
 * the board they are removed.
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun SetupScreen(vm: AppViewModel, onMenu: () -> Unit, modifier: Modifier = Modifier) {
    val s = vm.setup ?: return
    val context = LocalContext.current
    @Suppress("UNUSED_EXPRESSION") vm.setupVersion          // read: redraw after every change
    val pos = s.position
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize()) {
        val landscape = isLandscape(maxWidth, maxHeight)
        if (landscape) {
            // as the Lichess app: board and the two rows of pieces take the height (board 8/10 of it)
            val boardSize = maxHeight * 0.8f
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(boardSize)) { SetupBoard(vm, s) }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    SetupTitle(vm, context, onMenu)
                    SetupOptions(vm, pos, Modifier.weight(1f))
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                SetupTitle(vm, context, onMenu)
                SetupBoard(vm, s)
                SetupOptions(vm, pos, Modifier.weight(1f))
            }
        }
    }
}

/** Title bar: menu, title, cancel, more, done as symbols (names by long press). */
@Composable
private fun SetupTitle(vm: AppViewModel, context: Context, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        MenuButton(onMenu)
        Text(stringResource(R.string.setup_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        IconLikeButton(vm, "✕", stringResource(R.string.setup_cancel), size = 44) { vm.closeSetup(apply = false) }
        SetupMenu(vm, context)
        IconLikeButton(vm, "✓", stringResource(R.string.setup_done), size = 44) { vm.closeSetup(apply = true) }
    }
}

/**
 * A piece dragged from a row of pieces onto the board (as in the Lichess app). Positions are in
 * root coordinates; [piece] is -1 while nothing is dragged.
 */
private class PieceDrag {
    var piece by mutableIntStateOf(-1)
    var pos by mutableStateOf(Offset.Zero)
    var board = androidx.compose.ui.geometry.Rect.Zero
    var origin = Offset.Zero

    /** The square under [pos], or -1 outside the board. */
    fun square(flipped: Boolean): Int {
        if (!board.contains(pos) || board.width <= 0f) return -1
        val s = board.width / 8f
        val col = ((pos.x - board.left) / s).toInt().coerceIn(0, 7)
        val row = ((pos.y - board.top) / s).toInt().coerceIn(0, 7)
        return Position.getSquare(if (flipped) 7 - col else col, if (flipped) row else 7 - row)
    }
}

/** The board with a row of pieces above and below; pieces can be dragged from the rows onto the board. */
@Composable
private fun SetupBoard(vm: AppViewModel, s: io.github.patrickric.scidpocket.SetupState) {
    // a new copy after every change: the position is changed in place, the board must see a new one
    val shown = remember(vm.setupVersion, s.position) { Position(s.position) }
    val drag = remember { PieceDrag() }
    val pieceSet = LocalBoardStyle.current.pieceSet
    Box(Modifier.onGloballyPositioned { drag.origin = it.positionInRoot() }) {
        Column {
            PieceRow(vm, white = s.flipped, drag)
            BoardView(
                shown, s.flipped, selected = -1, lastMove = null,
                onSquare = { vm.setupTap(it) },
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).onGloballyPositioned { drag.board = it.boundsInRoot() },
                dragAny = true,
                onDrop = { from, to -> vm.setupMove(from, to) },
            )
            PieceRow(vm, white = !s.flipped, drag)
        }
        // the dragged piece, bigger and above the finger as on the board
        if (drag.piece >= 0) {
            Canvas(Modifier.matchParentSize()) {
                val big = drag.board.width / 8f * 1.6f
                val at = drag.pos - drag.origin
                drawPiece(drag.piece, at - Offset(big / 2, big * 0.9f), big, pieceSet)
            }
        }
    }
}

@Composable
private fun SetupOptions(vm: AppViewModel, pos: Position, modifier: Modifier) {
    @Suppress("UNUSED_EXPRESSION") vm.setupVersion          // read: recompose after every change
        Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp)) {
            // side to move
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.setup_to_move), Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
                for (white in listOf(true, false)) {
                    FilterChip(
                        selected = pos.whiteMove == white, onClick = { vm.setupSideToMove(white) },
                        label = { Text(if (white) "♔" else "♚", fontSize = 20.sp) },
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
            }
            // castling: one line per side; only the rights that are possible (king and rook at home) can be chosen
            for (white in listOf(true, false)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (white) stringResource(R.string.setup_castling) else "", Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
                    Text(if (white) "♔" else "♚", Modifier.width(28.dp), fontSize = 20.sp)
                    for ((flag, label) in if (white) listOf(Position.H1_CASTLE to "O-O", Position.A1_CASTLE to "O-O-O")
                        else listOf(Position.H8_CASTLE to "O-O", Position.A8_CASTLE to "O-O-O")) {
                        val possible = BoardSetup.castlingPossible(pos, flag)
                        FilterChip(
                            selected = possible && pos.getCastleMask() and (1 shl flag) != 0,
                            enabled = possible, onClick = { vm.setupToggleCastle(flag) },
                            label = { Text(label) }, modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
            }
            val ep = BoardSetup.epOptions(pos)
            if (ep.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.setup_en_passant), Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
                    for (sq in ep) {
                        FilterChip(
                            selected = pos.getEpSquare() == sq, onClick = { vm.setupEp(sq) },
                            label = { Text(TextIO.squareToString(sq)) }, modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
            }
            // what is wrong, or the FEN (can be selected and copied)
            val problem = BoardSetup.problem(pos)
            if (problem != null) {
                Text(stringResource(problemText(problem)), Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            } else {
                SelectionContainer {
                    Text((BoardSetup.fen(pos) ?: "").let { f -> f.substringBefore(' ') + " " + f.substringAfter(' ').replace(' ', '\u00a0') }, Modifier.padding(top = 6.dp), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
}

internal fun problemText(p: BoardSetup.Problem): Int = when (p) {
    BoardSetup.Problem.WhiteKings -> R.string.setup_err_white_king
    BoardSetup.Problem.BlackKings -> R.string.setup_err_black_king
    BoardSetup.Problem.PawnOnEdge -> R.string.setup_err_pawn_edge
    BoardSetup.Problem.TooManyWhite -> R.string.setup_err_too_many_white
    BoardSetup.Problem.TooManyBlack -> R.string.setup_err_too_many_black
    BoardSetup.Problem.KingCapture -> R.string.setup_err_king_capture
}

/** Hand, the six pieces of one colour, bin; the chosen one is framed. One square high, as in the Lichess app. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun PieceRow(vm: AppViewModel, white: Boolean, drag: PieceDrag) {
    val s = vm.setup ?: return
    @Suppress("UNUSED_EXPRESSION") vm.setupVersion          // read: the chosen tool is a plain field
    val pieces = if (white) listOf(Piece.WKING, Piece.WQUEEN, Piece.WROOK, Piece.WBISHOP, Piece.WKNIGHT, Piece.WPAWN)
    else listOf(Piece.BKING, Piece.BQUEEN, Piece.BROOK, Piece.BBISHOP, Piece.BKNIGHT, Piece.BPAWN)
    val names = listOf(R.string.piece_king, R.string.piece_queen, R.string.piece_rook, R.string.piece_bishop, R.string.piece_knight, R.string.piece_pawn)
    val pieceSet = LocalBoardStyle.current.pieceSet
    val frame = MaterialTheme.colorScheme.primary
    val tools: List<Triple<SetupTool, Int, String>> = buildList {
        add(Triple(SetupTool.Hand, -1, stringResource(R.string.setup_hand)))
        pieces.forEachIndexed { i, p -> add(Triple(SetupTool.Put, p, (if (white) "♔ " else "♚ ") + stringResource(names[i]))) }
        add(Triple(SetupTool.Remove, -1, stringResource(R.string.setup_remove)))
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        for ((tool, piece, name) in tools) {
            val chosen = s.tool == tool && (tool != SetupTool.Put || s.piece == piece)
            var cellOrigin by remember { mutableStateOf(Offset.Zero) }
            Box(
                Modifier.weight(1f).aspectRatio(1f).padding(2.dp)
                    .onGloballyPositioned { cellOrigin = it.positionInRoot() }
                    // drag a piece onto the board, whatever tool is chosen
                    .then(if (tool != SetupTool.Put) Modifier else Modifier.pointerInput(piece) {
                        detectDragGestures(
                            onDragStart = { at -> drag.pos = cellOrigin + at; drag.piece = piece },
                            onDrag = { change, _ -> change.consume(); drag.pos = cellOrigin + change.position },
                            onDragEnd = {
                                val sq = drag.square(s.flipped)
                                drag.piece = -1
                                if (sq >= 0) vm.setupPut(sq, piece)
                            },
                            onDragCancel = { drag.piece = -1 },
                        )
                    })
                    // on the light square colour of the board: black pieces stay visible in the dark design
                    .background(if (chosen) LocalBoardStyle.current.theme.dark else LocalBoardStyle.current.theme.light, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .then(if (chosen) Modifier.border(3.dp, frame, androidx.compose.foundation.shape.RoundedCornerShape(8.dp)) else Modifier)
                    .combinedClickable(onClick = { vm.setupChoose(tool, piece) }, onLongClick = { vm.message = UiMessage(R.string.plain_text, name) })
                    .semantics { contentDescription = name; selected = chosen },
                contentAlignment = Alignment.Center,
            ) {
                when (tool) {
                    SetupTool.Put -> Canvas(Modifier.fillMaxSize().padding(2.dp)) { drawPiece(piece, Offset.Zero, size.width, pieceSet) }
                    SetupTool.Hand -> Text("✋", fontSize = 22.sp)
                    SetupTool.Remove -> Text("🗑", fontSize = 22.sp)
                }
            }
        }
    }
}

@Composable
private fun SetupMenu(vm: AppViewModel, context: Context) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.menu_game)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(text: Int, action: () -> Unit) = DropdownMenuItem(text = { Text(stringResource(text)) }, onClick = { open = false; action() })
            item(R.string.setup_start) { vm.setupLoad(TextIO.startPosFEN) }
            item(R.string.setup_clear) { vm.setupClear() }
            item(R.string.setup_from_game) { vm.setupLoad(TextIO.toFEN(vm.position)) }
            item(R.string.flip_board) { vm.setupFlip() }
            item(R.string.menu_copy_fen) {
                val fen = BoardSetup.fen(vm.setup!!.position)
                if (fen == null) vm.message = UiMessage(R.string.setup_not_legal)
                else {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("FEN", fen))
                    vm.message = UiMessage(R.string.fen_copied)
                }
            }
            item(R.string.setup_paste_fen) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                if (!vm.setupLoad(text.trim().lines().firstOrNull { it.isNotBlank() } ?: "")) vm.message = UiMessage(R.string.no_fen_found)
            }
        }
    }
}
