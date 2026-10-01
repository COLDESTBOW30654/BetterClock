package de.jeanlucmakiola.clockula.ui.ring

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.floret.identity.collapseExit
import de.jeanlucmakiola.floret.identity.expandEnter
import de.jeanlucmakiola.floret.identity.rememberReduceMotion

/**
 * The ring screen itself: the time, the label, snooze, and the dismiss
 * challenge.
 *
 * Back is swallowed outright — it must neither silence the alarm nor drop the
 * user back onto the lock screen mid-ring — and deliberately *without*
 * predictive back: there is nothing behind this window to preview. That handler
 * lives at [AlarmRingActivity]'s composition root rather than here, so it is
 * installed for every state of the screen including the one before the session
 * has been read.
 */
@Composable
internal fun RingScreen(
    state: RingUiState.Ringing,
    onSnooze: () -> Unit,
    onDismissRequested: () -> Unit,
    onAnswerChanged: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onHoldProgress: (Float) -> Unit,
    onEscape: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formatTime = rememberAlarmTimeFormatter()
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RingingBadge()
            Text(
                text = formatTime(state.time),
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                // A blank label is not a bug: the fallback belongs to the
                // screen, so the ViewModel's state stays what storage said.
                text = state.label.ifBlank { stringResource(R.string.alarm_notification_title) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            AnimatedVisibility(
                visible = state.challenge != ChallengeUiState.Direct,
                enter = expandEnter(),
                exit = collapseExit(),
            ) {
                when (val challenge = state.challenge) {
                    ChallengeUiState.Direct -> Unit
                    is ChallengeUiState.Math -> MathChallengeControls(
                        state = challenge,
                        onAnswerChanged = onAnswerChanged,
                        onSubmitAnswer = onSubmitAnswer,
                    )
                    is ChallengeUiState.Hold -> HoldChallengeControls(
                        state = challenge,
                        onHoldProgress = onHoldProgress,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (state.canSnooze) {
                    // Never gated by the challenge: the gate guards dismissal,
                    // and a person who wants nine more minutes has answered
                    // the only question that matters.
                    OutlinedButton(onClick = onSnooze) {
                        Text(stringResource(R.string.alarm_action_snooze))
                    }
                } else {
                    Text(
                        text = stringResource(R.string.ring_snooze_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // A solved challenge dismisses on the spot (D14), so the button
                // exists only where there is nothing to solve.
                if (state.challenge == ChallengeUiState.Direct) {
                    Button(onClick = onDismissRequested) {
                        Text(stringResource(R.string.alarm_action_dismiss))
                    }
                }
            }

            // The way out: three wrong answers, or sixty seconds of ringing.
            AnimatedVisibility(
                visible = state.challenge.escapeAvailable(),
                enter = expandEnter(),
                exit = collapseExit(),
            ) {
                TextButton(onClick = onEscape) {
                    Text(stringResource(R.string.ring_challenge_escape))
                }
            }
        }
    }
}

/** One pulsing circular badge — the screen's only motion flourish. */
@Composable
private fun RingingBadge() {
    val reduceMotion = rememberReduceMotion()
    val pulse = rememberInfiniteTransition(label = "ring-pulse")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (reduceMotion) 1f else 1.08f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "ring-pulse-scale",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(96.dp)
            .scale(scale)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
    ) {
        Icon(
            imageVector = Icons.Rounded.Alarm,
            // The time and the label below say what this is; the badge is the
            // same sentence in a circle.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(48.dp),
        )
    }
}

private fun ChallengeUiState.escapeAvailable(): Boolean = when (this) {
    ChallengeUiState.Direct -> false
    is ChallengeUiState.Math -> escapeAvailable
    is ChallengeUiState.Hold -> escapeAvailable
}
