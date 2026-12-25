package de.jeanlucmakiola.clockula.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.DeviceStateReader
import de.jeanlucmakiola.clockula.domain.theme.DesignStyle
import de.jeanlucmakiola.clockula.domain.timer.TimerInput
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.data.appicon.LauncherEntry
import de.jeanlucmakiola.clockula.data.appicon.LauncherEntryManager
import de.jeanlucmakiola.clockula.data.appicon.LauncherIcon
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.ringtones.RingtoneCatalog
import de.jeanlucmakiola.clockula.data.ringtones.RingtonePreviewer
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.WeekStartPref
import de.jeanlucmakiola.clockula.domain.Zones
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonAction
import de.jeanlucmakiola.clockula.domain.selfcheck.CheckStatus
import de.jeanlucmakiola.clockula.domain.selfcheck.SelfCheck
import de.jeanlucmakiola.clockula.ui.common.RingtonePicker
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerUiState
import de.jeanlucmakiola.clockula.ui.worldclock.WorldClockSource
import de.jeanlucmakiola.clockula.ui.worldclock.ZonePickerMode
import de.jeanlucmakiola.clockula.ui.worldclock.ZonePickerUiState
import de.jeanlucmakiola.floret.di.IoDispatcher
import de.jeanlucmakiola.floret.prefs.ActionStyle
import de.jeanlucmakiola.floret.prefs.LayoutDensity
import de.jeanlucmakiola.floret.prefs.ThemeMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The settings hub: every write lands at once, exactly as the alarm editor's
 * does (M5 D22) — there is no Save button here either. The ringtone and home
 * time-zone pickers reuse the same machinery the alarm editor and the world
 * clock tab already built, rather than duplicating it: `RingtonePicker`/
 * `RingtonePickerUiState` (`ui/common`) and `WorldClockSource`'s HOME-mode
 * picker (`ui/worldclock`) are `internal`, so this module-internal reuse
 * costs nothing beyond the import.
 */
