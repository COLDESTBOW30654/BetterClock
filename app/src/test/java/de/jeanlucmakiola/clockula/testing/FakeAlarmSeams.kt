package de.jeanlucmakiola.clockula.testing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.alarm.AlarmNotifier
import de.jeanlucmakiola.clockula.alarm.AlarmScheduler
import de.jeanlucmakiola.clockula.alarm.DeviceStateReader
import de.jeanlucmakiola.clockula.alarm.RingCoordinator
import de.jeanlucmakiola.clockula.data.prefs.BootStateStore
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerDraft
import de.jeanlucmakiola.clockula.domain.alarm.CapabilitySnapshot
import de.jeanlucmakiola.clockula.domain.alarm.ScheduleMode
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotice
import de.jeanlucmakiola.clockula.domain.selfcheck.DeviceState
import de.jeanlucmakiola.clockula.domain.time.BootId
import de.jeanlucmakiola.clockula.domain.time.BootIdProvider
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.system.RebootRepair
import de.jeanlucmakiola.floret.prefs.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant

/** One registration in one of the AlarmManager slots. */
data class Registration(val fireAt: Instant, val alarmId: Long)

/**
 * The AlarmManager seam. Each slot is held as the value it currently holds, so
 * a test asserts on what the system would be showing rather than on a call log
 * — except for the cancels, which have no other observable shape.
 */
class FakeAlarmScheduler(
    var mode: ScheduleMode = ScheduleMode.EXACT_ALARM_CLOCK,
) : AlarmScheduler {

    var next: Registration? = null
        private set

    var autoSilence: Registration? = null
        private set

    var cancelNextCount: Int = 0
        private set

    /** How much AlarmManager traffic the slot has seen — D12's cheap interactions cost none. */
    var scheduleNextCalls: Int = 0
        private set

    var cancelAutoSilenceCount: Int = 0
        private set

    override fun scheduleNext(fireAt: Instant, alarmId: Long): ScheduleMode {
        scheduleNextCalls++
        next = Registration(fireAt, alarmId)
        return mode
    }

    override fun cancelNext() {
        cancelNextCount++
        next = null
    }

    override fun scheduleAutoSilence(at: Instant, alarmId: Long) {
        autoSilence = Registration(at, alarmId)
    }

    override fun cancelAutoSilence() {
        cancelAutoSilenceCount++
        autoSilence = null
    }

    /** The upcoming-alarm check (#16), held as the instant it would wake at. */
    var upcomingCheck: Instant? = null
        private set

    override fun scheduleUpcomingCheck(at: Instant) {
        upcomingCheck = at
    }

    override fun cancelUpcomingCheck() {
        upcomingCheck = null
    }

    override fun systemNextAlarm(): Instant? = next?.fireAt

    var nextOwnerPackage: String? = null

    override fun systemNextAlarmOwnerPackage(): String? = nextOwnerPackage
}

/** What the ring coordinator was told to do, in order — the order is the contract (D7). */
sealed interface RingEvent {
    data class Started(val alarmId: Long) : RingEvent
    data class Stopped(val alarmId: Long) : RingEvent
}

class FakeRingCoordinator : RingCoordinator {

    private val state = MutableStateFlow<Long?>(null)

    val events: MutableList<RingEvent> = mutableListOf()

    override val ringing: StateFlow<Long?> = state.asStateFlow()

    override fun startRinging(alarmId: Long) {
        events += RingEvent.Started(alarmId)
        state.value = alarmId
    }

    /**
     * Deliberately unconditional, exactly like `ServiceRingCoordinator`: there
     * is one ring service and stopping it stops whatever it is playing, whoever
     * asked. A fake that only cleared its own alarm would hide a caller that
     * silences someone else's ring.
     */
    override fun stopRinging(alarmId: Long) {
        events += RingEvent.Stopped(alarmId)
        state.value = null
    }
}

class FakeAlarmNotifier : AlarmNotifier {

    val shown: MutableList<Pair<Long, Instant>> = mutableListOf()

    val cleared: MutableList<Long> = mutableListOf()

    override fun showSnoozed(alarm: Alarm, until: Instant) {
        shown += alarm.id to until
    }

    override fun clearSnoozed(alarmId: Long) {
        cleared += alarmId
    }

    /** The upcoming notices as the shade would show them now (#16). */
    var upcoming: List<UpcomingNotice> = emptyList()
        private set

    /** Set to make the next sync throw, as a broken notification service might. */
    var failUpcoming: Boolean = false

    override fun showUpcoming(notices: List<UpcomingNotice>) {
        check(!failUpcoming) { "notification service unavailable" }
        upcoming = notices
    }
}

class FakeAlarmCapabilities(
    var snapshot: CapabilitySnapshot = CapabilitySnapshot(
        canScheduleExactAlarms = true,
        canUseFullScreenIntent = true,
        notificationsEnabled = true,
    ),
) : AlarmCapabilities {
    override fun snapshot(): CapabilitySnapshot = snapshot
}

