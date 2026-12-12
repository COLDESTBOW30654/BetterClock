package de.jeanlucmakiola.clockula.ui.ring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.jeanlucmakiola.clockula.alarm.AlarmEngine
import de.jeanlucmakiola.clockula.alarm.RingCoordinator
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import de.jeanlucmakiola.clockula.domain.alarm.ChallengeGate
import de.jeanlucmakiola.clockula.domain.alarm.MathProblem
import de.jeanlucmakiola.clockula.domain.alarm.MathProblems
import de.jeanlucmakiola.clockula.domain.alarm.RingSession
import de.jeanlucmakiola.clockula.domain.alarm.SnoozeOutcome
import de.jeanlucmakiola.clockula.domain.alarm.VolumeButtonPolicy
import de.jeanlucmakiola.clockula.domain.alarm.VolumeKeyEffect
import de.jeanlucmakiola.clockula.domain.time.Ticker
import de.jeanlucmakiola.clockula.domain.time.WallClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import javax.inject.Inject

/** The ring screen's behaviour: the session, the challenge gate, and the two ways out. */
@HiltViewModel
class AlarmRingViewModel @Inject constructor(
    private val engine: AlarmEngine,
    private val ring: RingCoordinator,
    private val wall: WallClock,
    private val ticker: Ticker,
) : ViewModel() {

    private val _state = MutableStateFlow<RingUiState>(RingUiState.Loading)

    val state: StateFlow<RingUiState> = _state.asStateFlow()

    // The session and the gate are the whole model; [render] is the only place
    // they become a UI state, so every path through the screen agrees.
    private var session: RingSession? = null
    private var gate: ChallengeGate = ChallengeGate.start(DismissChallenge.NONE, seed = 0L)
    private var typed: String = ""
    private var showedWrong: Boolean = false

    // A snooze or dismissal is on its way; a second press must not start another.
    private var snoozing: Boolean = false
    private var dismissing: Boolean = false

    init {
        viewModelScope.launch {
            val loaded = engine.ringSession()
            if (loaded == null) {
                _state.value = RingUiState.Finished
                return@launch
            }
            session = loaded
            gate = ChallengeGate.start(
                loaded.settings.dismissChallenge,
                seed = wall.now().toEpochMilliseconds(),
            )
            render()
        }
        // The ring ending is what closes this screen, whoever ended it. Both
        // sources count: the coordinator is seeded null in a fresh process, and a
        // backup restore stops it before the ringing row is deleted, so only
        // the two together say the ring is over.
        viewModelScope.launch {
            combine(ring.ringing, engine.ringStored()) { alarmId, stored -> alarmId == null && !stored }
                .collect { over -> if (over) _state.value = RingUiState.Finished }
        }
        // The escape earns itself over time, so the gate needs the clock read
        // again on a cadence rather than only when the user touches something.
        viewModelScope.launch {
            ticker.ticks(RING_TICK).collect {
                val ringing = session ?: return@collect
                if (_state.value !is RingUiState.Ringing) return@collect
                gate = gate.ringElapsed(wall.now() - ringing.startedAt)
                render()
            }
        }
    }

    /** The Dismiss button. Dismisses iff the gate is already open (i.e. no challenge). */
    fun onDismissRequested() {
        if (session == null) return
        if (gate.open) dismiss() else render()
    }

    /**
     * Typing is the answer to the *new* problem, so the "not quite" from the
     * previous one stops standing under the field. Left up, half-awake, it reads
     * as a rejection of what is being typed right now.
     */
    fun onAnswerChanged(text: String) {
        if (session == null) return
        typed = text
        showedWrong = false
        render()
    }

    /** Correct → dismiss. Wrong → a new problem, the typed answer cleared. */
    fun onSubmitAnswer() {
        if (session == null) return
        val asked = gate.problem ?: return
        gate = gate.answer(typed, nextSeed = nextSeedAfter(asked))
        typed = ""
        if (gate.open) {
            dismiss()
        } else {
            showedWrong = true
            render()
        }
    }

    /** Reaching 1f dismisses. */
    fun onHoldProgress(fraction: Float) {
        if (session == null) return
        gate = gate.hold(fraction)
        if (gate.open) dismiss() else render()
    }

    /** Dismisses iff the escape is available; otherwise nothing happens. */
    fun onEscape() {
        if (session == null) return
        gate = gate.escape()
        if (gate.open) dismiss() else render()
    }

    /** Never gated by the challenge. */
    fun onSnooze() = snooze(dismissIfRefused = true)

    /**
     * What a volume key does right now. [VolumeKeyEffect.PASS_THROUGH] until the
     * session is read, once the ring is over, and when the coordinator says
     * another alarm has taken over the ring, so the screen never swallows a key
     * it cannot act on and never acts on an alarm that is no longer ringing.
     */
    fun volumeKeyEffect(): VolumeKeyEffect {
        val ringing = session ?: return VolumeKeyEffect.PASS_THROUGH
        if (_state.value !is RingUiState.Ringing) return VolumeKeyEffect.PASS_THROUGH
        // Null is not "another alarm": the coordinator is seeded null in a fresh process.
        val current = ring.ringing.value
        if (current != null && current != ringing.alarm.id) return VolumeKeyEffect.PASS_THROUGH
        return VolumeButtonPolicy.effect(ringing)
    }

    /** A volume key was pressed and released: the setting's action, through the ring's own rules (#18). */
    fun onVolumeKey() {
        // A press while the screen is already on its way out (a tapped Snooze
        // still being written, say) must not turn that into something else.
        if (snoozing || dismissing) return
        when (volumeKeyEffect()) {
            // A blind press must not be what ends the alarm, and the budget can
            // run out between the session read and the press.
            VolumeKeyEffect.SNOOZE -> snooze(dismissIfRefused = false)
            // The policy only dismisses an alarm without a challenge, whose gate
            // is open from the start; checked anyway, so a key can never get
            // round a challenge.
            VolumeKeyEffect.DISMISS -> if (gate.open) dismiss()
            VolumeKeyEffect.PASS_THROUGH, VolumeKeyEffect.IGNORE -> Unit
        }
    }

    /**
     * A refused snooze dismisses inside the engine rather than leaving the
     * alarm sounding, so the screen follows it either way — unless the caller
     * asked the engine to keep ringing, and the screen then shows that
     * snoozing is gone.
     */
    private fun snooze(dismissIfRefused: Boolean) {
        val ringing = session ?: return
        if (snoozing || dismissing) return
        snoozing = true
        viewModelScope.launch {
            val outcome = try {
                engine.snooze(ringing.alarm.id, dismissIfRefused = dismissIfRefused)
            } finally {
                snoozing = false
            }
            if (outcome is SnoozeOutcome.Refused) {
                session = ringing.copy(canSnooze = false)
                render()
            } else {
                _state.value = RingUiState.Finished
            }
        }
    }

    /**
     * Not held back by a snooze in flight: a solved challenge is a dismissal
     * the user earned, and the engine runs the two one after the other.
     */
    private fun dismiss() {
        val ringing = session ?: return
        if (dismissing) return
        dismissing = true
        viewModelScope.launch {
            engine.dismiss(ringing.alarm.id)
            _state.value = RingUiState.Finished
        }
    }

    /** A new problem is a new problem: a seed that repeats the old one is skipped. */
    private fun nextSeedAfter(asked: MathProblem): Long {
        var seed = wall.now().toEpochMilliseconds() + gate.wrongAttempts + 1
        while (MathProblems.generate(seed) == asked) seed++
        return seed
    }

    private fun render() {
        val ringing = session ?: return
        if (_state.value == RingUiState.Finished) return
        _state.value = RingUiState.Ringing(
            time = ringing.alarm.time,
            label = ringing.alarm.label,
            canSnooze = ringing.canSnooze,
            challenge = challengeState(),
        )
    }

    private fun challengeState(): ChallengeUiState = when (gate.kind) {
        DismissChallenge.NONE -> ChallengeUiState.Direct
        DismissChallenge.MATH -> ChallengeUiState.Math(
            prompt = gate.problem?.prompt.orEmpty(),
            typed = typed,
            wrongAttempts = gate.wrongAttempts,
            showedWrong = showedWrong,
            escapeAvailable = gate.escapeAvailable,
        )
        DismissChallenge.HOLD -> ChallengeUiState.Hold(
            progress = gate.holdProgress,
            escapeAvailable = gate.escapeAvailable,
        )
    }

    private companion object {
        /** The escape's countdown only ever needs whole seconds. */
        val RING_TICK = 1.seconds
    }
}
