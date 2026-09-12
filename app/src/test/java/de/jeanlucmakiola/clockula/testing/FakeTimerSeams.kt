package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRingStateStore
import de.jeanlucmakiola.clockula.timer.AlarmRingStatus
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.timer.TimerScheduler
import de.jeanlucmakiola.clockula.timer.TimerServiceHandle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The expiry slot, held as **the value it currently holds** rather than as a
 * call log: a test then asserts what AlarmManager would be holding, which is
 * the thing that wakes the device (M3's shape, M6 D30).
 */
class FakeTimerScheduler : TimerScheduler {

    var expiryAt: Duration? = null
        private set

    private val log = mutableListOf<Duration?>()

    /** Every transition, in order — null for a cancel. */
    val scheduled: List<Duration?> get() = log.toList()

    override fun scheduleExpiry(at: Duration) {
        expiryAt = at
        log += at
    }

    override fun cancelExpiry() {
        expiryAt = null
        log += null
    }
}

/** The foreground service's up/down transitions, in order — the order is the contract (D6). */
class FakeTimerServiceHandle : TimerServiceHandle {

    var active: Boolean = false
        private set

    private val log = mutableListOf<Boolean>()

    val transitions: List<Boolean> get() = log.toList()

    override fun sync(active: Boolean) {
        this.active = active
        log += active
    }
}

/** "Is an alarm ringing", as a settable boolean whose flow re-emits (D9). */
class FakeAlarmRingStatus(ringing: Boolean = false) : AlarmRingStatus {

    private val state = MutableStateFlow(ringing)

    var ringing: Boolean
        get() = state.value
        set(value) {
            state.value = value
        }

    override fun isRinging(): Flow<Boolean> = state

    override suspend fun currentlyRinging(): Boolean = state.value
}

/**
 * A real [de.jeanlucmakiola.clockula.timer.TimerEngine] over a caller-supplied
 * repository and an in-memory store — the pill's arrangement (D25), where the
 * repository is the one whose call log the older cases assert on.
 */
class TimerEngineSeams(
    val timers: TimerRepository,
    now: Instant = T0,
    uptime: Duration = Duration.ZERO,
) {
    val store: PrefStore = PrefStore(InMemoryPreferencesDataStore())
    val settings: SettingsPrefs = SettingsPrefs(store)
    val ringState: TimerRingStateStore = TimerRingStateStore(store)
    val scheduler: FakeTimerScheduler = FakeTimerScheduler()
    val service: FakeTimerServiceHandle = FakeTimerServiceHandle()
    val alarmRing: FakeAlarmRingStatus = FakeAlarmRingStatus()
    val rebootRepair: RecordingRebootRepair = RecordingRebootRepair()
    val wallClock: FakeWallClock = FakeWallClock(now)
    val elapsed: FakeElapsedRealtimeClock = FakeElapsedRealtimeClock(uptime)

    val engine: TimerEngine = TimerEngine(
        timers = timers,
        settings = settings,
        ringState = ringState,
        scheduler = scheduler,
        service = service,
        alarmRing = alarmRing,
        rebootRepair = rebootRepair,
        elapsed = elapsed,
        wall = wallClock,
    )
}
