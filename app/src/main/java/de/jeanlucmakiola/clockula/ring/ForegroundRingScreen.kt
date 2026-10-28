package de.jeanlucmakiola.clockula.ring

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent

/**
 * Opens a ring screen directly while one of Clockula's own windows is on
 * screen.
 *
 * A full-screen intent opens its activity only when the phone is locked or the
 * display is off. On a phone in use, and so always while the user is inside
 * Clockula, SystemUI shows it as a heads-up and the ring screen never comes up.
 * An app with a visible window may start activities from the background, so
 * the ring services start the screen themselves in that one case. Everywhere
 * else the full-screen intent stays in charge, and a heads-up over another app
 * is what the platform asks for.
 */
object ForegroundRingScreen {

    fun launchIfVisible(context: Context, screen: Class<out Activity>) {
        if (!appIsVisible()) return
        // A refused start costs nothing: the notification is up either way.
        runCatching {
            context.startActivity(
                Intent(context, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        }
    }

    /** The process holds a visible activity, not only a foreground service. */
    private fun appIsVisible(): Boolean {
        val process = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(process)
        return process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }
}
