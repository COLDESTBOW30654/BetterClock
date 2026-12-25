package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixDisplayReadoutStyle
import de.jeanlucmakiola.floret.identity.animateContentSizeMotion
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * The digits as typed, Google Clock's calculator style: "00h 00m 00s" rather
 * than a colon-separated clock face, because this is a value being *built*,
 * not a time being told. The one place both the setup panel and the editor's
 * duration dialog read a [TimerDurationEntry] from (D23's "one answer to 'type
 * a duration' in the whole app" now covers the look, not just the state
 * machine).
 *
 * [TimerDurationEntry.display] remains the spoken form, merged onto this whole
 * row, so a screen reader hears one phrase rather than three unlabelled pairs
 * of digits.
 */
@Composable
internal fun TimerDurationReadout(entry: TimerDurationEntry, modifier: Modifier = Modifier) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val color = when {
        isMiuix && entry.isEmpty -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        isMiuix -> MiuixTheme.colorScheme.onSurface
        entry.isEmpty -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .animateContentSizeMotion()
            .semantics(mergeDescendants = true) { contentDescription = entry.display },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Segment(entry.hoursSegment, stringResource(R.string.timer_unit_hours), color)
        Segment(entry.minutesSegment, stringResource(R.string.timer_unit_minutes), color)
        Segment(entry.secondsSegment, stringResource(R.string.timer_unit_seconds), color)
    }
}

@Composable
private fun Segment(value: String, unit: String, color: Color) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    Row(verticalAlignment = Alignment.Bottom) {
        if (isMiuix) {
            MiuixText(
                text = value,
                style = miuixDisplayReadoutStyle(),
                color = color,
            )
            MiuixText(
                text = unit,
                style = MiuixTheme.textStyles.headline2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
    }
}
