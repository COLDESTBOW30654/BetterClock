package de.jeanlucmakiola.clockula.timer.service

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.ring.RingFallbackPolicy
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.domain.timer.TimerNotificationState
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.domain.timer.TimerRing
import de.jeanlucmakiola.clockula.domain.timer.TimerRingDecision
import de.jeanlucmakiola.clockula.domain.timer.TimerSettings
import de.jeanlucmakiola.clockula.ring.ForegroundRingScreen
import de.jeanlucmakiola.clockula.ring.RingAudioPlayer
import de.jeanlucmakiola.clockula.ring.RingVibrator
import de.jeanlucmakiola.clockula.timer.AlarmRingStatus
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.timer.TimerIntents
import de.jeanlucmakiola.clockula.timer.TimerServiceState
import de.jeanlucmakiola.clockula.ui.ring.TimerRingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Instant
import javax.inject.Inject

/**
 * One foreground service for both phases of a timer's life — the countdown and
 * the ring — alive exactly while something is **active**: RUNNING, PAUSED or
 * EXPIRED. That is the live pill's predicate, and it is one predicate in the
 * whole app (D6). PAUSED is in it because dropping the notification on pause
 * would leave a user who paused from the shade with no way to resume without
 * opening the app.
 *
 * The service holds **no policy and no state of its own** beyond the
 * per-session `alreadyAlerted` flag: every decision arrives from
 * [TimerEngine.serviceState], which ran the pure policies and persisted what
 * they asked for (D15). It is a readout and a control surface, never the
 * timekeeper — the stored anchors and the AlarmManager slot are, and both
 * survive its absence.
 *
 * The countdown holds **no wake lock**: a forty-five-minute timer keeping the
 * CPU awake is a battery bug, and the AlarmManager slot is what wakes the
 * device. The *ring* holds one, with a fifteen-minute timeout, exactly as
 * `AlarmRingService` does.
 */
@AndroidEntryPoint
class TimerService : Service() {

    @Inject
    lateinit var engine: TimerEngine

    @Inject
    lateinit var timers: TimerRepository

    @Inject
    lateinit var alarmRing: AlarmRingStatus

    @Inject
    lateinit var settings: SettingsPrefs

    @Inject
    lateinit var capabilities: AlarmCapabilities

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val audio by lazy { RingAudioPlayer(this) }
    private val vibrator by lazy { RingVibrator(this) }

    private var wakeLock: PowerManager.WakeLock? = null
    private var collector: Job? = null

    /** The two independent delays the engine hands down (D20). */
    private var expiry: Job? = null
    private var silence: Job? = null
    private var progressRefresh: Job? = null

    /** Which timer the audio is currently sounding for, so an unchanged decision does nothing. */
    private var sounding: Long? = null

    /** What [sounding] rings with, so a settings change mid-ring is applied rather than ignored. */
    private var soundingSettings: TimerSettings? = null

    /** Owned here, scoped to the ring session it was spent in: the rule itself is pure (D17). */
    private var alreadyAlerted: Boolean = false

    /**
     * The anchor of the ring session the heads-up above was spent inside. A
     * *new* session is a new event and gets its own one heads-up (D10) — even
     * while an earlier timer stays EXPIRED.
     */
    private var alertedSession: Instant? = null

    /**
     * `startForeground` is for going foreground, not for posting: every engine
     * verb ends in `sync(true)`, so re-posting the placeholder on each
     * `onStartCommand` would replace the live notification — label, count,
     * chronometer and both buttons — until the collector's next pass (D6).
     */
    private var wentForeground: Boolean = false

    /**
     * The id the notification is up under. An alerting post moves it to the
     * other of the two, so an expiry is a *new* notification and its
     * full-screen intent fires — every other post keeps it where it is.
     */
    private var notificationId: Int = TimerNotifications.TIMER_NOTIFICATION_ID

    /** The last start command's id, so [stop] can decline to die on a newer one. */
    private var lastStartId: Int = 0

