package de.jeanlucmakiola.clockula

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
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

        RingNotifications.createChannels(this)
        TimerNotifications.createChannel(this)
        StopwatchNotifications.createChannel(this)

        // The same three steps as a BOOT_COMPLETED, and taken through the engine
        // rather than one by one so the whole pass runs under the engine's lock:
        // a cold start caused by the fire broadcast must not interleave its
        // read-modify-write over `alarm_states` with the fire's own.
        scope.launch {
            settleTimerVibrate()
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

        // Never completes on its own — it is the widgets' one refresh trigger
        // for as long as the process lives (M10, docs/PLAN.md §9).
        scope.launch { widgetSync.run() }
    }

    /**
     * Ahead of the engines' pass, because the boot gate writes the store and
     * "nothing written yet" is half of how a fresh install is told apart. Never
     * in the way of that pass: a failure here leaves the setting unsettled,
     * which reads as the old behaviour (#22).
     */
    private suspend fun settleTimerVibrate() {
        try {
            settings.settleTimerVibrate(freshInstall = isFreshInstall())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Unsettled reads as the old behaviour. The next launch tries again,
            // and by then the store is no longer empty, so even a fresh install
            // settles on the alarm default: vibrating, the safe side to err on.
        }
    }

    /** Never updated since it was installed. Unknown reads as not fresh: the safe side. */
    private fun isFreshInstall(): Boolean = runCatching {
        val info = packageManager.getPackageInfo(packageName, 0)
        info.firstInstallTime == info.lastUpdateTime
    }.getOrDefault(false)
}
