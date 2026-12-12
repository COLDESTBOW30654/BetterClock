package de.jeanlucmakiola.clockula.ui.timers

import de.jeanlucmakiola.clockula.domain.Timer

/** What the Timers tab's Undo chip puts back: a deleted timer, or a stopped one (#36). */
data class TimerUndo(val timer: Timer, val stopped: Boolean)
