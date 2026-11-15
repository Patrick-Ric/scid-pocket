package io.github.patrickric.scidpocket

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws the screens of the app on the PC and writes them as pictures to app/build/shots/.
 * Not a pass/fail test of the look: the pictures are for looking at. It fails if a screen crashes.
 * Size of the Moto G30: 720 x 1600, density 280 dpi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-280dpi")
class ScreenshotTest {
    private val root = File(System.getProperty("scidpocket.root") ?: "..")
    private val shots = File(root, "app/build/shots").apply { mkdirs() }
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private fun settle() = Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    private fun shot(name: String, vm: AppViewModel) {
        settle()
        captureRoboImage(File(shots, "$name.png").path) { AppRoot(vm, {}) }
    }

    /** Lets engine results (posted from other threads) arrive for [ms] milliseconds. */
    private fun waitFor(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { Thread.sleep(50); settle() }
    }

    private fun lichessGame(vm: AppViewModel) {
        val pgn = File(root, "chess/src/test/resources/lichess50.pgn").readText().substringAfter("[Event \"IM Round 6").let { "[Event \"IM Round 6$it" }
        vm.loadPgnText(pgn)
    }

    @Test fun boardWithGame() {
        val vm = AppViewModel(app)
        lichessGame(vm)
        vm.showPanel(Panel.Moves)
        repeat(23) { vm.goForward() }
        shot("board-game", vm)
    }

    @Test fun boardEmpty() {
        val vm = AppViewModel(app)
        vm.showPanel(Panel.Moves)
        shot("board-empty", vm)
    }

    @Test fun enginePanel() {
        val vm = AppViewModel(app)
        lichessGame(vm)
        vm.showPanel(Panel.Engine)
        repeat(30) { vm.goForward() }
        vm.engine.toggleAnalysis()
        waitFor(2500)
        shot("engine", vm)
        vm.engine.changeArrowMode(ArrowMode.Absolute)
        waitFor(1500)
        shot("engine-absolute", vm)
        vm.engine.changeArrowMode(ArrowMode.Relative)
        vm.engine.shutdown()
    }

    @Test fun graphAndPgnPanel() {
        val vm = AppViewModel(app)
        lichessGame(vm)
        repeat(40) { vm.goForward() }
        vm.showPanel(Panel.Graph)
        shot("graph", vm)
        vm.showPanel(Panel.Pgn)
        shot("pgn", vm)
    }

    @Test fun annotateShortGame() {
        val vm = AppViewModel(app)
        vm.loadPgnText("1. e4 e5 2. Nf3 Nc6 3. Bc4 Nf6 4. Ng5 d5 5. exd5 Nxd5 6. Nxf7 Kxf7 7. Qf3+ Ke8 8. Bxd5 Qe7 9. Bxc6+ bxc6 10. Qxc6+ Kd8 11. Qxa8 *")
        vm.showPanel(Panel.Graph)
        vm.engine.annotate(150)
        waitFor(6000)
        org.junit.Assert.assertFalse("annotation must be finished", vm.engine.annotating)
        vm.goToMoveNumber(8)
        shot("annotated-graph", vm)
        vm.showPanel(Panel.Moves)
        shot("annotated-moves", vm)
        println("ANNOTATED PGN:\n" + vm.currentPgn())
        vm.engine.shutdown()
    }

    @Test fun gamesPanelAndDatabase() {
        val vm = AppViewModel(app)
        val base = File(shots, "shotbase")
        for (e in listOf(".si4", ".sg4", ".sn4")) File(base.path + e).delete()
        io.github.patrickric.scidpocket.scidcore.ScidDatabase.create(base.path)
        io.github.patrickric.scidpocket.scidcore.ScidDatabase.open(base.path, readOnly = false).use { it.importPgn(File(root, "chess/src/test/resources/annotated30.pgn").path) }
        vm.openDatabase(File(base.path + ".si4"), 3)
        waitFor(1500)
        vm.showPanel(Panel.Games)
        waitFor(500)
        shot("games-panel", vm)
        vm.showPanel(Panel.Moves)
        shot("variations", vm)
        vm.tab = Tab.Database
        waitFor(300)
        shot("database", vm)
    }

    @Test fun treePanel() {
        val bases = File("/home/pg/Downloads/Schach/scid SI4/Bundesliga_all.si4")
        org.junit.Assume.assumeTrue(bases.exists())
        val vm = AppViewModel(app)
        vm.showPanel(Panel.Tree)
        vm.openDatabase(bases)
        waitFor(1500)
        vm.tab = Tab.Board
        for (m in listOf("e4", "c5", "Nf3", "d6")) { vm.playSan(m); waitFor(600) }
        org.junit.Assert.assertNotNull(vm.tree)
        shot("tree", vm)
    }

    @Test fun settingsScreen() {
        val vm = AppViewModel(app)
        vm.tab = Tab.Settings
        shot("settings", vm)
    }

    @Test fun playAgainstEngine() {
        val vm = AppViewModel(app)
        vm.showPanel(Panel.Engine)
        vm.engine.startPlay(PlayState(userWhite = false, baseMs = 0, incMs = 0, moveTimeMs = 500, elo = 1500))
        waitFor(3000)
        org.junit.Assert.assertEquals("the engine has made its first move", 1, vm.game.mainLine().size)
        shot("play", vm)
        vm.engine.shutdown()
    }

    @Test fun playWithClockAsBlack() {
        val vm = AppViewModel(app)
        vm.showPanel(Panel.Graph)
        vm.engine.startPlay(PlayState(userWhite = false, baseMs = 300_000, incMs = 3000, moveTimeMs = 0, elo = 1600))
        waitFor(9000)          // the app gives the limited engine 300 s / 60 + 3 s / 2 = 6.5 s
        org.junit.Assert.assertEquals("the engine has made its first move", 1, vm.game.mainLine().size)
        vm.engine.shutdown()
    }
}
