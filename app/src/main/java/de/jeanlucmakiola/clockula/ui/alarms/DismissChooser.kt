package de.jeanlucmakiola.clockula.ui.alarms

/** Which rows the disambiguation dialog shows, out of the list already on screen (M9 D13). */
internal object DismissChooser {
    /** The rows named by [ids], in [rows]' own order, de-duplicated. */
    fun rowsFor(rows: List<AlarmRowState>, ids: List<Long>): List<AlarmRowState> {
        // Filtered out of the list already on screen, in *its* order: the
        // dialog and the list behind it then agree, with no second source and
        // no second ticker. A duplicated candidate cannot duplicate a row.
        val wanted = ids.toSet()
        return rows.filter { it.id in wanted }
    }
}
