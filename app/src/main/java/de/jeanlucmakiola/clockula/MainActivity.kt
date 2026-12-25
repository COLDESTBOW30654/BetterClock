package de.jeanlucmakiola.clockula

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.bedtime.BedtimeIntents
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.interop.InteropIntents
import de.jeanlucmakiola.clockula.ui.common.LocalWeekStart
import de.jeanlucmakiola.clockula.ui.crash.CrashReportActivity
import de.jeanlucmakiola.clockula.ui.shell.ClockulaShell
import de.jeanlucmakiola.clockula.ui.shell.ShellNavigation
import de.jeanlucmakiola.clockula.ui.shell.ShellRequest
import de.jeanlucmakiola.clockula.ui.shell.RequestNotificationPermissionOnce
import de.jeanlucmakiola.clockula.ui.theme.AppTheme
import de.jeanlucmakiola.floret.crash.CrashReportDialog
import de.jeanlucmakiola.floret.crash.CrashReporter
import de.jeanlucmakiola.floret.crash.submitCrashReport
import de.jeanlucmakiola.floret.prefs.Appearance
import de.jeanlucmakiola.floret.prefs.isDark
import de.jeanlucmakiola.floret.prefs.isPureBlack
import javax.inject.Inject

/**
 * Single activity: the theme — following the stored appearance preference — the
 * crash surface, and the four-tab shell with its live pill (docs/PLAN.md §9).
 * Every screen above it is a destination inside that shell's `NavHost`; the
 * ring screen is the one deliberate exception, since it has to come up over a
 * lock screen on its own.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Field-injected rather than read through a ViewModel: the appearance feeds
    // the theme before any screen exists, which is before the settings screen's
    // own ViewModel (ui/settings/SettingsViewModel, M10) is ever created.
    @Inject
    lateinit var settingsPrefs: SettingsPrefs

    // A captured crash report awaiting the user's decision, surfaced as a dialog
    // over the app on the next launch (the single-crash path). A startup
    // crash-loop is handled out of band, before setContent — see below.
    private var pendingCrashReport by mutableStateOf<String?>(null)

    /**
     * What an incoming intent asked the shell for, consumed once by it
     * (M6 D24, M9 D23). Read in both `onCreate` and `onNewIntent`, because the
     * activity is `singleTop`: tapping a timer notification with the app already
     * open delivers a new intent to the running instance rather than creating
     * one.
     *
     * Only ever *navigation*: the exported `AlarmClockActivity` has already done
     * the writing, so a process death that recreates this activity with its
     * original intent replays a tab selection and never a second alarm.
     */
    private var openRequest by mutableStateOf<ShellRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // If the app keeps crashing as it starts, the main UI can't be trusted
        // to come up. Route to the standalone report screen instead of
        // re-entering the crashing graph.
        if (CrashReporter.isCrashLoop(this)) {
            startActivity(Intent(this, CrashReportActivity::class.java))
            finish()
            return
        }

        // Surface a single captured crash as a dialog on the next launch.
        if (CrashReporter.shouldPrompt(this)) pendingCrashReport = CrashReporter.pendingReport(this)

        // Handled **once**. `setIntent` keeps the launching intent, so
        // re-deriving it on every configuration change would replay stateful
        // navigation: a rotation would force the user back into the editor,
        // re-open the timer setup sheet, or re-ask the dismiss question they
        // just answered. A new intent arrives through `onNewIntent` instead.
        if (savedInstanceState == null) openRequest = requestFrom(intent)

        setContent {
            // Until the first snapshot arrives, the family's defaults stand in —
            // follow the system, dynamic colour on — so the first frame is never
            // blocked on disk.
            val appearance by settingsPrefs.appearance
                .collectAsStateWithLifecycle(initialValue = Appearance())
            val darkTheme = appearance.themeMode.isDark(isSystemInDarkTheme())
            // Read here once rather than by each screen that lays out a week:
            // the alarm list, the alarm editor and bedtime all do (#30). The
            // last value is saved with the activity, so a rotation or a theme
            // change doesn't draw one frame in the locale's order first.
            var lastWeekStart by rememberSaveable { mutableStateOf(WeekStartPref.AUTO) }
            val weekStart by settingsPrefs.weekStart
                .collectAsStateWithLifecycle(initialValue = WeekStartPref.parse(lastWeekStart))
            LaunchedEffect(weekStart) { lastWeekStart = weekStart.storageValue }

            // 缓存最近一次界面风格与液态玻璃开关，避免旋转或重建时首帧闪烁。
            var lastDesignStyleName by rememberSaveable { mutableStateOf(DesignStyle.MIUIX.name) }
            val designStyle by settingsPrefs.designStyle
                .collectAsStateWithLifecycle(
                    initialValue = runCatching { DesignStyle.valueOf(lastDesignStyleName) }
                        .getOrDefault(DesignStyle.MIUIX),
                )
            LaunchedEffect(designStyle) { lastDesignStyleName = designStyle.name }

            var lastLiquidGlass by rememberSaveable { mutableStateOf(false) }
            val liquidGlass by settingsPrefs.liquidGlass
                .collectAsStateWithLifecycle(initialValue = lastLiquidGlass)
            LaunchedEffect(liquidGlass) { lastLiquidGlass = liquidGlass }

            var lastMiuixDynamicColor by rememberSaveable { mutableStateOf(false) }
            val miuixDynamicColor by settingsPrefs.miuixDynamicColor
                .collectAsStateWithLifecycle(initialValue = lastMiuixDynamicColor)
            LaunchedEffect(miuixDynamicColor) { lastMiuixDynamicColor = miuixDynamicColor }

            // The system bars follow the *resolved* theme, not the device night
            // flag: with the device dark and ThemeMode.LIGHT stored, deriving the
            // icon colours from the system would paint white icons onto a light
            // background. Re-applied whenever the stored preference changes.
            val pureBlack = darkTheme && appearance.themeMode.isPureBlack
            LaunchedEffect(darkTheme, pureBlack, designStyle) { applyEdgeToEdge(darkTheme, pureBlack) }

            val effectiveDynamicColor = if (designStyle == DesignStyle.MIUIX) {
                miuixDynamicColor
            } else {
                appearance.dynamicColor
            }
            AppTheme(
                appearance = appearance,
                darkTheme = darkTheme,
                designStyle = designStyle,
                liquidGlass = liquidGlass,
                dynamicColor = effectiveDynamicColor,
                pureBlack = pureBlack,
            ) {
                CompositionLocalProvider(LocalWeekStart provides weekStart) {
                    ClockulaShell(
                        modifier = Modifier.fillMaxSize(),
                        pureBlack = pureBlack,
                        openRequest = openRequest,
                        // Consumed once: a request left standing would re-select the
                        // tab on every recomposition and fight the user's taps.
                        onRequestConsumed = { openRequest = null },
                    )
                }
                // First launch asks for notifications once, and only here:
                // it belongs to starting the app, not to any one tab.
                RequestNotificationPermissionOnce(settingsPrefs)
                pendingCrashReport?.let { report ->
                    CrashReportDialog(
                        report = report,
                        onSend = {
                            submitCrashReport(this@MainActivity, report)
                            CrashReporter.clearReport(this@MainActivity)
                            pendingCrashReport = null
                        },
                        onDismiss = {
                            CrashReporter.dismissPrompt(this@MainActivity)
                            pendingCrashReport = null
                        },
                    )
                }
            }
        }
    }

    private fun applyEdgeToEdge(darkTheme: Boolean, pureBlack: Boolean) {
        val darkScrim = if (pureBlack) NAV_BAR_BLACK_SCRIM else NAV_BAR_DARK_SCRIM
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme },
            navigationBarStyle = SystemBarStyle.auto(NAV_BAR_LIGHT_SCRIM, darkScrim) { darkTheme },
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequest = requestFrom(intent)
    }

    /**
     * Degrades rather than throws: a malformed intent still lands somewhere
     * sensible (M9 D23).
     *
     * Each extra read is guarded, because reading *any* extra unparcels the
     * whole `Bundle`. This activity is exported, so another app can hand it a
     * Parcelable whose class is not in our classloader, and the
     * `BadParcelableException` that follows would be thrown inside `onCreate` —
     * a launch crash that also feeds `CrashReporter.isCrashLoop`. Reading the
     * action never unparcels, so an intent we cannot unpack still selects its
     * tab. `IntentExtrasReader.read` carries the same guard.
     */
    private fun requestFrom(intent: Intent?): ShellRequest? {
        if (intent == null) return null
        val alarmId = runCatching { intent.getLongExtra(InteropIntents.EXTRA_ALARM_ID, 0L) }.getOrNull()
        val alarmIds = runCatching { intent.getLongArrayExtra(InteropIntents.EXTRA_ALARM_IDS) }
            .getOrNull()
            ?.toList()
            .orEmpty()
        // Settings opens the bedtime rule's configuration activity (this one)
        // with the rule id and no action; that is the bedtime screen (issue #1).
        val forZenRule = intent.action == null &&
            runCatching { BedtimeIntents.ZEN_RULE_EXTRAS.any(intent::hasExtra) }.getOrDefault(false)
        val action = if (forZenRule) BedtimeIntents.ACTION_SHOW_BEDTIME else intent.action
        return ShellNavigation.requestFor(action, alarmId, alarmIds)
    }

    override fun onResume() {
        super.onResume()
        // A successful start breaks any loop; reset the timing trail so a later
        // ordinary crash isn't mistaken for a loop.
        CrashReporter.markHealthy(this)
    }
}

/** The scrims androidx uses for a three-button navigation bar, matched exactly. */
private val NAV_BAR_LIGHT_SCRIM = Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val NAV_BAR_DARK_SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)

/** The Black theme's: the dark one's alpha over black, so the bar reads black (#28). */
private val NAV_BAR_BLACK_SCRIM = Color.argb(0x80, 0x00, 0x00, 0x00)
