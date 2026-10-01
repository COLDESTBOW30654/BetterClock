package de.jeanlucmakiola.clockula.alarm

import de.jeanlucmakiola.clockula.domain.selfcheck.DeviceState

/** The self-check screen's one Android seam: a fresh read of everything `SelfCheck.evaluate` needs. */
interface DeviceStateReader {
    suspend fun read(): DeviceState
}
