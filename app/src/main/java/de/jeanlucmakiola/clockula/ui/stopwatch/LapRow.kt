package de.jeanlucmakiola.clockula.ui.stopwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.format.StopwatchFormat
import de.jeanlucmakiola.clockula.domain.stopwatch.LapEmphasis
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.MiuixHorizontalInset
import de.jeanlucmakiola.clockula.ui.theme.ClockulaReadoutDefaults
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixTabularBodyStyle
import de.jeanlucmakiola.floret.components.GroupedListInset
import de.jeanlucmakiola.floret.components.GroupedSurface
import de.jeanlucmakiola.floret.components.Position
import de.jeanlucmakiola.floret.identity.byDensity
import top.yukonga.miuix.kmp.basic.HorizontalDivider as MiuixHorizontalDivider
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** The three columns the rows below line up under, in the grouped list's own inset. */
@Composable
internal fun LapColumnHeader(modifier: Modifier = Modifier) {
    val inset = if (LocalDesignStyle.current == DesignStyle.MIUIX) MiuixHorizontalInset else GroupedListInset
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = inset + 20.dp, vertical = byDensity(8.dp, 4.dp)),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderCell(R.string.stopwatch_laps_header_lap, INDEX_WEIGHT, TextAlign.Start)
        HeaderCell(R.string.stopwatch_laps_header_split, FIGURE_WEIGHT, TextAlign.End)
        HeaderCell(R.string.stopwatch_laps_header_total, FIGURE_WEIGHT, TextAlign.End)
    }
}

/**
 * One lap as a **three-column table** — index · split · total — and therefore a
 * bespoke `Row` rather than a `GroupedRow`: `ListItem` has one trailing slot
 * and a table has two figures (D10). Every figure uses the tabular `Figure`
 * role, so the columns do not jitter as the digits change.
 *
 * Best is `primary` and worst is `tertiary` — both scheme tokens, and `error`
 * is deliberately not used, because a slow lap is not a failure. Colour is not
 * the only channel: the row carries a description naming what it is, since a
 * distinction a screen reader cannot hear is not a distinction (D7).
 */
@Composable
internal fun LapRow(row: LapRowState, position: Position, modifier: Modifier = Modifier) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val split = StopwatchFormat.precise(row.split)
    val total = StopwatchFormat.precise(row.cumulative)
    val description = stringResource(descriptionFor(row), row.index, split, total)

    if (isMiuix) {
        Column(modifier = modifier.fillMaxWidth().padding(horizontal = MiuixHorizontalInset + 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = byDensity(14.dp, 9.dp))
                    .semantics(mergeDescendants = true) { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val color = colorFor(row.emphasis)
                FigureCell(
                    text = stringResource(R.string.stopwatch_lap_number, row.index),
                    weight = INDEX_WEIGHT,
                    align = TextAlign.Start,
                    color = color,
                )
                FigureCell(text = split, weight = FIGURE_WEIGHT, align = TextAlign.End, color = color)
                FigureCell(text = total, weight = FIGURE_WEIGHT, align = TextAlign.End, color = color)
            }
            if (position != Position.Bottom && position != Position.Alone) {
                MiuixHorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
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
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = byDensity(14.dp, 8.dp))
                .semantics(mergeDescendants = true) { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val color = colorFor(row.emphasis)
            FigureCell(
                text = stringResource(R.string.stopwatch_lap_number, row.index),
                weight = INDEX_WEIGHT,
                align = TextAlign.Start,
                color = color,
            )
            FigureCell(text = split, weight = FIGURE_WEIGHT, align = TextAlign.End, color = color)
            FigureCell(text = total, weight = FIGURE_WEIGHT, align = TextAlign.End, color = color)
        }
    }
}

@Composable
private fun RowScope.HeaderCell(
    label: Int,
    weight: Float,
    align: TextAlign,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixText(
            text = stringResource(label),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = align,
            modifier = Modifier.weight(weight),
        )
    } else {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
            modifier = Modifier.weight(weight),
        )
    }
}

@Composable
private fun RowScope.FigureCell(
    text: String,
    weight: Float,
    align: TextAlign,
    color: Color,
) {
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixText(
            text = text,
            style = miuixTabularBodyStyle(),
            color = color,
            textAlign = align,
            modifier = Modifier.weight(weight),
        )
    } else {
        Text(
            text = text,
            style = ClockulaReadoutDefaults.Figure,
            color = color,
            textAlign = align,
            modifier = Modifier.weight(weight),
        )
    }
}

/** A slow lap is not a failure, so `error` is not in this list (D7). */
@Composable
private fun colorFor(emphasis: LapEmphasis): Color = if (LocalDesignStyle.current == DesignStyle.MIUIX) {
    when (emphasis) {
        LapEmphasis.BEST -> MiuixTheme.colorScheme.primary
        LapEmphasis.WORST -> MiuixTheme.colorScheme.error
        LapEmphasis.NONE -> MiuixTheme.colorScheme.onSurface
    }
} else {
    when (emphasis) {
        LapEmphasis.BEST -> MaterialTheme.colorScheme.primary
        LapEmphasis.WORST -> MaterialTheme.colorScheme.tertiary
        LapEmphasis.NONE -> MaterialTheme.colorScheme.onSurface
    }
}

private fun descriptionFor(row: LapRowState): Int = when {
    row.kind == LapKind.IN_PROGRESS -> R.string.stopwatch_lap_row_in_progress
    row.emphasis == LapEmphasis.BEST -> R.string.stopwatch_lap_row_best
    row.emphasis == LapEmphasis.WORST -> R.string.stopwatch_lap_row_worst
    else -> R.string.stopwatch_lap_row
}

/** Three digits of index against two figures: the cap is a layout fact too (D14). */
private const val INDEX_WEIGHT = 1f
private const val FIGURE_WEIGHT = 1.5f
