package de.jeanlucmakiola.clockula.domain.calendar

import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * 二十四节气（按太阳黄经自春分 0° 起算或按立春 315° 排序）。
 */
enum class SolarTerm(val longitudeDeg: Int) {
    MINOR_COLD(285),     // 小寒
    MAJOR_COLD(300),     // 大寒
    START_OF_SPRING(315),// 立春
    RAIN_WATER(330),     // 雨水
    AWAKENING_INSECTS(345), // 惊蛰
    SPRING_EQUINOX(0),   // 春分
    PURE_BRIGHTNESS(15), // 清明
    GRAIN_RAIN(30),      // 谷雨
    START_OF_SUMMER(45), // 立夏
    GRAIN_BUDS(60),      // 小满
    GRAIN_IN_EAR(75),    // 芒种
    SUMMER_SOLSTICE(90), // 夏至
    MINOR_HEAT(105),     // 小暑
    MAJOR_HEAT(120),     // 大暑
    START_OF_AUTUMN(135),// 立秋
    END_OF_HEAT(150),    // 处暑
    WHITE_DEW(165),      // 白露
    AUTUMN_EQUINOX(180), // 秋分
    COLD_DEW(195),       // 寒露
    FROST_DESCENT(210),  // 霜降
    START_OF_WINTER(225),// 立冬
    MINOR_SNOW(240),     // 小雪
    MAJOR_SNOW(255),     // 大雪
    WINTER_SOLSTICE(270),// 冬至
    ;

    val isMajorTerm: Boolean get() = longitudeDeg % 30 == 0
}

data class LunarDate(
    val year: Int,
    val month: Int,
    val day: Int,
    val isLeapMonth: Boolean,
    val daysInMonth: Int,
) {
    val isLastDayOfMonth: Boolean get() = day == daysInMonth
}

/**
 * 纯 JVM 离线农历与二十四节气计算器（依据 GB/T 33661-2017 农历编算规则与
 * Jean Meeus《Astronomical Algorithms》日月位置公式，统一按东八区 UTC+8 取日）。
 *
 * 支持 1900..2100 年公历日期，越界安全返回 null，不依赖 android.icu 或第三方库。
 */
object ChineseLunarCalendar {
    const val MIN_YEAR: Int = 1900
    const val MAX_YEAR: Int = 2100

    private const val BEIJING_OFFSET_DAYS = 8.0 / 24.0
    private const val J2000 = 2451545.0
    private const val SYNODIC_MONTH = 29.530588861

    private data class YearLayout(
        val months: List<MonthSpan>,
    )

    private data class MonthSpan(
        val startEpochDay: Long,
        val endExclusiveEpochDay: Long,
        val lunarYear: Int,
        val month: Int,
        val isLeap: Boolean,
    ) {
        val daysInMonth: Int get() = (endExclusiveEpochDay - startEpochDay).toInt()
    }

    private val yearLayoutCache = HashMap<Int, YearLayout>()
    private val solarTermCache = HashMap<Int, Map<Long, SolarTerm>>()

    @Synchronized
    fun toLunar(date: LocalDate): LunarDate? {
        if (date.year !in MIN_YEAR..MAX_YEAR) return null
        val epochDay = date.toEpochDay()
        // 某个公历年跨两个农历年，按前一农历年与当前农历年查找包含该日的农历月。
        val candidates = listOf(date.year - 1, date.year)
        for (lunarYear in candidates) {
            val layout = layoutFor(lunarYear)
            val span = layout.months.firstOrNull { epochDay >= it.startEpochDay && epochDay < it.endExclusiveEpochDay }
            if (span != null) {
                return LunarDate(
                    year = span.lunarYear,
                    month = span.month,
                    day = (epochDay - span.startEpochDay + 1L).toInt(),
                    isLeapMonth = span.isLeap,
                    daysInMonth = span.daysInMonth,
                )
            }
        }
        // 极少数公历年初尚未进入前一年的正月初一时不会命中，再查前两年（实际上 year - 1 已覆盖正月到腊月）。
        return null
    }

    @Synchronized
    fun solarTermOn(date: LocalDate): SolarTerm? {
        if (date.year !in MIN_YEAR..MAX_YEAR) return null
        val map = solarTermCache.getOrPut(date.year) { buildSolarTermsForYear(date.year) }
        return map[date.toEpochDay()]
    }

    private fun layoutFor(gregorianAnchorYear: Int): YearLayout =
        yearLayoutCache.getOrPut(gregorianAnchorYear) { buildLunarMonthsStartingNear(gregorianAnchorYear) }

