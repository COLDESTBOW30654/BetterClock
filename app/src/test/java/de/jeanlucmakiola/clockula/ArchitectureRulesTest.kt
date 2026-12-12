package de.jeanlucmakiola.clockula

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * docs/PLAN.md §0's boundary, made mechanical: the app talks to repository
 * interfaces and plain-Kotlin models, and only `data/` knows Room exists.
 * A grep is a weaker tool than a compiler, but it is the one that fails the
 * build when someone reaches through the seam.
 */
class ArchitectureRulesTest {

    private val mainSourceRoot: File = listOf(File("src/main/java"), File("app/src/main/java"))
        .firstOrNull { it.isDirectory }
        ?: error("Could not resolve the main source root from ${File("").absolutePath}")

    private val kotlinSources: List<File> =
        mainSourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private val outsideDataLayer: List<File> =
        kotlinSources.filterNot { it.invariantSeparatorsPath.contains("de/jeanlucmakiola/clockula/data/") }

    private fun List<File>.containing(vararg needles: String): List<String> =
        filter { file -> needles.any { it in file.readText() } }.map { it.invariantSeparatorsPath }

    /**
     * As [containing], but blind to comments: prose may name a platform class
     * it explains — `AlarmEditorViewModel`'s KDoc says "no AlarmManager
     * traffic" — while code that *uses* one is the offence.
     */
    private fun List<File>.usingInCode(vararg needles: String): List<String> = filter { file ->
        file.readLines()
            .map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
            .any { line -> needles.any { it in line } }
    }.map { it.invariantSeparatorsPath }

