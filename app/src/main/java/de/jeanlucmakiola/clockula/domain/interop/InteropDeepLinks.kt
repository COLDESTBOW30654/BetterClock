package de.jeanlucmakiola.clockula.domain.interop

/** `betterclock://alarm/{id}` and `betterclock://timer/{id}`, built and parsed (M9 D20). */
object InteropDeepLinks {
    const val SCHEME: String = "betterclock"
    const val HOST_ALARM: String = "alarm"
    const val HOST_TIMER: String = "timer"

    fun alarm(alarmId: Long): String = "$SCHEME://$HOST_ALARM/$alarmId"

    fun timer(timerId: Long): String = "$SCHEME://$HOST_TIMER/$timerId"

    /** A positive id from `betterclock://alarm/{id}`, else null. Never throws. */
    fun alarmId(uri: String?): Long? = idFrom(uri, HOST_ALARM)

    fun timerId(uri: String?): Long? = idFrom(uri, HOST_TIMER)

    /**
     * Parsed by hand and strictly: exact lowercase scheme and host, one path
     * segment of nothing but digits, no query and no fragment. Anything else
     * falls through to the search mode rather than being guessed at, and an id
     * that overflows a `Long` reads as nothing at all.
     *
     * The URI is trimmed first, because an `Intent`'s data may arrive from a
     * shell command line.
     */
    private fun idFrom(uri: String?, host: String): Long? {
        val text = uri?.trim() ?: return null
        val prefix = "$SCHEME://$host/"
        if (!text.startsWith(prefix)) return null
        val segment = text.removePrefix(prefix)
        if (segment.isEmpty() || !segment.all { it in '0'..'9' }) return null
        return segment.toLongOrNull()?.takeIf { it > 0L }
    }
}
