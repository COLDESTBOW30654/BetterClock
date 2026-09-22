package de.jeanlucmakiola.clockula.domain.worldclock

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalTime

/**
 * §5.5 — 20 cases. Everything the face draws is angles over a `LocalTime` and a
 * day fraction over the same, so the geometry is asserted without a pixel (D22)
 * — and the morph the dial carries is information, not decoration (D5).
 */
class AnalogFaceTest {

    private val tolerance = 0.001f

    /** `[0f, 360f)` — the dial, half-open, spelled once. */
    private val fullTurn: ClosedFloatingPointRange<Float> = 0f..360f

    private infix fun Float.isOnThe(dial: ClosedFloatingPointRange<Float>): Boolean =
        this >= dial.start && this < dial.endInclusive

    private fun at(hour: Int, minute: Int = 0, second: Int = 0): LocalTime =
        LocalTime.of(hour, minute, second)

    private fun minutesOfDay(): List<LocalTime> =
        (0 until 24 * 60).map { LocalTime.of(it / 60, it % 60) }

    /** §5.5 #1 */
    @Test
    fun `twelve is the top of the dial, at both ends of the day`() {
        assertThat(AnalogFace.hourAngle(at(0))).isWithin(tolerance).of(0f)
        assertThat(AnalogFace.hourAngle(at(12))).isWithin(tolerance).of(0f)
    }

    /** §5.5 #2 */
    @Test
    fun `the quarters sit at ninety degrees apart`() {
        assertThat(AnalogFace.hourAngle(at(3))).isWithin(tolerance).of(90f)
        assertThat(AnalogFace.hourAngle(at(6))).isWithin(tolerance).of(180f)
        assertThat(AnalogFace.hourAngle(at(9))).isWithin(tolerance).of(270f)
    }

    /** §5.5 #3 */
    @Test
    fun `the hour hand creeps half a degree a minute`() {
        assertThat(AnalogFace.hourAngle(at(15, 30))).isWithin(tolerance).of(105f)
    }

    /** §5.5 #4 */
    @Test
    fun `the hour hand reaches the top only at the top of the hour`() {
        assertThat(AnalogFace.hourAngle(at(23, 59))).isWithin(tolerance).of(359.5f)
    }

    /** §5.5 #5 */
    @Test
    fun `the hour angle never leaves the dial`() {
        val offenders = minutesOfDay().filterNot { AnalogFace.hourAngle(it) isOnThe fullTurn }

        assertThat(offenders).isEmpty()
    }

    /** §5.5 #6 */
    @Test
    fun `the hour angle rises steadily through each half of the day`() {
        val halves = listOf(minutesOfDay().take(720), minutesOfDay().drop(720))

        for (half in halves) {
            val angles = half.map(AnalogFace::hourAngle)
            assertThat(angles).isInStrictOrder()
        }
    }

    /** §5.5 #7 */
    @Test
    fun `the minute hand is at the top on the hour and the bottom on the half`() {
        assertThat(AnalogFace.minuteAngle(at(0, 0, 0))).isWithin(tolerance).of(0f)
        assertThat(AnalogFace.minuteAngle(at(0, 30, 0))).isWithin(tolerance).of(180f)
    }

    /** §5.5 #8 */
    @Test
    fun `the minute hand creeps a tenth of a degree a second`() {
        assertThat(AnalogFace.minuteAngle(at(0, 30, 30))).isWithin(tolerance).of(183f)
    }

    /** §5.5 #9 */
    @Test
    fun `the minute hand reaches the top only on the minute`() {
        assertThat(AnalogFace.minuteAngle(at(0, 59, 59))).isWithin(tolerance).of(359.9f)
    }

    /** §5.5 #10 */
    @Test
    fun `the minute angle never leaves the dial`() {
        val offenders = (0 until 3_600)
            .map { LocalTime.of(0, it / 60, it % 60) }
            .filterNot { AnalogFace.minuteAngle(it) isOnThe fullTurn }

        assertThat(offenders).isEmpty()
    }

