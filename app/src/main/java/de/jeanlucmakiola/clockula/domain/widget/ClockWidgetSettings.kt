package de.jeanlucmakiola.clockula.domain.widget

/**
 * The digital faces a [de.jeanlucmakiola.clockula.widget.ClockWidget]
 * instance can render, in picker order. [REGULAR] is the default, so an
 * already-placed widget (no stored style) and a "skip configuration"
 * placement both render the same plain face. Stored by [name], so the
 * original four keep theirs even where their labels changed (Classic, Thin).
 */
enum class DigitalClockStyle { REGULAR, LIGHT, BOLD, PILL, STACKED }

/** Whether [this] face has room for world-clock rows at all — only the card faces do. */
val DigitalClockStyle.showsWorldClocks: Boolean
    get() = this == DigitalClockStyle.REGULAR || this == DigitalClockStyle.LIGHT || this == DigitalClockStyle.BOLD

/** Anything unreadable, or a name this enum no longer has, falls back to [DigitalClockStyle.REGULAR]. */
fun parseDigitalClockStyle(raw: String?): DigitalClockStyle =
    raw?.let { runCatching { DigitalClockStyle.valueOf(it) }.getOrNull() } ?: DigitalClockStyle.REGULAR

/**
 * One digital-clock widget instance's own picks, stored per-instance
 * (`widget/ClockWidgetState.kt`) — never app-wide. [showDate] defaults to
 * true, [showWorldClocks] to false: world clocks are opt-in.
 */
data class DigitalClockSettings(
    val style: DigitalClockStyle = DigitalClockStyle.REGULAR,
    val showDate: Boolean = true,
    val showWorldClocks: Boolean = false,
)
