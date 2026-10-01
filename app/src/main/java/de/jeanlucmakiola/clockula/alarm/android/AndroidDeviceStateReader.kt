package de.jeanlucmakiola.clockula.alarm.android

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import de.jeanlucmakiola.clockula.alarm.AlarmCapabilities
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.AlarmScheduler
import de.jeanlucmakiola.clockula.alarm.DeviceStateReader
import de.jeanlucmakiola.clockula.alarm.ring.RingNotifications
import de.jeanlucmakiola.clockula.domain.selfcheck.DeviceState
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads every fact `SelfCheck.evaluate` needs, fresh, from the live platform —
 * all of it can change while the user is not looking, so nothing here is
 * cached. [AlarmCapabilities]/[AlarmScheduler] are reused rather than
 * re-reading the same permissions a second way.
 */
@Singleton
class AndroidDeviceStateReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilities: AlarmCapabilities,
    private val scheduler: AlarmScheduler,
    private val alarmEngine: AlarmEngine,
) : DeviceStateReader {

    override suspend fun read(): DeviceState {
        val snapshot = capabilities.snapshot()
        val notifications = context.getSystemService(NotificationManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val activity = context.getSystemService(ActivityManager::class.java)
        val audio = context.getSystemService(AudioManager::class.java)

        // The list is sorted ascending with nulls last (AlarmEngine.upcoming's
        // own contract), so the first non-null entry — if any — is the
        // earliest fire Clockula itself computed.
        val expectedNextFire = alarmEngine.upcoming().first().firstOrNull()?.nextFire

        return DeviceState(
            sdkInt = Build.VERSION.SDK_INT,
            canScheduleExactAlarms = snapshot.canScheduleExactAlarms,
            notificationsEnabled = snapshot.notificationsEnabled,
            alarmChannelBlocked = notifications
                ?.getNotificationChannel(RingNotifications.RING_CHANNEL_ID)
                ?.importance == NotificationManager.IMPORTANCE_NONE,
            canUseFullScreenIntent = snapshot.canUseFullScreenIntent,
            ignoringBatteryOptimizations = power?.isIgnoringBatteryOptimizations(context.packageName) ?: true,
            backgroundRestricted = activity?.isBackgroundRestricted == true,
            interruptionFilter = notifications?.currentInterruptionFilter
                ?: NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
            alarmStreamVolume = audio?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1,
            alarmStreamMaxVolume = audio?.getStreamMaxVolume(AudioManager.STREAM_ALARM) ?: 1,
            manufacturer = Build.MANUFACTURER ?: "",
            ownPackageName = context.packageName,
            systemNextAlarm = scheduler.systemNextAlarm(),
            systemNextAlarmOwnerPackage = scheduler.systemNextAlarmOwnerPackage(),
            expectedNextFire = expectedNextFire,
        )
    }
}
