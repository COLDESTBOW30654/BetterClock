package de.jeanlucmakiola.clockula

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.interop.AlarmClockContract
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The manifest is where this milestone can be silently wrong: an exported
 * component with no permission is a door anyone can push, a permission on
 * `MainActivity` makes the app unlaunchable, and an intent-filter with no
 * `<data>` element never matches an intent that has one. None of that fails a
 * compiler, so it fails here (M9 D28).
 */
class ManifestRulesTest {

    private val manifest: File = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml"))
        .firstOrNull { it.isFile }
        ?: error("Could not resolve the manifest from ${File("").absolutePath}")

    private val text: String = manifest.readText()

    /**
     * The `<activity>` … `</activity>` block whose `android:name` is [name], or
     * the empty string when there is none — so a missing declaration reads as a
     * plain assertion failure rather than an exception from the helper.
     */
    private fun activityBlock(name: String): String {
        val blocks = Regex("<activity\\b[\\s\\S]*?(?:/>|</activity>)").findAll(text).map { it.value }
        return blocks.firstOrNull { it.contains("android:name=\"$name\"") }.orEmpty()
    }

    @Test
    fun `exactly the launcher and its four aliases, the door, the six widget configurators, the six widget receivers, the screen saver and the tile surfaces are exported`() {
        val exported = Regex("<(activity|service|receiver|provider)\\b[\\s\\S]*?(?:/>|</\\1>)")
            .findAll(text)
            .map { it.value }
            .filter { it.contains("android:exported=\"true\"") }
            .map { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }
            .toList()

        // A GlanceAppWidgetReceiver must be exported for the platform to pick
        // it as a widget provider at all, and `the six widget receivers
        // answer only APPWIDGET_UPDATE` pins that each one is guarded to
        // that one platform-delivered broadcast and nothing wider. The six
        // widget config activities (M11's four, plus the next-alarm and
        // timer widgets' colour screens) are exported for the same reason —
        // only the launcher can start an `APPWIDGET_CONFIGURE` activity
        // cross-package — and guarded to that one action by `the six
        // widget configurators answer only APPWIDGET_CONFIGURE` below. The
        // screen saver's dream is bound by the system's dream manager and its
        // settings screen started by the Settings app, both from another
        // process; `the screen saver is bound only by the system` guards them.
        // The two Quick Settings tiles and their long-press screen (#26) are
        // exported for System UI, and pinned to that below the same way.
        assertThat(exported).containsExactly(
            ".MainActivity",
            ".BloomIconAlias",
            ".PlainIconAlias",
            ".BloomBrandAlias",
            ".PlainBrandAlias",
            ".interop.AlarmClockActivity",
            ".ui.widget.config.ClockWidgetConfigActivity",
            ".ui.widget.config.AnalogClockConfigActivity",
            ".ui.widget.config.StopwatchConfigActivity",
            ".ui.widget.config.QuickTimerConfigActivity",
            ".ui.widget.config.NextAlarmConfigActivity",
            ".ui.widget.config.TimerConfigActivity",
            ".widget.NextAlarmWidgetReceiver",
            ".widget.TimerWidgetReceiver",
            ".widget.ClockWidgetReceiver",
            ".widget.AnalogClockWidgetReceiver",
            ".widget.StopwatchWidgetReceiver",
            ".widget.QuickTimerWidgetReceiver",
            ".ui.screensaver.ClockulaDreamService",
            ".ui.screensaver.ScreenSaverSettingsActivity",
            ".tile.NextAlarmTileService",
            ".tile.QuickTimerTileService",
            ".ui.tile.TilePreferencesActivity",
        )
    }

    /**
     * Issue #25: the dream answers only the platform's DreamService action and
     * demands BIND_DREAM_SERVICE, which only the system holds; its settings
     * screen answers no intent at all, so it is reachable only by name.
     */
    @Test
    fun `the screen saver is bound only by the system`() {
        val dream = Regex("<service\\b[\\s\\S]*?</service>").findAll(text)
            .map { it.value }
            .first { it.contains("android:name=\".ui.screensaver.ClockulaDreamService\"") }
        val actions = Regex("<action\\s+android:name=\"([^\"]+)\"").findAll(dream)
            .map { it.groupValues[1] }
            .toList()

        assertThat(actions).containsExactly("android.service.dreams.DreamService")
        assertThat(dream).contains("android:permission=\"android.permission.BIND_DREAM_SERVICE\"")
        assertThat(activityBlock(".ui.screensaver.ScreenSaverSettingsActivity")).doesNotContain("<intent-filter")
        assertThat(activityBlock(".ui.screensaver.ScreenSaverActivity")).contains("android:exported=\"false\"")
    }

