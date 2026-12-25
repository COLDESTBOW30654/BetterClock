package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveIcon
import de.jeanlucmakiola.clockula.ui.common.AppIcons
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    val description = stringResource(R.string.timer_keypad_digit, text)
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixButton(
            onClick = { onDigit(digit) },
            cornerRadius = size / 2,
            minWidth = size,
            minHeight = size,
            colors = MiuixButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.surfaceContainer),
            insideMargin = PaddingValues(0.dp),
            modifier = Modifier
                .size(size)
                .semantics { contentDescription = description },
        ) {
            MiuixText(
                text = text,
                style = MiuixTheme.textStyles.title2,
                fontWeight = FontWeight.Normal,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
    } else {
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
}

@Composable
private fun DoubleZeroKey(onDoubleZero: () -> Unit, size: Dp) {
    val description = stringResource(R.string.timer_keypad_double_zero)
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixButton(
            onClick = onDoubleZero,
            cornerRadius = size / 2,
            minWidth = size,
            minHeight = size,
            colors = MiuixButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.surfaceContainer),
            insideMargin = PaddingValues(0.dp),
            modifier = Modifier
                .size(size)
                .semantics { contentDescription = description },
        ) {
            MiuixText(
                text = "00",
                style = MiuixTheme.textStyles.title2,
                fontWeight = FontWeight.Normal,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
    } else {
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
}

@Composable
private fun BackspaceKey(onBackspace: () -> Unit, size: Dp) {
    val description = stringResource(R.string.timer_keypad_backspace)
    if (LocalDesignStyle.current == DesignStyle.MIUIX) {
        MiuixIconButton(
            onClick = onBackspace,
            backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
            minWidth = size,
            minHeight = size,
            cornerRadius = size / 2,
            modifier = Modifier.size(size),
        ) {
            AdaptiveIcon(
                AppIcons.backspace(),
                contentDescription = description,
                tint = MiuixTheme.colorScheme.onSurface,
            )
        }
    } else {
        FilledTonalIconButton(
            onClick = onBackspace,
            shape = CircleShape,
            modifier = Modifier.size(size),
        ) {
            Icon(AppIcons.backspace(), contentDescription = description)
        }
    }
}

private val ROWS = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
)
