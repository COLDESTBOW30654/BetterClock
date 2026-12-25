package de.jeanlucmakiola.clockula.ui.tile

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.service.quicksettings.TileService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.alarm.AlarmIntents
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.tile.NextAlarmTileService
import de.jeanlucmakiola.clockula.ui.theme.AppTheme
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.clockula.ui.widget.config.QuickTimerPicker
import de.jeanlucmakiola.clockula.ui.widget.openAppIntent
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import de.jeanlucmakiola.floret.prefs.isPureBlack
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.time.Duration
import javax.inject.Inject

/**
 * What long-pressing one of the Quick Settings tiles opens (#26) — the
 * platform's `QS_TILE_PREFERENCES` action, which names the tile in
 * `Intent.EXTRA_COMPONENT_NAME`.
 *
 * The quick-timer tile's one setting is its duration, so for it this is the
 * quick-timer widget's own duration picker, saved the moment a row is
 * picked, like every other setting in the app. The next-alarm tile has
 * nothing to set, so its long-press opens the Alarms tab — what its tap does —
 * rather than an empty screen.
 */
@AndroidEntryPoint
class TilePreferencesActivity : ComponentActivity() {

    @Inject lateinit var settingsPrefs: SettingsPrefs

    /** Set once a pick is being written, so the picker's own dismiss can't finish underneath it. */
    private var saving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Answers only the action System UI sends. Not access control —
        // nothing behind it needs any: it is one setting, changed by a tap.
        if (intent?.action != TileService.ACTION_QS_TILE_PREFERENCES) {
            finish()
            return
        }
        // Guarded like `MainActivity.requestFrom`: this activity is exported,
        // and reading an extra unparcels the whole bundle.
        val tile = runCatching {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_COMPONENT_NAME, ComponentName::class.java)
        }.getOrNull()
        if (tile?.className == NextAlarmTileService::class.java.name) {
            startActivity(openAppIntent(this, AlarmIntents.ACTION_SHOW_ALARMS))
            finish()
            return
        }

        enableEdgeToEdge()
        setContent {
            val appearance by settingsPrefs.appearance.collectAsState(initial = Appearance())
            val designStyle by settingsPrefs.designStyle.collectAsState(initial = DesignStyle.MIUIX)
            val miuixDynamicColor by settingsPrefs.miuixDynamicColor.collectAsState(initial = false)
            // `null` until read, so the picker never flashes the default
            // before the stored duration arrives.
            val duration by settingsPrefs.quickTileDuration.collectAsState(initial = null)
            val darkTheme = appearance.themeMode.isDark(isSystemInDarkTheme())
            AppTheme(
                appearance = appearance,
                darkTheme = darkTheme,
                designStyle = designStyle,
                liquidGlass = false,
                dynamicColor = if (designStyle == DesignStyle.MIUIX) miuixDynamicColor else appearance.dynamicColor,
                pureBlack = darkTheme && appearance.themeMode.isPureBlack,
            ) {
                val bgColor = if (LocalDesignStyle.current == DesignStyle.MIUIX) {
                    MiuixTheme.colorScheme.background
                } else {
                    MaterialTheme.colorScheme.surface
                }
                Surface(modifier = Modifier.fillMaxSize(), color = bgColor) {}
                val current = duration ?: return@AppTheme
                QuickTimerPicker(
                    selected = current,
                    onSelect = ::save,
                    onDismiss = { if (!saving) finish() },
                    title = stringResource(R.string.tile_quick_timer_config_title),
                )
            }
        }
    }

    private fun save(duration: Duration) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            withContext(NonCancellable) { settingsPrefs.setQuickTileDuration(duration) }
            finish()
        }
    }
}
