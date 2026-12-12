package de.jeanlucmakiola.clockula.ui.screensaver

import android.service.dreams.DreamService
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Clockula's screen saver, as the system starts it — on a charger or a dock,
 * from Settings → Display → Screen saver. Non-interactive: any touch wakes
 * the device, as a screen saver should. Night mode turns the display down to
 * the system's dim level ([setScreenBright]) and the window's own
 * brightness to the same near-zero the in-app host uses, on top of the
 * dimmed colours.
 *
 * Lives in `ui/` because it hosts Compose. Its `ComposeView` finds its
 * lifecycle, view-model store and saved-state owners on the window's decor
 * view, where [DreamViewOwner] puts them before the view is attached.
 *
 * Its settings screen is [ScreenSaverSettingsActivity], named in
 * `res/xml/screen_saver_info.xml`.
 */
@AndroidEntryPoint
class ClockulaDreamService : DreamService() {

    @Inject internal lateinit var source: ScreenSaverSource

    private var owner: DreamViewOwner? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        // Dim until the settings say otherwise (ScreenSaverRoot).
        isScreenBright = false
        window.applyScreenSaverBrightness(nightMode = true)

        val owner = DreamViewOwner().also { owner = it }
        owner.create(window.decorView)
        setContentView(
            // The window's context, not the service's: a Service is not a UI
            // context, and the window's knows its display's density and size.
            ComposeView(window.context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent {
                    ScreenSaverRoot(source, onNightModeChanged = { night ->
                        isScreenBright = !night
                        window.applyScreenSaverBrightness(night)
                    })
                }
            },
        )
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        owner?.start()
    }

    override fun onDreamingStopped() {
        owner?.stop()
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        owner?.destroy()
        owner = null
        super.onDetachedFromWindow()
    }
}
