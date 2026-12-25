package io.github.patrickric.scidpocket

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Like [ScreenshotTest], but the screen stays composed while the state changes, as on the phone.
 * Finds mistakes where a screen keeps showing old data (ScreenshotTest composes every picture anew).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-280dpi")
class LiveUiTest {
    @get:Rule val compose = createComposeRule()
    private val root = File(System.getProperty("scidpocket.root") ?: "..")
    private val shots = File(root, "app/build/shots").apply { mkdirs() }
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val vms = ArrayList<AppViewModel>()

    @After fun stopEngines() {
        for (vm in vms) { vm.engine.stopPlay(); vm.engine.cancelAnnotate(); vm.engine.shutdown() }
    }

    /** Lets the main looper (engine results, coroutines) run until [done], at most [ms]. */
    private fun waitUntil(ms: Long = 60_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!done()) {
            org.junit.Assert.assertTrue("timeout", System.currentTimeMillis() < end)
            Thread.sleep(50)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
        }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(File(shots, "$name.png").path)
    }

    /** The board editor must show every change while it stays on the screen. */
    @Test fun setupFollowsChanges() {
        val vm = AppViewModel(app).also { vms.add(it) }
        compose.setContent { AppRoot(vm, {}) }
        compose.runOnIdle { vm.openSetup(); vm.setupClear() }
        shot("live-setup-1")
        compose.runOnIdle {
            vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.WKING); vm.setupTap(4)
            vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.BKING); vm.setupTap(60)
        }
        compose.waitForIdle()
        compose.onNodeWithText("4k3/8/8/8/8/8/8/4K3 w\u00a0-\u00a0-\u00a00\u00a01").assertExists()
        shot("live-setup-2")
        // the chosen tool is framed: after choosing the black queen, it is the one marked (was: stayed at the old one)
        compose.runOnIdle { vm.setupChoose(SetupTool.Put, org.petero.droidfish.gamelogic.Piece.BQUEEN) }
        compose.waitForIdle()
        shot("live-setup-3")
        compose.onNode(androidx.compose.ui.test.hasContentDescription("♚ Queen").and(androidx.compose.ui.test.isSelected())).assertExists()
    }

    /** Patrick 17.11.: pieces can be dragged from the rows of pieces onto the board, also with the hand chosen. */
    @Test fun setupDragFromRow() {
        val vm = AppViewModel(app).also { vms.add(it) }
        compose.setContent { AppRoot(vm, {}) }
        compose.runOnIdle { vm.openSetup(); vm.setupClear(); vm.setupChoose(SetupTool.Hand, -1) }
        compose.waitForIdle()
        val cell = compose.onNode(androidx.compose.ui.test.hasContentDescription("♚ Queen")).fetchSemanticsNode().boundsInRoot
        val board = compose.onNode(androidx.compose.ui.test.hasContentDescription(app.getString(R.string.board_description))).fetchSemanticsNode().boundsInRoot
        val sq = board.width / 8f
        val target = androidx.compose.ui.geometry.Offset(board.left + 3.5f * sq, board.top + 4.5f * sq)     // d4
        compose.onRoot().performTouchInput {
            down(cell.center)
            for (k in 1..20) { moveTo(cell.center + (target - cell.center) * (k / 20f)); advanceEventTime(16) }
        }
        shot("live-setup-drag")
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(org.petero.droidfish.gamelogic.Piece.BQUEEN, vm.setup!!.position.getPiece(org.petero.droidfish.gamelogic.TextIO.getSquare("d4")))
        // with the hand a tap on the board does nothing
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(board.left + 0.5f * sq, board.top + 7.5f * sq)) }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(org.petero.droidfish.gamelogic.Piece.EMPTY, vm.setup!!.position.getPiece(0))
    }

    /** Patrick 16.11.: in the second analysis run the graph of the first one did not change. */
    @Test fun graphFollowsSecondAnalysis() {
        val vm = AppViewModel(app).also { vms.add(it) }
        compose.setContent { AppRoot(vm, {}) }
        compose.runOnIdle {
            vm.loadPgnText("1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6 4. Ng5 d5 5. exd5 Nxd5 6. Nxf7 Kxf7 7. Qf3+ Ke8 8. Bxd5 Qe7 9. Bxc6+ bxc6 10. Qxc6+ Kd8 11. Qxa8 *")
            vm.showPanel(Panel.Graph)
            vm.engine.annotate(300)
        }
        waitUntil() { !vm.engine.annotating }
        shot("live-annotate-1")
        val first = vm.game.mainLine().map { it.commentAfter }
        compose.runOnIdle { vm.engine.annotate(150, forward = true, watch = true) }
        // in the middle of the run: the graph shows the part analysed so far
        waitUntil() { (vm.engine.annotateScores?.size ?: 0) >= 8 }
        shot("live-annotate-2-running")
        waitUntil() { !vm.engine.annotating }
        shot("live-annotate-2")
        org.junit.Assert.assertNotEquals(first, vm.game.mainLine().map { it.commentAfter })
    }

    /** 25.12.: hundreds of variations made the move list stand still; the moves are no links any more, taps must still work. */
    @Test fun tapsInMoveListWithManyVariations() {
        val vm = AppViewModel(app).also { vms.add(it) }
        compose.setContent { AppRoot(vm, {}) }
        compose.runOnIdle {
            vm.loadPgnText("1. e4 " + "(1. d4 d5) ".repeat(256) + "e5 2. Nf3 *")
            vm.showPanel(Panel.Moves)
        }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(257, vm.game.root.children.size)
        fun list() = compose.onNode(androidx.compose.ui.test.hasText("1.d4", substring = true).and(androidx.compose.ui.test.hasScrollAction()))
        /** Taps on the first letter of the [nth] place where [text] stands. */
        fun tap(text: String, nth: Int = 0) {
            val results = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            val node = list().fetchSemanticsNode()
            node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(results)
            val shown = results[0].layoutInput.text.text
            var at = -1
            repeat(nth + 1) { at = shown.indexOf(text, at + 1) }
            org.junit.Assert.assertTrue(text, at >= 0)
            val pad = node.layoutInfo.density.density
            val c = results[0].getBoundingBox(at).center
            list().performTouchInput { click(androidx.compose.ui.geometry.Offset(c.x + 12 * pad, c.y + 4 * pad)) }
            compose.waitForIdle()
        }
        tap("1.e4")
        org.junit.Assert.assertSame(vm.game.root.children[0], vm.node)
        tap("d5", 2)
        org.junit.Assert.assertSame(vm.game.root.children[3].children[0], vm.node)
        // the bracket folds and unfolds
        tap("(", 1)
        org.junit.Assert.assertEquals(setOf(vm.game.root.children[2]), vm.collapsed)
        tap("(…)")
        org.junit.Assert.assertTrue(vm.collapsed.isEmpty())
        shot("live-many-variations")
        // the PGN window: same taps
        compose.runOnIdle { vm.showPanel(Panel.Pgn) }
        compose.waitForIdle()
        shot("live-many-variations-pgn")
    }
}
