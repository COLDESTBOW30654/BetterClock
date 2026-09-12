package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Ringtones

/** What the platform will currently let the app do. */
data class CapabilitySnapshot(
    val canScheduleExactAlarms: Boolean,
    val canUseFullScreenIntent: Boolean,
    val notificationsEnabled: Boolean,
)

data class RingPresentation(
    val useFullScreenIntent: Boolean,
    val headsUp: Boolean,
    /** The audio belongs to the foreground service, not the notification. */
    val soundsAnyway: Boolean,
)

object RingPresentationPolicy {
    /**
     * A denied full-screen intent degrades to a heads-up notification, never to
     * nothing — and either way the alarm sounds, because the sound is the
     * foreground service's and not the notification's.
     */
    fun forCapabilities(caps: CapabilitySnapshot): RingPresentation = RingPresentation(
        useFullScreenIntent = caps.canUseFullScreenIntent,
        headsUp = !caps.canUseFullScreenIntent,
        soundsAnyway = true,
    )
}

object RingFallbackPolicy {
    /** True when the alarm must vibrate — including when it wants to but cannot make a sound. */
    fun vibrationRequired(audioAvailable: Boolean, vibrateSetting: Boolean): Boolean =
        vibrateSetting || !audioAvailable
}

enum class ScheduleMode { EXACT_ALARM_CLOCK, INEXACT_FALLBACK }

object SchedulingPolicy {
    /** Two branches only: late is survivable, silent is not. */
    fun modeFor(canScheduleExactAlarms: Boolean): ScheduleMode =
        if (canScheduleExactAlarms) ScheduleMode.EXACT_ALARM_CLOCK else ScheduleMode.INEXACT_FALLBACK
}

/** Long buzz, short gap, long buzz, longer gap — loudly rhythmic, not a doorbell. */
object AlarmVibrationPattern {
    val TIMINGS: LongArray = longArrayOf(500L, 250L, 500L, 1_000L)

    val AMPLITUDES: IntArray = intArrayOf(255, 0, 255, 0)

    /** The index the pattern loops from: 0, so the whole pattern repeats. */
    const val REPEAT_INDEX: Int = 0
}

enum class RingtoneSourceKind { ALARM_OWN, DEVICE_DEFAULT, BUILT_IN_DEFAULT }

object AudioSourcePolicy {
    /**
     * The audio sources to try, in order. **Empty** for the silent sentinel —
     * which is what turns forced vibration on, so the alarm still does something.
     */
    fun sourcesFor(ringtoneUri: String?): List<RingtoneSourceKind> = when {
        Ringtones.isSilent(ringtoneUri) -> emptyList()
        Ringtones.normalise(ringtoneUri) == null -> listOf(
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
