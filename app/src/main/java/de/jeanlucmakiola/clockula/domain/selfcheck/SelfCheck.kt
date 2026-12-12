package de.jeanlucmakiola.clockula.domain.selfcheck

import kotlin.time.Instant

/**
 * The device-observable facts the self-check evaluates — everything
 * [SelfCheck.evaluate] needs and nothing it has to go fetch itself, so the
 * rules below are pure and unit-testable without touching Android
 * (`docs/PLAN.md` §4). [ownPackageName] is this app's own package, read once
 * by the Android reader rather than hardcoded here, so [nextAlarm]'s
 * ownership comparison stays a plain string match.
 */
data class DeviceState(
    val sdkInt: Int,
    val canScheduleExactAlarms: Boolean,
    val notificationsEnabled: Boolean,
    val alarmChannelBlocked: Boolean,
    val canUseFullScreenIntent: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val backgroundRestricted: Boolean,
    /** `NotificationManager.getCurrentInterruptionFilter()`, read as-is — see [SelfCheck.dnd]. */
    val interruptionFilter: Int,
    val alarmStreamVolume: Int,
    val alarmStreamMaxVolume: Int,
    val manufacturer: String,
    val ownPackageName: String,
    /** `AlarmManager.getNextAlarmClock()`, as the *system* sees it. */
    val systemNextAlarm: Instant?,
    /** The package that scheduled [systemNextAlarm], from its show intent's creator. Null if unknown. */
    val systemNextAlarmOwnerPackage: String?,
    /** What Clockula itself last computed as its own earliest fire. */
    val expectedNextFire: Instant?,
)

enum class CheckStatus { OK, WARN, PROBLEM }

enum class SelfCheckId {
    EXACT_ALARM,
    NOTIFICATIONS,
    ALARM_CHANNEL,
    FULL_SCREEN_INTENT,
    BATTERY_OPTIMIZATION,
    BACKGROUND_RESTRICTED,
    DND,
    ALARM_VOLUME,
    OEM_KILLER,
    NEXT_ALARM,
}

/**
 * A deep-link target for a check's "Fix" action — an identifier only; the
 * actual `Intent` is built in `ui/`, which is the one layer allowed to know
 * what an `Intent` is.
 */
sealed interface SelfCheckFix {
    data object OpenExactAlarmSettings : SelfCheckFix
    data object OpenAppNotificationSettings : SelfCheckFix
    data object OpenAlarmChannelSettings : SelfCheckFix
    data object OpenFullScreenIntentSettings : SelfCheckFix
    data object OpenBatteryOptimizationSettings : SelfCheckFix
    data object OpenAppDetailsSettings : SelfCheckFix
    data object OpenZenSettings : SelfCheckFix
    data object OpenSoundSettings : SelfCheckFix
    data class OpenOemKillerPage(val manufacturerSlug: String) : SelfCheckFix
}

data class CheckResult(val id: SelfCheckId, val status: CheckStatus, val fix: SelfCheckFix?)

/**
 * The "why might my alarm not ring?" rule table (`docs/PLAN.md` §4). Each row
 * is independent, reads only [DeviceState] and writes nothing; a caller
 * renders [evaluate]'s list in declaration order. A row that does not apply
 * on the current [DeviceState.sdkInt] (or has nothing to report) is left out
 * of the list entirely rather than shown as a false OK.
 */
object SelfCheck {

    /**
     * Manufacturers whose stock OEM app-killer is documented (dontkillmyapp.com)
     * to aggressively kill background alarms. Informational only — Clockula
     * cannot detect the killer itself, only name the device it ships on.
     */
    private val AGGRESSIVE_OEMS: Set<String> = setOf(
        "xiaomi", "huawei", "honor", "oneplus", "oppo", "vivo", "asus", "samsung",
    )

    private const val INTERRUPTION_FILTER_NONE = 3

    fun evaluate(state: DeviceState): List<CheckResult> = listOfNotNull(
        exactAlarm(state),
        notifications(state),
        alarmChannel(state),
        fullScreenIntent(state),
        batteryOptimization(state),
        backgroundRestricted(state),
        dnd(state),
        alarmVolume(state),
        oemKiller(state),
        nextAlarm(state),
    )

    /** Below API 31 the permission does not exist (`AndroidAlarmCapabilities`), so there is nothing to check. */
    private fun exactAlarm(state: DeviceState): CheckResult? {
        if (state.sdkInt < 31) return null
        return CheckResult(
            SelfCheckId.EXACT_ALARM,
            if (state.canScheduleExactAlarms) CheckStatus.OK else CheckStatus.PROBLEM,
            if (state.canScheduleExactAlarms) null else SelfCheckFix.OpenExactAlarmSettings,
        )
    }

