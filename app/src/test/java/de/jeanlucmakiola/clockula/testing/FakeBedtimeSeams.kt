package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.bedtime.BedtimeMode
import de.jeanlucmakiola.clockula.bedtime.BedtimeNotifier
import de.jeanlucmakiola.clockula.bedtime.BedtimeScheduler
import de.jeanlucmakiola.clockula.bedtime.InstallOutcome
import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import kotlin.time.Instant

/** The bedtime slot: the instant it is armed for, or null when it is not. */
class FakeBedtimeScheduler : BedtimeScheduler {
    var armedAt: Instant? = null
        private set
    var urgent: Boolean = false
        private set

    override fun schedule(at: Instant, urgent: Boolean) {
        armedAt = at
        this.urgent = urgent
    }

    override fun cancel() {
        armedAt = null
        urgent = false
    }
}

/**
 * The Do Not Disturb rule as the platform would hold it: at most one, with its
 * last-written settings and whether its condition is true. Without [access],
 * every write is a no-op, as `AndroidBedtimeMode`'s guarded calls are.
 */
class FakeBedtimeMode(
    var access: Boolean = true,
    override val supportsEffects: Boolean = true,
) : BedtimeMode {
    /** The settings the rule was last written from; null when there is no rule. */
    var rule: BedtimeSettings? = null
    var on: Boolean = false
    var refreshes: Int = 0
        private set

    override fun hasAccess(): Boolean = access

    /** The system refusing a rewrite or a state change. */
    var refuseUpdate: Boolean = false
    var refuseState: Boolean = false

    override fun install(settings: BedtimeSettings, refresh: Boolean): InstallOutcome {
        if (!access) return InstallOutcome.FAILED
        if (rule == null) {
            rule = settings
            // A new rule starts off, as the platform's does.
            on = false
            return InstallOutcome.CREATED
        }
        if (!refresh) return InstallOutcome.UNCHANGED
        if (refuseUpdate) return InstallOutcome.FAILED
        rule = settings
        refreshes++
        return InstallOutcome.UPDATED
    }

    override fun setActive(active: Boolean): Boolean {
        if (!access || rule == null || refuseState) return false
        on = active
        return true
    }

    /** The system refusing `removeAutomaticZenRule`, as an OEM build might. */
    var refuseRemoval: Boolean = false

    override fun uninstall(): Boolean {
        if (!access || refuseRemoval) return false
        rule = null
        on = false
        return true
    }

    override fun ruleId(): String? = if (access && rule != null) "rule" else null
}

class FakeBedtimeNotifier : BedtimeNotifier {
    /** Each reminder posted, as (window start, minutes before). */
    val reminders: MutableList<Pair<Instant, Int>> = mutableListOf()
    var showing: Boolean = false
        private set

    override fun showReminder(start: Instant, minutesBefore: Int) {
        reminders += start to minutesBefore
        showing = true
    }

    override fun cancelReminder() {
        showing = false
    }
}
