package de.jeanlucmakiola.clockula.timer.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.timer.AlarmRingStatus
import de.jeanlucmakiola.clockula.timer.AlarmStateRingStatus
import de.jeanlucmakiola.clockula.timer.TimerScheduler
import de.jeanlucmakiola.clockula.timer.TimerServiceHandle
import de.jeanlucmakiola.clockula.timer.android.AndroidTimerScheduler
import de.jeanlucmakiola.clockula.timer.android.ServiceTimerHandle
import javax.inject.Singleton

/**
 * The three seams `TimerEngine` sees. Everything platform-specific about a
 * timer is on the far side of one of these, which is what keeps the engine
 * itself JVM-testable (D1, D30).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class TimerModule {

    @Binds
    @Singleton
    abstract fun bindTimerScheduler(impl: AndroidTimerScheduler): TimerScheduler

    @Binds
    @Singleton
    abstract fun bindTimerServiceHandle(impl: ServiceTimerHandle): TimerServiceHandle

    @Binds
    @Singleton
    abstract fun bindAlarmRingStatus(impl: AlarmStateRingStatus): AlarmRingStatus
}
