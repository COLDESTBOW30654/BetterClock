package de.jeanlucmakiola.clockula.stopwatch.receiver

import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.receiver.HiltBroadcastReceiver
import de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The stopwatch notification's buttons. A broadcast and not a service start,
 * because a background foreground-service start can be refused and a broadcast
 * cannot — and not an activity, because a control should not have to open the
 * app (D16).
 *
 * Nothing is carried at all: there is exactly one stopwatch, so a button has
 * nothing to identify. Every verb is guarded by the state it makes sense for,
 * so a button pressed against a stale notification is a silent no-op and the
 * notification is re-posted from the truth afterwards.
 */
@AndroidEntryPoint
class StopwatchActionReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: StopwatchEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val action = intent.action ?: return
        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    StopwatchIntents.ACTION_LAP -> engine.lap()
                    StopwatchIntents.ACTION_PAUSE -> engine.pause()
                    StopwatchIntents.ACTION_RESUME -> engine.start()
                    StopwatchIntents.ACTION_RESET -> engine.reset()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
