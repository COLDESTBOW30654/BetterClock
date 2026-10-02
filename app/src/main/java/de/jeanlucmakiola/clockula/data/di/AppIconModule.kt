package de.jeanlucmakiola.clockula.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.data.appicon.LauncherIconManager
import de.jeanlucmakiola.clockula.data.appicon.SystemLauncherIconManager
import javax.inject.Singleton

/** The launcher-icon switch behind Settings → Appearance → App icon. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppIconModule {

    @Binds
    @Singleton
    abstract fun bindLauncherIconManager(impl: SystemLauncherIconManager): LauncherIconManager
}
