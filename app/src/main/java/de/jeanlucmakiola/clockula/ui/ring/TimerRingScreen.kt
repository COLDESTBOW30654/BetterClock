package de.jeanlucmakiola.clockula.ui.ring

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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixDisplayReadoutStyle
import de.jeanlucmakiola.floret.ring.RingBadge
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The timer ring screen: how long ago the timer finished, counting up, its
 * label, and Stop over +1 min as two large stacked buttons (#41). Back is swallowed at [TimerRingActivity]'s composition root, for the
 * same reason the alarm's is.
 */
@Composable
internal fun TimerRingScreen(
    state: TimerRingUiState.Ringing,
    onStop: () -> Unit,
    onAddMinute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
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
                        imageVector = AppIcons.timerSettings(),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(44.dp),
                    )
                }
            } else {
                RingBadge(icon = AppIcons.timerSettings())
            }
            val overtime = state.overtime
            val finishedAgo = overtime?.let { stringResource(R.string.timer_overtime_description, ClockFormat.elapsed(it)) }
            AdaptiveText(
                // How long ago it finished, counting up, rather than a word
                // that stays the same however long the timer has rung (#41).
                text = overtime?.let { stringResource(R.string.timer_overtime, ClockFormat.elapsed(it)) }
                    ?: stringResource(R.string.timer_finished),
                style = if (isMiuix) miuixDisplayReadoutStyle() else MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary,
                modifier = if (finishedAgo != null) {
                    Modifier.semantics { contentDescription = finishedAgo }
                } else {
                    Modifier
                },
            )
            AdaptiveText(
                text = state.label.ifBlank { stringResource(R.string.timer_notification_title) },
                style = if (isMiuix) MiuixTheme.textStyles.title3 else MaterialTheme.typography.titleMedium,
                color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.otherExpired > 0) {
                AdaptiveText(
                    text = pluralStringResource(R.plurals.timer_more_active, state.otherExpired, state.otherExpired),
                    style = if (isMiuix) MiuixTheme.textStyles.body2 else MaterialTheme.typography.bodyMedium,
                    color = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RingActions {
                RingPrimaryAction(stringResource(R.string.timer_stop), onStop)
                RingSecondaryAction(stringResource(R.string.timer_add_minute), onAddMinute)
            }
        }
    }
}