    @Test
    fun `Room does not leak above the data layer`() {
        val offenders = outsideDataLayer.containing("androidx.room")

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `no Dao or Query annotation appears outside the data layer`() {
        val offenders = outsideDataLayer.containing("@Dao", "@Query")

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `no entity or dao type is named outside the data layer`() {
        val offenders = outsideDataLayer.containing(
            "AlarmEntity",
            "TimerEntity",
            "WorldClockEntity",
            "LapEntity",
            "AlarmStateEntity",
            "AlarmStateDao",
            "AlarmStateMapper",
            "AlarmDao",
            "TimerDao",
            "WorldClockDao",
            "LapDao",
            "ClockulaDatabase",
        )

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `the domain is free of Android types`() {
        val domain = kotlinSources
            .filter { it.invariantSeparatorsPath.contains("de/jeanlucmakiola/clockula/domain/") }
        val offenders = domain.filter { file ->
            file.readLines().any { it.startsWith("import android.") || it.startsWith("import androidx.") }
        }.map { it.invariantSeparatorsPath }

        assertThat(offenders).isEmpty()
    }

    /**
     * Compose may live in `ui/` and in the one activity that hosts it, and
     * nowhere else — the shell's decision surface is pure Kotlin by
     * construction, which is what earns the no-Robolectric posture (D17).
     */
    private val composeAllowlist: List<String> = kotlinSources
        .filter { file -> file.readLines().any { it.startsWith("import androidx.compose.") } }
        .map { it.invariantSeparatorsPath }

    @Test
    fun `Compose stays inside the ui package and its one host activity`() {
        val offenders = composeAllowlist.filterNot {
            it.contains("de/jeanlucmakiola/clockula/ui/") ||
                it.endsWith("de/jeanlucmakiola/clockula/MainActivity.kt")
        }

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `the ui layer names no literal colour`() {
        val literals = listOf(
            "Color(0x",
            "Color.Red", "Color.Green", "Color.Blue", "Color.Yellow", "Color.Cyan",
            "Color.Magenta", "Color.White", "Color.Black", "Color.Gray",
            "Color.LightGray", "Color.DarkGray",
        )
        val ui = kotlinSources.filter { file ->
            val path = file.invariantSeparatorsPath
            path.contains("de/jeanlucmakiola/clockula/ui/") &&
                !path.contains("de/jeanlucmakiola/clockula/ui/theme/")
        }

        val offenders = ui.containing(*literals.toTypedArray())

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `exactly one file outside the ui package may import Compose`() {
        val outsideUi = composeAllowlist.filterNot {
            it.contains("de/jeanlucmakiola/clockula/ui/")
        }

        assertThat(outsideUi).hasSize(1)
    }

    @Test
    fun `the alarm engine and its pure neighbours stay free of Android types`() {
        val jvmTestable = kotlinSources.filter { file ->
            val path = file.invariantSeparatorsPath
            path.contains("de/jeanlucmakiola/clockula/domain/alarm/") ||
                path.endsWith("de/jeanlucmakiola/clockula/alarm/AlarmEngine.kt") ||
                // M9 D28: the AlarmClock orchestrator is JVM-testable by
                // construction, exactly as the three engines are.
                path.endsWith("de/jeanlucmakiola/clockula/interop/AlarmClockHandler.kt") ||
                path.endsWith("de/jeanlucmakiola/clockula/timer/TimerEngine.kt") ||
                path.endsWith("de/jeanlucmakiola/clockula/stopwatch/StopwatchEngine.kt") ||
                path.endsWith("de/jeanlucmakiola/clockula/bedtime/BedtimeEngine.kt") ||
                path.endsWith("de/jeanlucmakiola/clockula/alarm/AlarmResolver.kt") ||
                path.contains("de/jeanlucmakiola/clockula/system/")
        }

        val offenders = jvmTestable.filter { file ->
            file.readLines().any { it.startsWith("import android.") || it.startsWith("import androidx.") }
        }.map { it.invariantSeparatorsPath }

        assertThat(offenders).isEmpty()
    }
    /**
     * M5 D27: the decision surface — every `*ViewModel`, `*UiState` and
     * `*Source` — is JVM-constructible by construction. That is what earns the
     * no-Robolectric posture, so it is a build rule rather than a habit.
     */
    private val decisionSurface: List<File> = kotlinSources.filter {
        it.name.endsWith("ViewModel.kt") ||
            it.name.endsWith("UiState.kt") ||
            it.name.endsWith("Source.kt")
    }

    @Test
    fun `the decision surface cannot acquire a Composable`() {
        val offenders = decisionSurface.filter { file ->
            file.readLines().any { it.startsWith("import androidx.compose.") }
        }.map { it.invariantSeparatorsPath }

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `the decision surface names no Android type`() {
        val offenders = decisionSurface.filter { file ->
            file.readLines().any { it.startsWith("import android.") }
        }.map { it.invariantSeparatorsPath }

        assertThat(offenders).isEmpty()
    }

    @Test
    fun `the screen re-derives none of the engine's time arithmetic`() {
        val ui = kotlinSources
            .filter { it.invariantSeparatorsPath.contains("de/jeanlucmakiola/clockula/ui/") }

        val offenders = ui.containing("AlarmResolver", "AlarmOccurrences")

        assertThat(offenders).isEmpty()
    }

    /**
     * M6 D31: the screen schedules nothing and decides no ring — the mirror of
     * "the screen re-derives none of the engine's time arithmetic".
     */
    @Test
    fun `the screen schedules no timer and decides no ring`() {
        val ui = kotlinSources
            .filter { it.invariantSeparatorsPath.contains("de/jeanlucmakiola/clockula/ui/") }

        val offenders = ui.usingInCode(
            "TimerScheduler",
            "TimerService",
            "TimerRingPolicy",
            "AlarmManager",
            // M7 D23: the screen posts no notification and starts no service.
            "StopwatchService",
            "StopwatchNotifications",
        )

        assertThat(offenders).isEmpty()
    }

    /**
     * M6 D31: "reuses M3's audio path" made mechanical. One `MediaPlayer`
     * wrapper for both ring paths (floret-kit's `TonePlayer`, behind
     * `ring/RingAudioPlayer`) and one for the picker's preview; a third
     * audio path cannot be added without the build failing. The `/ring/` match
     * covers the wrapper both before and after D8's package move.
     */
    @Test
    fun `MediaPlayer lives only in the ring path and the ringtone catalog`() {
        val offenders = kotlinSources.containing("MediaPlayer").filterNot { path ->
            path.contains("/ring/") || path.contains("de/jeanlucmakiola/clockula/data/ringtones/")
        }

        assertThat(offenders).isEmpty()
    }

    /** floret-kit's `TonePlayer` is that wrapper now, so only `RingAudioPlayer` may hold one. */
    @Test
    fun `TonePlayer lives only behind RingAudioPlayer`() {
        val offenders = kotlinSources.containing("TonePlayer").filterNot {
            it.endsWith("de/jeanlucmakiola/clockula/ring/RingAudioPlayer.kt")
        }

        assertThat(offenders).isEmpty()
    }

    /**
     * M7 D19: the stopwatch is silent. It never opens audio, never vibrates and
     * never takes a wake lock — which is the one thing a future "make the lap
     * button click" change would quietly break.
     */
    @Test
    fun `the stopwatch makes no sound`() {
        val stopwatch = kotlinSources
            .filter { it.invariantSeparatorsPath.contains("de/jeanlucmakiola/clockula/stopwatch/") }

        val offenders = stopwatch.usingInCode(
            "MediaPlayer",
            "RingAudioPlayer",
            "RingVibrator",
            "TonePlayer",
            "Vibrator",
            "AudioManager",
            // D3's "no wake lock, ever" is half of the promise this rule makes,
            // so the needle list has to name it too.
            "PowerManager",
            "WakeLock",
        )

        assertThat(offenders).isEmpty()
    }

    /**
     * M7 D12: tabular figures are configured **once**, in the theme, so no call
     * site ever re-specifies them and no readout can be left proportional.
     */
    @Test
    fun `tabular figures are configured only in the theme`() {
        val offenders = kotlinSources.containing("fontFeatureSettings").filterNot {
            it.contains("de/jeanlucmakiola/clockula/ui/theme/")
        }

        assertThat(offenders).isEmpty()
    }

    /**
     * M8 D24: ICU is a seam, not an ambient API. Every localised zone name the
     * app shows comes through `data/zones/`, so an OEM build with a broken ICU
     * degrades one caption instead of crashing a tab.
     */
    @Test
    fun `ICU is named only under the zone-names seam`() {
        val offenders = kotlinSources.usingInCode("android.icu").filterNot {
            it.contains("de/jeanlucmakiola/clockula/data/zones/")
        }

        assertThat(offenders).isEmpty()
    }

    /**
     * M8 D24: `docs/PLAN.md` §8's "not sprinkled everywhere", made mechanical.
     * The shape morph is the world clock's one showpiece; the ring screen and
     * timer progress are sanctioned too, so widening this allowlist is a
     * deliberate edit rather than a drift.
     *
     * The one widening: `ActionShapes`, the top-bar actions' shapes, drawn
     * only under the opt-in Shapes action style shared with the sibling apps
     * (floret's `ActionButton`). Icons stay the default.
     */
    @Test
    fun `MaterialShapes is drawn only on the world clock face and the opt-in shaped actions`() {
        val offenders = kotlinSources
            .usingInCode("MaterialShapes", "androidx.graphics.shapes")
            .filterNot { it.contains("de/jeanlucmakiola/clockula/ui/worldclock/") }
            .filterNot { it.endsWith("de/jeanlucmakiola/clockula/ui/common/ActionShapes.kt") }

        assertThat(offenders).isEmpty()
    }

    /**
     * M8 D24: the zone is a parameter, from `ZoneProvider` — never an ambient
     * read at a call site. Scoped to `domain/` and `ui/` on purpose:
     * `alarm/ring/RingNotifications.kt` formats a snooze time with
     * `systemDefault()` today, and rewriting it is not M8's business.
     */
    @Test
    fun `the domain and the ui read no ambient time zone`() {
        val domainAndUi = kotlinSources.filter {
            val path = it.invariantSeparatorsPath
            path.contains("de/jeanlucmakiola/clockula/domain/") ||
                path.contains("de/jeanlucmakiola/clockula/ui/")
        }

        val offenders = domainAndUi.usingInCode("ZoneId.systemDefault()", "TimeZone.getDefault()")

        assertThat(offenders).isEmpty()
    }

    /**
     * M9 D28: one vocabulary for the platform's `AlarmClock` strings, so a
     * second file cannot hardcode `"android.intent.action.SET_ALARM"` and drift
     * away from the door everyone else goes through.
     */
    @Test
    fun `the platform alarm-clock literals live in one file`() {
        val offenders = kotlinSources
            .containing("android.intent.action.SET_ALARM", "android.intent.extra.alarm.")
            .filterNot { it.endsWith("de/jeanlucmakiola/clockula/domain/interop/AlarmClockContract.kt") }

        assertThat(offenders).isEmpty()
    }

    /**
     * M9 D21: the next-alarm show intent is what the system opens when the user
     * taps the status-bar alarm icon. Pointing it at the ring screen opens a
     * ring screen for an alarm that is not ringing, which closes itself — so
     * the fix is pinned rather than left to be re-broken.
     */
    @Test
    fun `the next-alarm show intent never names the ring screen`() {
        val scheduler = kotlinSources
            .filter { it.invariantSeparatorsPath.endsWith("alarm/android/AndroidAlarmScheduler.kt") }

        assertThat(scheduler.usingInCode("AlarmRingActivity")).isEmpty()
    }

    /**
     * M9 D28: the screen does not parse intents — the mirror of "the screen
     * schedules no timer and decides no ring".
     */
    @Test
    fun `the screen parses no intent from another app`() {
        val ui = kotlinSources
            .filter { it.invariantSeparatorsPath.contains("de/jeanlucmakiola/clockula/ui/") }

        val offenders = ui.usingInCode("AlarmClockHandler", "AlarmClockRequests", "IntentExtras")

        assertThat(offenders).isEmpty()
    }
}