    /**
     * #26: a tile is exported so System UI can bind it, and only System UI
     * can: `BIND_QUICK_SETTINGS_TILE` is a signature permission. Without it,
     * any app could bind the quick-timer tile and click it.
     */
    @Test
    fun `the two tiles demand the system's bind permission and answer only QS_TILE`() {
        for (name in listOf(".tile.NextAlarmTileService", ".tile.QuickTimerTileService")) {
            val block = Regex("<service\\b[\\s\\S]*?(?:/>|</service>)")
                .findAll(text)
                .map { it.value }
                .first { it.contains("android:name=\"$name\"") }

            val actions = Regex("<action\\s+android:name=\"([^\"]+)\"").findAll(block)
                .map { it.groupValues[1] }
                .toList()

            assertThat(actions).containsExactly("android.service.quicksettings.action.QS_TILE")
            assertThat(block).contains("android:permission=\"android.permission.BIND_QUICK_SETTINGS_TILE\"")
        }
    }

    @Test
    fun `the tile preferences screen answers only QS_TILE_PREFERENCES`() {
        val block = activityBlock(".ui.tile.TilePreferencesActivity")

        val actions = Regex("<action\\s+android:name=\"([^\"]+)\"").findAll(block)
            .map { it.groupValues[1] }
            .toList()

        assertThat(actions).containsExactly("android.service.quicksettings.action.QS_TILE_PREFERENCES")
        assertThat(block).doesNotContain("android:permission")
    }

    /**
     * M11: the mirror of `the six widget receivers answer only
     * APPWIDGET_UPDATE` for the six widget config activities — being
     * exported cannot be widened into a second, wider surface by accident.
     */
    @Test
    fun `the six widget configurators answer only APPWIDGET_CONFIGURE`() {
        val configurators = listOf(
            ".ui.widget.config.ClockWidgetConfigActivity",
            ".ui.widget.config.AnalogClockConfigActivity",
            ".ui.widget.config.StopwatchConfigActivity",
            ".ui.widget.config.QuickTimerConfigActivity",
            ".ui.widget.config.NextAlarmConfigActivity",
            ".ui.widget.config.TimerConfigActivity",
        )
        for (name in configurators) {
            val block = activityBlock(name)

            val actions = Regex("<action\\s+android:name=\"([^\"]+)\"").findAll(block)
                .map { it.groupValues[1] }
                .toList()

            assertThat(actions).containsExactly("android.appwidget.action.APPWIDGET_CONFIGURE")
            assertThat(block).doesNotContain("android:permission")
        }
    }

    @Test
    fun `the door demands the caller's own alarm permission`() {
        assertThat(activityBlock(".interop.AlarmClockActivity"))
            .contains("android:permission=\"com.android.alarm.permission.SET_ALARM\"")
    }

    @Test
    fun `the launcher activity demands no permission`() {
        assertThat(activityBlock(".MainActivity")).doesNotContain("android:permission")
    }

    /**
     * The launcher entry moved onto one alias per icon and name
     * (LauncherEntryManager). Exactly one may ship enabled, or a fresh install
     * shows two icons or none.
     */
    @Test
    fun `the launcher entry is four aliases, only the bloom named Clock enabled by default`() {
        val aliases = Regex("<activity-alias\\b[\\s\\S]*?</activity-alias>").findAll(text)
            .map { it.value }
            .associateBy { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }

        assertThat(aliases.keys)
            .containsExactly(".BloomIconAlias", ".PlainIconAlias", ".BloomBrandAlias", ".PlainBrandAlias")
        for (block in aliases.values) {
            assertThat(block).contains("android:targetActivity=\".MainActivity\"")
            assertThat(block).contains("android.intent.category.LAUNCHER")
            assertThat(block).doesNotContain("android:permission")
        }
        assertThat(aliases.getValue(".BloomIconAlias")).contains("android:enabled=\"true\"")
        assertThat(aliases.getValue(".PlainIconAlias")).contains("android:enabled=\"false\"")
        for (brand in listOf(".BloomBrandAlias", ".PlainBrandAlias")) {
            assertThat(aliases.getValue(brand)).contains("android:enabled=\"false\"")
            assertThat(aliases.getValue(brand)).contains("android:label=\"@string/app_brand_name\"")
        }
        assertThat(activityBlock(".MainActivity")).doesNotContain("android.intent.category.LAUNCHER")
    }

    /**
     * Direct Boot (#37): exactly the alarm path runs before the first unlock.
     * Anything else marked aware would start before its storage or services
     * exist; any of these left out, and an alarm after a reboot waits for the
     * unlock again.
     */
    @Test
    fun `exactly the alarm path is direct-boot aware, and the boot receiver hears the locked boot`() {
        val aware = Regex("<(activity|service|receiver|provider)\\b[\\s\\S]*?(?:/>|</\\1>)")
            .findAll(text)
            .map { it.value }
            .filter { it.contains("android:directBootAware=\"true\"") }
            .map { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }
            .toList()

        assertThat(aware).containsExactly(
            ".ui.ring.AlarmRingActivity",
            ".alarm.ring.AlarmRingService",
            ".alarm.receiver.AlarmFireReceiver",
            ".alarm.receiver.AlarmActionReceiver",
            ".alarm.receiver.SystemEventReceiver",
        )
        assertThat(text).contains("android.intent.action.LOCKED_BOOT_COMPLETED")
    }

