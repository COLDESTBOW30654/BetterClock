package de.jeanlucmakiola.clockula.data.time

import android.content.Context
import android.provider.Settings
import de.jeanlucmakiola.clockula.domain.time.BootId
import de.jeanlucmakiola.clockula.domain.time.BootIdProvider
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlin.time.Duration
import kotlin.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * `Settings.Global.BOOT_COUNT` (API 24+, no permission), with a derived-instant
 * fallback for a device that will not give it up.
 */
@Singleton
class AndroidBootIdProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val wallClock: WallClock,
    private val elapsedRealtimeClock: ElapsedRealtimeClock,
) : BootIdProvider {
    override fun current(): BootId = deriveBootId(
        bootCount = readBootCount(),
        wallClock = wallClock.now(),
        elapsedRealtime = elapsedRealtimeClock.elapsedRealtime(),
    )

    private fun readBootCount(): Int? = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
    }.getOrNull()
}

/** The pure half, so the JVM test does not need a `Context`. */
internal fun deriveBootId(
    bootCount: Int?,
    wallClock: Instant,
    elapsedRealtime: Duration,
): BootId = BootId(
    // 0 is BOOT_COUNT's documented "unset": a count nobody wrote is no count.
    bootCount = bootCount?.takeIf { it > 0 },
    approximateBootInstant = wallClock - elapsedRealtime,
)
