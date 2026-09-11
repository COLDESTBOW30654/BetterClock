package de.jeanlucmakiola.clockula

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.floret.crash.CrashConfig
import de.jeanlucmakiola.floret.crash.CrashReporter
import de.jeanlucmakiola.floret.di.ApplicationScope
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
    @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // Install first thing so startup crashes are captured too (privacy-
        // respecting, on-device; the user submits the report by hand).
        CrashReporter.install(
            this,
            CrashConfig(
                appLabel = getString(R.string.app_name),
                newIssueUrl = getString(R.string.report_issue_url),
                chooseIssueUrl = getString(R.string.report_issue_url),
                issueTitle = getString(R.string.crash_report_issue_title),
            ),
        )

        RingNotifications.createChannels(this)

        // The same three steps as a BOOT_COMPLETED, and taken through the engine
        // rather than one by one so the whole pass runs under the engine's lock:
        // a cold start caused by the fire broadcast must not interleave its
        // read-modify-write over `alarm_states` with the fire's own.
        scope.launch { engine.onBootCompleted() }
    }
}
