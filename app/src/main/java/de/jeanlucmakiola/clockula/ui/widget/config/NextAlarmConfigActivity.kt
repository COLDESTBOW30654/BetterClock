package de.jeanlucmakiola.clockula.ui.widget.config

import androidx.glance.appwidget.GlanceAppWidget
import dagger.hilt.android.AndroidEntryPoint
import de.jeanlucmakiola.clockula.R
import de.jeanlucmakiola.clockula.widget.NextAlarmWidget

/** The next-alarm widget's colours. */
@AndroidEntryPoint
class NextAlarmConfigActivity : WidgetColorsConfigActivity() {
    override val titleRes: Int = R.string.widget_next_alarm_label
    override fun widget(): GlanceAppWidget = NextAlarmWidget()
}
