package de.jeanlucmakiola.clockula.domain.alarm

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

enum class ScheduleMode { EXACT_ALARM_CLOCK, INEXACT_FALLBACK }

object SchedulingPolicy {
    /** Two branches only: late is survivable, silent is not. */
    fun modeFor(canScheduleExactAlarms: Boolean): ScheduleMode =
        if (canScheduleExactAlarms) ScheduleMode.EXACT_ALARM_CLOCK else ScheduleMode.INEXACT_FALLBACK
}
