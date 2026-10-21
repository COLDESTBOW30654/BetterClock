package de.jeanlucmakiola.clockula.timer.receiver

import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.receiver.HiltBroadcastReceiver
import de.jeanlucmakiola.clockula.ring.HandoffWakeLock
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The single expiry slot arriving. It carries no timer id: the fire is an
 * idempotent sweep that marks everything due and writes nothing when nothing
 * is (D5), so a late delivery and an early one are both safe.
 */
@AndroidEntryPoint
class TimerExpiryReceiver : HiltBroadcastReceiver() {

    @Inject
    lateinit var engine: TimerEngine

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        HandoffWakeLock.acquire(context, "clockula:timer-expiry")
        val pendingResult = goAsync()
        scope.launch {
            try {
                engine.onExpiryDue()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
