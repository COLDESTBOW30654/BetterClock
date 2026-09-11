package de.jeanlucmakiola.clockula.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import kotlin.time.Instant

/** The snoozed notification — the one surface the engine posts directly. */
interface AlarmNotifier {
    fun showSnoozed(alarm: Alarm, until: Instant)

    fun clearSnoozed(alarmId: Long)
}
