package de.jeanlucmakiola.clockula.ui.stopwatch

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal object StopwatchDefaults {
    /** ~60 Hz — the display's own cadence, and it only runs while running (D9). */
    val ReadoutTick: Duration = 16.milliseconds

    val ListBottomPadding: Dp = 8.dp
}
