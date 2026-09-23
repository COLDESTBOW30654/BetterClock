package de.jeanlucmakiola.clockula.domain.interop

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.testing.alarmAt
import org.junit.jupiter.api.Test

/**
 * Which alarms a search names. Two deliberate narrowings, each because the
 * alternative is a **missed alarm**: a time search matches exactly rather than
 * "most closely", and a disabled alarm is invisible to every search but an
 * explicit deeplink (M9 D12).
 */
class AlarmMatchingTest {

    private fun matches(
        search: AlarmSearch,
        alarms: List<Alarm>,
        ringingId: Long? = null,
        nextId: Long? = null,
    ): List<Long> = AlarmMatching.matches(search, alarms, ringingId, nextId)

    private val three = listOf(
        alarmAt(id = 1L, hour = 6, label = "Morning gym"),
        alarmAt(id = 2L, hour = 7, label = "Café run"),
        alarmAt(id = 3L, hour = 8, label = "My morning gym"),
    )

    @Test
    fun `the next search prefers a ringing alarm over the next to fire`() {
        assertThat(matches(AlarmSearch.Next, three, ringingId = 3L, nextId = 1L)).containsExactly(3L)
    }

    @Test
    fun `the next search falls back to the next to fire`() {
        assertThat(matches(AlarmSearch.Next, three, ringingId = null, nextId = 1L)).containsExactly(1L)
    }

    @Test
    fun `the next search names nothing when nothing is ringing or scheduled`() {
        assertThat(matches(AlarmSearch.Next, three)).isEmpty()
    }

    @Test
    fun `the all search names every enabled alarm in list order`() {
        assertThat(matches(AlarmSearch.All, three)).containsExactly(1L, 2L, 3L).inOrder()
    }

    @Test
    fun `the all search skips a disabled alarm`() {
        val alarms = three.map { if (it.id == 2L) it.copy(enabled = false) else it }

        assertThat(matches(AlarmSearch.All, alarms)).containsExactly(1L, 3L).inOrder()
    }

    @Test
    fun `the all search over no alarms names nothing`() {
        assertThat(matches(AlarmSearch.All, emptyList())).isEmpty()
    }

    @Test
    fun `a time search names the alarm at exactly that time`() {
        val alarms = listOf(alarmAt(id = 4L, hour = 7, minute = 30))

        assertThat(matches(AlarmSearch.AtTime(450, null), alarms)).containsExactly(4L)
    }

    @Test
    fun `an ambiguous time search names both readings in list order`() {
        val alarms = listOf(
            alarmAt(id = 4L, hour = 7, minute = 30),
            alarmAt(id = 5L, hour = 19, minute = 30),
        )

        assertThat(matches(AlarmSearch.AtTime(450, 1_170), alarms)).containsExactly(4L, 5L).inOrder()
    }

    @Test
    fun `a time search is never nearest`() {
        val alarms = listOf(
            alarmAt(id = 4L, hour = 7, minute = 29),
            alarmAt(id = 5L, hour = 7, minute = 31),
        )

        assertThat(matches(AlarmSearch.AtTime(450, null), alarms)).isEmpty()
    }

    @Test
    fun `a time search ignores a disabled alarm at that time`() {
        val alarms = listOf(alarmAt(id = 4L, hour = 7, minute = 30, enabled = false))

        assertThat(matches(AlarmSearch.AtTime(450, null), alarms)).isEmpty()
    }

    @Test
    fun `a label search matches a substring, whatever the case`() {
        assertThat(matches(AlarmSearch.ByLabel("gym"), three)).containsExactly(1L, 3L).inOrder()
    }

    @Test
    fun `a label search folds diacritics away`() {
        assertThat(matches(AlarmSearch.ByLabel("cafe"), three)).containsExactly(2L)
    }

    @Test
    fun `a label search matches a phrase with a space in it`() {
        assertThat(matches(AlarmSearch.ByLabel("morning gym"), three)).containsExactly(1L, 3L).inOrder()
    }

    @Test
    fun `a label search that matches nothing names nothing`() {
        assertThat(matches(AlarmSearch.ByLabel("zzz"), three)).isEmpty()
    }

    @Test
    fun `a label search ignores disabled alarms`() {
        val alarms = three.map { it.copy(enabled = false) }

        assertThat(matches(AlarmSearch.ByLabel("gym"), alarms)).isEmpty()
    }

    @Test
    fun `an id search names a disabled alarm too`() {
        val alarms = three + alarmAt(id = 4L, hour = 9, enabled = false)

        assertThat(matches(AlarmSearch.ById(4L), alarms)).containsExactly(4L)
    }

    @Test
    fun `an id search for an alarm that is not there names nothing`() {
        assertThat(matches(AlarmSearch.ById(99L), three)).isEmpty()
    }

    @Test
    fun `an unspecified search over one enabled alarm names it`() {
        assertThat(matches(AlarmSearch.Unspecified, listOf(three.first()))).containsExactly(1L)
    }

    @Test
    fun `an unspecified search names every enabled alarm`() {
        val alarms = three + listOf(
            alarmAt(id = 4L, hour = 9, enabled = false),
            alarmAt(id = 5L, hour = 10, enabled = false),
        )

        assertThat(matches(AlarmSearch.Unspecified, alarms)).containsExactly(1L, 2L, 3L).inOrder()
    }

    @Test
    fun `an unusable search names nothing, whatever is stored`() {
        assertThat(matches(AlarmSearch.Unusable, three, ringingId = 1L, nextId = 2L)).isEmpty()
    }

    @Test
    fun `only the all search acts on more than one match without asking`() {
        val asks = listOf(
            AlarmSearch.All,
            AlarmSearch.AtTime(450, null),
            AlarmSearch.ByLabel("gym"),
            AlarmSearch.Unspecified,
            AlarmSearch.Next,
            AlarmSearch.ById(1L),
        ).map(AlarmMatching::asksWhenAmbiguous)

        assertThat(asks).containsExactly(false, true, true, true, false, false).inOrder()
    }

    @Test
    fun `every search names each alarm at most once, in the list's own order`() {
        val searches = listOf(
            AlarmSearch.ById(1L),
            AlarmSearch.Next,
            AlarmSearch.All,
            AlarmSearch.AtTime(360, 1_080),
            AlarmSearch.ByLabel("gym"),
            AlarmSearch.Unspecified,
            AlarmSearch.Unusable,
        )

        val results = searches.map { matches(it, three, ringingId = 2L, nextId = 1L) }

        val ids = three.map { it.id }
        assertThat(results.filter { it != it.distinct() }).isEmpty()
        assertThat(results.filter { result -> result != ids.filter { it in result } }).isEmpty()
    }
}
