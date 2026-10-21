package de.jeanlucmakiola.clockula.timer.service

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
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.timer.TimerNotificationAction
import de.jeanlucmakiola.clockula.domain.timer.TimerNotificationState
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.timer.receiver.TimerActionReceiver
import de.jeanlucmakiola.clockula.ui.ring.TimerRingActivity

/**
 * One channel and one id for however many timers: the foreground service's
 * notification *is* the timer notification, and the subject rule already
 * answers "which timer matters now" for the live pill — so the shade and the
 * pill can never disagree (D17).
 *
 * The countdown is the **platform chronometer** (D19), so the service posts
 * once per state change rather than once per second for forty-five minutes.
 */
object TimerNotifications {

    const val TIMER_CHANNEL_ID: String = "timers"

    /** One notification for every timer (D17), so one id at a time — of these two. */
    const val TIMER_NOTIFICATION_ID: Int = 1_002

    /**
     * The id an expiry's alerting post swaps to, and back from on the next one.
     * SystemUI launches a full-screen intent only for a newly *posted*
     * notification, and an expiry is otherwise an update of the countdown's.
     */
    const val TIMER_ALERT_NOTIFICATION_ID: Int = 1_004

    /** The id an alerting post goes up under when [current] is on screen. */
    fun alertingIdAfter(current: Int): Int =
        if (current == TIMER_NOTIFICATION_ID) TIMER_ALERT_NOTIFICATION_ID else TIMER_NOTIFICATION_ID

