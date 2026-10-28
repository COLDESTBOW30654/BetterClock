package de.jeanlucmakiola.clockula.ring

import android.app.Activity
import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.provider.Settings

/**
 * Opens a ring screen directly where a full-screen intent would only show a
 * heads-up.
 *
 * A full-screen intent opens its activity only when the phone is locked or the
 * display is off. On a phone in use SystemUI shows it as a heads-up, so the
 * ring screen never comes up, not even while the user is inside Clockula.
 * Android lets an app start activities from the background while it has a
 * visible window, or while it holds "display over other apps". The ring
 * services use the first always, and the second only when the user turned on
 * [overOtherApps]. A locked or dark phone is left to the full-screen intent,
 * so the screen is never opened twice.
 */
object ForegroundRingScreen {

    fun launch(context: Context, screen: Class<out Activity>, overOtherApps: Boolean) {
        val allowed = appIsVisible() ||
            (overOtherApps && Settings.canDrawOverlays(context) && phoneInUse(context))
        if (!allowed) return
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

    /** Display on and unlocked: the one case the full-screen intent hands to a heads-up. */
    private fun phoneInUse(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isInteractive &&
            !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
}
