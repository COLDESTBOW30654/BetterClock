package de.jeanlucmakiola.clockula.alarm

import kotlinx.coroutines.flow.StateFlow

/** Starts and stops the ringing service, and says which alarm is ringing. */
interface RingCoordinator {
    /** The ringing alarm id, or null. Seeded null in a fresh process. */
    val ringing: StateFlow<Long?>

    fun startRinging(alarmId: Long)

    fun stopRinging(alarmId: Long)
}
