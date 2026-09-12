package de.jeanlucmakiola.clockula.domain.alarm

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The maths challenge: two two-digit numbers added, generated from a seed so
 * the problem a half-awake person is given is reproducible in a test, and an
 * answer parser that refuses nonsense without throwing at 3 a.m.
 */
class MathProblemsTest {

    private val problem = MathProblem(47, 38)

    @Test
    fun `the same seed gives the same problem`() {
        assertThat(MathProblems.generate(42L)).isEqualTo(MathProblems.generate(42L))
    }

    @Test
    fun `both terms are always two digits`() {
        val outOfRange = (0L..9_999L).map(MathProblems::generate).filterNot {
            it.left in MathProblems.MIN_TERM..MathProblems.MAX_TERM &&
                it.right in MathProblems.MIN_TERM..MathProblems.MAX_TERM
        }

        assertThat(outOfRange).isEmpty()
    }

    @Test
    fun `the answer is the sum of the terms`() {
        val wrong = (0L..9_999L).map(MathProblems::generate).filterNot {
            it.answer == it.left + it.right
        }

        assertThat(wrong).isEmpty()
    }

    @Test
    fun `the prompt is the sum spelled out`() {
        assertThat(problem.prompt).isEqualTo("47 + 38")
    }

    @Test
    fun `a thousand seeds do not collapse onto a handful of problems`() {
        val distinct = (0L..999L).map(MathProblems::generate).toSet()

        assertThat(distinct.size).isAtLeast(500)
    }

    @Test
    fun `the exact answer is accepted`() {
        assertThat(problem.accepts("85")).isTrue()
    }

    @Test
    fun `surrounding whitespace is accepted`() {
        assertThat(problem.accepts("  85 ")).isTrue()
    }

    @Test
    fun `a leading zero is accepted`() {
        assertThat(problem.accepts("085")).isTrue()
    }

    @Test
    fun `an empty answer is rejected`() {
        val answers = listOf(problem.accepts(""), problem.accepts("   "))

        assertThat(answers).containsExactly(false, false)
    }

    @Test
    fun `an unparseable answer is rejected`() {
        val answers = listOf(problem.accepts("eighty-five"), problem.accepts("8+5"))

        assertThat(answers).containsExactly(false, false)
    }

    @Test
    fun `a negated answer is rejected`() {
        assertThat(problem.accepts("-85")).isFalse()
    }

    @Test
    fun `an answer beyond Int is rejected rather than thrown`() {
        assertThat(problem.accepts("99999999999999999")).isFalse()
    }

    @Test
    fun `an answer one either side is rejected`() {
        val answers = listOf(problem.accepts("84"), problem.accepts("86"))

        assertThat(answers).containsExactly(false, false)
    }
}
