package de.jeanlucmakiola.clockula.timer

import de.jeanlucmakiola.clockula.data.alarms.AlarmStateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one question the two engines share, answered over `alarm_states`. The
 * timer engine therefore never reaches into the alarm's ring state itself and
 * never calls `AlarmEngine` (D9).
 */
@Singleton
class AlarmStateRingStatus @Inject constructor(
    private val states: AlarmStateRepository,
) : AlarmRingStatus {
    override fun isRinging(): Flow<Boolean> = ringing

    override suspend fun currentlyRinging(): Boolean = ringing.first()

    // Built once and distinct-until-changed: the service collects this in a
    // `combine`, and a flow rebuilt per access would re-subscribe `alarm_states`
    // on every pass.
    private val ringing: Flow<Boolean> = states.states()
        .map { rows -> rows.any { it.ringingSince != null } }
        .distinctUntilChanged()
}
