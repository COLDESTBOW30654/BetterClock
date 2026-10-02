package de.jeanlucmakiola.clockula.data.ringtones

import kotlinx.coroutines.flow.StateFlow

interface RingtonePreviewer {
    /** The URI sounding right now, or null — cleared by [stop] and when the tone finishes. */
    val playing: StateFlow<String?>

    /** Plays [uri] once over USAGE_ALARM, stopping anything already playing. */
    suspend fun play(uri: String)

    /** Idempotent, and safe to call off a coroutine. */
    fun stop()
}
