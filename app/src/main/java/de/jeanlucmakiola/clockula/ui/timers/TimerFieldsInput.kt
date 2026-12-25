package de.jeanlucmakiola.clockula.ui.timers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.common.AdaptiveText
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.theme.miuixDisplayReadoutStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Hours, minutes and seconds typed on the device keyboard (#31), three boxes
 * in the alarm time input's style. Each box takes two digits and hands the
 * focus on once it has them, so "1", "0", "3", "0" lands as 10 minutes 30
 * seconds without a tap in between; a box selects its whole text when it gets
 * the focus, so typing over it replaces it.
 *
 * Minutes and seconds are not clamped to 59, as on the keypad
 * ([de.jeanlucmakiola.clockula.domain.timer.TimerDurationEntry]): 90 seconds
 * is a minute and a half.
 */
@Composable
internal fun TimerFieldsInput(
    hours: TextFieldValue,
    minutes: TextFieldValue,
    seconds: TextFieldValue,
    onHoursChange: (TextFieldValue) -> Unit,
    onMinutesChange: (TextFieldValue) -> Unit,
    onSecondsChange: (TextFieldValue) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hoursFocus = remember { FocusRequester() }
    val minutesFocus = remember { FocusRequester() }
    val secondsFocus = remember { FocusRequester() }
    // Saveable, so a rotation puts the cursor back in the box it was in
    // rather than in Hours.
    var focused by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { listOf(hoursFocus, minutesFocus, secondsFocus)[focused].requestFocus() }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        DurationField(
            value = hours,
            onValueChange = onHoursChange,
            label = stringResource(R.string.timer_field_hours),
            focus = hoursFocus,
            next = minutesFocus,
            onFocused = { focused = 0 },
            onDone = onDone,
        )
        Separator()
        DurationField(
            value = minutes,
            onValueChange = onMinutesChange,
            label = stringResource(R.string.timer_field_minutes),
            focus = minutesFocus,
            next = secondsFocus,
            onFocused = { focused = 1 },
            onDone = onDone,
        )
        Separator()
        DurationField(
            value = seconds,
            onValueChange = onSecondsChange,
            label = stringResource(R.string.timer_field_seconds),
            focus = secondsFocus,
            next = null,
            onFocused = { focused = 2 },
            onDone = onDone,
        )
    }
}

/**
 * A box's text after [typed] replaced [old]: digits only, at most two. A box
 * that already had two digits takes what was typed into it as a fresh start,
 * so tapping a full box and typing replaces it rather than refusing the digit.
 */
internal fun nextFieldText(old: String, typed: String): String {
    val digits = typed.filter(Char::isDigit)
    if (digits.length <= MAX_DIGITS) return digits
    // What was typed is what lies between the part of the old text kept in
    // front of the cursor and the part kept behind it.
    val prefix = digits.commonPrefixWith(old).length
    val suffix = digits.drop(prefix).commonSuffixWith(old.drop(prefix)).length
    return digits.substring(prefix, digits.length - suffix).takeLast(MAX_DIGITS)
}

/** The three boxes' total, or zero for empty boxes. */
internal fun fieldsDuration(hours: TextFieldValue, minutes: TextFieldValue, seconds: TextFieldValue): Duration {
    fun TextFieldValue.number(): Long = text.toLongOrNull() ?: 0L
    return (hours.number() * 3_600L + minutes.number() * 60L + seconds.number()).seconds
}

@Composable
private fun DurationField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    focus: FocusRequester,
    next: FocusRequester?,
    onFocused: () -> Unit,
    onDone: () -> Unit,
) {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    val displayStyle = if (isMiuix) miuixDisplayReadoutStyle() else MaterialTheme.typography.displayMedium
    val onSurface = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = if (isMiuix) MiuixTheme.colorScheme.onSurfaceVariantSummary else MaterialTheme.colorScheme.onSurfaceVariant
    val primary = if (isMiuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
    val container = if (isMiuix) MiuixTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerHighest

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BasicTextField(
            value = value,
            onValueChange = { typed ->
                if (typed.text == value.text) {
                    // Only the cursor or selection moved: keep it where the user put it.
                    onValueChange(typed)
                } else {
                    val digits = nextFieldText(value.text, typed.text)
                    onValueChange(TextFieldValue(digits, selection = TextRange(digits.length)))
                    if (digits.length == MAX_DIGITS) next?.requestFocus()
                }
            },
            textStyle = displayStyle.copy(
                color = onSurface,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(primary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                // Number, not NumberPassword: a password field's digits are
                // not read back by a screen reader.
                keyboardType = KeyboardType.Number,
                imeAction = if (next != null) ImeAction.Next else ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onNext = { next?.requestFocus() },
                onDone = { onDone() },
            ),
            modifier = Modifier
                .focusRequester(focus)
                .onFocusChanged { state ->
                    // Select it all on the way in, so a typed digit replaces
                    // the box rather than being refused as a third.
                    if (state.isFocused) {
                        onFocused()
                        onValueChange(value.copy(selection = TextRange(0, value.text.length)))
                    }
                }
                .semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .size(width = FieldWidth, height = FieldHeight)
                        .background(container, RoundedCornerShape(if (isMiuix) 16.dp else 12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (value.text.isEmpty()) {
                        AdaptiveText(
                            text = "00",
                            style = displayStyle,
                            color = onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                    inner()
                }
            },
        )
        AdaptiveText(
            text = label,
            style = if (isMiuix) MiuixTheme.textStyles.footnote1 else MaterialTheme.typography.bodySmall,
            color = onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun Separator() {
    val isMiuix = LocalDesignStyle.current == DesignStyle.MIUIX
    Box(modifier = Modifier.size(width = 20.dp, height = FieldHeight), contentAlignment = Alignment.Center) {
        AdaptiveText(
            text = ":",
            style = if (isMiuix) miuixDisplayReadoutStyle() else MaterialTheme.typography.displayMedium,
            color = if (isMiuix) MiuixTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private const val MAX_DIGITS = 2
private val FieldWidth = 72.dp
private val FieldHeight = 72.dp
