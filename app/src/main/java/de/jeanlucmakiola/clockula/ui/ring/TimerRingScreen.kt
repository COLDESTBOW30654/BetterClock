package de.jeanlucmakiola.clockula.ui.ring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.floret.ring.RingBadge

/**
 * The timer ring screen: the label, "Finished", and the notification's two
 * buttons. Back is swallowed at [TimerRingActivity]'s composition root, for the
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
            Text(
                text = stringResource(R.string.timer_finished),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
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
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedButton(onClick = onAddMinute) {
                    Text(stringResource(R.string.timer_add_minute))
                }
                Button(onClick = onStop) {
                    Text(stringResource(R.string.timer_stop))
                }
            }
        }
    }
}
