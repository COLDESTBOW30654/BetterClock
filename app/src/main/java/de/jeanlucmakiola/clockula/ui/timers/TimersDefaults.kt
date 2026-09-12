package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal object TimersDefaults {
    /** The readout formats to whole seconds, so one second is its own resolution. */
    val ReadoutTick: Duration = 1.seconds

    /** The band the FAB occupies: its 56 dp plus the 16 dp margin. */
    val FabBand: Dp = 72.dp

    val ListBottomPadding: Dp = 8.dp

    /** Comfortably past the 48 dp minimum: a keypad is aimed at without looking. */
    val KeypadKeySize: Dp = 64.dp
}
