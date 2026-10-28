package de.jeanlucmakiola.clockula.ring

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import de.jeanlucmakiola.clockula.domain.alarm.DirectLaunchFacts
import de.jeanlucmakiola.clockula.domain.alarm.DirectLaunchPolicy

/**
 * Opens a ring screen directly where a full-screen intent would only show a
 * heads-up.
 *
 * A full-screen intent opens its activity only when the phone is locked or the
 * display is off. On a phone in use SystemUI shows it as a heads-up, so the
 * ring screen never comes up, not even while the user is inside Clockula.
 * Android lets an app start activities from the background while it has a
 * visible window, or while it holds "display over other apps". When either
 * applies is [DirectLaunchPolicy]'s to say; this object only reads the facts.
 */
object ForegroundRingScreen {

    /** Every activity of this process between its onStart and its onStop. */
    private val started = mutableListOf<Activity>()

    /**
     * Registered once from the Application, so the started set is known
     * before anything can ring. A foreground service does not count: the ring
     * services are one at the moment they ask.
     */
    fun track(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                started += activity
            }

            override fun onActivityStopped(activity: Activity) {
                started -= activity
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** Whether a [screen] is up and not on its way out. */
    fun isShowing(screen: Class<out Activity>): Boolean =
        started.any { it.javaClass == screen && !it.isFinishing }

    /**
     * Opens [screen] if the policy says so. [screenShowing] is the caller's:
     * only it knows whether an open screen belongs to this very ring.
     */
    fun launch(context: Context, screen: Class<out Activity>, screenShowing: Boolean, overOtherApps: Boolean) {
        val facts = DirectLaunchFacts(
            phoneInUse = phoneInUse(context),
            appVisible = started.isNotEmpty(),
            screenShowing = screenShowing,
            overOtherApps = overOtherApps,
            canDrawOverlays = Settings.canDrawOverlays(context),
            inCall = inCall(context),
        )
        if (!DirectLaunchPolicy.opensDirectly(facts)) return
        // A refused start costs nothing: the notification is up either way.
        runCatching { context.startActivity(intent(context, screen)) }
    }

    /** The one way a ring screen is opened, directly or by a full-screen intent. */
    fun intent(context: Context, screen: Class<out Activity>): Intent =
        Intent(context, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    private fun phoneInUse(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isInteractive &&
            !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** The audio mode, which needs no phone permission, unlike the telecom APIs. */
    private fun inCall(context: Context): Boolean =
        when (context.getSystemService(AudioManager::class.java).mode) {
            AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE -> true
            else -> false
        }
}
