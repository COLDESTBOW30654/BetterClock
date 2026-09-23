package de.jeanlucmakiola.clockula.domain.text

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneSearch
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * One copy of the folding, so "café" cannot match on the zone picker and miss
 * on `ALARM_SEARCH_MODE_LABEL`. The lowercasing goes through `Locale.ROOT`
 * because a Turkish default locale turns "I" into a dotless "ı" and a search
 * silently stops matching for one set of users (M9 D18).
 */
class TextFoldingTest {

    @Test
    fun `folding strips diacritics and lowercases`() {
        assertThat(TextFolding.fold("São Paulo")).isEqualTo("sao paulo")
    }

    @Test
    fun `folding lowercases through the root locale, whatever the default is`() {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr"))
        try {
            assertThat(TextFolding.fold("I")).isEqualTo("i")
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `a substring match ignores case`() {
        assertThat(TextFolding.containsFolded("Morning gym", "GYM")).isTrue()
    }

    @Test
    fun `a blank needle matches nothing`() {
        val matches = listOf(
            TextFolding.containsFolded("Morning gym", "   "),
            TextFolding.containsFolded("Morning gym", ""),
        )

        assertThat(matches).containsExactly(false, false)
    }

    @Test
    fun `folding is applied to both sides of the match`() {
        val matches = listOf(
            TextFolding.containsFolded("Café", "cafe"),
            TextFolding.containsFolded("cafe", "café"),
        )

        assertThat(matches).containsExactly(true, true)
    }

    @Test
    fun `the zone search folds through the same function it always did`() {
        val samples = listOf("São Paulo", "Köln", "ISTANBUL", "Ho Chi Minh", "Ørsted")

        assertThat(samples.map(TextFolding::fold)).isEqualTo(samples.map(ZoneSearch::fold))
    }
}
