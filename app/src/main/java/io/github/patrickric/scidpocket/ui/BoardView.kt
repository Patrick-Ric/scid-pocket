package io.github.patrickric.scidpocket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import io.github.patrickric.scidpocket.R
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import io.github.patrickric.scidpocket.EngineArrow
import io.github.patrickric.scidpocket.Slide
import io.github.patrickric.scidpocket.chess.Arrow
import io.github.patrickric.scidpocket.chess.SquareMark
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

// Look of the Lichess board (chessground, colour scheme "brown"), as used by Maia Chess for Android:
// ref/maia-chess-android/third_party/chessground/lib/src/board_color_scheme.dart:109-131
private val LightSquare = Color(0xFFF0D9B6)
private val DarkSquare = Color(0xFFB58863)

/** Board colours as offered by the Lichess app (Patrick 16.11.). */
enum class BoardTheme(val light: Color, val dark: Color, val label: Int) {
    Brown(Color(0xFFF0D9B6), Color(0xFFB58863), io.github.patrickric.scidpocket.R.string.board_brown),
    Blue(Color(0xFFDEE3E6), Color(0xFF8CA2AD), io.github.patrickric.scidpocket.R.string.board_blue),
    Green(Color(0xFFFFFFDD), Color(0xFF86A666), io.github.patrickric.scidpocket.R.string.board_green),
    Grey(Color(0xFFDCDCDC), Color(0xFFABABAB), io.github.patrickric.scidpocket.R.string.board_grey),
    Purple(Color(0xFFE6DCF0), Color(0xFF9F82B8), io.github.patrickric.scidpocket.R.string.board_purple),
}

/** How every board is drawn: colours and coordinates (set from the settings in AppRoot). */
data class BoardStyle(
    val theme: BoardTheme = BoardTheme.Brown, val coordinates: Boolean = true, val pieceSet: String = PieceSets.DEFAULT,
    /** time a piece slides, ms; 0 = no animation */
    val slideMs: Int = 150,
)

val LocalBoardStyle = androidx.compose.runtime.staticCompositionLocalOf { BoardStyle() }
private val LastMoveTint = Color(0x809CC700)
private val SelectedTint = Color(0x6014551E)
private val ValidMoveTint = Color(0x4014551E)
// King in check: red glow (chessground widgets/highlight.dart, CheckHighlight)
private val CheckStops = arrayOf(
    0.0f to Color(0xFFFF0000), 0.25f to Color(0xFFE70000), 0.90f to Color(0x00A90000), 1.0f to Color(0x009E0000),
)

/** Colours of arrows and marked squares (Lichess brushes): letter of [%cal]/[%csl] -> colour. */
private fun shapeColor(letter: Char): Color = when (letter.uppercaseChar()) {
    'R' -> Color(0xAA882020)
    'Y' -> Color(0xAAE68F00)
    'B' -> Color(0xAA003088)
    else -> Color(0xAA15781B)       // G and anything unknown
}

private val TbWin = Color(0xE02E8B3A)
private val TbDraw = Color(0xD0707880)
private val TbLoss = Color(0xE0C62828)

/**
 * The chess board. Squares are numbered as in DroidFish: a1 = 0, h1 = 7, a8 = 56.
 * [lastMove] is highlighted, [selected] is the square of the piece picked up (-1 = none),
 * [targets] are the squares this piece can move to, [checkSquare] is the square of a king in check (-1 = none).
 * A piece can be moved by two taps ([onSquare]) or by dragging ([onDragStart], [onDrop]; target -1 = outside).
 */
