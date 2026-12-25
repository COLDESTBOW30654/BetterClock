package de.jeanlucmakiola.clockula.domain.holiday

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 纯 JVM 工作日/休息日连续区间与周期序号分析器。
 *
 * - 连续区间与“距下次假期/补班/休息/工作”前后各最多扫描 [MAX_STREAK_SCAN_DAYS] 天（60 天），
 *   超出时标记截断，保证调度器、列表刷新与 4 年预览保持毫秒级开销。
 * - 内部按 [LocalDate] 缓存 [DayStatus] 与 [DayStreakStats]；每次快照求值周期创建一个实例即可复用。
 */
class DayStreakAnalyzer(
    private val holidays: HolidayDayResolver = HolidayDayResolver.WEEKDAY_FALLBACK,
) {
    private val statusCache = HashMap<LocalDate, DayStatus>()
    private val statsCache = HashMap<LocalDate, DayStreakStats>()

    fun statusOf(date: LocalDate): DayStatus = statusCache.getOrPut(date) { holidays.resolve(date) }

    fun analyze(date: LocalDate): DayStreakStats = statsCache.getOrPut(date) { compute(date) }

    private fun compute(date: LocalDate): DayStreakStats {
        val status = statusOf(date)
        val kindIsWorkday = status.isWorkday

        var before = 0
        var truncatedStart = false
        var cursor = date.minusDays(1)
        while (before < MAX_STREAK_SCAN_DAYS) {
            if (statusOf(cursor).isWorkday == kindIsWorkday) {
                before += 1
                cursor = cursor.minusDays(1)
            } else {
                break
            }
        }
        if (before == MAX_STREAK_SCAN_DAYS && statusOf(cursor).isWorkday == kindIsWorkday) {
            truncatedStart = true
        }

        var after = 0
        var truncatedEnd = false
        cursor = date.plusDays(1)
        while (after < MAX_STREAK_SCAN_DAYS) {
            if (statusOf(cursor).isWorkday == kindIsWorkday) {
                after += 1
                cursor = cursor.plusDays(1)
            } else {
                break
            }
        }
        if (after == MAX_STREAK_SCAN_DAYS && statusOf(cursor).isWorkday == kindIsWorkday) {
            truncatedEnd = true
        }

        val runStart = date.minusDays(before.toLong())
        val runEnd = date.plusDays(after.toLong())
        var mask = 0
        var d = runStart
        while (!d.isAfter(runEnd)) {
            mask = mask or (1 shl (d.dayOfWeek.value - 1))
            d = d.plusDays(1)
        }

        val monday = date.with(DayOfWeek.MONDAY)
        var workdayIndexInWeek = 0
        var workdaysInWeek = 0
        for (i in 0..6) {
            val day = monday.plusDays(i.toLong())
            if (statusOf(day).isWorkday) {
                workdaysInWeek += 1
                if (day == date) workdayIndexInWeek = workdaysInWeek
            }
        }
        val isLastWorkdayInWeek = kindIsWorkday && workdayIndexInWeek == workdaysInWeek && workdaysInWeek > 0

        val monthLen = date.lengthOfMonth()
        val firstOfMonth = date.withDayOfMonth(1)
        var workdaysInMonth = 0
        var workdayIndexInMonth = 0
        for (dayNum in 1..monthLen) {
            val day = firstOfMonth.withDayOfMonth(dayNum)
            if (statusOf(day).isWorkday) {
                workdaysInMonth += 1
                if (dayNum == date.dayOfMonth) workdayIndexInMonth = workdaysInMonth
            }
        }
        val workdayReverseIndexInMonth = if (kindIsWorkday && workdayIndexInMonth > 0) {
            workdaysInMonth - workdayIndexInMonth + 1
        } else {
            0
        }

        return DayStreakStats(
            date = date,
            status = status,
            isFirstDayOfRun = before == 0 && !truncatedStart,
            isLastDayOfRun = after == 0 && !truncatedEnd,
            runIndexFromStart = before + 1,
            runIndexFromEnd = after + 1,
            runLength = before + 1 + after,
            runLengthTruncated = truncatedStart || truncatedEnd,
            runWeekdaysMask = mask,
            workdayIndexInWeek = workdayIndexInWeek,
            workdaysInWeek = workdaysInWeek,
            isLastWorkdayInWeek = isLastWorkdayInWeek,
            workdayIndexInMonth = workdayIndexInMonth,
            workdaysInMonth = workdaysInMonth,
            workdayReverseIndexInMonth = workdayReverseIndexInMonth,
            daysUntilNextWorkday = daysUntil(date) { it.isWorkday },
            daysUntilNextRestDay = daysUntil(date) { !it.isWorkday },
            daysUntilNextStatutoryOff = daysUntil(date) { it.isStatutoryOffDay },
            daysUntilNextMakeupWork = daysUntil(date) { it.isMakeupWorkday },
        )
    }

    private fun daysUntil(from: LocalDate, predicate: (DayStatus) -> Boolean): Int {
        for (offset in 0..MAX_STREAK_SCAN_DAYS) {
            if (predicate(statusOf(from.plusDays(offset.toLong())))) return offset
        }
        return -1
    }

    companion object {
        /** 连续区间与前瞻查询扫描上限（前后各 60 天）。 */
        const val MAX_STREAK_SCAN_DAYS: Int = 60
    }
}

data class DayStreakStats(
    val date: LocalDate,
    val status: DayStatus,
    val isFirstDayOfRun: Boolean,
    val isLastDayOfRun: Boolean,
    val runIndexFromStart: Int,
    val runIndexFromEnd: Int,
    val runLength: Int,
    val runLengthTruncated: Boolean,
    val runWeekdaysMask: Int,
    val workdayIndexInWeek: Int,
    val workdaysInWeek: Int,
    val isLastWorkdayInWeek: Boolean,
    val workdayIndexInMonth: Int,
    val workdaysInMonth: Int,
    val workdayReverseIndexInMonth: Int,
    val daysUntilNextWorkday: Int,
    val daysUntilNextRestDay: Int,
    val daysUntilNextStatutoryOff: Int,
    val daysUntilNextMakeupWork: Int,
) {
    fun runContainsWeekday(dayOfWeek: DayOfWeek): Boolean =
        (runWeekdaysMask and (1 shl (dayOfWeek.value - 1))) != 0
}
