package io.github.patrickric.scidpocket.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.text.drawText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.patrickric.scidpocket.AppViewModel
import io.github.patrickric.scidpocket.ArrowMode
import io.github.patrickric.scidpocket.Dialog
import org.petero.droidfish.gamelogic.Position
import org.petero.droidfish.gamelogic.MoveGen
import io.github.patrickric.scidpocket.EngineFeatures
import io.github.patrickric.scidpocket.R
import io.github.patrickric.scidpocket.Tab
import io.github.patrickric.scidpocket.UiMessage
import io.github.patrickric.scidpocket.chess.Node
import io.github.patrickric.scidpocket.chess.analysis.Analysis
import io.github.patrickric.scidpocket.chess.analysis.Judgement
import io.github.patrickric.scidpocket.chess.analysis.Score
import io.github.patrickric.scidpocket.chess.annotation
import kotlin.math.roundToLong

// ---------------------------------------------------------------------------- engine panel

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun EnginePanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    val e = vm.engine
    // the font size of the engine lines also scales the status and information lines (Patrick 16.11.)
    val engineScale = vm.fontSize(io.github.patrickric.scidpocket.FontArea.Engine) / io.github.patrickric.scidpocket.FontArea.Engine.default
    val statusStyle = MaterialTheme.typography.bodySmall.let { it.copy(fontSize = it.fontSize * engineScale, lineHeight = it.lineHeight * engineScale) }
    // depth, nodes, speed, time: almost as large as the engine lines, a little smaller to tell them apart; the line
    // below the board shows the moves while this panel is open, so the depth is only here (Patrick 25.12.)
    val infoSize = vm.fontSize(io.github.patrickric.scidpocket.FontArea.Engine) - 1f
    val infoStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = infoSize.sp, lineHeight = (infoSize * 1.35f).sp)
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val description = stringResource(R.string.engine_analysis)
            Switch(checked = e.analysing, onCheckedChange = { e.toggleAnalysis() }, enabled = !e.annotating)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                // cut off on small screens: a long press shows the whole name (Patrick 17.11.);
                // a tap chooses the engine (Stockfish or Rodent IV, Patrick 19.11.)
                var chooseEngine by remember { mutableStateOf(false) }
                Box {
                    Text(
                        // the short name, so that ▾ is never cut off (the version comes with a long press)
                        e.kind.label + " ▾",
                        Modifier.combinedClickable(
                            onClick = { if (e.play != null || e.annotating) vm.message = UiMessage(R.string.engine_choose_busy) else chooseEngine = true },
                            onLongClick = { vm.message = UiMessage(R.string.plain_text, e.engineName.ifEmpty { e.kind.label + " – " + description }) },
                        ),
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    DropdownMenu(expanded = chooseEngine, onDismissRequest = { chooseEngine = false }) {
                        for (k in io.github.patrickric.scidpocket.EngineKind.entries) DropdownMenuItem(
                            text = { Text((if (k == e.kind) "● " else "○ ") + k.label) },
                            onClick = { chooseEngine = false; e.changeEngine(k) },
                        )
                    }
                }
                val info = e.info
                val status = when {
                    e.error != null -> stringResource(R.string.engine_error, e.error ?: "")
                    e.annotating -> stringResource(R.string.annotate_running, (e.annotateProgress * 100).toInt())
                    e.play != null && e.isPondering -> stringResource(R.string.play_your_move_ponder)
                    e.play != null -> stringResource(if (e.thinking) R.string.play_engine_thinks else R.string.play_your_move)
                    e.locked && e.analysing -> stringResource(R.string.engine_locked_at, e.lockedLabel.ifEmpty { "–" })
                    e.threat && e.analysing -> stringResource(R.string.engine_threat_status)
                    // depth and speed stand in the information line at the bottom (not twice)
                    info != null && e.analysing -> null
                    // no move left: the engine does not search (it would stand at "starting" for ever)
                    e.analysing && MoveGen.instance.legalMoves(Position(vm.position)).isEmpty() ->
                        stringResource(if (MoveGen.inCheck(vm.position)) R.string.engine_mate else R.string.engine_stalemate)
                    e.analysing -> stringResource(R.string.engine_starting)
                    else -> stringResource(R.string.engine_off)
                }
                // two lines: "Du bist am Zug – die Engine rechnet mit" was cut off on the Moto G30
                if (status != null) Text(status, style = statusStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            // fixed toggles (Patrick 15.11.): arrows on/off, numbers on the arrows
            ToggleQuick(vm, io.github.patrickric.scidpocket.QuickAction.Arrows)
            ToggleQuick(vm, io.github.patrickric.scidpocket.QuickAction.ArrowLabels)
            // number of lines: − n +, tap the number to type it
            val linesText = stringResource(R.string.settings_lines)
            CompactButton("−", enabled = e.multiPv > 1) { e.changeMultiPv(e.multiPv - 1) }
            var askLines by remember { mutableStateOf(false) }
            Text(
                e.multiPv.toString(),
                Modifier.clickable { askLines = true }.padding(horizontal = 4.dp, vertical = 8.dp).semantics { contentDescription = linesText },
                style = MaterialTheme.typography.titleSmall,
            )
            CompactButton("+", enabled = e.multiPv < EngineFeatures.MAX_LINES) { e.changeMultiPv(e.multiPv + 1) }
            if (askLines) LinesDialog(e.multiPv, onDone = { n -> askLines = false; if (n != null) e.changeMultiPv(n) })
            EngineMenu(vm)
        }
        if (e.annotating) {
            LinearProgressIndicator(progress = { e.annotateProgress }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = e::cancelAnnotate, modifier = Modifier.padding(start = 8.dp)) { Text(stringResource(R.string.cancel)) }
        }
        val play = e.play
        if (play != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (play.moveTimeMs <= 0) {
                    Text(sideKing(true) + " " + EngineFeatures.clockText(e.whiteClockMs), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.width(20.dp))
                    Text(sideKing(false) + " " + EngineFeatures.clockText(e.blackClockMs), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
                } else {
                    Text(stringResource(R.string.play_fixed_time, play.moveTimeMs / 1000f), style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.weight(1f))
                // take back the own last move with the engine's answer
                if (e.canTakeBack) IconLikeButton(vm, "↶", stringResource(R.string.play_take_back), size = 44) { e.takeBack() }
                Button(onClick = e::stopPlay) { Text(stringResource(R.string.play_stop)) }
            }
        }
        HorizontalDivider()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (e.lines.isEmpty() && !e.analysing && play == null && !e.annotating) {
                Text(
                    stringResource(R.string.engine_hint), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            for (line in e.lines) {
                Column {
                Row(
                    // tap: play the move; long press: one line / wrapped (Patrick 15.11.)
                    Modifier.fillMaxWidth().combinedClickable(onClick = { e.playLine(line) }, onLongClick = { e.toggleWrapLines() })
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(Modifier.padding(top = 5.dp).size(12.dp).background(Color(0xFF000000L or line.color.toLong()), CircleShape))
                    val ef = vm.fontSize(io.github.patrickric.scidpocket.FontArea.Engine)
                    // during a preview of this line: its frozen moves and score, the move on the board marked (Patrick 16.11.)
                    val pv = vm.preview?.takeIf { it.rank == line.rank && it.moves.isNotEmpty() }
                    Text(
                        pv?.score?.takeIf { it.isNotEmpty() } ?: line.scoreText, Modifier.width((ef * 4.6f).dp).padding(start = 8.dp),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = (ef + 2).sp), fontWeight = FontWeight.Bold, maxLines = 1,
                    )
                    // one line, cut off at the edge (default), or the whole line wrapped
                    val mark = MaterialTheme.colorScheme.primaryContainer
                    val shown: androidx.compose.ui.text.AnnotatedString = if (pv == null) androidx.compose.ui.text.AnnotatedString(vm.showSan(line.san))
                    else androidx.compose.ui.text.buildAnnotatedString {
                        for ((k, w) in pv.moves.withIndex()) {
                            if (k > 0) append(' ')
                            if (k == pv.step - 1) withStyle(androidx.compose.ui.text.SpanStyle(background = mark, fontWeight = FontWeight.Bold)) { append(vm.showSan(w)) }
                            else append(vm.showSan(w))
                        }
                    }
                    Text(
                        shown, Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = ef.sp, lineHeight = (ef * 1.45f).sp),
                        maxLines = if (e.wrapLines) 6 else 1, softWrap = e.wrapLines,
                        overflow = if (e.wrapLines) TextOverflow.Ellipsis else TextOverflow.Clip,
                    )
                    // no depth per line: it stands in the information line below (Patrick 16.11.)
                }
                // wrapped mode: show the line once on the board (the game stays as it is), or keep it as a
                // variation with score and depth (Scid vs PC "Add variation"); symbols, no words (translations)
                if (e.wrapLines && line.uci.isNotEmpty() && e.play == null && e.showsBoardPosition) {
                    Row(Modifier.padding(start = 76.dp)) {
                        val running = vm.preview != null
                        IconLikeButton(vm, if (running) "■" else "▶", stringResource(if (running) R.string.engine_preview_stop else R.string.engine_play_out)) {
                            if (running) vm.stopPreview() else vm.previewLine(line.uci, line.rank, line.scoreText)
                        }
                        IconLikeButton(vm, "＋", stringResource(R.string.engine_add_line)) { vm.addEngineLine(line) }
                    }
                }
                }
                HorizontalDivider()
            }
        }
        // Information line as in the engine window of Scid vs PC (analysis.tcl): depth/selective depth,
        // nodes, speed, time; a long press shows a second line with hash and tablebase hits (Patrick 16.11.).
        val si = e.info
        // outside the "if": the info is null for a moment at every new position
        var more by remember { mutableStateOf(false) }
        if (si != null && e.analysing) {
            HorizontalDivider()
            val sel = si.best?.selDepth ?: 0
            Column(
                Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { more = !more })
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                val dim = MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    stringResource(
                        R.string.engine_info_line,
                        if (sel > 0) "${si.depth}/$sel" else si.depth.toString(),
                        nodeText(si.nodes), (si.nps / 1000).toString(), timeText(si.timeMs),
                    ).keepItemsTogether() + if (more) "" else "\u00a0▾",
                    style = infoStyle, color = dim, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (more) {
                    Text(
                        stringResource(
                            R.string.engine_info_line2,
                            if (si.hashFull >= 0) "${si.hashFull / 10}%" else "–", e.hashMb.toString(),
                            if (si.tbHits >= 0) si.tbHits.toString() else "–",
                        ).keepItemsTogether(),
                        style = infoStyle, color = dim, maxLines = 2,
                    )
                }
            }
        }
    }
}

/** Search time as Scid vs PC shows it: "12 s", "3:05" or "1:02:03". */
private fun timeText(ms: Long): String {
    val s = ms / 1000
    return when {
        s < 60 -> "$s s"
        s < 3600 -> String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60)
        else -> String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
    }
}

