package de.jeanlucmakiola.clockula.ui.alarms

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.domain.RepeatDays
import de.jeanlucmakiola.clockula.domain.RepeatDaysOrder
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.rememberLocale
import de.jeanlucmakiola.clockula.ui.common.rememberWeekStart
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.DayOfWeek
import java.time.format.TextStyle

@Composable
internal fun RepeatDaySelector(
    repeatDays: RepeatDays,
    onDayToggled: (DayOfWeek) -> Unit,
    modifier: Modifier = Modifier,
    position: Position = Position.Alone,
    embedded: Boolean = false,
) {
    val locale = rememberLocale()
    val days = RepeatDaysOrder.startingAt(rememberWeekStart())

    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = if (embedded) 16.dp else 12.dp, vertical = 10.dp)
                .heightIn(min = 44.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            days.forEach { day ->
                val checked = day in repeatDays
                val full = day.getDisplayName(TextStyle.FULL, locale)
                val bg = if (checked) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.surfaceContainerHigh
                }
                val fg = if (checked) {
                    MiuixTheme.colorScheme.onPrimary
                } else {
                    MiuixTheme.colorScheme.onSurface
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(bg, CircleShape)
                        .clickable { onDayToggled(day) }
                        .semantics { contentDescription = full },
                    contentAlignment = Alignment.Center,
                ) {
                    MiuixText(
                        text = day.getDisplayName(TextStyle.NARROW, locale),
                        style = MiuixTheme.textStyles.footnote1,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                        color = fg,
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }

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
