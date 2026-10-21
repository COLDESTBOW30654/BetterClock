package de.jeanlucmakiola.clockula.domain.alarm

import de.jeanlucmakiola.clockula.domain.DismissChallenge

/**
 * What the user asked the volume buttons to do while an alarm rings (#18).
 * App-wide, not per alarm: it is a habit of the hand, not a property of one
 * alarm. [CONTROL_VOLUME] is the default and is what Clockula did before the
 * setting existed.
 */
enum class VolumeButtonAction { CONTROL_VOLUME, SNOOZE, DISMISS, NOTHING }

/** What one press actually does, once the ring's own rules have had their say. */
enum class VolumeKeyEffect {
    /** Not ours: the system changes the volume as it would anyway. */
    PASS_THROUGH,

    /** Swallowed, so the volume stays where it is and the alarm keeps ringing ("Do nothing" only). */
    IGNORE,
    SNOOZE,
    DISMISS,
}

/**
 * Turns the setting into an effect for one ringing alarm. The press is blind
 * (the point is not having to look at the screen), so it must never end the
 * alarm more finally than the ring screen itself would:
 *
 * - **Dismiss** dismisses only when the alarm has no dismiss challenge. A
 *   button that skipped the sum or the hold would make the challenge
 *   pointless, so with one set it snoozes instead, and the challenge waits for
 *   the next ring.
 * - **Snooze** with no snoozes left (and Dismiss behind a challenge with none
 *   left) falls back to changing the volume. The engine answers a refused
 *   snooze from the Snooze button by dismissing, which is right for a button
 *   the user can see is gone, and wrong for a press made with eyes closed: the
 *   alarm would end for good without the user knowing. Swallowing the key
 *   instead would take away the one thing it could still do. The caller also
 *   asks the engine to keep ringing (`AlarmEngine.snooze`'s
 *   `dismissIfRefused`), so a budget that ran out after this was decided does
 *   not end the alarm either.
 */
object VolumeButtonPolicy {

    fun effect(
        action: VolumeButtonAction,
        canSnooze: Boolean,
        challenge: DismissChallenge,
    ): VolumeKeyEffect = when (action) {
        VolumeButtonAction.CONTROL_VOLUME -> VolumeKeyEffect.PASS_THROUGH
        VolumeButtonAction.NOTHING -> VolumeKeyEffect.IGNORE
        VolumeButtonAction.SNOOZE -> snoozeOrVolume(canSnooze)
        VolumeButtonAction.DISMISS ->
            if (challenge == DismissChallenge.NONE) VolumeKeyEffect.DISMISS else snoozeOrVolume(canSnooze)
    }

    fun effect(session: RingSession): VolumeKeyEffect =
        effect(session.volumeButtons, session.canSnooze, session.settings.dismissChallenge)

    private fun snoozeOrVolume(canSnooze: Boolean): VolumeKeyEffect =
        if (canSnooze) VolumeKeyEffect.SNOOZE else VolumeKeyEffect.PASS_THROUGH
}
