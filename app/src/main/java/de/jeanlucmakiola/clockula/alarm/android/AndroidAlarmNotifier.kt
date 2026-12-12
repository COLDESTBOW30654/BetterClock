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
     * What this process last posted, per alarm, so an unchanged notice on
     * screen is not re-sent. The engine calls [showUpcoming] under its lock, so
     * the map needs no lock of its own.
     */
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
            // Also what this process posted: a notify is asynchronous, so one
            // posted a moment ago may not be listed as active yet.
            (onScreen + lastPosted.keys.map(UpcomingNotifications::notificationId))
                .filterNot { it in wantedIds }
                .forEach { notifications.cancel(UpcomingNotifications.TAG, it) }
            lastPosted.keys.retainAll(notices.map { it.alarm.id }.toSet())

            // A swipe is the user's word for that occurrence; the record keeps
            // only the occurrences still noticed.
            val stillSwiped = UpcomingNotifications.retainSwiped(
                context,
                notices.map(UpcomingNotifications::key).toSet(),
            )

            // POST_NOTIFICATIONS is a runtime permission from API 33. Denied, the
            // user loses the notice and keeps the alarm and the row's Dismiss.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return@runCatching
            }
            for (notice in notices) {
                if (UpcomingNotifications.key(notice) in stillSwiped) continue
                val id = UpcomingNotifications.notificationId(notice.alarm.id)
                if (id in onScreen && lastPosted[notice.alarm.id] == notice) continue
                notifications.notify(UpcomingNotifications.TAG, id, UpcomingNotifications.build(context, notice))
                lastPosted[notice.alarm.id] = notice
            }
        }
    }
}
