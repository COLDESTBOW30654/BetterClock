package de.jeanlucmakiola.clockula.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Honours the user's 12/24-hour setting. Deliberately not unit-tested: it is
 * one platform call. The app's **one** time formatter — the ring screen, the
 * alarm list, the editor and the world clock all read a time through it, so a
 * second `DateFormat.is24HourFormat` call site would be the start of two
 * answers (M5, M8 D17).
 */
@Composable
internal fun rememberLocalTimeFormatter(): (LocalTime) -> String {
    val context = LocalContext.current
    // The locale can change under a running activity, and the 12/24-hour
    // choice rides the same configuration, so both are re-read with it.
    val configuration = LocalConfiguration.current
    val formatter = remember(configuration) { localTimeFormatter(context) }
    return remember(formatter) {
        { time -> formatter.format(time) }
    }
}

/**
 * The device's 12/24-hour choice, then the locale's own short form — the same
 * two-step the ring notification already formats with. The non-Composable
 * half of [rememberLocalTimeFormatter], for the surfaces outside a
 * composition: the next-alarm widget and the Quick Settings tiles.
 */
internal fun localTimeFormatter(context: Context): DateTimeFormatter =
    if (DateFormat.is24HourFormat(context)) {
        DateTimeFormatter.ofPattern("HH:mm")
    } else {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    }

/** Delegates to [rememberLocalTimeFormatter]. Unchanged for every existing caller. */
@Composable
internal fun rememberAlarmTimeFormatter(): (TimeOfDay) -> String {
    val formatLocalTime = rememberLocalTimeFormatter()
    return remember(formatLocalTime) {
        { time -> formatLocalTime(LocalTime.of(time.hour, time.minute)) }
    }
}
