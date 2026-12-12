package de.jeanlucmakiola.clockula.ui.worldclock

import de.jeanlucmakiola.clockula.domain.WorldClock
import de.jeanlucmakiola.clockula.domain.isKnownZone
import de.jeanlucmakiola.clockula.domain.worldclock.DayLabel
import de.jeanlucmakiola.clockula.domain.worldclock.DayNight
import de.jeanlucmakiola.clockula.domain.worldclock.OffsetLabel
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneCatalog
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneComparisons
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneEntry
import de.jeanlucmakiola.clockula.domain.worldclock.ZoneOffsetFormat
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Instant
import kotlin.time.toJavaInstant

internal data class WorldClockRowState(
    val id: Long,
    val zoneId: String,
    /** The user's label when set, else the ICU city, else `ZoneCatalog.cityFallbackFor`. Never blank. */
    val name: String,
    /** Truncated to the minute, or the second with seconds on. Non-null **exactly** when [known]. */
    val time: LocalTime?,
    /** Non-null exactly when [known]. */
    val offset: OffsetLabel?,
    /** Non-null exactly when [known]. */
    val day: DayLabel?,
    /** ICU's long zone name; null when ICU has none. Content description only. */
    val zoneName: String?,
    /** False for a zone id the device's tzdata no longer knows. */
    val known: Boolean,
)

internal data class HomeFaceState(
    val zoneId: String,
    val city: String,
    val zoneName: String?,
    /** Truncated to the minute, or the second with seconds on. */
    val time: LocalTime,
    /** 0f night … 1f day — what the dial's shape morph carries. */
    val dayFraction: Float,
)

internal sealed interface WorldClockUiState {
    /** Before the first emission. Not "empty". */
    data object Loading : WorldClockUiState

    data class Loaded(
        val home: HomeFaceState,
        /** In the repository's order — `sort_order`, then `id`. Never re-sorted here. */
        val rows: List<WorldClockRowState>,
        val canAdd: Boolean,
        /** The user's "show seconds": the readouts' format and the face's second hand. */
        val showSeconds: Boolean,
        /**
         * The device's own zone while it is somewhere the time differs from
         * home (#24); null otherwise. Never stored, never in [rows], so it can
         * be neither reordered nor removed, and it does not count towards
         * `WorldClocks.MAX`.
         */
        val local: WorldClockRowState? = null,
        /** Home drawn as a row like the cities' rather than the analog face (#29). */
        val compactHome: Boolean = false,
    ) : WorldClockUiState
}

internal object WorldClockRows {

    /**
     * Pure; never throws. An id absent from [entries] falls back to
     * `ZoneCatalog.cityFallbackFor`, and a zone the device's tzdata no longer
     * knows keeps its row with all three readings blank rather than being
     * rewritten into something the app invented.
     *
     * The time is truncated to the unit the tab ticks in, the **minute** unless
     * [showSeconds]: a state carrying more precision than is shown would
     * differ on every wake and change nothing anybody could see.
     */
    fun from(
        clocks: List<WorldClock>,
        homeZone: ZoneId,
        now: Instant,
        entries: Map<String, ZoneEntry>,
        zoneNames: Map<String, String?>,
        showSeconds: Boolean,
    ): List<WorldClockRowState> = clocks.map { clock ->
        val known = clock.isKnownZone
        val comparison = if (known) {
            ZoneComparisons.compare(homeZone, ZoneId.of(clock.zoneId), now)
        } else {
            null
        }
        WorldClockRowState(
            id = clock.id,
            zoneId = clock.zoneId,
            name = clock.label ?: cityOf(clock.zoneId, entries),
            time = comparison?.localDateTime?.toLocalTime()?.truncatedTo(WorldClockDefaults.unitFor(showSeconds)),
            offset = comparison?.let { ZoneOffsetFormat.labelFor(it.offsetMinutes) },
            day = comparison?.let { ZoneOffsetFormat.dayLabelFor(it.dayDifference) },
            zoneName = zoneNames[clock.zoneId],
            known = known,
        )
    }

    /**
     * The automatic local clock's row for [deviceZone], read against home like
     * any other row. Its [WorldClockRowState.id] is [LOCAL_ROW_ID], which no
     * stored row can have.
     */
    fun local(
        deviceZone: ZoneId,
        homeZone: ZoneId,
        now: Instant,
        entries: Map<String, ZoneEntry>,
        zoneNames: Map<String, String?>,
        showSeconds: Boolean,
    ): WorldClockRowState = from(
        clocks = listOf(WorldClock(id = LOCAL_ROW_ID, zoneId = deviceZone.id, label = null, sortOrder = 0)),
        homeZone = homeZone,
        now = now,
        entries = entries,
        zoneNames = zoneNames,
        showSeconds = showSeconds,
    ).single()

    /** Room ids start at 1, so a row with this id is never a stored one. */
    const val LOCAL_ROW_ID: Long = -1L

    /** Pure; never throws. */
    fun home(
        homeZone: ZoneId,
        now: Instant,
        entries: Map<String, ZoneEntry>,
        zoneNames: Map<String, String?>,
        showSeconds: Boolean,
    ): HomeFaceState {
        // To the unit shown, as the rows are. Without seconds the face has no
        // second hand, so its hands and its readout move once a minute.
        val local = now.toJavaInstant().atZone(homeZone).toLocalTime().truncatedTo(WorldClockDefaults.unitFor(showSeconds))
        return HomeFaceState(
            zoneId = homeZone.id,
            city = cityOf(homeZone.id, entries),
            zoneName = zoneNames[homeZone.id],
            time = local,
            dayFraction = DayNight.fractionAt(local),
        )
    }

    private fun cityOf(zoneId: String, entries: Map<String, ZoneEntry>): String =
        entries[zoneId]?.city ?: ZoneCatalog.cityFallbackFor(zoneId)
}
