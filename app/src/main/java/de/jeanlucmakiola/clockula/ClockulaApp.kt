package de.jeanlucmakiola.clockula

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.jeanlucmakiola.floret.crash.CrashConfig
import de.jeanlucmakiola.floret.crash.CrashReporter

/**
 * Application entry point. Registered as android:name=".ClockulaApp".
 *
 * For now this is Hilt init plus crash capture. From M3 it also owns the launch-
 * time alarm re-sync: an alarm's next fire time is resolved against the current
 * zone, never stored absolutely (docs/PLAN.md §4), so anything that could have
 * moved while the app was closed has to be re-resolved before the user can see
 * a stale one.
 */
@HiltAndroidApp
class ClockulaApp : Application() {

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
    }
}
