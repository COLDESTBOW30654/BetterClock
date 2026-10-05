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

    /** The 8 dp spacing step, so the grid's gaps are the system's rather than ours. */
    val KeypadKeyGap: Dp = 8.dp

    /**
     * The setup screen's own, larger keys: it has the whole screen and nothing
     * else competing for it, so the keypad — the one thing that screen does —
     * takes the emphasis a shared, dialog-sized keypad can't afford.
     */
    val KeypadKeySizeLarge: Dp = 92.dp
    val KeypadKeyGapLarge: Dp = 14.dp

    /**
     * The smallest a large keypad shrinks to when the screen is short
     * ([keypadSizing]): the 48 dp touch-target minimum.
     */
    val KeypadKeySizeMin: Dp = 48.dp
}
