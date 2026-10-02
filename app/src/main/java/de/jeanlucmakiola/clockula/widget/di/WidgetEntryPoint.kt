package de.jeanlucmakiola.clockula.widget.di

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.stopwatch.StopwatchRepository
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.data.worldclocks.WorldClockRepository
import de.jeanlucmakiola.clockula.data.zones.ZoneNames
import de.jeanlucmakiola.clockula.domain.time.ElapsedRealtimeClock
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider

/**
 * A `GlanceAppWidget` is not Hilt-constructed — it is instantiated by
 * `GlanceAppWidgetReceiver`/Glance's own session machinery, never through
 * `@AndroidEntryPoint` — so this is the seam the three widgets reach the app's
 * Hilt singletons through, the standard pattern for a non-Hilt-constructable
 * class (`EntryPointAccessors.fromApplication`).
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun alarmEngine(): AlarmEngine
    fun timerRepository(): TimerRepository
    fun stopwatchRepository(): StopwatchRepository
    fun worldClockRepository(): WorldClockRepository
    fun zoneNames(): ZoneNames
    fun wallClock(): WallClock
    fun elapsedRealtimeClock(): ElapsedRealtimeClock
    fun zoneProvider(): ZoneProvider
}

fun widgetEntryPoint(context: Context): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
