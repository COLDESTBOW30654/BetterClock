package de.jeanlucmakiola.clockula.ui.common

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.jeanlucmakiola.clockula.domain.RingtoneOption
import de.jeanlucmakiola.clockula.domain.Ringtones
import org.junit.jupiter.api.Test

/**
 * The option list is pure: App default, Silent, the user's own sound when the
 * device list does not contain it, then the device's own tones (M5 D17). A
 * picker is never empty, and a SAF-picked file is never invisible.
 */
class RingtonePickerTest {

    private val tones = listOf(
        RingtoneOption("content://media/1", "Argon"),
        RingtoneOption("content://media/2", "Bright morning"),
        RingtoneOption("content://media/3", "Cesium"),
    )

    @Test
    fun `app default and silent always lead the list`() {
        val options = RingtonePicker.optionsFor(tones, storedUri = "content://media/2", storedTitle = "Bright morning")

        assertThat(options.take(2))
            .containsExactly(RingtoneChoice.AppDefault, RingtoneChoice.Silent)
            .inOrder()
    }

    @Test
    fun `the device's tones follow in the catalog's order`() {
        val options = RingtonePicker.optionsFor(tones, storedUri = null, storedTitle = null)

        assertThat(options.drop(2)).containsExactly(
            RingtoneChoice.Sound("content://media/1", "Argon"),
            RingtoneChoice.Sound("content://media/2", "Bright morning"),
            RingtoneChoice.Sound("content://media/3", "Cesium"),
        ).inOrder()
    }

    @Test
    fun `a sound the device does not list sits directly under silent`() {
        val options = RingtonePicker.optionsFor(
            tones,
            storedUri = "content://docs/mine.ogg",
            storedTitle = "Mine",
        )

        assertThat(options[2]).isEqualTo(RingtoneChoice.Sound("content://docs/mine.ogg", "Mine"))
    }

    @Test
    fun `a stored sound the device already lists is not duplicated`() {
        val options = RingtonePicker.optionsFor(
            tones,
            storedUri = "content://media/2",
            storedTitle = "Bright morning",
        )

        assertThat(options.filterIsInstance<RingtoneChoice.Sound>().map { it.uri })
            .containsExactly("content://media/1", "content://media/2", "content://media/3")
            .inOrder()
    }

    @Test
    fun `the silent sentinel adds no sound row of its own`() {
        val options = RingtonePicker.optionsFor(tones, storedUri = Ringtones.SILENT_URI, storedTitle = null)

        assertThat(options.filterIsInstance<RingtoneChoice.Sound>()).hasSize(tones.size)
    }

    @Test
    fun `no stored override adds no sound row of its own`() {
        val options = RingtonePicker.optionsFor(tones, storedUri = null, storedTitle = null)

        assertThat(options.filterIsInstance<RingtoneChoice.Sound>()).hasSize(tones.size)
    }

    @Test
    fun `a device with no alarm sounds still offers two choices`() {
        val options = RingtonePicker.optionsFor(emptyList(), storedUri = null, storedTitle = null)

        assertThat(options)
            .containsExactly(RingtoneChoice.AppDefault, RingtoneChoice.Silent)
            .inOrder()
    }

    @Test
    fun `a sound the device cannot name gets a blank title`() {
        val options = RingtonePicker.optionsFor(
            tones,
            storedUri = "content://docs/mine.ogg",
            storedTitle = null,
        )

        assertThat(options[2]).isEqualTo(RingtoneChoice.Sound("content://docs/mine.ogg", ""))
    }

    @Test
    fun `a duplicated device tone appears once, the first occurrence winning`() {
        val duplicated = tones + RingtoneOption("content://media/1", "Argon (copy)")

        val options = RingtonePicker.optionsFor(duplicated, storedUri = null, storedTitle = null)

        assertThat(options.filterIsInstance<RingtoneChoice.Sound>()).containsExactly(
            RingtoneChoice.Sound("content://media/1", "Argon"),
            RingtoneChoice.Sound("content://media/2", "Bright morning"),
            RingtoneChoice.Sound("content://media/3", "Cesium"),
        ).inOrder()
    }

    @Test
    fun `exactly one option is checked for each stored shape`() {
        val sound = RingtoneChoice.Sound("content://media/2", "Bright morning")
        val options = listOf(RingtoneChoice.AppDefault, RingtoneChoice.Silent, sound)
        val stored = listOf(null, Ringtones.SILENT_URI, "content://media/2")
        val expected = listOf(
            listOf(true, false, false),
            listOf(false, true, false),
            listOf(false, false, true),
        )

        stored.forEachIndexed { index, storedUri ->
            assertWithMessage("stored %s", storedUri)
                .that(options.map { RingtonePicker.isSelected(it, storedUri) })
                .isEqualTo(expected[index])
        }
    }
}
