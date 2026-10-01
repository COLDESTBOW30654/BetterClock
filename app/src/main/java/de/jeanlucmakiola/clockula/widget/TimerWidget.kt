package de.jeanlucmakiola.clockula.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import de.jeanlucmakiola.clockula.domain.widget.TimerWidgetPresenter
import de.jeanlucmakiola.clockula.ui.widget.TimerWidgetContent
import de.jeanlucmakiola.clockula.widget.di.widgetEntryPoint
import kotlinx.coroutines.flow.first

/** The running-timer widget. No `updatePeriodMillis`, and no per-second tick of its own — a running row's countdown is the platform chronometer. [WidgetSync] refreshes it on every timer write. */
class TimerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = widgetEntryPoint(context)
        val timers = entryPoint.timerRepository().timers().first()
        val model = TimerWidgetPresenter.present(
            timers = timers,
            elapsedRealtime = entryPoint.elapsedRealtimeClock().elapsedRealtime(),
            wallClock = entryPoint.wallClock().now(),
        )
        provideContent { TimerWidgetContent(model) }
    }
}

class TimerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimerWidget()
}
