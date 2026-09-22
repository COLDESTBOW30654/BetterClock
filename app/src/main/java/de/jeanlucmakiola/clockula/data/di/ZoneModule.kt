package de.jeanlucmakiola.clockula.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.data.zones.IcuZoneNames
import de.jeanlucmakiola.clockula.data.zones.ZoneNames

@Module
@InstallIn(SingletonComponent::class)
abstract class ZoneModule {
    @Binds
    abstract fun bindZoneNames(impl: IcuZoneNames): ZoneNames
}
