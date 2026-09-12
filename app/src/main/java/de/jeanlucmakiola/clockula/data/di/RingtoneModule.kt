package de.jeanlucmakiola.clockula.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.data.ringtones.RingtoneCatalog
import de.jeanlucmakiola.clockula.data.ringtones.RingtonePreviewer
import de.jeanlucmakiola.clockula.data.ringtones.SystemRingtoneCatalog
import de.jeanlucmakiola.clockula.data.ringtones.SystemRingtonePreviewer
import javax.inject.Singleton

/**
 * The two ringtone seams. Everything platform-specific about naming, opening
 * and previewing a sound is on the far side of one of them, which is what keeps
 * the editor's ViewModel JVM-testable (M5 D26).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RingtoneModule {

    @Binds
    @Singleton
    abstract fun bindRingtoneCatalog(impl: SystemRingtoneCatalog): RingtoneCatalog

    @Binds
    @Singleton
    abstract fun bindRingtonePreviewer(impl: SystemRingtonePreviewer): RingtonePreviewer
}