@HiltViewModel
class SettingsViewModel @Inject internal constructor(
    private val settings: SettingsPrefs,
    private val alarmEngine: AlarmEngine,
    private val timerEngine: TimerEngine,
    private val ringtones: RingtoneCatalog,
    private val preview: RingtonePreviewer,
    private val worldClocks: WorldClockSource,
    private val deviceState: DeviceStateReader,
    private val launcher: LauncherEntryManager,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {

    /**
     * Null until the first self-check read completes. Not live/ticking:
     * the hub re-reads it on every `ON_RESUME` ([refreshSelfCheck]), so a fix
     * made in the self-check screen or in system settings shows on return.
     */
    private val selfCheckProblemCount = MutableStateFlow<Int?>(null)

    internal val state: StateFlow<SettingsUiState> = combine(
        settings.appearance,
        settings.defaults,
        selfCheckProblemCount,
        // Grouped, since `combine` stops at five typed flows.
        combine(settings.worldClockSeconds, settings.compactHomeClock, settings.weekStart, ::Triple),
        combine(
            settings.ringOverOtherApps,
            settings.timerInput,
            settings.designStyle,
            settings.liquidGlass,
            settings.miuixDynamicColor,
        ) { ringOverOtherApps, timerInput, designStyle, liquidGlass, miuixDynamicColor ->
            DisplayPrefs(ringOverOtherApps, timerInput, designStyle, liquidGlass, miuixDynamicColor)
        },
    ) { appearance, defaults, problemCount, (worldClockSeconds, compactHomeClock, weekStart), display ->
        SettingsUiState.Loaded(
            appearance = appearance,
            defaults = defaults,
            selfCheckProblemCount = problemCount,
            worldClockSeconds = worldClockSeconds,
            compactHomeClock = compactHomeClock,
            ringOverOtherApps = display.ringOverOtherApps,
            weekStart = weekStart,
            timerInput = display.timerInput,
            designStyle = display.designStyle,
            liquidGlass = display.liquidGlass,
            miuixDynamicColor = display.miuixDynamicColor,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_GRACE_MS), SettingsUiState.Loading)

    /**
     * The launcher icon and name, backed by the manifest aliases'
     * component-enabled state rather than a preference. Seeded with the
     * manifest default and corrected off the main thread — each read is a
     * binder round-trip. A pick made before that first read lands wins over
     * it, so the stale read cannot undo the pick on screen.
     */
    private val _launcherEntry = MutableStateFlow(LauncherEntry.DEFAULT)
    private var launcherPicked = false
    internal val launcherEntry: StateFlow<LauncherEntry> = _launcherEntry.asStateFlow()

    init {
        refreshSelfCheck()
        viewModelScope.launch {
            val stored = withContext(io) { launcher.current() }
            if (!launcherPicked) _launcherEntry.value = stored
        }
    }

    fun refreshSelfCheck() {
        viewModelScope.launch {
            val results = SelfCheck.evaluate(deviceState.read())
            selfCheckProblemCount.value = results.count { it.status == CheckStatus.PROBLEM }
        }
    }

    private val _ringtonePicker = MutableStateFlow<Pair<DefaultRingtoneKind, RingtonePickerUiState>?>(null)

    /** Null while closed; the kind being edited and its picker state while open. */
    internal val ringtonePicker: StateFlow<Pair<DefaultRingtoneKind, RingtonePickerUiState>?> =
        _ringtonePicker.asStateFlow()

    /** The sound the picker is auditioning, so its row can offer to stop it. */
    val previewPlaying: StateFlow<String?> = preview.playing

    /** What the previewer is sounding, so the next preview knows to stop it first. */
    private var previewing: String? = null

    private val zoneQuery = MutableStateFlow("")
    private val zonePickerOpen = MutableStateFlow(false)

    /** Null while closed. Reuses [WorldClockSource]'s HOME-mode picker verbatim. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val zonePicker: StateFlow<ZonePickerUiState?> = zonePickerOpen
        .flatMapLatest { open ->
            if (!open) flowOf(null) else worldClocks.pickerState(ZonePickerMode.HOME, zoneQuery)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun onThemeModeSelected(mode: ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }

    fun onDesignStyleSelected(style: DesignStyle) = viewModelScope.launch { settings.setDesignStyle(style) }

    fun onLiquidGlassChanged(enabled: Boolean) = viewModelScope.launch { settings.setLiquidGlass(enabled) }

    fun onDynamicColorChanged(enabled: Boolean) = viewModelScope.launch { settings.setDynamicColor(enabled) }

    fun onMiuixDynamicColorChanged(enabled: Boolean) = viewModelScope.launch { settings.setMiuixDynamicColor(enabled) }

    fun onDensitySelected(density: LayoutDensity) = viewModelScope.launch { settings.setDensity(density) }

    fun onActionStyleSelected(style: ActionStyle) = viewModelScope.launch { settings.setActionStyle(style) }

    fun onTimerInputSelected(input: TimerInput) = viewModelScope.launch { settings.setTimerInput(input) }

    fun onReduceMotionChanged(enabled: Boolean) = viewModelScope.launch { settings.setReduceMotion(enabled) }

    /** The card highlights at once, then settles on what the component state reports. */
    internal fun onLauncherIconSelected(icon: LauncherIcon) = setLauncherEntry { it.copy(icon = icon) }

    /**
     * The change is applied to the entry in effect, read in the same locked
     * step as the write — not to what this screen shows, which before the
     * first read is the manifest default: a name picked then must not reset a
     * plain icon to the bloom. Non-cancellable, so leaving the screen
     * mid-switch cannot stop between the enable and the disables.
     */
    private fun setLauncherEntry(change: (LauncherEntry) -> LauncherEntry) {
        launcherPicked = true
        _launcherEntry.value = change(_launcherEntry.value)
        viewModelScope.launch {
            _launcherEntry.value = withContext(io + NonCancellable) { launcher.update(change) }
        }
    }

    fun onVibrateChanged(value: Boolean) = viewModelScope.launch { settings.setVibrate(value) }

    fun onSnoozeMinutesChanged(value: Int) = viewModelScope.launch { settings.setSnoozeMinutes(value) }

    fun onSnoozeLimitChanged(value: Int) = viewModelScope.launch { settings.setSnoozeLimit(value) }

    fun onVolumeRampChanged(value: Int) = viewModelScope.launch { settings.setVolumeRampSeconds(value) }

    fun onDismissChallengeChanged(value: DismissChallenge) =
        viewModelScope.launch { settings.setDismissChallenge(value) }

    /** The engine re-measures a ring in progress against the new window at once. */
    fun onAlarmSilenceAfterChanged(minutes: Int) = viewModelScope.launch {
        alarmEngine.setAlarmSilenceAfter(minutes)
    }

    fun onTimerSilenceAfterChanged(minutes: Int) =
        viewModelScope.launch { timerEngine.setTimerSilenceAfter(minutes) }

    fun onVolumeButtonsChanged(value: VolumeButtonAction) =
        viewModelScope.launch { settings.setVolumeButtons(value) }

    fun onTimerVibrateChanged(value: Boolean) = viewModelScope.launch { settings.setTimerVibrate(value) }

    fun onTimerVolumeRampChanged(value: Int) = viewModelScope.launch { settings.setTimerVolumeRampSeconds(value) }

    // --- the default ringtone pickers ---

    internal fun onOpenRingtonePicker(kind: DefaultRingtoneKind) {
        val loaded = state.value as? SettingsUiState.Loaded ?: return
        val stored = loaded.defaults.storedUriFor(kind)
        _ringtonePicker.value = kind to RingtonePickerUiState(
            loading = true,
            options = emptyList(),
            selectedUri = stored,
            deviceHasNoSounds = false,
            defaultTitle = null,
        )
        viewModelScope.launch {
            val tones = ringtones.alarmTones()
            val title = stored
                ?.takeUnless { Ringtones.isSilent(it) }
                ?.let { ringtones.titleOf(it) }
            _ringtonePicker.value = kind to RingtonePickerUiState(
                loading = false,
                options = RingtonePicker.optionsFor(tones, stored, title),
                selectedUri = stored,
                deviceHasNoSounds = tones.all { Ringtones.isBundled(it.uri) },
                defaultTitle = null,
            )
        }
    }

    fun onCloseRingtonePicker() {
        stopPreview()
        _ringtonePicker.value = null
    }

    /** null = device default; [Ringtones.SILENT_URI] = Silent; otherwise a sound. */
    fun onRingtoneChosen(uri: String?) {
        val kind = _ringtonePicker.value?.first ?: return
        onCloseRingtonePicker()
        val normalised = Ringtones.normalise(uri)
        viewModelScope.launch { setDefaultRingtone(kind, normalised) }
    }

    /** The SAF result as a String. null = cancelled, which changes nothing. */
    fun onDocumentPicked(uri: String?) {
        val kind = _ringtonePicker.value?.first ?: return
        val picked = Ringtones.normalise(uri) ?: return
        onCloseRingtonePicker()
        viewModelScope.launch {
            // Unlike the alarm editor, the default itself has no fallback
            // override to disclose a lapsed grant through — it simply tries to
            // persist one, same as the editor, and stores the URI regardless.
            ringtones.persistPickedDocument(picked)
            setDefaultRingtone(kind, picked)
        }
    }

    /** null or the silent sentinel stops rather than plays. */
    fun onPreview(uri: String?) {
        val sound = Ringtones.normalise(uri)?.takeUnless { Ringtones.isSilent(it) }
        if (sound == null) {
            stopPreview()
            return
        }
        if (previewing != null) stopPreview()
        previewing = sound
        viewModelScope.launch { preview.play(sound) }
    }

    public override fun onCleared() {
        stopPreview()
        super.onCleared()
    }

    private fun stopPreview() {
        previewing = null
        preview.stop()
    }

    private suspend fun setDefaultRingtone(kind: DefaultRingtoneKind, uri: String?) = when (kind) {
        DefaultRingtoneKind.ALARM -> settings.setAlarmRingtoneUri(uri)
        DefaultRingtoneKind.TIMER -> settings.setTimerRingtoneUri(uri)
    }

    private fun ClockDefaults.storedUriFor(kind: DefaultRingtoneKind) =
        when (kind) {
            DefaultRingtoneKind.ALARM -> alarmRingtoneUri
            DefaultRingtoneKind.TIMER -> timerRingtoneUri
        }

    fun onWorldClockSecondsChanged(enabled: Boolean) =
        viewModelScope.launch { settings.setWorldClockSeconds(enabled) }

    fun onWeekStartChanged(pref: WeekStartPref) = viewModelScope.launch { settings.setWeekStart(pref) }

    fun onCompactHomeClockChanged(enabled: Boolean) =
        viewModelScope.launch { settings.setCompactHomeClock(enabled) }

    fun onRingOverOtherAppsChanged(enabled: Boolean) =
        viewModelScope.launch { settings.setRingOverOtherApps(enabled) }

    // --- the home time-zone picker ---

    fun onOpenHomeZonePicker() {
        zoneQuery.value = ""
        zonePickerOpen.value = true
    }

    fun onZoneQueryChanged(query: String) {
        zoneQuery.value = query
    }

    fun onDismissZonePicker() {
        zonePickerOpen.value = false
        zoneQuery.value = ""
    }

    /** A blank or non-IANA id writes nothing and does not throw. */
    fun onHomeZonePicked(zoneId: String) {
        val normalised = Zones.normalise(zoneId)
        onDismissZonePicker()
        if (normalised != null) viewModelScope.launch { settings.setHomeZoneId(normalised) }
    }

    /** Clears `home_zone_id`, so home follows the device again. */
    fun onHomeDeviceZonePicked() {
        onDismissZonePicker()
        viewModelScope.launch { settings.setHomeZoneId(null) }
    }

    fun onAutomaticLocalClockChanged(value: Boolean) =
        viewModelScope.launch { settings.setAutomaticLocalClock(value) }

    private data class DisplayPrefs(
        val ringOverOtherApps: Boolean,
        val timerInput: TimerInput,
        val designStyle: DesignStyle,
        val liquidGlass: Boolean,
        val miuixDynamicColor: Boolean,
    )

    private companion object {
        const val SUBSCRIPTION_GRACE_MS = 5_000L
    }
}
