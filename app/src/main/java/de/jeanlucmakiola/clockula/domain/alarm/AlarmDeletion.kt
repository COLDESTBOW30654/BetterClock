package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm

/** What an Undo puts back: the alarm's row and its ring state, as of the delete. */
data class DeletedAlarm(val alarm: Alarm, val state: AlarmRingState)

/**
 * What a deleted alarm comes back as. Pure, so the "no stale ring" rule is
 * decided once, here, and the engine only carries it out.
 */
object AlarmDeletion {

    /**
     * The snapshot an Undo restores, or null when there is nothing to restore.
     *
     * Everything the user set comes back as it was (label, sound, challenge,
     * skip-next), and so does the ring state: a snoozed alarm is snoozed again,
     * and the handled-occurrence watermark still stops the occurrence just
     * closed from ringing twice.
     *
     * A *ringing* alarm is the exception. Deleting it stopped the ring, which is
     * a dismissal in all but name, so it comes back as a dismissal would have
     * left it: cycle closed, a one-shot switched off, never ringing again. A
     * transient one-shot (M9 D10) would have been deleted by that dismissal
     * anyway, so there is nothing to undo.
     */
    fun snapshot(alarm: Alarm, state: AlarmRingState): DeletedAlarm? {
        if (!state.isRinging) return DeletedAlarm(alarm, state)

        val closed = state.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0)
        if (alarm.repeatDays.isRepeating) return DeletedAlarm(alarm, closed)
        if (alarm.deleteAfterUse) return null
        return DeletedAlarm(alarm.copy(enabled = false), closed)
    }
}
