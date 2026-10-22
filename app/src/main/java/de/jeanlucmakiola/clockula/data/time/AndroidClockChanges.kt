package de.jeanlucmakiola.clockula.data.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.domain.time.ClockChanges
import de.jeanlucmakiola.clockula.domain.time.HourFormat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

/**
 * `TIME_SET` and `TIMEZONE_CHANGED`, through a receiver registered for as
 * long as the flow is collected — a readout on screen, never the manifest's
 * `SystemEventReceiver`, which repairs the alarm schedule and has no business
 * waking a screen that is not there.
 */
class AndroidClockChanges @Inject constructor(
    @ApplicationContext private val context: Context,
) : ClockChanges {

    override fun changes(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        // Not exported: both are protected system broadcasts, which reach an
        // unexported receiver anyway, and nothing else should be able to.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }
}

/** `DateFormat.is24HourFormat`: the user's choice, else the locale's. */
class AndroidHourFormat @Inject constructor(
    @ApplicationContext private val context: Context,
) : HourFormat {
    override fun is24Hour(): Boolean = DateFormat.is24HourFormat(context)
}
