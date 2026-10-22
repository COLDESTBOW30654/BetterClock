package de.jeanlucmakiola.clockula.bedtime.android

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.bedtime.BedtimeIntents
import de.jeanlucmakiola.clockula.bedtime.BedtimeScheduler
import de.jeanlucmakiola.clockula.bedtime.receiver.BedtimeReceiver
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One wall-clock slot for the schedule's next event. Never `setAlarmClock`:
 * that slot is the status bar's "next alarm", and bedtime is not an alarm.
 * Exact while idle where the platform allows it, the same two branches the
 * timer's slot uses: a wake-up time that ends the mode an hour late, after a
 * doze maintenance window, is the failure this avoids. It is its own
 * PendingIntent (its own receiver, action and request code), so arming or
 * cancelling it can never touch an alarm's or a timer's registration.
 */
@Singleton
class AndroidBedtimeScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BedtimeScheduler {

    private val manager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(at: Instant) {
        val millis = at.toEpochMilliseconds()
        val pendingIntent = slotPendingIntent()
        val exact = runCatching {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
        }.isSuccess
        // Guarded too: bedtime losing its slot is survivable, a crash in the
        // receiver's process is not.
        if (!exact) runCatching { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent) }
    }

    override fun cancel() = manager.cancel(slotPendingIntent())

    private fun slotPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        BedtimeIntents.REQUEST_SLOT,
        Intent(context, BedtimeReceiver::class.java).setAction(BedtimeIntents.ACTION_SLOT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
