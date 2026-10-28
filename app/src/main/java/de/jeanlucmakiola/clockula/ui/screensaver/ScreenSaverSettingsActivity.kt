package de.jeanlucmakiola.clockula.ui.screensaver

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.ui.theme.ClockulaTheme
import de.jeanlucmakiola.floret.components.CollapsingScaffold
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import de.jeanlucmakiola.floret.prefs.isPureBlack
import javax.inject.Inject

/**
 * The screen saver's settings as Android opens them: the gear next to
 * Clockula in Settings → Display → Screen saver (`android:settingsActivity`
 * in `res/xml/screen_saver_info.xml`). The same rows as Settings → Clock,
 * in the app's own theme.
 *
 * Exported because only an exported activity can be started by the Settings
 * app; it takes no extras and does nothing a user could not do in-app.
 */
@AndroidEntryPoint
class ScreenSaverSettingsActivity : ComponentActivity() {

    @Inject lateinit var settingsPrefs: SettingsPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val appearance by settingsPrefs.appearance.collectAsStateWithLifecycle(initialValue = Appearance())
            val darkTheme = appearance.themeMode.isDark(isSystemInDarkTheme())
            // The bars follow the app's resolved theme, not the device's
            // night flag, as MainActivity's do.
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
                )
            }
            ClockulaTheme(
                darkTheme = darkTheme,
                dynamicColor = appearance.dynamicColor,
                pureBlack = appearance.themeMode.isPureBlack,
            ) {
                CollapsingScaffold(title = stringResource(R.string.screen_saver_title), onBack = ::finish) {
                    ScreenSaverSettingsSection(inApp = false)
                }
            }
        }
    }
}