@Composable
fun BoardView(
    position: Position,
    flipped: Boolean,
    selected: Int,
    lastMove: Move?,
    onSquare: (Int) -> Unit,
    modifier: Modifier = Modifier,
    targets: Set<Int> = emptySet(),
    tbTargets: Map<Int, io.github.patrickric.scidpocket.TbResult> = emptyMap(),
    checkSquare: Int = -1,
    arrows: List<Arrow> = emptyList(),
    marks: List<SquareMark> = emptyList(),
    slide: Slide? = null,
    engineArrows: List<EngineArrow> = emptyList(),
    onDragStart: (Int) -> Unit = {},
    onDrop: (from: Int, to: Int) -> Unit = { _, _ -> },
    /** Board editor: every piece can be dragged, not only those of the side to move. */
    dragAny: Boolean = false,
    /**
     * Move assessment of [lastMove] as NAG (1 "!", 2 "?", 3 "!!", 4 "??", 5 "!?", 6 "?!"; 0 = none): a coloured
     * badge at the top right corner of the target square, as the Lichess app shows it (Patrick 21.11.).
     */
    moveGlyph: Int = 0,
    /** Arrow preview of a held line of the tree, book or cloud (violet, as the hover arrow of Scid vs Qt). */
    previewArrow: Move? = null,
) {
    val onSquareState by rememberUpdatedState(onSquare)
    val onDragStartState by rememberUpdatedState(onDragStart)
    val onDropState by rememberUpdatedState(onDrop)
    val positionState by rememberUpdatedState(position)
    val measurer = rememberTextMeasurer()
    val style = LocalBoardStyle.current
    val boardDescription = stringResource(R.string.board_description)

    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragPos by remember { mutableStateOf(Offset.Zero) }

    // Sliding piece: progress runs from 0 to 1 for every new Slide.
    val progress = remember { Animatable(1f) }
    var animatedSerial by remember { mutableIntStateOf(slide?.serial ?: 0) }
    LaunchedEffect(slide?.serial) {
        if (slide != null) {
            animatedSerial = slide.serial
            if (style.slideMs <= 0) progress.snapTo(1f)
            else {
                progress.snapTo(0f)
                progress.animateTo(1f, tween(style.slideMs))
            }
        }
    }
    // Until the effect above has started, the piece is drawn at its old square (no flicker).
    val slideT = if (slide == null) 1f else if (animatedSerial != slide.serial) 0f else progress.value

    Canvas(
        modifier
            .aspectRatio(1f)
            .semantics { contentDescription = boardDescription }
            .pointerInput(flipped) {
                fun squareAt(p: Offset): Int {
                    if (p.x < 0 || p.y < 0 || p.x >= size.width || p.y >= size.height) return -1
                    val s = size.width / 8f
                    val col = (p.x / s).toInt().coerceIn(0, 7)
                    val row = (p.y / s).toInt().coerceIn(0, 7)
                    return Position.getSquare(if (flipped) 7 - col else col, if (flipped) row else 7 - row)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val from = squareAt(down.position)
                    val piece = if (from >= 0) positionState.getPiece(from) else Piece.EMPTY
                    val canDrag = piece != Piece.EMPTY && (dragAny || Piece.isWhite(piece) == positionState.whiteMove)
                    var dragging = false
                    var last = down.position
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        last = change.position
                        if (!change.pressed) {
                            change.consume()
                            if (dragging) {
                                dragFrom = -1
                                onDropState(from, squareAt(last))
                            } else if (from >= 0) {
                                onSquareState(from)
                            }
                            break
                        }
                        if (!dragging && canDrag && (last - down.position).getDistance() > viewConfiguration.touchSlop) {
                            dragging = true
                            dragFrom = from
                            onDragStartState(from)
                        }
                        if (dragging) {
                            dragPos = last
                            if (change.positionChange() != Offset.Zero) change.consume()
                        }
                    }
                    if (dragFrom >= 0) dragFrom = -1          // gesture cancelled
                }
            }
    ) {
        val s = size.width / 8f
        val labelStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold)
        val pad = s * 0.04f
        fun topLeftOf(sq: Int): Offset {
            val x = Position.getX(sq)
            val y = Position.getY(sq)
            return Offset((if (flipped) 7 - x else x) * s, (if (flipped) y else 7 - y) * s)
        }
        fun centerOf(sq: Int): Offset = topLeftOf(sq) + Offset(s / 2, s / 2)

        // 1. squares with their highlights
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val x = if (flipped) 7 - col else col
                val y = if (flipped) row else 7 - row
                val sq = Position.getSquare(x, y)
                val topLeft = Offset(col * s, row * s)
                val dark = Position.darkSquare(x, y)
                drawRect(if (dark) style.theme.dark else style.theme.light, topLeft, Size(s, s))
                if (lastMove != null && lastMove.from != lastMove.to && (sq == lastMove.from || sq == lastMove.to)) {
                    drawRect(LastMoveTint, topLeft, Size(s, s))
                }
                if (sq == selected) drawRect(SelectedTint, topLeft, Size(s, s))
                if (sq == checkSquare) {
                    val center = topLeft + Offset(s / 2, s / 2)
                    drawRect(Brush.radialGradient(*CheckStops, center = center, radius = s * 0.6f), topLeft, Size(s, s))
                }
                // Coordinates inside the edge squares: ranks top right, files bottom left (can be switched off).
                val labelColor = if (dark) style.theme.light else style.theme.dark
                if (style.coordinates && col == 7) {
                    val layout = measurer.measure(('1' + y).toString(), labelStyle.copy(color = labelColor))
                    drawText(layout, topLeft = topLeft + Offset(s - layout.size.width - pad, 0f))
                }
                if (style.coordinates && row == 7) {
                    val layout = measurer.measure(('a' + x).toString(), labelStyle.copy(color = labelColor))
                    drawText(layout, topLeft = topLeft + Offset(pad, s - layout.size.height))
                }
            }
        }

        // 2. pieces (the sliding and the dragged piece come last, above the others)
        for (sq in 0 until 64) {
            val piece = position.getPiece(sq)
            if (piece == Piece.EMPTY || sq == dragFrom) continue
            if (slide != null && slideT < 1f && sq == slide.square) continue
            drawPiece(piece, topLeftOf(sq), s, style.pieceSet)
        }

        // 3. dots on the squares the selected piece can go to; with Syzygy tables (DroidFish) coloured
        //    green/grey/red for win/draw/loss, with the distance (DTZ, plies) or "#" for mate
        for (sq in targets) {
            val topLeft = topLeftOf(sq)
            val center = topLeft + Offset(s / 2, s / 2)
            val tb = tbTargets[sq]
            if (tb != null) {
                val color = when { tb.wdl > 0 -> TbWin; tb.wdl < 0 -> TbLoss; else -> TbDraw }
                // empty square: a big dot in the middle; a capture: a small badge in the corner (the piece stays visible)
                val capture = position.getPiece(sq) != Piece.EMPTY
                val at = if (capture) topLeft + Offset(s * 0.78f, s * 0.22f) else center
                val radius = if (capture) s * 0.24f else s * 0.30f
                drawCircle(color, radius, at)
                val label = when { tb.mate -> "#"; tb.wdl == 0 -> "="; else -> tb.dtz?.toString() ?: (if (tb.wdl > 0) "+" else "−") }
                val layout = measurer.measure(
                    label, androidx.compose.ui.text.TextStyle(
                        color = Color.White, fontSize = (s * (if (capture) 0.21f else 0.26f)).toSp(),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    ),
                )
                drawText(layout, topLeft = at - Offset(layout.size.width / 2f, layout.size.height / 2f))
            } else if (position.getPiece(sq) == Piece.EMPTY) {
                drawCircle(ValidMoveTint, s / 6, center)
            } else {
                // Capture: the corners of the square are tinted (square minus circle).
                val corners = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(topLeft, Size(s, s)))
                    addOval(Rect(center, s * 0.58f))
                }
                clipRect(topLeft.x, topLeft.y, topLeft.x + s, topLeft.y + s) { drawPath(corners, ValidMoveTint) }
            }
        }

        // 4. marked squares and arrows from the comment ([%csl], [%cal])
        for (m in marks) {
            drawCircle(shapeColor(m.color), s * 0.45f, centerOf(m.square), style = Stroke(s * 0.065f))
        }
        for (a in arrows) {
            if (a.from == a.to) continue
            val color = shapeColor(a.color)
            val from = centerOf(a.from)
            val to = centerOf(a.to)
            val angle = atan2(to.y - from.y, to.x - from.x)
            val dir = Offset(cos(angle), sin(angle))
            val head = s * 0.42f
            val shaftEnd = to - dir * (head * 0.85f)
            drawLine(color, from + dir * (s * 0.3f), shaftEnd, strokeWidth = s * 0.16f, cap = StrokeCap.Butt)
            val normal = Offset(-dir.y, dir.x)
            val base = to - dir * head
            drawPath(Path().apply {
                moveTo(to.x, to.y)
                lineTo(base.x + normal.x * head * 0.55f, base.y + normal.y * head * 0.55f)
                lineTo(base.x - normal.x * head * 0.55f, base.y - normal.y * head * 0.55f)
                close()
            }, color)
        }

        // 4b. engine arrows in traffic light colours, the best line on top; labels as in Scid vs PC
        for (a in engineArrows.sortedByDescending { it.rank }) {
            if (a.from == a.to) continue
            val color = Color(0xD0000000L or a.color.toLong())
            val from = centerOf(a.from)
            val to = centerOf(a.to)
            val angle = atan2(to.y - from.y, to.x - from.x)
            val dir = Offset(cos(angle), sin(angle))
            val width = s * (if (a.rank == 1) 0.17f else 0.12f)
            val head = width * 2.6f
            drawLine(Color(0x70000000), from + dir * (s * 0.28f), to - dir * (head * 0.8f), strokeWidth = width + s * 0.03f, cap = StrokeCap.Butt)
            drawLine(color, from + dir * (s * 0.3f), to - dir * (head * 0.85f), strokeWidth = width, cap = StrokeCap.Butt)
            val normal = Offset(-dir.y, dir.x)
            val base = to - dir * head
            drawPath(Path().apply {
                moveTo(to.x, to.y)
                lineTo(base.x + normal.x * head * 0.6f, base.y + normal.y * head * 0.6f)
                lineTo(base.x - normal.x * head * 0.6f, base.y - normal.y * head * 0.6f)
                close()
            }, color)
        }
        for (a in engineArrows.sortedByDescending { it.rank }) {
            if (a.label.isEmpty() || a.from == a.to) continue
            val from = centerOf(a.from)
            val to = centerOf(a.to)
            val at = from + (to - from) * 0.58f
            // white figures on a dark arrow (black and grey arrows, Patrick 23.11.)
            val dark = Color(0xFF000000L or a.color.toLong()).luminance() < 0.25f
            val layout = measurer.measure(a.label, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else Color.Black))
            val r = maxOf(layout.size.width, layout.size.height) / 2f + s * 0.035f
            drawCircle(Color(0xFF000000L or a.color.toLong()), r, at)
            drawCircle(Color(0xB0000000), r, at, style = Stroke(s * 0.015f))
            drawText(layout, topLeft = at - Offset(layout.size.width / 2f, layout.size.height / 2f))
        }

        // 4c. arrow preview of a held move line, on top of everything (Scid vs Qt tree/hoverArrowColor #b000b0)
        if (previewArrow != null && previewArrow.from != previewArrow.to) {
            val from = centerOf(previewArrow.from)
            val to = centerOf(previewArrow.to)
            val angle = atan2(to.y - from.y, to.x - from.x)
            val dir = Offset(cos(angle), sin(angle))
            val width = s * 0.18f
            val head = width * 2.6f
            val normal = Offset(-dir.y, dir.x)
            val base = to - dir * head
            fun headPath(grow: Float) = Path().apply {
                val tip = to + dir * grow
                val b = base - dir * grow
                moveTo(tip.x, tip.y)
                lineTo(b.x + normal.x * (head * 0.6f + grow), b.y + normal.y * (head * 0.6f + grow))
                lineTo(b.x - normal.x * (head * 0.6f + grow), b.y - normal.y * (head * 0.6f + grow))
                close()
            }
            val outline = Color(0xC0FFFFFF)
            val violet = Color(0xE0B000B0)
            val edge = s * 0.025f
            drawLine(outline, from + dir * (s * 0.3f - edge), to - dir * (head * 0.8f), strokeWidth = width + 2 * edge, cap = StrokeCap.Butt)
            drawPath(headPath(edge * 1.6f), outline)
            drawLine(violet, from + dir * (s * 0.3f), to - dir * (head * 0.85f), strokeWidth = width, cap = StrokeCap.Butt)
            drawPath(headPath(0f), violet)
        }

        // 4b. assessment of the last move as a badge on its target square (Lichess)
        val glyph = GLYPHS[moveGlyph]
        if (glyph != null && lastMove != null && lastMove.from != lastMove.to && slideT >= 1f) {
            val tl = topLeftOf(lastMove.to)
            val r = s * 0.2f
            // at the corner, but inside the board (squares on the edge)
            val c = Offset(minOf(tl.x + s - r * 0.55f, size.width - r - 1f), maxOf(tl.y + r * 0.55f, r + 1f))
            drawCircle(Color(0x66000000), r + 1.5f, c + Offset(0f, 1.5f))
            drawCircle(glyph.second, r, c)
            drawCircle(Color.White, r, c, style = Stroke(s * 0.02f))
            val t = measurer.measure(glyph.first, TextStyle(color = Color.White, fontSize = (r * 1.05f).toSp(), fontWeight = FontWeight.Bold))
            drawText(t, topLeft = c - Offset(t.size.width / 2f, t.size.height / 2f))
        }

        // 5. the piece that slides, the piece under the finger
        if (slide != null && slideT < 1f) {
            val piece = position.getPiece(slide.square)
            if (piece != Piece.EMPTY && slide.square != dragFrom) {
                val a = topLeftOf(slide.from)
                val b = topLeftOf(slide.square)
                drawPiece(piece, a + (b - a) * slideT, s, style.pieceSet)
            }
        }
        if (dragFrom >= 0) {
            val piece = position.getPiece(dragFrom)
            if (piece != Piece.EMPTY) {
                // Larger and above the finger, so that it is not hidden by it.
                val big = s * 1.6f
                drawPiece(piece, dragPos - Offset(big / 2, big * 0.9f), big, style.pieceSet)
            }
        }
    }
}

