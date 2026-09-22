package de.jeanlucmakiola.clockula.stopwatch.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.stopwatch.StopwatchServiceHandle
import de.jeanlucmakiola.clockula.stopwatch.android.ServiceStopwatchHandle
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class StopwatchModule {

    @Binds
    @Singleton
    abstract fun bindStopwatchServiceHandle(impl: ServiceStopwatchHandle): StopwatchServiceHandle
}