    /**
     * 构造从「anchorYear - 1 年冬至所在月（十一月）」到「anchorYear + 1 年冬至所在月」之间的全部农历月，
     * 返回属于农历年 `anchorYear`（正月..腊月）以及 `anchorYear - 1` 的十一月、十二月区间。
     * 按 GB/T 33661-2017：
     * - 包含冬至（270°）的朔望月为十一月；
     * - 若两个连续十一月之间有 13 个朔望月，则第一个不含中气（太阳黄经 30° 整数倍）的月为闰月。
     */
    private fun buildLunarMonthsStartingNear(anchorYear: Int): YearLayout {
        val prevWsDay = solarTermEpochDay(anchorYear - 1, 270.0)
        val currWsDay = solarTermEpochDay(anchorYear, 270.0)
        val nextWsDay = solarTermEpochDay(anchorYear + 1, 270.0)

        val firstBlock = assignCycleMonths(
            wsMonthStartPrev = prevWsDay,
            wsMonthStartNext = currWsDay,
            baseYear = anchorYear - 1,
        )
        val secondBlock = assignCycleMonths(
            wsMonthStartPrev = currWsDay,
            wsMonthStartNext = nextWsDay,
            baseYear = anchorYear,
        )
        // 只保留农历年为 anchorYear 的全部月份（正月..腊月，含闰月），确保每个农历年只归属一次。
        val months = (firstBlock + secondBlock).filter { it.lunarYear == anchorYear }
        return YearLayout(months)
    }

    private fun assignCycleMonths(
        wsMonthStartPrev: Long,
        wsMonthStartNext: Long,
        baseYear: Int,
    ): List<MonthSpan> {
        val starts = collectMonthStarts(wsMonthStartPrev, wsMonthStartNext)
        // starts[0] 是包含 baseYear 冬至的十一月初一，starts.last() 是包含 baseYear+1 冬至的十一月初一。
        val count = starts.size - 1
        val isLeapYear = count == 13
        var leapAssigned = false
        var monthNum = 11
        var lunarYear = baseYear

        val result = ArrayList<MonthSpan>(count)
        for (i in 0 until count) {
            val start = starts[i]
            val end = starts[i + 1]
            val leap = if (isLeapYear && i > 0 && !leapAssigned && !containsMajorSolarTerm(start, end)) {
                leapAssigned = true
                true
            } else {
                false
            }
            val currentMonth = if (leap) {
                // 闰月沿用上一月序号
                if (monthNum == 1) 12 else monthNum - 1
            } else {
                monthNum
            }
            val currentYear = if (leap && currentMonth == 12) lunarYear - 1 else lunarYear
            result.add(
                MonthSpan(
                    startEpochDay = start,
                    endExclusiveEpochDay = end,
                    lunarYear = currentYear,
                    month = currentMonth,
                    isLeap = leap,
                ),
            )
            if (!leap) {
                monthNum += 1
                if (monthNum == 13) {
                    monthNum = 1
                }
                if (monthNum == 1) {
                    lunarYear += 1
                }
            }
        }
        return result
    }

    private fun collectMonthStarts(prevWsDay: Long, nextWsDay: Long): List<Long> {
        val firstStart = newMoonOnOrBefore(prevWsDay)
        val lastStart = newMoonOnOrBefore(nextWsDay)
        val list = ArrayList<Long>(14)
        var k = estimateLunationK(firstStart) - 2
        while (true) {
            val day = newMoonBeijingEpochDay(k)
            if (day > lastStart) break
            if (day >= firstStart) list.add(day)
            k += 1
        }
        // 确保末位恰好为 nextWsDay 所在朔望月（作为开区间上界）
        if (list.isEmpty() || list.last() < lastStart) {
            list.add(lastStart)
        }
        return list
    }

    private fun containsMajorSolarTerm(startEpochDay: Long, endExclusiveEpochDay: Long): Boolean {
        val startYear = LocalDate.ofEpochDay(startEpochDay).year
        val endYear = LocalDate.ofEpochDay(endExclusiveEpochDay - 1).year
        for (year in startYear..endYear) {
            val terms = solarTermCache.getOrPut(year) { buildSolarTermsForYear(year) }
            for ((day, term) in terms) {
                if (day in startEpochDay until endExclusiveEpochDay && term.isMajorTerm) {
                    return true
                }
            }
        }
        return false
    }

