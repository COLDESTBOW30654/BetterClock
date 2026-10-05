package de.jeanlucmakiola.clockula.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import de.jeanlucmakiola.clockula.ui.widget.ProvideWidgetColors
import de.jeanlucmakiola.clockula.ui.widget.TimerWidgetRoot
import de.jeanlucmakiola.clockula.widget.di.widgetEntryPoint
import kotlinx.coroutines.flow.first

/** The running-timer widget. No `updatePeriodMillis`, and no per-second tick of its own — a running row's countdown is the platform chronometer. [WidgetSync] refreshes it on every timer write. */
class TimerWidget : GlanceAppWidget() {

    // Content is sized from the live `LocalSize` (`ui/widget/WidgetKit.kt`);
    // the default SizeMode.Single would freeze it at the placed size.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = widgetEntryPoint(context)
        val repository = entryPoint.timerRepository()
        val initial = repository.timers().first()
        provideContent { ProvideWidgetColors { TimerWidgetRoot(entryPoint, initial) } }
    }
}

class TimerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimerWidget()
}
