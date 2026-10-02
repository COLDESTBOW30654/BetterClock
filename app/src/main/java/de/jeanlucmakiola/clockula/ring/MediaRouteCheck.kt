package de.jeanlucmakiola.clockula.ring

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import de.jeanlucmakiola.clockula.domain.ring.AudioOutputKind
import de.jeanlucmakiola.clockula.domain.ring.MediaRoutePolicy

/**
 * The device half of [MediaRoutePolicy]: Do Not Disturb's media rule and where
 * the media stream is routed. No permission is involved — a Bluetooth device's
 * own class (speaker or headphones) would need `BLUETOOTH_CONNECT`, so a
 * classic Bluetooth device counts as [AudioOutputKind.UNCERTAIN].
 */
internal class MediaRouteCheck(context: Context) {

    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val notifications: NotificationManager? = context.getSystemService(NotificationManager::class.java)

    private val mediaAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    /** False whenever either half cannot be read: the fallback is a sound, not silence. */
    fun mediaAudible(): Boolean = runCatching {
        MediaRoutePolicy.mediaAudible(dndAllowsMedia(), outputs())
    }.getOrDefault(false)

    private fun dndAllowsMedia(): Boolean {
        val manager = notifications ?: return true
        return when (manager.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_ALL,
            NotificationManager.INTERRUPTION_FILTER_UNKNOWN,
            -> true
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> {
                val policy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    manager.consolidatedNotificationPolicy
                } else {
                    manager.notificationPolicy
                }
                policy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA != 0
            }
            // Alarms only, total silence: media is not something to count on.
            else -> false
        }
    }

    /**
     * The media route itself where the platform can say (API 33), otherwise
     * every connected output — an attached external device takes media over
     * the speaker on every release this app supports.
     */
    private fun outputs(): List<AudioOutputKind> {
        val manager = audioManager ?: return emptyList()
        val devices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.getAudioDevicesForAttributes(mediaAttributes).map { it.type }
        } else {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }
        }
        return devices.map(::kindOf)
    }

    // The newer TYPE_ constants are compile-time ints; on an older release a
    // device simply never reports them.
    @SuppressLint("InlinedApi")
    private fun kindOf(type: Int): AudioOutputKind = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_LINE_DIGITAL,
        AudioDeviceInfo.TYPE_DOCK,
        AudioDeviceInfo.TYPE_DOCK_ANALOG,
        -> AudioOutputKind.SPEAKER

        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_BROADCAST,
        AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        -> AudioOutputKind.PERSONAL

        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
        AudioDeviceInfo.TYPE_TELEPHONY,
        AudioDeviceInfo.TYPE_REMOTE_SUBMIX,
        AudioDeviceInfo.TYPE_FM,
        -> AudioOutputKind.NOT_MEDIA

        // A2DP, HDMI, USB devices, car buses and anything newer than this list.
        else -> AudioOutputKind.UNCERTAIN
    }
}
