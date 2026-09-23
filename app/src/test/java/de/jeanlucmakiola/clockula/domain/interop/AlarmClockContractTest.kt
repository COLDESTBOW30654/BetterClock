package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.interop.InteropIntents
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.timer.TimerIntents
import org.junit.jupiter.api.Test

/**
 * The platform's vocabulary, frozen. These strings are the whole contract with
 * every other app on the device: one typo and an Assistant's alarm silently
 * goes to Google Clock instead. An instrumentation test proves each equals the
 * real `android.provider.AlarmClock` constant; this one proves they never drift.
 */
class AlarmClockContractTest {

    @Test
    fun `the seven action strings are the platform's own`() {
        val actions = listOf(
            AlarmClockContract.ACTION_SET_ALARM,
            AlarmClockContract.ACTION_SET_TIMER,
            AlarmClockContract.ACTION_SHOW_ALARMS,
            AlarmClockContract.ACTION_SHOW_TIMERS,
            AlarmClockContract.ACTION_DISMISS_ALARM,
            AlarmClockContract.ACTION_DISMISS_TIMER,
            AlarmClockContract.ACTION_SNOOZE_ALARM,
        )

        assertThat(actions).containsExactly(
            "android.intent.action.SET_ALARM",
            "android.intent.action.SET_TIMER",
            "android.intent.action.SHOW_ALARMS",
            "android.intent.action.SHOW_TIMERS",
            "android.intent.action.DISMISS_ALARM",
            "android.intent.action.DISMISS_TIMER",
            "android.intent.action.SNOOZE_ALARM",
        ).inOrder()
    }

    @Test
    fun `the eleven extra keys are the platform's own`() {
        val extras = listOf(
            AlarmClockContract.EXTRA_HOUR,
            AlarmClockContract.EXTRA_MINUTES,
            AlarmClockContract.EXTRA_MESSAGE,
            AlarmClockContract.EXTRA_DAYS,
            AlarmClockContract.EXTRA_RINGTONE,
            AlarmClockContract.EXTRA_VIBRATE,
            AlarmClockContract.EXTRA_SKIP_UI,
            AlarmClockContract.EXTRA_LENGTH,
            AlarmClockContract.EXTRA_IS_PM,
            AlarmClockContract.EXTRA_ALARM_SEARCH_MODE,
            AlarmClockContract.EXTRA_ALARM_SNOOZE_DURATION,
        )

        assertThat(extras).containsExactly(
            "android.intent.extra.alarm.HOUR",
            "android.intent.extra.alarm.MINUTES",
            "android.intent.extra.alarm.MESSAGE",
            "android.intent.extra.alarm.DAYS",
            "android.intent.extra.alarm.RINGTONE",
            "android.intent.extra.alarm.VIBRATE",
            "android.intent.extra.alarm.SKIP_UI",
            "android.intent.extra.alarm.LENGTH",
            "android.intent.extra.alarm.IS_PM",
            "android.intent.extra.alarm.SEARCH_MODE",
            "android.intent.extra.alarm.SNOOZE_DURATION",
        ).inOrder()
    }

    @Test
    fun `the four search modes are the platform's own`() {
        val modes = listOf(
            AlarmClockContract.SEARCH_MODE_TIME,
            AlarmClockContract.SEARCH_MODE_NEXT,
            AlarmClockContract.SEARCH_MODE_ALL,
            AlarmClockContract.SEARCH_MODE_LABEL,
        )

        assertThat(modes).containsExactly("android.time", "android.next", "android.all", "android.label")
            .inOrder()
    }

    @Test
    fun `the silent sentinel and the caller's permission are spelled exactly`() {
        val values = listOf(
            AlarmClockContract.VALUE_RINGTONE_SILENT,
            AlarmClockContract.PERMISSION_SET_ALARM,
        )

        assertThat(values).containsExactly("silent", "com.android.alarm.permission.SET_ALARM").inOrder()
    }

    @Test
    fun `the two published lists are complete and hold no duplicate`() {
        val actions = AlarmClockContract.ACTIONS
        val extras = AlarmClockContract.EXTRA_KEYS

        assertThat(actions).hasSize(7)
        assertThat(actions).containsNoDuplicates()
        assertThat(extras).hasSize(11)
        assertThat(extras).containsNoDuplicates()
    }

    @Test
    fun `the platform's vocabulary never collides with one of ours`() {
        val ours = listOf(
            AlarmIntents.ACTION_FIRE,
            AlarmIntents.ACTION_AUTO_SILENCE,
            AlarmIntents.ACTION_SNOOZE,
            AlarmIntents.ACTION_DISMISS,
            AlarmIntents.ACTION_SHOW_ALARMS,
            TimerIntents.ACTION_EXPIRY,
            TimerIntents.ACTION_PAUSE,
            TimerIntents.ACTION_RESUME,
            TimerIntents.ACTION_RESET,
            TimerIntents.ACTION_ADD_TIME,
            TimerIntents.ACTION_SHOW_TIMERS,
            TimerIntents.ACTION_SERVICE_STOP,
            StopwatchIntents.ACTION_LAP,
            StopwatchIntents.ACTION_PAUSE,
            StopwatchIntents.ACTION_RESUME,
            StopwatchIntents.ACTION_RESET,
            StopwatchIntents.ACTION_SHOW_STOPWATCH,
            StopwatchIntents.ACTION_SERVICE_STOP,
        ) + InteropIntents.ACTIONS

        assertThat(AlarmClockContract.ACTIONS.intersect(ours.toSet())).isEmpty()
    }
}
