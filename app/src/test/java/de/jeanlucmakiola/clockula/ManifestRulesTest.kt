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
    fun `exactly two components are exported`() {
        val exported = Regex("<(activity|service|receiver|provider)\\b[\\s\\S]*?(?:/>|</\\1>)")
            .findAll(text)
            .map { it.value }
            .filter { it.contains("android:exported=\"true\"") }
            .map { Regex("android:name=\"([^\"]+)\"").find(it)!!.groupValues[1] }
            .toList()

        assertThat(exported).containsExactly(".MainActivity", ".interop.AlarmClockActivity")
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
    fun `every receiver is still unexported`() {
        val exportedReceivers = Regex("<receiver\\b[\\s\\S]*?(?:/>|</receiver>)")
            .findAll(text)
            .map { it.value }
            .filterNot { it.contains("android:exported=\"false\"") }
            .toList()

        assertThat(exportedReceivers).isEmpty()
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
        )
    }
}
