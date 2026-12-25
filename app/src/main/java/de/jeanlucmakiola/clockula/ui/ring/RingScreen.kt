package de.jeanlucmakiola.clockula.ui.ring

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AdaptiveTextButton
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.common.rememberAlarmTimeFormatter
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixDisplayReadoutStyle
import de.jeanlucmakiola.floret.identity.collapseExit
import de.jeanlucmakiola.floret.identity.expandEnter
import de.jeanlucmakiola.floret.ring.RingBadge
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The ring screen itself: the time, the label, the dismiss challenge, and
 * Dismiss over Snooze as two large stacked buttons (#41).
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
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val formatTime = rememberAlarmTimeFormatter()
    Surface(
        modifier = modifier.fillMaxSize(),
        color = if (isMiuix) MiuixTheme.colorScheme.background else MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isMiuix) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    AdaptiveIcon(
                        imageVector = AppIcons.alarm(selected = true),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(44.dp),
                    )
                }
            } else {
                RingBadge(icon = AppIcons.alarm(selected = true))
            }
            AdaptiveText(
                text = formatTime(state.time),
                style = if (isMiuix) miuixDisplayReadoutStyle() else MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
            )
            AdaptiveText(
                // A blank label is not a bug: the fallback belongs to the
                // screen, so the ViewModel's state stays what storage said.
                text = state.label.ifBlank { stringResource(R.string.alarm_notification_title) },
                style = if (isMiuix) MiuixTheme.textStyles.title3 else MaterialTheme.typography.titleMedium,
                color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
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

            RingActions {
                // A solved challenge dismisses on the spot (D14), so the button
                // exists only where there is nothing to solve. On top: it is
                // what the alarm is for.
                if (state.challenge == ChallengeUiState.Direct) {
                    RingPrimaryAction(stringResource(R.string.alarm_action_dismiss), onDismissRequested)
                }
                if (state.canSnooze) {
                    // Never gated by the challenge: the gate guards dismissal,
                    // and a person who wants nine more minutes has answered
                    // the only question that matters.
                    RingSecondaryAction(stringResource(R.string.alarm_action_snooze), onSnooze)
                } else {
                    AdaptiveText(
                        text = stringResource(R.string.ring_snooze_unavailable),
                        style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                        color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // The way out: three wrong answers, or sixty seconds of ringing.
            AnimatedVisibility(
                visible = state.challenge.escapeAvailable(),
                enter = expandEnter(),
                exit = collapseExit(),
            ) {
                AdaptiveTextButton(
                    text = stringResource(R.string.ring_challenge_escape),
                    onClick = onEscape,
                )
            }
        }
    }
}

private fun ChallengeUiState.escapeAvailable(): Boolean = when (this) {
    ChallengeUiState.Direct -> false
    is ChallengeUiState.Math -> escapeAvailable
    is ChallengeUiState.Hold -> escapeAvailable
}
