package de.jeanlucmakiola.clockula.domain.timer

import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import kotlin.time.Duration
import kotlin.time.Instant

sealed interface TimerRingDecision {
    /** Nothing is expired. */
    data object Silent : TimerRingDecision

    /** Expired, but an alarm owns the audio (D9). */
    data class Suppressed(val subjectId: Long) : TimerRingDecision

    /** Expired, but the session's window has run out (D11). */
    data class AutoSilenced(val subjectId: Long) : TimerRingDecision

    data class Sound(
        val subjectId: Long,
        val settings: TimerSettings,
        /** When the window closes: the session anchor + [ClockDefaults.timerSilenceAfter]. */
        val silenceAt: Instant,
        /**
         * The session anchor: when its audio opened. The session's identity
         * (D10), which [silenceAt] is not, since "Silence after" can move it.
         */
        val openedAt: Instant,
    ) : TimerRingDecision
}

data class TimerRingOutcome(
    val decision: TimerRingDecision,
    /** What `timer_ring_sounding_since` should now hold. The engine writes it only when it differs. */
    val soundingSince: Instant?,
)

/** The whole audio arbitration, as a pure function of current state (D9–D11). */
object TimerRingPolicy {
    /** Whether a session anchored at [soundingSince] has run out of [window] by [now]. The one rule, for every reader. */
    fun isLapsed(soundingSince: Instant?, now: Instant, window: Duration): Boolean =
        soundingSince != null && now - soundingSince >= window

    /**
     * What a lapsed session's anchor is stored as: moved back past the longest
     * window there is, so it stays run out whatever "Silence after" becomes.
     */
    fun lapsedAnchor(soundingSince: Instant, now: Instant): Instant =
        minOf(soundingSince, now - SilenceAfter.HARD_STOP)

    /**
     * [expired] is `TimerReadings.expired`'s output, so its first element is
     * already the subject (D10). Nothing here is an event: a timer suppressed
     * by a ringing alarm sounds the moment the same function is asked again
     * with the flag down, which is what makes the ring *deferred, not lost*.
     */
    fun decide(
        expired: List<TimerReading>,
        defaults: ClockDefaults,
        alarmIsRinging: Boolean,
        soundingSince: Instant?,
        now: Instant,
    ): TimerRingOutcome {
        // Nothing expired closes the session, whatever was stored: the anchor
        // has no meaning without a timer to acknowledge.
        val subject = expired.firstOrNull()
            ?: return TimerRingOutcome(TimerRingDecision.Silent, soundingSince = null)

        // Auto-silence before suppression: a window that has run out stays run
        // out, and an alarm ringing over it must not hand it a fresh one.
        val window = defaults.timerSilenceAfter
        if (soundingSince != null && isLapsed(soundingSince, now, window)) {
            return TimerRingOutcome(
                TimerRingDecision.AutoSilenced(subject.timer.id),
                // Raising the setting later cannot start a silenced timer ringing again.
                soundingSince = lapsedAnchor(soundingSince, now),
            )
        }

        // One USAGE_ALARM stream, one winner. The row stays EXPIRED and the
        // notification still says so; only the audio waits its turn (D9).
        if (alarmIsRinging) {
            return TimerRingOutcome(
                TimerRingDecision.Suppressed(subject.timer.id),
                soundingSince = soundingSince,
            )
        }

        // The anchor is the instant the audio *opened*, so a second timer
        // expiring mid-session inherits the window rather than buying a fresh
        // one (D10).
        val anchor = soundingSince ?: now
        return TimerRingOutcome(
            TimerRingDecision.Sound(
                subjectId = subject.timer.id,
                settings = subject.timer.resolveSettings(defaults),
                silenceAt = anchor + window,
                openedAt = anchor,
            ),
            soundingSince = anchor,
        )
    }
}