/** Nodes as k, M or G (as Scid vs PC counts in K). */
private fun nodeText(n: Long): String = when {
    n >= 1_000_000_000 -> String.format(java.util.Locale.ROOT, "%.1fG", n / 1e9)
    n >= 1_000_000 -> String.format(java.util.Locale.ROOT, "%.1fM", n / 1e6)
    n >= 1000 -> "${n / 1000}k"
    else -> n.toString()
}


@Composable
private fun EngineMenu(vm: AppViewModel) {
    val e = vm.engine
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.menu_engine)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(text: String, enabled: Boolean = true, action: () -> Unit) {
                DropdownMenuItem(text = { Text(text) }, enabled = enabled, onClick = { open = false; action() })
            }
            fun mark(on: Boolean) = if (on) "● " else "○ "
            item(mark(e.arrowMode == ArrowMode.Relative) + stringResource(R.string.arrows_relative)) { e.changeArrowMode(ArrowMode.Relative) }
            item(mark(e.arrowMode == ArrowMode.Absolute) + stringResource(R.string.arrows_absolute)) { e.changeArrowMode(ArrowMode.Absolute) }
            item(mark(e.arrowMode == ArrowMode.Mono) + stringResource(R.string.arrows_mono)) { e.changeArrowMode(ArrowMode.Mono) }
            item(mark(e.arrowMode == ArrowMode.Off) + stringResource(R.string.arrows_off)) { e.changeArrowMode(ArrowMode.Off) }
            for (l in io.github.patrickric.scidpocket.ArrowLabel.entries) {
                item(mark(e.arrowLabel == l) + stringResource(R.string.arrow_labels) + ": " + stringResource(arrowLabelName(l)), enabled = e.arrowMode != ArrowMode.Off) { e.changeArrowLabel(l) }
            }
            HorizontalDivider()
            item((if (e.wrapLines) "☑ " else "☐ ") + stringResource(R.string.engine_wrap_lines)) { e.toggleWrapLines() }
            item((if (e.lineUnderBoard) "☑ " else "☐ ") + stringResource(R.string.engine_line_under_board)) { e.toggleLineUnderBoard() }
            item((if (e.locked) "☑ " else "☐ ") + "🔒 " + stringResource(R.string.engine_lock)) { e.toggleLock() }
            item((if (e.threat) "☑ " else "☐ ") + "⚠ " + stringResource(R.string.engine_threat)) { e.toggleThreat() }
            // font of the engine lines (Patrick 16.11.); the menu stays open for several steps
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.settings_font) + "  " + vm.fontSize(io.github.patrickric.scidpocket.FontArea.Engine).toInt(), Modifier.weight(1f))
                        SmallSymbolButton("A−", stringResource(R.string.font_smaller)) { vm.changeFont(io.github.patrickric.scidpocket.FontArea.Engine, -1) }
                        SmallSymbolButton("A+", stringResource(R.string.font_bigger)) { vm.changeFont(io.github.patrickric.scidpocket.FontArea.Engine, 1) }
                    }
                },
                onClick = {},
            )
            HorizontalDivider()
            item(stringResource(R.string.menu_annotate), enabled = !e.annotating && vm.game.root.children.isNotEmpty()) { vm.dialog = Dialog.Annotate }
            item(stringResource(R.string.menu_play), enabled = !e.annotating) { vm.dialog = Dialog.Play }
            item(stringResource(R.string.menu_engine_options)) { e.loadEngineInfo(); vm.dialog = Dialog.EngineOptions }
        }
    }
}

/** Lets the user type the number of engine lines directly (tap on "3 lines"). */
@Composable
private fun LinesDialog(current: Int, onDone: (Int?) -> Unit) {
    var text by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(current.toString(), androidx.compose.ui.text.TextRange(0, current.toString().length))) }
    val n = text.text.trim().toIntOrNull()
    val valid = n != null && n in 1..EngineFeatures.MAX_LINES
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(stringResource(R.string.settings_lines)) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                text, { text = it }, singleLine = true, isError = !valid,
                supportingText = { Text(stringResource(R.string.lines_range, EngineFeatures.MAX_LINES)) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (valid) onDone(n) }),
                modifier = Modifier.focusRequester(focus),
            )
            androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = { TextButton(onClick = { onDone(n) }, enabled = valid) { Text(stringResource(android.R.string.ok)) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------------------------------------------------------------------------- score graph

private class GraphData(
    val nodes: List<Node>, val scores: List<Score?>, val judgements: List<Judgement?>, val clocks: List<Double?>, val startWhite: Boolean,
    val partial: Boolean = false,
    /** Seconds used per move, from [%clk] or [%emt] (MoveTimes, as in Patrick's Scid vs PC patch). */
    val times: List<Double?> = emptyList(),
) {
    val hasTimes: Boolean get() = times.count { it != null } >= 2
}

/** Colours of the assessments as on Lichess (blunder red, mistake orange, inaccuracy blue). */
internal fun judgementColor(j: Judgement): Color = when (j) {
    Judgement.Blunder -> Color(0xFFDB3031)
    Judgement.Mistake -> Color(0xFFE69F00)
    Judgement.Inaccuracy -> Color(0xFF3D9AD1)
}

internal fun judgementName(j: Judgement): Int = when (j) {
    Judgement.Blunder -> R.string.judgement_blunder
    Judgement.Mistake -> R.string.judgement_mistake
    Judgement.Inaccuracy -> R.string.judgement_inaccuracy
}

private fun graphData(vm: AppViewModel): GraphData {
    val nodes = vm.game.mainLine()
    val notes = nodes.map { it.annotation }
    // while an analysis runs: only what it has found so far (the old curve would stand still)
    val running = vm.engine.annotateScores
    val scores = if (running != null) nodes.map { running[it] }
        else notes.map { n -> n.eval?.let { e -> if (e.mate != null) Score(0.0, if (e.mate == 0) 0 else e.mate!!) else Score(e.pawns ?: 0.0) } }
    val startWhite = vm.game.startPosition.whiteMove
    val judgements = nodes.indices.map { i ->
        val before = if (i == 0) (if (scores[0] != null) Score(0.15) else null) else scores[i - 1]
        val after = scores[i]
        if (before == null || after == null) null else Analysis.judge(before, after, (i % 2 == 0) == startWhite)
    }
    val times = io.github.patrickric.scidpocket.chess.analysis.MoveTimes.of(notes.map { it.clock }, notes.map { it.moveTime }, vm.game.header("TimeControl"))
    return GraphData(nodes, scores, judgements, notes.map { it.clock }, startWhite, partial = running != null, times = times)
}

@Composable
fun GraphPanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    val data = remember(vm.game, vm.treeVersion, vm.engine.annotateScores) { graphData(vm) }
    val known = data.scores.count { it != null }
    // score, time per move, or both (Patrick 16.11.); the choice only when the game has times
    val view = if (data.hasTimes) vm.graphView else io.github.patrickric.scidpocket.GraphView.Score
    val withScores = view != io.github.patrickric.scidpocket.GraphView.Time && known >= 2
    Column(modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp)) {
        if (known < 2 && view == io.github.patrickric.scidpocket.GraphView.Score) {
            if (data.hasTimes) GraphViewChooser(vm, view)
            Text(stringResource(R.string.graph_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            if (vm.engine.annotating) {
                LinearProgressIndicator(progress = { vm.engine.annotateProgress }, modifier = Modifier.fillMaxWidth())
            } else {
                Button(onClick = { vm.dialog = Dialog.Annotate }, enabled = data.nodes.isNotEmpty()) { Text(stringResource(R.string.menu_annotate)) }
            }
            return@Column
        }
        // the main line move the board stands at (in a variation: where the variation left it)
        val mainNode = generateSequence(vm.node) { it.parent }.firstOrNull { it.isMainLine }
        val current = data.nodes.indexOfFirst { it === mainNode }
        // exactly ONE line (Patrick 19.11.: room for the graph): view; then the counts of marks (score view)
        // or the times used and left (time views); analyse again on the right
        val scoreView = view == io.github.patrickric.scidpocket.GraphView.Score
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            if (data.hasTimes) GraphViewChooser(vm, view)
            androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f), itemVerticalAlignment = Alignment.CenterVertically) {
                if (scoreView) { if (withScores) MarkCounts(vm, data, current) } else TimeSummary(vm, data, current)
            }
            // accuracy and average centipawn loss in the graph (Lichess; Patrick 21.11.)
            if (withScores) PgnSwitch(vm, "Ø", stringResource(R.string.graph_stats), vm.graphStats) { vm.toggleGraphStats() }
            // analyse (again): other time, direction, watching; the old analysis is replaced
            if (vm.engine.annotating) IconLikeButton(vm, "■", stringResource(R.string.annotate_stop), size = 36) { vm.engine.cancelAnnotate() }
            else IconLikeButton(vm, "↻", stringResource(if (known >= 2) R.string.annotate_again else R.string.menu_annotate), size = 36) { vm.dialog = Dialog.Annotate }
        }
        if (vm.engine.annotating) {
            LinearProgressIndicator(progress = { vm.engine.annotateProgress }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp))
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                view == io.github.patrickric.scidpocket.GraphView.Score -> ScoreGraph(vm, data, Modifier.fillMaxSize())
                else -> TimeGraph(vm, data, withScore = withScores, Modifier.fillMaxSize())
            }
            if (withScores && vm.graphStats) GraphStats(data, Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 4.dp))
        }
    }
}

