package de.jeanlucmakiola.clockula.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.data.appicon.LauncherEntryManager
import de.jeanlucmakiola.clockula.data.appicon.SystemLauncherEntryManager
import javax.inject.Singleton

/** The launcher icon and name switch behind Settings → Appearance → App icon / App name. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppIconModule {

    @Binds
    @Singleton
    abstract fun bindLauncherEntryManager(impl: SystemLauncherEntryManager): LauncherEntryManager
}
