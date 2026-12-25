package io.github.patrickric.scidpocket.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.patrickric.scidpocket.AppViewModel

/**
 * Arrow preview of a move list (tree, book, cloud), the hover arrow of Scid vs Qt on a touch screen
 * (Patrick 25.12.): a short tap still plays the move; holding a line shows its move as an arrow on the
 * board; sliding the held finger over other lines moves the arrow along (a short tick at each change);
 * lifting the finger hides the arrow and plays nothing. While held, the list does not scroll.
 */
internal class MovePreviewRows {
    val rows = HashMap<String, LayoutCoordinates>()
    var container: LayoutCoordinates? = null

    /** The SAN of the line under [pos] (coordinates of the container), or null. */
    fun sanAt(pos: Offset): String? {
        val c = container?.takeIf { it.isAttached } ?: return null
        for ((san, r) in rows) {
            if (!r.isAttached) continue
            val top = c.localPositionOf(r, Offset.Zero).y
            if (pos.y >= top && pos.y < top + r.size.height) return san
        }
        return null
    }
}

internal val LocalMovePreviewRows = compositionLocalOf<MovePreviewRows?> { null }

/**
 * The list that holds the move lines: put it on the scrolled Column (after verticalScroll) and give the
 * lines [movePreviewRow]. Without the setting ("Arrow while holding") nothing changes.
 */
@Composable
internal fun MovePreviewList(vm: AppViewModel, content: @Composable (Modifier) -> Unit) {
    val rows = remember { MovePreviewRows() }
    val haptic = LocalHapticFeedback.current
    val on by rememberUpdatedState(vm.holdArrow)
    val modifier = Modifier
        .onGloballyPositioned { rows.container = it }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!on) return@awaitEachGesture
                // scrolling (or a tap) before the long press time cancels the preview
                val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                var san = rows.sanAt(held.position)
                if (san == null) return@awaitEachGesture
                vm.showMovePreview(san)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                held.consume()
                try {
                    while (true) {
                        // Initial pass: before the line's click (no move played) and before the scrolling parents
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        event.changes.forEach { it.consume() }
                        if (!change.pressed) break
                        val now = rows.sanAt(change.position)
                        if (now != null && now != san) {
                            san = now
                            vm.showMovePreview(now)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                } finally {
                    vm.showMovePreview(null)
                }
            }
        }
    CompositionLocalProvider(LocalMovePreviewRows provides rows) { content(modifier) }
}

/** Marks a line of a [MovePreviewList] as the move [san]. */
@Composable
internal fun Modifier.movePreviewRow(san: String): Modifier {
    val rows = LocalMovePreviewRows.current ?: return this
    return this.onGloballyPositioned { rows.rows[san] = it }
}
