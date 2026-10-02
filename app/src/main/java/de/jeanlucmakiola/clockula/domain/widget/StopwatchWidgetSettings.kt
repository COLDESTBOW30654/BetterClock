package de.jeanlucmakiola.clockula.domain.widget

/**
 * The faces a [de.jeanlucmakiola.clockula.widget.StopwatchWidget] instance can
 * render. [CARD] is the original full-widget card; every other style is an M3
 * Expressive shape floating on the home screen, with the start/pause button
 * tucked against its lower-left edge and lap/reset in a pill at its upper
 * right. See `ui/widget/StopwatchWidgetContent.kt` for the mapping.
 */
enum class StopwatchWidgetStyle { CARD, CIRCLE, COOKIE, SUNNY, SQUARE }

/** Anything unreadable, or a name this enum no longer has, falls back to [StopwatchWidgetStyle.CARD] — what every instance placed before styles existed shows. */
fun parseStopwatchWidgetStyle(raw: String?): StopwatchWidgetStyle =
    raw?.let { runCatching { StopwatchWidgetStyle.valueOf(it) }.getOrNull() } ?: StopwatchWidgetStyle.CARD
