package de.jeanlucmakiola.clockula.data.time

import android.os.SystemClock
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import javax.inject.Inject

/** The device's calendar time. Moves with the user, the network and DST. */
class SystemWallClock @Inject constructor() : WallClock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(System.currentTimeMillis())
}

/**
 * Milliseconds since boot, including deep sleep. Never decreases within a boot
 * and no setting can move it — which is exactly why a running timer and the
 * stopwatch anchor on it.
 */
class SystemElapsedRealtimeClock @Inject constructor() : ElapsedRealtimeClock {
    override fun elapsedRealtime(): Duration = SystemClock.elapsedRealtime().milliseconds
}
