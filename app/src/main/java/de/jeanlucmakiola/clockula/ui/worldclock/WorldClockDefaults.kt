package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.temporal.ChronoUnit
import kotlin.time.Duration
import kotlin.time.toKotlinDuration

internal object WorldClockDefaults {
    /**
     * Aligned to the wall clock, so the readouts change on the boundary itself
     * rather than up to a cadence late: the minute when seconds are off, the
     * second only when the user asked for them (D18, #23).
     */
    val MinuteTick: Duration = ChronoUnit.MINUTES.duration.toKotlinDuration()

    val SecondTick: Duration = ChronoUnit.SECONDS.duration.toKotlinDuration()

    /**
     * The unit every time on the tab is truncated to. The tick is derived from
     * it, so the readouts and the cadence cannot drift apart.
     */
    fun unitFor(showSeconds: Boolean): ChronoUnit = if (showSeconds) ChronoUnit.SECONDS else ChronoUnit.MINUTES

    fun tickFor(showSeconds: Boolean): Duration = unitFor(showSeconds).duration.toKotlinDuration()

    val HeroFaceSize: Dp = 200.dp

    val ListBottomPadding: Dp = 8.dp
}
