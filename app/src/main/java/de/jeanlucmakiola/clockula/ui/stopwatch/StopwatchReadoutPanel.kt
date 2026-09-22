package de.jeanlucmakiola.clockula.ui.stopwatch

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.StopwatchState
import de.jeanlucmakiola.clockula.domain.format.StopwatchFormat
import de.jeanlucmakiola.clockula.ui.theme.ClockulaReadoutDefaults
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion
import kotlin.time.Duration

/**
 * The hero readout and the controls, fixed above the lap list: scrolling a long
 * list must never put Lap out of reach mid-run (D10).
 *
 * The readout is **two strings** — the seconds at the hero scale and the
 * hundredths two ranks down, baseline-aligned (D5). A readout whose hundredths
 * are the same size as its seconds makes the fastest-changing glyphs the
 * loudest ones; splitting it is `PLAN.md` §8's "refinement comes from shape,
 * colour, space and motion, never from enlarging text" applied to the one
 * surface §8 says the design lives on.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun StopwatchReadoutPanel(
    mode: StopwatchState,
    elapsed: Duration,
    canLap: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val readout = StopwatchFormat.readout(elapsed)
    // The whole figure in one phrase: two Texts would otherwise be announced as
    // two unrelated numbers.
    val description = stringResource(R.string.stopwatch_readout, readout.text)

    GroupedSurface(
        position = Position.Alone,
        modifier = modifier.padding(horizontal = GroupedListInset),
        color = containerFor(mode),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                // So 9:59 becoming 10:00 eases rather than jumps — the pill's
                // own treatment.
                modifier = Modifier
                    .animateContentSizeMotion()
                    .semantics(mergeDescendants = true) { contentDescription = description },
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = readout.major,
                    style = ClockulaReadoutDefaults.Hero,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = readout.hundredths,
                    style = ClockulaReadoutDefaults.HeroFraction,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }

            StopwatchControls(
                mode = mode,
                canLap = canLap,
                onStart = onStart,
                onPause = onPause,
                onLap = onLap,
                onReset = onReset,
            )
        }
    }
}

/**
 * Start · Pause/Lap · Resume/Reset (D13). The word "Stop" is deliberately not
 * used: in Clockula "Stop" already means "reset" — the timer's expired row and
 * the live pill both say so — and a Stop that paused would be the one
 * inconsistency in the app's verbs.
 *
 * An idle stopwatch offers **one** button: a Lap with nothing to lap and a
 * Reset with nothing to reset are dead controls. Reset is not offered while
 * running; the user pauses first, which is Google Clock's arrangement and the
 * reference `PLAN.md` §11 names.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StopwatchControls(
    mode: StopwatchState,
    canLap: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lapLimit = stringResource(R.string.stopwatch_lap_limit)

    ButtonGroup(modifier = modifier) {
        val primaryInteraction = remember { MutableInteractionSource() }
        val primary = when (mode) {
            StopwatchState.RUNNING -> R.string.stopwatch_pause to onPause
            StopwatchState.PAUSED -> R.string.stopwatch_resume to onStart
            StopwatchState.IDLE -> R.string.stopwatch_start to onStart
        }
        Button(
            onClick = primary.second,
            interactionSource = primaryInteraction,
            // `animateWidth` is the expressive press-widening — the reason the
            // pair is a ButtonGroup rather than two buttons in a Row.
            modifier = Modifier.animateWidth(primaryInteraction),
        ) {
            Text(stringResource(primary.first))
        }

        if (mode != StopwatchState.IDLE) {
            val secondaryInteraction = remember { MutableInteractionSource() }
            val lapping = mode == StopwatchState.RUNNING
            FilledTonalButton(
                onClick = if (lapping) onLap else onReset,
                enabled = !lapping || canLap,
                interactionSource = secondaryInteraction,
                modifier = Modifier
                    .animateWidth(secondaryInteraction)
                    // A disabled button says nothing about why: the cap is the
                    // reason, so the button carries it (D14).
                    .semantics { if (lapping && !canLap) contentDescription = lapLimit },
            ) {
                Text(stringResource(if (lapping) R.string.stopwatch_lap else R.string.stopwatch_reset))
            }
        }
    }
}

/**
 * The same tonal step `TimerRow` uses to say "this one is live". No
 * `tertiaryContainer` anywhere: in this app that token means "finished and
 * asking for you", and a stopwatch never finishes (D24).
 */
@Composable
private fun containerFor(mode: StopwatchState): Color = when (mode) {
    StopwatchState.RUNNING -> MaterialTheme.colorScheme.surfaceContainerHigh
    StopwatchState.PAUSED, StopwatchState.IDLE -> MaterialTheme.colorScheme.surfaceContainer
}