    /** §5.5 #11 */
    @Test
    fun `the second hand is three quarters round at forty-five seconds`() {
        assertThat(AnalogFace.secondAngle(at(0, 0, 45))).isWithin(tolerance).of(270f)
    }

    /** §5.5 #12 */
    @Test
    fun `the second hand steps rather than sweeps`() {
        val nearlyTheNextSecond = LocalTime.of(0, 0, 45, 999_999_999)

        assertThat(AnalogFace.secondAngle(nearlyTheNextSecond)).isWithin(tolerance).of(270f)
    }

    /** §5.5 #13 */
    @Test
    fun `the second angle is six degrees a second, all the way round`() {
        for (second in 0 until 60) {
            val angle = AnalogFace.secondAngle(at(0, 0, second))

            assertThat(angle).isWithin(tolerance).of(second * 6f)
            assertThat(angle isOnThe fullTurn).isTrue()
        }
    }

    /** §5.5 #14 */
    @Test
    fun `there are twelve hour marks, one every thirty degrees`() {
        assertThat(AnalogFace.tickAngles)
            .containsExactly(0f, 30f, 60f, 90f, 120f, 150f, 180f, 210f, 240f, 270f, 300f, 330f)
            .inOrder()
    }

    /** §5.5 #15 */
    @Test
    fun `only the four quarters are quarter ticks`() {
        val quarters = (0..11).filter(AnalogFace::isQuarterTick)

        assertThat(quarters).containsExactly(0, 3, 6, 9).inOrder()
    }

    /** §5.5 #16 */
    @Test
    fun `the middle of the night is a flat zero`() {
        assertThat(DayNight.fractionAt(at(0, 0))).isWithin(tolerance).of(0f)
        assertThat(DayNight.fractionAt(at(4, 59))).isWithin(tolerance).of(0f)
        assertThat(DayNight.fractionAt(at(23, 59))).isWithin(tolerance).of(0f)
    }

    /** §5.5 #17 */
    @Test
    fun `the two ramps cross their halfway points at six and eighteen`() {
        assertThat(DayNight.fractionAt(at(6, 0))).isWithin(tolerance).of(0.5f)
        assertThat(DayNight.fractionAt(at(7, 0))).isWithin(tolerance).of(1f)
        assertThat(DayNight.fractionAt(at(12, 0))).isWithin(tolerance).of(1f)
        assertThat(DayNight.fractionAt(at(17, 0))).isWithin(tolerance).of(1f)
        assertThat(DayNight.fractionAt(at(18, 0))).isWithin(tolerance).of(0.5f)
        assertThat(DayNight.fractionAt(at(19, 0))).isWithin(tolerance).of(0f)
    }

    /** §5.5 #18 */
    @Test
    fun `the day fraction is a fraction at every minute of the day`() {
        val offenders = minutesOfDay().filterNot { DayNight.fractionAt(it) in 0f..1f }

        assertThat(offenders).isEmpty()
    }

    /** §5.5 #19 */
    @Test
    fun `the ramps are monotonic`() {
        val dawn = (5 * 60..7 * 60).map { DayNight.fractionAt(LocalTime.of(it / 60 % 24, it % 60)) }
        val dusk = (17 * 60..19 * 60).map { DayNight.fractionAt(LocalTime.of(it / 60 % 24, it % 60)) }

        assertThat(dawn).isInOrder()
        assertThat(dusk).isInOrder(compareByDescending<Float> { it })
    }

    /** §5.5 #20 */
    @Test
    fun `it is day exactly once the fraction has reached a half`() {
        assertThat(DayNight.isDay(at(5, 59))).isFalse()
        assertThat(DayNight.isDay(at(6, 0))).isTrue()
        assertThat(DayNight.isDay(at(18, 0))).isTrue()
        assertThat(DayNight.isDay(at(18, 1))).isFalse()
    }
}
