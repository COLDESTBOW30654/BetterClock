package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R

/**
 * Ten digits and a backspace, on a grid whose keys are comfortably past the
 * 48 dp minimum: a keypad is aimed at without looking.
 *
 * The keys are the canonical M3 `TextButton`/`FilledTonalIconButton` rather
 * than anything hand-rolled, so they inherit the ripple, the shape morph and
 * the disabled colours from the theme.
 */
@Composable
internal fun TimerKeypad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(KeyGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ROWS.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(KeyGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { key -> DigitKey(digit = key, onDigit = onDigit) }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(KeyGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DigitKey(digit = '0', onDigit = onDigit)
            BackspaceKey(onBackspace = onBackspace)
        }
    }
}

@Composable
private fun DigitKey(digit: Char, onDigit: (Char) -> Unit) {
    val text = digit.toString()
    // The glyph is the label, so the announcement says what pressing it does
    // rather than reading a bare numeral out of context.
    val description = stringResource(R.string.timer_keypad_digit, text)
    TextButton(
        onClick = { onDigit(digit) },
        modifier = Modifier
            .size(TimersDefaults.KeypadKeySize)
            .semantics { contentDescription = description },
    ) {
        Text(text = text, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun BackspaceKey(onBackspace: () -> Unit) {
    val description = stringResource(R.string.timer_keypad_backspace)
    FilledTonalIconButton(
        onClick = onBackspace,
        modifier = Modifier.size(TimersDefaults.KeypadKeySize),
    ) {
        Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = description)
    }
}

/** The 8 dp spacing step, so the grid's gaps are the system's rather than ours. */
private val KeyGap = 8.dp

private val ROWS = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
)