/** Inaccuracies, mistakes and blunders per side (only those that occur); tap: to the next such move of that side. */
@Composable
private fun MarkCounts(vm: AppViewModel, data: GraphData, current: Int) {
    fun isWhite(i: Int) = (i % 2 == 0) == data.startWhite
    for (white in listOf(true, false)) {
        val kinds = listOf(Judgement.Inaccuracy, Judgement.Mistake, Judgement.Blunder)
            .map { k -> k to data.judgements.indices.filter { data.judgements[it] == k && isWhite(it) == white } }
            .filter { it.second.isNotEmpty() }
        Text(sideKing(white), Modifier.padding(end = 3.dp), style = MaterialTheme.typography.titleSmall)
        if (kinds.isEmpty()) Text("–", Modifier.padding(end = 10.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        for ((k, moves) in kinds) {
            val what = stringResource(judgementName(k))
            Text(
                NAG_TEXT[k.nag] + "\u00a0" + moves.size,
                Modifier.padding(end = 4.dp)
                    .background(judgementColor(k), RoundedCornerShape(6.dp))
                    .clickable { vm.goTo(data.nodes[moves.firstOrNull { it > current } ?: moves.first()], animate = false) }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .semantics { contentDescription = "${moves.size} $what" },
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, color = Color.White,
            )
        }
        if (white && kinds.isNotEmpty()) Spacer(Modifier.width(8.dp))
    }
}

/** One button for the view of the graph: its symbol, the list of the three views on tap, the name on long press. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun GraphViewChooser(vm: AppViewModel, view: io.github.patrickric.scidpocket.GraphView) {
    val views = listOf(
        Triple(io.github.patrickric.scidpocket.GraphView.Score, "±", R.string.graph_view_score),
        Triple(io.github.patrickric.scidpocket.GraphView.Time, "⏱", R.string.graph_view_time),
        Triple(io.github.patrickric.scidpocket.GraphView.TimeScore, "⏱±", R.string.graph_view_time_score),
    )
    val (_, symbol, nameRes) = views.first { it.first == view }
    val name = stringResource(nameRes)
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(end = 6.dp)) {
        Text(
            "$symbol ▾",
            Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp))
                .combinedClickable(onClick = { open = true }, onLongClick = { vm.message = UiMessage(R.string.plain_text, name) })
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .semantics { contentDescription = name },
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((v, sym, res) in views) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text((if (v == view) "● " else "○ ") + sym + "  " + stringResource(res)) },
                    onClick = { open = false; vm.changeGraphView(v) },
                )
            }
        }
    }
}

/** Spaces inside each "Tiefe 12 · Zeit 1 s" item do not break: with a big font only whole items wrap. */
private fun String.keepItemsTogether(): String = split(" · ").joinToString(" · ") { it.replace(' ', '\u00a0') }

@Composable
private fun HiddenWhilePlaying(modifier: Modifier) {
    Text(
        stringResource(R.string.hidden_while_playing), modifier.fillMaxWidth().padding(16.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "1:05" for seconds; "12 s" below a minute; hours as "1:02:03". */
private fun durationText(s: Double): String {
    val t = s.roundToLong()
    return when {
        t < 60 -> "$t s"
        t < 3600 -> String.format(java.util.Locale.ROOT, "%d:%02d", t / 60, t % 60)
        else -> String.format(java.util.Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60)
    }
}

/**
 * Time used per side (sum, longest move; tap on the longest move jumps there). The time and score of
 * the current move stand at the line in the graph (Patrick 19.11.: not a second time above it).
 */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun TimeSummary(vm: AppViewModel, data: GraphData, current: Int) {
    // per player up to the move the board stands at (Patrick 19.11.): time used so far and time left on the clock
    fun isWhite(i: Int) = (i % 2 == 0) == data.startWhite
    val usedName = stringResource(R.string.graph_time_used)
    val leftName = stringResource(R.string.graph_time_left)
    for (white in listOf(true, false)) {
        val upTo = (0..current).filter { isWhite(it) == white }
        val used = upTo.sumOf { data.times.getOrNull(it) ?: 0.0 }
        val left = upTo.lastOrNull { data.clocks.getOrNull(it) != null }?.let { data.clocks[it] }
        val usedText = if (upTo.isEmpty()) "0:00" else durationText(used)
        val leftText = left?.let { durationText(it) } ?: "–"
        Text(
            sideKing(white) + "Σ" + usedText + "\u00a0🕐" + leftText,
            Modifier.padding(end = 8.dp)
                .combinedClickable(onClick = {}, onLongClick = { vm.message = UiMessage(R.string.plain_text, "$usedName $usedText · $leftName $leftText") })
                .semantics { contentDescription = "$usedName $usedText, $leftName $leftText" },
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

/**
 * Time per move as bars (White light, Black dark), seconds on the left; with [withScore] the score as
 * a line over the bars with its scale on the right, as Patrick's "Time and Score" view of Scid vs PC:
 * score range at least −1..+1, rounded out to whole pawns, at most ±10. Tap or drag jumps to the move.
 */
@Composable
private fun TimeGraph(vm: AppViewModel, data: GraphData, withScore: Boolean, modifier: Modifier) {
    val mainNode = generateSequence(vm.node) { it.parent }.firstOrNull { it.isMainLine }
    val currentIndex = data.nodes.indexOfFirst { it === mainNode }
    val dataState by rememberUpdatedState(data)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val lineLabelStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFFFB74D), fontWeight = FontWeight.Medium)
    // bars light blue (White) and dark blue (Black), the score line green so that it stands apart from both
    // (Patrick 20.11.: the black bars could hardly be seen on the dark ground; 21.11.: a softer green, the first was too bright)
    val scoreLine = Color(0xFF9CCC65)
    Canvas(
        modifier
            .background(Color(0xFF3A3A3A))
            .pointerInput(Unit) {
                detectTapGestures { p ->
                    val n = dataState.nodes.size
                    if (n > 0) vm.goTo(dataState.nodes[((p.x / size.width) * n).toInt().coerceIn(0, n - 1)], animate = false)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    val n = dataState.nodes.size
                    if (n > 0) vm.goTo(dataState.nodes[((change.position.x / size.width) * n).toInt().coerceIn(0, n - 1)], animate = false)
                }
            }
    ) {
        val n = data.nodes.size
        if (n == 0) return@Canvas
        val w = size.width
        val h = size.height
        val top = 16.dp.toPx()             // room for the label at the line and the top of the scale
        val bottom = h - 14.dp.toPx()          // room for the move numbers
        fun x(i: Int) = (i + 0.5f) / n * w
        val labelStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFFBDBDBD), fontSize = 10.sp)
        val pad = 3.dp.toPx()
        // seconds: grid lines at a round step
        val maxT = (data.times.filterNotNull().maxOrNull() ?: 1.0).coerceAtLeast(1.0)
        val step = listOf(1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 900, 1800, 3600).firstOrNull { maxT / it <= 4 } ?: 3600
        fun yT(t: Double) = (bottom - (t / maxT) * (bottom - top)).toFloat()
        var g = step
        while (g <= maxT) {
            val y = yT(g.toDouble())
            drawLine(Color(0x40FFFFFF), Offset(0f, y), Offset(w, y), 1f)
            g += step
        }
        // bars
        val bw = (w / n * 0.8f).coerceAtLeast(1f)
        for ((i, t) in data.times.withIndex()) {
            if (t == null) continue
            val white = (i % 2 == 0) == data.startWhite
            val y = yT(t)
            drawRect(if (white) Color(0xFF90CAF9) else Color(0xFF1565C0), Offset(x(i) - bw / 2, y), Size(bw, (bottom - y).coerceAtLeast(1f)))
            if (!white && bw >= 3f) drawRect(Color(0xFF64B5F6), Offset(x(i) - bw / 2, y), Size(bw, (bottom - y).coerceAtLeast(1f)), style = Stroke(1f))
        }
        drawLine(Color(0xFF9A9A9A), Offset(0f, bottom), Offset(w, bottom), 1f)
        // seconds on the left, over the bars on a dark ground so that they stay readable
        g = step
        while (g <= maxT) {
            val y = yT(g.toDouble())
            val t = measurer.measure(durationText(g.toDouble()), labelStyle)
            val at = Offset(pad, (y - t.size.height - 1f).coerceAtLeast(0f))
            drawRect(Color(0xB0303030), at - Offset(1f, 0f), Size(t.size.width + 2f, t.size.height.toFloat()))
            drawText(t, topLeft = at)
            g += step
        }
        if (withScore && data.scores.count { it != null } >= 2) {
            // score range as in the Scid vs PC score graph: at least −1..1, whole pawns, at most ±10
            val pawns = data.scores.map { it?.asPawns?.coerceIn(-10.0, 10.0) }
            val lo = kotlin.math.floor(minOf(-1.0, pawns.filterNotNull().minOrNull() ?: -1.0)).coerceAtLeast(-10.0)
            val hi = (kotlin.math.floor(maxOf(1.0, pawns.filterNotNull().maxOrNull() ?: 1.0)) + 1).coerceAtMost(10.0)
            fun yS(p: Double) = (bottom - (p - lo) / (hi - lo) * (bottom - top)).toFloat()
            // zero line and the scale on the right in steps of 1, 2 or 5
            drawLine(Color(0xFF9E9E9E), Offset(0f, yS(0.0)), Offset(w, yS(0.0)), 1.dp.toPx())
            // the score as steps, one step above each move's bar, jumping at the border to the next bar
            // (as Patrick's "Time and Score" graph of Scid vs PC, 17.11.)
            val half = w / n / 2f
            val path = Path()
            var lastI = -2
            for ((i, p) in pawns.withIndex()) {
                if (p == null) continue
                val y = yS(p)
                if (lastI == i - 1) path.lineTo(x(i) - half, y) else path.moveTo(x(i) - half, y)
                path.lineTo(x(i) + half, y)
                lastI = i
            }
            drawPath(path, scoreLine, style = Stroke(2.dp.toPx()))
            // the scale after the line, so that the line does not cover it
            val sStep = listOf(1, 2, 5).first { (hi - lo) / it <= 6 }
            var v = kotlin.math.ceil(lo / sStep) * sStep
            while (v <= hi) {
                val t = measurer.measure(if (v > 0) "+" + v.toInt() else if (v < 0) "−" + (-v).toInt() else "0", labelStyle.copy(color = scoreLine))
                val at = Offset(w - t.size.width - pad, (yS(v) - t.size.height / 2f).coerceIn(0f, bottom - t.size.height))
                drawRect(Color(0xB0303030), at - Offset(1f, 0f), Size(t.size.width + 2f, t.size.height.toFloat()))
                drawText(t, topLeft = at)
                v += sStep
            }
            for ((i, j) in data.judgements.withIndex()) {
                val p = pawns[i] ?: continue
                val color = judgementColor(j ?: continue)
                drawCircle(Color.Black, 4.5.dp.toPx(), Offset(x(i), yS(p)))
                drawCircle(color, 3.5.dp.toPx(), Offset(x(i), yS(p)))
            }
        }
        if (currentIndex >= 0) {
            val cx = x(currentIndex)
            drawLine(Color(0xFFFF9800), Offset(cx, 0f), Offset(cx, h), 2.dp.toPx())
            // time and score of the move at the line, as Scid vs PC writes them there ("493 s  +0.09")
            val label = listOfNotNull(
                data.times.getOrNull(currentIndex)?.let { durationText(it) },
                if (withScore) data.scores.getOrNull(currentIndex)?.let { EngineFeatures.scoreText(it) } else null,
            ).joinToString("\n")         // time above score (Patrick 19.11.)
            if (label.isNotEmpty()) {
                // as big as the score below the board (Patrick 19.11.)
                val t = measurer.measure(label, lineLabelStyle)
                val lx = if (cx + 4f + t.size.width < w - 30.dp.toPx()) cx + 4f else cx - 4f - t.size.width
                val at = Offset(lx.coerceAtLeast(0f), top)
                drawRect(Color(0xC0303030), at - Offset(2f, 0f), Size(t.size.width + 4f, t.size.height.toFloat()))
                drawText(t, topLeft = at)
            }
        }
        // move numbers at the bottom
        val firstNumber = vm.game.startPosition.fullMoveCounter
        val moves = (n + 1) / 2
        val mStep = when { moves <= 20 -> 5; moves <= 60 -> 10; moves <= 120 -> 20; else -> 40 }
        var mv = ((firstNumber + mStep - 1) / mStep) * mStep
        while (true) {
            val ply = (mv - firstNumber) * 2 - (if (data.startWhite) 0 else 1)
            if (ply >= n) break
            if (ply >= 0) {
                val t = measurer.measure(mv.toString(), labelStyle)
                drawText(t, topLeft = Offset((x(ply) - t.size.width / 2f).coerceIn(0f, w - t.size.width), h - t.size.height - 1f))
            }
            mv += mStep
        }
        drawRect(Color(0xFF9A9A9A), Offset.Zero, Size(w, h), style = Stroke(1.dp.toPx()))
    }
}

/** Curve of the winning percentage (as on Lichess): White's share is white, Black's is dark. Tap or drag jumps to the move. */
@Composable
private fun ScoreGraph(vm: AppViewModel, data: GraphData, modifier: Modifier) {
    // The same line as in "Time and score" (Patrick 20.11.): score in pawns as steps, range at least
    // −1..+1, whole pawns, at most ±10 (Scid vs PC score graph), green, scale on the right, the value at
    // the orange line. Under the line only a faint area down to 0 (the light area hid the dots).
    // In a variation the line stands at the main line move the variation left from.
    val mainNode = generateSequence(vm.node) { it.parent }.firstOrNull { it.isMainLine }
    val currentIndex = data.nodes.indexOfFirst { it === mainNode }
    val dataState by rememberUpdatedState(data)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val scoreLine = Color(0xFF9CCC65)
    val lineLabelStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFFFB74D), fontWeight = FontWeight.Medium)
    Canvas(
        modifier
            .background(Color(0xFF3A3A3A))
            .pointerInput(Unit) {
                fun jump(p: Offset) {
                    val d = dataState
                    val n = d.nodes.size
                    if (n == 0) return
                    var i = ((p.x / size.width) * n).toInt().coerceIn(0, n - 1)
                    // a tap near a coloured dot takes exactly that move (the dots are small, the moves close)
                    val sc = scoreScale(d, size.height.toFloat())
                    val near = 16.dp.toPx()
                    var best = near * near
                    for ((k, jd) in d.judgements.withIndex()) {
                        val pw = sc.pawns[k] ?: continue
                        if (jd == null) continue
                        val dx = (k + 0.5f) / n * size.width - p.x
                        val dy = sc.y(pw) - p.y
                        if (dx * dx + dy * dy < best) { best = dx * dx + dy * dy; i = k }
                    }
                    vm.goTo(d.nodes[i], animate = false)
                }
                detectTapGestures { jump(it) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    val n = dataState.nodes.size
                    if (n > 0) vm.goTo(dataState.nodes[((change.position.x / size.width) * n).toInt().coerceIn(0, n - 1)], animate = false)
                }
            }
    ) {
        val n = data.nodes.size
        if (n == 0) return@Canvas
        val w = size.width
        val h = size.height
        fun x(i: Int) = (i + 0.5f) / n * w
        val sc = scoreScale(data, h)
        val labelStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFFBDBDBD), fontSize = 10.sp)
        val pad = 3.dp.toPx()
        val half = w / n / 2f
        // grid at the scale steps
        val sStep = listOf(1, 2, 5).first { (sc.hi - sc.lo) / it <= 6 }
        var v = kotlin.math.ceil(sc.lo / sStep) * sStep
        while (v <= sc.hi) {
            if (v != 0.0) drawLine(Color(0x40FFFFFF), Offset(0f, sc.y(v)), Offset(w, sc.y(v)), 1f)
            v += sStep
        }
        // faint area between the steps and 0, then the steps themselves
        val zero = sc.y(0.0)
        for ((i, p) in sc.pawns.withIndex()) {
            if (p == null) continue
            val y = sc.y(p)
            drawRect(if (p >= 0) Color(0x30FFFFFF) else Color(0x30000000), Offset(x(i) - half, minOf(y, zero)), Size(2 * half, kotlin.math.abs(zero - y)))
        }
        drawLine(Color(0xFF9E9E9E), Offset(0f, zero), Offset(w, zero), 1.dp.toPx())
        val path = Path()
        var lastI = -2
        for ((i, p) in sc.pawns.withIndex()) {
            if (p == null) continue
            val y = sc.y(p)
            if (lastI == i - 1) path.lineTo(x(i) - half, y) else path.moveTo(x(i) - half, y)
            path.lineTo(x(i) + half, y)
            lastI = i
        }
        drawPath(path, scoreLine, style = Stroke(2.dp.toPx()))
        // the scale on the right, after the line so that the line does not cover it
        v = kotlin.math.ceil(sc.lo / sStep) * sStep
        while (v <= sc.hi) {
            val t = measurer.measure(if (v > 0) "+" + v.toInt() else if (v < 0) "−" + (-v).toInt() else "0", labelStyle.copy(color = scoreLine))
            val at = Offset(w - t.size.width - pad, (sc.y(v) - t.size.height / 2f).coerceIn(0f, sc.bottom - t.size.height))
            drawRect(Color(0xB0303030), at - Offset(1f, 0f), Size(t.size.width + 2f, t.size.height.toFloat()))
            drawText(t, topLeft = at)
            v += sStep
        }
        // mistakes and blunders as dots on the line
        for ((i, j) in data.judgements.withIndex()) {
            val p = sc.pawns[i] ?: continue
            val color = judgementColor(j ?: continue)
            drawCircle(Color.Black, 4.5.dp.toPx(), Offset(x(i), sc.y(p)))
            drawCircle(color, 3.5.dp.toPx(), Offset(x(i), sc.y(p)))
        }
        if (currentIndex >= 0) {
            val cx = x(currentIndex)
            drawLine(Color(0xFFFF9800), Offset(cx, 0f), Offset(cx, h), 2.dp.toPx())
            // the score at the line, as in "Time and score"
            data.scores.getOrNull(currentIndex)?.let { score ->
                val t = measurer.measure(EngineFeatures.scoreText(score), lineLabelStyle)
                val lx = if (cx + 4f + t.size.width < w - 30.dp.toPx()) cx + 4f else cx - 4f - t.size.width
                val at = Offset(lx.coerceAtLeast(0f), sc.top)
                drawRect(Color(0xC0303030), at - Offset(2f, 0f), Size(t.size.width + 4f, t.size.height.toFloat()))
                drawText(t, topLeft = at)
            }
        }
        // move numbers at the bottom
        val firstNumber = vm.game.startPosition.fullMoveCounter
        val moves = (n + 1) / 2
        val step = when { moves <= 20 -> 5; moves <= 60 -> 10; moves <= 120 -> 20; else -> 40 }
        var mv = ((firstNumber + step - 1) / step) * step
        while (true) {
            val ply = (mv - firstNumber) * 2 - (if (data.startWhite) 0 else 1)
            if (ply >= n) break
            if (ply >= 0) {
                val t = measurer.measure(mv.toString(), labelStyle)
                drawText(t, topLeft = Offset((x(ply) - t.size.width / 2f).coerceIn(0f, w - t.size.width), h - t.size.height - 1f))
            }
            mv += step
        }
        drawRect(Color(0xFF9A9A9A), Offset.Zero, Size(w, h), style = Stroke(1.dp.toPx()))
    }
}

