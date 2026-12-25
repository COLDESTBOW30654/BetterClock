package de.jeanlucmakiola.clockula.alarm

import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepository
import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.AlarmSettings
import de.jeanlucmakiola.clockula.domain.alarm.AlarmDeletion
import de.jeanlucmakiola.clockula.domain.alarm.AlarmOccurrences
import de.jeanlucmakiola.clockula.domain.alarm.AlarmResolution
import de.jeanlucmakiola.clockula.domain.alarm.AlarmResolver
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRing
import de.jeanlucmakiola.clockula.domain.alarm.AlarmRingState
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.alarm.DeletedAlarm
import de.jeanlucmakiola.clockula.domain.alarm.DismissOutcome
import de.jeanlucmakiola.clockula.domain.alarm.FireOutcome
import de.jeanlucmakiola.clockula.domain.alarm.RingSession
import de.jeanlucmakiola.clockula.domain.alarm.ScheduledFire
import de.jeanlucmakiola.clockula.domain.alarm.SnoozeOutcome
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingAlarm
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotices
import de.jeanlucmakiola.clockula.domain.holiday.DayStreakAnalyzer
import de.jeanlucmakiola.clockula.domain.interop.InteropLimits
import de.jeanlucmakiola.clockula.domain.repeat.AlarmEvaluationContext
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEffect
import de.jeanlucmakiola.clockula.domain.repeat.GlobalAlarmEvaluator
import de.jeanlucmakiola.clockula.domain.resolveSettings
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.system.RebootRepair
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    private val holidays: HolidayRepository,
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

        // A ring still inside the window in force keeps ringing: a backstop
        // broadcast already queued when "Silence after" was raised must not end
        // the time just granted. A negative age is a clock moved back whose
        // TIME_SET has not been handled yet; the backstop has then had its
        // window in real time, and closes the ring as in v1.
        val age = wallClock.now() - since
        if (age >= Duration.ZERO && rearmIfInsideWindowLocked(state)) return@withLock

        // Missed, not snoozed: the ring stops, the cycle closes, the next
        // occurrence is scheduled. There is no missed-alarm notification in v1.
        closeCycleLocked(alarmId, state)
    }

    /**
     * Writes the alarms' "Silence after" — the engine is its only writer outside
     * a backup restore — and measures a ring in progress against the new
     * window at once: one already past it closes as missed, exactly as the
     * backstop would close it, and one still inside it has its backstop moved
     * to the new end. Measured from when the ring started, so changing the
     * setting back and forth cannot buy a ring a fresh window.
     */
    suspend fun setAlarmSilenceAfter(minutes: Int): Unit = withContext(NonCancellable) {
        // Not cancellable: a write that lands without the re-measure would leave
        // a ring in progress on the old window.
        lock.withLock {
            settings.setAlarmSilenceAfterMinutes(minutes)
            remeasureRingLocked()
        }
    }

    private suspend fun remeasureRingLocked() {
        val state = states.ringing() ?: return
        if (!rearmIfInsideWindowLocked(state)) closeCycleLocked(state.alarmId, state)
    }

    /**
     * [minutesOverride] is a one-off, already clamped; it is never persisted anywhere (M9 D15).
     *
     * A snooze past the limit dismisses, unless [dismissIfRefused] is false:
     * then nothing changes and the alarm keeps ringing. A volume key passes
     * false (#18), since the press is blind and must not end the alarm.
     */
    suspend fun snooze(
        alarmId: Long,
        minutesOverride: Int? = null,
        dismissIfRefused: Boolean = true,
    ): SnoozeOutcome = lock.withLock { snoozeLocked(alarmId, minutesOverride, dismissIfRefused) }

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

        dismissComingLocked(alarm)
    }

    /**
     * The upcoming-alarm notification's Dismiss, and the row's chip (#16):
     * [dismissUpcoming], but only for the occurrence at [fireAt] and only while
     * it is still to come. A tap that lands after the alarm started ringing, or
     * after it moved, is [DismissOutcome.Stale] and dismisses nothing — the ring
     * screen and its dismiss challenge own a ringing alarm. No challenge is
     * asked before the ring, as in AOSP's Clock: skipping tomorrow's alarm is
     * already one switch away in the editor, unchallenged.
     */
    suspend fun dismissUpcomingOccurrence(alarmId: Long, fireAt: Instant): DismissOutcome = lock.withLock {
        val alarm = alarms.find(alarmId)?.takeIf { it.enabled } ?: run {
            // Its notice, if one is still up, is put right on the way out.
            rescheduleLocked()
            return@withLock DismissOutcome.NotFound
        }
        val now = wallClock.now()
        // Read-only: the resolver's state is discarded, and the reschedule below
        // persists whatever it should. `fireAt > now` because the resolver keeps
        // a just-passed occurrence through the fire grace: one already due is
        // the fire's, not the notice's.
        val defaults = settings.currentDefaults()
        val resolution = AlarmResolver.resolve(
            alarm,
            states.state(alarmId),
            now,
            zones.current(),
            defaults.alarmSilenceAfter,
            holidays = holidays.currentResolver(),
            globalProgram = settings.currentGlobalAlarmProgram(),
        )
        if (resolution.nextFire != fireAt || !UpcomingNotices.isInWindow(fireAt, resolution.source, now)) {
            // Whatever posted the stale notice is put right on the way out.
            rescheduleLocked()
            return@withLock DismissOutcome.Stale
        }
        dismissComingLocked(alarm)
    }

    /**
     * The alarm's time, days or pause were just edited: a skip armed on the
     * old shape of its sequence is re-armed on the new one, so "skip next"
     * still means the next ring — not one the old pause jumped to, an
     * occurrence of the old time, nor one a new pause already silences. A
     * watermark already due is left for the resolver to consume as usual.
     */
    suspend fun onScheduleEdited(alarmId: Long): ScheduledFire? = lock.withLock {
        val state = states.state(alarmId)
        val armed = state.skippedOccurrence
        if (armed != null && armed > wallClock.now()) states.save(state.copy(skippedOccurrence = null))
        rescheduleLocked()
    }

    suspend fun dismiss(alarmId: Long): Unit =
        lock.withLock { closeCycleLocked(alarmId, states.state(alarmId)) }

    /**
     * The user's delete, from the list's swipe or the editor. Returns what an
     * Undo would put back ([AlarmDeletion.snapshot]), or null when there is
     * nothing to put back.
     *
     * On the engine, under its lock, for the same reason as [dismissUpcoming]:
     * a ringing alarm's service and auto-silence backstop are global slots
     * only the engine may touch, and a snoozed alarm's notification would
     * otherwise outlive the row it belongs to. The ring state goes with the row
     * (the foreign key cascades). Non-cancellable, like [restore]: a caller
     * cancelled half-way must not leave the slot registered for a deleted row.
     *
     * [unlessRinging] is the list's delete: a swipe released just as the alarm
     * fired, before the list knew, must not silence it round its dismiss
     * challenge, so it writes nothing and returns null. Checked here, under the
     * lock, because only here is the answer not already stale.
     */
    suspend fun delete(alarmId: Long, unlessRinging: Boolean = false): DeletedAlarm? = lock.withLock {
        withContext(NonCancellable) { deleteLocked(alarmId, unlessRinging) }
    }

    private suspend fun deleteLocked(alarmId: Long, unlessRinging: Boolean): DeletedAlarm? {
        val alarm = alarms.find(alarmId) ?: return null
        val state = states.state(alarmId)
        if (unlessRinging && state.isRinging) return null
        silenceLocked(alarmId, state)
        alarms.delete(alarmId)
        rescheduleLocked()
        return AlarmDeletion.snapshot(alarm, state)
    }

    /**
     * The Undo: the row back under its own id, its ring state with it, and the
     * slot re-resolved, which is what re-registers it with AlarmManager. False
     * when the id is taken, which writes nothing.
     *
     * A snooze comes back with its notification, but only if the resolver
     * still holds it pending once the slot is re-resolved: one that lapsed
     * while the alarm was gone is closed there, like any other.
     *
     * Non-cancellable: a row restored but never rescheduled would be an alarm
     * on the list that AlarmManager does not know about.
     */
    suspend fun restore(deleted: DeletedAlarm): Boolean = lock.withLock {
        withContext(NonCancellable) { restoreLocked(deleted) }
    }

    private suspend fun restoreLocked(deleted: DeletedAlarm): Boolean {
        if (!alarms.restore(deleted.alarm)) return false
        if (deleted.state != AlarmRingState.initial(deleted.alarm.id)) states.save(deleted.state)
        rescheduleLocked()
        states.state(deleted.alarm.id).snoozedUntil?.let { until -> notifier.showSnoozed(deleted.alarm, until) }
        return true
    }

    /** Boot repair (timers + stopwatch), then resume any interrupted ring, then reschedule. */
    suspend fun onBootCompleted(): ScheduledFire? = lock.withLock {
        rebootRepair.repairIfRebooted()
        resumeRingingIfAnyLocked()
        rescheduleLocked()
    }

    /**
     * The backstop is a wall-clock registration, so a clock change moves it. A
     * ring in progress is re-measured first: a clock moved forward past its
     * window closes it, one moved back re-arms it a window from now at most.
     */
    suspend fun onSystemTimeOrZoneChanged(): ScheduledFire? = lock.withLock {
        remeasureRingLocked()
        rescheduleLocked()
    }

    suspend fun onPackageReplaced(): ScheduledFire? = reschedule()

    /** An upcoming-alarm window opened (#16); the reschedule posts its notice. */
    suspend fun onUpcomingWindow(): ScheduledFire? = reschedule()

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

        val defaults = settings.currentDefaults()
        val baseSettings: AlarmSettings = alarm.resolveSettings(defaults)
        val effect = globalEffectForFire(alarm, state.handledOccurrence)
        val resolved = effect.applyTo(alarm, baseSettings)
        val effectiveAlarm = alarm.copy(label = effect.effectiveLabel(alarm))
        RingSession(
            alarm = effectiveAlarm,
            settings = resolved,
            startedAt = since,
            canSnooze = state.snoozeCount < resolved.snoozeLimit,
            volumeButtons = effect.effectiveVolumeButtons(defaults),
            silenceAfterOverride = effect.silenceAfterMinutesOverride?.let { effect.effectiveSilenceAfter(defaults) },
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
            combine(
                settings.defaults.map { it.alarmSilenceAfter }.distinctUntilChanged(),
                settings.globalAlarmProgram,
                ::Pair,
            ),
            holidays.observeResolver(),
            refresh,
        ) { alarms, states, (silenceAfter, globalProgram), holidayResolver, _ ->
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
                        holidays = holidayResolver,
                        globalProgram = globalProgram,
                    )
                    UpcomingAlarm(
                        alarm = alarm,
                        nextFire = resolution.nextFire,
                        source = resolution.source,
                        shiftMinutes = resolution.globalEffect.shiftMinutes,
                        mutedByGlobalRule = resolution.globalEffect.muteOnly,
                        matchedGlobalRules = resolution.globalEffect.matchedRuleNames,
                        globalEffect = resolution.globalEffect,
                        occurrenceDate = resolution.baseDate,
                    )
                }
                .sortedWith(
                    compareBy<UpcomingAlarm, Instant?>(nullsLast()) { it.nextFire }
                        .thenBy { it.alarm.id },
                )
        }

    private suspend fun rescheduleLocked(deferUpcomingTo: MutableList<UpcomingSync>? = null): ScheduledFire? {
        val now = wallClock.now()
        val zone = zones.current()
        val silenceAfter = settings.currentDefaults().alarmSilenceAfter
        val holidayResolver = holidays.currentResolver()
        val globalProgram = settings.currentGlobalAlarmProgram()

        var earliest: Pair<Alarm, AlarmResolution>? = null
        val resolved = mutableListOf<UpcomingAlarm>()
        val pendingSkips = mutableListOf<Instant>()
        for (alarm in alarms.alarms().first()) {
            val state = states.state(alarm.id)
            val resolution = AlarmResolver.resolve(
                alarm,
                state,
                now,
                zone,
                silenceAfter,
                holidays = holidayResolver,
                globalProgram = globalProgram,
            )
            persist(alarm, state, resolution)
            resolved += UpcomingAlarm(
                alarm = alarm,
                nextFire = resolution.nextFire,
                source = resolution.source,
                shiftMinutes = resolution.globalEffect.shiftMinutes,
                mutedByGlobalRule = resolution.globalEffect.muteOnly,
                matchedGlobalRules = resolution.globalEffect.matchedRuleNames,
                globalEffect = resolution.globalEffect,
                occurrenceDate = resolution.baseDate,
            )
            resolution.state.skippedOccurrence?.let { pendingSkips += it }

            val fireAt = resolution.nextFire ?: continue
            val best = earliest
            val isEarlier = best == null ||
                fireAt < best.second.nextFire!! ||
                (fireAt == best.second.nextFire && alarm.id < best.first.id)
            if (isEarlier) earliest = alarm to resolution
        }

        val winner = earliest
        val scheduled = if (winner == null) {
            scheduler.cancelNext()
            null
        } else {
            val fireAt = winner.second.nextFire!!
            val mode = scheduler.scheduleNext(fireAt, winner.first.id)
            ScheduledFire(winner.first.id, fireAt, winner.second.source, mode)
        }
        // After the real registration, never before it.
        val upcoming = UpcomingSync(resolved, pendingSkips)
        if (deferUpcomingTo == null) syncUpcomingLocked(upcoming, now) else deferUpcomingTo += upcoming
        return scheduled
    }

    /**
     * The upcoming-alarm notices and the wake-up for the next window (#16).
     * Every path that moves an alarm — an edit, a delete, a switch, a skip, a
     * snooze, a fire, a boot, a clock or zone change — already ends in
     * [rescheduleLocked], so this is the one place they are kept true.
     *
     * Nothing here may cost an alarm, so a failure is swallowed rather than
     * thrown into whichever entry point is rescheduling.
     */
    private fun syncUpcomingLocked(upcoming: UpcomingSync, now: Instant) {
        runCatching {
            val plan = UpcomingNotices.plan(upcoming.resolved, now, upcoming.pendingSkips)
            notifier.showUpcoming(plan.notices)
            val next = plan.nextCheckAt
            if (next == null) scheduler.cancelUpcomingCheck() else scheduler.scheduleUpcomingCheck(next)
        }
    }

    /**
     * "Dismissing a repeating alarm only prevents the upcoming instance from
     * ringing"; dismissing a single occurrence "effectively disables" it.
     */
    private suspend fun dismissComingLocked(alarm: Alarm): DismissOutcome {
        if (alarm.isRepeating) {
            // Persist the resolution first: an earlier skip that has gone by but
            // not yet been spent in storage would otherwise absorb this one,
            // and the occurrence just dismissed would ring.
            rescheduleLocked()
            alarms.setSkipNextOccurrence(alarm.id, true)
            rescheduleLocked()
            return DismissOutcome.SkippedNext(alarm.id)
        }

        disableOrDeleteLocked(alarm)
        rescheduleLocked()
        return DismissOutcome.Disabled(alarm.id)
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
        // A skip armed on this very occurrence after its fire was already on its
        // way: the user dismissed it in advance (#16), so it must not ring.
        // Only the armed skip, not the handled-occurrence watermark: the
        // resolver deliberately re-arms a handled occurrence that a clock moved
        // backwards has put back in the future, and that one must ring.
        val skipped = !isSnoozeFire && scheduledFor == state.skippedOccurrence
        // Deleted, switched off, skipped, or a PendingIntent so stale the moment
        // has gone: re-resolve the slot and stay quiet.
        if (alarm == null || !alarm.enabled || skipped || now - scheduledFor > lateBy) {
            rescheduleLocked()
            return FireOutcome.Ignored
        }

        val effect = if (!isSnoozeFire) globalEffectForFire(alarm, scheduledFor) else GlobalAlarmEffect.NONE
        // 仅在当日真实到达触发评估时刻时才执行「临时关闭闹钟」写库，绝不在预览或沙盒中误关。
        effect.disableUntilReenabled?.let { ruleName ->
            alarms.disableByGlobalRule(alarmId, ruleName)
            states.save(state.copy(handledOccurrence = scheduledFor, skippedOccurrence = null))
            rescheduleLocked()
            return FireOutcome.Ignored
        }
        // 「仅静音」：记录本次已处理并推进下一次响铃，不发声不振动。
        if (effect.muteOnly) {
            states.save(state.copy(handledOccurrence = scheduledFor, skippedOccurrence = null))
            rescheduleLocked()
            return FireOutcome.Ignored
        }

        // At most one alarm rings, and the newly-firing one takes over. The one
        // it displaces keeps its handled-occurrence watermark, so it does not
        // come back the moment the slot is re-resolved.
        // Its cycle has closed undismissed, so a one-shot alarm is switched off
        // as on every other such close, rather than armed for tomorrow.
        states.ringing()?.takeIf { it.alarmId != alarmId }?.let { other ->
            ring.stopRinging(other.alarmId)
            states.save(other.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0))
            alarms.find(other.alarmId)?.takeIf { !it.isRepeating }?.let { disableOrDeleteLocked(it) }
        }

        // `ringingSince` is cleared too: this fire opens the ring afresh, and a
        // stale value left behind would let the re-resolution below close (and
        // switch off) the very alarm that is about to ring.
        val opened = if (isSnoozeFire) {
            // The cycle is the same one: the count and the watermark carry over.
            state.copy(ringingSince = null, snoozedUntil = null)
        } else {
            state.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0, handledOccurrence = scheduledFor)
        }
        // The watermark is written before anything else can interrupt, and the
        // slot is re-resolved while the alarm is not yet marked as ringing — so
        // it holds this alarm's *next* occurrence rather than nothing at all.
        states.save(opened)
        notifier.clearSnoozed(alarmId)
        // The upcoming notices wait until the ring has started: their binder
        // calls must not stand between the fire and the sound.
        val upcoming = mutableListOf<UpcomingSync>()
        rescheduleLocked(deferUpcomingTo = upcoming)

        val defaults = settings.currentDefaults()
        val fireSilenceAfter = effect.effectiveSilenceAfter(defaults)
        try {
            states.save(states.state(alarmId).copy(ringingSince = now))
            ring.startRinging(alarmId)
            scheduler.scheduleAutoSilence(now + fireSilenceAfter, alarmId)
        } finally {
            upcoming.forEach { syncUpcomingLocked(it, now) }
        }
        return FireOutcome.Ringing(alarmId)
    }

    private suspend fun globalEffectForFire(alarm: Alarm, occurrenceInstant: Instant?): GlobalAlarmEffect {
        val program = settings.currentGlobalAlarmProgram()
        if (!program.enabled || !alarm.useGlobalRules) return GlobalAlarmEffect.NONE
        val zone = zones.current()
        val targetInstant = occurrenceInstant ?: wallClock.now()
        val baseDate = AlarmSchedule.today(targetInstant, zone)
        val holidayResolver = holidays.currentResolver()
        val analyzer = DayStreakAnalyzer(holidayResolver)
        // 若发生跨午夜平移，回溯前一/当天/后一天匹配的触发日以确保拿到原定日 D 的规则效果。
        val candidateDates = listOf(baseDate, baseDate.minusDays(1), baseDate.plusDays(1))
        for (date in candidateDates) {
            val ctx = AlarmEvaluationContext(date = date, alarm = alarm, holidays = holidayResolver, streakAnalyzer = analyzer)
            val eff = GlobalAlarmEvaluator.evaluate(program, ctx, captureTrace = false)
            if (!eff.hasAnyEffect) continue
            val expected = AlarmOccurrences.at(date, alarm.time, zone) + eff.shiftMinutes.minutes
            if (occurrenceInstant == null || kotlin.math.abs((expected - occurrenceInstant).inWholeMinutes) <= 1L) {
                return eff
            }
        }
        return GlobalAlarmEvaluator.evaluate(
            program,
            AlarmEvaluationContext(date = baseDate, alarm = alarm, holidays = holidayResolver, streakAnalyzer = analyzer),
            captureTrace = false,
        )
    }

    private suspend fun snoozeLocked(
        alarmId: Long,
        minutesOverride: Int?,
        dismissIfRefused: Boolean,
    ): SnoozeOutcome {
        val state = states.state(alarmId)
        if (state.ringingSince == null) return SnoozeOutcome.NotRinging
        val alarm = alarms.find(alarmId) ?: return SnoozeOutcome.NotRinging

        val defaults = settings.currentDefaults()
        val effect = globalEffectForFire(alarm, state.handledOccurrence)
        val resolved = effect.applyTo(alarm, alarm.resolveSettings(defaults))
        // A limit of 0 means snoozing is off, not unlimited — and a refused
        // snooze dismisses, so the dismiss path can never strand the user.
        // The one exception is a caller that asked to keep ringing (a blind
        // volume-key press, #18): it is told so and must keep the alarm's own
        // way out on screen.
        if (state.snoozeCount >= resolved.snoozeLimit) {
            if (!dismissIfRefused) return SnoozeOutcome.Refused(alarmId)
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
        val alarm = alarms.find(state.alarmId)?.takeIf { it.enabled } ?: return null
        // Slept through it: leave it to the next resolution to close the cycle.
        if (!rearmIfInsideWindowLocked(state)) return null

        ring.startRinging(alarm.id)
        return alarm.id
    }

    /**
     * The one rule for measuring a ring against "Silence after": still inside
     * the window ⇒ the backstop is (re-)armed at its end and this returns true;
     * run out ⇒ false, and the caller closes or drops it. Measured from when the
     * ring started, so neither a reboot nor a setting change buys it a fresh
     * window.
     *
     * A clock moved back behind that start is re-anchored to now and stored, so
     * a negative age never lingers for a later re-measure to read as "a whole
     * window left": a clock moved back adds at most the time already rung, once.
     */
    private suspend fun rearmIfInsideWindowLocked(state: AlarmRingState): Boolean {
        val stored = state.ringingSince ?: return false
        val now = wallClock.now()
        val since = if (now < stored) {
            states.save(state.copy(ringingSince = now))
            now
        } else {
            stored
        }
        val defaults = settings.currentDefaults()
        val alarm = alarms.find(state.alarmId)
        val silenceAfter = if (alarm != null) {
            globalEffectForFire(alarm, state.handledOccurrence).effectiveSilenceAfter(defaults)
        } else {
            defaults.alarmSilenceAfter
        }
        if (now - since >= silenceAfter) return false
        scheduler.scheduleAutoSilence(since + silenceAfter, state.alarmId)
        return true
    }

    /**
     * Everything the resolver asked to be written, and nothing it did not —
     * plus stopping the sound of a ring it closed, which storage alone cannot do.
     */
    private suspend fun persist(alarm: Alarm, before: AlarmRingState, resolution: AlarmResolution) {
        if (resolution.state != before) states.save(resolution.state)
        // A snooze the resolver dropped (it never fired, or the alarm was
        // switched off) takes its "Snoozed until" notification with it.
        if (before.snoozedUntil != null && resolution.state.snoozedUntil == null) notifier.clearSnoozed(alarm.id)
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
        // Conditional on the stored value still being the one resolved, so an
        // editor that has just picked a new date or pause keeps it.
        val date = alarm.scheduledDate
        if (resolution.clearScheduledDate && date != null) alarms.clearScheduledDate(alarm.id, date)
        val pause = alarm.pause
        if (resolution.clearPause && pause != null) alarms.clearPause(alarm.id, pause)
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
        silenceLocked(alarmId, state)

        val closed = state.copy(ringingSince = null, snoozedUntil = null, snoozeCount = 0)
        if (closed != state) states.save(closed)

        val alarm = alarms.find(alarmId)
        if (alarm != null && !alarm.isRepeating) {
            val zone = zones.current()
            // A one-shot given a *later* date while it was snoozed still has
            // that date to ring on, so this cycle closing does not switch it
            // off (#21). A date on the day that just rang is the one this
            // cycle used, whatever its time now says.
            val ahead = AlarmSchedule.upcomingDate(alarm, wallClock.now(), zone)
            val rangOn = state.handledOccurrence?.let { AlarmSchedule.today(it, zone) }
            if (ahead == null || (rangOn != null && !ahead.isAfter(rangOn))) {
                disableOrDeleteLocked(alarm)
                // The date was spent on this ring: an alarm switched back on
                // later is a plain one-shot, not "Scheduled for" a past day.
                alarm.scheduledDate?.let { alarms.clearScheduledDate(alarm.id, it) }
            }
        }
        rescheduleLocked()
    }

    /**
     * Everything audible or visible an alarm's cycle holds: the ring service and
     * its backstop if it is the one ringing, and its snooze notification. The
     * one teardown, for closing a cycle and for deleting the alarm.
     */
    private fun silenceLocked(alarmId: Long, state: AlarmRingState) {
        if (state.ringingSince != null) {
            ring.stopRinging(alarmId)
            scheduler.cancelAutoSilence()
        }
        notifier.clearSnoozed(alarmId)
    }
}

/** What one reschedule pass hands the upcoming-alarm sync (#16). */
private class UpcomingSync(
    val resolved: List<UpcomingAlarm>,
    /** Armed skips' watermarks, so a check can spend each one on time. */
    val pendingSkips: List<Instant>,
)
