package de.jeanlucmakiola.clockula.alarm

import de.jeanlucmakiola.clockula.domain.alarm.CapabilitySnapshot

/** What the platform will currently let the app do, read afresh. */
interface AlarmCapabilities {
    fun snapshot(): CapabilitySnapshot
}
