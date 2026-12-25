package io.github.patrickric.scidpocket

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Which move sounds are played: those of Scid vs Qt (default since 25.12.) or the earlier own clicks. */
enum class SoundStyle { ScidVsQt, Click }

/**
 * Sound of a move and a stronger one for a capture, played at the media volume (usage "game").
 * [SoundStyle.ScidVsQt]: the "tick-tock" of Scid vs Qt (scid-qt6/resources/sounds move.wav and
 * capture.wav, own synthesis of December 2026 by tools/gen_sounds/gen_move_sounds.py there, GPL;
 * Patrick 25.12.: "I think it is better"). [SoundStyle.Click]: the short wooden click made here
 * (Patrick 16.11.: sound as in DroidFish), kept to compare.
 */
class MoveSound(private val context: Context) {
    private var tracks = HashMap<Pair<SoundStyle, Boolean>, AudioTrack?>()

    private fun click(capture: Boolean): Pcm =
        if (capture) Pcm(make(freq = 520.0, ms = 70, gain = 0.85, noise = 0.35, second = 260.0), RATE, 1)
        else Pcm(make(freq = 820.0, ms = 45, gain = 0.55, noise = 0.25), RATE, 1)

    private fun make(freq: Double, ms: Int, gain: Double, noise: Double, second: Double = 0.0): ShortArray {
        val n = RATE * ms / 1000
        val rnd = java.util.Random(7)
        return ShortArray(n) { i ->
            val t = i.toDouble() / RATE
            val env = exp(-t * 90.0) * (if (i < 40) i / 40.0 else 1.0)
            var v = sin(2 * PI * freq * t) + noise * (rnd.nextDouble() * 2 - 1) * exp(-t * 400.0)
            if (second > 0) v += 0.6 * sin(2 * PI * second * t)
            (v * env * gain * 0.6 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun pcm(style: SoundStyle, capture: Boolean): Pcm? = when (style) {
        SoundStyle.Click -> click(capture)
        SoundStyle.ScidVsQt -> try {
            context.resources.openRawResource(if (capture) R.raw.qt_capture else R.raw.qt_move).use { readWav(it.readBytes()) }
        } catch (e: Exception) {
            Log.w("MoveSound", "wav", e)
            null
        }
    }

    private fun track(p: Pcm): AudioTrack? = try {
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(p.rate)
                    .setChannelMask(if (p.channels == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(p.data.size * 2)
            .build().also { it.write(p.data, 0, p.data.size) }
    } catch (e: Exception) {
        Log.w("MoveSound", "track", e)
        null
    }

    fun play(capture: Boolean, style: SoundStyle) {
        try {
            val key = style to capture
            val t = tracks.getOrPut(key) { pcm(style, capture)?.let(::track) } ?: return
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        } catch (e: Exception) {
            Log.w("MoveSound", "play", e)
        }
    }

    fun release() {
        tracks.values.forEach { it?.release() }
        tracks.clear()
    }

    /** 16-bit samples, interleaved when [channels] = 2. */
    class Pcm(val data: ShortArray, val rate: Int, val channels: Int)

    companion object {
        private const val RATE = 44100

        /** Reads a PCM WAV file (16 bit, mono or stereo): the "fmt " and "data" chunks. */
        internal fun readWav(bytes: ByteArray): Pcm {
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            require(bytes.size >= 12 && String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WAVE") { "no WAV file" }
            var pos = 12
            var rate = 0
            var channels = 0
            var bits = 0
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4)
                val size = b.getInt(pos + 4)
                val body = pos + 8
                when (id) {
                    "fmt " -> {
                        require(b.getShort(body).toInt() == 1) { "WAV is not PCM" }
                        channels = b.getShort(body + 2).toInt()
                        rate = b.getInt(body + 4)
                        bits = b.getShort(body + 14).toInt()
                    }
                    "data" -> {
                        require(bits == 16 && channels in 1..2) { "WAV: $bits bit, $channels channels" }
                        val n = minOf(size, bytes.size - body) / 2
                        val data = ShortArray(n) { b.getShort(body + it * 2) }
                        return Pcm(data, rate, channels)
                    }
                }
                pos = body + size + (size and 1)
            }
            throw IllegalArgumentException("WAV without data")
        }
    }
}
