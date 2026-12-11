package de.jeanlucmakiola.clockula.alarm.receiver

import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.data.storage.DeviceStorage
import de.jeanlucmakiola.floret.di.ApplicationScope
import de.jeanlucmakiola.floret.ring.RingWakeLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Instant
import javax.inject.Inject

/**
 * The AlarmManager slots arriving: the fire, the backstop and the upcoming
 * check. Thin by design: every decision the engine could make is the
 * engine's, so the receiver only unpacks and dispatches.
 */
@AndroidEntryPoint
class AlarmFireReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        // Hilt's injection happens in super.onReceive(); nothing above may touch
        // an injected field.
        super.onReceive(context, intent)

        // Direct-boot aware (#37). Storage that has not moved yet cannot
        // hold anything scheduled since the reboot, so there is nothing to do.
        if (!DeviceStorage.prepare(context)) return

        val alarmId = intent.getLongExtra(AlarmIntents.EXTRA_ALARM_ID, 0L)
        val action = intent.action ?: return
        if (action == AlarmIntents.ACTION_FIRE) RingWakeLock.handOff(context, "clockula:alarm-fire")
        val pendingResult = goAsync()
        scope.launch {
            try {
                when (action) {
                    AlarmIntents.ACTION_FIRE -> engine.onFire(
                        alarmId = alarmId,
                        // The instant the PendingIntent carried, not `now`: a fire
                        // delivered late must still name the occurrence it is for.
                        scheduledFor = Instant.fromEpochMilliseconds(
                            intent.getLongExtra(AlarmIntents.EXTRA_FIRE_AT, 0L),
                        ),
                    )

                    AlarmIntents.ACTION_AUTO_SILENCE -> engine.onAutoSilence(alarmId)

                    AlarmIntents.ACTION_UPCOMING_CHECK -> engine.onUpcomingWindow()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
