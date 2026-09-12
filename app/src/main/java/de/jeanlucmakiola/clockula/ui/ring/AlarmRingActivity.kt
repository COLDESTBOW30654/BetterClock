package de.jeanlucmakiola.clockula.ui.ring

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.ui.theme.ClockulaTheme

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()

        setContent {
            ClockulaTheme {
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
}
