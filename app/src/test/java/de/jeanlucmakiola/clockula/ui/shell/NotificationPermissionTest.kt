package de.jeanlucmakiola.clockula.ui.shell

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The one-shot notification ask, minus Compose: whether a request is due, and —
 * the part that was a bug — that "record the ask" is never the answer when a
 * dialog still has to be put up. The preference is the effect's key, so a write
 * before the launch cancels the very effect that was about to ask, and the
 * install ends up recorded as asked while the user was never prompted.
 */
class NotificationPermissionTest {

    @Test
    fun `a request that is due asks, and does not record the ask first`() {
        val decision = notificationAskDecision(asked = false, alreadyRequested = false, granted = false)

        assertThat(decision).isEqualTo(NotificationAsk.REQUEST)
    }

    @Test
    fun `an unread flag reads as asked, so nothing happens on a default`() {
        val decision = notificationAskDecision(asked = true, alreadyRequested = false, granted = false)

        assertThat(decision).isEqualTo(NotificationAsk.NOTHING)
    }

    @Test
    fun `an already granted permission is recorded without a dialog`() {
        val decision = notificationAskDecision(asked = false, alreadyRequested = false, granted = true)

        assertThat(decision).isEqualTo(NotificationAsk.MARK_ONLY)
    }

    @Test
    fun `a request already up is not put up twice`() {
        val decision = notificationAskDecision(asked = false, alreadyRequested = true, granted = false)

        assertThat(decision).isEqualTo(NotificationAsk.NOTHING)
    }

    @Test
    fun `having asked once, a later grant changes nothing`() {
        val decision = notificationAskDecision(asked = true, alreadyRequested = true, granted = true)

        assertThat(decision).isEqualTo(NotificationAsk.NOTHING)
    }
}
