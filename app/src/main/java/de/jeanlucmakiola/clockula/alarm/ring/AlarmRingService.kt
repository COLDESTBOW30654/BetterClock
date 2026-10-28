package de.jeanlucmakiola.clockula.alarm.ring

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.alarm.RingPresentationPolicy
import de.jeanlucmakiola.clockula.domain.alarm.RingSession
import de.jeanlucmakiola.clockula.domain.ring.RingFallbackPolicy
import de.jeanlucmakiola.clockula.domain.ring.SilenceAfter
import de.jeanlucmakiola.clockula.ring.ForegroundRingScreen
import de.jeanlucmakiola.clockula.ring.RingAudioPlayer
import de.jeanlucmakiola.clockula.ring.RingVibrator
import de.jeanlucmakiola.clockula.ui.ring.AlarmRingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The ring itself: a foreground service so the alarm keeps sounding whatever the
 * app is doing, and so a process kill mid-ring is something the system restores
 * rather than something that silences the user's alarm.
 *
 * The session is read back from storage on every start rather than carried in
 * the intent, so a service the system recreated knows exactly as much as one the
 * engine started.
 */
@AndroidEntryPoint
class AlarmRingService : Service() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    lateinit var capabilities: AlarmCapabilities

    @Inject
    lateinit var settings: SettingsPrefs

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val audio by lazy { RingAudioPlayer(this) }
    private val vibrator by lazy { RingVibrator(this) }

    private var wakeLock: PowerManager.WakeLock? = null
    private var ringing: Job? = null

    /** The alarm this service last asked a ring screen for. */
    private var screenFor: Long? = null

    /** The notification last posted, put back as it was when the user swipes it away. */
    private var posted: Notification? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stop()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_REPOST) {
            // The ring is untouched; only its notification comes back. A
            // service the system recreated has nothing to repost yet, so it
            // starts the ring as any other start would.
            posted?.let {
                getSystemService(NotificationManager::class.java)
                    .notify(RingNotifications.RING_NOTIFICATION_ID, it)
                return START_REDELIVER_INTENT
            }
        }

        // The whole ring is released, not just the coroutine: cancelling the job
        // alone would orphan a MediaPlayer the previous start had already
        // prepared, and an orphaned looping alarm cannot be stopped again.
        releaseRing()
        // Before any suspension point, and on every path: the platform gives a
        // foreground service a few seconds to post its notification, and a
        // database read is not something to spend them on.
        startForegroundPreparing()
        // Also before the read: the fire broadcast's own wake lock is gone by now.
        acquireWakeLock()
        ringing = scope.launch {
            val session = engine.ringSession()
            if (session == null) {
                // Dismissed between the start and here: nothing to ring.
                stop()
                return@launch
            }
            ring(session)
            openScreen(session)
        }
        // Re-delivered rather than dropped: a killed ring is resumed with the
        // same intent, and the session is re-read from storage anyway.
        return START_REDELIVER_INTENT
    }

    override fun onDestroy() {
        releaseRing()
        scope.cancel()
        super.onDestroy()
    }

    private fun ring(session: RingSession) {
        startForeground(session)

        // Vibration first: the sound may take seconds to open when another app
        // plays it, and the ring must not be still until then.
        if (RingFallbackPolicy.vibrationRequired(audioAvailable = true, vibrateSetting = session.settings.vibrate)) {
            vibrator.start()
        }
        audio.start(
            scope = scope,
            ringtoneUri = session.settings.ringtoneUri,
            rampSeconds = session.settings.volumeRampSeconds,
            // Silence is not one of the outcomes: with no audio source at all
            // the alarm vibrates even when the user switched vibration off.
            onSilenced = vibrator::start,
        )
    }

    /**
     * Where the full-screen intent would only show a heads-up. The screen
     * reads its session once, so one already up is left alone only when it
     * is this alarm's: a restart must not reset a half-done challenge, but
     * an alarm that took over needs a screen of its own.
     */
    private suspend fun openScreen(session: RingSession) {
        val screen = AlarmRingActivity::class.java
        ForegroundRingScreen.launch(
            context = this,
            screen = screen,
            screenShowing = screenFor == session.alarm.id && ForegroundRingScreen.isShowing(screen),
            overOtherApps = settings.ringOverOtherApps.first(),
        )
        screenFor = session.alarm.id
    }

    /**
     * The placeholder the service goes foreground with immediately; [ring]
     * replaces it with the alarm's own notification as soon as the session is
     * read. Same channel and same id, so the user sees one notification — and
     * the placeholder is the first post, so it is the one that opens the ring
     * screen.
     */
    private fun startForegroundPreparing() {
        startForeground(RingNotifications.preparing(this, presentation(), repostPendingIntent()))
    }

    private fun startForeground(session: RingSession) {
        startForeground(
            RingNotifications.ringing(
                context = this,
                session = session,
                presentation = presentation(),
                repost = repostPendingIntent(),
            ),
        )
    }

    private fun presentation() = RingPresentationPolicy.forCapabilities(capabilities.snapshot())

    private fun repostPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        AlarmIntents.REQUEST_REPOST,
        Intent(this, AlarmRingService::class.java).setAction(ACTION_REPOST),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun startForeground(notification: Notification) {
        posted = notification
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // systemExempted: Android's own guidance names an app holding an
            // exact-alarm permission and continuing an alarm in the background.
            startForeground(
                RingNotifications.RING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED,
            )
        } else {
            startForeground(RingNotifications.RING_NOTIFICATION_ID, notification)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock != null) return
        val power = getSystemService(PowerManager::class.java)
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            runCatching { acquire(WAKE_LOCK_TIMEOUT_MILLIS) }
        }
    }

    private fun releaseRing() {
        ringing?.cancel()
        ringing = null
        audio.stop()
        vibrator.stop()
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
    }

    private fun stop() {
        releaseRing()
        posted = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val ACTION_STOP = AlarmIntents.ACTION_DISMISS + ".SERVICE_STOP"
        private const val ACTION_REPOST = AlarmIntents.ACTION_DISMISS + ".SERVICE_REPOST"
        private const val WAKE_LOCK_TAG = "clockula:alarm-ring"

        /** A backstop on the backstop, shared with the other ring service. */
        private val WAKE_LOCK_TIMEOUT_MILLIS = SilenceAfter.WAKE_LOCK_TIMEOUT.inWholeMilliseconds

        fun start(context: Context) {
            context.startForegroundService(Intent(context, AlarmRingService::class.java))
        }

        /**
         * `stopService` rather than a stop command: a command is a service
         * start, which throws from the background once the service is gone,
         * and a dismiss must never fail halfway through its writes.
         */
        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmRingService::class.java))
        }
    }
}
