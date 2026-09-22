package de.jeanlucmakiola.clockula.domain.worldclock

import java.time.LocalTime

/**
 * The face's geometry, as plain numbers: every angle the `Canvas` draws comes
 * from here, so the dial is asserted a hundred times over without a pixel.
 */
object AnalogFace {

    private const val DEGREES_PER_HOUR = 30f
    private const val DEGREES_PER_MINUTE = 6f
    private const val TICKS = 12

    /** Degrees clockwise from twelve, in `[0, 360)`. The hour hand creeps with the minute. */
    fun hourAngle(time: LocalTime): Float =
        (time.hour % TICKS) * DEGREES_PER_HOUR + time.minute * (DEGREES_PER_HOUR / 60f)

    fun minuteAngle(time: LocalTime): Float =
        time.minute * DEGREES_PER_MINUTE + time.second * (DEGREES_PER_MINUTE / 60f)

    /** Discrete: the hand steps once a second, as a quartz movement does. */
    fun secondAngle(time: LocalTime): Float = time.second * DEGREES_PER_MINUTE

    /** Twelve hour marks: 0f, 30f … 330f. */
    val tickAngles: List<Float> = (0 until TICKS).map { it * DEGREES_PER_HOUR }

    /** True for the marks at twelve, three, six and nine — the ones drawn longer. */
    fun isQuarterTick(index: Int): Boolean = index % 3 == 0
}

/**
 * Whether it is day where the face is pointing, as a fraction — what the
 * dial's `Circle`↔`Sunny` morph carries. A stated **convention, not an
 * ephemeris**: it needs no latitude, and the app never claims it is sunrise.
 */
object DayNight {

    val DAWN_START: LocalTime = LocalTime.of(5, 0)
    val DAWN_END: LocalTime = LocalTime.of(7, 0)
    val DUSK_START: LocalTime = LocalTime.of(17, 0)
    val DUSK_END: LocalTime = LocalTime.of(19, 0)

    /** 0f deep night … 1f full day, linear across the two ramps. */
    fun fractionAt(time: LocalTime): Float {
        val now = time.toSecondOfDay()
        val dawnStart = DAWN_START.toSecondOfDay()
        val dawnEnd = DAWN_END.toSecondOfDay()
        val duskStart = DUSK_START.toSecondOfDay()
        val duskEnd = DUSK_END.toSecondOfDay()
        return when {
            now <= dawnStart -> 0f
            now < dawnEnd -> (now - dawnStart).toFloat() / (dawnEnd - dawnStart)
            now <= duskStart -> 1f
            now < duskEnd -> (duskEnd - now).toFloat() / (duskEnd - duskStart)
            else -> 0f
        }
    }

    /** `fractionAt(time) >= 0.5f`. */
    fun isDay(time: LocalTime): Boolean = fractionAt(time) >= 0.5f
}
