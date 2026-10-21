package de.jeanlucmakiola.clockula.ring

import android.content.Context
import android.os.PowerManager

/**
 * Keeps the CPU awake across the gap between an AlarmManager broadcast and the
 * service it starts. The platform's own wake lock ends with the receiver, and
 * the service takes its own only after a database read, so without this a
 * dozing device can suspend in between and ring minutes late.
 *
 * Timed rather than released: the service holds its own lock well before the
 * timeout, and a lock that outlives a crashed hand-off cannot leak.
 */
object HandoffWakeLock {

    private const val TIMEOUT_MILLIS = 30_000L

    fun acquire(context: Context, tag: String) {
        val power = context.getSystemService(PowerManager::class.java) ?: return
        runCatching {
            power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag).apply {
                setReferenceCounted(false)
                acquire(TIMEOUT_MILLIS)
            }
        }
    }
}
