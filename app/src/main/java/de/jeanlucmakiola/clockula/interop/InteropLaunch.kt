package de.jeanlucmakiola.clockula.interop

import android.content.Context
import android.content.Intent
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.domain.interop.InteropOutcome
import de.jeanlucmakiola.clockula.domain.interop.InteropSurface
import de.jeanlucmakiola.clockula.timer.TimerIntents

/** What an outcome asks `MainActivity` to show, if anything (M9 D1). */
object InteropLaunch {
    /** The internal action an outcome asks MainActivity for. Null for [InteropOutcome.Done]. */
    fun actionFor(outcome: InteropOutcome): String? = when (outcome) {
        // `SKIP_UI` means "bypass any intermediate UI", and opening the app
        // because somebody aimed garbage at an exported activity would be a
        // free way to take over the user's screen (D24, D25).
        InteropOutcome.Done -> null
        is InteropOutcome.Show -> when (outcome.surface) {
            InteropSurface.ALARMS -> AlarmIntents.ACTION_SHOW_ALARMS
            InteropSurface.TIMERS -> TimerIntents.ACTION_SHOW_TIMERS
        }
        is InteropOutcome.OpenAlarmEditor -> InteropIntents.ACTION_OPEN_ALARM_EDITOR
        InteropOutcome.ComposeTimer -> InteropIntents.ACTION_COMPOSE_TIMER
        is InteropOutcome.ChooseAlarmToDismiss -> InteropIntents.ACTION_CHOOSE_ALARM_TO_DISMISS
    }

    /**
     * Android-side: the whole Intent, or null when nothing should be shown.
     *
     * `MainActivity` is `singleTop`, so `NEW_TASK` brings an existing task
     * forward and `onNewIntent` replays the request — the write has already
     * happened, and what travels here is navigation and nothing else (D1).
     */
    fun intentFor(context: Context, outcome: InteropOutcome): Intent? {
        val action = actionFor(outcome) ?: return null
        return Intent(context, MainActivity::class.java).apply {
            setAction(action)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (outcome is InteropOutcome.OpenAlarmEditor) {
                putExtra(InteropIntents.EXTRA_ALARM_ID, outcome.alarmId)
            }
            if (outcome is InteropOutcome.ChooseAlarmToDismiss) {
                putExtra(InteropIntents.EXTRA_ALARM_IDS, outcome.alarmIds.toLongArray())
            }
        }
    }
}
