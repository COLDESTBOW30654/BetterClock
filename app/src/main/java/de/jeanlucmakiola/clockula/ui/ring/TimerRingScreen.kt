package de.jeanlucmakiola.clockula.ui.ring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.floret.ring.RingBadge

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
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RingBadge(icon = Icons.Rounded.Timer)
            val overtime = state.overtime
            val finishedAgo = overtime?.let { stringResource(R.string.timer_overtime_description, ClockFormat.elapsed(it)) }
            Text(
                // How long ago it finished, counting up, rather than a word
                // that stays the same however long the timer has rung (#41).
                text = overtime?.let { stringResource(R.string.timer_overtime, ClockFormat.elapsed(it)) }
                    ?: stringResource(R.string.timer_finished),
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = if (finishedAgo != null) {
                    Modifier.semantics { contentDescription = finishedAgo }
                } else {
                    Modifier
                },
            )
            Text(
                text = state.label.ifBlank { stringResource(R.string.timer_notification_title) },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.otherExpired > 0) {
                Text(
                    text = pluralStringResource(R.plurals.timer_more_active, state.otherExpired, state.otherExpired),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            RingActions {
                RingPrimaryAction(stringResource(R.string.timer_stop), onStop)
                RingSecondaryAction(stringResource(R.string.timer_add_minute), onAddMinute)
            }
        }
    }
}