// ---------------------------------------------------------------------------- pieces

private class Shape(val path: Path, val fill: Color?, val stroke: Color?, val style: Stroke?)

private val CAPS = arrayOf(StrokeCap.Butt, StrokeCap.Round, StrokeCap.Square)
private val JOINS = arrayOf(StrokeJoin.Miter, StrokeJoin.Round, StrokeJoin.Bevel)

/** Piece drawings, built once from the generated path data (PieceGraphics.kt). */
private val SHAPES: Array<List<Shape>> by lazy {
    Array(PIECE_PATHS.size) { i ->
        PIECE_PATHS[i].map { p ->
            val path = PathParser().parsePathString(p.d).toPath()
            if (p.evenOdd) path.fillType = PathFillType.EvenOdd
            p.matrix?.let { m ->
                // SVG matrix (a b c d e f): x' = a*x + c*y + e, y' = b*x + d*y + f
                val mat = Matrix()
                mat.values[0] = m[0]; mat.values[1] = m[1]
                mat.values[4] = m[2]; mat.values[5] = m[3]
                mat.values[12] = m[4]; mat.values[13] = m[5]
                path.transform(mat)
            }
            Shape(
                path,
                if (p.fill != 0L) Color(p.fill.toInt()) else null,
                if (p.stroke != 0L) Color(p.stroke.toInt()) else null,
                if (p.stroke != 0L) Stroke(p.strokeWidth, cap = CAPS[p.cap], join = JOINS[p.join], miter = 4f) else null,
            )
        }
    }
}

