package de.jeanlucmakiola.clockula.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import de.jeanlucmakiola.clockula.ui.widget.ProvideWidgetColors
import de.jeanlucmakiola.clockula.ui.widget.QuickTimerWidgetRoot
import de.jeanlucmakiola.clockula.widget.di.widgetEntryPoint
import kotlinx.coroutines.flow.first

/**
 * The quick-timer widget: a one-duration timer of its own. Its configured
 * duration (written by `QuickTimerConfigActivity`) and the id of the timer it
 * last started (written by `QuickTimerReceiver`) are this instance's Glance
 * state (`widget/ClockWidgetState.kt`), read reactively inside
 * `QuickTimerWidgetRoot` along with the timers themselves — see
 * `widget/ClockWidget.kt`'s doc comment for why.
 */
class QuickTimerWidget : GlanceAppWidget() {

    // Content is sized from the live `LocalSize` (`ui/widget/WidgetKit.kt`);
    // the default SizeMode.Single would freeze it at the placed size.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = widgetEntryPoint(context)
        val initial = entryPoint.timerRepository().timers().first()
        provideContent { ProvideWidgetColors { QuickTimerWidgetRoot(entryPoint, initial) } }
    }
}

class QuickTimerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickTimerWidget()
}
