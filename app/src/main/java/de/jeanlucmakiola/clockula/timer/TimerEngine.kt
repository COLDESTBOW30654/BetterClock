package de.jeanlucmakiola.clockula.timer

import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRingStateStore
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.snapshotAt
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.timer.TimerDeletion
import de.jeanlucmakiola.clockula.domain.timer.TimerExpiry
import de.jeanlucmakiola.clockula.domain.timer.TimerNotificationPolicy
import de.jeanlucmakiola.clockula.domain.timer.TimerNotificationState
import de.jeanlucmakiola.clockula.domain.timer.TimerReadings
import de.jeanlucmakiola.clockula.domain.timer.TimerRing
import de.jeanlucmakiola.clockula.domain.timer.TimerRingDecision
import de.jeanlucmakiola.clockula.domain.timer.TimerRingPolicy
import de.jeanlucmakiola.clockula.system.RebootRepair
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** What the service must currently be doing. Everything in it came from a pure policy (D15). */
data class TimerServiceState(
    /** Null ⇒ nothing is active ⇒ the service stops itself. */
    val notification: TimerNotificationState?,
    val ring: TimerRingDecision,
    /** Until the earliest running timer expires. Null when none is running. */
    val expiresIn: Duration?,
    /** Until the ring session auto-silences. Null unless it is sounding. */
    val silenceIn: Duration?,
)

/**
 * The timers' analogue of `AlarmEngine`: plain Kotlin, no `android.*` import
 * ever, reaching the platform through three seams it does not implement. It
 * owns every write the pure policies ask for, and every public entry point is
 * serialised on one non-reentrant `Mutex` (D1, D2, D15).
 *
 * It is not driven by a Flow, for the same reason the alarm engine is not:
 * resolution writes state, so an engine that resynced on every repository
 * emission would re-trigger itself on its own writes. [resync] is called
 * explicitly — from the app class, the two receivers, the service and the two
 * ViewModels, which is to say from threads that know nothing about each other.
 *
 * The two engines never call each other. The only thing they share is the
 * question "is an alarm ringing right now", behind [AlarmRingStatus] (D9).
 */