    private fun buildSolarTermsForYear(year: Int): Map<Long, SolarTerm> {
        val map = HashMap<Long, SolarTerm>(24)
        for (term in SolarTerm.entries) {
            val day = solarTermEpochDay(year, term.longitudeDeg.toDouble())
            if (LocalDate.ofEpochDay(day).year == year) {
                map[day] = term
            }
        }
        return map
    }

    // ---------------- 天文算法（Meeus） ----------------

    private fun estimateLunationK(epochDay: Long): Int {
        val jd = epochDay + 2440587.5
        return floor((jd - 2451550.09766) / SYNODIC_MONTH).toInt()
    }

    private fun newMoonOnOrBefore(targetEpochDay: Long): Long {
        var k = estimateLunationK(targetEpochDay) + 2
        while (true) {
            val day = newMoonBeijingEpochDay(k)
            if (day <= targetEpochDay) return day
            k -= 1
        }
    }

    private fun newMoonBeijingEpochDay(k: Int): Long {
        val jde = trueNewMoonJde(k.toDouble())
        val utJd = jde - deltaTDays(jde)
        return jdToBeijingEpochDay(utJd)
    }

    /**
     * Meeus Chapter 49: 新月真朔时刻（JDE，TT 力学时）。
     */
    private fun trueNewMoonJde(k: Double): Double {
        val t = k / 1236.85
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t

        var jde = 2451550.09766 +
            SYNODIC_MONTH * k +
            0.00015437 * t2 -
            0.000000150 * t3 +
            0.00000000073 * t4

        val e = 1.0 - 0.002516 * t - 0.0000074 * t2
        val e2 = e * e

        val m = toRad(2.5534 + 29.10535670 * k - 0.0000014 * t2 - 0.00000011 * t3)
        val mp = toRad(201.5643 + 385.81693528 * k + 0.0107582 * t2 + 0.00001238 * t3 - 0.000000058 * t4)
        val f = toRad(160.7108 + 390.67050284 * k - 0.0016118 * t2 - 0.00000227 * t3 + 0.000000011 * t4)
        val omega = toRad(124.7746 - 1.56375588 * k + 0.0020672 * t2 + 0.00000215 * t3)

        jde += -0.40720 * sin(mp)
        jde += 0.17241 * e * sin(m)
        jde += 0.01608 * sin(2 * mp)
        jde += 0.01039 * sin(2 * f)
        jde += 0.00739 * e * sin(mp - m)
        jde += -0.00514 * e * sin(mp + m)
        jde += 0.00208 * e2 * sin(2 * m)
        jde += -0.00111 * sin(mp - 2 * f)
        jde += -0.00057 * sin(mp + 2 * f)
        jde += 0.00056 * e * sin(2 * mp + m)
        jde += -0.00042 * sin(3 * mp)
        jde += 0.00042 * e * sin(m + 2 * f)
        jde += 0.00038 * e * sin(m - 2 * f)
        jde += -0.00024 * e * sin(2 * mp - m)
        jde += -0.00017 * sin(omega)
        jde += -0.00007 * sin(mp + 2 * m)
        jde += 0.00004 * sin(2 * mp - 2 * f)
        jde += 0.00004 * sin(3 * m)
        jde += 0.00003 * sin(mp + m - 2 * f)
        jde += 0.00003 * sin(2 * mp + 2 * f)
        jde += -0.00003 * sin(mp + m + 2 * f)
        jde += 0.00003 * sin(mp - m + 2 * f)
        jde += -0.00002 * sin(mp - m - 2 * f)
        jde += -0.00002 * sin(3 * mp + m)
        jde += 0.00002 * sin(4 * mp)

        val a1 = toRad(299.77 + 0.107408 * k - 0.009173 * t2)
        val a2 = toRad(251.88 + 0.016321 * k)
        val a3 = toRad(251.83 + 26.651886 * k)
        val a4 = toRad(349.42 + 36.412478 * k)
        val a5 = toRad(84.66 + 18.206239 * k)
        val a6 = toRad(141.74 + 53.303771 * k)
        val a7 = toRad(207.14 + 2.453732 * k)
        val a8 = toRad(154.84 + 7.306860 * k)
        val a9 = toRad(34.52 + 27.261239 * k)
        val a10 = toRad(207.19 + 0.121824 * k)
        val a11 = toRad(291.34 + 1.844379 * k)
        val a12 = toRad(161.72 + 24.198154 * k)
        val a13 = toRad(239.56 + 25.513099 * k)
        val a14 = toRad(331.55 + 3.592518 * k)

        jde += 0.000325 * sin(a1)
        jde += 0.000165 * sin(a2)
        jde += 0.000164 * sin(a3)
        jde += 0.000126 * sin(a4)
        jde += 0.000110 * sin(a5)
        jde += 0.000062 * sin(a6)
        jde += 0.000060 * sin(a7)
        jde += 0.000056 * sin(a8)
        jde += 0.000047 * sin(a9)
        jde += 0.000042 * sin(a10)
        jde += 0.000040 * sin(a11)
        jde += 0.000037 * sin(a12)
        jde += 0.000035 * sin(a13)
        jde += 0.000023 * sin(a14)
        return jde
    }

