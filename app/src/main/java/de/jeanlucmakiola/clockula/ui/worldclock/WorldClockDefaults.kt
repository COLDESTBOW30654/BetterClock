package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

internal object WorldClockDefaults {
    /**
     * Aligned to the wall clock, so the readouts change on the boundary itself
     * rather than up to a cadence late: the minute when seconds are off, the
     * second only when the user asked for them (D18, #23).
     */
    val MinuteTick: Duration = 1.minutes

    val SecondTick: Duration = 1.seconds

    fun tickFor(showSeconds: Boolean): Duration = if (showSeconds) SecondTick else MinuteTick

    val HeroFaceSize: Dp = 200.dp

    val ListBottomPadding: Dp = 8.dp
}