@Singleton
class TimerEngine @Inject constructor(
    private val timers: TimerRepository,
    private val settings: SettingsPrefs,
    private val ringState: TimerRingStateStore,
    private val scheduler: TimerScheduler,
    private val service: TimerServiceHandle,
    private val alarmRing: AlarmRingStatus,
    private val rebootRepair: RebootRepair,
    private val elapsed: ElapsedRealtimeClock,
    private val wall: WallClock,
) {
    /**
     * A `Mutex` is not reentrant, so exactly one layer takes it: the public
     * entry points below. Every private `…Locked` body assumes it is held.
     */
    private val lock = Mutex()

    /** Sweep what is due, re-register the earliest deadline, match the service to "anything active". */
    suspend fun resync(): Duration? = lock.withLock { resyncLocked() }

    /** Stop the current service and slot while a backup replaces its rows. */
    suspend fun suspendForImport(): Unit = lock.withLock {
        scheduler.cancelExpiry()
        service.sync(false)
    }

    /**
     * The slot arriving. The sweep is idempotent and carries no id (D5): a fire
     * delivered late expires everything that came due while it was delayed, and
     * one delivered early — or for a timer the user has since stopped — finds
     * nothing due and writes nothing. The anchors *are* the watermark.
     */
    suspend fun onExpiryDue(): List<Long> = lock.withLock {
        val due = sweepLocked()
        registerLocked()
        due
    }

    /** The reboot repair (idempotent within a boot), then a resync. */
    suspend fun onBootCompleted(): Duration? = lock.withLock {
        // The boot-id gate makes the second call of a boot a no-op, so neither
        // engine depends on the other's ordering — one line for one fewer
        // invisible coupling (D21). The repair runs *before* the timers are
        // read, so the slot is registered from the repaired anchors and a timer
        // the repair expired rings.
        rebootRepair.repairIfRebooted()
        resyncLocked()
    }

    /**
     * A clock or zone change. Nothing is rescheduled — the expiry slot is on the
     * elapsed-realtime base, so a `TIME_SET` cannot move it (D4) — but every
     * running row's wall-clock fallback has just been invalidated, and that
     * value is both the notification's chronometer base (D19) and the reboot
     * fallback. Re-anchoring it is the only write; the monotonic anchors are
     * the ones that must not move.
     */
    suspend fun onSystemTimeOrZoneChanged(): Duration? = lock.withLock {
        timers.reanchorWallClocks()
        resyncLocked()
    }

    /** Everything the service must do, with the session anchor persisted if it changed (D15). */
    suspend fun serviceState(alreadyAlerted: Boolean): TimerServiceState =
        lock.withLock { serviceStateLocked(alreadyAlerted) }

    /**
     * Writes the timers' "Silence after". A session that has already run out of
     * the old window is recorded as lapsed first — even when no service pass was
     * there to see it go — so raising the setting cannot start it sounding
     * again. Not cancellable, so the write never lands without that record.
     */
    suspend fun setTimerSilenceAfter(minutes: Int): Unit = withContext(NonCancellable) {
        lock.withLock {
            val anchor = ringState.current()
            val now = wall.now()
            if (anchor != null && TimerRingPolicy.isLapsed(anchor, now, settings.currentDefaults().timerSilenceAfter)) {
                ringState.set(TimerRingPolicy.lapsedAnchor(anchor, now))
            }
            settings.setTimerSilenceAfterMinutes(minutes)
        }
    }

    /** Starts IDLE/EXPIRED from the configured duration, resumes PAUSED. No-op when RUNNING. */
    suspend fun start(timerId: Long): Unit = lock.withLock {
        val timer = timers.find(timerId) ?: return@withLock
        if (timer.state == TimerState.RUNNING) return@withLock
        timers.start(timerId)
        resyncLocked()
    }

    /** No-op unless RUNNING. */
    suspend fun pause(timerId: Long): Unit = lock.withLock {
        // Guarded by the state it makes sense for, because the id can be stale:
        // the notification was built before the user changed something, and a
        // mismatch must be a silent no-op rather than a surprise write (D16).
        val timer = timers.find(timerId) ?: return@withLock
        if (timer.state != TimerState.RUNNING) return@withLock
        timers.pause(timerId)
        resyncLocked()
    }

    /**
     * The card's Stop (#36): [reset], returning the row as it was so an Undo
     * can put it back, or null when there is nothing to undo — an idle timer,
     * or a finished one, whose Stop is the dismissal of its ring.
     */
    suspend fun stop(timerId: Long): Timer? = lock.withLock {
        val timer = timers.find(timerId) ?: return@withLock null
        val finished = timer.snapshotAt(elapsed.elapsedRealtime(), wall.now()).hasExpired
        if (!resetLocked(timerId)) return@withLock null
        resyncLocked()
        timer.takeUnless { finished }
    }

    /**
     * The Undo after [stop]: the row back exactly as it was. Its anchors are
     * on the monotonic clock, so a running timer has kept counting meanwhile,
     * and one whose end has passed rings, as it would have had it never been
     * stopped. Non-cancellable, like [restore].
     */
    suspend fun undoStop(timer: Timer): Unit = lock.withLock {
        withContext(NonCancellable) {
            timers.putBack(timer)
            resyncLocked()
        }
    }

    /** Back to IDLE at the configured duration; closes the ring session. No-op when already IDLE. */
    suspend fun reset(timerId: Long): Unit = lock.withLock {
        if (!resetLocked(timerId)) return@withLock
        resyncLocked()
    }

    /**
     * Resets (or deletes, when transient) every timer that reads as EXPIRED.
     * Ids in list order (M9 D16).
     *
     * A "stop all" the *UI* deliberately does not offer: that rule was about a
     * thumb on a ring, where silently resetting both destroys the information
     * "which one finished". An app saying "dismiss all expired timers" has
     * stated exactly which information it is discarding (M9 D17).
     */
    suspend fun dismissAllExpired(): List<Long> = lock.withLock {
        val expired = expiredIdsLocked()
        if (expired.isEmpty()) return@withLock expired
        for (id in expired) resetLocked(id)
        resyncLocked()
        expired
    }

    /**
     * Resets [timerId] iff it reads as EXPIRED. A no-op `false` otherwise (M9 D16):
     * dismissing a running countdown because a caller referenced it would
     * destroy a measurement.
     */
    suspend fun dismissExpired(timerId: Long): Boolean = lock.withLock {
        if (timerId !in expiredIdsLocked()) return@withLock false
        resetLocked(timerId)
        resyncLocked()
        true
    }

    /** D12. No-op when IDLE. */
    suspend fun addTime(timerId: Long, extra: Duration = TimerRing.ADD_TIME): Unit = lock.withLock {
        val timer = timers.find(timerId) ?: return@withLock
        if (timer.state == TimerState.IDLE) return@withLock
        timers.addTime(timerId, extra)
        resyncLocked()
    }

    /**
     * Deletes, then resyncs — so a *ringing* timer cannot be deleted into a
     * stuck ring (D2). It is on the engine and not on a ViewModel-plus-resync
     * path deliberately: the wrong call should be impossible to write.
     *
     * Returns what an Undo would put back ([TimerDeletion.snapshot]), or null
     * when there is nothing to put back. Non-cancellable, like [restore]: a
     * caller cancelled half-way must not leave the slot or the service behind.
     */
    suspend fun delete(timerId: Long): Timer? = lock.withLock {
        withContext(NonCancellable) {
            val timer = timers.find(timerId)
            timers.delete(timerId)
            resyncLocked()
            timer?.let { TimerDeletion.snapshot(it, elapsed.elapsedRealtime(), wall.now()) }
        }
    }

    /**
     * The Undo: the row back under its own id, then the same resync every verb
     * ends with, which hands the expiry slot and the service the restored timer.
     * False when the id is taken, which writes nothing.
     */
    suspend fun restore(timer: Timer): Boolean = lock.withLock {
        withContext(NonCancellable) {
            if (!timers.restore(timer)) return@withContext false
            resyncLocked()
            true
        }
    }

    /**
     * One timer back to IDLE — or **deleted**, when the contract asked for a
     * transient one: stop/reset *is* a timer's dismissal in Clockula's
     * vocabulary, so there is no second concept to invent (M9 D10). False when
     * there was nothing to do, so the caller can skip the resync.
     */
    private suspend fun resetLocked(timerId: Long): Boolean {
        val timer = timers.find(timerId) ?: return false
        if (timer.state == TimerState.IDLE) return false
        if (timer.deleteAfterUse) timers.delete(timerId) else timers.reset(timerId)
        return true
    }

    /** Every timer that *reads* EXPIRED, in the app's one subject order. */
    private suspend fun expiredIdsLocked(): List<Long> {
        val rows = timers.timers().first()
        val readings = TimerReadings.active(rows, elapsed.elapsedRealtime(), wall.now())
        return TimerReadings.expired(readings).map { it.timer.id }
    }

    /**
     * The one pass every verb ends with: mark what is due, hand the single slot
     * the next earliest deadline, and match the service to "anything active".
     * Returns the deadline the slot now holds.
     */
    private suspend fun resyncLocked(): Duration? {
        sweepLocked()
        return registerLocked()
    }

    /** The half of [resyncLocked] that writes no row: the slot, the service, the session. */
    private suspend fun registerLocked(): Duration? {
        val rows = timers.timers().first()
        val now = elapsed.elapsedRealtime()
        val wallNow = wall.now()

        val deadline = TimerExpiry.nextDeadline(rows, now, wallNow)
        if (deadline == null) scheduler.cancelExpiry() else scheduler.scheduleExpiry(deadline)

        // The live pill's predicate, not "running": dropping the notification on
        // pause would leave a user who paused from the shade with no way to
        // resume without opening the app (D6). One "active" predicate in the
        // whole app.
        val active = TimerReadings.active(rows, now, wallNow)
        // The session closes when the expired set returns to empty — not when
        // the list does: a "+1 min" that resumes the timer that was ringing has
        // acknowledged it, and a second still-expired timer keeps the session's
        // one window (D10, D12).
        if (TimerReadings.expired(active).isEmpty()) closeSessionLocked()
        service.sync(active.isNotEmpty())

        return deadline
    }

    /** Every timer whose snapshot has reached zero, marked EXPIRED in one pass. */
    private suspend fun sweepLocked(): List<Long> {
        val due = TimerExpiry.dueIds(
            timers.timers().first(),
            elapsed.elapsedRealtime(),
            wall.now(),
        )
        if (due.isEmpty()) return due
        for (id in due) timers.markExpired(id)
        dropLapsedSessionLocked()
        return due
    }

    /**
     * A timer reaching zero is an **event**, and `due` is only ever non-empty on
     * the transition — so this runs exactly once per expiry.
     *
     * A session's window is inherited by a timer expiring *inside* it (D10), but
     * a window that has already run out belongs to timers the user chose to
     * leave EXPIRED (D11): a timer expiring after it must not be born
     * auto-silenced. Dropping the lapsed anchor lets the next pass open a fresh
     * session, which is also what re-arms the notification's one heads-up.
     */
    private suspend fun dropLapsedSessionLocked() {
        val anchor = ringState.current() ?: return
        val window = settings.currentDefaults().timerSilenceAfter
        if (TimerRingPolicy.isLapsed(anchor, wall.now(), window)) ringState.set(null)
    }

    private suspend fun serviceStateLocked(alreadyAlerted: Boolean): TimerServiceState {
        val rows = timers.timers().first()
        val now = elapsed.elapsedRealtime()
        val wallNow = wall.now()

        val active = TimerReadings.active(rows, now, wallNow)
        val outcome = TimerRingPolicy.decide(
            expired = TimerReadings.expired(active),
            defaults = settings.currentDefaults(),
            alarmIsRinging = alarmRing.currentlyRinging(),
            soundingSince = ringState.current(),
            now = wallNow,
        )
        // The engine owns the write; the service is an actuator. Written only
        // when it changed, so three reads of an unchanged session cost one
        // transaction (D15).
        persistSessionLocked(outcome.soundingSince)

        val sounding = outcome.decision as? TimerRingDecision.Sound
        return TimerServiceState(
            notification = TimerNotificationPolicy.stateFor(
                active,
                alreadyAlerted,
                ringSuppressed = outcome.decision is TimerRingDecision.Suppressed,
            ),
            ring = outcome.decision,
            // Floored, so a rounding error cannot spin the service's loop (D20).
            expiresIn = TimerExpiry.nextDeadline(rows, now, wallNow)
                ?.let { (it - now).coerceAtLeast(TimerRing.WAKE_FLOOR) },
            silenceIn = sounding?.let { (it.silenceAt - wallNow).coerceAtLeast(TimerRing.WAKE_FLOOR) },
        )
    }

    /** The session closes when the expired set returns to empty (D10). */
    private suspend fun closeSessionLocked() = persistSessionLocked(null)

    private suspend fun persistSessionLocked(soundingSince: Instant?) {
        if (ringState.current() != soundingSince) ringState.set(soundingSince)
    }
}
