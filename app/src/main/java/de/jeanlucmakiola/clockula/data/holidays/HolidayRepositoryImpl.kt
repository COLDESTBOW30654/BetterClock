package de.jeanlucmakiola.clockula.data.holidays

import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.domain.holiday.DeviceCalendarInfo
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDefaults
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncError
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncResult
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncSummary
import de.jeanlucmakiola.clockula.domain.holiday.SnapshotHolidayDayResolver
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HolidayRepositoryImpl @Inject constructor(
    private val dao: HolidayDao,
    private val assetsLoader: HolidayAssetsLoader,
    private val syncClient: HolidaySyncClient,
    private val systemCalendar: SystemCalendarHolidayReader,
    private val settings: SettingsPrefs,
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
) : HolidayRepository {

    override fun observeResolver(): Flow<HolidayDayResolver> =
        dao.observeAll().map { entities -> buildResolver(entities) }

    override fun observeRecords(source: HolidaySource?): Flow<List<HolidayRecord>> =
        dao.observeAll().map { entities ->
            val dbRecords = entities.mapNotNull(::toDomain)
            val all = if (source == null || source == HolidaySource.BUILT_IN) {
                assetsLoader.load().second + dbRecords
            } else {
                dbRecords
            }
            if (source == null) all else all.filter { it.source == source }
        }

    override fun observeSummaries(): Flow<List<HolidaySyncSummary>> =
        dao.observeAll().map { entities ->
            val (builtInYears, builtInRecords) = assetsLoader.load()
            val dbRecords = entities.mapNotNull(::toDomain)
            val list = mutableListOf<HolidaySyncSummary>()
            for (year in builtInYears.sorted()) {
                list.add(
                    HolidaySyncSummary(
                        source = HolidaySource.BUILT_IN,
                        year = year,
                        count = builtInRecords.count { it.date.year == year },
                    ),
                )
            }
            for (src in listOf(HolidaySource.ONLINE_CACHE, HolidaySource.SYSTEM_CALENDAR, HolidaySource.MANUAL)) {
                val subset = dbRecords.filter { it.source == src }
                if (subset.isNotEmpty()) {
                    list.add(HolidaySyncSummary(source = src, year = null, count = subset.size))
                }
            }
            list
        }

    override suspend fun currentResolver(): HolidayDayResolver = buildResolver(dao.all())

    override suspend fun manualOverridesSnapshot(): List<HolidayRecord> =
        dao.bySource(HolidaySource.MANUAL.name).mapNotNull(::toDomain)

    override suspend fun replaceManualOverrides(records: List<HolidayRecord>) {
        val now = wallClock.now().toEpochMilliseconds()
        val entities = records.map { rec ->
            HolidayEntryEntity(
                epochDay = rec.date.toEpochDay(),
                source = HolidaySource.MANUAL.name,
                kind = rec.kind.name,
                name = rec.name.trim(),
                calendarId = null,
                updatedAt = now,
            )
        }
        dao.replaceSource(HolidaySource.MANUAL.name, entities)
    }

    override suspend fun setManualOverride(date: LocalDate, kind: HolidayKind, name: String) {
        val now = wallClock.now().toEpochMilliseconds()
        dao.upsert(
            HolidayEntryEntity(
                epochDay = date.toEpochDay(),
                source = HolidaySource.MANUAL.name,
                kind = kind.name,
                name = name.trim(),
                calendarId = null,
                updatedAt = now,
            ),
        )
    }

    override suspend fun clearManualOverride(date: LocalDate) {
        dao.delete(date.toEpochDay(), HolidaySource.MANUAL.name)
    }

    override suspend fun syncOnline(years: Set<Int>): HolidaySyncResult {
        val template = settings.holidaySyncUrl.first()?.takeIf { it.isNotBlank() }
            ?: HolidayDefaults.DEFAULT_SYNC_URL_TEMPLATE
        val now = wallClock.now().toEpochMilliseconds()
        val succeededYears = mutableSetOf<Int>()
        var totalCount = 0
        var lastError: HolidaySyncError? = null

        for (year in years.sorted()) {
            val result = syncClient.fetchYear(template, year)
            result.onSuccess { records ->
                val entities = records.map { rec ->
                    HolidayEntryEntity(
                        epochDay = rec.date.toEpochDay(),
                        source = HolidaySource.ONLINE_CACHE.name,
                        kind = rec.kind.name,
                        name = rec.name,
                        calendarId = null,
                        updatedAt = now,
                    )
                }
                dao.replaceYear(
                    source = HolidaySource.ONLINE_CACHE.name,
                    startEpochDay = LocalDate.of(year, 1, 1).toEpochDay(),
                    endEpochDay = LocalDate.of(year, 12, 31).toEpochDay(),
                    entries = entities,
                )
                succeededYears.add(year)
                totalCount += entities.size
            }.onFailure { err ->
                lastError = (err as? HolidaySyncClient.HolidaySyncException)?.reason ?: HolidaySyncError.NETWORK_ERROR
            }
        }
        return if (succeededYears.isNotEmpty()) {
            settings.setHolidayLastSyncMillis(now)
            HolidaySyncResult.Success(updatedCount = totalCount, years = succeededYears)
        } else {
            HolidaySyncResult.Failure(lastError ?: HolidaySyncError.NETWORK_ERROR)
        }
    }

    override suspend fun syncSystemCalendars(years: Set<Int>): HolidaySyncResult {
        val calendarIds = settings.holidayCalendarIds.first()
        val offKeywords = settings.holidayOffKeywords.first().split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }
        val workKeywords = settings.holidayWorkKeywords.first().split(',', '，').map { it.trim() }.filter { it.isNotEmpty() }
        val result = systemCalendar.readSnapshot(
            calendarIds = calendarIds,
            years = years,
            offKeywords = offKeywords,
            workKeywords = workKeywords,
            zone = zones.current(),
        )
        return result.fold(
            onSuccess = { records ->
                val now = wallClock.now().toEpochMilliseconds()
                val entities = records.map { rec ->
                    HolidayEntryEntity(
                        epochDay = rec.date.toEpochDay(),
                        source = HolidaySource.SYSTEM_CALENDAR.name,
                        kind = rec.kind.name,
                        name = rec.name,
                        calendarId = rec.calendarId,
                        updatedAt = now,
                    )
                }
                dao.replaceSource(HolidaySource.SYSTEM_CALENDAR.name, entities)
                HolidaySyncResult.Success(updatedCount = entities.size, years = years)
            },
            onFailure = { err ->
                val reason = (err as? HolidaySyncClient.HolidaySyncException)?.reason ?: HolidaySyncError.NETWORK_ERROR
                HolidaySyncResult.Failure(reason)
            },
        )
    }

    override suspend fun listDeviceCalendars(): List<DeviceCalendarInfo> = systemCalendar.listCalendars()

    override fun hasCalendarPermission(): Boolean = systemCalendar.hasPermission()

    override fun builtInYears(): Set<Int> = assetsLoader.load().first

    private fun buildResolver(entities: List<HolidayEntryEntity>): HolidayDayResolver {
        val (builtInYears, builtInRecords) = assetsLoader.load()
        val dbRecords = entities.mapNotNull(::toDomain)
        return SnapshotHolidayDayResolver(
            records = builtInRecords + dbRecords,
            knownYears = builtInYears,
        )
    }

    private fun toDomain(entity: HolidayEntryEntity): HolidayRecord? {
        val source = HolidaySource.entries.firstOrNull { it.name == entity.source } ?: return null
        val kind = HolidayKind.entries.firstOrNull { it.name == entity.kind } ?: return null
        return HolidayRecord(
            date = LocalDate.ofEpochDay(entity.epochDay),
            kind = kind,
            name = entity.name,
            source = source,
            calendarId = entity.calendarId,
        )
    }
}
