package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * A `Bundle` from another process is not a typed record: hostile input is an
 * `Int` where a `String` was documented, a `CharSequence` that is not a
 * `String`, a list with a null in it. Every accessor here is **total** — absent
 * and wrong-type both read back as null — because the platform's own typed
 * getters cannot tell those two apart, which is the distinction M9 is about.
 */
class IntentExtrasTest {

    private fun extras(vararg pairs: Pair<String, Any?>) = IntentExtras(mapOf(*pairs))

    @Test
    fun `an empty bundle reads back as nothing at all`() {
        val extras = IntentExtras.EMPTY

        assertThat(
            listOf(
                extras.has("k"),
                extras.int("k"),
                extras.string("k"),
                extras.boolean("k"),
                extras.intList("k"),
            ),
        ).containsExactly(false, null, null, null, null).inOrder()
    }

    @Test
    fun `an Int reads back as an Int`() {
        assertThat(extras("k" to 7).int("k")).isEqualTo(7)
    }

    @Test
    fun `a numeric String is not an Int`() {
        assertThat(extras("k" to "7").int("k")).isNull()
    }

    @Test
    fun `a Long is not an Int`() {
        assertThat(extras("k" to 7L).int("k")).isNull()
    }

    @Test
    fun `a key that is present but null reads as null and still counts as present`() {
        val extras = extras("k" to null)

        assertThat(listOf(extras.int("k"), extras.has("k"))).containsExactly(null, true).inOrder()
    }

    @Test
    fun `a String reads back as itself`() {
        assertThat(extras("k" to "hi").string("k")).isEqualTo("hi")
    }

    @Test
    fun `any CharSequence reads back as its toString`() {
        assertThat(extras("k" to StringBuilder("hi")).string("k")).isEqualTo("hi")
    }

    @Test
    fun `an Int is not a String`() {
        assertThat(extras("k" to 7).string("k")).isNull()
    }

    @Test
    fun `only a real Boolean is a Boolean`() {
        val read = listOf(extras("k" to true).boolean("k"), extras("k" to "true").boolean("k"))

        assertThat(read).containsExactly(true, null).inOrder()
    }

    @Test
    fun `a list of Ints reads back in order`() {
        assertThat(extras("k" to listOf(1, 2, 3)).intList("k")).containsExactly(1, 2, 3).inOrder()
    }

    @Test
    fun `a mixed list keeps its Int entries in order`() {
        assertThat(extras("k" to listOf(1, "x", 3)).intList("k")).containsExactly(1, 3).inOrder()
    }

    @Test
    fun `a list of rubbish is an empty list, not an absent one`() {
        assertThat(extras("k" to listOf("x", "y")).intList("k")).isEmpty()
    }

    @Test
    fun `a value that is not a list at all is absent`() {
        assertThat(extras("k" to 7).intList("k")).isNull()
    }

    @Test
    fun `a null inside a list is dropped`() {
        assertThat(extras("k" to listOf(1, null, 2)).intList("k")).containsExactly(1, 2).inOrder()
    }

    @Test
    fun `an array is not a list`() {
        assertThat(extras("k" to arrayOf(1, 2)).intList("k")).isNull()
    }

    /**
     * `putExtra(key, intArrayOf(...))` is what a caller writes when it does not
     * reach for `putIntegerArrayListExtra`, and it arrives as an `IntArray`.
     * Reading it back as *absent* would turn a repeating alarm into an enabled
     * one-shot and tell nobody.
     */
    @Test
    fun `an int array reads back as its entries, in order`() {
        assertThat(extras("k" to intArrayOf(2, 3, 4)).intList("k")).containsExactly(2, 3, 4).inOrder()
    }

    @Test
    fun `an empty int array is an empty list, not an absent one`() {
        assertThat(extras("k" to intArrayOf()).intList("k")).isEmpty()
    }

    /**
     * `intList` filters, so it cannot tell "an empty list" from "a list of
     * nothing but rubbish". `listSize` reports what was **sent**, which is the
     * only thing that separates "the caller asked for a one-shot" from "the
     * caller asked for a repeat we could not read" (D8).
     */
    @Test
    fun `the sent size counts entries the type filter dropped`() {
        assertThat(extras("k" to listOf("mon", "tue")).listSize("k")).isEqualTo(2)
    }

    @Test
    fun `an explicitly empty list has sent nothing`() {
        assertThat(extras("k" to emptyList<Int>()).listSize("k")).isEqualTo(0)
    }

    @Test
    fun `an int array reports its own size`() {
        assertThat(extras("k" to intArrayOf(2, 3, 4)).listSize("k")).isEqualTo(3)
    }

    @Test
    fun `a value that is not a list at all has no sent size`() {
        val read = listOf(extras("k" to 7).listSize("k"), IntentExtras.EMPTY.listSize("k"))

        assertThat(read).containsExactly(null, null).inOrder()
    }

    @Test
    fun `a huge hostile bundle answers a missing key without throwing`() {
        val hostile = IntentExtras(
            (1..10_000).associate { "key$it" to (if (it % 2 == 0) it.toString() else listOf(null)) },
        )

        assertThat(
            listOf(
                hostile.has("absent"),
                hostile.int("absent"),
                hostile.string("absent"),
                hostile.boolean("absent"),
                hostile.intList("absent"),
            ),
        ).containsExactly(false, null, null, null, null).inOrder()
    }
}
