package de.jeanlucmakiola.clockula.timer

/** Brings the foreground service up when something is active and down when nothing is (D6). */
interface TimerServiceHandle {
    fun sync(active: Boolean)
}
