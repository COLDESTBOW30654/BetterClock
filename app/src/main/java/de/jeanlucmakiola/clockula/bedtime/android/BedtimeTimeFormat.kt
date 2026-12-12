package de.jeanlucmakiola.clockula.bedtime.android

import android.content.Context
import android.text.format.DateFormat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The same two steps `ui/common/AlarmTimeFormatter.kt` takes — the device's
 * 12/24-hour choice, then the locale's short form — for the two bedtime
 * strings the system shows outside the app: the mode's trigger line and the
 * reminder notification.
 */
internal fun formatBedtimeTime(context: Context, time: LocalTime): String {
    val formatter = if (DateFormat.is24HourFormat(context)) {
        DateTimeFormatter.ofPattern("HH:mm")
    } else {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    }
    return formatter.format(time)
}