    /** Idempotent; called from the app class on every start. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            TIMER_CHANNEL_ID,
            context.getString(R.string.channel_timers_name),
            // HIGH so an expiry can heads-up — once per session, and never for a
            // countdown update (D17).
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_timers_description)
            // The service owns the sound and the vibration, so the channel adds
            // neither — two ringtones at once is not a feature.
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /**
     * The notification the service goes foreground with the instant it starts,
     * before it has read anything: `startForeground` must not wait on a
     * database read. [timer] replaces it under the same id a moment later.
     */
    fun preparing(context: Context): Notification =
        NotificationCompat.Builder(context, TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.timer_notification_title))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // `setOnlyAlertOnce` suppresses alerting on an *update*, so it does
            // nothing for a first post: on an IMPORTANCE_HIGH channel the
            // placeholder would heads-up a "Timer" banner every time a timer is
            // started. `setSilent` is what makes a post unable to alert at all —
            // never for a countdown, only for the expiry re-post (D17).
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(showPendingIntent(context))
            .build()

    /**
     * The subject, and a count. Two quick actions; the app row also offers
     * subtraction. An expiry's one alerting post also opens [TimerRingActivity]
     * over the lock screen when [fullScreen] allows it.
     */
    fun timer(context: Context, state: TimerNotificationState, fullScreen: Boolean): Notification {
        val builder = NotificationCompat.Builder(context, TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                state.label.ifBlank { context.getString(R.string.timer_notification_title) },
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            // The platform countdown supplies a ticking status bar chip on
            // Android 16+ when the system promotes the running notification.
            .setRequestPromotedOngoing(state.mode == TimerMode.RUNNING)
            // False exactly once per ring session, so an expiry heads-ups once
            // and a countdown update never does (D17). `setOnlyAlertOnce` alone
            // would let the *first* post of a countdown alert, because it only
            // speaks about updates to a notification already on screen.
            .setSilent(state.alertOnce)
            .setOnlyAlertOnce(state.alertOnce)
            .setContentIntent(showPendingIntent(context))

        // System templates keep the notification eligible for Live Updates.
        val duration = state.duration.inWholeMilliseconds
        var progress = 0
        if (duration > 0L) {
            val elapsed = (duration - state.remaining.inWholeMilliseconds)
                .coerceIn(0L, duration)
            progress = ((elapsed.toDouble() / duration) * 100).toInt()
            builder.setProgress(100, progress, false)
        }

        if (state.otherActiveTimers > 0) {
            builder.setSubText(
                context.resources.getQuantityString(
                    R.plurals.timer_more_active,
                    state.otherActiveTimers,
                    state.otherActiveTimers,
                ),
            )
        }

        val base = state.chronometerBase
        if (base != null) {
            // The system renders the ticking. The base is the row's stored
            // wall-clock end — the single wall-clock value in the whole timer
            // path, and the reason a `TIME_SET` re-posts the notification.
            builder.setWhen(base.toEpochMilliseconds())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
        } else {
            builder.setShowWhen(false).setContentText(bodyFor(context, state))
        }

        if (fullScreen && state.mode == TimerMode.EXPIRED && !state.alertOnce) {
            builder.setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(ringPendingIntent(context), true)
        }

        state.actions.forEach { action ->
            builder.addAction(
                R.drawable.ic_notification,
                context.getString(labelFor(state.mode, action)),
                actionPendingIntent(context, action, state.subjectId),
            )
        }
        val notification = builder.build()
        if (Build.VERSION.SDK_INT < 36 || duration <= 0L) return notification

        // Android 16's native progress template gives the timer a tracker in
        // the expanded Live Update. Older devices retain the standard bar.
        return Notification.Builder.recoverBuilder(context, notification)
            .setStyle(Notification.ProgressStyle().setProgress(progress))
            .build()
    }

    /** A static readout: a paused timer, an expired one, or a corrupt running row (D19). */
    private fun bodyFor(context: Context, state: TimerNotificationState): String = when (state.mode) {
        TimerMode.EXPIRED -> context.getString(R.string.timer_finished)
        TimerMode.PAUSED -> context.getString(
            R.string.timer_paused_at,
            ClockFormat.countdown(state.remaining),
        )
        TimerMode.RUNNING, TimerMode.IDLE -> ClockFormat.countdown(state.remaining)
    }

    /**
     * "Stop" and "Reset" are the same verb — `RESET` — under two names: the one
     * the user reads depends on whether the timer is ringing at them.
     */
    private fun labelFor(mode: TimerMode, action: TimerNotificationAction): Int = when (action) {
        TimerNotificationAction.PAUSE -> R.string.timer_pause
        TimerNotificationAction.RESUME -> R.string.timer_resume
        TimerNotificationAction.ADD_MINUTE -> R.string.timer_add_minute
        TimerNotificationAction.RESET ->
            if (mode == TimerMode.EXPIRED) R.string.timer_stop else R.string.timer_reset
    }

    /** Opens the Timers tab, through the hook M9 will finish (D24). */
    private fun showPendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        TimerIntents.REQUEST_SHOW,
        Intent(context, MainActivity::class.java)
            .setAction(TimerIntents.ACTION_SHOW_TIMERS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PENDING_INTENT_FLAGS,
    )

    private fun ringPendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        TimerIntents.REQUEST_RING,
        Intent(context, TimerRingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        PENDING_INTENT_FLAGS,
    )

    private fun actionPendingIntent(
        context: Context,
        action: TimerNotificationAction,
        timerId: Long,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        // Per timer *and* per action, so two timers' buttons cannot overwrite
        // each other's extras the way one shared request code would (D16).
        TimerIntents.requestCodeFor(requestCodeBase(action), timerId),
        Intent(context, TimerActionReceiver::class.java)
            .setAction(actionString(action))
            .putExtra(TimerIntents.EXTRA_TIMER_ID, timerId),
        PENDING_INTENT_FLAGS,
    )

    private fun actionString(action: TimerNotificationAction): String = when (action) {
        TimerNotificationAction.PAUSE -> TimerIntents.ACTION_PAUSE
        TimerNotificationAction.RESUME -> TimerIntents.ACTION_RESUME
        TimerNotificationAction.RESET -> TimerIntents.ACTION_RESET
        TimerNotificationAction.ADD_MINUTE -> TimerIntents.ACTION_ADD_TIME
    }

    private fun requestCodeBase(action: TimerNotificationAction): Int = when (action) {
        TimerNotificationAction.PAUSE -> TimerIntents.REQUEST_PAUSE
        TimerNotificationAction.RESUME -> TimerIntents.REQUEST_RESUME
        TimerNotificationAction.RESET -> TimerIntents.REQUEST_RESET
        TimerNotificationAction.ADD_MINUTE -> TimerIntents.REQUEST_ADD_TIME
    }

    private const val PENDING_INTENT_FLAGS: Int =
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}
