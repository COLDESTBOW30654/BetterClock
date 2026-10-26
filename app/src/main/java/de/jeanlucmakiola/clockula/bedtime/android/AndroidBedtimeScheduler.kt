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
 *
 * Only the wake-up that ends the mode is allow-while-idle, so Do Not Disturb
 * cannot linger hours into the morning behind a doze deferral. That is one
 * such fire a night, well within the per-app ration the timer's expiry slot
 * also uses (alarms themselves use `setAlarmClock`, which is not rationed).
 * Bedtime's start, the reminder and retries are exact but doze-deferrable:
 * a late start in a dozing, untouched phone costs nothing. It is its own
 * PendingIntent (its own receiver, action and request code), so arming or
 * cancelling it can never touch an alarm's or a timer's registration.
 */
@Singleton
class AndroidBedtimeScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BedtimeScheduler {

    private val manager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(at: Instant, urgent: Boolean) {
        val millis = at.toEpochMilliseconds()
        val pendingIntent = slotPendingIntent()
        if (urgent) {
            val exact = runCatching {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
            }.isSuccess
            if (!exact) runCatching { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent) }
            return
        }
        val exact = runCatching { manager.setExact(AlarmManager.RTC_WAKEUP, millis, pendingIntent) }.isSuccess
        // Guarded too: bedtime losing its slot is survivable, a crash in the
        // receiver's process is not.
        // A bounded window rather than `set`, whose slack grows with the
        // distance to the trigger and could end an 8-hour night hours late.
        if (!exact) {
            runCatching { manager.setWindow(AlarmManager.RTC_WAKEUP, millis, FALLBACK_WINDOW_MILLIS, pendingIntent) }
        }
    }

    override fun cancel() = manager.cancel(slotPendingIntent())

    private companion object {
        /** The platform's own minimum window from Android 12 on. */
        const val FALLBACK_WINDOW_MILLIS = 10 * 60_000L
    }

    private fun slotPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        BedtimeIntents.REQUEST_SLOT,
        Intent(context, BedtimeReceiver::class.java).setAction(BedtimeIntents.ACTION_SLOT),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
