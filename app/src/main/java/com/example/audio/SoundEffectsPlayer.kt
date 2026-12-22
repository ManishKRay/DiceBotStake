package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.model.LossSoundOption
import com.example.model.StreakSoundOption
import com.example.model.WinSoundOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Synthesizes distinct PCM tones via AudioTrack for selectable Green (win), Grey (loss),
 * and Streak alert sounds, plus repeating streak vibration alerts (e.g., on 5, 6, 7...).
 */
object SoundEffectsPlayer {

    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private enum class Wave { SINE, TRIANGLE, SQUARE }

    // ---- Win (Green) sound options ----
    private val winChimePcm: ShortArray by lazy {
        synthTone(659.25, 70, Wave.SINE, 0.55) +
            synthTone(987.77, 120, Wave.SINE, 0.65, harmonic = 0.22)
    }
    private val winBellPcm: ShortArray by lazy {
        synthTone(1046.50, 175, Wave.SINE, 0.62, harmonic = 0.40)
    }
    private val winCoinPcm: ShortArray by lazy {
        synthTone(987.77, 55, Wave.SINE, 0.58) +
            synthTone(1318.51, 130, Wave.SINE, 0.65, harmonic = 0.15)
    }

    // ---- Loss (Grey) sound options ----
    private val lossThudPcm: ShortArray by lazy {
        synthTone(233.08, 70, Wave.TRIANGLE, 0.52) +
            synthTone(155.56, 110, Wave.TRIANGLE, 0.50)
    }
    private val lossDropPcm: ShortArray by lazy {
        synthSweep(360.0, 120.0, 170, Wave.SINE, 0.55)
    }
    private val lossBuzzPcm: ShortArray by lazy {
        synthTone(146.83, 140, Wave.SQUARE, 0.26)
    }

    // ---- Grey Streak Alert sound options ----
    private val streakAlarmPcm: ShortArray by lazy {
        val gap = ShortArray((SAMPLE_RATE * 55) / 1000)
        synthTone(880.0, 90, Wave.SINE, 0.80, harmonic = 0.28) + gap +
            synthTone(1174.66, 90, Wave.SINE, 0.84, harmonic = 0.28) + gap +
            synthTone(880.0, 150, Wave.SINE, 0.86, harmonic = 0.30)
    }
    private val streakSirenPcm: ShortArray by lazy {
        synthSweep(620.0, 1280.0, 160, Wave.TRIANGLE, 0.72) +
            synthSweep(1280.0, 620.0, 170, Wave.TRIANGLE, 0.72)
    }
    private val streakBeepPcm: ShortArray by lazy {
        val gap = ShortArray((SAMPLE_RATE * 50) / 1000)
        val b = synthTone(1000.0, 80, Wave.SINE, 0.82)
        b + gap + b
    }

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
                    4.0 * abs(p - 0.5) - 1.0
                }
                Wave.SQUARE -> if (sin(phase) >= 0.0) 1.0 else -1.0
            }
            val env = when {
                i < attack -> i.toDouble() / attack.toDouble()
                i > count - release -> (count - i).toDouble() / release.toDouble()
                else -> 1.0
            }.coerceIn(0.0, 1.0)
            out[i] = (baseSample * env * gain * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun synthSweep(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        wave: Wave,
        gain: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val attack = (count * 0.08).toInt().coerceAtLeast(1)
        val release = (count * 0.25).toInt().coerceAtLeast(1)
        var phase = 0.0
        for (i in 0 until count) {
            val frac = i.toDouble() / count.coerceAtLeast(1)
            val freq = startHz + (endHz - startHz) * frac
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val baseSample = when (wave) {
                Wave.SINE -> sin(phase)
                Wave.TRIANGLE -> 2.0 / PI * kotlin.math.asin(sin(phase))
                Wave.SQUARE -> if (sin(phase) >= 0.0) 1.0 else -1.0
            }
            val env = when {
                i < attack -> i.toDouble() / attack.toDouble()
                i > count - release -> (count - i).toDouble() / release.toDouble()
                else -> 1.0
            }.coerceIn(0.0, 1.0)
            out[i] = (baseSample * env * gain * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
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

    fun playWin(option: WinSoundOption, volume: Float) {
        val pcm = when (option) {
            WinSoundOption.CHIME -> winChimePcm
            WinSoundOption.BELL -> winBellPcm
            WinSoundOption.COIN -> winCoinPcm
            WinSoundOption.NONE -> return
        }
        playPcm(pcm, volume, AudioAttributes.USAGE_GAME)
    }

    fun playLoss(option: LossSoundOption, volume: Float) {
        val pcm = when (option) {
            LossSoundOption.THUD -> lossThudPcm
            LossSoundOption.DROP -> lossDropPcm
            LossSoundOption.BUZZ -> lossBuzzPcm
            LossSoundOption.NONE -> return
        }
        playPcm(pcm, volume, AudioAttributes.USAGE_GAME)
    }

    fun playStreakAlert(option: StreakSoundOption, volume: Float = 0.90f) {
        val pcm = when (option) {
            StreakSoundOption.ALARM -> streakAlarmPcm
            StreakSoundOption.SIREN -> streakSirenPcm
            StreakSoundOption.BEEP -> streakBeepPcm
            StreakSoundOption.NONE -> return
        }
        playPcm(pcm, volume.coerceAtLeast(0.75f), AudioAttributes.USAGE_NOTIFICATION_EVENT)
    }

    fun playRollResult(isWin: Boolean, volume: Float) {
        if (isWin) playWin(WinSoundOption.CHIME, volume) else playLoss(LossSoundOption.THUD, volume)
    }

    fun triggerStreakVibration(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(200L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(200L)
            }
        }
    }
}
