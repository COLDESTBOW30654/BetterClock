package de.jeanlucmakiola.clockula.ui.stopwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.ClockFormat
import de.jeanlucmakiola.clockula.ui.shell.LocalLivePillInset
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import kotlin.time.Duration

/**
 * A top-level tab: its title bar and the readout, standing at zero. Starting,
 * lapping and the readout's final typography are M7's — which is why the
 * figure here is the same [ClockFormat] a running stopwatch will print.
 */
@Composable
fun StopwatchScreen(modifier: Modifier = Modifier) {
    CollapsingScaffold(title = stringResource(R.string.tab_stopwatch), modifier = modifier) {
        GroupedSurface(
            position = Position.Alone,
            modifier = Modifier.padding(horizontal = GroupedListInset),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = ClockFormat.elapsed(Duration.ZERO),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(LocalLivePillInset.current))
    }
}
