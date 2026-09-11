package de.jeanlucmakiola.clockula.alarm.android

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmNotifier
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.domain.Alarm
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The snoozed notification — the one surface the engine posts directly. A denied
 * notification permission costs the user this line and nothing else: the snooze
 * itself is a row in `alarm_states` and an AlarmManager registration.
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
}
