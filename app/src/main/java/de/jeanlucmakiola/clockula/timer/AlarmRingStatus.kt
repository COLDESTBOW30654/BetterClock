package de.jeanlucmakiola.clockula.timer

import kotlinx.coroutines.flow.Flow

/** Read-only: does an alarm currently own the audio (D9)? */
interface AlarmRingStatus {
    fun isRinging(): Flow<Boolean>

    suspend fun currentlyRinging(): Boolean
}
