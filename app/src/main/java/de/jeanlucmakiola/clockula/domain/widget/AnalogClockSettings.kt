package de.jeanlucmakiola.clockula.domain.widget

/**
 * The analog faces an [de.jeanlucmakiola.clockula.widget.AnalogClockWidget]
 * instance can render: a dial shape (one of the M3 Expressive `MaterialShapes`,
 * as `res/drawable/widget_analog_dial_*`) plus what sits on it. See
 * `ui/widget/AnalogClockWidgetContent.kt` for the mapping.
 */
enum class AnalogClockStyle { ROUND, NUMERAL, BADGE, COOKIE, SUNNY, SCALLOP, CLOVER, SQUARE, PETAL }

/** Anything unreadable, or a name this enum no longer has, falls back to [AnalogClockStyle.ROUND]. */
fun parseAnalogClockStyle(raw: String?): AnalogClockStyle =
    raw?.let { runCatching { AnalogClockStyle.valueOf(it) }.getOrNull() } ?: AnalogClockStyle.ROUND
