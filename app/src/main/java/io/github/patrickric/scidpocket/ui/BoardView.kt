package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import org.petero.droidfish.gamelogic.Move
import org.petero.droidfish.gamelogic.Piece
import org.petero.droidfish.gamelogic.Position

// Look of the Lichess board (chessground, colour scheme "brown"), as used by Maia Chess for Android:
// ref/maia-chess-android/third_party/chessground/lib/src/board_color_scheme.dart:109-131
private val LightSquare = Color(0xFFF0D9B6)
private val DarkSquare = Color(0xFFB58863)
private val LastMoveTint = Color(0x809CC700)
private val SelectedTint = Color(0x6014551E)
private val ValidMoveTint = Color(0x4014551E)
// King in check: red glow (chessground widgets/highlight.dart, CheckHighlight)
private val CheckStops = arrayOf(
    0.0f to Color(0xFFFF0000), 0.25f to Color(0xFFE70000), 0.90f to Color(0x00A90000), 1.0f to Color(0x009E0000),
)

/**
 * The chess board. Squares are numbered as in DroidFish: a1 = 0, h1 = 7, a8 = 56.
 * [lastMove] is highlighted, [selected] is the square of the piece picked up by a tap (-1 = none),
 * [targets] are the squares this piece can move to, [checkSquare] is the square of a king in check (-1 = none).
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
    checkSquare: Int = -1,
) {
    val onSquareState by rememberUpdatedState(onSquare)
    val measurer = rememberTextMeasurer()
    Canvas(
        modifier
            .aspectRatio(1f)
            .pointerInput(flipped) {
                detectTapGestures { p ->
                    val s = size.width / 8f
                    val col = (p.x / s).toInt().coerceIn(0, 7)
                    val row = (p.y / s).toInt().coerceIn(0, 7)
                    val x = if (flipped) 7 - col else col
                    val y = if (flipped) row else 7 - row
                    onSquareState(Position.getSquare(x, y))
                }
            }
    ) {
        val s = size.width / 8f
        val labelStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold)
        val pad = s * 0.04f
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val x = if (flipped) 7 - col else col
                val y = if (flipped) row else 7 - row
                val sq = Position.getSquare(x, y)
                val topLeft = Offset(col * s, row * s)
                val dark = Position.darkSquare(x, y)
                drawRect(if (dark) DarkSquare else LightSquare, topLeft, Size(s, s))
                if (lastMove != null && lastMove.from != lastMove.to && (sq == lastMove.from || sq == lastMove.to)) {
                    drawRect(LastMoveTint, topLeft, Size(s, s))
                }
                if (sq == selected) drawRect(SelectedTint, topLeft, Size(s, s))
                if (sq == checkSquare) {
                    val center = topLeft + Offset(s / 2, s / 2)
                    drawRect(Brush.radialGradient(*CheckStops, center = center, radius = s * 0.6f), topLeft, Size(s, s))
                }
                // Coordinates inside the edge squares: ranks top right, files bottom left.
                val labelColor = if (dark) LightSquare else DarkSquare
                if (col == 7) {
                    val layout = measurer.measure(('1' + y).toString(), labelStyle.copy(color = labelColor))
                    drawText(layout, topLeft = topLeft + Offset(s - layout.size.width - pad, 0f))
                }
                if (row == 7) {
                    val layout = measurer.measure(('a' + x).toString(), labelStyle.copy(color = labelColor))
                    drawText(layout, topLeft = topLeft + Offset(pad, s - layout.size.height))
                }
                val piece = position.getPiece(sq)
                if (piece != Piece.EMPTY) drawPiece(piece, topLeft, s)
                if (sq in targets) {
                    val center = topLeft + Offset(s / 2, s / 2)
                    if (piece == Piece.EMPTY) {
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

private fun DrawScope.drawPiece(piece: Int, topLeft: Offset, squareSize: Float) {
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
