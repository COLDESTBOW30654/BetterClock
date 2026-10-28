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

/**
 * What decides whether a ring service opens its screen itself rather than
 * leaving it to the full-screen intent. All read at the moment of the ring.
 */
data class DirectLaunchFacts(
    /** Display on and unlocked: the one state where a full-screen intent is only a heads-up. */
    val phoneInUse: Boolean,
    /** One of Clockula's own activities is started, which lets it start another. */
    val appVisible: Boolean,
    /** The ring screen for this very ring is already up. */
    val screenShowing: Boolean,
    /** The user's "Ring screen over other apps". */
    val overOtherApps: Boolean,
    /** "Display over other apps", without which [overOtherApps] can do nothing. */
    val canDrawOverlays: Boolean,
    /** A call is in progress, whose screen a ring must not cover. */
    val inCall: Boolean,
)

object DirectLaunchPolicy {
    /**
     * A locked or dark phone is the full-screen intent's, so the screen never
     * opens twice; an open screen is left alone, so a restart never resets it.
     * Over another app only when the user asked for it, the permission is
     * there, and no call is going on.
     */
    fun opensDirectly(facts: DirectLaunchFacts): Boolean = with(facts) {
        phoneInUse && !screenShowing && (appVisible || (overOtherApps && canDrawOverlays && !inCall))
    }
}

enum class ScheduleMode { EXACT_ALARM_CLOCK, INEXACT_FALLBACK }

object SchedulingPolicy {
    /** Two branches only: late is survivable, silent is not. */
    fun modeFor(canScheduleExactAlarms: Boolean): ScheduleMode =
        if (canScheduleExactAlarms) ScheduleMode.EXACT_ALARM_CLOCK else ScheduleMode.INEXACT_FALLBACK
}
