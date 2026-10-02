package de.jeanlucmakiola.clockula.domain.ring

import de.jeanlucmakiola.clockula.domain.MediaSources
import de.jeanlucmakiola.clockula.domain.Ringtones

enum class RingtoneSourceKind {
    /** The ringing thing's own URI — an alarm's or a timer's. */
    ALARM_OWN,

    /** The ringing thing's own choice, played by another app (`MediaSources`). */
    MEDIA_APP,
    DEVICE_DEFAULT,
    BUILT_IN_DEFAULT,
}

object AudioSourcePolicy {
    /**
     * The audio sources to try, in order. **Empty** for the silent sentinel —
     * which is what turns forced vibration on, so the ring still does something.
     */
    fun sourcesFor(ringtoneUri: String?): List<RingtoneSourceKind> = when {
        Ringtones.isSilent(ringtoneUri) -> emptyList()
        Ringtones.normalise(ringtoneUri) == null -> listOf(
            RingtoneSourceKind.DEVICE_DEFAULT,
            RingtoneSourceKind.BUILT_IN_DEFAULT,
        )
        // Another app plays it, so it can fail in ways a file cannot — not
        // installed, logged out, offline. The defaults behind it are what
        // keep that from being a silent alarm.
        MediaSources.isMediaSource(ringtoneUri) -> listOf(
            RingtoneSourceKind.MEDIA_APP,
            RingtoneSourceKind.DEVICE_DEFAULT,
            RingtoneSourceKind.BUILT_IN_DEFAULT,
        )
        else -> listOf(
            RingtoneSourceKind.ALARM_OWN,
            RingtoneSourceKind.DEVICE_DEFAULT,
            RingtoneSourceKind.BUILT_IN_DEFAULT,
        )
    }
}

object RingFallbackPolicy {
    /** True when the ring must vibrate — including when it wants to sound but cannot. */
    fun vibrationRequired(audioAvailable: Boolean, vibrateSetting: Boolean): Boolean =
        vibrateSetting || !audioAvailable
}

/** Long buzz, short gap, long buzz, longer gap — loudly rhythmic, not a doorbell. */
object VibrationPattern {
    val TIMINGS: LongArray = longArrayOf(500L, 250L, 500L, 1_000L)

    val AMPLITUDES: IntArray = intArrayOf(255, 0, 255, 0)

    /** The index the pattern loops from: 0, so the whole pattern repeats. */
    const val REPEAT_INDEX: Int = 0
}
