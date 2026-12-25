package de.jeanlucmakiola.clockula.data.holidays

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.UserManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.domain.holiday.DeviceCalendarInfo
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 读取系统日历节假日事件并快照为 [HolidayRecord]（不直接参与后台响铃路径）。
 * 在 Direct Boot 锁定状态或无 `READ_CALENDAR` 权限时安全退回空列表/错误。
 */
@Singleton
class SystemCalendarHolidayReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    private fun isUserUnlocked(): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    suspend fun listCalendars(): List<DeviceCalendarInfo> = withContext(Dispatchers.IO) {
        if (!hasPermission() || !isUserUnlocked()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
        )
        val result = mutableListOf<DeviceCalendarInfo>()
        runCatching {
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI,
                projection,
                "${CalendarContract.Calendars.VISIBLE} = 1",
                null,
                "${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    result.add(
                        DeviceCalendarInfo(
                            id = cursor.getLong(0),
                            displayName = cursor.getString(1).orEmpty(),
                            accountName = cursor.getString(2).orEmpty(),
                        ),
                    )
                }
            }
        }
        result
    }

    suspend fun readSnapshot(
        calendarIds: Set<Long>,
        years: Set<Int>,
        offKeywords: List<String>,
        workKeywords: List<String>,
        zone: ZoneId,
    ): Result<List<HolidayRecord>> = withContext(Dispatchers.IO) {
        if (!isUserUnlocked()) {
            return@withContext Result.failure(HolidaySyncClient.HolidaySyncException(HolidaySyncError.DIRECT_BOOT_LOCKED))
        }
        if (!hasPermission()) {
            return@withContext Result.failure(HolidaySyncClient.HolidaySyncException(HolidaySyncError.PERMISSION_DENIED))
        }
        if (calendarIds.isEmpty()) {
            return@withContext Result.failure(HolidaySyncClient.HolidaySyncException(HolidaySyncError.NO_CALENDAR_SELECTED))
        }
        val minYear = years.minOrNull() ?: return@withContext Result.success(emptyList())
        val maxYear = years.maxOrNull() ?: minYear
        val rangeStart = LocalDate.of(minYear, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val rangeEnd = LocalDate.of(maxYear, 12, 31).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, rangeStart)
        ContentUris.appendId(builder, rangeEnd)
        val idList = calendarIds.joinToString(",")
        val projection = arrayOf(
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        val byDate = LinkedHashMap<LocalDate, HolidayRecord>()
        runCatching {
            context.contentResolver.query(
                builder.build(),
                projection,
                "${CalendarContract.Instances.CALENDAR_ID} IN ($idList)",
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val calId = cursor.getLong(0)
                    val title = cursor.getString(1).orEmpty().trim()
                    val beginMs = cursor.getLong(2)
                    val endMs = cursor.getLong(3)
                    val allDay = cursor.getInt(4) != 0
                    val kind = classifyTitle(title, offKeywords, workKeywords) ?: continue
                    val targetZone = if (allDay) ZoneOffset.UTC else zone
                    val startDate = Instant.ofEpochMilli(beginMs).atZone(targetZone).toLocalDate()
                    val endExclusive = Instant.ofEpochMilli(maxOf(endMs, beginMs + 1)).atZone(targetZone).toLocalDate()
                    val lastDate = if (allDay && endExclusive.isAfter(startDate)) endExclusive.minusDays(1) else startDate
                    var d = startDate
                    var safety = 0
                    while (!d.isAfter(lastDate) && safety < 62) {
                        if (d.year in years) {
                            // 补班关键词优先级高于假期，避免「假期补班」被误判为休息日。
                            val existing = byDate[d]
                            if (existing == null || kind == HolidayKind.WORK_DAY) {
                                byDate[d] = HolidayRecord(
                                    date = d,
                                    kind = kind,
                                    name = title,
                                    source = HolidaySource.SYSTEM_CALENDAR,
                                    calendarId = calId,
                                )
                            }
                        }
                        d = d.plusDays(1)
                        safety += 1
                    }
                }
            }
        }.onFailure {
            return@withContext Result.failure(HolidaySyncClient.HolidaySyncException(HolidaySyncError.NETWORK_ERROR))
        }
        Result.success(byDate.values.toList())
    }

    private fun classifyTitle(
        title: String,
        offKeywords: List<String>,
        workKeywords: List<String>,
    ): HolidayKind? {
        if (title.isBlank()) return null
        if (workKeywords.any { kw -> kw.isNotBlank() && title.contains(kw, ignoreCase = true) }) {
            return HolidayKind.WORK_DAY
        }
        if (offKeywords.any { kw -> kw.isNotBlank() && title.contains(kw, ignoreCase = true) }) {
            return HolidayKind.OFF_DAY
        }
        return null
    }
}
