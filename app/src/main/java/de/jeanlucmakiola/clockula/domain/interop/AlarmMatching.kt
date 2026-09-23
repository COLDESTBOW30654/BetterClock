package de.jeanlucmakiola.clockula.domain.interop

import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.text.TextFolding

/** Which alarms a search names, and whether a multi-match has to ask (M9 D12). */
object AlarmMatching {
    /**
     * The ids [search] names, in [alarms]' own order, without duplicates.
     * [alarms] is every alarm, enabled or not; [ringingId] and [nextId] come
     * from the engine.
     */
    fun matches(
        search: AlarmSearch,
        alarms: List<Alarm>,
        ringingId: Long?,
        nextId: Long?,
    ): List<Long> = when (search) {
        // A deeplink names one alarm by id, enabled or not: the caller has said
        // exactly which one it means.
        is AlarmSearch.ById -> alarms.filter { it.id == search.alarmId }.map { it.id }
        // A ringing alarm wins: "the next alarm" to someone whose alarm is
        // sounding is the one in front of them.
        AlarmSearch.Next -> alarms.filter { it.id == (ringingId ?: nextId) }.map { it.id }
        AlarmSearch.All, AlarmSearch.Unspecified -> alarms.filter { it.enabled }.map { it.id }
        // Exactly, never "nearest": dismissing an alarm the caller did not name
        // is a missed alarm, and no distance makes that a good trade.
        is AlarmSearch.AtTime -> alarms
            .filter { it.enabled && it.time.minutesOfDay in setOfNotNull(search.minutesOfDay, search.alsoMinutesOfDay) }
            .map { it.id }
        // Substring after folding, not the zone picker's word prefix: the
        // contract says "contain the word or phrase", and "gym" must find
        // "Morning gym" (D18).
        is AlarmSearch.ByLabel -> alarms
            .filter { it.enabled && TextFolding.containsFolded(it.label, search.phrase) }
            .map { it.id }
        AlarmSearch.Unusable -> emptyList()
    }

    /** False for ALL, which means "all of them"; true where ≥2 matches must ask the user. */
    fun asksWhenAmbiguous(search: AlarmSearch): Boolean = when (search) {
        // ALL's whole meaning is "selects all alarms"; asking would make it useless.
        AlarmSearch.All -> false
        // These name at most one alarm each, so they can never be ambiguous.
        AlarmSearch.Next, is AlarmSearch.ById -> false
        else -> true
    }
}
