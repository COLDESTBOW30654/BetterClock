package de.jeanlucmakiola.clockula.alarm

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.alarm.UpcomingNotice
import kotlin.time.Instant

/** The snoozed and upcoming notifications — the surfaces the engine posts directly. */
interface AlarmNotifier {
    fun showSnoozed(alarm: Alarm, until: Instant)

    fun clearSnoozed(alarmId: Long)

    /**
     * Makes the upcoming-alarm notifications exactly [notices]: posts the new
     * ones and removes any that are no longer due (#16). Never throws.
     */
    fun showUpcoming(notices: List<UpcomingNotice>)
}
