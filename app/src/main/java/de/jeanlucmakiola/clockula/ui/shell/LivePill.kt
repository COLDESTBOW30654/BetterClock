package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.live.LivePillMode
import de.jeanlucmakiola.clockula.domain.live.LivePillState
import de.jeanlucmakiola.clockula.domain.live.LivePillSubject
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion

/**
 * The running-state surface, reachable from every tab (docs/PLAN.md §9): what is
 * counting, how far it has got, and the two controls — pause/resume and stop —
 * that otherwise mean going to find the row that owns it. App-local by design:
 * a clock's running state is not a shape the family shares.
 *
 * Enters and leaves like the kit's `SnackChip`, so the two pills in the family
 * move alike, and eases its width when `9:59` becomes `10:00`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LivePill(
    state: LivePillState?,
    onPrimaryAction: (LivePillState) -> Unit,
    onStop: (LivePillState) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The pill springs *out* as well as in, so the state it was showing has to
    // outlive the null that removed it — otherwise it would blink to nothing
    // and then animate an empty pill away.
    var shown by remember { mutableStateOf<LivePillState?>(null) }
    if (state != null) shown = state

    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val origin = TransformOrigin(0.5f, 1f)
    AnimatedVisibility(
        visible = state != null,
        enter = scaleIn(spatial, initialScale = 0.8f, transformOrigin = origin) + fadeIn(effects),
        exit = scaleOut(effects, targetScale = 0.9f, transformOrigin = origin) + fadeOut(effects),
        modifier = modifier,
    ) {
        // Latched state, live callbacks: for the whole exit animation the body
        // still draws (and still takes taps) the subject that has just gone
        // away, so acting on it would pause or restart something the user
        // already stopped. `state == null` is the moment that stops.
        shown?.let { PillBody(it, state != null, onPrimaryAction, onStop) }
    }
}

@Composable
private fun PillBody(
    state: LivePillState,
    /** False once the pill is on its way out: its subject is no longer current. */
    live: Boolean,
    onPrimaryAction: (LivePillState) -> Unit,
    onStop: (LivePillState) -> Unit,
) {
    // A finished timer is asking for something; a running one is only
    // reporting. The tertiary container is the tonal step that says so.
    val color = if (state.mode == LivePillMode.EXPIRED) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Surface(
        color = color,
        contentColor = contentColorFor(color),
        shape = CircleShape,
        modifier = Modifier.height(ShellDefaults.LivePillHeight).animateContentSizeMotion(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 20.dp, end = 8.dp),
        ) {
            // Beside a visible readout, the glyph is decoration: announcing it
            // would only put a noun in front of every reading.
            Icon(state.subject.icon(), contentDescription = null)
            val spoken = state.spokenValue()
            Text(
                text = state.readout(),
                style = MaterialTheme.typography.titleMedium,
                // Not a live region: at 1 Hz that would recite the countdown
                // for as long as it runs. A full sentence when focused, and
                // silence otherwise.
                modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
            )
            if (state.otherActiveTimers > 0) {
                Text(
                    text = pluralStringResource(
                        R.plurals.live_pill_more_timers,
                        state.otherActiveTimers,
                        state.otherActiveTimers,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.canPause) {
                val resume = state.mode == LivePillMode.PAUSED
                FilledTonalIconButton(onClick = { if (live) onPrimaryAction(state) }, enabled = live) {
                    Icon(
                        imageVector = if (resume) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = stringResource(
                            if (resume) R.string.live_pill_resume else R.string.live_pill_pause,
                        ),
                    )
                }
            }
            FilledTonalIconButton(onClick = { if (live) onStop(state) }, enabled = live) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = stringResource(R.string.live_pill_stop),
                )
            }
        }
    }
}

/** Countdowns round up, elapsed truncates — the pill never reads ahead of reality. */
@Composable
private fun LivePillState.readout(): String = when (subject) {
    is LivePillSubject.TimerSubject -> if (mode == LivePillMode.EXPIRED) {
        stringResource(R.string.timer_finished)
    } else {
        ClockFormat.countdown(value)
    }
    LivePillSubject.StopwatchSubject -> ClockFormat.elapsed(value)
}

/** The whole sentence a screen reader says when the readout takes focus (D26). */
@Composable
private fun LivePillState.spokenValue(): String {
    val reading = readout()
    return when (val subject = subject) {
        is LivePillSubject.TimerSubject -> {
            val label = subject.label.ifBlank { stringResource(R.string.live_pill_timer_untitled) }
            when (mode) {
                LivePillMode.RUNNING ->
                    stringResource(R.string.live_pill_timer_running, label, reading)
                LivePillMode.PAUSED ->
                    stringResource(R.string.live_pill_timer_paused, label, reading)
                LivePillMode.EXPIRED ->
                    stringResource(R.string.live_pill_timer_expired, label)
            }
        }
        LivePillSubject.StopwatchSubject -> when (mode) {
            LivePillMode.RUNNING -> stringResource(R.string.live_pill_stopwatch_running, reading)
            else -> stringResource(R.string.live_pill_stopwatch_paused, reading)
        }
    }
}

private fun LivePillSubject.icon(): ImageVector = when (this) {
    is LivePillSubject.TimerSubject -> Icons.Rounded.HourglassEmpty
    LivePillSubject.StopwatchSubject -> Icons.Rounded.Timer
}
