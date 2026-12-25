package de.jeanlucmakiola.clockula.data.holidays

import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

@Serializable
internal data class HolidayCnPayload(
    val year: Int,
    val papers: List<String> = emptyList(),
    val days: List<HolidayCnDay> = emptyList(),
)

@Serializable
internal data class HolidayCnDay(
    val name: String,
    val date: String,
    val isOffDay: Boolean,
)

/**
 * 解析 `NateScarlet/holiday-cn` 静态 JSON（内置资产与在线同步共用）。
 */
internal object HolidayCnParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String, source: HolidaySource): Pair<Int, List<HolidayRecord>>? = runCatching {
        val payload = json.decodeFromString(HolidayCnPayload.serializer(), raw)
        if (payload.year !in 1970..2100) return null
        val records = payload.days.mapNotNull { day ->
            val date = runCatching { LocalDate.parse(day.date) }.getOrNull() ?: return@mapNotNull null
            HolidayRecord(
                date = date,
                kind = if (day.isOffDay) HolidayKind.OFF_DAY else HolidayKind.WORK_DAY,
                name = day.name.trim(),
                source = source,
            )
        }
        payload.year to records
    }.getOrNull()
}

