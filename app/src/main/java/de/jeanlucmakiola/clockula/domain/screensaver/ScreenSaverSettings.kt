package de.jeanlucmakiola.clockula.domain.screensaver

/** The screen saver's two faces: the time as numerals, or the world clock's dial. */
enum class ScreenSaverStyle { DIGITAL, ANALOG }

/**
 * What the screen saver shows. [nightMode] is Google Clock's "very dim
 * display, for dark rooms": dim colours on black and the display itself
 * turned down, for a phone on a bedside table.
 */
data class ScreenSaverSettings(
    val style: ScreenSaverStyle = ScreenSaverStyle.DIGITAL,
    val nightMode: Boolean = false,
)
