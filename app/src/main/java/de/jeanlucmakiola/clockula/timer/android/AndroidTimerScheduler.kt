package de.jeanlucmakiola.clockula.timer.android

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.timer.TimerScheduler
import de.jeanlucmakiola.clockula.timer.receiver.TimerExpiryReceiver
import kotlin.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One slot, on the `ELAPSED_REALTIME_WAKEUP` base — the clock a timer is
 * anchored on, so a `TIME_SET` cannot warp a running timer's expiry (D4).
 * A timer never populates `getNextAlarmClock()`: that slot draws the status-bar
 * alarm icon and the lockscreen line, and it belongs to the user's next *alarm*.
 *
 * Two branches only, in the shape the alarm's auto-silence backstop already
 * uses: late is survivable, silent is not, so there is no third.
 */
@Singleton
class AndroidTimerScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : TimerScheduler {

    private val manager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun scheduleExpiry(at: Duration) {
        // Milliseconds since boot, the same base `SystemClock.elapsedRealtime()`
        // reports and the same one the row's anchor holds.
        val millis = at.inWholeMilliseconds
        val pendingIntent = expiryPendingIntent()
        val exact = runCatching {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, millis, pendingIntent)
        }.isSuccess
        if (!exact) {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, millis, pendingIntent)
        }
    }

    override fun cancelExpiry() = manager.cancel(expiryPendingIntent())

    /**
     * One request code, because there is one slot for every timer and the fire
     * is an idempotent sweep carrying no id (D5) — so the cancel above finds
     * exactly the PendingIntent the schedule created.
     */
    private fun expiryPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        TimerIntents.REQUEST_EXPIRY,
        Intent(context, TimerExpiryReceiver::class.java).setAction(TimerIntents.ACTION_EXPIRY),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