/** Score range of the graphs in pawns, as in the score graph of Scid vs PC: at least −1..+1, whole pawns, at most ±10. */
private class ScoreScale(val pawns: List<Double?>, val lo: Double, val hi: Double, val top: Float, val bottom: Float) {
    fun y(p: Double): Float = (bottom - (p - lo) / (hi - lo) * (bottom - top)).toFloat()
}

private fun androidx.compose.ui.unit.Density.scoreScale(data: GraphData, h: Float): ScoreScale {
    val pawns = data.scores.map { it?.asPawns?.coerceIn(-10.0, 10.0) }
    val lo = kotlin.math.floor(minOf(-1.0, pawns.filterNotNull().minOrNull() ?: -1.0)).coerceAtLeast(-10.0)
    val hi = (kotlin.math.floor(maxOf(1.0, pawns.filterNotNull().maxOrNull() ?: 1.0)) + 1).coerceAtMost(10.0)
    return ScoreScale(pawns, lo, hi, 16.dp.toPx(), h - 14.dp.toPx())
}

// ---------------------------------------------------------------------------- PGN panel

@Composable
fun PgnPanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Moves as one long line, broken by the text view at the screen edge. Each move can be tapped
    // (as in Scid vs PC), the current move is marked. "12. e4" stays together (no-break space,
    // same length, so the positions of the moves stay right).
    val current = vm.node
    val currentBackground = MaterialTheme.colorScheme.primaryContainer
    val moveColor = MaterialTheme.colorScheme.onSurface
    val style = vm.pgnStyle
    val short = vm.pgnShortHeader
    val shortHeader = if (short) shortHeader(vm) else ""
    val figurines = vm.figurines
    val letters = vm.pieceLetters
    // variations in their own colour, as in the PGN window of Scid vs PC (Patrick 20.11.)
    val variationColor = MaterialTheme.colorScheme.primary
    val data = remember(vm.game, vm.treeVersion, style, short, shortHeader, figurines, letters) {
        val raw = ArrayList<io.github.patrickric.scidpocket.chess.MoveSpan>()
        val vars = ArrayList<io.github.patrickric.scidpocket.chess.VariationSpan>()
        // readable on the screen: "1.d4 ♘f6 2.c4" (Patrick 19.11.), "2.Sf3" in German (20.11.); copying,
        // sharing and saving stay plain PGN
        val body = io.github.patrickric.scidpocket.chess.PgnWriter.write(vm.game, 0, raw, style.copy(headers = !short, readable = true, figurines = figurines, letters = letters, hiddenHeaders = LINK_HEADERS), vars)
            .replace(Regex("""(\d+\.(?:\.\.)?) """), "$1\u00a0")
        // the short header stands before the moves; the move positions move by its length
        val text = shortHeader + body
        val k = shortHeader.length
        Triple(text, raw.map { it.copy(start = it.start + k, end = it.end + k) }, vars.map { it.copy(start = it.start + k, end = it.end + k) })
    }
    val (pgn, spans, variations) = data
    val links = touchExploration()
    val annotated = remember(pgn, current, currentBackground, variationColor, links) {
        androidx.compose.ui.text.buildAnnotatedString {
            append(pgn)
            val plain = androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = moveColor))
            val inVariation = androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = variationColor))
            for (v in variations) addStyle(androidx.compose.ui.text.SpanStyle(color = variationColor), v.start, v.end)
            for (sp in spans) {
                val node = sp.node
                val side = links && variations.any { sp.start >= it.start && sp.end <= it.end }
                if (links) addLink(androidx.compose.ui.text.LinkAnnotation.Clickable("move", if (side) inVariation else plain) { vm.goTo(node) }, sp.start, sp.end)
                if (node === current) addStyle(androidx.compose.ui.text.SpanStyle(background = currentBackground, fontWeight = FontWeight.Bold), sp.start, sp.end)
            }
        }
    }
    val currentStart = spans.firstOrNull { it.node === current }?.start ?: -1
    val shareTitle = stringResource(R.string.menu_share)
    Column(modifier.fillMaxSize()) {
        // small buttons as in the engine line (Patrick 15.11.); switches for what is shown, as in the
        // PGN window of Scid vs PC (Patrick 16.11.); they change only the view, not copying or saving
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                PgnSwitches(vm)
            }
            SmallSymbolButton("A−", stringResource(R.string.font_smaller)) { vm.changeFont(io.github.patrickric.scidpocket.FontArea.Pgn, -1) }
            SmallSymbolButton("A+", stringResource(R.string.font_bigger)) { vm.changeFont(io.github.patrickric.scidpocket.FontArea.Pgn, 1) }
            SmallSymbolButton("⧉", stringResource(R.string.pgn_copy)) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("PGN", vm.currentPgn()))
                vm.message = UiMessage(R.string.pgn_copied)
            }
            SmallSymbolButton("📋", stringResource(R.string.pgn_paste)) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                if (text.isBlank()) vm.message = UiMessage(R.string.no_pgn_found) else vm.receivePgn("clipboard", text)
            }
            val shareText = stringResource(R.string.pgn_share)
            Box(Modifier.size(36.dp).clickable { sharePgn(context, vm, shareTitle) }.semantics { contentDescription = shareText }, contentAlignment = Alignment.Center) {
                Icon(androidx.compose.material.icons.Icons.Filled.Share, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        HorizontalDivider()
        val scroll = rememberScrollState()
        var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
        // keep the current move in view
        LaunchedEffect(currentStart, layout) {
            val l = layout ?: return@LaunchedEffect
            if (currentStart < 0 || currentStart > pgn.length) return@LaunchedEffect
            val line = l.getLineForOffset(currentStart)
            val top = l.getLineTop(line)
            val bottom = l.getLineBottom(line)
            val view = scroll.viewportSize
            if (view > 0 && (top < scroll.value || bottom > scroll.value + view)) scroll.animateScrollTo((top - view / 3f).toInt().coerceAtLeast(0))
        }
        val hit = remember(annotated, spans) { MoveText(annotated, currentStart, spans.map { MoveSpanNode(it.start, it.end, it.node) }) }
        Text(
            annotated,
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 6.dp)
                // long press: DroidFish's "Edit game" menu for the pressed move (Patrick 16.11.), else for
                // the current one. The rest of the press is swallowed. A tap goes to the move.
                .pointerInput(hit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        var cancelled = false
                        val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            if (waitForUpOrCancellation(androidx.compose.ui.input.pointer.PointerEventPass.Initial) == null) cancelled = true
                        }
                        if (cancelled) return@awaitEachGesture                       // scroll
                        if (ended != null) {                                         // tap
                            layout?.takeIf { !links && !down.isConsumed }?.let { hit.spanAt(it, down.position) }?.let { vm.goTo(it.node) }
                            return@awaitEachGesture
                        }
                        val n = layout?.let { hit.nodeAt(it, down.position) } ?: vm.node
                        vm.goTo(n, animate = false)
                        vm.dialog = Dialog.MoveMenu(n)
                        do {
                            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = vm.fontSize(io.github.patrickric.scidpocket.FontArea.Pgn).sp,
                lineHeight = (vm.fontSize(io.github.patrickric.scidpocket.FontArea.Pgn) * 1.5f).sp,
            ),
            onTextLayout = { layout = it },
        )
    }
}

