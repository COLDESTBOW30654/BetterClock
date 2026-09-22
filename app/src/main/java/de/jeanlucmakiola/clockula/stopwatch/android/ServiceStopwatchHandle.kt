package de.jeanlucmakiola.clockula.stopwatch.android

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.stopwatch.StopwatchServiceHandle
import de.jeanlucmakiola.clockula.stopwatch.service.StopwatchService
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts and stops the one stopwatch foreground service. The service is a
 * readout and a control surface, never the timekeeper — the persisted monotonic
 * anchor is (D3).
 */
@Singleton
class ServiceStopwatchHandle @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : StopwatchServiceHandle {

    override fun sync(active: Boolean) {
        // Both ways in `runCatching`: a refused start costs the user a shade
        // entry, never a measurement — the persisted anchor is the timekeeper.
        runCatching {
            if (active) StopwatchService.start(context) else StopwatchService.stop(context)
        }
    }
}
