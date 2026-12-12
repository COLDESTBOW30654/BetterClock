package de.jeanlucmakiola.clockula.alarm.android

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.alarm.AlarmScheduler
import de.jeanlucmakiola.clockula.alarm.receiver.AlarmFireReceiver
import de.jeanlucmakiola.clockula.domain.alarm.ScheduleMode
import de.jeanlucmakiola.clockula.domain.alarm.SchedulingPolicy
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Three AlarmManager slots, deliberately separate. The user's next alarm goes
 * through `setAlarmClock`, which is the only variant that populates
 * `getNextAlarmClock()` — the status-bar icon and the lockscreen line. The
 * auto-silence backstop goes through its own PendingIntent, so an internal
 * housekeeping time can never overwrite what the system shows the user. The
 * upcoming-alarm check (#16) is the third, on its own PendingIntent for the
 * same reason.
 *
 * Translation only: which mode to use is [SchedulingPolicy]'s decision.
 */
@Singleton
class AndroidAlarmScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilities: AlarmCapabilities,
) : AlarmScheduler {

    private val manager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun scheduleNext(fireAt: Instant, alarmId: Long): ScheduleMode {
        val at = fireAt.toEpochMilliseconds()
        val fire = firePendingIntent(alarmId, fireAt)
        val mode = SchedulingPolicy.modeFor(capabilities.snapshot().canScheduleExactAlarms)

        if (mode == ScheduleMode.EXACT_ALARM_CLOCK) {
            val scheduled = runCatching {
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, showPendingIntent()), fire)
            }.isSuccess
            // The permission can go away between the snapshot and the call. Late
            // is survivable; silent is not.
            if (scheduled) return ScheduleMode.EXACT_ALARM_CLOCK
        }

        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire)
        return ScheduleMode.INEXACT_FALLBACK
    }

    override fun cancelNext() = manager.cancel(firePendingIntent(alarmId = 0L, fireAt = null))

    override fun scheduleAutoSilence(at: Instant, alarmId: Long) {
        val pendingIntent = autoSilencePendingIntent(alarmId)
        val millis = at.toEpochMilliseconds()
        val exact = runCatching {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
        }.isSuccess
        if (!exact) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
    }

    override fun cancelAutoSilence() = manager.cancel(autoSilencePendingIntent(alarmId = 0L))

    /**
     * Exact where allowed, so the notice is up when its window opens; inexact
     * otherwise, since a late notice costs nothing an alarm needs. Never
     * `setAlarmClock`, and wrapped whole: nothing about the notice may throw
     * into the engine's reschedule (#16).
     */
    override fun scheduleUpcomingCheck(at: Instant) {
        val pendingIntent = upcomingCheckPendingIntent()
        val millis = at.toEpochMilliseconds()
        runCatching {
            val exact = runCatching {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
            }.isSuccess
            if (!exact) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
        }
    }

    override fun cancelUpcomingCheck() {
        runCatching { manager.cancel(upcomingCheckPendingIntent()) }
    }

    override fun systemNextAlarm(): Instant? =
        manager.nextAlarmClock?.let { Instant.fromEpochMilliseconds(it.triggerTime) }

    override fun systemNextAlarmOwnerPackage(): String? = manager.nextAlarmClock?.showIntent?.creatorPackage

    /**
     * One request code per slot, so the cancel below finds the same PendingIntent
     * the schedule above created — the extras are updated, never matched on.
     */
    private fun firePendingIntent(alarmId: Long, fireAt: Instant?): PendingIntent = PendingIntent.getBroadcast(
        context,
        AlarmIntents.REQUEST_FIRE,
        Intent(context, AlarmFireReceiver::class.java).apply {
            action = AlarmIntents.ACTION_FIRE
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmIntents.EXTRA_FIRE_AT, fireAt?.toEpochMilliseconds() ?: 0L)
        },
        PENDING_INTENT_FLAGS,
    )

    private fun autoSilencePendingIntent(alarmId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        AlarmIntents.REQUEST_AUTO_SILENCE,
        Intent(context, AlarmFireReceiver::class.java).apply {
            action = AlarmIntents.ACTION_AUTO_SILENCE
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
        },
        PENDING_INTENT_FLAGS,
    )

    private fun upcomingCheckPendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        AlarmIntents.REQUEST_UPCOMING_CHECK,
        Intent(context, AlarmFireReceiver::class.java).apply {
            action = AlarmIntents.ACTION_UPCOMING_CHECK
        },
        PENDING_INTENT_FLAGS,
    )

    /**
     * What the system opens when the user taps the status-bar alarm icon or the
     * lockscreen's next-alarm line: the **alarms list**, which is what "show me
     * my next alarm" means. It pointed at the ring screen until M9, so tapping
     * it opened a ring screen for an alarm that was not ringing, which resolved
     * to `Finished` and closed itself (M9 D21). `MainActivity` is `singleTop`,
     * so an existing task is brought forward and `onNewIntent` selects the tab.
     */
    private fun showPendingIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        AlarmIntents.REQUEST_SHOW,
        Intent(context, MainActivity::class.java).apply {
            action = AlarmIntents.ACTION_SHOW_ALARMS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
        PENDING_INTENT_FLAGS,
    )

    private companion object {
        const val PENDING_INTENT_FLAGS: Int =
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