/**
 * The view switches of the PGN window as symbols taken from PGN itself (Patrick 16.11.: words on
 * buttons are hard to translate into 20 languages): [ ] tags, ( ) variations, { } comments,
 * ± evaluations, ⏱ times, ↗ arrows/squares, !? symbols. The name shows on a long press and for TalkBack.
 */
@Composable
internal fun PgnSwitches(vm: AppViewModel) {
    val st = vm.pgnStyle
    PgnSwitch(vm, "[ ]", stringResource(R.string.pgn_full_header), !vm.pgnShortHeader) { vm.toggleShortHeader() }
    PgnSwitch(vm, "( )", stringResource(R.string.pgn_variations), st.variations) { vm.changePgnStyle(st.copy(variations = !st.variations)) }
    PgnSwitch(vm, "{ }", stringResource(R.string.pgn_comments), st.comments) { vm.changePgnStyle(st.copy(comments = !st.comments)) }
    PgnSwitch(vm, "±", stringResource(R.string.pgn_evals), st.evals) { vm.changePgnStyle(st.copy(evals = !st.evals)) }
    PgnSwitch(vm, "⏱", stringResource(R.string.pgn_times), st.times) { vm.changePgnStyle(st.copy(times = !st.times)) }
    PgnSwitch(vm, "↗", stringResource(R.string.pgn_marks), st.marks) { vm.changePgnStyle(st.copy(marks = !st.marks)) }
    PgnSwitch(vm, "!?", stringResource(R.string.pgn_symbols), st.symbols) { vm.changePgnStyle(st.copy(symbols = !st.symbols)) }
}

/** A small on/off switch: filled when on; long press tells its name. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun PgnSwitch(vm: AppViewModel, symbol: String, name: String, on: Boolean, onClick: () -> Unit) {
    val state = stringResource(if (on) R.string.quick_on else R.string.quick_off)
    Text(
        symbol,
        Modifier.padding(end = 4.dp)
            .background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = { vm.message = UiMessage(R.string.plain_text, "$name: $state") })
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics { contentDescription = name; stateDescription = state },
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1,
        color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Three lines as the short header of Scid vs PC: players with Elo; event, site, round, date; result, ECO, opening. */
@Composable
private fun shortHeader(vm: AppViewModel): String {
    val g = vm.game
    fun h(t: String) = g.header(t).takeIf { it.isNotBlank() && it != "?" && !it.startsWith("????") } ?: ""
    fun p(name: String, elo: String) = h(name).ifEmpty { "?" } + h(elo).takeIf { it.isNotEmpty() && it != "0" }?.let { " ($it)" }.orEmpty()
    // nothing that only says "unknown" ("? – ?", "*")
    val l1 = if (h("White").isEmpty() && h("Black").isEmpty()) "" else p("White", "WhiteElo") + " – " + p("Black", "BlackElo")
    val l2 = listOf(h("Event"), h("Site"), h("Round").let { if (it.isNotEmpty()) stringResource(R.string.pgn_round, it) else "" }, h("Date").replace(".??", ""))
        .filter { it.isNotEmpty() }.joinToString(", ")
    val l3 = listOf(h("Result").takeIf { it != "*" } ?: "", h("ECO"), h("Opening") + h("Variation").let { if (it.isNotEmpty()) ": $it" else "" }).filter { it.isNotEmpty() }.joinToString("  ")
    val lines = listOf(l1, l2, l3).filter { it.isNotEmpty() }
    return if (lines.isEmpty()) "" else lines.joinToString("\n") + "\n\n"
}

/** A symbol button; its name shows on a long press (and for TalkBack), so nothing on it needs translating. */
@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun IconLikeButton(vm: AppViewModel, symbol: String, description: String, size: Int = 40, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).combinedClickable(onClick = onClick, onLongClick = { vm.message = UiMessage(R.string.plain_text, description) })
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SmallSymbolButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clickable(onClick = onClick).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Text(symbol, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
    }
}

internal fun sharePgn(context: Context, vm: AppViewModel, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("application/x-chess-pgn")
        .putExtra(Intent.EXTRA_TEXT, vm.currentPgn())
        .putExtra(Intent.EXTRA_SUBJECT, vm.game.header("White") + " - " + vm.game.header("Black"))
    context.startActivity(Intent.createChooser(send, title))
}

// ---------------------------------------------------------------------------- game list panel

@Composable
fun GamesPanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        if (vm.dbName == null) {
            Text(
                stringResource(R.string.games_panel_empty), Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { vm.tab = Tab.Database }, modifier = Modifier.padding(start = 16.dp)) { Text(stringResource(R.string.tab_database)) }
        } else {
            GameList(vm, compact = true)
        }
    }
}

// ---------------------------------------------------------------------------- opening tree

