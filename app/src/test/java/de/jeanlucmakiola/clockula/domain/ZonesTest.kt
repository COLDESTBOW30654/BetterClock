package de.jeanlucmakiola.clockula.domain

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * IANA zone ids, not a bespoke city table. The same validation M9 will run over
 * a hostile intent extra.
 */
class ZonesTest {

    @Test
    fun `a real region id is valid`() {
        assertThat(Zones.isValid("Europe/Berlin")).isTrue()
        assertThat(Zones.isValid("America/New_York")).isTrue()
        assertThat(Zones.isValid("Pacific/Auckland")).isTrue()
    }

    @Test
    fun `UTC is valid`() {
        assertThat(Zones.isValid("UTC")).isTrue()
    }

    @Test
    fun `a blank id is invalid`() {
        assertThat(Zones.isValid("")).isFalse()
        assertThat(Zones.isValid("   ")).isFalse()
    }

    @Test
    fun `an unknown zone is invalid`() {
        assertThat(Zones.isValid("Mars/Olympus_Mons")).isFalse()
    }

    @Test
    fun `a fixed offset is not an IANA zone`() {
        assertThat(Zones.isValid("+02:00")).isFalse()
        assertThat(Zones.isValid("GMT+2")).isFalse()
    }

    @Test
    fun `normalise trims surrounding whitespace`() {
        assertThat(Zones.normalise("  Europe/Berlin  ")).isEqualTo("Europe/Berlin")
    }

    @Test
    fun `normalise returns null for anything invalid`() {
        assertThat(Zones.normalise(null)).isNull()
        assertThat(Zones.normalise("")).isNull()
        assertThat(Zones.normalise("Mars/Phobos")).isNull()
        assertThat(Zones.normalise("+02:00")).isNull()
    }
}
