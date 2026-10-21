package de.jeanlucmakiola.clockula.alarm.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.alarm.receiver.AlarmActionReceiver
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotice
import java.time.Instant as JavaInstant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * "Upcoming alarm" with a Dismiss, posted while an alarm is inside its window
 * (#16). Silent and low-importance: it is a way out for someone already awake,
 * not a second alarm. Its Dismiss is the engine's `dismissUpcoming` for the one
 * occurrence it names, so it can never end a ring that has already started.
 */
object UpcomingNotifications {

    const val CHANNEL_ID: String = "alarm_upcoming"

    /** Tagged, so the per-alarm ids cannot collide with any other notification's. */
    const val TAG: String = "alarm_upcoming"

    /** Idempotent; called from the app class on every start. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.channel_alarm_upcoming_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_alarm_upcoming_description)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun notificationId(alarmId: Long): Int = alarmId.toInt()

    fun build(context: Context, notice: UpcomingNotice): Notification {
        val alarm = notice.alarm
        val time = formatInstant(context, notice.fireAt)
        val text = if (alarm.label.isBlank()) {
            time
        } else {
            context.getString(R.string.alarm_upcoming_text_labelled, time, alarm.label)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.alarm_upcoming_title))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            // Several alarms in the window read in the order they ring.
            .setSortKey(notice.fireAt.toEpochMilliseconds().toString().padStart(SORT_KEY_WIDTH, '0'))
            .setContentIntent(showAlarmsPendingIntent(context))
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.alarm_action_dismiss),
                dismissPendingIntent(context, notice),
            )
            .build()
    }

    /** The alarms list, the same door the status-bar alarm icon opens. */
    private fun showAlarmsPendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        AlarmIntents.REQUEST_SHOW_UPCOMING,
        Intent(context, MainActivity::class.java).apply {
            action = AlarmIntents.ACTION_SHOW_ALARMS
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun dismissPendingIntent(context: Context, notice: UpcomingNotice): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            // Per alarm, so two notices' Dismiss buttons keep their own extras.
            AlarmIntents.REQUEST_DISMISS_UPCOMING * REQUEST_CODE_STRIDE +
                (notice.alarm.id % REQUEST_CODE_STRIDE).toInt(),
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmIntents.ACTION_DISMISS_UPCOMING
                putExtra(AlarmIntents.EXTRA_ALARM_ID, notice.alarm.id)
                putExtra(AlarmIntents.EXTRA_FIRE_AT, notice.fireAt.toEpochMilliseconds())
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** The device's 12/24-hour choice, then the locale's own short form. */
    private fun formatInstant(context: Context, instant: kotlin.time.Instant): String {
        val time = JavaInstant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(ZoneId.systemDefault()).toLocalTime()
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) {
            DateTimeFormatter.ofPattern("HH:mm")
        } else {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        }
        return pattern.format(time)
    }

    /** Matches `RingNotifications`: keeps a derived request code clear of the small ones. */
    private const val REQUEST_CODE_STRIDE = 100_000

    private const val SORT_KEY_WIDTH = 20
}
