package de.jeanlucmakiola.clockula.system

import de.jeanlucmakiola.clockula.data.prefs.BootStateStore
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.time.BootIdProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The boot-id gate. Once per boot it re-anchors running timers and pauses the
 * stopwatch, both of which hold monotonic anchors a reboot invalidated. The gate
 * is persisted rather than held in memory, so a process death inside a boot does
 * not make the repair run twice — and a `BOOT_COMPLETED` the system never
 * delivered still gets repaired at the next launch.
 */
@Singleton
open class RebootRepair @Inject constructor(
    private val bootIds: BootIdProvider,
    private val bootState: BootStateStore,
    private val timers: TimerRepository,
    private val stopwatch: StopwatchRepository,
) {
    /**
     * True when this is the first call of a new boot (including the very first
     * run ever, where there is no stored id). Idempotent within a boot.
     */
    open suspend fun repairIfRebooted(): Boolean {
        val current = bootIds.current()
        val last = bootState.lastBootId()
        if (last != null && last.isSameBootAs(current)) return false

        timers.repairAfterReboot()
        stopwatch.pauseAfterReboot()
        bootState.setLastBootId(current)
        return true
    }
}
