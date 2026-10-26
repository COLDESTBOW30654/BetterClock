package de.jeanlucmakiola.clockula.bedtime.receiver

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
 * The bedtime slot arriving. Do Not Disturb access changing is not heard
 * here: the platform delivers `ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED`
 * to runtime-registered receivers only, so the bedtime screen re-reads access
 * on every `ON_RESUME` instead, and any later pass picks a grant up.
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
                if (action == BedtimeIntents.ACTION_SLOT) runCatching { engine.onSlotFired() }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
