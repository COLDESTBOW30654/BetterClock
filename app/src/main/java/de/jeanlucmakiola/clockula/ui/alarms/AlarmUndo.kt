package de.jeanlucmakiola.clockula.ui.alarms

import de.jeanlucmakiola.clockula.domain.alarm.DeletedAlarm
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.ui.common.UndoSlot
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one deleted alarm an Undo can still bring back.
 *
 * A singleton rather than ViewModel state, because the two places that delete
 * are not the place that offers the Undo. The editor is popped the moment its
 * alarm is gone, so its ViewModel is cleared before any chip could be
 * answered; the list underneath shows the chip instead, and reads the
 * deletion from here. Held until the chip is answered, times out or is
 * left unanswered ([de.jeanlucmakiola.clockula.ui.common.UndoChipBand]).
 */
@Singleton
class AlarmUndo @Inject constructor(clock: ElapsedRealtimeClock) : UndoSlot<DeletedAlarm>(clock)
