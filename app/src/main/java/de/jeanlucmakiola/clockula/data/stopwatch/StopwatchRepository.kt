package de.jeanlucmakiola.clockula.data.stopwatch

import de.jeanlucmakiola.clockula.domain.Lap
import de.jeanlucmakiola.clockula.domain.StopwatchRun
import kotlinx.coroutines.flow.Flow

interface StopwatchRepository {
    fun run(): Flow<StopwatchRun>
    fun laps(): Flow<List<Lap>>
    suspend fun currentRun(): StopwatchRun

    /** How many laps are recorded right now. Never materialises the rows. */
    suspend fun lapCount(): Int

    /** From IDLE: a fresh run, laps cleared. From PAUSED: resume, laps kept. No-op when RUNNING. */
    suspend fun start()

    suspend fun pause()

    /** Back to IDLE at zero; deletes every lap. */
    suspend fun reset()

    /** Marks a lap at the current elapsed value. Returns null unless the stopwatch is RUNNING. */
    suspend fun lap(): Lap?

    /** PAUSED at the banked `accumulated`, discarding the segment the reboot lost. No-op otherwise. */
    suspend fun pauseAfterReboot()
}
