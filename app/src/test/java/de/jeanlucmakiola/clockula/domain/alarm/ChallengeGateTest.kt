package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import de.jeanlucmakiola.clockula.domain.DismissChallenge
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The barrier between a ringing alarm and dismissing it, and the promise that
 * it always opens: three wrong answers, or sixty seconds of ringing, whichever
 * comes first. Two independent escape routes, because one that can fail is not
 * an escape.
 */
class ChallengeGateTest {

    private fun math(seed: Long = 1L) = ChallengeGate.start(DismissChallenge.MATH, seed)
    private fun hold(seed: Long = 1L) = ChallengeGate.start(DismissChallenge.HOLD, seed)
    private fun none(seed: Long = 1L) = ChallengeGate.start(DismissChallenge.NONE, seed)

    private fun ChallengeGate.answerWrong(times: Int): ChallengeGate =
        (1..times).fold(this) { gate, n -> gate.answer("-1", nextSeed = n.toLong()) }

    @Test
    fun `no challenge starts open`() {
        val gate = none()

        assertThat(listOf(gate.open, gate.problem == null, gate.escapeAvailable))
            .containsExactly(true, true, false)
            .inOrder()
    }

    @Test
    fun `a maths challenge starts closed, with the problem its seed gives`() {
        val gate = math(seed = 1L)

        assertThat(gate).isEqualTo(
            ChallengeGate(
                kind = DismissChallenge.MATH,
                problem = MathProblems.generate(1L),
                wrongAttempts = 0,
                holdProgress = 0f,
                escapeAvailable = false,
                open = false,
            ),
        )
    }

    @Test
    fun `a hold challenge starts closed at zero progress`() {
        val gate = hold()

        assertThat(gate).isEqualTo(
            ChallengeGate(
                kind = DismissChallenge.HOLD,
                problem = null,
                wrongAttempts = 0,
                holdProgress = 0f,
                escapeAvailable = false,
                open = false,
            ),
        )
    }

    @Test
    fun `the right answer opens the gate`() {
        val gate = math(seed = 1L)

        val answered = gate.answer(gate.problem!!.answer.toString(), nextSeed = 7L)

        assertThat(answered.open).isTrue()
    }

    @Test
    fun `a wrong answer replaces the problem and counts the attempt`() {
        val answered = math(seed = 1L).answer("0", nextSeed = 7L)

        assertThat(Triple(answered.open, answered.wrongAttempts, answered.problem))
            .isEqualTo(Triple(false, 1, MathProblems.generate(7L)))
    }

    @Test
    fun `three wrong answers offer the escape without opening the gate`() {
        val answered = math().answerWrong(3)

        assertThat(answered.escapeAvailable to answered.open).isEqualTo(true to false)
    }

    @Test
    fun `one or two wrong answers do not yet offer the escape`() {
        val offered = listOf(1, 2).map { math().answerWrong(it).escapeAvailable }

        assertThat(offered).containsExactly(false, false)
    }

    @Test
    fun `getting it right after two mistakes still opens the gate`() {
        val gate = math().answerWrong(2)

        val answered = gate.answer(gate.problem!!.answer.toString(), nextSeed = 9L)

        assertThat(answered.open).isTrue()
    }

    @Test
    fun `answering a gate that asks no question changes nothing`() {
        val gates = listOf(hold(), none())

        val answered = gates.map { it.answer("85", nextSeed = 7L) }

        assertThat(answered).isEqualTo(gates)
    }

    @Test
    fun `a half-finished hold does not open the gate`() {
        val held = hold().hold(0.5f)

        assertThat(held.holdProgress to held.open).isEqualTo(0.5f to false)
    }

    @Test
    fun `a completed hold opens the gate`() {
        assertThat(hold().hold(1f).open).isTrue()
    }

    @Test
    fun `hold progress is clamped at the top`() {
        val held = hold().hold(1.4f)

        assertThat(held.holdProgress to held.open).isEqualTo(1f to true)
    }

    @Test
    fun `hold progress is clamped at the bottom`() {
        val held = hold().hold(-0.2f)

        assertThat(held.holdProgress to held.open).isEqualTo(0f to false)
    }

    @Test
    fun `lifting the finger returns the hold to zero`() {
        val held = hold().hold(0.7f).hold(0f)

        assertThat(held.holdProgress to held.open).isEqualTo(0f to false)
    }

    @Test
    fun `holding a gate that asks a question changes nothing`() {
        val gates = listOf(math(), none())

        val held = gates.map { it.hold(1f) }

        assertThat(held).isEqualTo(gates)
    }

    @Test
    fun `the escape is not offered a millisecond early`() {
        val waited = math().ringElapsed(ChallengeGate.ESCAPE_AFTER - 1.milliseconds)

        assertThat(waited.escapeAvailable).isFalse()
    }

    @Test
    fun `a minute of ringing offers the escape to every closed gate without opening it`() {
        val waited = listOf(math(), hold()).map { it.ringElapsed(ChallengeGate.ESCAPE_AFTER) }

        assertThat(waited.map { it.escapeAvailable to it.open })
            .containsExactly(true to false, true to false)
    }

    @Test
    fun `an offered escape is never revoked`() {
        val waited = math().answerWrong(3).ringElapsed(1.seconds)

        assertThat(waited.escapeAvailable).isTrue()
    }

    @Test
    fun `escaping an offered escape opens the gate`() {
        assertThat(math().ringElapsed(ChallengeGate.ESCAPE_AFTER).escape().open).isTrue()
    }

    @Test
    fun `escaping before the escape is offered changes nothing`() {
        val gate = math()

        assertThat(gate.escape()).isEqualTo(gate)
    }

    @Test
    fun `every challenge kind opens after a minute of ringing`() {
        val opened = DismissChallenge.entries.associateWith { kind ->
            ChallengeGate.start(kind, seed = 1L)
                .ringElapsed(ChallengeGate.ESCAPE_AFTER)
                .escape()
                .open
        }

        assertThat(opened.filterValues { !it }).isEmpty()
    }

    @Test
    fun `three wrong answers open the gate with no time passing at all`() {
        assertThat(math().answerWrong(3).escape().open).isTrue()
    }

    @Test
    fun `the constants the copy promises are pinned`() {
        val constants = listOf(
            ChallengeGate.MAX_WRONG_ATTEMPTS,
            ChallengeGate.ESCAPE_AFTER,
            ChallengeGate.HOLD_DURATION,
        )

        assertThat(constants).containsExactly(3, 60.seconds, 2.seconds).inOrder()
    }

    @Test
    fun `a gate that has opened never closes again`() {
        val opened = none()
            .answer("0", nextSeed = 7L)
            .hold(0f)
            .ringElapsed(1.seconds)

        assertThat(opened.open).isTrue()
    }
}
