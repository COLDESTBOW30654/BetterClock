package de.jeanlucmakiola.clockula.stopwatch.service

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchNotificationState
import de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine
import de.jeanlucmakiola.clockula.stopwatch.StopwatchIntents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The stopwatch's foreground service, alive exactly while the run is **not
 * IDLE** — the live pill's predicate and [StopwatchReadings.isActive][de.jeanlucmakiola.clockula.domain.stopwatch.StopwatchReadings.isActive],
 * so the shade, the pill and the tab cannot disagree about whether there is a
 * stopwatch (D15). PAUSED is in it because dropping the notification on pause
 * would leave a user who paused from the shade with no way to resume.
 *
 * It holds **no policy and no state at all**: every decision arrives from
 * [StopwatchEngine.notificationState], and there is nothing here to alert once,
 * because nothing here ever finishes. It also holds **no wake lock, ever** — a
 * stopwatch has no deadline to wake for, and its elapsed value is derived from
 * a persisted monotonic anchor at read time, so a CPU asleep for an hour loses
 * nothing (D3).
 *
 * It is not the timekeeper. The anchors are, and they survive its absence.
 */
@AndroidEntryPoint
class StopwatchService : Service() {

    @Inject
    lateinit var engine: StopwatchEngine

    @Inject
    lateinit var stopwatch: StopwatchRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var collector: Job? = null

    /**
     * `startForeground` is for going foreground, not for posting: every engine
     * verb ends in a sync, so re-posting the placeholder on each
     * `onStartCommand` would replace the live notification until the
     * collector's next pass.
     */
    private var wentForeground: Boolean = false

    /** The last start command's id, so [stop] can decline to die on a newer one. */
    private var lastStartId: Int = 0

    /** A verb's way of asking for another pass when nothing observable changed. */
    private val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == StopwatchIntents.ACTION_SERVICE_STOP) {
            stop()
            return START_NOT_STICKY
        }

        // Before any suspension point, and on the first path only: the platform
        // gives a foreground service a few seconds to post its notification.
        if (!wentForeground) {
            // A sticky restart after a process death has no user action behind
            // it, and Android 12+ may refuse it a foreground start. The stored
            // anchors keep the time, and the next resync brings the service back.
            val started = runCatching { startForeground(StopwatchNotifications.preparing(this)) }.isSuccess
            if (!started) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }

        if (collector == null) {
            collector = scope.launch {
                triggers().collect { apply(engine.notificationState()) }
            }
        } else {
            refresh.tryEmit(Unit)
        }

        // Sticky rather than re-delivered: the intent carries nothing, because a
        // service the system recreated must know exactly as much as one the
        // engine started — and it reads all of it from storage.
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** The run and its laps: the subtext counts the laps, so the table is a trigger too. */
    private fun triggers(): Flow<Unit> = merge(
        combine(stopwatch.run(), stopwatch.laps()) { _, _ -> Unit },
        refresh,
    )

    private fun apply(state: StopwatchNotificationState?) {
        if (state == null) {
            // Nothing active: the service stops itself rather than waiting to be
            // told to, so "down when the stopwatch is idle" needs no second caller.
            stop()
            return
        }
        startForeground(StopwatchNotifications.stopwatch(this, state))
    }

    private fun startForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // specialUse, and deliberately **not** systemExempted: that type's
            // justification is alarm functionality continuing in the background,
            // and a stopwatch schedules nothing, wakes nothing and rings nothing.
            // Claiming it would be the app telling the platform something untrue (D3).
            startForeground(
                StopwatchNotifications.STOPWATCH_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(StopwatchNotifications.STOPWATCH_NOTIFICATION_ID, notification)
        }
        wentForeground = true
    }

    private fun stop() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        // The placeholder is posted before anything is read, so a service that
        // starts with nothing active must take its own notification with it.
        NotificationManagerCompat.from(this).cancel(StopwatchNotifications.STOPWATCH_NOTIFICATION_ID)
        wentForeground = false
        // `stopSelfResult`, not `stopSelf`: resetting the stopwatch and starting
        // a new run immediately delivers a start command to this still-live
        // instance, and dying anyway would leave a running stopwatch with no
        // notification until the next resync.
        stopSelfResult(lastStartId)
    }

    companion object {
        fun start(context: Context) {
            context.startForegroundService(Intent(context, StopwatchService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, StopwatchService::class.java)
                    .setAction(StopwatchIntents.ACTION_SERVICE_STOP),
            )
        }
    }
}
