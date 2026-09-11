package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlin.time.Duration
import kotlin.time.Instant

/** A wall clock the test moves by hand — including backwards, as a user can. */
class FakeWallClock(var instant: Instant = T0) : WallClock {
    override fun now(): Instant = instant

    fun advance(by: Duration) {
        instant += by
    }
}

/** A monotonic clock the test moves by hand. [reboot] is the only way it goes back. */
class FakeElapsedRealtimeClock(var value: Duration = Duration.ZERO) : ElapsedRealtimeClock {
    override fun elapsedRealtime(): Duration = value

    fun advance(by: Duration) {
        value += by
    }

    /** What a reboot looks like to this clock: back to (near) zero. */
    fun reboot(uptime: Duration = Duration.ZERO) {
        value = uptime
    }
}
