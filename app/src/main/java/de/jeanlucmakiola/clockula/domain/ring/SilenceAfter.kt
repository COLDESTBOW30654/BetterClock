package de.jeanlucmakiola.clockula.domain.ring

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * How long a ring keeps going before it stops on its own: the "Silence after"
 * setting, one for alarms and one for timers (#17). Stored as whole minutes,
 * with [NEVER] for the option that has no user-facing limit.
 *
 * "Never" is not unbounded. The auto-silence backstop is also what stops a
 * phone left at home from ringing until its battery is flat, and what keeps a
 * reboot from resuming a ring that started hours ago, so "Never" rings until
 * [HARD_STOP] — longer than any finite choice — and then stops as any other
 * window would.
 */
object SilenceAfter {
    /** The stored value for "Never". Zero, because no window can be zero minutes long. */
    const val NEVER: Int = 0

    /** The default, for alarms and timers alike: AOSP DeskClock's, and v1's fixed value. */
    const val DEFAULT_MINUTES: Int = 10

    /**
     * The longest a ring ever lasts, in minutes, and what "Never" means in
     * practice. The settings hints say "an hour" in words; change them with it.
     */
    const val HARD_STOP_MINUTES: Int = 60

    val HARD_STOP: Duration = HARD_STOP_MINUTES.minutes

    /**
     * How long the ring services hold their wake locks: a backstop on the
     * backstop, past the longest window there is, so a ring is never cut
     * short by its own wake lock.
     */
    val WAKE_LOCK_TIMEOUT: Duration = HARD_STOP + 5.minutes

    /** The range a stored value is measured against: below it is corrupt, and [sanitise] stores the hard stop itself as [NEVER]. */
    val MINUTES: IntRange = NEVER..HARD_STOP_MINUTES

    /** The choices the pickers offer, in order: Google Clock's, so nothing here surprises. */
    val CHOICES: List<Int> = listOf(1, 5, 10, 15, 20, 25, NEVER)

    /**
     * What a stored value is read and written as, from a picker, a hand-edited
     * file or a backup. The hard stop or longer is "Never", which rings that
     * long anyway, so the picker never shows two names for one window. Negative is nothing anyone chose, so it is the default rather
     * than the clamp's floor, which would be "Never".
     */
    fun sanitise(minutes: Int): Int = when {
        minutes < MINUTES.first -> DEFAULT_MINUTES
        minutes >= HARD_STOP_MINUTES -> NEVER
        else -> minutes
    }

    /** The ring window [minutes] stands for, sanitised first so the engines never see an unofferable value. */
    fun window(minutes: Int): Duration {
        val sane = sanitise(minutes)
        return if (sane == NEVER) HARD_STOP else sane.minutes
    }
}
