package de.jeanlucmakiola.clockula.data.holidays

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 读取随 APK 内置的 `assets/holidays/` 目录下的 JSON 文件（离线可用、Direct Boot 安全）。
 */
@Singleton
class HolidayAssetsLoader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private var cached: Pair<Set<Int>, List<HolidayRecord>>? = null

    @Synchronized
    fun load(): Pair<Set<Int>, List<HolidayRecord>> {
        cached?.let { return it }
        val years = mutableSetOf<Int>()
        val records = mutableListOf<HolidayRecord>()
        runCatching {
            val files = context.assets.list(ASSETS_DIR).orEmpty().filter { it.endsWith(".json") }.sorted()
            for (name in files) {
                val raw = context.assets.open("$ASSETS_DIR/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
                HolidayCnParser.parse(raw, HolidaySource.BUILT_IN)?.let { (year, list) ->
                    years.add(year)
                    records.addAll(list)
                }
            }
        }
        return (years.toSet() to records.toList()).also { cached = it }
    }

    private companion object {
        const val ASSETS_DIR = "holidays"
    }
}
