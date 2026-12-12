package de.jeanlucmakiola.clockula.domain.timer

/**
 * How a timer's length is typed (#31): Google Clock's on-screen [KEYPAD], or
 * hours, minutes and seconds [FIELDS] typed on the device keyboard, like an
 * alarm's time. The keypad stays the default.
 */
enum class TimerInput { KEYPAD, FIELDS }
