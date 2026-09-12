package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion

/**
 * One timer as a card in the grouped vocabulary every other surface in the
 * family uses: the readout, the label, the wavy progress and the two controls
 * for whatever the timer is currently doing.
 *
 * The progress indicator's **amplitude is the state** — the default wave while
 * the timer runs, flat while it is paused or finished. That is
 * `docs/PLAN.md` §8's "refinement comes from shape, colour, space and motion,
 * never from enlarging text", and timer progress is one of the three places §8
 * sanctions a showpiece (D29).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TimerRow(
    row: TimerRowState,
    position: Position,
    onOpen: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAddMinute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val untitled = stringResource(R.string.timer_untitled)
    val openDescription = stringResource(R.string.timer_row_open)
    val readout = readoutOf(row)
    // "%1$s left" is a sentence only while something is left: an expired timer
    // reads "Finished", and "Finished left" is not a readout. The card's own
    // text is otherwise announced as it stands.
    val readoutDescription = when (row.mode) {
        TimerMode.EXPIRED -> readout
        else -> stringResource(R.string.timer_row_progress, readout)
    }
    GroupedSurface(
        position = position,
        modifier = modifier
            .padding(horizontal = GroupedListInset)
            // The *purpose of the tap*, not a description of the card: a
            // `contentDescription` here would be read instead of the card's own
            // text, and the one thing a user needs from a list of timers — which
            // timer this is — would never be announced. `action = null` labels
            // the click the surface already installs.
            .semantics { onClick(label = openDescription, action = null) },
        onClick = onOpen,
        color = containerFor(row.mode),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().animateContentSizeMotion(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = readout,
                    style = MaterialTheme.typography.headlineLarge,
                    color = contentColorFor(containerFor(row.mode)),
                    modifier = Modifier.semantics { contentDescription = readoutDescription },
                )
                Text(
                    text = row.label.ifBlank { untitled },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            LinearWavyProgressIndicator(
                // A lambda, so the bar animates without recomposing the row.
                progress = { row.progress },
                amplitude = if (row.mode == TimerMode.RUNNING) {
                    WavyProgressIndicatorDefaults.indicatorAmplitude
                } else {
                    FLAT
                },
                modifier = Modifier.fillMaxWidth(),
            )

            TimerControls(
                mode = row.mode,
                onStart = onStart,
                onPause = onPause,
                onReset = onReset,
                onAddMinute = onAddMinute,
            )
        }
    }
}

/** Two buttons, and the same pair the notification offers for that mode (D17). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimerControls(
    mode: TimerMode,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAddMinute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary: Pair<Int, () -> Unit> = when (mode) {
        TimerMode.RUNNING -> R.string.timer_pause to onPause
        TimerMode.PAUSED -> R.string.timer_resume to onStart
        TimerMode.EXPIRED -> R.string.timer_stop to onReset
        TimerMode.IDLE -> R.string.timer_start to onStart
    }
    val secondary: Pair<Int, () -> Unit> = when (mode) {
        TimerMode.RUNNING, TimerMode.EXPIRED -> R.string.timer_add_minute to onAddMinute
        TimerMode.PAUSED -> R.string.timer_reset to onReset
        TimerMode.IDLE -> R.string.timer_add_minute to onAddMinute
    }

    ButtonGroup(modifier = modifier) {
        listOf(primary, secondary).forEach { (label, action) ->
            // `animateWidth` is the expressive press-widening — the component's
            // whole point, and the reason the pair is a ButtonGroup rather than
            // two buttons in a Row.
            val interaction = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = action,
                interactionSource = interaction,
                modifier = Modifier.animateWidth(interaction),
            ) {
                Text(stringResource(label))
            }
        }
    }
}

/**
 * An expired card is `tertiaryContainer` — exactly the token M4's live pill
 * already uses for an expired timer, so the two surfaces agree. A running one
 * is the kit's own default, and a paused one is dimmed by the same rule that
 * dims a switched-off alarm.
 */
@Composable
private fun containerFor(mode: TimerMode): Color = when (mode) {
    TimerMode.EXPIRED -> MaterialTheme.colorScheme.tertiaryContainer
    TimerMode.PAUSED, TimerMode.IDLE -> MaterialTheme.colorScheme.surfaceContainer
    TimerMode.RUNNING -> MaterialTheme.colorScheme.surfaceContainerHigh
}

/** "Finished" says more than 0:00 does; everything else is the countdown. */
@Composable
private fun readoutOf(row: TimerRowState): String = when (row.mode) {
    TimerMode.EXPIRED -> stringResource(R.string.timer_finished)
    else -> ClockFormat.countdown(row.remaining)
}

/** A paused or finished timer's bar does not wave: the amplitude *is* the state. */
private val FLAT: (Float) -> Float = { 0f }
