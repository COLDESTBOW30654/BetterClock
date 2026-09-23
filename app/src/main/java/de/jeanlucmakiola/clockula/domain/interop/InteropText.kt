package de.jeanlucmakiola.clockula.domain.interop

import de.jeanlucmakiola.clockula.domain.Ringtones

/** The two sanitisers for the strings another process chose (M9 D9, D19). */
object InteropText {
    /**
     * Trimmed, control characters removed, truncated. Never null; blank stays blank.
     *
     * Truncated rather than rejected, because a label is cosmetic: half a label
     * still names the alarm, while half an hour does not (D19). A newline in a
     * one-line row is a layout bug and a `\u0000` in a `TEXT` column is worse,
     * so everything below a space goes.
     */
    fun label(raw: String?): String = raw
        ?.filter { it >= ' ' }
        ?.trim()
        ?.take(InteropLimits.MAX_LABEL_LENGTH)
        .orEmpty()

    /**
     * "silent" ⇒ `Ringtones.SILENT_URI`. Otherwise an accepted, bounded URI, else null.
     *
     * A **drop, not a rejection**: null means "inherit the app default", which
     * is exactly the contract's own fallback, and an unusable sound must never
     * stop an alarm from being set. The URI is never *verified* here — M5 locked
     * "an unreadable sound is reported, never rewritten" (D9).
     */
    fun ringtoneUri(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text == AlarmClockContract.VALUE_RINGTONE_SILENT) return Ringtones.SILENT_URI
        if (text.isEmpty() || text.length > InteropLimits.MAX_URI_LENGTH) return null
        if (text.any { it < ' ' }) return null
        // `file://` is an exposure the platform itself refuses to hand across
        // processes; everything but our two schemes inherits instead.
        if (InteropLimits.RINGTONE_SCHEMES.none { text.startsWith(it) }) return null
        return text
    }
}
