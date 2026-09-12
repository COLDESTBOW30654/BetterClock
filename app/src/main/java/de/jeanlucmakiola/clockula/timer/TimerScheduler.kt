package de.jeanlucmakiola.clockula.timer

import kotlin.time.Duration

/** The single AlarmManager slot for timer expiry. Elapsed-realtime, never wall-clock (D4). */
interface TimerScheduler {
    /** Replaces the registration. [at] is a duration **since boot**. */
    fun scheduleExpiry(at: Duration)

    fun cancelExpiry()
}
