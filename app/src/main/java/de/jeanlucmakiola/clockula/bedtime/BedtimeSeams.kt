package de.jeanlucmakiola.clockula.bedtime

import de.jeanlucmakiola.clockula.domain.bedtime.BedtimeSettings
import kotlin.time.Instant

/**
 * The AlarmManager seam: one slot of its own, on its own receiver and request
 * code, so nothing bedtime does can replace or cancel an alarm's or a timer's
 * registration.
 */
interface BedtimeScheduler {
    /**
     * [urgent] is the one event a night that may draw on the platform's
     * allow-while-idle ration: the wake-up that ends the mode.
     */
    fun schedule(at: Instant, urgent: Boolean)

    fun cancel()
}

/**
 * The Do Not Disturb seam: Clockula's one automatic zen rule (a "mode" on
 * Android 15 and later). Every call is a no-op without Do Not Disturb access,
 * and none of them throws: a failure here must never stop the slot from being
 * rescheduled.
 */
interface BedtimeMode {
    /** Whether the user granted Do Not Disturb access ("Special app access"). */
    fun hasAccess(): Boolean

    /** Whether the mode can carry screen effects (Android 15 and later). */
    val supportsEffects: Boolean

    /**
     * Creates the rule when it is missing. [refresh] also rewrites an existing
     * one from [settings]; otherwise an existing rule is left exactly as it is.
     */
    fun install(settings: BedtimeSettings, refresh: Boolean): InstallOutcome

    /** Turns the mode on or off; false when there is no rule or the system refused. */
    fun setActive(active: Boolean): Boolean

    /** Removes the rule, which also ends it if it is on; false when the system refused. */
    fun uninstall(): Boolean

    /** The rule's id, for a deep link into the system's settings; null when there is none. */
    fun ruleId(): String?
}

/** What [BedtimeMode.install] did. */
enum class InstallOutcome { UNCHANGED, CREATED, UPDATED, FAILED }

/** The reminder notification. */
interface BedtimeNotifier {
    fun showReminder(start: Instant, minutesBefore: Int)

    fun cancelReminder()
}
