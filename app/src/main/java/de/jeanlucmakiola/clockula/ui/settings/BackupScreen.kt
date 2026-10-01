package de.jeanlucmakiola.clockula.ui.settings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.floret.components.CollapsingScaffold

/**
 * Placeholder for backup export/import — the real screen lands with M10's
 * backup phase. Same route, same call shape, so swapping it in is a one-file
 * change.
 */
@Composable
fun BackupScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    CollapsingScaffold(
        title = stringResource(R.string.settings_backup_title),
        onBack = onBack,
        modifier = modifier,
    ) {
        Text(stringResource(R.string.settings_coming_soon))
    }
}
