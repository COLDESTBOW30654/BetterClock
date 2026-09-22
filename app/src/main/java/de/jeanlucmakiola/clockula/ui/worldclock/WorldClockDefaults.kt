package de.jeanlucmakiola.clockula.ui.worldclock

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal object WorldClockDefaults {
    /** 200 ms — the second hand is never a fifth of a second behind (D18). */
    val Tick: Duration = 200.milliseconds

    val HeroFaceSize: Dp = 200.dp

    val ListBottomPadding: Dp = 8.dp
}
