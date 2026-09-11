package de.jeanlucmakiola.clockula.alarm.receiver

import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The notification's Snooze and Dismiss buttons. */
@AndroidEntryPoint
class AlarmActionReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val alarmId = intent.getLongExtra(AlarmIntents.EXTRA_ALARM_ID, 0L)
        val action = intent.action ?: return
        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    AlarmIntents.ACTION_SNOOZE -> engine.snooze(alarmId)
                    AlarmIntents.ACTION_DISMISS -> engine.dismiss(alarmId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
