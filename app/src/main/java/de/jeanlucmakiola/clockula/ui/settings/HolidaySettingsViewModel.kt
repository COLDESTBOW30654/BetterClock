package de.jeanlucmakiola.clockula.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.holiday.DeviceCalendarInfo
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncResult
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * 节假日与调休管理的纯 JVM 决策层：串联在线 JSON 同步、系统日历快照、手动覆盖增删，
 * 每次变更后触发 `AlarmEngine.reschedule()` 即时重算智能工作日/休息日闹钟。
 */
@HiltViewModel
class HolidaySettingsViewModel @Inject constructor(
    private val holidays: HolidayRepository,
    private val settings: SettingsPrefs,
    private val alarmEngine: AlarmEngine,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
) : ViewModel() {

    private val availableCalendars = MutableStateFlow<List<DeviceCalendarInfo>>(emptyList())
    private val syncingOnline = MutableStateFlow(false)
    private val syncingCalendars = MutableStateFlow(false)
    private val banner = MutableStateFlow<HolidayBannerState?>(null)
    private val permissionVersion = MutableStateFlow(0)

    private val _state = MutableStateFlow<HolidaySettingsUiState?>(null)
    val state: StateFlow<HolidaySettingsUiState?> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            if (holidays.hasCalendarPermission()) {
                availableCalendars.value = holidays.listDeviceCalendars()
            }
        }
        viewModelScope.launch {
            combine(
                combine(
                    holidays.observeSummaries(),
                    holidays.observeRecords(HolidaySource.MANUAL),
                    settings.holidaySyncUrl,
                    settings.holidayAutoSync,
                    settings.holidayLastSyncMillis,
                ) { summaries, manual, url, autoSync, lastSync ->
                    DataPart(summaries, manual, url.orEmpty(), autoSync, lastSync)
                },
                combine(
                    settings.holidayCalendarIds,
                    settings.holidayOffKeywords,
                    settings.holidayWorkKeywords,
                    availableCalendars,
                ) { ids, offKw, workKw, cals ->
                    CalendarPart(ids, offKw, workKw, cals)
                },
                combine(
                    syncingOnline,
                    syncingCalendars,
                    banner,
                    permissionVersion,
                ) { onSync, calSync, bn, _ ->
                    UiFlags(onSync, calSync, bn)
                },
            ) { data, cal, flags ->
                HolidaySettingsUiState(
                    today = AlarmSchedule.today(wallClock.now(), zones.current()),
                    zone = zones.current(),
                    builtInYears = holidays.builtInYears(),
                    summaries = data.summaries,
                    manualOverrides = data.manual.sortedBy { it.date },
                    syncUrl = data.url,
                    autoSync = data.autoSync,
                    lastSyncMillis = data.lastSync,
                    selectedCalendarIds = cal.ids,
                    availableCalendars = cal.cals,
                    calendarPermissionGranted = holidays.hasCalendarPermission(),
                    offKeywords = cal.offKw,
                    workKeywords = cal.workKw,
                    syncingOnline = flags.syncOnline,
                    syncingCalendars = flags.syncCalendars,
                    banner = flags.banner,
                )
            }.collect { _state.value = it }
        }
    }

    fun onDismissBanner() {
        banner.value = null
    }

    fun onSaveSyncUrl(url: String) {
        viewModelScope.launch { settings.setHolidaySyncUrl(url.trim().ifBlank { null }) }
    }

    fun onAutoSyncChanged(enabled: Boolean) {
        viewModelScope.launch { settings.setHolidayAutoSync(enabled) }
    }

    fun onSyncOnline() {
        if (syncingOnline.value) return
        syncingOnline.value = true
        banner.value = null
        viewModelScope.launch {
            val today = AlarmSchedule.today(wallClock.now(), zones.current())
            val years = setOf(today.year, today.year + 1)
            when (val res = holidays.syncOnline(years)) {
                is HolidaySyncResult.Success -> {
                    alarmEngine.reschedule()
                    banner.value = HolidayBannerState.Synced(res.updatedCount, res.years)
                }
                is HolidaySyncResult.Failure -> {
                    banner.value = HolidayBannerState.Failed(res.reason)
                }
            }
            syncingOnline.value = false
        }
    }

    fun onCalendarPermissionChanged() {
        permissionVersion.value += 1
        viewModelScope.launch {
            availableCalendars.value = if (holidays.hasCalendarPermission()) {
                holidays.listDeviceCalendars()
            } else {
                emptyList()
            }
        }
    }

    fun onToggleCalendarId(id: Long) {
        val current = _state.value?.selectedCalendarIds ?: return
        val next = if (id in current) current - id else current + id
        viewModelScope.launch { settings.setHolidayCalendarIds(next) }
    }

    fun onSaveKeywords(offKeywords: String, workKeywords: String) {
        viewModelScope.launch {
            settings.setHolidayOffKeywords(offKeywords.trim())
            settings.setHolidayWorkKeywords(workKeywords.trim())
        }
    }

    fun onSyncSystemCalendars() {
        if (syncingCalendars.value) return
        syncingCalendars.value = true
        banner.value = null
        viewModelScope.launch {
            val today = AlarmSchedule.today(wallClock.now(), zones.current())
            val years = setOf(today.year, today.year + 1)
            when (val res = holidays.syncSystemCalendars(years)) {
                is HolidaySyncResult.Success -> {
                    alarmEngine.reschedule()
                    banner.value = HolidayBannerState.Synced(res.updatedCount, res.years)
                }
                is HolidaySyncResult.Failure -> {
                    banner.value = HolidayBannerState.Failed(res.reason)
                }
            }
            syncingCalendars.value = false
        }
    }

    fun onSetManualOverride(date: LocalDate, kind: HolidayKind, name: String) {
        viewModelScope.launch {
            holidays.setManualOverride(date, kind, name)
            alarmEngine.reschedule()
        }
    }

    fun onDeleteManualOverride(date: LocalDate) {
        viewModelScope.launch {
            holidays.clearManualOverride(date)
            alarmEngine.reschedule()
        }
    }

    private data class DataPart(
        val summaries: List<de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncSummary>,
        val manual: List<de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord>,
        val url: String,
        val autoSync: Boolean,
        val lastSync: Long,
    )

    private data class CalendarPart(
        val ids: Set<Long>,
        val offKw: String,
        val workKw: String,
        val cals: List<DeviceCalendarInfo>,
    )

    private data class UiFlags(
        val syncOnline: Boolean,
        val syncCalendars: Boolean,
        val banner: HolidayBannerState?,
    )
}
