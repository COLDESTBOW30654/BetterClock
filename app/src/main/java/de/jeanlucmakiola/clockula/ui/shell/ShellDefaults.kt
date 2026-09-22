package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The pill's measurements, and the cadence its readout advances on. */
object ShellDefaults {
    val LivePillHeight: Dp = 56.dp

    val LivePillMargin: Dp = 16.dp

    /** Height + margin — what tab content keeps clear while the pill is up. */
    val LivePillBand: Dp = LivePillHeight + LivePillMargin

    /**
     * One second: the pill formats to whole seconds, so anything faster is
     * recomposition nobody can see. The stopwatch tab's centisecond readout
     * asks the ticker for its own period, `StopwatchDefaults.ReadoutTick`
     * (~60 Hz), and only while the stopwatch is running (M7 D9).
     */
    val PillTick: Duration = 1.seconds
}

/**
 * Extra bottom inset a tab's content should add. Zero when no pill is showing.
 *
 * `compositionLocalOf`, not the static form: the value changes whenever the
 * pill comes and goes, and a static local would recompose the whole subtree.
 */
val LocalLivePillInset: ProvidableCompositionLocal<Dp> = compositionLocalOf { 0.dp }
