package de.jeanlucmakiola.clockula.domain.holiday

import java.time.DayOfWeek
import java.time.LocalDate

/** 节假日条目性质：休息日（假期/手动标休）或工作日（调休补班/手动标班）。 */
enum class HolidayKind {
    OFF_DAY,
    WORK_DAY,
}

/** 节假日数据来源，枚举顺序即严格优先级（从高到低）。 */
enum class HolidaySource(val priority: Int) {
    MANUAL(4),
    ONLINE_CACHE(3),
    SYSTEM_CALENDAR(2),
    BUILT_IN(1),
}

data class HolidayRecord(
    val date: LocalDate,
    val kind: HolidayKind,
    val name: String,
    val source: HolidaySource,
    val calendarId: Long? = null,
)

data class DayStatus(
    val isWorkday: Boolean,
    val isStatutoryOffDay: Boolean,
    val isMakeupWorkday: Boolean,
    val holidayName: String?,
    /** null 表示无任何来源记录，已回退到普通周一至周五/周六日判断。 */
    val source: HolidaySource?,
    val yearCovered: Boolean,
)

interface HolidayDayResolver {
    fun resolve(date: LocalDate): DayStatus
    fun isYearCovered(year: Int): Boolean
    fun coveredYears(): Set<Int>

    companion object {
        val WEEKDAY_FALLBACK: HolidayDayResolver = object : HolidayDayResolver {
            override fun resolve(date: LocalDate): DayStatus {
                val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
                return DayStatus(
                    isWorkday = !weekend,
                    isStatutoryOffDay = false,
                    isMakeupWorkday = false,
                    holidayName = null,
                    source = null,
                    yearCovered = false,
                )
            }

            override fun isYearCovered(year: Int): Boolean = false
            override fun coveredYears(): Set<Int> = emptySet()
        }
    }
}

/**
 * 基于不可变快照实现的四级优先级解析器：
 * `MANUAL > ONLINE_CACHE > SYSTEM_CALENDAR > BUILT_IN > 周一至周五回退`。
 */
class SnapshotHolidayDayResolver(
    records: List<HolidayRecord>,
    private val knownYears: Set<Int> = emptySet(),
) : HolidayDayResolver {

    private val winningByDate: Map<LocalDate, HolidayRecord>
    private val allCoveredYears: Set<Int>

    init {
        val best = HashMap<LocalDate, HolidayRecord>()
        val years = HashSet<Int>(knownYears)
        for (record in records) {
            years.add(record.date.year)
            val existing = best[record.date]
            if (existing == null || record.source.priority > existing.source.priority) {
                best[record.date] = record
            }
        }
        winningByDate = best
        allCoveredYears = years
    }

    override fun resolve(date: LocalDate): DayStatus {
        val record = winningByDate[date]
        val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
        val covered = date.year in allCoveredYears
        if (record == null) {
            return DayStatus(
                isWorkday = !weekend,
                isStatutoryOffDay = false,
                isMakeupWorkday = false,
                holidayName = null,
                source = null,
                yearCovered = covered,
            )
        }
        return when (record.kind) {
            HolidayKind.OFF_DAY -> DayStatus(
                isWorkday = false,
                isStatutoryOffDay = true,
                isMakeupWorkday = false,
                holidayName = record.name.ifBlank { null },
                source = record.source,
                yearCovered = covered,
            )
            HolidayKind.WORK_DAY -> DayStatus(
                isWorkday = true,
                isStatutoryOffDay = false,
                isMakeupWorkday = true,
                holidayName = record.name.ifBlank { null },
                source = record.source,
                yearCovered = covered,
            )
        }
    }

    override fun isYearCovered(year: Int): Boolean = year in allCoveredYears
    override fun coveredYears(): Set<Int> = allCoveredYears
}

data class HolidaySyncSummary(
    val source: HolidaySource,
    val year: Int?,
    val count: Int,
)

data class DeviceCalendarInfo(
    val id: Long,
    val displayName: String,
    val accountName: String,
)

sealed interface HolidaySyncResult {
    data class Success(val updatedCount: Int, val years: Set<Int>) : HolidaySyncResult
    data class Failure(val reason: HolidaySyncError) : HolidaySyncResult
}

enum class HolidaySyncError {
    INVALID_URL,
    NETWORK_ERROR,
    INVALID_PAYLOAD,
    PERMISSION_DENIED,
    NO_CALENDAR_SELECTED,
    DIRECT_BOOT_LOCKED,
}

object HolidayDefaults {
    const val DEFAULT_SYNC_URL_TEMPLATE: String =
        "https://cdn.jsdelivr.net/gh/NateScarlet/holiday-cn@master/{year}.json"
    const val DEFAULT_OFF_KEYWORDS: String = "休,放假,假日,假期,春节,元旦,清明,劳动,端午,中秋,国庆"
    const val DEFAULT_WORK_KEYWORDS: String = "班,补班,调休上班"
}

