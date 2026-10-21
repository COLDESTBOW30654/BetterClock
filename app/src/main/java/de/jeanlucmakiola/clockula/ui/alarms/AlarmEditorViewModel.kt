package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.ringtones.RingtoneCatalog
import de.jeanlucmakiola.clockula.data.ringtones.RingtonePreviewer
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.ui.common.RingtonePicker
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerUiState
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The editor writes as the user goes: no Save, no dirty state, no discard
 * dialog (M5 D22). Every write is a transactional read-modify-write, so a
 * concurrent engine write — a one-shot alarm disabling itself as its cycle
 * closes — is not clobbered by a stale whole-row write (D25).
 */
@HiltViewModel
class AlarmEditorViewModel @Inject internal constructor(
    savedStateHandle: SavedStateHandle,
    private val alarms: AlarmRepository,
    private val settings: SettingsPrefs,
    private val engine: AlarmEngine,
    private val ringtones: RingtoneCatalog,
    private val preview: RingtonePreviewer,
    private val announcer: AlarmSetAnnouncer,
    // `@param:` — the qualifier has no explicit @Target, and K2 resolves a bare
    // annotation on a constructor `val` to the property instead.
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    val alarmId: Long = savedStateHandle.get<Long>(AlarmRoutes.ARG_ALARM_ID) ?: 0L

    /**
     * The label as typed, conflated: a `MutableStateFlow` writes the first value
     * and the latest, **in order**, so rapid typing can neither interleave nor
     * land out of order — and there is no debounce job to lose on the way out
     * (M5 D24).
     */
    private val labelWrites = MutableStateFlow<String?>(null)

    /** A picked document whose read grant could not be made persistent (D20). */
    private val accessMayLapse = MutableStateFlow(false)

    private val _state = MutableStateFlow<AlarmEditorUiState>(AlarmEditorUiState.Loading)

    val state: StateFlow<AlarmEditorUiState> = _state.asStateFlow()

    private val _ringtonePicker = MutableStateFlow<RingtonePickerUiState?>(null)

    /** Null while the picker is closed. */
    val ringtonePicker: StateFlow<RingtonePickerUiState?> = _ringtonePicker.asStateFlow()

    /** The sound the picker is auditioning, so its row can offer to stop it. */
    val previewPlaying: StateFlow<String?> = preview.playing

    /** What the previewer is sounding, so the next preview knows to stop it. */
    private var previewing: String? = null

    /** The announcement waiting out [ANNOUNCE_SETTLE], so the next change can replace it. */
    private var announcing: Job? = null

    /** True while [announcing] has not yet announced — what [onCleared] flushes. */
    private var announcementPending = false

    /**
     * "Alarm set for … from now" after a change that moves when the alarm rings
     * (#19). Nothing for a switched-off alarm, and nothing for the label or the
     * sound: those move no fire time.
     */
    val alarmSetNotice: Flow<AlarmSetNotice?> = announcer.notice

    fun onAlarmSetNoticeShown(notice: AlarmSetNotice) = announcer.consumed(notice)

    /** Memoised catalog answers, keyed on URI — see [metaOf]. */
    private val ringtoneMeta = mutableMapOf<String, RingtoneMeta>()

    init {
        viewModelScope.launch {
            combine(
                alarms.alarm(alarmId),
                settings.defaults,
                labelWrites,
                accessMayLapse,
            ) { alarm, defaults, typedLabel, mayLapse ->
                Inputs(alarm, defaults, typedLabel, mayLapse)
            }.collectLatest { inputs ->
                _state.value = render(inputs)
            }
        }
        viewModelScope.launch {
            labelWrites.collect { text ->
                if (text != null) alarms.edit(alarmId) { it.copy(label = text) }
            }
        }
    }

    /** Clamped, never throws. */
    fun onTimePicked(hour: Int, minute: Int) =
        edit(reschedule = true, announce = true) { it.copy(time = TimeOfDay.clamped(hour, minute)) }

    /**
     * The picker a new alarm opens on was closed without a time. The alarm
     * exists and is enabled at its default hour all the same — this is the
     * moment it was set, so it is announced (#19).
     */
    fun onNewAlarmTimeKept() = announce()

    /** Announced once the taps settle: setting Mon–Fri is one snackbar, not five (#19). */
    fun onDayToggled(day: DayOfWeek) = edit(reschedule = true, announce = true, settle = ANNOUNCE_SETTLE) { alarm ->
        val days = if (day in alarm.repeatDays) alarm.repeatDays - day else alarm.repeatDays + day
        alarm.copy(
            repeatDays = days,
            // A mask that stops repeating disarms the skip with it. Left armed,
            // the engine answers a one-shot-with-skip by *disabling* the alarm —
            // and `canSkipNext` has just gone false, so the editor would have
            // hidden the only control that could explain it (D14).
            skipNextOccurrence = alarm.skipNextOccurrence && days.isRepeating,
        )
    }

    /** Verbatim, conflated (M5 D24). */
    fun onLabelTyped(text: String) {
        // Untrimmed: `Alarm.label` is verbatim everywhere else, and trimming as
        // the user types would eat the space they just pressed.
        labelWrites.value = text
    }

    fun onSkipNextChanged(skip: Boolean) {
        viewModelScope.launch {
            alarms.setSkipNextOccurrence(alarmId, skip)
            engine.reschedule()
            // Skipping moves the next ring a day or more out, which is exactly
            // the kind of jump worth saying out loud.
            announce()
        }
    }

    /** null = inherit. */
    fun onVibrateChanged(value: Boolean?) = edit { it.copy(vibrate = value) }

    fun onSnoozeMinutesChanged(value: Int?) = edit { it.copy(snoozeMinutes = value) }

    fun onSnoozeLimitChanged(value: Int?) = edit { it.copy(snoozeLimit = value) }

    fun onVolumeRampChanged(value: Int?) = edit { it.copy(volumeRampSeconds = value) }

    fun onDismissChallengeChanged(value: DismissChallenge?) = edit { it.copy(dismissChallenge = value) }

    fun onOpenRingtonePicker() {
        val editing = _state.value as? AlarmEditorUiState.Editing ?: return
        val stored = editing.ringtone.storedUri
        val appDefault = editing.defaults.alarmRingtoneUri
        _ringtonePicker.value = RingtonePickerUiState(
            loading = true,
            options = emptyList(),
            selectedUri = stored,
            deviceHasNoSounds = false,
            defaultTitle = null,
        )
        viewModelScope.launch {
            // A device list can be hundreds of rows, so it is read once per
            // opening rather than on every recomposition.
            val tones = ringtones.alarmTones()
            _ringtonePicker.value = RingtonePickerUiState(
                loading = false,
                options = RingtonePicker.optionsFor(tones, stored, editing.ringtone.title),
                selectedUri = stored,
                deviceHasNoSounds = tones.all { Ringtones.isBundled(it.uri) },
                // Resolved, not looked up in the tone list: an app default that
                // is a SAF-picked file is absent from that list, and the row
                // would then claim the device default instead (D16).
                defaultTitle = appDefault
                    ?.takeUnless { Ringtones.isSilent(it) }
                    ?.let { metaOf(it).title },
            )
        }
    }

    fun onCloseRingtonePicker() {
        stopPreview()
        _ringtonePicker.value = null
    }

    /** null = App default; [Ringtones.SILENT_URI] = Silent; otherwise a sound. */
    fun onRingtoneChosen(uri: String?) {
        accessMayLapse.value = false
        onCloseRingtonePicker()
        edit { it.copy(ringtoneUri = Ringtones.normalise(uri)) }
    }

    /** The SAF result as a String. null = cancelled, which changes nothing. */
    fun onDocumentPicked(uri: String?) {
        val picked = Ringtones.normalise(uri) ?: return
        onCloseRingtonePicker()
        viewModelScope.launch {
            // A grant that cannot be made persistent is disclosed, not refused:
            // the fallback chain still protects the ring (D20).
            accessMayLapse.value = !ringtones.persistPickedDocument(picked)
            alarms.edit(alarmId) { it.copy(ringtoneUri = picked) }
        }
    }

    /** null or the silent sentinel stops rather than plays. */
    fun onPreview(uri: String?) {
        val sound = Ringtones.normalise(uri)?.takeUnless { Ringtones.isSilent(it) }
        if (sound == null) {
            stopPreview()
            return
        }
        // There is one previewer, so a sound already playing stops first: two
        // alarm tones at once is not a preview of either (D21).
        if (previewing != null) stopPreview()
        previewing = sound
        viewModelScope.launch { preview.play(sound) }
    }

    /** Dismisses a ring first (M5 D11), deletes, and the state becomes [AlarmEditorUiState.Gone]. */
    fun onDelete() {
        viewModelScope.launch {
            if (engine.ringSession()?.alarm?.id == alarmId) engine.dismiss(alarmId)
            alarms.delete(alarmId)
            engine.reschedule()
            _state.value = AlarmEditorUiState.Gone
        }
    }

    /** Flushes the label on the application scope; stops the preview. */
    public override fun onCleared() {
        stopPreview()
        // The last keystroke is written on a scope that outlives this ViewModel:
        // leaving the editor is exactly when the user has just finished typing.
        labelWrites.value?.let { text ->
            appScope.launch { alarms.edit(alarmId) { it.copy(label = text) } }
        }
        // Back within a second of the last day tap: the announcement still
        // settling is made now, for the list to show (#19).
        if (announcementPending) appScope.launch { announcer.announce(alarmId) }
        super.onCleared()
    }

    private fun stopPreview() {
        previewing = null
        preview.stop()
    }

    /**
     * Every editor write. [reschedule] is on only for a change that can move a
     * fire time — so fiddling with sound settings costs no AlarmManager traffic
     * (M5 D12). [announce] is on for the same changes, after [settle].
     */
    private fun edit(
        reschedule: Boolean = false,
        announce: Boolean = false,
        settle: Duration = Duration.ZERO,
        transform: (Alarm) -> Alarm,
    ) {
        viewModelScope.launch {
            alarms.edit(alarmId, transform)
            if (reschedule) engine.reschedule()
            if (announce) announce(settle)
        }
    }

    /**
     * Replaces any announcement still settling, so a burst of changes ends in
     * one snackbar about where they landed. Read from storage when it fires,
     * not from the change that asked, so it is never about a superseded value.
     */
    private fun announce(settle: Duration = Duration.ZERO) {
        announcing?.cancel()
        announcementPending = true
        announcing = viewModelScope.launch {
            delay(settle)
            announcementPending = false
            announcer.announce(alarmId)
        }
    }

    private suspend fun render(inputs: Inputs): AlarmEditorUiState {
        val alarm = inputs.alarm ?: return AlarmEditorUiState.Gone
        return AlarmEditorUiState.Editing(
            alarmId = alarm.id,
            time = alarm.time,
            label = inputs.typedLabel ?: alarm.label,
            repeatDays = alarm.repeatDays,
            skipNextOccurrence = alarm.skipNextOccurrence,
            // A one-shot's only occurrence cannot be skipped: the resolver
            // answers that by disabling the alarm (D14).
            canSkipNext = alarm.repeatDays.isRepeating,
            ringtone = ringtoneSetting(alarm, inputs.defaults, inputs.accessMayLapse),
            vibrate = AlarmOverrides.of(alarm.vibrate, inputs.defaults.vibrate),
            snoozeMinutes = AlarmOverrides.of(alarm.snoozeMinutes, inputs.defaults.snoozeMinutes),
            snoozeLimit = AlarmOverrides.of(alarm.snoozeLimit, inputs.defaults.snoozeLimit),
            volumeRampSeconds = AlarmOverrides.of(alarm.volumeRampSeconds, inputs.defaults.volumeRampSeconds),
            dismissChallenge = AlarmOverrides.of(alarm.dismissChallenge, inputs.defaults.dismissChallenge),
            defaults = inputs.defaults,
        )
    }

    private suspend fun ringtoneSetting(
        alarm: Alarm,
        defaults: ClockDefaults,
        accessMayLapse: Boolean,
    ): RingtoneSetting {
        val effective = alarm.ringtoneUri ?: defaults.alarmRingtoneUri
        val silent = Ringtones.isSilent(effective)
        val meta = effective?.takeUnless { silent }?.let { metaOf(it) }
        return RingtoneSetting(
            storedUri = alarm.ringtoneUri,
            effectiveUri = effective,
            inherited = alarm.ringtoneUri == null,
            silent = silent,
            title = meta?.title,
            // Reported, never rewritten: "unreadable right now" and "gone
            // forever" are indistinguishable, and an unmounted card comes back
            // (D19).
            unavailable = meta != null && !meta.playable,
            accessMayLapse = accessMayLapse,
        )
    }

    /**
     * The catalog's answer for one URI, memoised for the life of the editor.
     *
     * `titleOf` is a `ContentResolver.query` and `isPlayable` an
     * `openInputStream` — both blocking provider I/O. The state is re-rendered
     * on **every keystroke** (D24), and awaiting two provider round-trips per
     * character made the label field lag the IME: `collectLatest` cancels the
     * previous render, so the field's text only caught up once the newest
     * keystroke's I/O had finished. Keyed on the URI, so a *change* of sound
     * still asks (D19) and typing asks nothing.
     */
    private suspend fun metaOf(uri: String): RingtoneMeta = ringtoneMeta[uri]
        ?: RingtoneMeta(title = ringtones.titleOf(uri), playable = ringtones.isPlayable(uri))
            .also { ringtoneMeta[uri] = it }

    /** What the catalog says about one URI: its title, and whether it opens. */
    private data class RingtoneMeta(val title: String?, val playable: Boolean)

    /** The four inputs the state is a pure function of, once the catalog has answered. */
    private data class Inputs(
        val alarm: Alarm?,
        val defaults: ClockDefaults,
        val typedLabel: String?,
        val accessMayLapse: Boolean,
    )
}

/** How long the repeat days must stay untouched before the editor says when the alarm rings. */
private val ANNOUNCE_SETTLE: Duration = 1.seconds
