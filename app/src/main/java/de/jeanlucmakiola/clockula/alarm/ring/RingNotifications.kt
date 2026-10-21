package de.jeanlucmakiola.clockula.alarm.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.alarm.receiver.AlarmActionReceiver
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.alarm.RingPresentation
import de.jeanlucmakiola.clockula.domain.alarm.RingSession
import de.jeanlucmakiola.clockula.ui.ring.AlarmRingActivity
import java.time.Instant as JavaInstant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Instant

/**
 * The two notification surfaces of a ring cycle: the one the foreground service
 * posts while the alarm is sounding, and the one that says an alarm is snoozed.
 *
 * The ringing notification is never how the alarm makes a sound — the audio
 * belongs to the service — so a denied notification permission costs the user
 * the *screen*, never the alarm.
 */
object RingNotifications {

    const val RING_CHANNEL_ID: String = "alarm_ring"
    const val SNOOZED_CHANNEL_ID: String = "alarm_snoozed"

    /** One ringing alarm at a time (D7), so one id. */
    const val RING_NOTIFICATION_ID: Int = 1_001

    /** Creates both channels. Idempotent; called from the app class on every start. */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)

        // IMPORTANCE_HIGH is what makes a heads-up notification possible when the
        // full-screen intent is denied — the degradation must still be loud.
        val ring = NotificationChannel(
            RING_CHANNEL_ID,
            context.getString(R.string.channel_alarm_ring_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_alarm_ring_description)
            // The service owns the sound and the vibration, so the channel adds
            // neither — two ringtones at once is not a feature.
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val snoozed = NotificationChannel(
            SNOOZED_CHANNEL_ID,
            context.getString(R.string.channel_alarm_snoozed_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_alarm_snoozed_description)
        }

        manager.createNotificationChannel(ring)
        manager.createNotificationChannel(snoozed)
    }

    /**
     * The notification the service goes foreground with the instant it starts,
     * before it has read anything: `startForeground` must not wait on a database
     * read. [ringing] replaces it under the same id a moment later.
     *
     * It already carries the full-screen intent. SystemUI launches one only
     * when a notification is first *posted*, never on an update, so an intent
     * that only [ringing] carried would leave a locked phone ringing behind a
     * black screen (issue #15). The ring screen reads the session itself and
     * closes when there is none, so a dismiss that lands before the service's
     * read costs one brief screen wake, never a ring screen left up.
     */
    fun preparing(context: Context, presentation: RingPresentation, repost: PendingIntent): Notification {
        val show = showPendingIntent(context)
        val builder = NotificationCompat.Builder(context, RING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.alarm_notification_title))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(show)
            .setDeleteIntent(repost)
        if (presentation.useFullScreenIntent) builder.setFullScreenIntent(show, true)
        return builder.build()
    }

    /**
     * Posted in place of the service when Android refused to start it: the
     * ring screen through the full-screen intent where that is allowed, and a
     * heads-up on the alarm channel where it is not. Better a silent alarm on
     * screen than none at all.
     */
    fun refused(context: Context, presentation: RingPresentation): Notification {
        val show = showPendingIntent(context)
        val builder = NotificationCompat.Builder(context, RING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.alarm_notification_title))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(show)
        if (presentation.useFullScreenIntent) builder.setFullScreenIntent(show, true)
        return builder.build()
    }

    /**
     * The ringing notification, presented as [presentation] says the platform allows.
     *
     * Its actions never get round the ring screen's rules. Snooze appears only
     * while snoozes are left, since a refused snooze dismisses; and an alarm
     * with a dismiss challenge has its Dismiss open the ring screen, where the
     * challenge is, rather than end the alarm from a heads-up or the lock screen.
     *
     * From Android 14 a foreground service's notification can be swiped away
     * on an unlocked phone, ongoing or not. [repost] puts it back, so a
     * sounding alarm never loses its controls.
     */
    fun ringing(
        context: Context,
        session: RingSession,
        presentation: RingPresentation,
        repost: PendingIntent,
    ): Notification {
        val alarm = session.alarm
        val show = showPendingIntent(context)
        val builder = NotificationCompat.Builder(context, RING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(alarm.label.ifBlank { context.getString(R.string.alarm_notification_title) })
            .setContentText(formatTime(context, alarm.time.hour, alarm.time.minute))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(show)
            .setDeleteIntent(repost)
        if (session.canSnooze) {
            builder.addAction(
                R.drawable.ic_notification,
                context.getString(R.string.alarm_action_snooze),
                actionPendingIntent(context, AlarmIntents.ACTION_SNOOZE, AlarmIntents.REQUEST_SNOOZE, alarm.id),
            )
        }
        val dismiss = if (session.settings.dismissChallenge == DismissChallenge.NONE) {
            actionPendingIntent(context, AlarmIntents.ACTION_DISMISS, AlarmIntents.REQUEST_DISMISS, alarm.id)
        } else {
            show
        }
        builder.addAction(R.drawable.ic_notification, context.getString(R.string.alarm_action_dismiss), dismiss)

        if (presentation.useFullScreenIntent) builder.setFullScreenIntent(show, true)
        return builder.build()
    }

    /** "Snoozed until 07:10", with a Dismiss action so the cycle can end from here. */
    fun snoozed(context: Context, alarm: Alarm, until: Instant): Notification =
        NotificationCompat.Builder(context, SNOOZED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(alarm.label.ifBlank { context.getString(R.string.alarm_notification_title) })
            .setContentText(context.getString(R.string.alarm_snoozed_until, formatInstant(context, until)))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setContentIntent(showPendingIntent(context))
            .addAction(
                R.drawable.ic_notification,
                context.getString(R.string.alarm_action_dismiss),
                actionPendingIntent(context, AlarmIntents.ACTION_DISMISS, AlarmIntents.REQUEST_DISMISS, alarm.id),
            )
            .build()

    /** Distinct per alarm, so two snoozed alarms are two lines rather than one. */
    fun snoozedNotificationId(alarmId: Long): Int = (SNOOZED_ID_BASE + alarmId).toInt()

    private fun showPendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        AlarmIntents.REQUEST_SHOW,
        Intent(context, AlarmRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionPendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
        alarmId: Long,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        // Per alarm, so two snoozed alarms' Dismiss buttons do not overwrite each
        // other's extras the way one shared request code would.
        requestCode * REQUEST_CODE_STRIDE + (alarmId % REQUEST_CODE_STRIDE).toInt(),
        Intent(context, AlarmActionReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun formatTime(context: Context, hour: Int, minute: Int): String =
        format(context, LocalTime.of(hour, minute))

    /** Also the upcoming notice's (#16): one formatter for every alarm notification. */
    internal fun formatInstant(context: Context, instant: Instant): String = format(
        context,
        JavaInstant.ofEpochMilli(instant.toEpochMilliseconds()).atZone(ZoneId.systemDefault()).toLocalTime(),
    )

    /** The device's 12/24-hour choice, then the locale's own short form. */
    private fun format(context: Context, time: LocalTime): String {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) {
            DateTimeFormatter.ofPattern("HH:mm")
        } else {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        }
        return pattern.format(time)
    }

    private const val SNOOZED_ID_BASE = 2_000L

    /** Keeps a derived request code clear of the scheduler's own small ones. */
    private const val REQUEST_CODE_STRIDE = 100_000
}