/**
 * Draws one piece (Piece.WKING ...) into the square at [topLeft]. Also used by the promotion dialog.
 * [set]: a piece set of DroidFish (PieceSets); the built-in one is drawn from vector paths.
 */
internal fun DrawScope.drawPiece(piece: Int, topLeft: Offset, squareSize: Float, set: String = PieceSets.DEFAULT) {
    if (set != PieceSets.DEFAULT) {
        val px = kotlin.math.round(squareSize).toInt()
        val img = PieceSets.image(set, piece, px)
        if (img != null) {
            drawImage(img, topLeft = Offset(kotlin.math.round(topLeft.x), kotlin.math.round(topLeft.y)))
            return
        }
    }
    val k = squareSize / PIECE_VIEWBOX
    withTransform({
        translate(topLeft.x, topLeft.y)
        scale(k, k, pivot = Offset.Zero)
    }) {
        for (shape in SHAPES[piece]) {
            shape.fill?.let { drawPath(shape.path, it) }
            shape.stroke?.let { drawPath(shape.path, it, style = shape.style!!) }
        }
    }
}

/**
 * A small board without touch and coordinates, for lists (broadcast games). [fen] is the position,
 * [lastMove] in UCI ("e2e4", may be empty) is tinted.
 */
@Composable
fun MiniBoard(fen: String, lastMove: String, modifier: Modifier = Modifier, flipped: Boolean = false) {
    val pos = remember(fen) { try { org.petero.droidfish.gamelogic.TextIO.readFEN(fen) } catch (e: Exception) { null } }
    val marked = remember(lastMove) {
        if (lastMove.length < 4) emptySet()
        else setOf(lastMove.substring(0, 2), lastMove.substring(2, 4)).map { (it[0] - 'a') + 8 * (it[1] - '1') }.toSet()
    }
    Canvas(modifier.aspectRatio(1f)) {
        val s = size.width / 8f
        for (sq in 0 until 64) {
            val col = sq % 8
            val row = sq / 8
            val x = (if (flipped) 7 - col else col) * s
            val y = (if (flipped) row else 7 - row) * s
            val dark = (col + row) % 2 == 0
            drawRect(if (dark) DarkSquare else LightSquare, Offset(x, y), Size(s, s))
            if (sq in marked) drawRect(LastMoveTint, Offset(x, y), Size(s, s))
            val p = pos?.getPiece(sq) ?: Piece.EMPTY
            if (p != Piece.EMPTY) drawPiece(p, Offset(x, y), s)
        }
    }
}

/** Badges of the move assessments: symbol and colour (??, ?, ?! as the dots of the graph; !, !!, !? as Lichess). */
private val GLYPHS: Map<Int, Pair<String, Color>> = mapOf(
    1 to ("!" to Color(0xFF22AC38)),
    2 to ("?" to Color(0xFFE69F00)),
    3 to ("!!" to Color(0xFF168226)),
    4 to ("??" to Color(0xFFDB3031)),
    5 to ("!?" to Color(0xFFEA45D8)),
    6 to ("?!" to Color(0xFF3D9AD1)),
)
