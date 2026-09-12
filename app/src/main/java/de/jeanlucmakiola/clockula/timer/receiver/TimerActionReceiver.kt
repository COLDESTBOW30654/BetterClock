package de.jeanlucmakiola.clockula.timer.receiver

import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.receiver.HiltBroadcastReceiver
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The notification's buttons. A broadcast and not a service start, because a
 * background foreground-service start can be refused and a broadcast cannot —
 * and not an activity, because a control should not have to open the app (D16).
 *
 * Nothing is carried across but the timer id; the engine reads the world from
 * storage, and every verb is guarded by the state it makes sense for, so a
 * stale button is a silent no-op.
 */
@AndroidEntryPoint
class TimerActionReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: TimerEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val timerId = intent.getLongExtra(TimerIntents.EXTRA_TIMER_ID, 0L)
        val action = intent.action ?: return
        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    TimerIntents.ACTION_PAUSE -> engine.pause(timerId)
                    TimerIntents.ACTION_RESUME -> engine.start(timerId)
                    TimerIntents.ACTION_RESET -> engine.reset(timerId)
                    TimerIntents.ACTION_ADD_TIME -> engine.addTime(timerId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
