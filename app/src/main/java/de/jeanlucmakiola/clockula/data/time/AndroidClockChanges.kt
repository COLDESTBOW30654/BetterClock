package de.jeanlucmakiola.clockula.data.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.domain.time.ClockChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * `TIME_SET`, `TIMEZONE_CHANGED` and `SCREEN_ON`, through a receiver that is
 * registered only while somebody collects. The first two already have their
 * manifest receiver (`SystemEventReceiver`) for the alarm engine; this one is
 * for a readout. `SCREEN_ON` cannot be declared in the manifest at all, and is
 * here because a `delay` on the main looper does not count deep sleep: a
 * readout left subscribed through a sleep would otherwise wake stale.
 */
@Singleton
class AndroidClockChanges @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ClockChanges {

    override fun changes(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                // The process's cached default zone is reset by a separate
                // one-way call that can land after this broadcast; resetting it
                // here too (as ActivityThread does) means the rebuild this
                // triggers reads the new zone, not the old one.
                if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) TimeZone.setDefault(null)
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        // Protected system broadcasts still arrive at a non-exported receiver,
        // and nothing else on the device gets to poke the tab.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }
}
