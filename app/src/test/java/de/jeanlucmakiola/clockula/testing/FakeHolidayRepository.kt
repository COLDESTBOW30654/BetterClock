package de.jeanlucmakiola.clockula.testing

import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.domain.holiday.DeviceCalendarInfo
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncError
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncResult
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncSummary
import de.jeanlucmakiola.clockula.domain.holiday.SnapshotHolidayDayResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class FakeHolidayRepository(
    initialRecords: List<HolidayRecord> = emptyList(),
    private val builtInYearsSet: Set<Int> = emptySet(),
) : HolidayRepository {
    private val records = MutableStateFlow(initialRecords)

    override fun observeResolver(): Flow<HolidayDayResolver> =
        records.map { SnapshotHolidayDayResolver(it, builtInYearsSet) }

    override fun observeRecords(source: HolidaySource?): Flow<List<HolidayRecord>> =
        records.map { list -> if (source == null) list else list.filter { it.source == source } }

    override fun observeSummaries(): Flow<List<HolidaySyncSummary>> =
        records.map { list ->
            list.groupBy { it.source }.map { (src, rows) ->
                HolidaySyncSummary(src, null, rows.size)
            }
        }

    override suspend fun currentResolver(): HolidayDayResolver =
        SnapshotHolidayDayResolver(records.value, builtInYearsSet)

    override suspend fun manualOverridesSnapshot(): List<HolidayRecord> =
        records.value.filter { it.source == HolidaySource.MANUAL }

    override suspend fun replaceManualOverrides(records: List<HolidayRecord>) {
        val others = this.records.value.filterNot { it.source == HolidaySource.MANUAL }
        this.records.value = others + records
    }

    override suspend fun setManualOverride(date: LocalDate, kind: HolidayKind, name: String) {
        val filtered = records.value.filterNot { it.source == HolidaySource.MANUAL && it.date == date }
        records.value = filtered + HolidayRecord(date, kind, name, HolidaySource.MANUAL)
    }

    override suspend fun clearManualOverride(date: LocalDate) {
        records.value = records.value.filterNot { it.source == HolidaySource.MANUAL && it.date == date }
    }

    override suspend fun syncOnline(years: Set<Int>): HolidaySyncResult =
        HolidaySyncResult.Failure(HolidaySyncError.NETWORK_ERROR)

    override suspend fun syncSystemCalendars(years: Set<Int>): HolidaySyncResult =
        HolidaySyncResult.Failure(HolidaySyncError.PERMISSION_DENIED)

    override suspend fun listDeviceCalendars(): List<DeviceCalendarInfo> = emptyList()

    override fun hasCalendarPermission(): Boolean = false

    override fun builtInYears(): Set<Int> = builtInYearsSet
}

