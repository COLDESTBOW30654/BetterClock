package de.jeanlucmakiola.clockula.alarm.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.alarm.AlarmNotifier
import de.jeanlucmakiola.clockula.alarm.AlarmScheduler
import de.jeanlucmakiola.clockula.alarm.DeviceStateReader
import de.jeanlucmakiola.clockula.alarm.RingCoordinator
import de.jeanlucmakiola.clockula.alarm.android.AndroidAlarmCapabilities
import de.jeanlucmakiola.clockula.alarm.android.AndroidAlarmNotifier
import de.jeanlucmakiola.clockula.alarm.android.AndroidAlarmScheduler
import de.jeanlucmakiola.clockula.alarm.android.AndroidDeviceStateReader
import de.jeanlucmakiola.clockula.alarm.android.ServiceRingCoordinator
import javax.inject.Singleton

/**
 * The four Android seams the engine sees. Everything platform-specific about an
 * alarm is on the far side of one of these, which is what keeps `AlarmEngine`
 * itself JVM-testable without a single Robolectric shadow.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AlarmModule {

    @Binds
    @Singleton
    abstract fun bindAlarmScheduler(impl: AndroidAlarmScheduler): AlarmScheduler

    @Binds
    @Singleton
    abstract fun bindAlarmCapabilities(impl: AndroidAlarmCapabilities): AlarmCapabilities

    @Binds
    @Singleton
    abstract fun bindRingCoordinator(impl: ServiceRingCoordinator): RingCoordinator

    @Binds
    @Singleton
    abstract fun bindAlarmNotifier(impl: AndroidAlarmNotifier): AlarmNotifier

    @Binds
    @Singleton
    abstract fun bindDeviceStateReader(impl: AndroidDeviceStateReader): DeviceStateReader
}
