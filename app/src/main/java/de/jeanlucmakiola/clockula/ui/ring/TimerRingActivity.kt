package de.jeanlucmakiola.clockula.ui.ring

import android.os.Bundle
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
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.AppTheme
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import de.jeanlucmakiola.floret.prefs.isPureBlack
import de.jeanlucmakiola.floret.ring.showOverLockScreen
import top.yukonga.miuix.kmp.theme.MiuixTheme
import javax.inject.Inject

/**
 * The window an expired timer gets, opened by the timer notification's
 * full-screen intent: over the lock screen with the display turned on, for as
 * long as any timer has expired. Without it, a timer finishing on a locked
 * phone rang behind a black screen (issue #15).
 *
 * Deliberately not [de.jeanlucmakiola.clockula.MainActivity]: that would put
 * the whole app over the lock screen.
 */
@AndroidEntryPoint
class TimerRingActivity : ComponentActivity() {

    private val viewModel: TimerRingViewModel by viewModels()

    /** Device-protected like the rest of storage, so it reads before the first unlock too. */
    @Inject
    lateinit var settingsPrefs: SettingsPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // As AlarmRingActivity: shown over the lock screen, display on, and
        // kept on for this window's life only.
        showOverLockScreen()

        setContent {
            // The app's own appearance, Black theme included: an alarm in a
            // dark bedroom should not open on light surfaces. Until the first
            // read the defaults stand in, so the ring is never held up.
            val appearance by settingsPrefs.appearance.collectAsStateWithLifecycle(initialValue = Appearance())
            val designStyle by settingsPrefs.designStyle.collectAsStateWithLifecycle(initialValue = DesignStyle.MIUIX)
            val miuixDynamicColor by settingsPrefs.miuixDynamicColor.collectAsStateWithLifecycle(initialValue = false)
            val darkTheme = appearance.themeMode.isDark(isSystemInDarkTheme())
            // 响铃界面严格禁用液态玻璃与实时模糊，保证锁屏唤醒速度与高对比可读性。
            AppTheme(
                appearance = appearance,
                darkTheme = darkTheme,
                designStyle = designStyle,
                liquidGlass = false,
                dynamicColor = if (designStyle == DesignStyle.MIUIX) miuixDynamicColor else appearance.dynamicColor,
                pureBlack = darkTheme && appearance.themeMode.isPureBlack,
            ) {
                BackHandler(enabled = true) { /* A timer is not stopped by leaving. */ }

                val state by viewModel.state.collectAsStateWithLifecycle()
                val bgColor = if (LocalDesignStyle.current == DesignStyle.MIUIX) {
                    MiuixTheme.colorScheme.background
                } else {
                    MaterialTheme.colorScheme.surface
                }
                when (val current = state) {
                    TimerRingUiState.Loading ->
                        Surface(Modifier.fillMaxSize(), color = bgColor) {}

                    is TimerRingUiState.Ringing -> TimerRingScreen(
                        state = current,
                        onStop = viewModel::onStop,
                        onAddMinute = viewModel::onAddMinute,
                    )

                    // Stopped here, from the shade or from the Timers tab, or
                    // auto-silenced: whoever ended the ring closes this window.
                    TimerRingUiState.Finished -> LaunchedEffect(Unit) { finish() }
                }
            }
        }
    }
}