    @Test
    fun `every action the contract answers is named in the manifest`() {
        val missing = AlarmClockContract.ACTIONS.filterNot { text.contains("android:name=\"$it\"") }

        assertThat(missing).isEmpty()
    }

    @Test
    fun `the door declares one filter without data and one for its own scheme`() {
        val filters = Regex("<intent-filter[\\s\\S]*?</intent-filter>")
            .findAll(activityBlock(".interop.AlarmClockActivity"))
            .map { it.value }
            .toList()

        assertThat(filters).hasSize(2)
        assertThat(filters.filterNot { it.contains("<data") }).hasSize(1)
        val scheme = filters.single { it.contains("<data") }
        assertThat(scheme).contains("android:scheme=\"clockula\"")
        assertThat(scheme).contains(AlarmClockContract.ACTION_DISMISS_ALARM)
        assertThat(scheme).contains(AlarmClockContract.ACTION_DISMISS_TIMER)
    }

    @Test
    fun `the door leaves no trace in recents and no task of its own`() {
        val block = activityBlock(".interop.AlarmClockActivity")

        assertThat(block).contains("android:excludeFromRecents=\"true\"")
        assertThat(block).contains("android:noHistory=\"true\"")
        assertThat(block).contains("android:taskAffinity=\"\"")
    }

    @Test
    fun `every receiver but the six widget providers is still unexported`() {
        val widgetReceivers = setOf(
            ".widget.NextAlarmWidgetReceiver",
            ".widget.TimerWidgetReceiver",
            ".widget.ClockWidgetReceiver",
            ".widget.AnalogClockWidgetReceiver",
            ".widget.StopwatchWidgetReceiver",
            ".widget.QuickTimerWidgetReceiver",
        )
        val exportedReceivers = Regex("<receiver\\b[\\s\\S]*?(?:/>|</receiver>)")
            .findAll(text)
            .map { it.value }
            .filterNot { it.contains("android:exported=\"false\"") }
            .map { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }
            .toList()

        assertThat(exportedReceivers).containsExactlyElementsIn(widgetReceivers)
    }

    /**
     * A `GlanceAppWidgetReceiver` must be exported for the platform to offer
     * it as a widget provider, but that is the *only* door it may open — each
     * one answers `APPWIDGET_UPDATE` and nothing else, so being exported
     * cannot be widened into a second, wider surface by accident.
     */
    @Test
    fun `the six widget receivers answer only APPWIDGET_UPDATE`() {
        val widgetReceivers = listOf(
            ".widget.NextAlarmWidgetReceiver",
            ".widget.TimerWidgetReceiver",
            ".widget.ClockWidgetReceiver",
            ".widget.AnalogClockWidgetReceiver",
            ".widget.StopwatchWidgetReceiver",
            ".widget.QuickTimerWidgetReceiver",
        )
        for (name in widgetReceivers) {
            val block = Regex("<receiver\\b[\\s\\S]*?(?:/>|</receiver>)")
                .findAll(text)
                .map { it.value }
                .first { it.contains("android:name=\"$name\"") }

            val actions = Regex("<action\\s+android:name=\"([^\"]+)\"").findAll(block)
                .map { it.groupValues[1] }
                .toList()

            assertThat(actions).containsExactly("android.appwidget.action.APPWIDGET_UPDATE")
            assertThat(block).doesNotContain("android:permission")
        }
    }

    @Test
    fun `this milestone requests no new permission`() {
        val requested = Regex("<uses-permission[\\s\\S]*?android:name=\"([^\"]+)\"")
            .findAll(text)
            .map { it.groupValues[1] }
            .toList()

        assertThat(requested).containsExactly(
            "android.permission.USE_EXACT_ALARM",
            "android.permission.SCHEDULE_EXACT_ALARM",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.USE_FULL_SCREEN_INTENT",
            // The opt-in ring screen over other apps. Granted by hand, and
            // only after the user turns the setting on.
            "android.permission.SYSTEM_ALERT_WINDOW",
            "android.permission.POST_NOTIFICATIONS",
            // Already present for the timer's Live Update chip; not added by
            // M10, which — per docs/PLAN.md's amended §1 #2 — adds no permission
            // of its own for settings, backup, self-check or the widgets.
            "android.permission.POST_PROMOTED_NOTIFICATIONS",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
            "android.permission.WAKE_LOCK",
            "android.permission.VIBRATE",
            // Issue #1's opt-in bedtime mode. Install-time and harmless on its
            // own: it only lists Clockula under Do Not Disturb access, which
            // the user still has to grant by hand.
            "android.permission.ACCESS_NOTIFICATION_POLICY",
        )
    }
}
