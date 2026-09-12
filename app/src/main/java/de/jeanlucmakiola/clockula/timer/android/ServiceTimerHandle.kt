package de.jeanlucmakiola.clockula.timer.android

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.timer.TimerServiceHandle
import de.jeanlucmakiola.clockula.timer.service.TimerService
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts and stops the one foreground service. Both calls are wrapped in
 * `runCatching`, because the service is a readout and a control surface, never
 * the timekeeper — the stored anchors and the AlarmManager slot are (D6).
 *
 * Starting it from the background is permitted on every path M6 uses: a user
 * action in a visible app, `BOOT_COMPLETED` and an exact-alarm callback are all
 * documented exemptions. A refusal still costs the user nothing that matters.
 */
@Singleton
class ServiceTimerHandle @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : TimerServiceHandle {

    override fun sync(active: Boolean) {
        runCatching {
            if (active) TimerService.start(context) else TimerService.stop(context)
        }
    }
}
