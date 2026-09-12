package de.jeanlucmakiola.clockula.data.ringtones

interface RingtonePreviewer {
    /** Plays [uri] once over USAGE_ALARM, stopping anything already playing. */
    suspend fun play(uri: String)

    /** Idempotent, and safe to call off a coroutine. */
    fun stop()
}
