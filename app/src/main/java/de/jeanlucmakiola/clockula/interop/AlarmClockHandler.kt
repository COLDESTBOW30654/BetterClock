package de.jeanlucmakiola.clockula.interop

import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmDefaults
import de.jeanlucmakiola.clockula.domain.AlarmDraft
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.alarm.FireSource
import de.jeanlucmakiola.clockula.domain.interop.AlarmClockRequest
import de.jeanlucmakiola.clockula.domain.interop.AlarmMatching
import de.jeanlucmakiola.clockula.domain.interop.AlarmSearch
import de.jeanlucmakiola.clockula.domain.interop.AlarmSpec
import de.jeanlucmakiola.clockula.domain.interop.InteropOutcome
import de.jeanlucmakiola.clockula.domain.interop.InteropSurface
import de.jeanlucmakiola.clockula.domain.interop.TimerSearch
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.timer.TimerEngine
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The orchestrator for the `AlarmClock` contract: a parsed request in, every
 * write through a repository or an engine, an [InteropOutcome] out. Plain
 * Kotlin — no `android.*` import may ever appear in this file (M9 D1, D28).
 */
@Singleton
class AlarmClockHandler @Inject constructor(
    private val alarms: AlarmRepository,
    private val timers: TimerRepository,
    private val alarmEngine: AlarmEngine,
    private val timerEngine: TimerEngine,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
) {
    suspend fun handle(request: AlarmClockRequest): InteropOutcome = when (request) {
        is AlarmClockRequest.SetAlarm -> setAlarm(request.spec, request.skipUi)
        is AlarmClockRequest.SetTimer -> setTimer(request.length, request.label, request.skipUi)
        is AlarmClockRequest.Show -> InteropOutcome.Show(request.surface)
        is AlarmClockRequest.DismissAlarm -> dismissAlarm(request.search)
        is AlarmClockRequest.SnoozeAlarm -> snooze(request.minutes)
        is AlarmClockRequest.DismissTimer -> dismissTimer(request.search)
        // Garbage aimed at an exported activity opens nothing (D24).
        AlarmClockRequest.Unsupported -> InteropOutcome.Done
    }

    /**
     * Complete ⇒ write; incomplete ⇒ create the alarm it *can* and open its
     * editor. `SKIP_UI` never means "skip validation": nothing is written and
     * hidden, and an incomplete spec always puts the user in front of the alarm
     * (D6). The editor edits a persisted row (M5 D2), so the row is created
     * first — the same create-then-navigate the FAB does.
     */
    private suspend fun setAlarm(spec: AlarmSpec, skipUi: Boolean): InteropOutcome {
        val time = spec.time ?: run {
            val id = alarms.create(
                AlarmDraft(
                    time = AlarmDefaults.nextWholeHour(wallClock.now(), zones.current()),
                    label = spec.label,
                    repeatDays = spec.repeatDays,
                    ringtoneUri = spec.ringtoneUri,
                    vibrate = spec.vibrate,
                ),
            )
            alarmEngine.reschedule()
            // Never transient: the user is about to take ownership of this row.
            return InteropOutcome.OpenAlarmEditor(id)
        }

        val now = wallClock.now()
        val zone = zones.current()
        val existing = alarms.alarms().first().filter { it.matches(spec, now, zone) }.minByOrNull { it.id }
        if (existing != null) {
            // "The alarm is always enabled", and a pending skip would silently
            // eat the very occurrence the caller just asked for (D11). The
            // contract is explicit that a re-used alarm is not removed after
            // use, so `deleteAfterUse` is left exactly as it was.
            alarms.setEnabled(existing.id, true)
            alarms.setSkipNextOccurrence(existing.id, false)
        } else {
            alarms.create(
                AlarmDraft(
                    time = time,
                    label = spec.label,
                    repeatDays = spec.repeatDays,
                    ringtoneUri = spec.ringtoneUri,
                    vibrate = spec.vibrate,
                    // "If a time of day is specified, and EXTRA_SKIP_UI is true,
                    // and the alarm is not repeating, the implementation should
                    // remove this alarm after it has been dismissed" (D10).
                    deleteAfterUse = skipUi && !spec.repeatDays.isRepeating,
                ),
            )
        }
        alarmEngine.reschedule()
        return if (skipUi) InteropOutcome.Done else InteropOutcome.Show(InteropSurface.ALARMS)
    }

    /**
     * The five fields the contract's extras can set, and nothing else (D11) —
     * on an alarm with no date and no pause. The contract cannot express
     * either, so an alarm carrying one is not "identical": re-using it would
     * either leave the caller's alarm silent until the pause ends, or throw
     * away a holiday the user set. A new alarm costs neither. One that has
     * gone by, and only waits to be cleared, no longer counts.
     */
    private fun Alarm.matches(spec: AlarmSpec, now: Instant, zone: ZoneId): Boolean =
        AlarmSchedule.upcomingDate(this, now, zone) == null &&
            AlarmSchedule.currentPause(this, now, zone) == null &&
            time == spec.time &&
            repeatDays == spec.repeatDays &&
            label == spec.label &&
            ringtoneUri == spec.ringtoneUri &&
            vibrate == spec.vibrate

    /**
     * "This action always starts the timer", so `SKIP_UI` changes only whether a
     * window opens. With no usable length nothing is written: a timer has a
     * natural commit point and the keypad is a real "activity capable of setting
     * a timer" (D7).
     */
    private suspend fun setTimer(length: Duration?, label: String, skipUi: Boolean): InteropOutcome {
        if (length == null) return InteropOutcome.ComposeTimer

        // "An identical, *unused* timer may be re-used": restarting somebody's
        // running countdown is destructive, so only an IDLE one qualifies.
        val existing = timers.timers().first()
            .filter { it.state == TimerState.IDLE && it.matches(length, label) }
            .minByOrNull { it.id }
        val id = existing?.id
            ?: timers.create(TimerDraft(duration = length, label = label, deleteAfterUse = skipUi))
        timerEngine.start(id)
        return if (skipUi) InteropOutcome.Done else InteropOutcome.Show(InteropSurface.TIMERS)
    }

    private fun Timer.matches(length: Duration, label: String): Boolean =
        duration == length && this.label == label

    /**
     * Which alarm, and when to ask instead of acting. `ALL` means "all of them",
     * so it never asks; every other search with two or more matches hands the
     * question to the user rather than guessing (D12).
     */
    private suspend fun dismissAlarm(search: AlarmSearch): InteropOutcome {
        val stored = alarms.alarms().first()
        val ringingId = if (search == AlarmSearch.Next) alarmEngine.ringSession()?.alarm?.id else null
        val nextId = if (search == AlarmSearch.Next) nextToFire() else null
        val ids = AlarmMatching.matches(search, stored, ringingId, nextId)

        return when {
            // Nothing matched: nothing is written, and the user is shown the
            // list so they can see why.
            ids.isEmpty() -> InteropOutcome.Show(InteropSurface.ALARMS)
            ids.size > 1 && AlarmMatching.asksWhenAmbiguous(search) ->
                InteropOutcome.ChooseAlarmToDismiss(ids)
            else -> {
                for (id in ids) alarmEngine.dismissUpcoming(id)
                InteropOutcome.Done
            }
        }
    }

    /** Read-only: `upcoming()` never writes, so asking who is next writes nothing. */
    private suspend fun nextToFire(): Long? = alarmEngine.upcoming().first()
        .firstOrNull { it.nextFire != null && it.source != FireSource.RESUMED_RING }
        ?.alarm
        ?.id

    /**
     * The duration applies to the currently ringing alarm only, and nothing is
     * written when nothing is ringing (D15).
     */
    private suspend fun snooze(minutes: Int?): InteropOutcome {
        val ringingId = alarmEngine.ringSession()?.alarm?.id ?: return InteropOutcome.Done
        alarmEngine.snooze(ringingId, minutes)
        return InteropOutcome.Done
    }

    /**
     * A URI we cannot read names no timer, and "all of them" is not a safe
     * guess: it would dismiss — and for a transient timer delete — every
     * expired timer the user had left standing. Nothing is written and the
     * Timers tab opens, the same answer a `DISMISS_ALARM` that matched nothing
     * gives.
     */
    private suspend fun dismissTimer(search: TimerSearch): InteropOutcome = when (search) {
        TimerSearch.AllExpired -> {
            timerEngine.dismissAllExpired()
            InteropOutcome.Done
        }
        is TimerSearch.ById -> {
            timerEngine.dismissExpired(search.timerId)
            InteropOutcome.Done
        }
        TimerSearch.Unusable -> InteropOutcome.Show(InteropSurface.TIMERS)
    }
}
