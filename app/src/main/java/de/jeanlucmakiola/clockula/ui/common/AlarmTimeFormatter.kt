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
 * one platform call. Shared by the ring screen, the alarm list and the editor,
 * so all three read a time the same way (M5).
 */
@Composable
internal fun rememberAlarmTimeFormatter(): (TimeOfDay) -> String {
    val context = LocalContext.current
    // The locale can change under a running activity, and the 12/24-hour
    // choice rides the same configuration, so both are re-read with it.
    val configuration = LocalConfiguration.current
    val formatter = remember(configuration) {
        // The device's 12/24-hour choice, then the locale's own short form —
        // the same two-step the ring notification already formats with.
        if (DateFormat.is24HourFormat(context)) {
            DateTimeFormatter.ofPattern("HH:mm")
        } else {
            DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
        }
    }
    return remember(formatter) {
        { time -> formatter.format(LocalTime.of(time.hour, time.minute)) }
    }
}
