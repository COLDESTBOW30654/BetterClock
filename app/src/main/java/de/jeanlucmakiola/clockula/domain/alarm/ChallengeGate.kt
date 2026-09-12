package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.DismissChallenge
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** A two-term addition the user must answer to dismiss. */
data class MathProblem(val left: Int, val right: Int) {
    val answer: Int get() = left + right

    val prompt: String get() = "$left + $right"

    /** Lenient about whitespace and leading zeros, strict about everything else. */
    fun accepts(input: String): Boolean = input.trim().toIntOrNull() == answer
}

object MathProblems {
    const val MIN_TERM: Int = 10
    const val MAX_TERM: Int = 99

    /** Deterministic for a given [seed]. Both terms in [MIN_TERM]..[MAX_TERM]. */
    fun generate(seed: Long): MathProblem {
        val random = Random(seed)
        return MathProblem(
            left = random.nextInt(MIN_TERM, MAX_TERM + 1),
            right = random.nextInt(MIN_TERM, MAX_TERM + 1),
        )
    }
}

/**
 * The barrier between a ringing alarm and dismissing it — and the promise that
 * it always opens. Immutable; every transition returns a new gate.
 *
 * Two independent escape routes, because one that can fail is not an escape:
 * [MAX_WRONG_ATTEMPTS] wrong answers, or [ESCAPE_AFTER] of ringing, whichever
 * comes first. Neither is free, and neither can be taken away once earned.
 */
data class ChallengeGate(
    val kind: DismissChallenge,
    val problem: MathProblem?,
    val wrongAttempts: Int,
    val holdProgress: Float,
    val escapeAvailable: Boolean,
    val open: Boolean,
) {
    companion object {
        const val MAX_WRONG_ATTEMPTS: Int = 3
        val ESCAPE_AFTER: Duration = 60.seconds
        val HOLD_DURATION: Duration = 2.seconds

        /** NONE starts open. MATH starts with a problem from [seed]. HOLD starts at zero. */
        fun start(kind: DismissChallenge, seed: Long): ChallengeGate = ChallengeGate(
            kind = kind,
            problem = if (kind == DismissChallenge.MATH) MathProblems.generate(seed) else null,
            wrongAttempts = 0,
            holdProgress = 0f,
            escapeAvailable = false,
            open = kind == DismissChallenge.NONE,
        )
    }

    /** MATH only; other kinds return `this`. Correct opens; wrong re-rolls from [nextSeed]. */
    fun answer(input: String, nextSeed: Long): ChallengeGate {
        if (kind != DismissChallenge.MATH) return this
        val asked = problem ?: return this
        if (asked.accepts(input)) return copy(open = true)

        // No lockout and no penalty timer: a wrong answer replaces the problem,
        // and that is all it does.
        val attempts = wrongAttempts + 1
        return copy(
            problem = MathProblems.generate(nextSeed),
            wrongAttempts = attempts,
            escapeAvailable = escapeAvailable || attempts >= MAX_WRONG_ATTEMPTS,
        )
    }

    /** HOLD only; other kinds return `this`. Clamped to 0f..1f; 1f opens. */
    fun hold(progress: Float): ChallengeGate {
        if (kind != DismissChallenge.HOLD) return this
        val clamped = progress.coerceIn(0f, 1f)
        return copy(holdProgress = clamped, open = open || clamped >= 1f)
    }

    /** How long the alarm has been ringing. Makes the escape available at [ESCAPE_AFTER]; never revokes it. */
    fun ringElapsed(sinceRingStart: Duration): ChallengeGate =
        copy(escapeAvailable = escapeAvailable || sinceRingStart >= ESCAPE_AFTER)

    /** Opens the gate iff [escapeAvailable]; otherwise returns `this` unchanged. */
    fun escape(): ChallengeGate = if (escapeAvailable) copy(open = true) else this
}
