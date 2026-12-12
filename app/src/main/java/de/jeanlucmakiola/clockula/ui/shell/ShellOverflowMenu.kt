package de.jeanlucmakiola.clockula.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.ui.common.ActionShapes
import de.jeanlucmakiola.clockula.ui.screensaver.openScreenSaver
import de.jeanlucmakiola.floret.components.ActionButton
import de.jeanlucmakiola.floret.components.FloretMenu
import de.jeanlucmakiola.floret.components.FloretMenuItem

/**
 * Every tab's top-bar overflow, as Google Clock's: the screen saver, then
 * Settings. The screen saver opens directly — it is an activity of its own,
 * not a destination in the shell's graph.
 */
@Composable
internal fun ShellOverflowMenu(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        ActionButton(
            icon = Icons.Rounded.MoreVert,
            contentDescription = stringResource(R.string.menu_more_options),
            onClick = { expanded = true },
            shape = ActionShapes.More,
        )
        // floret's family menu: grouped, and it fades under reduced motion.
        FloretMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            FloretMenuItem(
                text = stringResource(R.string.screen_saver_title),
                icon = Icons.Rounded.Nightlight,
                onClick = { openScreenSaver(context) },
            ),
            FloretMenuItem(
                text = stringResource(R.string.settings_title),
                icon = Icons.Rounded.Settings,
                onClick = onOpenSettings,
            ),
        )
    }
}