    /** The delays' way of asking for another pass without a repository write. */
    private val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action == TimerIntents.ACTION_SERVICE_STOP) {
            stop()
            return START_NOT_STICKY
        }

        // Before any suspension point, and on the *first* path only: the platform
        // gives a foreground service a few seconds to post its notification, and
        // a database read is not something to spend them on — but a service that
        // is already foreground has a real notification up, and replacing it with
        // the placeholder on every verb is a visible flicker (D6).
        if (!wentForeground) {
            // A sticky restart after a process death has no user action behind
            // it, and Android 12+ may refuse it a foreground start. The stored
            // anchors keep the time, and the next resync brings the service back.
            val started = runCatching { startForeground(TimerNotifications.preparing(this)) }.isSuccess
            if (!started) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }

        if (collector == null) {
            collector = scope.launch {
                triggers().collect { apply(engine.serviceState(alreadyAlerted)) }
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
        progressRefresh?.cancel()
        releaseRing()
        scope.cancel()
        super.onDestroy()
    }

    /**
     * The timers, the alarm-ringing flag and the defaults — and deliberately
     * **not** the ring session's anchor, which the engine writes: including it
     * would let the engine's own write re-trigger the collector that caused it
     * (D15).
     */
    private fun triggers(): Flow<Unit> = merge(
        combine(timers.timers(), alarmRing.isRinging(), settings.defaults) { _, _, _ -> Unit },
        refresh,
    )

    private suspend fun apply(incoming: TimerServiceState) {
        val state = rescopeHeadsUp(incoming)
        val notification = state.notification
        if (notification == null) {
            // Nothing active: the service stops itself rather than waiting to be
            // told to, so "down when every timer is idle" needs no second caller.
            stop()
            return
        }

        applyRing(state.ring, state.silenceIn)
        post(notification, sounding = state.ring is TimerRingDecision.Sound)
        scheduleDelays(state)
        progressRefresh?.cancel()
        progressRefresh = if (notification.mode == TimerMode.RUNNING) {
            scope.launch {
                // The system animates the chip's chronometer itself. Refresh
                // the shade's determinate bar less often to limit work.
                delay(15_000L)
                refresh.tryEmit(Unit)
            }
        } else null
    }

    /**
     * A ring session's anchor is its identity (D10), so when a new session opens
     * the flag that spends the session's one heads-up moves with it. The anchor
     * rather than the window's end, which a "Silence after" edit can move
     * mid-session without making it a new one. The state is
     * asked for again, because it was computed from the answer that has just
     * changed — a second pass rather than a notification that says the right
     * thing one trigger too late.
     */
    private suspend fun rescopeHeadsUp(state: TimerServiceState): TimerServiceState {
        // Only a sounding decision carries a window; a suppressed or silenced one
        // must not clear the record, or an alarm ringing across a session would
        // buy it a second heads-up (D9).
        val session = (state.ring as? TimerRingDecision.Sound)?.openedAt ?: return state
        val reopened = alreadyAlerted && session != alertedSession
        alertedSession = session
        if (!reopened) return state
        alreadyAlerted = false
        return engine.serviceState(alreadyAlerted)
    }

    private fun applyRing(decision: TimerRingDecision, silenceIn: Duration?) {
        when (decision) {
            is TimerRingDecision.Sound -> {
                // An unchanged decision does nothing: restarting the player on
                // every emission would stutter the ring. A changed setting (the
                // user switched timer vibration off mid-ring, say) restarts it,
                // the ramp picking up where it was.
                if (sounding == decision.subjectId && soundingSettings == decision.settings) return
                releaseRing()
                sounding = decision.subjectId
                soundingSettings = decision.settings
                acquireWakeLock()
                // Vibration first, and the sound without waiting for it: a sound
                // another app plays can take seconds to open, and this runs
                // inside the collector that posts the notification and its Stop.
                if (RingFallbackPolicy.vibrationRequired(audioAvailable = true, vibrateSetting = decision.settings.vibrate)) {
                    vibrator.start()
                }
                audio.start(
                    scope = scope,
                    ringtoneUri = decision.settings.ringtoneUri,
                    rampSeconds = decision.settings.rampSeconds,
                    rampFrom = TimerRing.rampElapsed(silenceIn, window = decision.silenceAt - decision.openedAt),
                    // Silence is not one of the outcomes: with no audio source at
                    // all the timer vibrates even when vibration is switched off.
                    onSilenced = vibrator::start,
                )
            }

            // Suppressed by a ringing alarm, auto-silenced, or nothing expired:
            // the noise stops and the row keeps saying what it says (D9, D11).
            is TimerRingDecision.Suppressed, is TimerRingDecision.AutoSilenced -> releaseRing()

            TimerRingDecision.Silent -> {
                releaseRing()
                // The next session gets its one heads-up.
                alreadyAlerted = false
            }
        }
    }

    private suspend fun post(state: TimerNotificationState, sounding: Boolean) {
        var fullScreen = false
        if (!state.alertOnce) {
            alreadyAlerted = true
            // Moving the foreground notification to a new id removes the old one,
            // so the user still sees one notification.
            notificationId = TimerNotifications.alertingIdAfter(notificationId)
            // Only a sounding timer opens its ring screen: one suppressed by a
            // ringing alarm would cover the alarm's screen (D9), and one that
            // auto-silenced before a process restart would wake the display for
            // nothing (D11).
            fullScreen = sounding && capabilities.snapshot().canUseFullScreenIntent
        }
        startForeground(TimerNotifications.timer(this, state, fullScreen))
        // Where the full-screen intent would only show a heads-up.
        if (!state.alertOnce && sounding) {
            // An open timer screen follows every expired timer by itself.
            val screen = TimerRingActivity::class.java
            ForegroundRingScreen.launch(
                context = this,
                screen = screen,
                screenShowing = ForegroundRingScreen.isShowing(screen),
                overOtherApps = settings.ringOverOtherApps.first(),
            )
        }
    }

    /**
     * Both come from the engine, so the timings are asserted in a JVM test and
     * the service only ever does `delay`. Re-armed on every pass, because the
     * earliest deadline may have moved.
     */
    private fun scheduleDelays(state: TimerServiceState) {
        expiry?.cancel()
        expiry = state.expiresIn?.let { until ->
            scope.launch {
                delay(until)
                // The same idempotent sweep the AlarmManager slot triggers.
                // Neither has to be reliable alone (D20).
                engine.onExpiryDue()
                refresh.tryEmit(Unit)
            }
        }

        silence?.cancel()
        silence = state.silenceIn?.let { until ->
            scope.launch {
                delay(until)
                // Nothing in the trigger flow fires at the window's end, and the
                // wake lock is held while sounding, so this delay will land.
                refresh.tryEmit(Unit)
            }
        }
    }

    private fun startForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // systemExempted, the same type and justification as the alarm's
            // ringing service: an app holding an exact-alarm permission,
            // continuing an alarm-shaped event in the background (D6).
            startForeground(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
            )
        } else {
            startForeground(notificationId, notification)
        }
        wentForeground = true
    }

    private fun acquireWakeLock() {
        if (wakeLock != null) return
        val power = getSystemService(PowerManager::class.java)
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            runCatching { acquire(WAKE_LOCK_TIMEOUT_MILLIS) }
        }
    }

    /** The whole ring released, not just the audio: an orphaned looping player cannot be stopped. */
    private fun releaseRing() {
        sounding = null
        soundingSettings = null
        audio.stop()
        vibrator.stop()
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
    }

    private fun stop() {
        expiry?.cancel()
        silence?.cancel()
        progressRefresh?.cancel()
        releaseRing()
        stopForeground(STOP_FOREGROUND_REMOVE)
        // The placeholder is posted before anything is read, so a service that
        // starts with nothing active must take its own notification with it.
        NotificationManagerCompat.from(this).apply {
            cancel(TimerNotifications.TIMER_NOTIFICATION_ID)
            cancel(TimerNotifications.TIMER_ALERT_NOTIFICATION_ID)
        }
        notificationId = TimerNotifications.TIMER_NOTIFICATION_ID
        wentForeground = false
        // Not `stopSelf()`: resetting the last timer and immediately starting a
        // new one delivers a start command to this still-live instance, and
        // `stopSelf` would tear it down anyway — leaving a running timer with no
        // service and no countdown notification until the next resync.
        // `stopSelfResult` declines to die when a newer start command arrived,
        // and that command has already asked the collector for another pass.
        stopSelfResult(lastStartId)
    }

    companion object {
        private const val WAKE_LOCK_TAG = "clockula:timer-ring"

        /** A backstop on the backstop, shared with the other ring service. */
        private val WAKE_LOCK_TIMEOUT_MILLIS = SilenceAfter.WAKE_LOCK_TIMEOUT.inWholeMilliseconds

        fun start(context: Context) {
            context.startForegroundService(Intent(context, TimerService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, TimerService::class.java).setAction(TimerIntents.ACTION_SERVICE_STOP),
            )
        }
    }
}
