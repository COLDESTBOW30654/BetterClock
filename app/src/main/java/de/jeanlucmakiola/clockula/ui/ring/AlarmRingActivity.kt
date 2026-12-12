package de.jeanlucmakiola.clockula.ui.ring

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.alarm.VolumeKeyEffect
import de.jeanlucmakiola.clockula.ui.theme.ClockulaTheme
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import javax.inject.Inject

/**
 * The window a firing alarm gets: over the lock screen, with the display turned
 * on and kept on, holding [RingScreen] for as long as the alarm is ringing.
 *
 * The content composes immediately and follows the ViewModel, so nothing waits
 * on storage before the screen is up; a session that turns out to be over (the
 * notification's Dismiss won the race, or a stale `showIntent` was tapped in the
 * status bar) resolves to `Finished` and the window closes itself.
 *
 * Back is swallowed at the composition root, outside the state `when`: an alarm
 * is not dismissed by leaving, and a back press while the session is still being
 * read must not drop the user onto the lock screen with the alarm still
 * sounding and no on-screen way to silence it.
 */
@AndroidEntryPoint
class AlarmRingActivity : ComponentActivity() {

    private val viewModel: AlarmRingViewModel by viewModels()

    /** Device-protected like the rest of storage, so it reads before the first unlock too. */
    @Inject
    lateinit var settingsPrefs: SettingsPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        setContent {
            // The app's own appearance, Black theme included: an alarm in a
            // dark bedroom should not open on light surfaces. Until the first
            // read the defaults stand in, so the ring is never held up.
            val appearance by settingsPrefs.appearance.collectAsStateWithLifecycle(initialValue = Appearance())
            ClockulaTheme(appearance = appearance, darkTheme = appearance.themeMode.isDark(isSystemInDarkTheme())) {
                // Installed for *every* state below, Loading included, and
                // deliberately without predictive back: there is nothing behind
                // this window to preview.
                BackHandler(enabled = true) { /* An alarm is not dismissed by leaving. */ }

                val state by viewModel.state.collectAsStateWithLifecycle()
                when (val current = state) {
                    // Nothing to draw yet, but the surface is already the right
                    // colour, so the window never flashes through.
                    RingUiState.Loading ->
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {}

                    is RingUiState.Ringing -> RingScreen(
                        state = current,
                        onSnooze = viewModel::onSnooze,
                        onDismissRequested = viewModel::onDismissRequested,
                        onAnswerChanged = viewModel::onAnswerChanged,
                        onSubmitAnswer = viewModel::onSubmitAnswer,
                        onHoldProgress = viewModel::onHoldProgress,
                        onEscape = viewModel::onEscape,
                    )

                    // The ring ending is what closes this screen, whoever ended
                    // it — the buttons here, the notification, or auto-silence.
                    RingUiState.Finished -> LaunchedEffect(Unit) { finish() }
                }
            }
        }
    }

    /** The volume keys whose press this screen claimed on the way down. */
    private val claimedKeys = mutableSetOf<Int>()

    /**
     * The volume keys, when the user chose for them to snooze, dismiss or do
     * nothing (#18). Both halves of the press are consumed so the volume does
     * not move, and the action runs once, on release, however long the key is
     * held. Whether a press is ours is decided on the way down and kept for the
     * release, so a press that already moved the volume (the session was still
     * loading) does not also snooze. "Change the volume" falls through to the
     * system untouched.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode !in VOLUME_KEYS) return super.onKeyDown(keyCode, event)
        if (event.repeatCount == 0) {
            val ours = viewModel.volumeKeyEffect() != VolumeKeyEffect.PASS_THROUGH
            if (ours) claimedKeys += keyCode else claimedKeys -= keyCode
        }
        return if (keyCode in claimedKeys) true else super.onKeyDown(keyCode, event)
    }

    /** A release that lands in another window must not leave its key claimed here. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) claimedKeys.clear()
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (!claimedKeys.remove(keyCode)) return super.onKeyUp(keyCode, event)
        if (!event.isCanceled) viewModel.onVolumeKey()
        return true
    }

    /**
     * Shown over the lock screen with the display turned on: an alarm the user
     * has to unlock to silence is not an alarm. `minSdk` is 29, so the
     * pre-API-27 window flags are not needed.
     *
     * `FLAG_KEEP_SCREEN_ON` is the "wake lock for the ring duration only" that
     * docs/PLAN.md §4 asks for — scoped to this window's life, so unlike a
     * `PowerManager.WakeLock` it cannot be leaked past the alarm.
     */
    private fun showOverLockScreen() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private companion object {
        val VOLUME_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
        )
    }
}
