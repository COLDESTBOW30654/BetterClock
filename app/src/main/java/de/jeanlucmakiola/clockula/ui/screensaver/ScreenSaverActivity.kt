package de.jeanlucmakiola.clockula.ui.screensaver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The screen saver on demand, from the tabs' overflow menu. An app cannot
 * start the system's dream without a system permission, so this shows the
 * same [ScreenSaverRoot] full-screen instead, the way Google Clock's own
 * "Screen saver" item does.
 *
 * Any touch closes it, as it would end a dream. It keeps the screen on only
 * while the phone is charging: on battery the display times out as it
 * normally would, so a screen saver left open in a bag does not drain it.
 * Kept on or not, the phone still locks on its usual timeout
 * (`FLAG_ALLOW_LOCK_WHILE_SCREEN_ON`, as DeskClock's screen saver does) and
 * the screen saver carries on over the lock screen, so a phone left on the
 * charger overnight is not left unlocked; a touch then lands on the keyguard.
 * Night mode turns the window's own brightness down to almost nothing; the
 * window starts that way, until the settings are known.
 */
@AndroidEntryPoint
class ScreenSaverActivity : ComponentActivity() {

    @Inject internal lateinit var source: ScreenSaverSource

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = applyKeepScreenOn(intent)
    }

    /** The flag last applied; null until the first battery state. Changing a window flag costs a relayout, and the battery reports far more often than the plug changes. */
    private var keepingScreenOn: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON)
        applyNightBrightness(true)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent { ScreenSaverRoot(source, onNightModeChanged = ::applyNightBrightness) }
    }

    override fun onStart() {
        super.onStart()
        // ACTION_BATTERY_CHANGED is sticky: registering returns the current
        // state at once, then every change while the screen saver is shown.
        val sticky = ContextCompat.registerReceiver(
            this,
            powerReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        sticky?.let(::applyKeepScreenOn)
    }

    override fun onStop() {
        unregisterReceiver(powerReceiver)
        super.onStop()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        finish()
    }

    private fun applyKeepScreenOn(battery: Intent) {
        val charging = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        if (charging == keepingScreenOn) return
        keepingScreenOn = charging
        if (charging) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun applyNightBrightness(nightMode: Boolean) {
        window.attributes = window.attributes.apply {
            screenBrightness = if (nightMode) NIGHT_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
    }

    private companion object {
        /** Near the bottom of the panel's range; not 0, which some panels take as "off". */
        const val NIGHT_BRIGHTNESS = 0.01f
    }
}
