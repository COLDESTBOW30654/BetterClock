package de.jeanlucmakiola.clockula.ui.ring

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.alarm.ChallengeGate
import de.jeanlucmakiola.floret.components.DialogAmountField
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The maths answer field. Submitting the right sum *is* the dismissal (D14). */
@Composable
internal fun MathChallengeControls(
    state: ChallengeUiState.Math,
    onAnswerChanged: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.ring_challenge_math_prompt, state.prompt),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        DialogAmountField(
            value = state.typed,
            onValueChange = onAnswerChanged,
            placeholder = stringResource(R.string.ring_challenge_math_hint),
        )
        if (state.showedWrong) {
            // A wrong answer costs nothing but a new problem: no lockout, no
            // penalty timer, no scolding beyond this line.
            Text(
                text = stringResource(R.string.ring_challenge_wrong),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(onClick = onSubmitAnswer, enabled = state.typed.isNotBlank()) {
            Text(stringResource(R.string.alarm_action_dismiss))
        }
    }
}

/** The hold target — press-and-hold, and an accessibility click that completes it (D16). */
@Composable
internal fun HoldChallengeControls(
    state: ChallengeUiState.Hold,
    onHoldProgress: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.ring_challenge_hold)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(HOLD_TARGET)
            // TalkBack cannot perform a press-and-hold, so an accessibility
            // click completes the hold outright. A challenge a screen reader
            // cannot answer *is* stranding the person holding the phone.
            .semantics(mergeDescendants = true) {
                onClick(label = label) {
                    onHoldProgress(1f)
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        coroutineScope {
                            var completed = false
                            val ramp = launch {
                                val start = withFrameNanos { it }
                                var fraction = 0f
                                while (fraction < 1f) {
                                    val now = withFrameNanos { it }
                                    fraction = ((now - start).toFloat() / HOLD_NANOS)
                                        .coerceIn(0f, 1f)
                                    onHoldProgress(fraction)
                                }
                                completed = true
                            }
                            tryAwaitRelease()
                            ramp.cancel()
                            // A lifted finger is an abandoned hold, not a
                            // frozen one — the ring keeps going from zero.
                            if (!completed) onHoldProgress(0f)
                        }
                    },
                )
            },
    ) {
        CircularProgressIndicator(
            progress = { state.progress },
            modifier = Modifier.size(HOLD_TARGET),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Big enough to find half-awake, in the dark, without aiming. */
private val HOLD_TARGET = 160.dp

private val HOLD_NANOS = ChallengeGate.HOLD_DURATION.inWholeNanoseconds.toFloat()
