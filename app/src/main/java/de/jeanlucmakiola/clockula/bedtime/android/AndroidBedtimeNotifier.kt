package de.jeanlucmakiola.clockula.bedtime.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.bedtime.BedtimeIntents
import de.jeanlucmakiola.clockula.bedtime.BedtimeNotifier
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The "bedtime soon" reminder, on a channel of its own so it can be silenced
 * without touching anything an alarm or timer posts. Denied the notification
 * permission, the user loses the reminder and nothing else.
 */
@Singleton
class AndroidBedtimeNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val zones: ZoneProvider,
) : BedtimeNotifier {

    private val notifications = NotificationManagerCompat.from(context)

    override fun showReminder(start: Instant, minutesBefore: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val time = formatBedtimeTime(context, start.toJavaInstant().atZone(zones.current()).toLocalTime())
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bedtime)
            .setContentTitle(
                context.resources.getQuantityString(R.plurals.bedtime_reminder_title, minutesBefore, minutesBefore),
            )
            .setContentText(context.getString(R.string.bedtime_reminder_text, time))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(showPendingIntent())
            .build()
        runCatching { notifications.notify(NOTIFICATION_ID, notification) }
    }

    override fun cancelReminder() = notifications.cancel(NOTIFICATION_ID)

    private fun showPendingIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        BedtimeIntents.REQUEST_SHOW,
        Intent(context, MainActivity::class.java)
            .setAction(BedtimeIntents.ACTION_SHOW_BEDTIME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val CHANNEL_ID: String = "bedtime_reminder"

        /** Next to the other fixed ids (1_001..1_004), below the snoozed alarms' 2_000 + id. */
        private const val NOTIFICATION_ID: Int = 1_005

        /** Idempotent; called from the app class on every start, like the other channels. */
        fun createChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_bedtime_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_bedtime_description)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
