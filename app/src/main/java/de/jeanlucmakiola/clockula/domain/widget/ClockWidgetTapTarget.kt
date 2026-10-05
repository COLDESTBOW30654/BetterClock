package de.jeanlucmakiola.clockula.domain.widget

/**
 * Which tab a clock widget — digital or analog — opens when tapped, in tab
 * order. Picked per instance in the widget's config screen and stored by
 * [name] next to its style (`widget/ClockWidgetState.kt`).
 *
 * [ALARMS] is the default, so an instance placed before the setting existed,
 * or with configuration skipped, opens Alarms: a clock on the home screen is
 * most often tapped to set or check an alarm.
 */
enum class ClockWidgetTapTarget { ALARMS, TIMERS, STOPWATCH, WORLD_CLOCK }

/** Anything unreadable, or a name this enum no longer has, falls back to [ClockWidgetTapTarget.ALARMS]. */
fun parseClockWidgetTapTarget(raw: String?): ClockWidgetTapTarget =
    raw?.let { runCatching { ClockWidgetTapTarget.valueOf(it) }.getOrNull() } ?: ClockWidgetTapTarget.ALARMS
