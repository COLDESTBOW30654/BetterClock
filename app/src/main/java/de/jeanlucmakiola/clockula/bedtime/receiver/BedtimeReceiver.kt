package de.jeanlucmakiola.clockula.bedtime.receiver

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.receiver.HiltBroadcastReceiver
import de.jeanlucmakiola.clockula.bedtime.BedtimeEngine
import de.jeanlucmakiola.clockula.bedtime.BedtimeIntents
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The bedtime slot arriving, and Do Not Disturb access changing. The second
 * is sent by the system to this package only, so an unexported receiver gets
 * it: granting access creates the rule at once, and revoking it leaves the
 * slot running for the reminder (Settings removes the rule itself when the
 * user revokes access there).
 */
@AndroidEntryPoint
class BedtimeReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: BedtimeEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        val action = intent.action ?: return
        val pendingResult = goAsync()
        scope.launch {
            try {
                // Guarded: a platform refusal here must not crash the process,
                // which is the process an alarm may be about to ring in.
                runCatching {
                    when (action) {
                        BedtimeIntents.ACTION_SLOT -> engine.onSlotFired()
                        NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED ->
                            engine.resync(refreshRule = true)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
