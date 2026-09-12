package de.jeanlucmakiola.clockula.domain.timer

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * §5.6 — 15 cases. The presets are a user-editable set of quick-start
 * durations, sanitised on read as well as on write (D13). Out-of-range entries
 * are **dropped, never clamped**: a clamp would silently turn one preset into
 * another, possibly a duplicate.
 */
class TimerPresetsTest {

    /** §5.6 #1 */
    @Test
    fun `the built-in set is ascending and in range`() {
        val builtIn = TimerPresets.BUILT_IN

        assertThat(builtIn).isInOrder()
        assertThat(builtIn.filterNot { it in TimerPresets.MIN..TimerPresets.MAX }).isEmpty()
    }

    /** §5.6 #2 */
    @Test
    fun `a new preset lands in ascending position`() {
        val result = TimerPresets.plus(listOf(1.minutes, 10.minutes), 5.minutes)

        assertThat(result).containsExactly(1.minutes, 5.minutes, 10.minutes).inOrder()
    }

    /** §5.6 #3 */
    @Test
    fun `adding a preset that is already there changes nothing`() {
        val current = listOf(1.minutes, 5.minutes)

        assertThat(TimerPresets.plus(current, 5.minutes)).isEqualTo(current)
    }

    /** §5.6 #4 */
    @Test
    fun `a full list evicts nothing silently`() {
        val full = (1..TimerPresets.LIMIT).map { it.minutes }

        assertThat(TimerPresets.plus(full, 90.minutes)).isEqualTo(full)
    }

    /** §5.6 #5 */
    @Test
    fun `removing a preset removes exactly that one`() {
        val result = TimerPresets.minus(listOf(1.minutes, 5.minutes, 10.minutes), 5.minutes)

        assertThat(result).containsExactly(1.minutes, 10.minutes).inOrder()
    }

    /** §5.6 #6 */
    @Test
    fun `removing a preset that is not there changes nothing`() {
        val current = listOf(1.minutes, 5.minutes)

        assertThat(TimerPresets.minus(current, 7.minutes)).isEqualTo(current)
    }

    /** §5.6 #7 */
    @Test
    fun `a duration below the minimum is dropped`() {
        assertThat(TimerPresets.sanitise(listOf(100.milliseconds, 1.minutes)))
            .containsExactly(1.minutes)
    }

    /** §5.6 #8 */
    @Test
    fun `a duration above the maximum is dropped rather than clamped`() {
        assertThat(TimerPresets.sanitise(listOf(48.hours, 1.minutes))).containsExactly(1.minutes)
    }

    /** §5.6 #9 */
    @Test
    fun `a duplicate appears once`() {
        assertThat(TimerPresets.sanitise(listOf(5.minutes, 5.minutes))).containsExactly(5.minutes)
    }

    /** §5.6 #10 */
    @Test
    fun `the result is sorted ascending`() {
        assertThat(TimerPresets.sanitise(listOf(10.minutes, 1.minutes, 5.minutes)))
            .containsExactly(1.minutes, 5.minutes, 10.minutes)
            .inOrder()
    }

    /** §5.6 #11 */
    @Test
    fun `the result is capped at the limit`() {
        val tooMany = (1..(TimerPresets.LIMIT + 5)).map { it.minutes }

        assertThat(TimerPresets.sanitise(tooMany)).hasSize(TimerPresets.LIMIT)
    }

    /** §5.6 #12 */
    @Test
    fun `a sanitised list round-trips through the stored string`() {
        val sanitised = TimerPresets.sanitise(listOf(1.minutes, 5.minutes, 1.hours))

        assertThat(TimerPresets.decode(TimerPresets.encode(sanitised))).isEqualTo(sanitised)
    }

    /** §5.6 #13 */
    @Test
    fun `nonsense decodes to nothing and throws nothing`() {
        assertThat(TimerPresets.decode("nonsense")).isEmpty()
    }

    /** §5.6 #14 */
    @Test
    fun `an empty string decodes to an empty list`() {
        assertThat(TimerPresets.decode("")).isEmpty()
    }

    /** §5.6 #15 */
    @Test
    fun `the valid entries of a partly-corrupt string survive`() {
        val decoded: List<Duration> = TimerPresets.decode("60000,oops,120000")

        assertThat(decoded).containsExactly(1.minutes, 2.minutes).inOrder()
    }
}