/** A canned self-check read, swappable per test; defaults to an all-clear [DeviceState]. */
class FakeDeviceStateReader(
    var state: DeviceState = DeviceState(
        sdkInt = 34,
        canScheduleExactAlarms = true,
        notificationsEnabled = true,
        alarmChannelBlocked = false,
        canUseFullScreenIntent = true,
        ignoringBatteryOptimizations = true,
        backgroundRestricted = false,
        interruptionFilter = 1, // NotificationManager.INTERRUPTION_FILTER_ALL
        alarmStreamVolume = 5,
        alarmStreamMaxVolume = 7,
        manufacturer = "Google",
        ownPackageName = "de.jeanlucmakiola.clockula",
        systemNextAlarm = null,
        systemNextAlarmOwnerPackage = null,
        expectedNextFire = null,
    ),
) : DeviceStateReader {
    var reads: Int = 0
        private set

    override suspend fun read(): DeviceState {
        reads++
        return state
    }
}

/** The device's zone, which a test can change under a scheduled alarm. */
class FakeZoneProvider(
    var zone: ZoneId = BERLIN,
    var availableIds: Set<String> = ZoneId.getAvailableZoneIds(),
) : ZoneProvider {
    override fun current(): ZoneId = zone

    override fun available(): Set<String> = availableIds
}

class FakeBootIdProvider(
    var bootId: BootId = BootId(bootCount = 1, approximateBootInstant = T0),
) : BootIdProvider {
    override fun current(): BootId = bootId
}

/** A [TimerRepository] that records only the one call the reboot gate makes. */
class RecordingTimerRepository : TimerRepository {

    var repairCalls: Int = 0
        private set

    override suspend fun repairAfterReboot() {
        repairCalls++
    }

    override fun timers(): Flow<List<Timer>> = TODO("not used by the reboot gate")
    override fun timer(id: Long): Flow<Timer?> = TODO("not used by the reboot gate")
    override suspend fun find(id: Long): Timer? = TODO("not used by the reboot gate")
    override suspend fun create(draft: TimerDraft): Long = TODO("not used by the reboot gate")
    override suspend fun rename(id: Long, label: String): Unit = TODO("not used by the reboot gate")
    override suspend fun delete(id: Long): Unit = TODO("not used by the reboot gate")
    override suspend fun restore(timer: Timer): Boolean = TODO("not used by the reboot gate")
    override suspend fun putBack(timer: Timer): Unit = TODO("not used by the reboot gate")
    override suspend fun start(id: Long): Unit = TODO("not used by the reboot gate")
    override suspend fun pause(id: Long): Unit = TODO("not used by the reboot gate")
    override suspend fun reset(id: Long): Unit = TODO("not used by the reboot gate")
    override suspend fun addTime(id: Long, extra: Duration): Unit = TODO("not used by the reboot gate")
    override suspend fun markExpired(id: Long): Unit = TODO("not used by the reboot gate")
    override suspend fun setDuration(id: Long, duration: Duration): Unit =
        TODO("not used by the reboot gate")
    override suspend fun setRingtoneUri(id: Long, uri: String?): Unit =
        TODO("not used by the reboot gate")
    override suspend fun reorder(idsInOrder: List<Long>): Unit = TODO("not used by the reboot gate")
    override suspend fun reanchorWallClocks(): Unit = TODO("not used by the reboot gate")
}

/** A [StopwatchRepository] that records only the one call the reboot gate makes. */
class RecordingStopwatchRepository : StopwatchRepository {

    var pauseCalls: Int = 0
        private set

    override suspend fun pauseAfterReboot() {
        pauseCalls++
    }

    override fun run(): Flow<StopwatchRun> = TODO("not used by the reboot gate")
    override fun laps(): Flow<List<Lap>> = TODO("not used by the reboot gate")
    override suspend fun currentRun(): StopwatchRun = TODO("not used by the reboot gate")
    override suspend fun lapCount(): Int = TODO("not used by the reboot gate")
    override suspend fun start(): Unit = TODO("not used by the reboot gate")
    override suspend fun pause(): Unit = TODO("not used by the reboot gate")
    override suspend fun reset(): Unit = TODO("not used by the reboot gate")
    override suspend fun lap(): Lap? = TODO("not used by the reboot gate")
}

/** A DataStore with no file behind it, for collaborators a test never exercises. */
class InMemoryPreferencesDataStore : DataStore<Preferences> {

    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

/**
 * The reboot gate as the engine sees it: it answers [rebooted] and counts the
 * calls, so "the engine repaired before it rescheduled" is assertable without
 * a DataStore file.
 */
class RecordingRebootRepair(
    var rebooted: Boolean = false,
) : RebootRepair(
    bootIds = FakeBootIdProvider(),
    bootState = BootStateStore(PrefStore(InMemoryPreferencesDataStore())),
    timers = RecordingTimerRepository(),
    stopwatch = RecordingStopwatchRepository(),
) {
    var calls: Int = 0
        private set

    override suspend fun repairIfRebooted(): Boolean {
        calls++
        return rebooted
    }
}
