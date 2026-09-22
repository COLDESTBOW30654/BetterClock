package de.jeanlucmakiola.clockula.stopwatch

/** Brings the foreground service up while the stopwatch is active and down when it is not (D15). */
interface StopwatchServiceHandle {
    fun sync(active: Boolean)
}
