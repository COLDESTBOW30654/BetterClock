package de.jeanlucmakiola.clockula.ui.timers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.ringtones.RingtoneCatalog
import de.jeanlucmakiola.clockula.data.ringtones.RingtonePreviewer
import de.jeanlucmakiola.clockula.data.timers.TimerRepository
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.Timer
import de.jeanlucmakiola.clockula.domain.TimerState
import de.jeanlucmakiola.clockula.domain.timer.TimerMode
import de.jeanlucmakiola.clockula.timer.TimerEngine
import de.jeanlucmakiola.clockula.ui.common.RingtonePicker
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerUiState
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.time.Duration
import javax.inject.Inject

/**
 * One timer's label, its length (IDLE only, D3) and its one override — the
 * ringtone, through M5's picker. Writes as the user goes, exactly as the alarm
 * editor does: no Save, no dirty state, no discard dialog (M5 D22).
 */
@HiltViewModel
class TimerEditorViewModel @Inject internal constructor(
    savedStateHandle: SavedStateHandle,
    private val timers: TimerRepository,
    private val engine: TimerEngine,
    private val settings: SettingsPrefs,
    private val ringtones: RingtoneCatalog,
    private val preview: RingtonePreviewer,
    // `@param:` — the qualifier has no explicit @Target, and K2 resolves a bare
    // annotation on a constructor `val` to the property instead.
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    val timerId: Long = savedStateHandle.get<Long>(TimerRoutes.ARG_TIMER_ID) ?: 0L

    /**
     * The label as typed, conflated: a `MutableStateFlow` writes the first value
     * and the latest, **in order**, so rapid typing can neither interleave nor
     * land out of order — and there is no debounce job to lose on the way out
     * (M5 D24).
     */
    private val labelWrites = MutableStateFlow<String?>(null)

    /** A picked document whose read grant could not be made persistent (M5 D20). */
    private val accessMayLapse = MutableStateFlow(false)

    private val _state = MutableStateFlow<TimerEditorUiState>(TimerEditorUiState.Loading)

    val state: StateFlow<TimerEditorUiState> = _state.asStateFlow()

    private val _ringtonePicker = MutableStateFlow<RingtonePickerUiState?>(null)

    /** Null while closed. M5's type. */
    val ringtonePicker: StateFlow<RingtonePickerUiState?> = _ringtonePicker.asStateFlow()

    /** The sound the picker is auditioning, so its row can offer to stop it. */
    val previewPlaying: StateFlow<String?> = preview.playing

    /** What the previewer is sounding, so the next preview knows to stop it. */
    private var previewing: String? = null

    /** Memoised catalog answers, keyed on URI — see [metaOf]. */
    private val ringtoneMeta = mutableMapOf<String, RingtoneMeta>()

    /** Set by [onDelete]: the row is gone, and a late repository emission must not undo that. */
    private var deleted: Boolean = false

    init {
        viewModelScope.launch {
            combine(
                timers.timer(timerId),
                settings.defaults,
                labelWrites,
                accessMayLapse,
            ) { timer, defaults, typedLabel, mayLapse ->
                Inputs(timer, defaults, typedLabel, mayLapse)
            }.collectLatest { inputs ->
                if (!deleted) _state.value = render(inputs)
            }
        }
        viewModelScope.launch {
            labelWrites.collect { text ->
                if (text != null) timers.rename(timerId, text)
            }
        }
    }

    /** Verbatim, conflated — one write per keystroke, in order (M5 D24). */
    fun onLabelTyped(text: String) {
        // Untrimmed: `Timer.label` is verbatim everywhere else, and trimming as
        // the user types would eat the space they just pressed.
        labelWrites.value = text
    }

    /**
     * Ignored unless the timer is IDLE — the repository refuses it anyway (D3),
     * and the editor hides the keypad, so this is the third guard on a question
     * whose every answer is a surprise.
     */
    fun onDurationCommitted(duration: Duration) {
        viewModelScope.launch { timers.setDuration(timerId, duration) }
    }

    fun onOpenRingtonePicker() {
        val editing = _state.value as? TimerEditorUiState.Editing ?: return
        val stored = editing.ringtone.storedUri
        val appDefault = editing.defaults.timerRingtoneUri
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
                // is a SAF-picked file is absent from that list (M5 D16).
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
        viewModelScope.launch { timers.setRingtoneUri(timerId, uri) }
    }

    /** The SAF result as a String. null = cancelled, which changes nothing. */
    fun onDocumentPicked(uri: String?) {
        val picked = Ringtones.normalise(uri) ?: return
        onCloseRingtonePicker()
        viewModelScope.launch {
            // A grant that cannot be made persistent is disclosed, not refused:
            // the fallback chain still protects the ring (M5 D20).
            accessMayLapse.value = !ringtones.persistPickedDocument(picked)
            timers.setRingtoneUri(timerId, picked)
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
        // tones at once is not a preview of either (M5 D21).
        if (previewing != null) stopPreview()
        previewing = sound
        viewModelScope.launch { preview.play(sound) }
    }

    /** Goes through the engine, then renders [TimerEditorUiState.Gone]. */
    fun onDelete() {
        viewModelScope.launch {
            // The engine, not the repository: deleting a *ringing* timer has to
            // close the ring session and move the expiry slot with it (D2).
            engine.delete(timerId)
            deleted = true
            _state.value = TimerEditorUiState.Gone
        }
    }

    /** Flushes the label on the application scope; stops the preview. */
    public override fun onCleared() {
        stopPreview()
        // The last keystroke is written on a scope that outlives this ViewModel:
        // leaving the editor is exactly when the user has just finished typing.
        labelWrites.value?.let { text ->
            appScope.launch { timers.rename(timerId, text) }
        }
        super.onCleared()
    }

    private fun stopPreview() {
        previewing = null
        preview.stop()
    }

    private suspend fun render(inputs: Inputs): TimerEditorUiState {
        val timer = inputs.timer ?: return TimerEditorUiState.Gone
        return TimerEditorUiState.Editing(
            timerId = timer.id,
            label = inputs.typedLabel ?: timer.label,
            duration = timer.duration,
            mode = timer.state.asMode(),
            canEditDuration = timer.state == TimerState.IDLE,
            ringtone = ringtoneSetting(timer, inputs.defaults, inputs.accessMayLapse),
            defaults = inputs.defaults,
        )
    }

    private suspend fun ringtoneSetting(
        timer: Timer,
        defaults: ClockDefaults,
        accessMayLapse: Boolean,
    ): TimerRingtoneSetting {
        val effective = timer.ringtoneUri ?: defaults.timerRingtoneUri
        val silent = Ringtones.isSilent(effective)
        val meta = effective?.takeUnless { silent }?.let { metaOf(it) }
        return TimerRingtoneSetting(
            storedUri = timer.ringtoneUri,
            effectiveUri = effective,
            inherited = timer.ringtoneUri == null,
            silent = silent,
            title = meta?.title,
            // Reported, never rewritten: "unreadable right now" and "gone
            // forever" are indistinguishable, and an unmounted card comes back
            // (M5 D19).
            unavailable = meta != null && !meta.playable,
            accessMayLapse = accessMayLapse,
        )
    }

    /**
     * The catalog's answer for one URI, memoised for the life of the editor.
     *
     * `titleOf` is a `ContentResolver.query` and `isPlayable` an
     * `openInputStream` — both blocking provider I/O, and the state is
     * re-rendered on **every keystroke** (M5 D24). Keyed on the URI, so a
     * *change* of sound still asks and typing asks nothing.
     */
    private suspend fun metaOf(uri: String): RingtoneMeta = ringtoneMeta[uri]
        ?: RingtoneMeta(title = ringtones.titleOf(uri), playable = ringtones.isPlayable(uri))
            .also { ringtoneMeta[uri] = it }

    /** What the catalog says about one URI: its title, and whether it opens. */
    private data class RingtoneMeta(val title: String?, val playable: Boolean)

    /**
     * The **stored** state, not a reading: the editor has no clock, and the one
     * thing it gates — whether the length may be edited — is a question about
     * the stored state (D3). A row that has just reached zero is flipped to
     * EXPIRED by the engine's sweep, and this re-renders when it is.
     */
    private fun TimerState.asMode(): TimerMode = when (this) {
        TimerState.IDLE -> TimerMode.IDLE
        TimerState.RUNNING -> TimerMode.RUNNING
        TimerState.PAUSED -> TimerMode.PAUSED
        TimerState.EXPIRED -> TimerMode.EXPIRED
    }

    /** The four inputs the state is a pure function of, once the catalog has answered. */
    private data class Inputs(
        val timer: Timer?,
        val defaults: ClockDefaults,
        val typedLabel: String?,
        val accessMayLapse: Boolean,
    )
}
