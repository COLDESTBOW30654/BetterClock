package de.jeanlucmakiola.clockula.data.time

import android.os.SystemClock
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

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

/** The device's zone, read afresh on every call so a zone change is picked up. */
@Singleton
class SystemZoneProvider @Inject constructor() : ZoneProvider {
    override fun current(): java.time.ZoneId = java.time.ZoneId.systemDefault()

    /** The device's own tzdata, so the picker offers the zones this build knows. */
    override fun available(): Set<String> = java.time.ZoneId.getAvailableZoneIds()
}
