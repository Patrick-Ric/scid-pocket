package io.github.patrickric.scidpocket

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.patrickric.scidpocket.scidcore.ScidDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files

/**
 * Code review 25.12.2026, F1: a move made while the game is being saved. The save wrote the game in the
 * background from the live tree and then marked it as saved: the move was neither stored nor asked
 * about when leaving the game.
 */
// the same sandbox as ScreenshotTest: the Scid library can be loaded only once per test process
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SaveWhileEditingTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    private fun waitUntil(ms: Long = 20_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!done() && System.currentTimeMillis() < end) {
            Thread.sleep(50)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50))
        }
    }

    @Test fun moveDuringSaveStaysUnsaved() {
        val base = File(Files.createTempDirectory("save").toFile(), "base")
        ScidDatabase.create(base.path)
        val si4 = File(base.path + ".si4")
        app.getSharedPreferences("scidpocket", Context.MODE_PRIVATE).edit().putStringSet("writable", setOf(si4.path)).commit()
        val vm = AppViewModel(app)
        try {
            vm.openDatabase(si4)
            waitUntil { vm.dbPath != null && !vm.busy }
            vm.onSquareTapped(11); vm.onSquareTapped(27)    // 1. d4
            vm.onSquareTapped(52); vm.onSquareTapped(36)    // 1... e5
            assertTrue(vm.modified)
            // first save: makes the base writable and stores the game
            vm.save(asNew = true)
            waitUntil { vm.dbWritable && !vm.busy && !vm.modified }
            assertEquals(1, vm.gameCount)

            vm.onSquareTapped(27); vm.onSquareTapped(36)    // 2. dxe5
            assertTrue("the second move was not played", vm.modified)
            vm.save(asNew = false)
            // while the database writes, the user plays on (same main-thread turn: before the save can end)
            vm.onSquareTapped(62); vm.onSquareTapped(45)    // 2... Nf6
            waitUntil { !vm.busy }
            assertTrue("a move made while saving must stay unsaved", vm.modified)
        } finally {
            vm.engine.shutdown()
        }
    }

    /** F7: games saved into a base that comes with the app survive opening it again from the list "bundled". */
    @Test fun gameSavedIntoBundledBaseStays() {
        val vm = AppViewModel(app)
        try {
            val name = vm.bundledBases.firstOrNull() ?: error("no bundled base in the test assets")
            vm.openBundledBase(name)
            waitUntil { vm.dbPath != null && !vm.busy }
            val before = vm.gameCount
            assertTrue(before > 0)
            vm.newGame()
            vm.onSquareTapped(12); vm.onSquareTapped(28)    // 1. e4
            vm.save(asNew = true)
            // first write: the app asks whether the base may be changed
            (vm.dialog as Dialog.MakeWritable).action()
            vm.dialog = null
            waitUntil { vm.dbWritable && !vm.busy && vm.gameCount == before + 1 }
            assertEquals(before + 1, vm.gameCount)
            vm.makeReadOnly()
            waitUntil { !vm.dbWritable && !vm.busy }
            vm.openBundledBase(name)
            waitUntil(5_000) { false }
            assertEquals("the saved game must still be there", before + 1, vm.gameCount)
        } finally {
            vm.engine.shutdown()
        }
    }
}
