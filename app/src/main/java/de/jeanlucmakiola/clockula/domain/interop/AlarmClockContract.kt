package de.jeanlucmakiola.clockula.domain.interop

/**
 * The platform's `android.provider.AlarmClock` vocabulary, spelled as literals
 * so pure code can name it without an Android import. This file is the **only**
 * place these strings may appear in `src/main` (M9 D27, D28); an instrumentation
 * test asserts each equals the real platform constant.
 */
object AlarmClockContract {
    const val ACTION_SET_ALARM: String = "android.intent.action.SET_ALARM"
    const val ACTION_SET_TIMER: String = "android.intent.action.SET_TIMER"
    const val ACTION_SHOW_ALARMS: String = "android.intent.action.SHOW_ALARMS"
    const val ACTION_SHOW_TIMERS: String = "android.intent.action.SHOW_TIMERS"
    const val ACTION_DISMISS_ALARM: String = "android.intent.action.DISMISS_ALARM"
    const val ACTION_DISMISS_TIMER: String = "android.intent.action.DISMISS_TIMER"
    const val ACTION_SNOOZE_ALARM: String = "android.intent.action.SNOOZE_ALARM"

    const val EXTRA_HOUR: String = "android.intent.extra.alarm.HOUR"
    const val EXTRA_MINUTES: String = "android.intent.extra.alarm.MINUTES"
    const val EXTRA_MESSAGE: String = "android.intent.extra.alarm.MESSAGE"
    const val EXTRA_DAYS: String = "android.intent.extra.alarm.DAYS"
    const val EXTRA_RINGTONE: String = "android.intent.extra.alarm.RINGTONE"
    const val EXTRA_VIBRATE: String = "android.intent.extra.alarm.VIBRATE"
    const val EXTRA_SKIP_UI: String = "android.intent.extra.alarm.SKIP_UI"
    const val EXTRA_LENGTH: String = "android.intent.extra.alarm.LENGTH"
    const val EXTRA_IS_PM: String = "android.intent.extra.alarm.IS_PM"
    const val EXTRA_ALARM_SEARCH_MODE: String = "android.intent.extra.alarm.SEARCH_MODE"
    const val EXTRA_ALARM_SNOOZE_DURATION: String = "android.intent.extra.alarm.SNOOZE_DURATION"

    const val SEARCH_MODE_TIME: String = "android.time"
    const val SEARCH_MODE_NEXT: String = "android.next"
    const val SEARCH_MODE_ALL: String = "android.all"
    const val SEARCH_MODE_LABEL: String = "android.label"

    const val VALUE_RINGTONE_SILENT: String = "silent"

    /** The permission a *caller* must hold; declared on the door, never requested. */
    const val PERMISSION_SET_ALARM: String = "com.android.alarm.permission.SET_ALARM"

    /** Every action the app answers, in the order the manifest lists them. */
    val ACTIONS: List<String> = listOf(
        ACTION_SET_ALARM,
        ACTION_SET_TIMER,
        ACTION_SHOW_ALARMS,
        ACTION_SHOW_TIMERS,
        ACTION_DISMISS_ALARM,
        ACTION_DISMISS_TIMER,
        ACTION_SNOOZE_ALARM,
    )

    /** Every extra key the reader lifts out of a Bundle. */
    val EXTRA_KEYS: List<String> = listOf(
        EXTRA_HOUR,
        EXTRA_MINUTES,
        EXTRA_MESSAGE,
        EXTRA_DAYS,
        EXTRA_RINGTONE,
        EXTRA_VIBRATE,
        EXTRA_SKIP_UI,
        EXTRA_LENGTH,
        EXTRA_IS_PM,
        EXTRA_ALARM_SEARCH_MODE,
        EXTRA_ALARM_SNOOZE_DURATION,
    )
}
