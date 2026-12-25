package de.jeanlucmakiola.clockula.domain.worldclock

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * §5.2 — 19 cases. Search is a **word prefix over folded text** (D9): a user
 * typing ASCII finds a city spelled with diacritics, word order does not
 * matter, and "erl" does not find Berlin.
 */
class ZoneSearchTest {

    private val newYork = ZoneEntry(
        zoneId = "America/New_York",
        city = "New York",
        country = "United States",
    )

    private val berlin = ZoneEntry(
        zoneId = "Europe/Berlin",
        city = "Berlin",
        country = "Germany",
    )

    private val saoPaulo = ZoneEntry(
        zoneId = "America/Sao_Paulo",
        city = "São Paulo",
        country = "Brazil",
    )

    private val all = listOf(berlin, newYork, saoPaulo)

    /** §5.2 #1 */
    @Test
    fun `folding strips the diacritics a user will not type`() {
        assertThat(ZoneSearch.fold("São Paulo")).isEqualTo("sao paulo")
    }

    /** §5.2 #2 */
    @Test
    fun `folding lowercases and trims`() {
        assertThat(ZoneSearch.fold("Zürich")).isEqualTo("zurich")
        assertThat(ZoneSearch.fold("  BERLIN  ")).isEqualTo("berlin")
    }

    /** §5.2 #3 */
    @Test
    fun `an apostrophe is a word break like any other non-letter`() {
        assertThat(ZoneSearch.words("Côte d'Ivoire")).containsExactly("cote", "d", "ivoire").inOrder()
    }

    /** §5.2 #4 */
    @Test
    fun `a zone id splits into its own searchable words`() {
        assertThat(ZoneSearch.words("America/New_York"))
            .containsExactly("america", "new", "york").inOrder()
    }

    /** §5.2 #5 */
    @Test
    fun `blank text has no words`() {
        assertThat(ZoneSearch.words("")).isEmpty()
        assertThat(ZoneSearch.words("   ")).isEmpty()
    }

    /** §5.2 #6 */
    @Test
    fun `a whole word of the city matches`() {
        assertThat(ZoneSearch.matches(newYork, "york")).isTrue()
    }

    /** §5.2 #7 */
    @Test
    fun `a partial last word still matches as a prefix`() {
        assertThat(ZoneSearch.matches(newYork, "new yor")).isTrue()
    }

    /** §5.2 #8 */
    @Test
    fun `the order of the query's words does not matter`() {
        assertThat(ZoneSearch.matches(newYork, "yor new")).isTrue()
    }

    /** §5.2 #9 */
    @Test
    fun `a match is a prefix of a word, never a substring of one`() {
        assertThat(ZoneSearch.matches(berlin, "erl")).isFalse()
    }

    /** §5.2 #10 */
    @Test
    fun `the country is searched`() {
        assertThat(ZoneSearch.matches(berlin, "germany")).isTrue()
    }

    /** §5.2 #11 */
    @Test
    fun `a query matching nothing about the entry does not match`() {
        assertThat(ZoneSearch.matches(berlin, "america")).isFalse()
    }

    /** §5.2 #12 */
    @Test
    fun `the zone id's own words are searched`() {
        assertThat(ZoneSearch.matches(berlin, "europe")).isTrue()
    }

    /** §5.2 #13 */
    @Test
    fun `the query is folded as well as the entry`() {
        assertThat(ZoneSearch.matches(saoPaulo, "sao")).isTrue()
        assertThat(ZoneSearch.matches(saoPaulo, "SÃO")).isTrue()
    }

    /** §5.2 #14 */
    @Test
    fun `a blank query matches everything`() {
        assertThat(ZoneSearch.matches(berlin, "")).isTrue()
        assertThat(ZoneSearch.matches(berlin, "   ")).isTrue()
    }

    /** §5.2 #15 */
    @Test
    fun `a null country matches nothing rather than throwing`() {
        val countryless = berlin.copy(country = null)

        assertThat(ZoneSearch.matches(countryless, "germany")).isFalse()
    }

    /** §5.2 #16 */
    @Test
    fun `a blank query filters nothing out`() {
        val filtered = ZoneSearch.filter(all, "  ")

        assertThat(filtered).containsExactlyElementsIn(all).inOrder()
    }

    /** §5.2 #17 */
    @Test
    fun `a query keeps only the entries it matches`() {
        val filtered = ZoneSearch.filter(all, "york")

        assertThat(filtered).containsExactly(newYork)
    }

    /** §5.2 #18 */
    @Test
    fun `a query matching nothing yields an empty list`() {
        val filtered = ZoneSearch.filter(all, "zzz")

        assertThat(filtered).isEmpty()
    }

    /** §5.2 #19 */
    @Test
    fun `filtering preserves the catalog's order rather than ranking`() {
        val filtered = ZoneSearch.filter(all, "a")

        assertThat(filtered.map { it.zoneId })
            .containsExactly("America/New_York", "America/Sao_Paulo").inOrder()
    }

    @Test
    fun `Chinese queries match city and country substrings`() {
        val beijing = ZoneEntry(
            zoneId = "Asia/Shanghai",
            city = "北京",
            country = "中国",
        )

        assertThat(ZoneSearch.matches(beijing, "北京")).isTrue()
        assertThat(ZoneSearch.matches(beijing, "京")).isTrue()
        assertThat(ZoneSearch.matches(beijing, "国")).isTrue()
        assertThat(ZoneSearch.matches(beijing, "中国 北京")).isTrue()
        assertThat(ZoneSearch.matches(beijing, "东京")).isFalse()
    }

    @Test
    fun `mixed Han and Latin queries keep prefix rule for Latin words`() {
        val shanghai = ZoneEntry(
            zoneId = "Asia/Shanghai",
            city = "上海",
            country = "中国",
        )

        assertThat(ZoneSearch.matches(shanghai, "海 shang")).isTrue()
        assertThat(ZoneSearch.matches(shanghai, "海 hang")).isFalse()
    }
}
