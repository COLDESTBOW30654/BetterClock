package de.jeanlucmakiola.clockula.domain.holiday

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate

class DayStreakAnalyzerTest {

    @Test
    fun `standard week streak identifies first last and workday ordinals`() {
        val analyzer = DayStreakAnalyzer(HolidayDayResolver.WEEKDAY_FALLBACK)
        // 2026-10-12 Monday .. 2026-10-16 Friday, 2026-10-17 Sat .. 2026-10-18 Sun
        val mon = analyzer.analyze(LocalDate.of(2026, 10, 12))
        val wed = analyzer.analyze(LocalDate.of(2026, 10, 14))
        val fri = analyzer.analyze(LocalDate.of(2026, 10, 16))
        val sat = analyzer.analyze(LocalDate.of(2026, 10, 17))
        val sun = analyzer.analyze(LocalDate.of(2026, 10, 18))

        assertThat(mon.isFirstDayOfRun).isTrue()
        assertThat(mon.isLastDayOfRun).isFalse()
        assertThat(mon.runLength).isEqualTo(5)
        assertThat(mon.workdayIndexInWeek).isEqualTo(1)
        assertThat(mon.workdaysInWeek).isEqualTo(5)
        assertThat(mon.daysUntilNextRestDay).isEqualTo(5)

        assertThat(wed.runIndexFromStart).isEqualTo(3)
        assertThat(wed.runIndexFromEnd).isEqualTo(3)
        assertThat(wed.runWeekdaysMask).isEqualTo(0b0011111)

        assertThat(fri.isLastDayOfRun).isTrue()
        assertThat(fri.isLastWorkdayInWeek).isTrue()
        assertThat(fri.daysUntilNextRestDay).isEqualTo(1)

        assertThat(sat.isFirstDayOfRun).isTrue()
        assertThat(sat.runLength).isEqualTo(2)
        assertThat(sun.isLastDayOfRun).isTrue()
        assertThat(sun.daysUntilNextWorkday).isEqualTo(1)
    }

    @Test
    fun `national day holiday and makeup workday streak cross week and month boundaries`() {
        val entries = buildList {
            // 2026-09-27 (Sun) makeup workday -> 2026-09-27..2026-09-30 (4 days)
            add(HolidayRecord(LocalDate.of(2026, 9, 27), HolidayKind.WORK_DAY, "国庆调休", HolidaySource.BUILT_IN))
            // 2026-10-01..2026-10-07 (7 days off)
            for (d in 1..7) {
                add(HolidayRecord(LocalDate.of(2026, 10, d), HolidayKind.OFF_DAY, "国庆节", HolidaySource.BUILT_IN))
            }
            // 2026-10-08 (Thu)..2026-10-10 (Sat makeup) -> 3 days
            add(HolidayRecord(LocalDate.of(2026, 10, 10), HolidayKind.WORK_DAY, "国庆调休", HolidaySource.BUILT_IN))
        }
        val resolver = SnapshotHolidayDayResolver(entries, knownYears = setOf(2026))
        val analyzer = DayStreakAnalyzer(resolver)

        // 2026-09-26 (Sat off) -> 2026-09-27..2026-09-30 (4 workdays)
        val sep30 = analyzer.analyze(LocalDate.of(2026, 9, 30))
        assertThat(sep30.status.isWorkday).isTrue()
        assertThat(sep30.isLastDayOfRun).isTrue()
        assertThat(sep30.runLength).isEqualTo(4)
        assertThat(sep30.workdayReverseIndexInMonth).isEqualTo(1)
        assertThat(sep30.daysUntilNextStatutoryOff).isEqualTo(1)

        // Oct 1..7 holiday streak
        val oct1 = analyzer.analyze(LocalDate.of(2026, 10, 1))
        val oct7 = analyzer.analyze(LocalDate.of(2026, 10, 7))
        assertThat(oct1.isFirstDayOfRun).isTrue()
        assertThat(oct1.runLength).isEqualTo(7)
        assertThat(oct7.isLastDayOfRun).isTrue()
        assertThat(oct7.runIndexFromStart).isEqualTo(7)
        assertThat(oct7.runIndexFromEnd).isEqualTo(1)
        assertThat(oct7.daysUntilNextMakeupWork).isEqualTo(3)

        // Oct 10 (Sat makeup) is last workday of Oct 8..10 run, contains Saturday
        val oct10 = analyzer.analyze(LocalDate.of(2026, 10, 10))
        assertThat(oct10.status.isMakeupWorkday).isTrue()
        assertThat(oct10.isLastDayOfRun).isTrue()
        assertThat(oct10.runWeekdaysMask and (1 shl (DayOfWeek.SATURDAY.value - 1))).isNotEqualTo(0)
        assertThat(oct10.workdayIndexInWeek).isEqualTo(3)
        assertThat(oct10.workdaysInWeek).isEqualTo(3)
    }

    @Test
    fun `unbroken synthetic streak truncates cleanly at 60 days scan cap`() {
        val allWork = object : HolidayDayResolver {
            override fun resolve(date: LocalDate): DayStatus = DayStatus(
                isWorkday = true,
                isStatutoryOffDay = false,
                isMakeupWorkday = false,
                holidayName = null,
                source = HolidaySource.MANUAL,
                yearCovered = true,
            )

            override fun isYearCovered(year: Int): Boolean = true
            override fun coveredYears(): Set<Int> = setOf(2026)
        }
        val stats = DayStreakAnalyzer(allWork).analyze(LocalDate.of(2026, 6, 1))
        assertThat(stats.runLengthTruncated).isTrue()
        assertThat(stats.isFirstDayOfRun).isFalse()
        assertThat(stats.isLastDayOfRun).isFalse()
        assertThat(stats.runLength).isEqualTo(DayStreakAnalyzer.MAX_STREAK_SCAN_DAYS * 2 + 1)
    }
}