    /**
     * The ring notification's audio belongs to the foreground service, not the
     * notification (`RingNotifications`), so a denial costs only the screen
     * surface, never the alarm itself — a warning, not a failure.
     */
    private fun notifications(state: DeviceState) = CheckResult(
        SelfCheckId.NOTIFICATIONS,
        if (state.notificationsEnabled) CheckStatus.OK else CheckStatus.WARN,
        if (state.notificationsEnabled) null else SelfCheckFix.OpenAppNotificationSettings,
    )

    private fun alarmChannel(state: DeviceState) = CheckResult(
        SelfCheckId.ALARM_CHANNEL,
        if (state.alarmChannelBlocked) CheckStatus.WARN else CheckStatus.OK,
        if (state.alarmChannelBlocked) SelfCheckFix.OpenAlarmChannelSettings else null,
    )

    /** Below API 34 there is no full-screen-intent permission to check. */
    private fun fullScreenIntent(state: DeviceState): CheckResult? {
        if (state.sdkInt < 34) return null
        // Denied degrades to a heads-up notification that still sounds — a
        // worse presentation, never silence (`docs/PLAN.md` §4) — so this
        // warns rather than fails.
        return CheckResult(
            SelfCheckId.FULL_SCREEN_INTENT,
            if (state.canUseFullScreenIntent) CheckStatus.OK else CheckStatus.WARN,
            if (state.canUseFullScreenIntent) null else SelfCheckFix.OpenFullScreenIntentSettings,
        )
    }

    /** `setAlarmClock` is already doze-exempt (`docs/PLAN.md` §4), so this can only help further — never a failure. */
    private fun batteryOptimization(state: DeviceState) = CheckResult(
        SelfCheckId.BATTERY_OPTIMIZATION,
        if (state.ignoringBatteryOptimizations) CheckStatus.OK else CheckStatus.WARN,
        if (state.ignoringBatteryOptimizations) null else SelfCheckFix.OpenBatteryOptimizationSettings,
    )

    private fun backgroundRestricted(state: DeviceState) = CheckResult(
        SelfCheckId.BACKGROUND_RESTRICTED,
        if (state.backgroundRestricted) CheckStatus.PROBLEM else CheckStatus.OK,
        if (state.backgroundRestricted) SelfCheckFix.OpenAppDetailsSettings else null,
    )

    /**
     * Only total silence (`INTERRUPTION_FILTER_NONE`) is treated as blocking
     * alarms: Priority and Alarms-only modes leave the system's own alarm
     * exemption in effect. The check never changes DND itself — it only
     * reports what the user already has (`docs/PLAN.md` §4). The opt-in
     * bedtime mode does change it, with a rule that always allows alarms.
     */
    private fun dnd(state: DeviceState): CheckResult {
        val blocked = state.interruptionFilter == INTERRUPTION_FILTER_NONE
        return CheckResult(
            SelfCheckId.DND,
            if (blocked) CheckStatus.PROBLEM else CheckStatus.OK,
            if (blocked) SelfCheckFix.OpenZenSettings else null,
        )
    }

    private fun alarmVolume(state: DeviceState): CheckResult {
        val silent = state.alarmStreamVolume <= 0
        return CheckResult(
            SelfCheckId.ALARM_VOLUME,
            if (silent) CheckStatus.PROBLEM else CheckStatus.OK,
            if (silent) SelfCheckFix.OpenSoundSettings else null,
        )
    }

    /** Informational only: Clockula cannot detect an OEM killer, only name the device it runs on. */
    private fun oemKiller(state: DeviceState): CheckResult? {
        val slug = state.manufacturer.trim().lowercase()
        if (slug !in AGGRESSIVE_OEMS) return null
        return CheckResult(SelfCheckId.OEM_KILLER, CheckStatus.WARN, SelfCheckFix.OpenOemKillerPage(slug))
    }

    /**
     * Compares Clockula's own computed next fire against what the system
     * actually has registered. The system reports only the earliest alarm
     * clock of *any* app, so another app's alarm at or before Clockula's hides
     * Clockula's registration rather than disproving it, and is not a problem.
     * No alarm scheduled is not a problem either. A missing registration, our
     * own at the wrong time, or anything later than our next fire all mean the
     * registration this app made is not the one the system will honour.
     */
    private fun nextAlarm(state: DeviceState): CheckResult {
        val expected = state.expectedNextFire
        val system = state.systemNextAlarm
        val owner = state.systemNextAlarmOwnerPackage
        val ok = when {
            expected == null -> true
            system == null -> false
            system == expected -> true
            system > expected -> false
            // Earlier than ours: someone else's, unless the owner is confirmed as us.
            else -> owner != state.ownPackageName
        }
        return CheckResult(
            SelfCheckId.NEXT_ALARM,
            if (ok) CheckStatus.OK else CheckStatus.PROBLEM,
            if (ok) null else SelfCheckFix.OpenAppDetailsSettings,
        )
    }
}
