package de.jeanlucmakiola.clockula.ring

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import de.jeanlucmakiola.clockula.domain.ring.VibrationPattern

/**
 * The waveform, looped, with `USAGE_ALARM` attributes so Do Not Disturb treats
 * it the way it treats the sound. Shared by the alarm's ring and the timer's. `minSdk` is 29, so `VibratorManager` (API 31+)
 * is guarded and the older accessor stands in below it.
 */
class RingVibrator(private val context: Context) {

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    fun start() {
        val device = vibrator?.takeIf { it.hasVibrator() } ?: return
        val effect = VibrationEffect.createWaveform(
            VibrationPattern.TIMINGS,
            VibrationPattern.AMPLITUDES,
            VibrationPattern.REPEAT_INDEX,
        )
        runCatching {
            @Suppress("DEPRECATION")
            device.vibrate(effect, attributes)
        }
    }

    fun stop() {
        runCatching { vibrator?.cancel() }
    }
}
