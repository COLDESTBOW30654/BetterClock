package de.jeanlucmakiola.clockula.domain.holiday

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

class HolidayDayResolverTest {

    @Test
    fun `priority order is MANUAL over ONLINE_CACHE over SYSTEM_CALENDAR over BUILT_IN`() {
        val date = LocalDate.of(2026, 10, 10) // Saturday
        val builtIn = HolidayRecord(date, HolidayKind.OFF_DAY, "Built-in off", HolidaySource.BUILT_IN)
        val sysCal = HolidayRecord(date, HolidayKind.WORK_DAY, "Calendar work", HolidaySource.SYSTEM_CALENDAR)
        val online = HolidayRecord(date, HolidayKind.OFF_DAY, "Online off", HolidaySource.ONLINE_CACHE)
        val manual = HolidayRecord(date, HolidayKind.WORK_DAY, "Manual work", HolidaySource.MANUAL)

        assertThat(SnapshotHolidayDayResolver(listOf(builtIn)).resolve(date).source).isEqualTo(HolidaySource.BUILT_IN)
        assertThat(SnapshotHolidayDayResolver(listOf(builtIn, sysCal)).resolve(date).source)
            .isEqualTo(HolidaySource.SYSTEM_CALENDAR)
        assertThat(SnapshotHolidayDayResolver(listOf(builtIn, sysCal, online)).resolve(date).source)
            .isEqualTo(HolidaySource.ONLINE_CACHE)
        assertThat(SnapshotHolidayDayResolver(listOf(builtIn, sysCal, online, manual)).resolve(date).source)
            .isEqualTo(HolidaySource.MANUAL)

        val resolved = SnapshotHolidayDayResolver(listOf(builtIn, sysCal, online, manual)).resolve(date)
        assertThat(resolved.isWorkday).isTrue()
        assertThat(resolved.isMakeupWorkday).isTrue()
        assertThat(resolved.holidayName).isEqualTo("Manual work")
    }

    @Test
    fun `uncovered year falls back to Monday-Friday workdays`() {
        val resolver = SnapshotHolidayDayResolver(records = emptyList(), knownYears = setOf(2026))
        val monday2030 = LocalDate.of(2030, 1, 7)
        val sunday2030 = LocalDate.of(2030, 1, 6)

        val mon = resolver.resolve(monday2030)
        assertThat(mon.isWorkday).isTrue()
        assertThat(mon.source).isNull()
        assertThat(mon.yearCovered).isFalse()

        val sun = resolver.resolve(sunday2030)
        assertThat(sun.isWorkday).isFalse()
        assertThat(sun.yearCovered).isFalse()
        assertThat(resolver.isYearCovered(2026)).isTrue()
    }
}

