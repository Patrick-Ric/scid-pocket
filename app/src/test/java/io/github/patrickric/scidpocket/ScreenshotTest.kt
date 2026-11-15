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
        captureRoboImage(File(shots, "$name.png").path) { AppRoot(vm) {} }
    }

    @Test fun boardWithGame() {
        val vm = AppViewModel(app)
        val pgn = File(root, "chess/src/test/resources/lichess50.pgn").readText().substringAfter("[Event \"IM Round 6").let { "[Event \"IM Round 6$it" }
        vm.loadPgnText(pgn)
        repeat(23) { vm.goForward() }
        shot("board-game", vm)
    }

    @Test fun boardEmpty() {
        shot("board-empty", AppViewModel(app))
    }
}
