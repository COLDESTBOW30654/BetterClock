package de.jeanlucmakiola.clockula.alarm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * `BroadcastReceiver.onReceive` is abstract, so a Kotlin subclass cannot call
 * `super.onReceive(...)` — and that call is exactly where Hilt injects. One
 * concrete no-op base fixes it: the Hilt plugin rewrites each receiver's
 * superclass to its generated `Hilt_…` class, whose `onReceive` does the
 * injection, and the `super` call above resolves there at runtime.
 */
abstract class HiltBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
