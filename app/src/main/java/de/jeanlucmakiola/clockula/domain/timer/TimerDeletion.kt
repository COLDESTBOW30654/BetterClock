package de.jeanlucmakiola.clockula.domain.timer

import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import kotlin.time.Duration
import kotlin.time.Instant

/** What a deleted timer comes back as when the user taps Undo. Pure. */
object TimerDeletion {

    /**
     * The row an Undo restores, or null when there is nothing to restore.
     *
     * A running or paused timer comes back exactly as it was. Its anchors are
     * on the monotonic clock, so a running one has kept counting down while it
     * was gone, and one whose end passed in the meantime rings on restore, as
     * it would have done had it never been deleted.
     *
     * A timer that had already *finished* is the exception. Deleting it
     * silenced it, which is a dismissal, so it comes back reset rather than
     * ringing a second time. A transient one (M9 D10) would have been deleted
     * by that dismissal anyway, so there is nothing to undo.
     */
    fun snapshot(timer: Timer, elapsedRealtime: Duration, wallClock: Instant): Timer? {
        if (!timer.snapshotAt(elapsedRealtime, wallClock).hasExpired) return timer
        if (timer.deleteAfterUse) return null
        return timer.copy(
            state = TimerState.IDLE,
            remaining = timer.duration,
            startedAtElapsedRealtime = null,
            endsAtElapsedRealtime = null,
            endsAtWallClock = null,
        )
    }
}
