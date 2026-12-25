package de.jeanlucmakiola.clockula.ui.alarms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.data.alarms.AlarmRepository
import de.jeanlucmakiola.clockula.data.holidays.HolidayRepository
import de.jeanlucmakiola.clockula.data.prefs.SettingsPrefs
import de.jeanlucmakiola.clockula.data.ringtones.RingtoneCatalog
import de.jeanlucmakiola.clockula.data.ringtones.RingtonePreviewer
import de.jeanlucmakiola.clockula.domain.Alarm
import de.jeanlucmakiola.clockula.domain.ClockDefaults
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.PauseRange
import de.jeanlucmakiola.clockula.domain.Ringtones
import de.jeanlucmakiola.clockula.domain.TimeOfDay
import de.jeanlucmakiola.clockula.domain.alarm.AlarmSchedule
import de.jeanlucmakiola.clockula.domain.alarm.RepeatRulePreview
import de.jeanlucmakiola.clockula.domain.holiday.HolidayDayResolver
import de.jeanlucmakiola.clockula.domain.holiday.HolidayKind
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRule
import de.jeanlucmakiola.clockula.domain.repeat.RepeatRuleEvaluator
import de.jeanlucmakiola.clockula.domain.time.WallClock
import de.jeanlucmakiola.clockula.domain.time.ZoneProvider
import de.jeanlucmakiola.clockula.ui.common.RingtonePicker
import de.jeanlucmakiola.clockula.ui.common.RingtonePickerUiState
import de.jeanlucmakiola.floret.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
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
    private val wallClock: WallClock,
    private val zones: ZoneProvider,
    private val undo: AlarmUndo,
    private val holidays: HolidayRepository,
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

    /** Bumped to re-render against a fresh `now` — see [onOpenDatePicker]. */
    private val refreshes = MutableStateFlow(0)

    private val _state = MutableStateFlow<AlarmEditorUiState>(AlarmEditorUiState.Loading)

    // Conflated: two refused taps open the ring screen once.
    private val ringScreenRequests = Channel<Unit>(Channel.CONFLATED)

    /** One-shot: a Delete refused because the alarm is ringing; the screen opens the ring screen. */
    val openRingScreen: Flow<Unit> = ringScreenRequests.receiveAsFlow()

    val state: StateFlow<AlarmEditorUiState> = _state.asStateFlow()

    private val _ringtonePicker = MutableStateFlow<RingtonePickerUiState?>(null)

    /** Null while the picker is closed. */
    val ringtonePicker: StateFlow<RingtonePickerUiState?> = _ringtonePicker.asStateFlow()

    /** The sound the picker is auditioning, so its row can offer to stop it. */
    val previewPlaying: StateFlow<String?> = preview.playing

    /** What the previewer is sounding, so the next preview knows to stop it. */
    private var previewing: String? = null

    /**
     * "Alarm in …" after a change that moves when the alarm rings
     * (#19). Nothing for a switched-off alarm, and nothing for the label or the
     * sound: those move no fire time. Only ever about *this* alarm — the
     * countdown names no alarm, so one about the row the user just switched
     * on in the list would read as this one's.
     */
    val alarmSetNotice: Flow<AlarmSetNotice?> =
        announcer.notice.map { notice -> notice?.takeIf { it.alarmId == alarmId } }

    fun onAlarmSetNoticeShown(notice: AlarmSetNotice) = announcer.consumed(notice)

    /** Orders [scheduleWrite]s. */
    private val scheduleWrites = Mutex()

    /** Memoised catalog answers, keyed on URI — see [metaOf]. */
    private val ringtoneMeta = mutableMapOf<String, RingtoneMeta>()

    init {
        viewModelScope.launch {
            combine(
                combine(
                    alarms.alarm(alarmId),
                    settings.defaults,
                    labelWrites,
                    accessMayLapse,
                ) { alarm, defaults, typedLabel, mayLapse ->
                    Inputs(alarm, defaults, typedLabel, mayLapse, HolidayDayResolver.WEEKDAY_FALLBACK)
                },
                combine(
                    holidays.observeResolver(),
                    refreshes,
                ) { holidayResolver, _ -> holidayResolver },
            ) { partial, holidayResolver ->
                partial.copy(holidays = holidayResolver)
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

    /**
     * Clamped, never throws. A scheduled date whose day the new time has
     * already gone by on — today, with an earlier time — is dropped rather
     * than left to quietly become tomorrow's: the row then says "Once", which
     * is what the alarm now is.
     *
     * Picking a new time switches the alarm on, as picking a date does: a new
     * time is a request for it to ring then, and a switched-off alarm would
     * keep the time and stay silent (#40). Confirming the time it already has
     * changes nothing — opening the picker to look is not a request.
     */
    fun onTimePicked(hour: Int, minute: Int) {
        val time = TimeOfDay.clamped(hour, minute)
        val now = wallClock.now()
        val zone = zones.current()
        edit(reschedule = true, announces = true) { alarm ->
            alarm.copy(
                time = time,
                scheduledDate = alarm.scheduledDate?.takeIf { AlarmSchedule.isAhead(it, time, now, zone) },
                enabled = alarm.enabled || time != alarm.time,
            )
        }
    }

    /**
     * The picker a new alarm opens on was closed without a time. The alarm
     * exists and is enabled at its default hour all the same — this is the
     * moment it was set, so it is announced (#19).
     */
    fun onNewAlarmTimeKept() = announcer.announce(alarmId)

    /** Announced once the taps settle: setting Mon–Fri is one chip, not five (#19). */
    fun onDayToggled(day: DayOfWeek) = edit(reschedule = true, announces = true, settle = ANNOUNCE_SETTLE) { alarm ->
        val days = if (day in alarm.repeatDays) alarm.repeatDays - day else alarm.repeatDays + day
        val rule = RepeatRule.fromLegacy(days)
        alarm.copy(
            repeatDays = days,
            repeatRule = rule,
            // A mask that stops repeating disarms the skip with it. Left armed,
            // the engine answers a one-shot-with-skip by *disabling* the alarm —
            // and `canSkipNext` has just gone false, so the editor would have
            // hidden the only control that could explain it (D14).
            skipNextOccurrence = alarm.skipNextOccurrence && rule.isRepeating,
            // A date and repeat days are exclusive, as in every clock that has
            // both: picking a day clears the date, and a pause has nothing to
            // pause once the alarm stops repeating.
            scheduledDate = alarm.scheduledDate.takeUnless { rule.isRepeating },
            pause = alarm.pause.takeIf { rule.isRepeating },
        )
    }

    /** 未来预览页快捷覆盖某一天为临时休息或临时补班。 */
    fun onQuickHolidayOverride(date: LocalDate, kind: HolidayKind, defaultName: String) {
        appScope.launch {
            holidays.setManualOverride(date, kind, defaultName)
            engine.reschedule()
            announcer.announce(alarmId)
        }
    }

    fun onClearHolidayOverride(date: LocalDate) {
        appScope.launch {
            holidays.clearManualOverride(date)
            engine.reschedule()
            announcer.announce(alarmId)
        }
    }

    /**
     * null removes the date. A date the picker should not have offered — one
     * on which this alarm's time is already past — is refused, not stored.
     * Picking a date switches the alarm on: a date is a request for it to
     * ring then, and a switched-off alarm would show "Scheduled for" and stay
     * silent.
     */
    fun onScheduledDateChosen(date: LocalDate?) {
        val now = wallClock.now()
        val zone = zones.current()
        edit(reschedule = true) { alarm ->
            when {
                alarm.isRepeating -> alarm
                date == null -> alarm.copy(scheduledDate = null)
                !AlarmSchedule.isAhead(date, alarm.time, now, zone) -> alarm
                else -> alarm.copy(scheduledDate = date, enabled = true)
            }
        }
    }

    /** null ends the pause. Only a repeating alarm can pause; a pause wholly in the past is refused. */
    fun onPauseChosen(pause: PauseRange?) {
        val today = AlarmSchedule.today(wallClock.now(), zones.current())
        edit(reschedule = true) { alarm ->
            when {
                !alarm.isRepeating -> alarm
                pause != null && pause.end.isBefore(today) -> alarm
                else -> alarm.copy(pause = pause)
            }
        }
    }

    /** The two pickers' lower bounds, read from the clock now rather than from the last render. */
    fun datePickerBounds(): DatePickerBounds {
        val now = wallClock.now()
        val zone = zones.current()
        val time = (_state.value as? AlarmEditorUiState.Editing)?.time
        val today = AlarmSchedule.today(now, zone)
        return DatePickerBounds(
            earliestScheduleDate = time?.let { AlarmSchedule.earliestDate(it, now, zone) } ?: today,
            today = today,
        )
    }

    /**
     * Re-reads the clock before a date picker opens. The state is otherwise
     * rendered only when the alarm changes, so an editor left open past the
     * alarm's time, or past midnight, would offer a day it then refuses.
     */
    fun onOpenDatePicker() {
        refreshes.value += 1
    }

    /** Verbatim, conflated (M5 D24). */
    fun onLabelTyped(text: String) {
        // Untrimmed: `Alarm.label` is verbatim everywhere else, and trimming as
        // the user types would eat the space they just pressed.
        labelWrites.value = text
    }

    fun onSkipNextChanged(skip: Boolean) {
        // Absolute, so it must land in tap order against a day toggle that
        // disarms the skip: see [scheduleWrite].
        scheduleWrite {
            alarms.setSkipNextOccurrence(alarmId, skip)
            engine.reschedule()
            // Skipping moves the next ring a day or more out, which is exactly
            // the kind of jump worth saying out loud.
            announcer.announce(alarmId)
        }
    }

    /** null = inherit. */
    fun onVibrateChanged(value: Boolean?) = edit { it.copy(vibrate = value) }

    fun onSnoozeMinutesChanged(value: Int?) = edit { it.copy(snoozeMinutes = value) }

    fun onSnoozeLimitChanged(value: Int?) = edit { it.copy(snoozeLimit = value) }

    fun onVolumeRampChanged(value: Int?) = edit { it.copy(volumeRampSeconds = value) }

    fun onDismissChallengeChanged(value: DismissChallenge?) = edit { it.copy(dismissChallenge = value) }

    fun onUseGlobalRulesChanged(enabled: Boolean) =
        edit(reschedule = true, announces = true) { it.copy(useGlobalRules = enabled) }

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

    /**
     * Deletes through the engine, and the state becomes
     * [AlarmEditorUiState.Gone]. A ringing alarm is left alone. No confirmation: the editor pops
     * and the list underneath offers the Undo, through [AlarmUndo] because this
     * ViewModel is about to be cleared.
     */
    fun onDelete() {
        // On the application scope, in tap order with the other schedule
        // writes: a back press right after the tap clears this ViewModel, and a
        // delete cut off half-way would leave the slot registered for an alarm
        // that is no longer there.
        scheduleWrite {
            // The label still in flight goes in first, so the Undo brings back
            // what the user typed rather than what had been written so far.
            labelWrites.value?.let { text -> alarms.edit(alarmId) { it.copy(label = text) } }
            // A ringing alarm is not deleted from here either: with no
            // confirmation in the way, one tap would silence it round its
            // dismiss challenge. Its ring screen is the way out.
            val deleted = engine.delete(alarmId, unlessRinging = true)
            if (deleted != null) {
                undo.offer(deleted)
                _state.value = AlarmEditorUiState.Gone
            } else if (alarms.find(alarmId) != null) {
                // Refused because it rings: take the user to where it stops.
                ringScreenRequests.trySend(Unit)
            }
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
        super.onCleared()
    }

    private fun stopPreview() {
        previewing = null
        preview.stop()
    }

    /**
     * Every editor write. [reschedule] is on only for a change that can move a
     * fire time — so fiddling with sound settings costs no AlarmManager traffic
     * (M5 D12). [announces] is on for the same changes, after [settle] (#19).
     *
     * A change that moves a fire time runs on the application scope. Pick →
     * OK → back is the usual way to set an alarm, and back clears this
     * ViewModel: on its own scope the reschedule — and the "Alarm in …"
     * the list is meant to pick up — could be cancelled half-way, leaving a
     * stored time the system had not been given yet.
     */
    private fun edit(
        reschedule: Boolean = false,
        announces: Boolean = false,
        settle: Duration = Duration.ZERO,
        transform: (Alarm) -> Alarm,
    ) {
        if (!reschedule) {
            viewModelScope.launch { alarms.edit(alarmId, transform) }
            return
        }
        scheduleWrite {
            alarms.edit(alarmId, transform)
            // A change that can move a fire time also re-arms a pending skip
            // on the sequence as it now is (#21).
            engine.onScheduleEdited(alarmId)
            if (announces) announcer.announce(alarmId, settle)
        }
    }

    /**
     * A write that moves a fire time, its reschedule and whatever follows, on
     * the application scope (see [edit]) and **in tap order**: started
     * undispatched, each takes its place in [scheduleWrites]' fair queue on the
     * caller's thread, before the first suspension. The application scope is
     * multi-threaded, so without it "skip next" followed at once by untapping
     * the only repeat day could commit out of order, leaving a one-shot with a
     * skip armed — which the resolver answers by disabling it (D14).
     */
    private fun scheduleWrite(block: suspend () -> Unit) {
        appScope.launch(start = CoroutineStart.UNDISPATCHED) { scheduleWrites.withLock { block() } }
    }

    private suspend fun render(inputs: Inputs): AlarmEditorUiState {
        val alarm = inputs.alarm ?: return AlarmEditorUiState.Gone
        val now = wallClock.now()
        val zone = zones.current()
        val today = AlarmSchedule.today(now, zone)
        val pause = AlarmSchedule.currentPause(alarm, now, zone)
        val scheduledDate = AlarmSchedule.upcomingDate(alarm, now, zone)
        val preview = RepeatRulePreview.upcoming(
            time = alarm.time,
            rule = alarm.repeatRule,
            after = now,
            zone = zone,
            holidays = inputs.holidays,
            notBefore = scheduledDate,
            pause = pause,
            skipFirst = alarm.skipNextOccurrence,
            count = 3,
        )
        val missingYears = if (RepeatRuleEvaluator.usesHolidayData(alarm.repeatRule)) {
            listOf(today.year, today.year + 1).filterNot(inputs.holidays::isYearCovered).distinct()
        } else {
            emptyList()
        }
        return AlarmEditorUiState.Editing(
            alarmId = alarm.id,
            time = alarm.time,
            label = inputs.typedLabel ?: alarm.label,
            repeatDays = alarm.repeatDays,
            repeatRule = alarm.repeatRule,
            upcomingPreview = preview,
            missingHolidayYears = missingYears,
            noMatchWarning = alarm.isRepeating && preview.isEmpty(),
            skipNextOccurrence = alarm.skipNextOccurrence,
            // A one-shot's only occurrence cannot be skipped: the resolver
            // answers that by disabling the alarm (D14).
            canSkipNext = alarm.isRepeating,
            scheduledDate = scheduledDate,
            earliestScheduleDate = AlarmSchedule.earliestDate(alarm.time, now, zone),
            pause = pause,
            today = today,
            ringtone = ringtoneSetting(alarm, inputs.defaults, inputs.accessMayLapse),
            vibrate = AlarmOverrides.of(alarm.vibrate, inputs.defaults.vibrate),
            snoozeMinutes = AlarmOverrides.of(alarm.snoozeMinutes, inputs.defaults.snoozeMinutes),
            snoozeLimit = AlarmOverrides.of(alarm.snoozeLimit, inputs.defaults.snoozeLimit),
            volumeRampSeconds = AlarmOverrides.of(alarm.volumeRampSeconds, inputs.defaults.volumeRampSeconds),
            dismissChallenge = AlarmOverrides.of(alarm.dismissChallenge, inputs.defaults.dismissChallenge),
            useGlobalRules = alarm.useGlobalRules,
            disabledByGlobalRule = alarm.disabledByGlobalRule,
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
        val holidays: HolidayDayResolver,
    )
}

/** How long the repeat days must stay untouched before the editor says when the alarm rings. */
private val ANNOUNCE_SETTLE: Duration = 1.seconds