    /**
     * 计算指定公历年、太阳视黄经 `targetDeg`（0..345）的节气东八区日期（epochDay）。
     */
    private fun solarTermEpochDay(year: Int, targetDeg: Double): Long {
        // 小寒(285°)/大寒(300°)/立春(315°)/雨水(330°)/惊蛰(345°) 在春季前，以春分为 0° 计算偏移。
        val daysFromSpringEquinox = normalizeSignedDeg(targetDeg) * 365.2422 / 360.0
        val springEquinoxEstJd = LocalDate.of(year, 3, 20).toEpochDay() + 2440587.5 + 0.5
        var jde = springEquinoxEstJd + daysFromSpringEquinox
        repeat(8) {
            val lon = apparentSolarLongitude(jde)
            var diff = targetDeg - lon
            while (diff > 180.0) diff -= 360.0
            while (diff < -180.0) diff += 360.0
            jde += diff * 365.2422 / 360.0
            if (abs(diff) < 1e-6) return@repeat
        }
        val utJd = jde - deltaTDays(jde)
        return jdToBeijingEpochDay(utJd)
    }

    private fun normalizeSignedDeg(deg: Double): Double {
        var d = deg % 360.0
        if (d > 270.0) d -= 360.0
        return d
    }

    /**
     * Meeus Chapter 25: 太阳视黄经（度，0..360）。
     */
    private fun apparentSolarLongitude(jde: Double): Double {
        val t = (jde - J2000) / 36525.0
        val t2 = t * t
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t2
        val m = 357.52911 + 35999.05029 * t - 0.0001537 * t2
        val mRad = toRad(m)
        val c = (1.914602 - 0.004817 * t - 0.000014 * t2) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2 * mRad) +
            0.000289 * sin(3 * mRad)
        val trueLon = l0 + c
        val omega = toRad(125.04 - 1934.136 * t)
        val apparent = trueLon - 0.00569 - 0.00478 * sin(omega)
        var result = apparent % 360.0
        if (result < 0.0) result += 360.0
        return result
    }

    /**
     * NASA Espenak & Meeus 简化 ΔT（秒转天），足够保障 1900..2100 朔日与节气北京日界准确。
     */
    private fun deltaTDays(jde: Double): Double {
        val year = 2000.0 + (jde - J2000) / 365.25
        val seconds = when {
            year < 1920.0 -> {
                val t = year - 1900.0
                -2.79 + 1.494119 * t - 0.0598939 * t * t + 0.0061966 * t * t * t - 0.000197 * t * t * t * t
            }
            year < 1941.0 -> {
                val t = year - 1920.0
                21.20 + 0.84493 * t - 0.076100 * t * t + 0.0020936 * t * t * t
            }
            year < 1961.0 -> {
                val t = year - 1950.0
                29.07 + 0.407 * t - t * t / 233.0 + t * t * t / 2547.0
            }
            year < 1986.0 -> {
                val t = year - 1975.0
                45.45 + 1.067 * t - t * t / 260.0 - t * t * t / 718.0
            }
            year < 2005.0 -> {
                val t = year - 2000.0
                63.86 + 0.3345 * t - 0.060374 * t * t + 0.0017275 * t * t * t + 0.000651814 * t * t * t * t +
                    0.00002373599 * t * t * t * t * t
            }
            year < 2050.0 -> {
                val t = year - 2000.0
                62.92 + 0.32217 * t + 0.005589 * t * t
            }
            else -> {
                val t = (year - 1820.0) / 100.0
                -20.0 + 32.0 * t * t - 0.5628 * (2150.0 - year)
            }
        }
        return seconds / 86400.0
    }

    /** UT 儒略日转东八区日期（epochDay）。JD 2440587.5 = 1970-01-01 00:00:00 UT。 */
    private fun jdToBeijingEpochDay(utJd: Double): Long =
        floor(utJd - 2440587.5 + BEIJING_OFFSET_DAYS).toLong()

    private fun toRad(deg: Double): Double = deg * (PI / 180.0)
}
