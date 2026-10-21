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

    /**
     * Everything a stored value is clamped into, on read, on write and from a
     * backup. Any value in it means something: [NEVER], or that many minutes.
     */
    val MINUTES: IntRange = NEVER..60

    /**
     * The longest a ring ever lasts, and what "Never" means in practice. The
     * settings hints say "an hour" in words; change them with it.
     */
    val HARD_STOP: Duration = MINUTES.last.minutes

    /** The default, for alarms and timers alike: AOSP DeskClock's, and v1's fixed value. */
    const val DEFAULT_MINUTES: Int = 10

    /** The choices the pickers offer, in order: Google Clock's, so nothing here surprises. */
    val CHOICES: List<Int> = listOf(1, 5, 10, 15, 20, 25, NEVER)

    /** The ring window [minutes] stands for, clamped first so the engines never see an unofferable value. */
    fun window(minutes: Int): Duration {
        val clamped = minutes.coerceIn(MINUTES)
        return if (clamped == NEVER) HARD_STOP else clamped.minutes
    }
}