/** The moves played in the current position in the open database ("Open base as tree" of Scid vs PC). */
@Composable
fun TreePanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    // shown: search the tree (Lichess Masters needs no open base, so nothing else asks after a start)
    LaunchedEffect(Unit) { vm.updateTree() }
    Column(modifier.fillMaxSize()) {
        if (vm.dbName == null && vm.treeRefPath == null) {
            Text(
                stringResource(R.string.tree_no_database), Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(start = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.tab = Tab.Database }) { Text(stringResource(R.string.tab_database)) }
                // the masters database of Lichess needs no base of its own (Patrick 20.11.)
                OutlinedButton(onClick = { vm.setTreeBase(io.github.patrickric.scidpocket.TREE_MASTERS) }) { Text(stringResource(R.string.tree_masters)) }
            }
            return@Column
        }
        val tree = vm.tree
        val dim = MaterialTheme.colorScheme.onSurfaceVariant
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            // name of the tree's base; tap = choose another base (reference tree as in Scid vs PC)
            var choose by remember { mutableStateOf(false) }
            Box(Modifier.weight(1f)) {
                Text(
                    (if (vm.treeRefPath != null) "⇄ " else "") + baseLabel(vm.treeRefPath ?: vm.dbPath) + " ▾" +
                        (if (tree != null) "  ·  " + gamesText(tree.total) else ""),
                    Modifier.clickable { choose = true }.padding(vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.primary,
                )
                DropdownMenu(expanded = choose, onDismissRequest = { choose = false }) {
                    Text(
                        stringResource(R.string.tree_base_title), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                    val open = vm.dbPath
                    if (open != null) {
                        DropdownMenuItem(
                            text = { Text((if (vm.treeRefPath == null) "● " else "○ ") + stringResource(R.string.tree_base_open, baseLabel(vm.dbPath))) },
                            onClick = { choose = false; vm.setTreeBase(null) },
                        )
                    }
                    for ((ref, name) in listOf(io.github.patrickric.scidpocket.TREE_MASTERS to R.string.tree_masters, io.github.patrickric.scidpocket.TREE_GAMES to R.string.tree_lichess_games)) {
                        DropdownMenuItem(
                            text = { Text((if (vm.treeRefPath == ref) "● " else "○ ") + stringResource(name)) },
                            onClick = { choose = false; vm.setTreeBase(ref) },
                        )
                    }
                    val refPath = vm.treeRefPath
                    val chosen = listOfNotNull(refPath?.takeIf { it != io.github.patrickric.scidpocket.TREE_MASTERS && it != io.github.patrickric.scidpocket.TREE_GAMES && it !in vm.recent })
                    for (path in chosen + vm.recent.filter { it != open }) {
                        DropdownMenuItem(
                            text = { Text((if (vm.treeRefPath == path) "● " else "○ ") + baseLabel(path)) },
                            onClick = { choose = false; vm.setTreeBase(path) },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text((if (vm.holdArrow) "☑ " else "☐ ") + stringResource(R.string.hold_arrow)) }, onClick = { choose = false; vm.toggleHoldArrow() })
                    Text(
                        stringResource(R.string.tree_base_hint), Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(260.dp),
                        style = MaterialTheme.typography.bodySmall, color = dim,
                    )
                    // the column names live here, so that the header line keeps room for the number of games
                    Text(
                        stringResource(R.string.tree_columns), Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(260.dp),
                        style = MaterialTheme.typography.labelMedium, color = dim,
                    )
                }
            }
            // Lichess Games: filter (time control, rating) and access token
            if (vm.treeRefPath == io.github.patrickric.scidpocket.TREE_GAMES) {
                var settings by remember { mutableStateOf(false) }
                IconLikeButton(vm, "⚙", stringResource(R.string.explorer_settings), size = 36) { settings = true }
                if (settings) LichessGamesDialog(vm) { settings = false }
            }
            // positions in the tree cache, as Scid vs PC's "Cache info" (Patrick 16.11.)
            if (vm.treeCacheCount > 0) {
                Text(
                    stringResource(R.string.tree_cache, vm.treeCacheCount, vm.treeCacheMax), Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.labelSmall, color = dim, maxLines = 1,
                )
            }
        }
        if (vm.treeBusy) LinearProgressIndicator(progress = { vm.treeProgress }, modifier = Modifier.fillMaxWidth()) else HorizontalDivider()
        if (vm.treeLoadingIndex) {
            // The first search in a base loads its whole index (Caissabase on the Moto G30: about 11 s).
            Text(
                stringResource(R.string.tree_loading_index), Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium, color = dim,
            )
        }
        val isMasters = vm.treeIsExplorer
        if (isMasters && !vm.treeBusy) ExplorerProblemText(vm, vm.explorerProblem)
        if (tree == null) return@Column
        val whiteToMove = vm.position.whiteMove
        MovePreviewList(vm) { preview ->
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).then(preview)) {
            if (tree.moves.isEmpty()) {
                Text(stringResource(R.string.tree_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = dim)
            }
            TreeMoveRows(vm, tree)
            // best games of the masters database: tap = the game from Lichess, at this position
            if (isMasters) ExplorerGames(vm, vm.mastersGames) { vm.openMastersGame(it) }
            if (vm.treeBestGames.isNotEmpty()) {
                Text(
                    stringResource(R.string.tree_best_games), Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelLarge, color = dim,
                )
                for (h in vm.treeBestGames) {
                    Row(Modifier.fillMaxWidth().clickable { vm.openTreeGame(h.index) }.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                h.white + (if (h.whiteElo > 0) " (${h.whiteElo})" else "") + " – " + h.black + (if (h.blackElo > 0) " (${h.blackElo})" else ""),
                                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(listOf(h.event.trim(), h.dateText).filter { it.isNotEmpty() && it != "?" }.joinToString("  ·  "), style = MaterialTheme.typography.labelSmall, color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(h.resultText, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    HorizontalDivider()
                }
            }
        }
        }
    }
}

@Composable
private fun ResultBar(white: Long, draws: Long, black: Long, modifier: Modifier) {
    val total = (white + draws + black).coerceAtLeast(1).toFloat()
    val outline = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val w = size.width * white / total
        val d = size.width * draws / total
        drawRect(Color(0xFFF4F4F4), size = Size(w, size.height))
        drawRect(Color(0xFF9A9A9A), Offset(w, 0f), Size(d, size.height))
        drawRect(Color(0xFF2B2B2B), Offset(w + d, 0f), Size(size.width - w - d, size.height))
        drawRect(outline, size = size, style = Stroke(1.dp.toPx()))
    }
}

// ---------------------------------------------------------------------------- opening book

/** Moves of the opening book (Polyglot), one line each: move, share as bar and number, weight. Tap = play. */
@Composable
fun BookPanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    val b = vm.books
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    LaunchedEffect(Unit) { vm.updateBook() }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            var choose by remember { mutableStateOf(false) }
            Box(Modifier.weight(1f)) {
                Text(
                    b.label(b.selected) + " ▾", Modifier.clickable { choose = true }.padding(vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                DropdownMenu(expanded = choose, onDismissRequest = { choose = false }) {
                    Text(
                        stringResource(R.string.book_choose), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                    val list = remember(choose) { b.available(listOf(vm.dbPath?.let { java.io.File(it).parentFile })) }
                    for (book in list) {
                        DropdownMenuItem(
                            text = { Text((if (book == b.selected) "● " else "○ ") + b.label(book)) },
                            onClick = { choose = false; vm.selectBook(book) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.book_import), color = MaterialTheme.colorScheme.primary) },
                        onClick = { choose = false; vm.pickBook?.invoke() },
                    )
                    DropdownMenuItem(text = { Text((if (vm.holdArrow) "☑ " else "☐ ") + stringResource(R.string.hold_arrow)) }, onClick = { choose = false; vm.toggleHoldArrow() })
                    Text(
                        stringResource(R.string.book_hint), Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(260.dp),
                        style = MaterialTheme.typography.bodySmall, color = dim,
                    )
                }
            }
            Text(stringResource(R.string.book_columns), style = MaterialTheme.typography.labelSmall, color = dim)
        }
        HorizontalDivider()
        val err = b.error
        if (err != null) {
            Text(stringResource(R.string.engine_error, err), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
            return@Column
        }
        MovePreviewList(vm) { preview ->
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).then(preview)) {
            if (b.moves.isEmpty() && b.movesFen.isNotEmpty()) {
                Text(stringResource(R.string.book_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = dim)
            }
            val barColor = MaterialTheme.colorScheme.primary
            val track = MaterialTheme.colorScheme.surfaceVariant
            for (m in b.moves) {
                Row(
                    Modifier.fillMaxWidth().movePreviewRow(m.san).clickable { vm.playSan(m.san) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        vm.showSan(m.san), Modifier.width(64.dp),
                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    Canvas(Modifier.weight(1f).height(9.dp)) {
                        drawRect(track)
                        drawRect(barColor, size = Size(size.width * m.share.toFloat(), size.height))
                    }
                    Text(
                        String.format("%.1f%%", m.share * 100), Modifier.width(58.dp),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.End,
                    )
                    Text(
                        m.weight.toString(), Modifier.width(56.dp),
                        style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1, textAlign = TextAlign.End,
                    )
                }
                HorizontalDivider()
            }
        }
        }
    }
}

// ---------------------------------------------------------------------------- tablebase

/**
 * Syzygy tablebases (Patrick 16.11.): the verdict for the position and every move with win, draw or
 * loss and DTZ, best first, as the tablebase view of the Lichess app. Tap = play the move.
 * "On the board" switches the coloured target squares of DroidFish on and off.
 */
@Composable
fun TablebasePanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    // hidden while playing against the engine: it would tell the best moves (Patrick 16.11.)
    if (vm.engine.play != null) { HiddenWhilePlaying(modifier); return }
    val tb = vm.tablebase
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    LaunchedEffect(Unit) { vm.updateBook() }
    val info = tb.info?.takeIf { it.fen == org.petero.droidfish.gamelogic.TextIO.toFEN(vm.position) }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val here = info?.position
            val verdict = when {
                here == null -> ""
                here.wdl == 0 -> stringResource(R.string.tb_drawn)
                (here.wdl > 0) == vm.position.whiteMove -> stringResource(R.string.tb_white_wins)
                else -> stringResource(R.string.tb_black_wins)
            } + (here?.dtz?.takeIf { here.wdl != 0 }?.let { "  ·  " + stringResource(R.string.tb_dtz, it) } ?: "")
            Text(
                verdict, Modifier.weight(1f).padding(vertical = 10.dp),
                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = when { here == null -> dim; here.wdl == 0 -> dim; else -> MaterialTheme.colorScheme.onSurface },
            )
            Row(
                Modifier.clickable { tb.toggleBoardHints() }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Checkbox(checked = tb.boardHints, onCheckedChange = null)
                Text(stringResource(R.string.tb_board), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        HorizontalDivider()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            val note = when (info?.status) {
                null -> null
                io.github.patrickric.scidpocket.TbInfo.Status.Ok -> null
                io.github.patrickric.scidpocket.TbInfo.Status.NoTables -> stringResource(R.string.tb_no_tables)
                io.github.patrickric.scidpocket.TbInfo.Status.TooManyPieces -> stringResource(R.string.tb_too_many, info.pieces, vm.engine.syzygyStatus.second)
                io.github.patrickric.scidpocket.TbInfo.Status.Castling -> stringResource(R.string.tb_castling)
                io.github.patrickric.scidpocket.TbInfo.Status.Unknown -> stringResource(R.string.tb_unknown)
            }
            if (note != null) Text(note, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = dim)
            for (m in info?.moves.orEmpty()) {
                val r = m.result
                val (label, color) = when {
                    r.mate -> stringResource(R.string.tb_mate) to Color(0xFF2E8B3A)
                    r.wdl > 0 -> stringResource(R.string.tb_win) to Color(0xFF2E8B3A)
                    r.wdl < 0 -> stringResource(R.string.tb_loss) to Color(0xFFC62828)
                    else -> stringResource(R.string.tb_draw) to Color(0xFF707880)
                }
                Row(
                    Modifier.fillMaxWidth().clickable { vm.playSan(m.san) }.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        vm.showSan(m.san), Modifier.width(80.dp),
                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    Text(
                        label, Modifier.background(color, RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1,
                    )
                    Spacer(Modifier.weight(1f))
                    val dtz = r.dtz
                    if (!r.mate && r.wdl != 0 && dtz != null) {
                        Text(stringResource(R.string.tb_dtz, dtz), style = MaterialTheme.typography.bodyMedium, color = dim, maxLines = 1)
                    }
                }
                HorizontalDivider()
            }
            if (info?.status == io.github.patrickric.scidpocket.TbInfo.Status.Ok) {
                Text(stringResource(R.string.tb_hint), Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = dim)
            }
        }
    }
}

// ---------------------------------------------------------------------------- cloud

