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
import javax.inject.Singleton

/**
 * `TIME_SET` and `TIMEZONE_CHANGED`, through a receiver that is registered
 * only while somebody collects. Both already have their manifest receiver
 * (`SystemEventReceiver`) for the alarm engine; this one is for a readout on
 * screen, which must not wait out its cadence to show either.
 */
@Singleton
class AndroidClockChanges @Inject constructor(
    @param:ApplicationContext private val context: Context,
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
        // Protected system broadcasts still arrive at a non-exported receiver,
        // and nothing else on the device gets to poke the tab.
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
