package de.jeanlucmakiola.clockula.alarm.android

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.domain.alarm.CapabilitySnapshot
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the platform will currently let the app do, read afresh every time: all
 * three of these can be revoked while the app is not looking. `minSdk` is 29, so
 * each newer API is guarded and degrades to the answer that was true before it
 * existed — on those releases the capability was unconditional.
 */
@Singleton
class AndroidAlarmCapabilities @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AlarmCapabilities {

    override fun snapshot(): CapabilitySnapshot = CapabilitySnapshot(
        canScheduleExactAlarms = canScheduleExactAlarms(),
        canUseFullScreenIntent = canUseFullScreenIntent(),
        notificationsEnabled = notifications().areNotificationsEnabled(),
    )

    private fun canScheduleExactAlarms(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        } else {
            true
        }

    private fun canUseFullScreenIntent(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notifications().canUseFullScreenIntent()
        } else {
            true
        }

    private fun notifications(): NotificationManager =
        context.getSystemService(NotificationManager::class.java)
}
