package de.jeanlucmakiola.clockula.data.holidays

import de.jeanlucmakiola.clockula.domain.holiday.HolidayRecord
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySource
import de.jeanlucmakiola.clockula.domain.holiday.HolidaySyncError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 基于 JDK `HttpURLConnection` 的极简静态节假日 JSON 客户端（零新增网络依赖）。
 * 仅允许 HTTPS，严格限制超时与响应体大小（512 KB），不上传任何个人数据。
 */
@Singleton
class HolidaySyncClient @Inject constructor() {

    suspend fun fetchYear(
        urlTemplate: String,
        year: Int,
    ): Result<List<HolidayRecord>> = withContext(Dispatchers.IO) {
        val resolvedUrl = urlTemplate.replace("{year}", year.toString()).trim()
        val uri = runCatching { URI(resolvedUrl) }.getOrNull()
        if (uri == null || !uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            return@withContext Result.failure(HolidaySyncException(HolidaySyncError.INVALID_URL))
        }
        val connection = runCatching { uri.toURL().openConnection() as HttpURLConnection }
            .getOrElse { return@withContext Result.failure(HolidaySyncException(HolidaySyncError.NETWORK_ERROR)) }
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.requestMethod = "GET"
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "BetterClock")
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(HolidaySyncException(HolidaySyncError.NETWORK_ERROR))
            }
            val raw = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > MAX_BYTES) {
                        return@withContext Result.failure(HolidaySyncException(HolidaySyncError.INVALID_PAYLOAD))
                    }
                    out.write(buf, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
            val parsed = HolidayCnParser.parse(raw, HolidaySource.ONLINE_CACHE)
                ?: return@withContext Result.failure(HolidaySyncException(HolidaySyncError.INVALID_PAYLOAD))
            if (parsed.first != year) {
                return@withContext Result.failure(HolidaySyncException(HolidaySyncError.INVALID_PAYLOAD))
            }
            Result.success(parsed.second)
        } catch (_: Exception) {
            Result.failure(HolidaySyncException(HolidaySyncError.NETWORK_ERROR))
        } finally {
            connection.disconnect()
        }
    }

    class HolidaySyncException(val reason: HolidaySyncError) : Exception(reason.name)

    private companion object {
        const val TIMEOUT_MILLIS = 10_000
        const val MAX_BYTES = 512 * 1024
    }
}

