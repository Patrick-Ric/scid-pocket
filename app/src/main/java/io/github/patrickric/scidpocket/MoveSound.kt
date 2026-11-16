package io.github.patrickric.scidpocket

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * A short wooden click for a move and a stronger one for a capture (Patrick 16.11.: sound as in
 * DroidFish). The sounds are made here (decaying tones with a little noise), so no sound files with
 * their own licences are needed. Played at the media volume (usage "game").
 */
class MoveSound {
    private val rate = 44100
    private val move = make(freq = 820.0, ms = 45, gain = 0.55, noise = 0.25)
    private val capture = make(freq = 520.0, ms = 70, gain = 0.85, noise = 0.35, second = 260.0)
    private var trackMove: AudioTrack? = null
    private var trackCapture: AudioTrack? = null

    private fun make(freq: Double, ms: Int, gain: Double, noise: Double, second: Double = 0.0): ShortArray {
        val n = rate * ms / 1000
        val rnd = java.util.Random(7)
        return ShortArray(n) { i ->
            val t = i.toDouble() / rate
            val env = exp(-t * 90.0) * (if (i < 40) i / 40.0 else 1.0)
            var v = sin(2 * PI * freq * t) + noise * (rnd.nextDouble() * 2 - 1) * exp(-t * 400.0)
            if (second > 0) v += 0.6 * sin(2 * PI * second * t)
            (v * env * gain * 0.6 * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun track(data: ShortArray): AudioTrack? = try {
        AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(data.size * 2)
            .build().also { it.write(data, 0, data.size) }
    } catch (e: Exception) {
        Log.w("MoveSound", "track", e)
        null
    }

    fun play(isCapture: Boolean) {
        try {
            val t = if (isCapture) (trackCapture ?: track(capture).also { trackCapture = it }) else (trackMove ?: track(move).also { trackMove = it })
            t ?: return
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.play()
        } catch (e: Exception) {
            Log.w("MoveSound", "play", e)
        }
    }

    fun release() {
        trackMove?.release(); trackCapture?.release()
        trackMove = null; trackCapture = null
    }
}
