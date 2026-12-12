package de.jeanlucmakiola.clockula.bedtime

import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSchedule
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The bedtime schedule (issue #1), orchestrated the way the other engines
 * orchestrate theirs: plain Kotlin, the platform behind three seams.
 *
 * It owns one AlarmManager slot, armed for the schedule's next event (the
 * reminder, bedtime, or the wake time), and one Do Not Disturb rule, which it
 * creates while the schedule is on and Clockula has Do Not Disturb access,
 * and removes when the schedule is turned off. Every entry point is an
 * idempotent pass over "where does the schedule stand right now", so a late,
 * missed or repeated fire settles into the right state.
 *
 * It never touches an alarm: the rule lets alarms through, and its slot is
 * its own.
 */
@Singleton
class BedtimeEngine @Inject constructor(
    private val settings: SettingsPrefs,
    private val scheduler: BedtimeScheduler,
    private val mode: BedtimeMode,
    private val notifier: BedtimeNotifier,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
) {

    private val lock = Mutex()

    val bedtime: Flow<BedtimeSettings> = settings.bedtime

    /**
     * A change made on the bedtime screen: stored, then applied at once. The
     * rule is rewritten when a field it carries changed. When the schedule
     * or the rule changed, the mode is switched to what it says now, so
     * turning bedtime on at 23:30 for a 23:00 bedtime starts it straight away
     * (and a rewritten rule cannot be left off if the platform reset its
     * state); a reminder edit leaves a mode switched by hand alone.
     */
    suspend fun update(transform: (BedtimeSettings) -> BedtimeSettings) = lock.withLock {
        val previous = settings.currentBedtime()
        val updated = transform(previous)
        settings.setBedtime(updated)
        val refreshRule = previous.ruleFields() != updated.ruleFields()
        apply(
            updated,
            refreshRule = refreshRule,
            force = refreshRule || previous.scheduleFields() != updated.scheduleFields(),
        )
    }

    /**
     * Everything that can invalidate the slot or the rule: app launch (a
     * force stop clears the slot), a reboot, an app update, a clock or zone
     * change, and Do Not Disturb access changing (a restore has
     * [resyncAfterRestore]). The mode
     * is only switched when the schedule crossed a boundary since Clockula
     * last switched it, so a mode the user turned on or off by hand stays
     * that way until the next bedtime or wake-up. [refreshRule] also rewrites
     * the rule and re-asserts the mode's state.
     */
    suspend fun resync(refreshRule: Boolean = false) = lock.withLock {
        apply(settings.currentBedtime(), refreshRule = refreshRule, force = refreshRule)
    }

    /**
     * The slot arriving: the mode follows any boundary crossed, a due
     * reminder is posted, and the next event is armed. A reminder fire alone
     * crosses no boundary, so it leaves the mode as it is.
     */
    suspend fun onSlotFired() = lock.withLock {
        val current = settings.currentBedtime()
        val now = wallClock.now()
        val zone = zones.current()
        apply(current, refreshRule = false, force = false, now = now, zone = zone)
        BedtimeSchedule.dueReminder(current, now, zone)?.let { window ->
            // What is actually left: a late fire must not promise the full lead.
            val minutesLeft = ceil((window.start - now) / 1.minutes).toInt().coerceAtLeast(1)
            notifier.showReminder(window.start, minutesLeft)
        }
    }

    /** Whether Clockula may change Do Not Disturb, for the screen's onboarding row. */
    fun hasAccess(): Boolean = mode.hasAccess()

    val supportsEffects: Boolean get() = mode.supportsEffects

    fun ruleId(): String? = mode.ruleId()

    /**
     * One pass, over one reading of the clock: the mode's state and the next
     * slot must agree about which side of a boundary "now" is on.
     */
    private suspend fun apply(
        current: BedtimeSettings,
        refreshRule: Boolean,
        force: Boolean,
        now: Instant = wallClock.now(),
        zone: ZoneId = zones.current(),
    ) {
        if (!current.enabled) {
            // Already off and cleaned up: nothing to do, which keeps every
            // launch and boot of a user who never turned bedtime on cheap.
            if (!force && !refreshRule && !settings.bedtimeAppliedActive() &&
                (!mode.hasAccess() || mode.ruleId() == null)
            ) {
                scheduler.cancel()
                return
            }
            notifier.cancelReminder()
            // Removing the rule ends the mode if it is on. Without access there
            // is nothing Clockula may remove; revoking access in Settings
            // already removed the rule.
            val removed = !mode.hasAccess() || mode.uninstall()
            if (removed) {
                settings.setBedtimeAppliedActive(false)
                scheduler.cancel()
            } else {
                // Refused: keep the slot as the retry, so the mode cannot stay
                // on until some unrelated launch or reboot happens along.
                scheduler.schedule(now + RETRY_AFTER, urgent = false)
            }
            return
        }
        val window = BedtimeSchedule.activeWindow(current, now, zone)
        val next = BedtimeSchedule.nextEvent(current, now, zone)
        // Anything below may throw or be refused; the slot is armed whatever
        // happens, and pulled in to a retry when the mode is not where it
        // should be.
        var retry = true
        try {
            // A reminder that no longer points at a coming bedtime (it started,
            // or the schedule changed under it) is stale.
            if (BedtimeSchedule.dueReminder(current, now, zone) == null) notifier.cancelReminder()
            retry = mode.hasAccess() && !syncMode(current, active = window != null, refreshRule, force)
        } finally {
            arm(next, now, retry = retry, urgent = window != null && next == window.end)
        }
    }

    /**
     * Brings the rule and its state in line; false when something is still
     * owed. Only what the system accepted is recorded as applied. A refused
     * rewrite or state change is remembered as owed and forced by every pass
     * until it lands, so a refusal neither hides the next real boundary nor
     * rests on the one caller that asked.
     */
    private suspend fun syncMode(current: BedtimeSettings, active: Boolean, refreshRule: Boolean, force: Boolean): Boolean {
        val stale = refreshRule || settings.bedtimeRuleStale()
        val outcome = mode.install(current, refresh = stale)
        if (stale) settings.setBedtimeRuleStale(outcome == InstallOutcome.FAILED)
        // A rule that was just (re)created or rewritten may start off
        // (Android 10 to 14 clear the condition on an update), so it is
        // switched regardless of what was last applied.
        val reset = outcome == InstallOutcome.CREATED || outcome == InstallOutcome.UPDATED
        val owed = settings.bedtimeStateOwed()
        var stateOk = true
        if (force || reset || owed || active != settings.bedtimeAppliedActive()) {
            stateOk = mode.setActive(active)
            if (stateOk) settings.setBedtimeAppliedActive(active)
            if (stateOk != !owed) settings.setBedtimeStateOwed(!stateOk)
        }
        return outcome != InstallOutcome.FAILED && stateOk
    }

    /**
     * The next event, or sooner as a retry. Only the wake-up boundary, which
     * ends the mode, is [urgent]: one allow-while-idle fire a night, so the
     * mode cannot linger into the morning behind a doze deferral.
     */
    private fun arm(next: Instant?, now: Instant, retry: Boolean, urgent: Boolean) {
        val retryAt = now + RETRY_AFTER
        when {
            retry && (next == null || retryAt < next) -> scheduler.schedule(retryAt, urgent = false)
            next != null -> scheduler.schedule(next, urgent = urgent)
            else -> scheduler.cancel()
        }
    }

    /**
     * After a backup restore: the same field comparison an edit makes, against
     * what was stored before, so restoring the same schedule (or one that only
     * differs in its reminder) leaves a hand-switched mode alone.
     */
    suspend fun resyncAfterRestore(previous: BedtimeSettings) = lock.withLock {
        val current = settings.currentBedtime()
        val refreshRule = previous.ruleFields() != current.ruleFields()
        apply(current, refreshRule = refreshRule, force = refreshRule || previous.scheduleFields() != current.scheduleFields())
    }

    private companion object {
        val RETRY_AFTER = 15.minutes
    }

    /** What the system rule is built from; the reminder is not part of it. */
    private fun BedtimeSettings.ruleFields() = listOf(enabled, bedtime, wakeTime, effects)

    /** What decides whether the mode should be on right now. */
    private fun BedtimeSettings.scheduleFields() = listOf(enabled, bedtime, wakeTime, days)
}
