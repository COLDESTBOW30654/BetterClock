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
    fun onSnooze() {
        val ringing = session ?: return
        viewModelScope.launch {
            // A refused snooze dismisses inside the engine rather than leaving
            // the alarm sounding, so the screen follows it either way.
            engine.snooze(ringing.alarm.id)
            _state.value = RingUiState.Finished
        }
    }

    private fun dismiss() {
        val ringing = session ?: return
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
