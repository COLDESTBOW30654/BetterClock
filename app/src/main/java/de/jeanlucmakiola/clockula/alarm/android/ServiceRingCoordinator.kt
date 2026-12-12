package de.jeanlucmakiola.clockula.alarm.android

import android.app.NotificationManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.alarm.RingCoordinator
import de.jeanlucmakiola.clockula.alarm.ring.AlarmRingService
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.domain.alarm.RingPresentationPolicy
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
    private val capabilities: AlarmCapabilities,
) : RingCoordinator {

    private val state = MutableStateFlow<Long?>(null)

    override val ringing: StateFlow<Long?> = state.asStateFlow()

    override fun startRinging(alarmId: Long) {
        state.value = alarmId
        // Only an exact alarm exempts the start from Android 12's background
        // limits. When the inexact fallback fired instead the start can be
        // refused, and the ring screen is then the one thing left to show.
        val started = runCatching { AlarmRingService.start(context) }.isSuccess
        if (!started) {
            context.getSystemService(NotificationManager::class.java).notify(
                RingNotifications.RING_NOTIFICATION_ID,
                RingNotifications.refused(context, RingPresentationPolicy.forCapabilities(capabilities.snapshot())),
            )
        }
    }

    override fun stopRinging(alarmId: Long) {
        if (state.value == alarmId) state.value = null
        AlarmRingService.stop(context)
        // The notification a refused start posted has no service to take it down.
        context.getSystemService(NotificationManager::class.java).cancel(RingNotifications.RING_NOTIFICATION_ID)
    }
}
