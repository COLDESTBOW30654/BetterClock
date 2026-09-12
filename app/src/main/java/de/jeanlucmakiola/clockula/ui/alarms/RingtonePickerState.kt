package de.jeanlucmakiola.clockula.ui.alarms

import de.jeanlucmakiola.clockula.domain.RingtoneOption
import de.jeanlucmakiola.clockula.domain.Ringtones

sealed interface RingtoneChoice {
    data object AppDefault : RingtoneChoice
    data object Silent : RingtoneChoice
    data class Sound(val uri: String, val title: String) : RingtoneChoice
}

data class RingtonePickerUiState(
    val loading: Boolean,
    val options: List<RingtoneChoice>,
    /** The alarm's stored override: null = App default, sentinel = Silent. */
    val selectedUri: String?,
    /** The device reported no alarm sounds at all (M5 D19). */
    val deviceHasNoSounds: Boolean,
    /**
     * The app default's own resolved title, or null when nothing named it — so
     * the "App default" row can say what inheriting means even when the default
     * is a SAF-picked file the device's tone list does not contain (M5 D16).
     */
    val defaultTitle: String?,
)

internal object RingtonePicker {
    /** Pure. App default, Silent, the stored sound when absent from [deviceTones], then [deviceTones]. */
    fun optionsFor(
        deviceTones: List<RingtoneOption>,
        storedUri: String?,
        storedTitle: String?,
    ): List<RingtoneChoice> {
        val stored = Ringtones.normalise(storedUri)
        // The user's own sound sits directly under Silent when the device does
        // not list it — a SAF-picked file would otherwise be invisible, and so
        // uncheckable, in the picker that chose it (M5 D17).
        val own = stored
            ?.takeUnless { Ringtones.isSilent(it) }
            ?.takeUnless { uri -> deviceTones.any { it.uri == uri } }
            ?.let { RingtoneChoice.Sound(it, storedTitle.orEmpty()) }

        val sounds = (listOfNotNull(own) + deviceTones.map { RingtoneChoice.Sound(it.uri, it.title) })
            .distinctBy { it.uri }
        return listOf(RingtoneChoice.AppDefault, RingtoneChoice.Silent) + sounds
    }

    fun isSelected(option: RingtoneChoice, storedUri: String?): Boolean = when (option) {
        RingtoneChoice.AppDefault -> storedUri == null
        RingtoneChoice.Silent -> Ringtones.isSilent(storedUri)
        is RingtoneChoice.Sound -> option.uri == storedUri
    }
}
