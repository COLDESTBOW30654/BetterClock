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
import androidx.compose.runtime.remember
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
    LaunchedEffect(Unit) { hoursFocus.requestFocus() }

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
            onDone = onDone,
        )
        Separator()
        DurationField(
            value = minutes,
            onValueChange = onMinutesChange,
            label = stringResource(R.string.timer_field_minutes),
            focus = minutesFocus,
            next = secondsFocus,
            onDone = onDone,
        )
        Separator()
        DurationField(
            value = seconds,
            onValueChange = onSecondsChange,
            label = stringResource(R.string.timer_field_seconds),
            focus = secondsFocus,
            next = null,
            onDone = onDone,
        )
    }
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
    onDone: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BasicTextField(
            value = value,
            onValueChange = { typed ->
                val digits = typed.text.filter(Char::isDigit).take(MAX_DIGITS)
                onValueChange(typed.copy(text = digits, selection = TextRange(digits.length)))
                if (digits.length == MAX_DIGITS && typed.text != value.text) next?.requestFocus()
            },
            textStyle = MaterialTheme.typography.displayMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword,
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
                    if (state.isFocused) onValueChange(value.copy(selection = TextRange(0, value.text.length)))
                }
                .semantics { contentDescription = label },
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .size(width = FieldWidth, height = FieldHeight)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = "00",
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        )
                    }
                    inner()
                }
            },
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun Separator() {
    Box(modifier = Modifier.size(width = 20.dp, height = FieldHeight), contentAlignment = Alignment.Center) {
        Text(":", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

private const val MAX_DIGITS = 2
private val FieldWidth = 72.dp
private val FieldHeight = 72.dp
