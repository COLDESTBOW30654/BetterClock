package de.jeanlucmakiola.clockula.alarm.android

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.RingCoordinator
import de.jeanlucmakiola.clockula.alarm.ring.AlarmRingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts and stops [AlarmRingService], and holds which alarm is ringing for the
 * ring screen to collect. The StateFlow is seeded null in a fresh process: the
 * persisted `alarm_states` row is the truth a restarted process reads, not this.
 */
@Singleton
class ServiceRingCoordinator @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : RingCoordinator {

    private val state = MutableStateFlow<Long?>(null)

    override val ringing: StateFlow<Long?> = state.asStateFlow()

    override fun startRinging(alarmId: Long) {
        state.value = alarmId
        AlarmRingService.start(context)
    }

    override fun stopRinging(alarmId: Long) {
        if (state.value == alarmId) state.value = null
        AlarmRingService.stop(context)
    }
}
