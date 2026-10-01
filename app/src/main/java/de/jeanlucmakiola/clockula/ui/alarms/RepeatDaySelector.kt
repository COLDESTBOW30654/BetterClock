package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.RepeatDaysOrder
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/**
 * Seven equal toggle buttons in one row — the Expressive round↔squircle morph
 * on check is the shape play a genuinely clock-specific control earns (M5 D28).
 *
 * The columns start on the locale's own first day of week, and each button
 * carries the day's full name as its content description: "M T W T F S S" is
 * not something a screen reader can disambiguate.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RepeatDaySelector(
    repeatDays: RepeatDays,
    onDayToggled: (DayOfWeek) -> Unit,
    modifier: Modifier = Modifier,
    position: Position = Position.Alone,
) {
    val configuration = LocalConfiguration.current
    val locale = remember(configuration) { Locale.getDefault() }
    val days = RepeatDaysOrder.startingAt(rememberWeekStart())

    GroupedSurface(
        position = position,
        modifier = modifier.padding(horizontal = GroupedListInset),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            days.forEach { day ->
                val full = day.getDisplayName(TextStyle.FULL, locale)
                ToggleButton(
                    checked = day in repeatDays,
                    onCheckedChange = { onDayToggled(day) },
                    shapes = ToggleButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = full },
                ) {
                    Text(day.getDisplayName(TextStyle.NARROW, locale))
                }
            }
        }
    }
}
