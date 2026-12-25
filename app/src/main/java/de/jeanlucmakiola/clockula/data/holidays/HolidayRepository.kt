package de.jeanlucmakiola.clockula.data.holidays

import de.jeanlucmakiola.clockula.domain.holiday.DeviceCalendarInfo
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncResult
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncSummary
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface HolidayRepository {
    fun observeResolver(): Flow<HolidayDayResolver>
    fun observeRecords(source: HolidaySource? = null): Flow<List<HolidayRecord>>
    fun observeSummaries(): Flow<List<HolidaySyncSummary>>
    suspend fun currentResolver(): HolidayDayResolver
    suspend fun manualOverridesSnapshot(): List<HolidayRecord>
    suspend fun replaceManualOverrides(records: List<HolidayRecord>)
    suspend fun setManualOverride(date: LocalDate, kind: HolidayKind, name: String)
    suspend fun clearManualOverride(date: LocalDate)
    suspend fun syncOnline(years: Set<Int>): HolidaySyncResult
    suspend fun syncSystemCalendars(years: Set<Int>): HolidaySyncResult
    suspend fun listDeviceCalendars(): List<DeviceCalendarInfo>
    fun hasCalendarPermission(): Boolean
    fun builtInYears(): Set<Int>
}

