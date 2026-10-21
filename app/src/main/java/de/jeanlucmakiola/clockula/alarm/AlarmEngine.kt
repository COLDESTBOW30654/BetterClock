package de.jeanlucmakiola.clockula.alarm

import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmSettings
import de.jeanlucmakiola.clockula.domain.alarm.AlarmResolution
import de.jeanlucmakiola.clockula.domain.alarm.AlarmResolver
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRing
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import de.jeanlucmakiola.clockula.domain.alarm.DismissOutcome
import de.jeanlucmakiola.clockula.domain.alarm.FireOutcome
import de.jeanlucmakiola.clockula.domain.alarm.FireSource
import de.jeanlucmakiola.clockula.domain.alarm.RingSession
import de.jeanlucmakiola.clockula.domain.alarm.ScheduledFire
import de.jeanlucmakiola.clockula.domain.alarm.SnoozeOutcome
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingAlarm
import de.jeanlucmakiola.clockula.domain.interop.InteropLimits
import de.jeanlucmakiola.clockula.domain.resolveSettings
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.system.RebootRepair
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The orchestrator: it owns every write the pure resolver asks for, and every
 * call into the four Android seams. Pure Kotlin — no Android import may ever
 * appear in this file.
 *
 * It is never driven by a Flow. Resolution writes state, so an engine that
 * rescheduled on every repository emission would re-trigger itself on its own
 * writes; [reschedule] is called explicitly instead, from the app class, the
 * receivers and the edit surface.
 *
 * Every entry point is a read-modify-write over `alarm_states`, and they arrive
 * from threads that know nothing about each other: a broadcast on
 * `Dispatchers.Default`, the app class's launch-time re-sync, the ring screen.
 * They are serialised on [lock] so that a cold start *caused by* the fire
 * broadcast cannot overwrite `ringingSince` or the handled-occurrence watermark
 * with a value it read before [onFire] wrote it — which would either silence the
 * alarm or let it ring twice.
 */
