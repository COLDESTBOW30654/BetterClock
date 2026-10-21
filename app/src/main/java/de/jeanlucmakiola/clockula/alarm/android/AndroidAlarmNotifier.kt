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
     * What this process last posted, per alarm. The engine syncs on every
     * reschedule — each app start, each edit — and re-posting an unchanged
     * notice would bring back one the user swiped away. Only the engine calls
     * this, under its lock, so the map needs no lock of its own.
     */
    private val postedUpcoming = mutableMapOf<Long, UpcomingNotice>()

    override fun showUpcoming(notices: List<UpcomingNotice>) {
        runCatching {
            val wanted = notices.associateBy { it.alarm.id }
            // What is on screen, including what an earlier process posted and
            // this one has no memory of.
            val onScreen = context.getSystemService(NotificationManager::class.java)
                .activeNotifications
                .filter { it.tag == UpcomingNotifications.TAG }
                .map { it.id }
            val wantedIds = wanted.keys.map(UpcomingNotifications::notificationId).toSet()
            (onScreen + postedUpcoming.keys.map(UpcomingNotifications::notificationId))
                .filterNot { it in wantedIds }
                .forEach { notifications.cancel(UpcomingNotifications.TAG, it) }
            postedUpcoming.keys.retainAll(wanted.keys)

            // Denied, nothing is recorded, so a later grant posts on the next sync.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return@runCatching
            }
            for (notice in notices) {
                if (postedUpcoming[notice.alarm.id] == notice) continue
                notifications.notify(
                    UpcomingNotifications.TAG,
                    UpcomingNotifications.notificationId(notice.alarm.id),
                    UpcomingNotifications.build(context, notice),
                )
                postedUpcoming[notice.alarm.id] = notice
            }
        }
    }
}
