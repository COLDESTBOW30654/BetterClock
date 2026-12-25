package de.jeanlucmakiola.clockula.ui.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.ui.theme.AppTheme
import de.jeanlucmakiola.clockula.ui.theme.LocalDesignStyle
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import de.jeanlucmakiola.floret.prefs.isPureBlack
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme
import javax.inject.Inject

/**
 * What every widget config screen shares: resolving the instance it was
 * launched for, the configure-result contract, and the app's theme.
 *
 * Runs when a widget is placed (below API 31, or whenever the launcher doesn't
 * honour `configuration_optional`) and again from "Edit widget". The result
 * starts as `RESULT_CANCELED`, so backing out cancels a placement, as the
 * framework expects; only [save] turns it into `RESULT_OK`.
 */
abstract class WidgetConfigActivity : ComponentActivity() {

    @Inject lateinit var settingsPrefs: SettingsPrefs

    protected lateinit var glanceId: GlanceId
        private set

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    /** Set once [save] starts, so the picker's own dismiss can't finish (and cancel) underneath it. */
    private var saving = false

    /** The screen itself, inside [ConfigTheme]; [glanceId] is resolved by the time it runs. */
    @Composable
    protected abstract fun Content()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, resultIntent())
        // A missing or stale id (the widget removed meanwhile), or one that
        // isn't ours, throws here; there is nothing to configure, so just close.
        val id = appWidgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            ?.let { runCatching { GlanceAppWidgetManager(this).getGlanceIdBy(it) }.getOrNull() }
        if (id == null) {
            finish()
            return
        }
        glanceId = id
        enableEdgeToEdge()
        setContent { ConfigTheme { Content() } }
    }

    /**
     * Writes the instance's state via [write], then confirms and closes.
     * A picker that dismisses itself right after selecting is fine: [dismiss]
     * is a no-op from here on, and the write runs to completion even if the
     * activity is torn down meanwhile.
     */
    protected fun save(write: suspend () -> Unit) {
        if (saving) return
        saving = true
        lifecycleScope.launch {
            withContext(NonCancellable) { write() }
            setResult(RESULT_OK, resultIntent())
            finish()
        }
    }

    /** Back out without saving — unless a [save] is already under way. */
    protected fun dismiss() {
        if (!saving) finish()
    }

    @Composable
    private fun ConfigTheme(content: @Composable () -> Unit) {
        val appearance by settingsPrefs.appearance.collectAsState(initial = Appearance())
        val designStyle by settingsPrefs.designStyle.collectAsState(initial = DesignStyle.MIUIX)
        val miuixDynamicColor by settingsPrefs.miuixDynamicColor.collectAsState(initial = false)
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
            content()
        }
    }

    private fun resultIntent() = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
}
