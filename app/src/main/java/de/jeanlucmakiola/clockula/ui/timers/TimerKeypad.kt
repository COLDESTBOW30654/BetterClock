package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R

/**
 * Ten digits, a "00" key and a backspace, on a grid whose keys are
 * comfortably past the 48 dp minimum: a keypad is aimed at without looking.
 *
 * Digit keys are tonal-filled circles rather than bare `TextButton`s —
 * Google Clock's calculator keys — so the grid reads as *buttons* at a
 * glance; the shape carries that, not a larger label (`PLAN.md` §8).
 */
@Composable
internal fun TimerKeypad(
    onDigit: (Char) -> Unit,
    onDoubleZero: () -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    keySize: Dp = TimersDefaults.KeypadKeySize,
    keyGap: Dp = TimersDefaults.KeypadKeyGap,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(keyGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ROWS.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(keyGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEach { key -> DigitKey(digit = key, onDigit = onDigit, size = keySize) }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(keyGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DoubleZeroKey(onDoubleZero = onDoubleZero, size = keySize)
            DigitKey(digit = '0', onDigit = onDigit, size = keySize)
            BackspaceKey(onBackspace = onBackspace, size = keySize)
        }
    }
}

@Composable
private fun DigitKey(digit: Char, onDigit: (Char) -> Unit, size: Dp) {
    val text = digit.toString()
    // The glyph is the label, so the announcement says what pressing it does
    // rather than reading a bare numeral out of context.
    val description = stringResource(R.string.timer_keypad_digit, text)
    FilledTonalButton(
        onClick = { onDigit(digit) },
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = description },
    ) {
        Text(text = text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DoubleZeroKey(onDoubleZero: () -> Unit, size: Dp) {
    val description = stringResource(R.string.timer_keypad_double_zero)
    FilledTonalButton(
        onClick = onDoubleZero,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .size(size)
            .semantics { contentDescription = description },
    ) {
        Text(text = "00", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BackspaceKey(onBackspace: () -> Unit, size: Dp) {
    val description = stringResource(R.string.timer_keypad_backspace)
    FilledTonalIconButton(
        onClick = onBackspace,
        shape = CircleShape,
        modifier = Modifier.size(size),
    ) {
        Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = description)
    }
}

private val ROWS = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
)
