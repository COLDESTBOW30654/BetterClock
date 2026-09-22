package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.stopwatch.StopwatchEngine
import de.jeanlucmakiola.clockula.stopwatch.StopwatchServiceHandle
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The stopwatch service's up/down transitions, in order — the order is the
 * contract (M7 D22). Its timer sibling is [FakeTimerServiceHandle]; the two are
 * separate seams, so a test can prove one path never reaches the other.
 */
class FakeStopwatchServiceHandle : StopwatchServiceHandle {

    var active: Boolean = false
        private set

    private val log = mutableListOf<Boolean>()

    val transitions: List<Boolean> get() = log.toList()

    override fun sync(active: Boolean) {
        this.active = active
        log += active
    }
}

/**
 * A real [StopwatchEngine] over a caller-supplied repository and the two fake
 * clocks — the pill's arrangement (M7 D8), where the repository handed in is
 * the one whose stored record the assertions read.
 */
class StopwatchEngineSeams(
    val stopwatch: StopwatchRepository,
    now: Instant = T0,
    uptime: Duration = Duration.ZERO,
) {
    val service: FakeStopwatchServiceHandle = FakeStopwatchServiceHandle()
    val rebootRepair: RecordingRebootRepair = RecordingRebootRepair()
    val wallClock: FakeWallClock = FakeWallClock(now)
    val elapsed: FakeElapsedRealtimeClock = FakeElapsedRealtimeClock(uptime)

    val engine: StopwatchEngine = StopwatchEngine(
        stopwatch = stopwatch,
        service = service,
        rebootRepair = rebootRepair,
        elapsed = elapsed,
        wall = wallClock,
    )
}
