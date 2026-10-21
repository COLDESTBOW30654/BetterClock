package de.jeanlucmakiola.clockula.alarm

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * Two `PendingIntent`s sharing a request code silently overwrite each other,
 * which is how an internal backstop eats a user's next alarm. These constants
 * are cheap to get wrong and expensive to notice.
 */
class AlarmIntentsTest {

    private val actions: List<String> get() = listOf(
        AlarmIntents.ACTION_FIRE,
        AlarmIntents.ACTION_AUTO_SILENCE,
        AlarmIntents.ACTION_SNOOZE,
        AlarmIntents.ACTION_DISMISS,
        AlarmIntents.ACTION_UPCOMING_CHECK,
        AlarmIntents.ACTION_DISMISS_UPCOMING,
        AlarmIntents.ACTION_UPCOMING_SWIPED,
    )

    @Test
    fun `no two pending-intent request codes collide`() {
        val codes = AlarmIntents.ALL_REQUEST_CODES

        assertThat(codes).containsNoDuplicates()
        assertThat(codes).containsAtLeast(
            AlarmIntents.REQUEST_FIRE,
            AlarmIntents.REQUEST_AUTO_SILENCE,
            AlarmIntents.REQUEST_SHOW,
            AlarmIntents.REQUEST_SNOOZE,
            AlarmIntents.REQUEST_DISMISS,
            AlarmIntents.REQUEST_UPCOMING_CHECK,
            AlarmIntents.REQUEST_DISMISS_UPCOMING,
            AlarmIntents.REQUEST_SHOW_UPCOMING,
            AlarmIntents.REQUEST_UPCOMING_SWIPED,
        )
    }

    @Test
    fun `every action is namespaced to this application`() {
        assertThat(actions.filterNot { it.startsWith("de.jeanlucmakiola.clockula.") }).isEmpty()
        assertThat(actions).containsNoDuplicates()
    }

    @Test
    fun `every extra key is distinct and non-blank`() {
        val extras = listOf(AlarmIntents.EXTRA_ALARM_ID, AlarmIntents.EXTRA_FIRE_AT)

        assertThat(extras.filter { it.isBlank() }).isEmpty()
        assertThat(extras).containsNoDuplicates()
    }
}
