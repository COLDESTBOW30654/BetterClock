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
}
