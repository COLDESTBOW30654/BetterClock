package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.widget.ClockWidgetTapTarget
import de.jeanlucmakiola.clockula.ui.common.AdaptiveOptionPicker
import de.jeanlucmakiola.clockula.ui.common.AdaptiveRow
import de.jeanlucmakiola.clockula.ui.widget.destination
import de.jeanlucmakiola.floret.components.Position

/**
 * A clock widget's "On tap" setting (#8): a row summarising which tab a tap
 * opens, and a picker of the four tabs behind it, named exactly as the
 * navigation bar names them.
 */
@Composable
internal fun TapTargetRow(
    target: ClockWidgetTapTarget,
    position: Position,
    onTargetChange: (ClockWidgetTapTarget) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    AdaptiveRow(
        title = stringResource(R.string.widget_config_on_tap),
        summary = stringResource(target.destination.titleRes),
        position = position,
        showArrow = true,
        onClick = { showPicker = true },
    )
    if (showPicker) {
        AdaptiveOptionPicker(
            title = stringResource(R.string.widget_config_on_tap),
            options = ClockWidgetTapTarget.entries,
            selected = target,
            label = { stringResource(it.destination.titleRes) },
            onSelect = onTargetChange,
            onDismiss = { showPicker = false },
        )
    }
}
