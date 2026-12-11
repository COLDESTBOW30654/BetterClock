package de.jeanlucmakiola.clockula.alarm.receiver

import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.alarm.ring.UpcomingNotifications
import de.jeanlucmakiola.clockula.data.storage.DeviceStorage
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Instant
import javax.inject.Inject

/** The notifications' Snooze and Dismiss buttons, the upcoming notice's included. */
@AndroidEntryPoint
class AlarmActionReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        // Direct-boot aware (#37). Storage that has not moved yet cannot
        // hold anything scheduled since the reboot, so there is nothing to do.
        if (!DeviceStorage.prepare(context)) return

        val alarmId = intent.getLongExtra(AlarmIntents.EXTRA_ALARM_ID, 0L)
        val action = intent.action ?: return
        if (action == AlarmIntents.ACTION_UPCOMING_SWIPED) {
            // Bookkeeping only: the alarm itself is untouched.
            UpcomingNotifications.recordSwiped(context, alarmId, intent.getLongExtra(AlarmIntents.EXTRA_FIRE_AT, 0L))
            return
        }
        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    AlarmIntents.ACTION_SNOOZE -> engine.snooze(alarmId)
                    AlarmIntents.ACTION_DISMISS -> engine.dismiss(alarmId)
                    AlarmIntents.ACTION_DISMISS_UPCOMING -> engine.dismissUpcomingOccurrence(
                        alarmId = alarmId,
                        fireAt = Instant.fromEpochMilliseconds(intent.getLongExtra(AlarmIntents.EXTRA_FIRE_AT, 0L)),
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
