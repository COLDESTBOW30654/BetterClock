package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.glance.appwidget.GlanceAppWidget
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.widget.TimerWidget

/** The timer widget's colours. */
@AndroidEntryPoint
class TimerConfigActivity : WidgetColorsConfigActivity() {
    override val titleRes: Int = R.string.widget_timer_label
    override fun widget(): GlanceAppWidget = TimerWidget()
}