/** Cloud evaluations (chessdb.cn or Lichess), as the cloud window of Scid vs PC. Tap = play the move. */
@Composable
fun CloudPanel(vm: AppViewModel, modifier: Modifier = Modifier) {
    // hidden while playing against the engine: it would tell the best moves (Patrick 16.11.)
    if (vm.engine.play != null) { HiddenWhilePlaying(modifier); return }
    val c = vm.cloud
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    LaunchedEffect(Unit) { vm.updateBook() }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            var choose by remember { mutableStateOf(false) }
            // clearing throws away what was asked from the servers: ask first (Patrick 16.11.)
            var askClear by remember { mutableStateOf(false) }
            if (askClear) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { askClear = false },
                    title = { Text(stringResource(R.string.cloud_clear_title)) },
                    text = { Text(stringResource(R.string.cloud_clear_ask)) },
                    confirmButton = { TextButton(onClick = { askClear = false; c.clearCache() }) { Text(stringResource(R.string.cloud_clear_yes)) } },
                    dismissButton = { TextButton(onClick = { askClear = false }) { Text(stringResource(R.string.cancel)) } },
                )
            }
            Box(Modifier.weight(1f)) {
                val date = if (c.statusTime > 0) java.text.SimpleDateFormat("yyyy.MM.dd", java.util.Locale.ROOT).format(java.util.Date(c.statusTime * 1000)) else ""
                val status = when (c.status) {
                    io.github.patrickric.scidpocket.CloudStatus.Cache -> stringResource(R.string.cloud_status_cache, date)
                    io.github.patrickric.scidpocket.CloudStatus.Wait -> stringResource(R.string.cloud_status_wait)
                    io.github.patrickric.scidpocket.CloudStatus.Online -> stringResource(R.string.cloud_status_online)
                    io.github.patrickric.scidpocket.CloudStatus.Offline -> stringResource(R.string.cloud_status_offline, date)
                    io.github.patrickric.scidpocket.CloudStatus.NoConnection -> stringResource(R.string.cloud_status_no_connection)
                    io.github.patrickric.scidpocket.CloudStatus.Unknown -> stringResource(R.string.cloud_status_unknown)
                    io.github.patrickric.scidpocket.CloudStatus.Off -> stringResource(R.string.cloud_status_off)
                }
                // symbol: where the shown data comes from (Patrick 15.11.)
                val symbol = when (c.status) {
                    io.github.patrickric.scidpocket.CloudStatus.Online -> "🌐"
                    io.github.patrickric.scidpocket.CloudStatus.Cache -> "💾"
                    io.github.patrickric.scidpocket.CloudStatus.Offline -> "💾⚠"
                    io.github.patrickric.scidpocket.CloudStatus.Wait -> "⏳"
                    else -> "⚠"
                }
                val exp = vm.cloudExplorer
                val expTree = vm.cloudExpTree
                Text(
                    // Lichess Masters/Games: the name and the number of games instead of the evaluation status
                    if (exp != null) stringResource(explorerName(exp)) + " ▾" + (if (expTree != null) "  ·  " + gamesText(expTree.total) else "")
                    else c.source.label + " ▾  ·  " + symbol + " " + status,
                    Modifier.clickable { choose = true }.padding(vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                DropdownMenu(expanded = choose, onDismissRequest = { choose = false }) {
                    // the four sources of the cloud window of Scid vs PC (Patrick 20.11.)
                    for (s in io.github.patrickric.scidpocket.CloudSource.entries) {
                        DropdownMenuItem(
                            text = { Text((if (exp == null && s == c.source) "● " else "○ ") + s.label) },
                            onClick = { choose = false; vm.changeCloudExplorer(null); c.changeSource(s) },
                        )
                    }
                    for (x in io.github.patrickric.scidpocket.ExplorerSource.entries) {
                        DropdownMenuItem(
                            text = { Text((if (exp == x) "● " else "○ ") + stringResource(explorerName(x))) },
                            onClick = { choose = false; vm.changeCloudExplorer(x) },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text((if (c.online) "☑ " else "☐ ") + stringResource(R.string.cloud_online)) }, onClick = { choose = false; c.toggleOnline() })
                    DropdownMenuItem(text = { Text((if (vm.holdArrow) "☑ " else "☐ ") + stringResource(R.string.hold_arrow)) }, onClick = { choose = false; vm.toggleHoldArrow() })
                    Text(
                        stringResource(R.string.cloud_max_age), Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    for (days in listOf(1, 30, 365)) {
                        DropdownMenuItem(
                            text = { Text((if (c.maxAgeDays == days) "● " else "○ ") + pluralStringResource(R.plurals.cloud_days, days, days)) },
                            onClick = { choose = false; c.changeMaxAge(days) },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text(stringResource(R.string.cloud_clear, c.cacheCount)) }, onClick = { choose = false; askClear = true })
                    Text(
                        stringResource(R.string.cloud_hint), Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(260.dp),
                        style = MaterialTheme.typography.bodySmall, color = dim,
                    )
                }
            }
            if (vm.cloudExplorer == io.github.patrickric.scidpocket.ExplorerSource.Games) {
                var settings by remember { mutableStateOf(false) }
                IconLikeButton(vm, "⚙", stringResource(R.string.explorer_settings), size = 36) { settings = true }
                if (settings) LichessGamesDialog(vm) { settings = false }
            }
            // positions in the cache of this source (Patrick 16.11.: where is the number?)
            Text(
                if (vm.cloudExplorer != null) stringResource(R.string.tree_cache, vm.masters.cacheCount, io.github.patrickric.scidpocket.MastersExplorer.CACHE_SIZE)
                else stringResource(R.string.tree_cache, c.cacheCount, io.github.patrickric.scidpocket.CloudFeatures.CACHE_SIZE), Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
            )
        }
        val exp = vm.cloudExplorer
        if (exp != null) {
            // Lichess Masters / Games: the same lines as the tree, best games of Masters below
            if (vm.cloudExpBusy) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
            if (!vm.cloudExpBusy) ExplorerProblemText(vm, vm.cloudExpProblem)
            val t = vm.cloudExpTree ?: return@Column
            MovePreviewList(vm) { preview ->
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).then(preview)) {
                if (t.moves.isEmpty()) Text(stringResource(R.string.tree_empty), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = dim)
                TreeMoveRows(vm, t)
                ExplorerGames(vm, vm.cloudExpGames) { vm.openMastersGame(it, exp) }
            }
            }
            return@Column
        }
        if (c.status == io.github.patrickric.scidpocket.CloudStatus.Wait) LinearProgressIndicator(Modifier.fillMaxWidth()) else HorizontalDivider()
        val lichess = c.source == io.github.patrickric.scidpocket.CloudSource.Lichess
        MovePreviewList(vm) { preview ->
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).then(preview)) {
            for (l in c.lines) {
                Row(
                    Modifier.fillMaxWidth().movePreviewRow(l.san).clickable { vm.playSan(l.san) }.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        vm.showSan(l.san) + l.mark, Modifier.width(64.dp),
                        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    )
                    Text(l.score, Modifier.width(58.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.End)
                    Text(l.info, Modifier.width(if (lichess) 34.dp else 64.dp), style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1, textAlign = TextAlign.End)
                    if (lichess) {
                        Text(
                            l.pv, Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodySmall,
                            color = dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider()
            }
        }
        }
    }
}

// ---------------------------------------------------------------------------- quick buttons

@Composable
private fun CompactButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 20.sp, color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f))
    }
}

internal fun arrowLabelName(l: io.github.patrickric.scidpocket.ArrowLabel): Int = when (l) {
    io.github.patrickric.scidpocket.ArrowLabel.Difference -> R.string.arrow_label_difference
    io.github.patrickric.scidpocket.ArrowLabel.Rank -> R.string.arrow_label_rank
    io.github.patrickric.scidpocket.ArrowLabel.Absolute -> R.string.arrow_label_absolute
    io.github.patrickric.scidpocket.ArrowLabel.Off -> R.string.arrow_label_off
}

/** Symbol of a quick action; it shows the current state where there is one. */
private fun quickSymbol(vm: AppViewModel, a: io.github.patrickric.scidpocket.QuickAction): String = when (a) {
    io.github.patrickric.scidpocket.QuickAction.Arrows -> "↗"
    io.github.patrickric.scidpocket.QuickAction.ArrowLabels -> when (vm.engine.arrowLabel) {
        io.github.patrickric.scidpocket.ArrowLabel.Difference -> "Δ"
        io.github.patrickric.scidpocket.ArrowLabel.Rank -> "#"
        io.github.patrickric.scidpocket.ArrowLabel.Absolute -> "±"
        io.github.patrickric.scidpocket.ArrowLabel.Off -> "∅"
    }
    io.github.patrickric.scidpocket.QuickAction.ArrowColors -> when (vm.engine.arrowMode) { ArrowMode.Absolute -> "◑"; ArrowMode.Mono -> "●"; else -> "◐" }
    io.github.patrickric.scidpocket.QuickAction.Autoplay -> if (vm.autoplay) "⏸" else "»"
    io.github.patrickric.scidpocket.QuickAction.Flip -> "⇅"
    io.github.patrickric.scidpocket.QuickAction.Figurines -> "♞"
    io.github.patrickric.scidpocket.QuickAction.QuickMoves -> "☝"
    io.github.patrickric.scidpocket.QuickAction.Annotate -> "✎"
    io.github.patrickric.scidpocket.QuickAction.Play -> "⚔"
    io.github.patrickric.scidpocket.QuickAction.Bookmark -> if (vm.isBookmarked) "★" else "☆"
    io.github.patrickric.scidpocket.QuickAction.EngineLock -> if (vm.engine.locked) "🔒" else "🔓"
    io.github.patrickric.scidpocket.QuickAction.Threat -> "⚠"
}

/** Is the action "on" now (shown in the primary colour)? */
private fun quickOn(vm: AppViewModel, a: io.github.patrickric.scidpocket.QuickAction): Boolean = when (a) {
    io.github.patrickric.scidpocket.QuickAction.Arrows -> vm.engine.arrowMode != ArrowMode.Off
    io.github.patrickric.scidpocket.QuickAction.ArrowLabels -> vm.engine.arrowLabel != io.github.patrickric.scidpocket.ArrowLabel.Off
    io.github.patrickric.scidpocket.QuickAction.Autoplay -> vm.autoplay
    io.github.patrickric.scidpocket.QuickAction.Flip -> vm.flipped
    io.github.patrickric.scidpocket.QuickAction.Figurines -> vm.figurines
    io.github.patrickric.scidpocket.QuickAction.QuickMoves -> vm.quickMoves
    io.github.patrickric.scidpocket.QuickAction.Bookmark -> vm.isBookmarked
    io.github.patrickric.scidpocket.QuickAction.EngineLock -> vm.engine.locked
    io.github.patrickric.scidpocket.QuickAction.Threat -> vm.engine.threat
    else -> true
}

/** Name of the action with its state, for the menu and for TalkBack. */
@Composable
private fun quickText(vm: AppViewModel, a: io.github.patrickric.scidpocket.QuickAction): String {
    val on = stringResource(R.string.quick_on)
    val off = stringResource(R.string.quick_off)
    return when (a) {
        io.github.patrickric.scidpocket.QuickAction.Arrows -> stringResource(R.string.quick_arrows) + ": " + if (quickOn(vm, a)) on else off
        io.github.patrickric.scidpocket.QuickAction.ArrowLabels -> stringResource(R.string.arrow_labels) + ": " + stringResource(arrowLabelName(vm.engine.arrowLabel))
        io.github.patrickric.scidpocket.QuickAction.ArrowColors -> stringResource(when (vm.engine.arrowMode) { ArrowMode.Absolute -> R.string.arrows_absolute; ArrowMode.Mono -> R.string.arrows_mono; else -> R.string.arrows_relative })
        io.github.patrickric.scidpocket.QuickAction.Autoplay -> stringResource(if (vm.autoplay) R.string.menu_autoplay_stop else R.string.quick_autoplay)
        io.github.patrickric.scidpocket.QuickAction.Flip -> stringResource(R.string.flip_board)
        io.github.patrickric.scidpocket.QuickAction.Figurines -> stringResource(R.string.menu_figurines) + ": " + if (vm.figurines) on else off
        io.github.patrickric.scidpocket.QuickAction.QuickMoves -> stringResource(R.string.settings_quick_moves) + ": " + if (vm.quickMoves) on else off
        io.github.patrickric.scidpocket.QuickAction.Annotate -> stringResource(R.string.menu_annotate)
        io.github.patrickric.scidpocket.QuickAction.Play -> stringResource(R.string.menu_play)
        io.github.patrickric.scidpocket.QuickAction.Bookmark -> stringResource(if (vm.isBookmarked) R.string.menu_bookmark_remove else R.string.menu_bookmark)
        io.github.patrickric.scidpocket.QuickAction.EngineLock -> stringResource(R.string.engine_lock) + ": " + if (vm.engine.locked) on else off
        io.github.patrickric.scidpocket.QuickAction.Threat -> stringResource(R.string.engine_threat) + ": " + if (vm.engine.threat) on else off
    }
}

