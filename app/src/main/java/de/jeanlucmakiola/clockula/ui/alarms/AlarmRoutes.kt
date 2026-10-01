package de.jeanlucmakiola.clockula.ui.alarms

/** The editor's route and the name its argument is declared under (M5 D3). */
internal object AlarmRoutes {
    const val ARG_ALARM_ID: String = "alarmId"
    const val ARG_PICK_TIME: String = "pickTime"
    const val EDITOR_PATTERN: String = "alarms/edit/{alarmId}?pickTime={pickTime}"

    fun editor(alarmId: Long): String = "alarms/edit/$alarmId"

    fun newEditor(alarmId: Long): String = "${editor(alarmId)}?pickTime=true"
}
