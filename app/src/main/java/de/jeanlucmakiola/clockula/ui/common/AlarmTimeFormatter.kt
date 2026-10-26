package de.jeanlucmakiola.clockula.ui.common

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
 *
 * [withSeconds] is the world clock's "show seconds" (#23): the same two-step,
 * one unit finer — `HH:mm:ss`, or the locale's medium form, which is its short
 * form with the seconds in the place that locale puts them.
 */
@Composable
internal fun rememberLocalTimeFormatter(withSeconds: Boolean = false): (LocalTime) -> String {
    val context = LocalContext.current
    // The locale can change under a running activity, and the 12/24-hour
    // choice rides the same configuration, so both are re-read with it.
    val configuration = LocalConfiguration.current
    val formatter = remember(configuration, withSeconds) {
        // The device's 12/24-hour choice, then the locale's own short form —
        // the same two-step the ring notification already formats with.
        if (DateFormat.is24HourFormat(context)) {
            DateTimeFormatter.ofPattern(if (withSeconds) "HH:mm:ss" else "HH:mm")
        } else {
            DateTimeFormatter.ofLocalizedTime(if (withSeconds) FormatStyle.MEDIUM else FormatStyle.SHORT)
        }
    }
    return remember(formatter) {
        { time -> formatter.format(time) }
    }
}

/** Delegates to [rememberLocalTimeFormatter]. Unchanged for every existing caller. */
@Composable
internal fun rememberAlarmTimeFormatter(): (TimeOfDay) -> String {
    val formatLocalTime = rememberLocalTimeFormatter()
    return remember(formatLocalTime) {
        { time -> formatLocalTime(LocalTime.of(time.hour, time.minute)) }
    }
}