@Singleton
class AlarmEngine @Inject constructor(
    private val alarms: AlarmRepository,
    private val states: AlarmStateRepository,
    private val settings: SettingsPrefs,
    private val scheduler: AlarmScheduler,
    private val ring: RingCoordinator,
    private val notifier: AlarmNotifier,
    private val rebootRepair: RebootRepair,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
) {
    /**
     * A `Mutex` is not reentrant, so exactly one layer takes it: the public
     * entry points below. Every private `…Locked` body assumes it is held and
     * calls its neighbours' locked forms, never the public ones.
     */
    private val lock = Mutex()

    /** Resolve every alarm, persist what changed, register the single earliest. Ties: lower id. */
    suspend fun reschedule(): ScheduledFire? = lock.withLock { rescheduleLocked() }

    /** [scheduledFor] is the instant the PendingIntent carried, not `now`. */
    suspend fun onFire(alarmId: Long, scheduledFor: Instant): FireOutcome =
        lock.withLock { onFireLocked(alarmId, scheduledFor) }

    suspend fun onAutoSilence(alarmId: Long): Unit = lock.withLock {
        val state = states.state(alarmId)
        val since = state.ringingSince ?: return@withLock

        // A backstop armed for a shorter window than the one now chosen ("Silence
        // after" was raised mid-ring, and the re-arm below has not run yet): the
        // ring still has time, so the backstop moves rather than firing early. A
        // negative age is a clock moved backwards, and closes as it always did.
        val age = wallClock.now() - since
        val silenceAfter = settings.currentDefaults().alarmSilenceAfter
        if (age >= Duration.ZERO && age < silenceAfter) {
            scheduler.scheduleAutoSilence(since + silenceAfter, alarmId)
            return@withLock
        }

        // Missed, not snoozed: the ring stops, the cycle closes, the next
        // occurrence is scheduled. There is no missed-alarm notification in v1.
        closeCycleLocked(alarmId, state)
    }

    /**
     * "Silence after" changed. A ring in progress is measured against the new
     * window at once: one already past it closes as missed, exactly as the
     * backstop would close it, and one still inside it has its backstop moved
     * to the new end. Measured from when the ring started, so changing the
     * setting back and forth cannot buy a ring a fresh window.
     */
    suspend fun onSilenceAfterChanged(): Unit = lock.withLock {
        val state = states.ringing() ?: return@withLock
        val since = state.ringingSince ?: return@withLock
        val silenceAfter = settings.currentDefaults().alarmSilenceAfter
        if (wallClock.now() - since >= silenceAfter) {
            closeCycleLocked(state.alarmId, state)
        } else {
            scheduler.scheduleAutoSilence(since + silenceAfter, state.alarmId)
        }
    }

    /** [minutesOverride] is a one-off, already clamped; it is never persisted anywhere (M9 D15). */
    suspend fun snooze(alarmId: Long, minutesOverride: Int? = null): SnoozeOutcome =
        lock.withLock { snoozeLocked(alarmId, minutesOverride) }

    /**
     * The `AlarmClock` contract's dismissal, and the chooser dialog's (M9 D14).
     *
     * One lock for all three branches, because each moves state the engine owns:
     * closing a ring touches the global ring slot and the auto-silence backstop,
     * and both arming a skip and disabling move the next-alarm registration. A
     * caller doing `find` → `setEnabled` → `reschedule` would race a fire
     * broadcast between the read and the write.
     */
    suspend fun dismissUpcoming(alarmId: Long): DismissOutcome = lock.withLock {
        val alarm = alarms.find(alarmId) ?: return@withLock DismissOutcome.NotFound
        val state = states.state(alarmId)

        // Ringing or snoozed: the cycle closes, whatever the alarm repeats.
        if (state.ringingSince != null || state.snoozedUntil != null) {
            closeCycleLocked(alarmId, state)
            return@withLock DismissOutcome.Dismissed(alarmId)
        }

        // A switched-off alarm has no upcoming instance to dismiss, so nothing
        // is written and the caller is told so.
        if (!alarm.enabled) return@withLock DismissOutcome.NotFound

        // "Dismissing a repeating alarm only prevents the upcoming instance from
        // ringing"; dismissing a single occurrence "effectively disables" it.
        if (alarm.repeatDays.isRepeating) {
            alarms.setSkipNextOccurrence(alarmId, true)
            rescheduleLocked()
            return@withLock DismissOutcome.SkippedNext(alarmId)
        }

        disableOrDeleteLocked(alarm)
        rescheduleLocked()
        DismissOutcome.Disabled(alarmId)
    }

    suspend fun dismiss(alarmId: Long): Unit =
        lock.withLock { closeCycleLocked(alarmId, states.state(alarmId)) }

    /** Boot repair (timers + stopwatch), then resume any interrupted ring, then reschedule. */
    suspend fun onBootCompleted(): ScheduledFire? = lock.withLock {
        rebootRepair.repairIfRebooted()
        resumeRingingIfAnyLocked()
        rescheduleLocked()
    }

    suspend fun onSystemTimeOrZoneChanged(): ScheduledFire? = reschedule()

    suspend fun onPackageReplaced(): ScheduledFire? = reschedule()

    /** Restarts a ring the process death or reboot interrupted. Returns the alarm id, or null. */
    suspend fun resumeRingingIfAny(): Long? = lock.withLock { resumeRingingIfAnyLocked() }

    /**
     * Whether storage holds a ringing alarm, re-read on every write. The ring
     * screen watches this as well as [RingCoordinator.ringing]: a backup restore
     * stops the coordinator first and deletes the ringing row afterwards.
     */
    fun ringStored(): Flow<Boolean> =
        states.states().map { all -> all.any { it.ringingSince != null } }.distinctUntilChanged()

    /** What the ringing service needs. Null when nothing is ringing. */
    suspend fun ringSession(): RingSession? = lock.withLock {
        val state = states.ringing() ?: return@withLock null
        val since = state.ringingSince ?: return@withLock null
        val alarm = alarms.find(state.alarmId) ?: return@withLock null

        val resolved: AlarmSettings = alarm.resolveSettings(settings.currentDefaults())
        RingSession(
            alarm = alarm,
            settings = resolved,
            startedAt = since,
            canSnooze = state.snoozeCount < resolved.snoozeLimit,
        )
    }

    /** Silence the current service without changing its persisted ring state. */
    suspend fun suspendRingForImport(): Unit = lock.withLock {
        val alarmId = states.ringing()?.alarmId ?: return@withLock
        ring.stopRinging(alarmId)
        scheduler.cancelAutoSilence()
    }

    /**
     * Read-only. Never writes. Sorted by nextFire ascending, nulls last, then by id.
     *
     * [refresh] is the re-read cadence: every emission re-resolves against a
     * fresh `wallClock.now()`. The default resolves once per repository
     * emission; a live readout passes a `Ticker`'s flow (M5 D8).
     */
    fun upcoming(refresh: Flow<Unit> = flowOf(Unit)): Flow<List<UpcomingAlarm>> =
        combine(
            alarms.alarms(),
            states.states(),
            settings.defaults.map { it.alarmSilenceAfter }.distinctUntilChanged(),
            refresh,
        ) { alarms, states, silenceAfter, _ ->
            val now = wallClock.now()
            val zone = zones.current()
            val byId = states.associateBy { it.alarmId }
            alarms
                .map { alarm ->
                    // The resolver's state is deliberately discarded: a read must
                    // not write, however much it resolved on the way past.
                    val resolution = AlarmResolver.resolve(
                        alarm,
                        byId[alarm.id] ?: AlarmRingState.initial(alarm.id),
                        now,
                        zone,
                        silenceAfter,
                    )
                    UpcomingAlarm(alarm, resolution.nextFire, resolution.source)
                }
                .sortedWith(
                    compareBy<UpcomingAlarm, Instant?>(nullsLast()) { it.nextFire }
                        .thenBy { it.alarm.id },
                )
        }

    private suspend fun rescheduleLocked(): ScheduledFire? {
        val now = wallClock.now()
        val zone = zones.current()
        val silenceAfter = settings.currentDefaults().alarmSilenceAfter

        var earliest: Pair<Alarm, AlarmResolution>? = null
        for (alarm in alarms.alarms().first()) {
            val state = states.state(alarm.id)
            val resolution = AlarmResolver.resolve(alarm, state, now, zone, silenceAfter)
            persist(alarm, state, resolution)

            val fireAt = resolution.nextFire ?: continue
            val best = earliest
            val isEarlier = best == null ||
                fireAt < best.second.nextFire!! ||
                (fireAt == best.second.nextFire && alarm.id < best.first.id)
            if (isEarlier) earliest = alarm to resolution
        }

        val winner = earliest ?: run {
            scheduler.cancelNext()
            return null
        }
        val fireAt = winner.second.nextFire!!
        val mode = scheduler.scheduleNext(fireAt, winner.first.id)
        return ScheduledFire(winner.first.id, fireAt, winner.second.source, mode)
    }

    private suspend fun onFireLocked(alarmId: Long, scheduledFor: Instant): FireOutcome {
        val now = wallClock.now()
        val alarm = alarms.find(alarmId)
        val state = states.state(alarmId)
        val isSnoozeFire = state.snoozedUntil != null && state.snoozedUntil == scheduledFor
        val silenceAfter = settings.currentDefaults().alarmSilenceAfter
        // A snooze is kept for as long as the resolver keeps it pending, so one
        // delivered late (after a reboot, or by Doze) still rings. Rejecting it
        // here would only re-register the same past instant and fire again.
        val lateBy = if (isSnoozeFire) AlarmRing.snoozeGrace(silenceAfter) else AlarmRing.FIRE_GRACE
        // Deleted, switched off, or a PendingIntent so stale the moment has gone:
        // re-resolve the slot and stay quiet.
        if (alarm == null || !alarm.enabled || now - scheduledFor > lateBy) {
            rescheduleLocked()
            return FireOutcome.Ignored
        }

        // At most one alarm rings, and the newly-firing one takes over. The one
        // it displaces keeps its handled-occurrence watermark, so it does not
        // come back the moment the slot is re-resolved.
        states.ringing()?.takeIf { it.alarmId != alarmId }?.let { other ->
            ring.stopRinging(other.alarmId)
            states.save(other.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0))
        }

        val opened = if (isSnoozeFire) {
            // The cycle is the same one: the count and the watermark carry over.
            state.copy(snoozedUntil = null)
        } else {
            state.copy(snoozedUntil = null, snoozeCount = 0, handledOccurrence = scheduledFor)
        }
        // The watermark is written before anything else can interrupt, and the
        // slot is re-resolved while the alarm is not yet marked as ringing — so
        // it holds this alarm's *next* occurrence rather than nothing at all.
        states.save(opened)
        notifier.clearSnoozed(alarmId)
        rescheduleLocked()

        states.save(states.state(alarmId).copy(ringingSince = now))
        ring.startRinging(alarmId)
        scheduler.scheduleAutoSilence(now + silenceAfter, alarmId)
        return FireOutcome.Ringing(alarmId)
    }

    private suspend fun snoozeLocked(alarmId: Long, minutesOverride: Int? = null): SnoozeOutcome {
        val state = states.state(alarmId)
        if (state.ringingSince == null) return SnoozeOutcome.NotRinging
        val alarm = alarms.find(alarmId) ?: return SnoozeOutcome.NotRinging

        val resolved = alarm.resolveSettings(settings.currentDefaults())
        // A limit of 0 means snoozing is off, not unlimited — and a refused
        // snooze dismisses, so the dismiss path can never strand the user.
        if (state.snoozeCount >= resolved.snoozeLimit) {
            closeCycleLocked(alarmId, state)
            return SnoozeOutcome.LimitReached(alarmId)
        }

        // The override applies to *this* ring only and is written nowhere —
        // neither to the alarm's own column nor to the default (M9 D15).
        val minutes = minutesOverride?.coerceIn(InteropLimits.SNOOZE_MINUTES) ?: resolved.snoozeMinutes
        val until = wallClock.now() + minutes.minutes
        val snoozed = state.copy(
            ringingSince = null,
            snoozedUntil = until,
            snoozeCount = state.snoozeCount + 1,
        )
        states.save(snoozed)
        ring.stopRinging(alarmId)
        scheduler.cancelAutoSilence()
        notifier.showSnoozed(alarm, until)
        rescheduleLocked()
        return SnoozeOutcome.Snoozed(alarmId, until, resolved.snoozeLimit - snoozed.snoozeCount)
    }

    private suspend fun resumeRingingIfAnyLocked(): Long? {
        val state = states.ringing() ?: return null
        val since = state.ringingSince ?: return null
        val silenceAfter = settings.currentDefaults().alarmSilenceAfter
        // Slept through it: leave it to the next resolution to close the cycle.
        if (wallClock.now() - since >= silenceAfter) return null
        val alarm = alarms.find(state.alarmId)?.takeIf { it.enabled } ?: return null

        ring.startRinging(alarm.id)
        // The backstop is measured from when the ring started, not from now, so
        // a reboot does not buy the alarm a fresh window.
        scheduler.scheduleAutoSilence(since + silenceAfter, alarm.id)
        return alarm.id
    }

    /**
     * Everything the resolver asked to be written, and nothing it did not —
     * plus stopping the sound of a ring it closed, which storage alone cannot do.
     */
    private suspend fun persist(alarm: Alarm, before: AlarmRingState, resolution: AlarmResolution) {
        if (resolution.state != before) states.save(resolution.state)
        // The resolver closed a ring: its window ran out before the backstop
        // fired ("Silence after" was shortened mid-ring, or the clock jumped),
        // or the alarm was switched off while ringing. Storage now says it is
        // not ringing, so the sound stops with it rather than waiting for a
        // backstop registered against the old window.
        if (before.ringingSince != null && resolution.state.ringingSince == null) {
            ring.stopRinging(alarm.id)
            scheduler.cancelAutoSilence()
        }
        if (resolution.clearSkipFlag) alarms.setSkipNextOccurrence(alarm.id, false)
        // A transient alarm is deleted wherever a permanent one would be
        // disabled: the cycle has closed either way (M9 D10).
        if (resolution.disableAlarm) disableOrDeleteLocked(alarm)
    }

    /**
     * The contract's "remove this alarm after it has been dismissed", in the one
     * place a non-repeating alarm's cycle closes. The `alarm_states` foreign key
     * cascades, so the ring state goes with the row (M9 D10).
     */
    private suspend fun disableOrDeleteLocked(alarm: Alarm) {
        if (alarm.deleteAfterUse) alarms.delete(alarm.id) else alarms.setEnabled(alarm.id, false)
    }

    /**
     * Dismiss and auto-silence differ only in who asked: both stop the ring,
     * drop the snooze, disable a one-shot alarm (the cycle has closed, D8) and
     * re-resolve the slot. The handled-occurrence watermark stays, so the
     * occurrence just closed cannot ring again on its way out of the grace window.
     *
     * The ring service and the auto-silence registration are *global* — one slot
     * each, because at most one alarm rings (D7) — so only the alarm that is
     * actually ringing may touch them. Dismissing a merely *snoozed* alarm from
     * its notification must leave a different, genuinely ringing alarm sounding,
     * with its backstop intact.
     */
    private suspend fun closeCycleLocked(alarmId: Long, state: AlarmRingState) {
        if (state.ringingSince != null) {
            ring.stopRinging(alarmId)
            scheduler.cancelAutoSilence()
        }
        notifier.clearSnoozed(alarmId)

        val closed = state.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0)
        if (closed != state) states.save(closed)

        val alarm = alarms.find(alarmId)
        if (alarm != null && !alarm.repeatDays.isRepeating) disableOrDeleteLocked(alarm)
        rescheduleLocked()
    }
}
