package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant

enum class FireSource { NONE, OCCURRENCE, SNOOZE, RESUMED_RING }

/**
 * What one alarm resolves to, plus the state as it should now be persisted and
 * the two instructions that live outside the state table.
 */
data class AlarmResolution(
    val alarmId: Long,
    val nextFire: Instant?,
    val source: FireSource,
    val state: AlarmRingState,
    val clearSkipFlag: Boolean = false,
    val disableAlarm: Boolean = false,
    /** The scheduled date can no longer change a candidate: drop it from the row. */
    val clearScheduledDate: Boolean = false,
    /** The pause has ended: drop it from the row. */
    val clearPause: Boolean = false,
)

/**
 * Pure. Never touches a repository, a clock or `ZoneId.systemDefault()`, so the
 * whole of the milestone's behaviour is callable from a plain JUnit test with
 * hand-built inputs.
 *
 * The precedence is fixed and total: disabled, then ringing, then snoozed, then
 * the natural occurrence.
 *
 * `autoSilenceAfter` is the "Silence after" setting's window
 * (`ClockDefaults.alarmSilenceAfter`). It has no default, so no caller can
 * measure a ring against a window the user did not choose.
 */
object AlarmResolver {
    fun resolve(
        alarm: Alarm,
        state: AlarmRingState,
        now: Instant,
        zone: ZoneId,
        autoSilenceAfter: Duration,
        fireGrace: Duration = AlarmRing.FIRE_GRACE,
    ): AlarmResolution {
        // A date or a pause that lies wholly before the first date the
        // candidates are drawn from cannot change one of them, so clearing it
        // changes nothing but the row — on any branch, a disabled alarm too.
        // Measured from the same `now - fireGrace` the candidates are, so a
        // pause ending at midnight cannot let its last day's occurrence ring
        // late through the grace window.
        val firstDate = AlarmOccurrences.firstDateFor(now - fireGrace, zone)
        val scheduledDate = alarm.scheduledDate
        val pause = alarm.pause
        return resolveRing(alarm, state, now, zone, autoSilenceAfter, fireGrace).copy(
            clearScheduledDate = scheduledDate != null && !scheduledDate.isAfter(firstDate),
            clearPause = pause != null && pause.end.isBefore(firstDate),
        )
    }

    private fun resolveRing(
        alarm: Alarm,
        state: AlarmRingState,
        now: Instant,
        zone: ZoneId,
        autoSilenceAfter: Duration,
        fireGrace: Duration,
    ): AlarmResolution {
        // 1. Disabled: every volatile field goes, except the dismissal watermark
        // — re-enabling an alarm must not un-suppress an occurrence already rung.
        if (!alarm.enabled) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.NONE,
                state = AlarmRingState(alarmId = state.alarmId, handledOccurrence = state.handledOccurrence),
            )
        }

        // 2. Ringing. A clock moved backwards under a ringing alarm reads as a
        // negative age, which is inside the window: it keeps ringing.
        val ringingSince = state.ringingSince
        if (ringingSince != null && now - ringingSince < autoSilenceAfter) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.RESUMED_RING,
                state = state,
            )
        }
        var working = if (ringingSince == null) {
            state
        } else {
            // Nobody dismissed it: the cycle closes as missed and we fall through.
            state.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0)
        }

        // 3. Snooze. A snooze promised before a reboot is kept, even if it came
        // due while the device was off; one older than the ring window is gone.
        // Never sooner than SNOOZE_GRACE, so a short "Silence after" cannot make
        // a snooze easier to lose than it was in v1.
        val snoozedUntil = working.snoozedUntil
        val snoozeGrace = AlarmRing.snoozeGrace(autoSilenceAfter)
        val snoozePending = snoozedUntil != null && now - snoozedUntil < snoozeGrace
        if (snoozedUntil != null && !snoozePending) {
            working = working.copy(snoozedUntil = null, snoozeCount = 0)
        }

        if (snoozedUntil != null && snoozePending) {
            // Arming a skip is deferred until the snooze cycle ends, so nothing
            // skip-related is read or written here.
            val snoozing = working
            val armed = snoozing.skippedOccurrence
            val occurrence = candidates(alarm, snoozing, now, zone, fireGrace)
                .first { armed == null || it > armed }
            return if (occurrence < snoozedUntil) {
                // Defined so the function is total; unreachable for one alarm in practice.
                AlarmResolution(alarm.id, occurrence, FireSource.OCCURRENCE, working)
            } else {
                AlarmResolution(alarm.id, snoozedUntil, FireSource.SNOOZE, working)
            }
        }

        // A cycle that has just closed as missed (a ring past its window, or a
        // snooze that never fired) closes a one-shot alarm for good, exactly as
        // the engine's own close does. Falling through would hand it the same
        // time tomorrow.
        val closedAsMissed = ringingSince != null || snoozedUntil != null
        if (closedAsMissed && !alarm.repeatDays.isRepeating) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.NONE,
                state = working.copy(skippedOccurrence = null),
                clearSkipFlag = alarm.skipNextOccurrence,
                disableAlarm = true,
            )
        }

        // 4. The natural occurrence, with the skip watermark on top.
        if (!alarm.skipNextOccurrence) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = candidates(alarm, working, now, zone, fireGrace).first(),
                source = FireSource.OCCURRENCE,
                state = working.copy(skippedOccurrence = null),
            )
        }

        // A one-shot alarm has exactly one occurrence, so skipping it is
        // dismissing it in advance (D5).
        if (!alarm.repeatDays.isRepeating) {
            return AlarmResolution(
                alarmId = alarm.id,
                nextFire = null,
                source = FireSource.NONE,
                state = working.copy(skippedOccurrence = null),
                clearSkipFlag = true,
                disableAlarm = true,
            )
        }

        val watermark = working.skippedOccurrence ?: candidates(alarm, working, now, zone, fireGrace).first()
        val consumed = watermark <= now
        return AlarmResolution(
            alarmId = alarm.id,
            // Always the candidate *after* the watermark, so a skipped occurrence
            // cannot ring on its way out through the grace window.
            nextFire = candidates(alarm, working, now, zone, fireGrace).first { it > watermark },
            source = FireSource.OCCURRENCE,
            // A consumed skip becomes the handled-occurrence watermark: with both
            // the flag and the skip watermark gone, nothing else would stop the
            // next resolution inside the fire grace from ringing it after all.
            state = if (consumed) {
                working.copy(
                    skippedOccurrence = null,
                    handledOccurrence = maxOf(watermark, working.handledOccurrence ?: watermark),
                )
            } else {
                working.copy(skippedOccurrence = watermark)
            },
            clearSkipFlag = consumed,
        )
    }

    /**
     * The eligible occurrences, in order. The grace window lets a late fire
     * count; the watermark suppresses an occurrence already handled, but only
     * while it is still in the past — so a clock moved backwards can never
     * silence the future.
     */
    private fun candidates(
        alarm: Alarm,
        state: AlarmRingState,
        now: Instant,
        zone: ZoneId,
        fireGrace: Duration,
    ): Sequence<Instant> {
        val handled = state.handledOccurrence
        return AlarmOccurrences.sequence(
            time = alarm.time,
            repeatDays = alarm.repeatDays,
            after = now - fireGrace,
            zone = zone,
            notBefore = alarm.scheduledDate,
            pause = alarm.pause,
        )
            .filterNot { handled != null && it <= handled && it <= now }
    }
}
