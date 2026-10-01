package de.jeanlucmakiola.clockula.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import de.jeanlucmakiola.clockula.domain.widget.NextAlarmWidgetPresenter
import de.jeanlucmakiola.clockula.ui.widget.NextAlarmWidgetContent
import de.jeanlucmakiola.clockula.widget.di.widgetEntryPoint
import kotlinx.coroutines.flow.first

/** The next-alarm widget. No `updatePeriodMillis` — [WidgetSync] refreshes it whenever an alarm changes. */
class NextAlarmWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = widgetEntryPoint(context)
        val upcoming = entryPoint.alarmEngine().upcoming().first()
        val model = NextAlarmWidgetPresenter.present(
            upcoming = upcoming,
            now = entryPoint.wallClock().now(),
            zone = entryPoint.zoneProvider().current(),
        )
        provideContent { NextAlarmWidgetContent(model) }
    }
}

class NextAlarmWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextAlarmWidget()
}
