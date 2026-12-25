package de.jeanlucmakiola.clockula.ui.settings

import de.jeanlucmakiola.clockula.domain.holiday.DeviceCalendarInfo
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncError
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncSummary
import java.time.LocalDate
import java.time.ZoneId

sealed interface HolidayBannerState {
    data class Synced(val count: Int, val years: Set<Int>) : HolidayBannerState
    data class Failed(val error: HolidaySyncError) : HolidayBannerState
}

data class HolidaySettingsUiState(
    val today: LocalDate,
    val zone: ZoneId,
    val builtInYears: Set<Int>,
    val summaries: List<HolidaySyncSummary>,
    val manualOverrides: List<HolidayRecord>,
    val syncUrl: String,
    val autoSync: Boolean,
    val lastSyncMillis: Long,
    val selectedCalendarIds: Set<Long>,
    val availableCalendars: List<DeviceCalendarInfo>,
    val calendarPermissionGranted: Boolean,
    val offKeywords: String,
    val workKeywords: String,
    val syncingOnline: Boolean,
    val syncingCalendars: Boolean,
    val banner: HolidayBannerState?,
)
