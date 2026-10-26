package de.jeanlucmakiola.clockula.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.data.time.AndroidBootIdProvider
import de.jeanlucmakiola.clockula.data.time.AndroidClockChanges
import de.jeanlucmakiola.clockula.data.time.AndroidHourFormat
import de.jeanlucmakiola.clockula.data.time.RealTicker
import de.jeanlucmakiola.clockula.data.time.SystemElapsedRealtimeClock
import de.jeanlucmakiola.clockula.data.time.SystemWallClock
import de.jeanlucmakiola.clockula.data.time.SystemZoneProvider
import de.jeanlucmakiola.clockula.domain.time.BootIdProvider
import de.jeanlucmakiola.clockula.domain.time.ClockChanges
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.HourFormat
import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider

/**
 * Both clocks are injected, never called statically, so the wall-clock /
 * elapsed-realtime distinction can be tested from both sides. The zone and the
 * boot id are injected for the same reason: a zone change and a reboot are then
 * values a test hands over rather than states of the machine it runs on.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class TimeModule {

    @Binds
    abstract fun bindWallClock(impl: SystemWallClock): WallClock

    @Binds
    abstract fun bindElapsedRealtimeClock(impl: SystemElapsedRealtimeClock): ElapsedRealtimeClock

    @Binds
    abstract fun bindZoneProvider(impl: SystemZoneProvider): ZoneProvider

    @Binds
    abstract fun bindBootIdProvider(impl: AndroidBootIdProvider): BootIdProvider

    @Binds
    abstract fun bindTicker(impl: RealTicker): Ticker

    @Binds
    abstract fun bindClockChanges(impl: AndroidClockChanges): ClockChanges

    @Binds
    abstract fun bindHourFormat(impl: AndroidHourFormat): HourFormat
}
