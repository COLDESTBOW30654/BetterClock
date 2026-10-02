package de.jeanlucmakiola.clockula.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import de.jeanlucmakiola.clockula.ui.widget.AnalogClockWidgetRoot

/**
 * The analog clock widget. Per-instance style is read reactively inside
 * [AnalogClockWidgetRoot] from this instance's own Glance state
 * (`widget/ClockWidgetState.kt`), written by `AnalogClockConfigActivity` —
 * see `widget/ClockWidget.kt`'s doc comment for why that read happens inside
 * the composition rather than once up front here.
 *
 * [SizeMode.Exact]: the default [SizeMode.Single] gives every session a
 * fixed, one-time `LocalSize` no matter how the widget is later resized —
 * `ui/widget/AnalogClockWidgetContent.kt` reads `LocalSize` to size the dial
 * to the widget's actual placed size, so without this a resize would never
 * change what's drawn.
 */
class AnalogClockWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            AnalogClockWidgetRoot()
        }
    }
}

class AnalogClockWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AnalogClockWidget()
}
