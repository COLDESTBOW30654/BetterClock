package de.jeanlucmakiola.clockula

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.alarm.ring.UpcomingNotifications
import de.jeanlucmakiola.clockula.bedtime.BedtimeEngine
import de.jeanlucmakiola.clockula.bedtime.android.AndroidBedtimeNotifier
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.ring.ForegroundRingScreen
import de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine
import de.jeanlucmakiola.clockula.stopwatch.service.StopwatchNotifications
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.timer.service.TimerNotifications
import de.jeanlucmakiola.clockula.widget.WidgetSync
import de.jeanlucmakiola.floret.crash.CrashConfig
import de.jeanlucmakiola.floret.crash.CrashReporter
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Application entry point. Registered as android:name=".ClockulaApp".
 *
 * Hilt init, crash capture, and the launch-time alarm re-sync: an alarm's next
 * fire time is resolved against the current zone, never stored absolutely
 * (docs/PLAN.md §4), so anything that could have moved while the app was closed
 * is re-resolved before the user can see a stale one. The same pass closes the
 * reboot's blind spot — a `BOOT_COMPLETED` the system never delivered is still
 * repaired here, because the boot gate is persisted rather than in memory.
 */
@HiltAndroidApp
class ClockulaApp : Application() {

    @Inject
    lateinit var engine: AlarmEngine

    @Inject
    lateinit var timerEngine: TimerEngine

    @Inject
    lateinit var stopwatchEngine: StopwatchEngine

    @Inject
    lateinit var bedtimeEngine: BedtimeEngine

    @Inject
    lateinit var widgetSync: WidgetSync

    @Inject
    lateinit var settings: SettingsPrefs

    @Inject
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Install first thing so startup crashes are captured too (privacy-
        // respecting, on-device; the user submits the report by hand).
        CrashReporter.install(
            this,
            CrashConfig(
                appLabel = getString(R.string.app_brand_name),
                newIssueUrl = getString(R.string.report_issue_url),
                chooseIssueUrl = getString(R.string.report_issue_url),
            ),
        )

        ForegroundRingScreen.track(this)
        RingNotifications.createChannels(this)
        UpcomingNotifications.createChannel(this)
        TimerNotifications.createChannel(this)
        StopwatchNotifications.createChannel(this)
        AndroidBedtimeNotifier.createChannel(this)

        // The same three steps as a BOOT_COMPLETED, and taken through the engine
        // rather than one by one so the whole pass runs under the engine's lock:
        // a cold start caused by the fire broadcast must not interleave its
        // read-modify-write over `alarm_states` with the fire's own.
        scope.launch {
            try {
                launchPasses()
            } finally {
                // Last and guarded, like every bedtime call on a shared path,
                // and in a finally so a failure above cannot cost it its pass:
                // a force stop clears its AlarmManager slot too, and may have
                // slept through a bedtime or wake-up, so both are caught up here.
                runCatching { bedtimeEngine.resync() }
            }
        }

        // Never completes on its own — it is the widgets' and the Quick
        // Settings tiles' one refresh trigger for as long as the process
        // lives (M10, docs/PLAN.md §9; #26).
        scope.launch { widgetSync.run() }

        scope.launch { settleTimerVibrate() }
    }

    /** Off the engines' pass: a preference copy has no business delaying an alarm. */
    private suspend fun settleTimerVibrate() {
        try {
            settings.settleTimerVibrate()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Until it lands timers vibrate, the default; the next launch tries again.
        }
    }

    private suspend fun launchPasses() {
        engine.onBootCompleted()
        // After the alarm engine's pass, and idempotent within a boot: the
        // boot-id gate makes the second repair a no-op, so neither engine
        // depends on the other's ordering (M6 D21). Process death costs the
        // timers nothing — the anchors and the AlarmManager slot survive it —
        // but the service may not have, so this brings it back.
        timerEngine.onBootCompleted()
        // And the third, after the other two. Process death costs the
        // stopwatch nothing — the run is in DataStore and the laps in Room —
        // but the service may not have survived it, so this brings it back;
        // and if this is a new boot the gate above has already repaired the
        // run, leaving it paused at what it banked (M7 D17).
        stopwatchEngine.onBootCompleted()
    }
}
