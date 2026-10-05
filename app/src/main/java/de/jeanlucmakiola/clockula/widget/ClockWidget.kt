package de.jeanlucmakiola.clockula.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import de.jeanlucmakiola.clockula.ui.widget.ProvideWidgetColors
import de.jeanlucmakiola.clockula.ui.widget.ClockWidgetRoot
import de.jeanlucmakiola.clockula.ui.widget.widgetCities
import de.jeanlucmakiola.clockula.widget.di.widgetEntryPoint

/**
 * The digital clock widget. Per-instance face and settings are
 * read reactively inside [ClockWidgetRoot] (`ui/widget/ClockWidgetContent.kt`)
 * from this instance's own Glance state (`widget/ClockWidgetState.kt`),
 * written by `ClockWidgetConfigActivity`; an instance placed with
 * configuration skipped has none set, which `parseDigitalClockSettings`
 * resolves to the defaults that reproduce the pre-M11 layout.
 *
 * Reading that state via `currentState()` *inside* the composition — rather
 * than once up front here — matters: `GlanceAppWidget.update()` reuses a
 * still-live session (one lives ~45s) by recomposing in place rather than
 * re-running [provideGlance], so a `val` read here before `provideContent`
 * would keep showing whatever was true when the session started, no matter
 * how many times the config screen saves afterwards.
 */
class ClockWidget : GlanceAppWidget() {

    // The default SizeMode.Single would give every session a fixed, one-time
    // LocalSize, so `DigitalFaces.kt`'s sizing would never react to an
    // actual resize.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = widgetEntryPoint(context)
        val initialCities = widgetCities(entryPoint.worldClockRepository(), entryPoint.zoneNames())
        provideContent {
            ProvideWidgetColors { ClockWidgetRoot(entryPoint, initialCities) }
        }
    }
}

class ClockWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClockWidget()
}
