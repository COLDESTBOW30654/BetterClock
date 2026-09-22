package de.jeanlucmakiola.clockula.stopwatch.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import de.jeanlucmakiola.clockula.MainActivity
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.StopwatchFormat
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchNotificationAction
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchNotificationState
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import de.jeanlucmakiola.clockula.stopwatch.receiver.StopwatchActionReceiver

/**
 * One channel and one id for the one stopwatch. The running readout is the
 * **platform chronometer**, counting *up*, so the system draws the ticking and
 * the service posts once per state change rather than sixty times a second (D4).
 *
 * The channel is `IMPORTANCE_LOW` and silent: nothing here ever finishes, so
 * nothing here ever needs to heads-up. That is the load-bearing difference from
 * the timers' HIGH channel, and it is why there is no alert rule in sight.
 */
object StopwatchNotifications {

    const val STOPWATCH_CHANNEL_ID: String = "stopwatch"

    /** Beside the alarm's 1_001 and the timers' 1_002. */
    const val STOPWATCH_NOTIFICATION_ID: Int = 1_003

    /** Idempotent; called from the app class on every start. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            STOPWATCH_CHANNEL_ID,
            context.getString(R.string.channel_stopwatch_name),
            // LOW, not HIGH: a stopwatch never expires, so it never has anything
            // to interrupt the user with (D4).
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_stopwatch_description)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * The notification the service goes foreground with the instant it starts,
     * before it has read anything: `startForeground` must not wait on a
     * DataStore read. [stopwatch] replaces it under the same id a moment later.
     */
    fun preparing(context: Context): Notification =
        NotificationCompat.Builder(context, STOPWATCH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.stopwatch_notification_title))
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setShowWhen(false)
            .setContentIntent(showPendingIntent(context))
            .build()

    /** Two actions at most, and they are the pair the tab's controls offer for that mode (D4). */
    fun stopwatch(context: Context, state: StopwatchNotificationState): Notification {
        val builder = NotificationCompat.Builder(context, STOPWATCH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.stopwatch_notification_title))
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            // Nothing here ever alerts: the channel is LOW and every post is
            // silent, so there is no session window and no one heads-up to spend.
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(showPendingIntent(context))

        if (state.lapCount > 0) {
            builder.setSubText(
                context.resources.getQuantityString(
                    R.plurals.stopwatch_laps_recorded,
                    state.lapCount,
                    state.lapCount,
                ),
            )
        }

        val base = state.chronometerBase
        if (base != null) {
            // Derived at post time and never stored, which is how the record
            // keeps its "no wall-clock field whatsoever" rule. Whole seconds,
            // because a shade entry redrawing at 100 Hz is absurd — and the
            // platform chronometer does not offer hundredths anyway (D4).
            builder.setWhen(base.toEpochMilliseconds())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(false)
        } else {
            // Frozen, so the full hundredths are stable — and the precision is
            // the point of having stopped.
            builder.setShowWhen(false).setContentText(
                context.getString(
                    R.string.stopwatch_paused_at,
                    StopwatchFormat.precise(state.elapsed),
                ),
            )
        }

        state.actions.forEach { action ->
            builder.addAction(
                R.drawable.ic_notification,
                context.getString(labelFor(action)),
                actionPendingIntent(context, action),
            )
        }
        return builder.build()
    }

    private fun labelFor(action: StopwatchNotificationAction): Int = when (action) {
        StopwatchNotificationAction.LAP -> R.string.stopwatch_lap
        StopwatchNotificationAction.PAUSE -> R.string.stopwatch_pause
        StopwatchNotificationAction.RESUME -> R.string.stopwatch_resume
        StopwatchNotificationAction.RESET -> R.string.stopwatch_reset
    }

    /** Opens the Stopwatch tab, through the hook M6 built for the timers (D16). */
    private fun showPendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        StopwatchIntents.REQUEST_SHOW,
        Intent(context, MainActivity::class.java)
            .setAction(StopwatchIntents.ACTION_SHOW_STOPWATCH)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PENDING_INTENT_FLAGS,
    )

    /** No extras and no per-id stride: there is exactly one stopwatch (D16). */
    private fun actionPendingIntent(
        context: Context,
        action: StopwatchNotificationAction,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode(action),
        Intent(context, StopwatchActionReceiver::class.java).setAction(actionString(action)),
        PENDING_INTENT_FLAGS,
    )

    private fun actionString(action: StopwatchNotificationAction): String = when (action) {
        StopwatchNotificationAction.LAP -> StopwatchIntents.ACTION_LAP
        StopwatchNotificationAction.PAUSE -> StopwatchIntents.ACTION_PAUSE
        StopwatchNotificationAction.RESUME -> StopwatchIntents.ACTION_RESUME
        StopwatchNotificationAction.RESET -> StopwatchIntents.ACTION_RESET
    }

    private fun requestCode(action: StopwatchNotificationAction): Int = when (action) {
        StopwatchNotificationAction.LAP -> StopwatchIntents.REQUEST_LAP
        StopwatchNotificationAction.PAUSE -> StopwatchIntents.REQUEST_PAUSE
        StopwatchNotificationAction.RESUME -> StopwatchIntents.REQUEST_RESUME
        StopwatchNotificationAction.RESET -> StopwatchIntents.REQUEST_RESET
    }

    private const val PENDING_INTENT_FLAGS: Int =
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}
