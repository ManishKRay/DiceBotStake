package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Generates crisp, unmistakable PCM tones via AudioTrack so Green (win) and Grey (loss)
 * sound completely different with zero lag during fast AutoBet rolls.
 */
object SoundEffectsPlayer {

    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Bright ascending two-note chime (E5 -> B5) for Green / Win
    private val winPcm: ShortArray by lazy {
        val part1 = synthTone(freqHz = 659.25, durationMs = 75, wave = Wave.SINE, gain = 0.55)
        val part2 = synthTone(freqHz = 987.77, durationMs = 125, wave = Wave.SINE, gain = 0.65, harmonic = 0.22)
        part1 + part2
    }

    // Low muted descending thud (B3 -> E3) for Grey / Loss
    private val lossPcm: ShortArray by lazy {
        val part1 = synthTone(freqHz = 233.08, durationMs = 75, wave = Wave.TRIANGLE, gain = 0.50)
        val part2 = synthTone(freqHz = 155.56, durationMs = 110, wave = Wave.TRIANGLE, gain = 0.48)
        part1 + part2
    }

    // Urgent triple-pulse alert chime for Grey Loss Streak threshold (default 5 losses)
    private val streakAlertPcm: ShortArray by lazy {
        val gap = ShortArray((SAMPLE_RATE * 55) / 1000)
        val p1 = synthTone(freqHz = 880.0, durationMs = 95, wave = Wave.SINE, gain = 0.78, harmonic = 0.28)
        val p2 = synthTone(freqHz = 1174.66, durationMs = 95, wave = Wave.SINE, gain = 0.82, harmonic = 0.28)
        val p3 = synthTone(freqHz = 880.0, durationMs = 160, wave = Wave.SINE, gain = 0.85, harmonic = 0.30)
        p1 + gap + p2 + gap + p3
    }

    private enum class Wave { SINE, TRIANGLE }

    private fun synthTone(
        freqHz: Double,
        durationMs: Int,
        wave: Wave,
        gain: Double,
        harmonic: Double = 0.0
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val attack = (count * 0.08).toInt().coerceAtLeast(1)
        val release = (count * 0.35).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val phase = 2.0 * PI * freqHz * t
            val baseSample = when (wave) {
                Wave.SINE -> {
                    val s = sin(phase)
                    if (harmonic > 0.0) (s + harmonic * sin(phase * 2.0)) / (1.0 + harmonic) else s
                }
                Wave.TRIANGLE -> {
                    val p = (t * freqHz) % 1.0
                    4.0 * kotlin.math.abs(p - 0.5) - 1.0
                }
            }
            val env = when {
                i < attack -> i.toDouble() / attack.toDouble()
                i > count - release -> (count - i).toDouble() / release.toDouble()
                else -> 1.0
            }.coerceIn(0.0, 1.0)
            val sample = (baseSample * env * gain * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }

    private fun playPcm(pcm: ShortArray, volume: Float, usage: Int) {
        val vol = volume.coerceIn(0f, 1f)
        if (vol <= 0.01f) return
        scope.launch {
            runCatching {
                val bytes = pcm.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.setVolume(vol)
                track.write(pcm, 0, pcm.size)
                track.play()
                val sleepMs = (pcm.size * 1000L / SAMPLE_RATE) + 60L
                Thread.sleep(sleepMs)
                track.stop()
                track.release()
            }
        }
    }

    fun playRollResult(isWin: Boolean, volume: Float) {
        playPcm(
            pcm = if (isWin) winPcm else lossPcm,
            volume = volume,
            usage = AudioAttributes.USAGE_GAME
        )
    }

    fun playStreakAlert(volume: Float = 0.90f) {
        playPcm(
            pcm = streakAlertPcm,
            volume = volume.coerceAtLeast(0.75f),
            usage = AudioAttributes.USAGE_NOTIFICATION_EVENT
        )
    }
}
