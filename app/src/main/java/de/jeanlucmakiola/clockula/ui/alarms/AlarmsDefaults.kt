package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal object AlarmsDefaults {
    /** Half the readout's unit, so the line is never more than 30 s stale (M5 D9). */
    val NextFireTick: Duration = 30.seconds

    /** The band the FAB occupies: its 56 dp plus the 16 dp margin. */
    val FabBand: Dp = 72.dp

    val ListBottomPadding: Dp = 8.dp
}
