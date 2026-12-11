package de.jeanlucmakiola.clockula.alarm.ring

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.alarm.receiver.AlarmActionReceiver
import de.jeanlucmakiola.clockula.data.storage.DeviceStorage
import de.jeanlucmakiola.clockula.data.storage.Store
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotice

/**
 * "Upcoming alarm" with a Dismiss, posted while an alarm is inside its window
 * (#16). Silent and low-importance: it is a way out for someone already awake,
 * not a second alarm. Its Dismiss is the engine's `dismissUpcomingOccurrence`
 * for the one occurrence it names, so it can never end a ring that has already
 * started; it asks for an unlock first (and below Android 12, where it cannot,
 * the notice is kept off the secure lock screen), so a locked phone cannot be
 * talked out of its alarm by whoever picks it up.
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
        val time = RingNotifications.formatInstant(context, notice.fireAt)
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
            // The Dismiss asks for an unlock from Android 12; below that the
            // platform cannot, so there the notice stays off a locked screen.
            .setVisibility(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    NotificationCompat.VISIBILITY_PUBLIC
                } else {
                    NotificationCompat.VISIBILITY_SECRET
                },
            )
            .setOnlyAlertOnce(true)
            // Not bridged to a watch, where its Dismiss would skip the unlock.
            .setLocalOnly(true)
            .setSilent(true)
            .setShowWhen(false)
            // Several alarms in the window read in the order they ring.
            .setSortKey(notice.fireAt.toEpochMilliseconds().toString().padStart(SORT_KEY_WIDTH, '0'))
            .setContentIntent(showAlarmsPendingIntent(context))
            .setDeleteIntent(swipedPendingIntent(context, notice))
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_notification,
                    context.getString(R.string.alarm_action_dismiss),
                    dismissPendingIntent(context, notice),
                ).setAuthenticationRequired(true).build(),
            )
            .build()
    }

    /**
     * The `id@fireAt` notices the user swiped away. Recorded only from the
     * delete intent, which fires for a swipe or "clear all" and never for the
     * app's own cancel, a reboot or a blocked channel — so a reschedule, even in
     * a new process, never brings back a notice the user got rid of, and a
     * notice the system took away does come back.
     */
    @Synchronized
    fun recordSwiped(context: Context, alarmId: Long, fireAtMillis: Long) {
        val keys = read(context) + key(alarmId, fireAtMillis)
        prefs(context).edit().putStringSet(SWIPED_KEY, keys).apply()
    }

    /**
     * Drops the keys for occurrences no longer in [noticed], so the record stays
     * small, and returns what is left. One synchronised read-modify-write, so a
     * swipe recorded from the receiver meanwhile is never overwritten.
     */
    @Synchronized
    fun retainSwiped(context: Context, noticed: Set<String>): Set<String> {
        val swiped = read(context)
        val kept = swiped.intersect(noticed)
        if (kept != swiped) prefs(context).edit().putStringSet(SWIPED_KEY, kept).apply()
        return kept
    }

    private fun read(context: Context): Set<String> =
        prefs(context).getStringSet(SWIPED_KEY, emptySet()).orEmpty().toSet()

    fun key(notice: UpcomingNotice): String = key(notice.alarm.id, notice.fireAt.toEpochMilliseconds())

    private fun key(alarmId: Long, fireAtMillis: Long): String = "$alarmId@$fireAtMillis"

    /** Device-protected, like the rest of storage: the record is written before first unlock too (#37). */
    private fun prefs(context: Context) =
        DeviceStorage.storeContext(context, Store.UPCOMING_RECORD)
            .getSharedPreferences(RECORD_FILE, Context.MODE_PRIVATE)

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

    private fun swipedPendingIntent(context: Context, notice: UpcomingNotice): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            AlarmIntents.REQUEST_UPCOMING_SWIPED * REQUEST_CODE_STRIDE +
                (notice.alarm.id % REQUEST_CODE_STRIDE).toInt(),
            Intent(context, AlarmActionReceiver::class.java).apply {
                action = AlarmIntents.ACTION_UPCOMING_SWIPED
                putExtra(AlarmIntents.EXTRA_ALARM_ID, notice.alarm.id)
                putExtra(AlarmIntents.EXTRA_FIRE_AT, notice.fireAt.toEpochMilliseconds())
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Excluded from backup and device transfer: it describes this device's shade. */
    private const val RECORD_FILE = DeviceStorage.UPCOMING_RECORD
    private const val SWIPED_KEY = "swiped"

    /** Matches `RingNotifications`: keeps a derived request code clear of the small ones. */
    private const val REQUEST_CODE_STRIDE = 100_000

    private const val SORT_KEY_WIDTH = 20
}
