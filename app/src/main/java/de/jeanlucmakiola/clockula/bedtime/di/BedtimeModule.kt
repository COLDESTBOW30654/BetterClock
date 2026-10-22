package de.jeanlucmakiola.clockula.bedtime.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.bedtime.BedtimeMode
import de.jeanlucmakiola.clockula.bedtime.BedtimeNotifier
import de.jeanlucmakiola.clockula.bedtime.BedtimeScheduler
import de.jeanlucmakiola.clockula.bedtime.android.AndroidBedtimeMode
import de.jeanlucmakiola.clockula.bedtime.android.AndroidBedtimeNotifier
import de.jeanlucmakiola.clockula.bedtime.android.AndroidBedtimeScheduler
import javax.inject.Singleton

/** The three seams `BedtimeEngine` sees, which keep it JVM-testable. */
@Module
@InstallIn(SingletonComponent::class)
abstract class BedtimeModule {

    @Binds
    @Singleton
    abstract fun bindBedtimeScheduler(impl: AndroidBedtimeScheduler): BedtimeScheduler

    @Binds
    @Singleton
    abstract fun bindBedtimeMode(impl: AndroidBedtimeMode): BedtimeMode

    @Binds
    @Singleton
    abstract fun bindBedtimeNotifier(impl: AndroidBedtimeNotifier): BedtimeNotifier
}
