package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.temporal.ChronoUnit
import kotlin.time.Duration
import kotlin.time.toKotlinDuration

internal object WorldClockDefaults {
    /**
     * The unit every time on the tab is truncated to: the minute, or the second
     * only when the user asked for them (D18, #23).
     */
    fun unitFor(showSeconds: Boolean): ChronoUnit = if (showSeconds) ChronoUnit.SECONDS else ChronoUnit.MINUTES

    /**
     * The tab's cadence, aligned to the wall clock through
     * `Ticker.alignedTicks` so the readouts change on the boundary itself.
     * Derived from [unitFor], so the readouts and the cadence cannot drift apart.
     */
    fun tickFor(showSeconds: Boolean): Duration = unitFor(showSeconds).duration.toKotlinDuration()

    val HeroFaceSize: Dp = 200.dp

    val ListBottomPadding: Dp = 8.dp
}
