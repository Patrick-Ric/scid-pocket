package io.github.patrickric.scidpocket

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The move sounds of Scid vs Qt (res/raw, copied from scid-qt6/resources/sounds) are read as 16-bit stereo PCM. */
class MoveSoundTest {
    @Test fun readsScidVsQtSounds() {
        for ((name, minMs) in listOf("qt_move" to 100, "qt_capture" to 150)) {
            val p = MoveSound.readWav(File("src/main/res/raw/$name.wav").readBytes())
            assertEquals(44100, p.rate)
            assertEquals(2, p.channels)
            val ms = p.data.size / p.channels * 1000 / p.rate
            assertTrue("$name: $ms ms", ms in minMs..1000)
            assertTrue("$name is silent", p.data.any { kotlin.math.abs(it.toInt()) > 1000 })
        }
    }
}
