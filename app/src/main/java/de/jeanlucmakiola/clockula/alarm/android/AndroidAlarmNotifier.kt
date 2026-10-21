package de.jeanlucmakiola.clockula.alarm.android

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmNotifier
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.alarm.ring.UpcomingNotifications
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotice
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The snoozed and upcoming notifications — the surfaces the engine posts
 * directly. A denied notification permission costs the user these lines and
 * nothing else: the snooze itself is a row in `alarm_states` and an
 * AlarmManager registration, and the upcoming Dismiss is also on the alarm row.
 */
@Singleton
class AndroidAlarmNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AlarmNotifier {

    private val notifications = NotificationManagerCompat.from(context)

    override fun showSnoozed(alarm: Alarm, until: Instant) {
        // POST_NOTIFICATIONS is a runtime permission from API 33; below it, it is
        // not one. Denied, the user loses this line and keeps the alarm.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        runCatching {
            notifications.notify(
                RingNotifications.snoozedNotificationId(alarm.id),
                RingNotifications.snoozed(context, alarm, until),
            )
        }
    }

    override fun clearSnoozed(alarmId: Long) {
        notifications.cancel(RingNotifications.snoozedNotificationId(alarmId))
    }

    /**
     * The notices already posted for the occurrences still wanted, as
     * `id@fireAt` keys. Persisted, because every process start reschedules: a
     * notice the user swiped away must stay gone across a restart, and only a
     * notice this code cancelled itself (the alarm left its window) may come
     * back. The engine calls this under its lock, so it needs none of its own.
     */
    private val record by lazy { context.getSharedPreferences(RECORD_FILE, Context.MODE_PRIVATE) }

    /** What this process last posted, per alarm, so an unchanged notice is not re-sent. */
    private val lastPosted = mutableMapOf<Long, UpcomingNotice>()

    override fun showUpcoming(notices: List<UpcomingNotice>) {
        runCatching {
            val wantedIds = notices.map { UpcomingNotifications.notificationId(it.alarm.id) }.toSet()
            // What is on screen, including what an earlier process posted.
            val onScreen = context.getSystemService(NotificationManager::class.java)
                .activeNotifications
                .filter { it.tag == UpcomingNotifications.TAG }
                .map { it.id }
                .toSet()
            onScreen.filterNot { it in wantedIds }.forEach { notifications.cancel(UpcomingNotifications.TAG, it) }
            lastPosted.keys.retainAll(notices.map { it.alarm.id }.toSet())

            val wantedKeys = notices.map(::recordKey).toSet()
            val posted = record.getStringSet(RECORD_KEY, emptySet()).orEmpty().intersect(wantedKeys).toMutableSet()

            // Denied, nothing new is recorded, so a later grant posts on the next sync.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                record.edit().putStringSet(RECORD_KEY, posted).apply()
                return@runCatching
            }
            for (notice in notices) {
                val id = UpcomingNotifications.notificationId(notice.alarm.id)
                val shown = id in onScreen
                // Posted before and no longer on screen: the user swiped it away.
                if (!shown && recordKey(notice) in posted) continue
                // On screen and unchanged: nothing to send.
                if (shown && lastPosted[notice.alarm.id] == notice) continue
                notifications.notify(UpcomingNotifications.TAG, id, UpcomingNotifications.build(context, notice))
                lastPosted[notice.alarm.id] = notice
                posted += recordKey(notice)
            }
            record.edit().putStringSet(RECORD_KEY, posted).apply()
        }
    }

    private fun recordKey(notice: UpcomingNotice): String =
        "${notice.alarm.id}@${notice.fireAt.toEpochMilliseconds()}"

    private companion object {
        const val RECORD_FILE = "alarm_upcoming_notices"
        const val RECORD_KEY = "posted"
    }
}