/** A button of the engine line with a fixed function: a tap runs it. */
@Composable
private fun ToggleQuick(vm: AppViewModel, action: io.github.patrickric.scidpocket.QuickAction) {
    val description = quickText(vm, action)
    Box(
        Modifier.size(36.dp).clickable { vm.runQuick(action) }.semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            quickSymbol(vm, action), fontSize = 19.sp, fontWeight = FontWeight.Bold,
            color = if (quickOn(vm, action)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
        )
    }
}

/**
 * A quick button next to the step buttons below the board: a tap runs its function, a long press
 * opens all quick settings (tap = run it, 📌 = put it on this button).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun QuickButton(vm: AppViewModel, slot: Int) {
    val action = if (slot == 1) vm.quick1 else vm.quick2
    var menu by remember { mutableStateOf(false) }
    val description = quickText(vm, action)
    Box {
        Box(
            Modifier.size(36.dp).combinedClickable(onClick = { vm.runQuick(action) }, onLongClick = { menu = true })
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                quickSymbol(vm, action), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                color = if (quickOn(vm, action)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            Text(
                stringResource(R.string.quick_title, slot), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            )
            for (a in io.github.patrickric.scidpocket.QuickAction.entries) {
                val assigned = a == action
                DropdownMenuItem(
                    leadingIcon = { Text(quickSymbol(vm, a), fontSize = 18.sp, modifier = Modifier.width(24.dp)) },
                    text = { Text(quickText(vm, a)) },
                    onClick = { menu = false; vm.runQuick(a) },
                    trailingIcon = {
                        val pin = stringResource(R.string.quick_assign, slot)
                        Box(
                            Modifier.size(40.dp).clickable { vm.setQuick(slot, a); menu = false }.semantics { contentDescription = pin },
                            contentAlignment = Alignment.Center,
                        ) { Text("📌", fontSize = 16.sp, color = Color.Unspecified, modifier = Modifier.alpha(if (assigned) 1f else 0.3f)) }
                    },
                )
            }
            Text(
                stringResource(R.string.quick_hint), Modifier.padding(horizontal = 12.dp, vertical = 6.dp).width(260.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * "997.412 Partien"; from a million on four digits and M or G, as Patrick wants it (20.11.: "1,234M"):
 * the full number of Lichess Games (692.113.648) was cut off beside ⚙ on the Moto G30.
 */
@Composable
internal fun gamesText(n: Long): String {
    if (n < 1_000_000) return stringResource(R.string.tree_games, n)
    return stringResource(R.string.tree_games_short, countText(n))
}

/** A number of games: "997.412", from a million on four digits and M or G ("1,234M", "692,1M", "1,241G"). */
@Composable
internal fun countText(n: Long): String = shortCount(n, androidx.compose.ui.platform.LocalConfiguration.current.locales[0])

internal fun shortCount(n: Long, locale: java.util.Locale): String {
    if (n < 1_000_000) return String.format(locale, "%,d", n)
    val (v, unit) = if (n < 1_000_000_000) n / 1e6 to "M" else n / 1e9 to "G"
    val digits = when { v < 10 -> 3; v < 100 -> 2; else -> 1 }      // always the first four digits, cut, not rounded
    val scale = Math.pow(10.0, digits.toDouble())
    return String.format(locale, "%.${digits}f", Math.floor(v * scale + 1e-9) / scale) + unit
}

/** Why the Lichess explorer shows nothing; a token problem opens the token dialog on a tap. */
@Composable
internal fun ExplorerProblemText(vm: AppViewModel, problem: io.github.patrickric.scidpocket.ExplorerProblem?) {
    if (problem == null) return
    var tokenDialog by remember { mutableStateOf(false) }
    val tokenProblem = problem == io.github.patrickric.scidpocket.ExplorerProblem.NeedsToken || problem == io.github.patrickric.scidpocket.ExplorerProblem.TokenRejected
    Text(
        stringResource(
            when (problem) {
                io.github.patrickric.scidpocket.ExplorerProblem.NeedsToken -> R.string.explorer_needs_token
                io.github.patrickric.scidpocket.ExplorerProblem.TokenRejected -> R.string.explorer_token_bad
                io.github.patrickric.scidpocket.ExplorerProblem.TooMany -> R.string.explorer_too_many
                else -> if (vm.cloud.online) R.string.tree_masters_offline else R.string.tree_masters_asking_off
            }
        ),
        Modifier.then(if (tokenProblem) Modifier.clickable { tokenDialog = true } else Modifier).padding(16.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = if (tokenProblem) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (tokenDialog) LichessTokenDialog(vm) { tokenDialog = false }
}

/** The moves of a tree (a Scid base or the Lichess explorer), one line each; tap = play the move. */
@Composable
internal fun TreeMoveRows(vm: AppViewModel, tree: io.github.patrickric.scidpocket.scidcore.TreeResult) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val whiteToMove = vm.position.whiteMove
    for (m in tree.moves) {
        val end = m.san == "[end]"
        // One line per move (Patrick, 15.11.): move, games, share, narrow result bar, score, Elo.
        Row(
            Modifier.fillMaxWidth().then(if (end) Modifier else Modifier.movePreviewRow(m.san)).clickable(enabled = !end) { vm.playSan(m.san) }.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (end) stringResource(R.string.tree_end) else vm.showSan(m.san),
                Modifier.width(56.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                color = if (end) dim else MaterialTheme.colorScheme.onSurface,
            )
            Text(countText(m.total), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text(
                String.format("%.1f%%", m.total * 100.0 / tree.total.coerceAtLeast(1)), Modifier.width(52.dp),
                style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1, textAlign = TextAlign.End,
            )
            // results: White wins | draws | Black wins
            ResultBar(m.whiteWins, m.draws + m.noResult, m.blackWins, Modifier.padding(start = 8.dp).width(44.dp).height(9.dp))
            // score from the point of view of the side to move, as it helps to choose a move
            val score = if (whiteToMove) m.whiteScore else 100 - m.whiteScore
            Text(
                String.format("%.0f%%", score), Modifier.width(44.dp), style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.End,
            )
            Text(
                if (m.averageElo > 0) m.averageElo.toString() else "–", Modifier.width(44.dp),
                style = MaterialTheme.typography.bodySmall, color = dim, maxLines = 1, textAlign = TextAlign.End,
            )
        }
        HorizontalDivider()
    }
}

/** Best games of the Lichess masters database; tap = the game from Lichess, at this position. */
@Composable
internal fun ExplorerGames(vm: AppViewModel, games: List<io.github.patrickric.scidpocket.MastersGame>, onOpen: (io.github.patrickric.scidpocket.MastersGame) -> Unit) {
    if (games.isEmpty()) return
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        stringResource(R.string.tree_best_games), Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 12.dp, vertical = 5.dp),
        style = MaterialTheme.typography.labelLarge, color = dim,
    )
    for (g in games) {
        Row(Modifier.fillMaxWidth().clickable { onOpen(g) }.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    g.white + (if (g.whiteElo > 0) " (${g.whiteElo})" else "") + " – " + g.black + (if (g.blackElo > 0) " (${g.blackElo})" else ""),
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (g.year > 0) Text(g.year.toString(), style = MaterialTheme.typography.labelSmall, color = dim, maxLines = 1)
            }
            Text(g.resultText, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
        }
        HorizontalDivider()
    }
}

/** Links in the headers of Lichess broadcasts: not shown in the PGN panel (Patrick 21.11.), but saved. */
private val LINK_HEADERS = setOf("BroadcastName", "BroadcastURL", "GameURL", "ChapterURL", "StudyName", "ChapterName")

internal fun explorerName(x: io.github.patrickric.scidpocket.ExplorerSource): Int =
    if (x == io.github.patrickric.scidpocket.ExplorerSource.Masters) R.string.tree_masters else R.string.tree_lichess_games

/**
 * The king of a side as it LOOKS: with light text (dark design or a dark box) the filled ♚ appears
 * white and the hollow ♔ dark, so the two glyphs are swapped there (Patrick 30.11.: in the dark graph
 * box the accuracy of White and Black looked swapped).
 */
internal fun sideKing(white: Boolean, lightText: Boolean): String = if (white != lightText) "♔" else "♚"

/** [sideKing] for text in the usual colour of the design. */
@Composable
internal fun sideKing(white: Boolean): String =
    sideKing(white, MaterialTheme.colorScheme.onSurface.luminance() > 0.5f)

/**
 * Accuracy and average centipawn loss per side, as Lichess shows them under its graph (Patrick 21.11.),
 * with the formulas of Scid vs PC / Lichess (Analysis.gameAccuracy, averageCentipawnLoss): a small box
 * at the top left of the graph.
 */
@Composable
private fun GraphStats(data: GraphData, modifier: Modifier) {
    // the formulas want the score of every position FROM THE START (the graph has those after each move):
    // the start position with 0.15 as in the graph's judgement of the first move and as Lichess
    val pawns = remember(data) { listOf<Double?>(0.15) + data.scores.map { it?.asPawns?.coerceIn(-10.0, 10.0) } }
    val (wa, ba) = remember(pawns) { Analysis.gameAccuracy(pawns, data.startWhite) }
    val (wl, bl) = remember(pawns) { Analysis.averageCentipawnLoss(pawns, data.startWhite) }
    fun pct(v: Double?) = v?.let { String.format(java.util.Locale.getDefault(), "%.0f\u00a0%%", it) } ?: "–"
    val style = MaterialTheme.typography.labelMedium.copy(color = Color(0xFFEEEEEE))
    Column(modifier.background(Color(0xC0202020), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 3.dp)) {
        Text(stringResource(R.string.graph_accuracy_label) + "  " + sideKing(true, true) + "\u00a0" + pct(wa) + "  " + sideKing(false, true) + "\u00a0" + pct(ba), style = style, maxLines = 1)
        Text(stringResource(R.string.graph_acpl) + "  " + sideKing(true, true) + "\u00a0" + (wl?.toString() ?: "–") + "  " + sideKing(false, true) + "\u00a0" + (bl?.toString() ?: "–"), style = style, maxLines = 1)
    }
}
